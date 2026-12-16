package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.util.Xml
import io.github.zaryob.fumiha.djvu.DjvuFile
import io.github.zaryob.fumiha.openComicArchive
import io.github.zaryob.fumiha.parseTextDocument
import kotlinx.coroutines.ensureActive
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

internal data class Metadata(
    val title: String = "",
    val author: String = "",
    val pages: Int? = null,
    val series: String = "",
    val seriesIndex: Int = 0,
    val tags: List<String> = emptyList(),
)

internal class DocumentMetadata(private val resolver: ContentResolver, private val cache: File) {
    suspend fun read(uri: Uri, format: BookFormat): Metadata = when (format) {
        BookFormat.PDF -> {
            val pages = withPdf(uri) { it.pageCount }
            val extra = runCatching { readPdfEmbeddedMetadata(uri) }.getOrNull() ?: Metadata()
            extra.copy(pages = pages)
        }
        BookFormat.EPUB -> withEpub(uri) { archive ->
            val pkg = epubPackage(archive)
            Metadata(
                title = pkg.title,
                author = pkg.author,
                series = pkg.series,
                seriesIndex = pkg.seriesIndex,
                tags = pkg.tags,
            )
        }
        BookFormat.CBZ, BookFormat.CBR -> withLocalCopy(uri) { file ->
            openComicArchive(file).use { it.readMetadata() }
        }
        BookFormat.TXT, BookFormat.FB2, BookFormat.MOBI -> withLocalCopy(uri) { file ->
            parseTextDocument(file, format).metadata
        }
        BookFormat.DJVU -> withLocalCopy(uri) { file ->
            DjvuFile(file).use { djvu ->
                val meta = djvu.metadata()
                Metadata(
                    title = cleanMetadataText(meta["title"].orEmpty()),
                    author = cleanMetadataText(meta["author"].orEmpty()),
                    pages = djvu.pageCount,
                )
            }
        }
    }

    suspend fun cover(uri: Uri, format: BookFormat): Bitmap? = when (format) {
        BookFormat.PDF -> withPdf(uri) { pdf ->
            if (pdf.pageCount == 0) null else pdf.openPage(0).use { page ->
                val scale = minOf(THUMB_EDGE.toFloat() / page.width, THUMB_EDGE.toFloat() / page.height)
                Bitmap.createBitmap(
                    (page.width * scale).roundToInt().coerceAtLeast(1),
                    (page.height * scale).roundToInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                ).also { bitmap ->
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
        BookFormat.EPUB -> withEpub(uri) { archive ->
            val pkg = epubPackage(archive)
            archive.coverCandidates(pkg).firstNotNullOfOrNull { path ->
                archive.readEntry(path, 16 * 1024 * 1024)?.let(::decodeCover)
            }
        }
        BookFormat.CBZ, BookFormat.CBR -> withLocalCopy(uri) { file ->
            openComicArchive(file).use { archive ->
                archive.readPageBytes(0)?.let(::decodeCover)
            }
        }
        BookFormat.TXT -> null
        BookFormat.FB2, BookFormat.MOBI -> withLocalCopy(uri) { file ->
            parseTextDocument(file, format).coverBytes?.let(::decodeCover)
        }
        BookFormat.DJVU -> withLocalCopy(uri) { file ->
            DjvuFile(file).use { djvu ->
                if (djvu.pageCount == 0) return@use null
                val info = djvu.pageInfo(0)
                val scale = minOf(THUMB_EDGE.toFloat() / info.width, THUMB_EDGE.toFloat() / info.height)
                val width = (info.width * scale).roundToInt().coerceAtLeast(1)
                val height = (info.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createBitmap(djvu.render(0, scale, 0, 0, width, height), width, height, Bitmap.Config.ARGB_8888)
            }
        }
    }

    suspend fun copyToLocalTemp(uri: Uri): File = localCopy(uri)

    private fun readPdfEmbeddedMetadata(uri: Uri): Metadata {
        val descriptor = resolver.openFileDescriptor(uri, "r") ?: return Metadata()
        return descriptor.use { pfd ->
            val length = pfd.statSize.takeIf { it > 0 } ?: 0L
            val chunk = 65536
            val buf = FileInputStream(pfd.fileDescriptor).use { input ->
                val head = input.readUpTo(chunk)
                if (length <= chunk * 2) {
                    val rest = if (head.size == chunk) input.readUpTo(chunk) else ByteArray(0)
                    String(head, Charsets.ISO_8859_1) + String(rest, Charsets.ISO_8859_1)
                } else {
                    input.channel.position((length - chunk).coerceAtLeast(0L))
                    val tail = input.readUpTo(chunk)
                    String(head, Charsets.ISO_8859_1) + "\n" + String(tail, Charsets.ISO_8859_1)
                }
            }
            parsePdfMetadataText(buf)
        }
    }

    private fun decodeCover(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = 1 }
        while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize > THUMB_EDGE * 2) {
            options.inSampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val scale = THUMB_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1) return bitmap
        return Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1), true,
        ).also { if (it != bitmap) bitmap.recycle() }
    }

    private suspend fun <T> withPdf(uri: Uri, block: (PdfRenderer) -> T): T =
        openPdf(uri).use { block(it.renderer) }

    suspend fun openPdf(uri: Uri): OpenPdf {
        val descriptor = resolver.openFileDescriptor(uri, "r") ?: throw IOException("PDF unavailable")
        val stat = runCatching { Os.fstat(descriptor.fileDescriptor) }.getOrNull()?.takeIf {
            OsConstants.S_ISREG(it.st_mode) && it.st_mtime > 0 && it.st_size > 0
        }
        return try {
            OpenPdf(
                PdfRenderer(descriptor), stamp = stat?.let { "${it.st_mtime}:${it.st_size}" },
                revision = stat?.let { "${it.st_dev}:${it.st_ino}:${it.st_mtime}:${it.st_size}" },
                reopen = { resolver.openFileDescriptor(uri, "r") },
            )
        } catch (_: IllegalArgumentException) {
            descriptor.close()
            val file = localCopy(uri)
            try {
                val local = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                try {
                    OpenPdf(PdfRenderer(local), file, reopen = { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) })
                } catch (error: Exception) {
                    local.close()
                    throw error
                }
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        } catch (error: Exception) {
            descriptor.close()
            throw error
        }
    }

    private suspend fun <T> withEpub(uri: Uri, block: (ZipFile) -> T): T =
        withLocalCopy(uri) { file -> ZipFile(file).use(block) }

    private suspend fun <T> withLocalCopy(uri: Uri, block: (File) -> T): T {
        val file = localCopy(uri)
        try {
            return block(file)
        } finally {
            file.delete()
        }
    }

    private suspend fun localCopy(uri: Uri): File {
        val file = File.createTempFile("document-", ".tmp", cache)
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Document unavailable")
            input.use { data ->
                file.outputStream().use { output ->
                    val bytes = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = data.read(bytes)
                        if (count == -1) break
                        total += count
                        if (total > MAX_COPY_BYTES) throw IOException("Document exceeds the local preview limit")
                        output.write(bytes, 0, count)
                    }
                }
            }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }
}

/**
 * [stamp] tells one state of the file from another. [revision] did so before, but it holds the
 * device's number for the storage, which is another after every restart of the phone.
 */
internal class OpenPdf(
    val renderer: PdfRenderer, private val copy: File? = null, val stamp: String? = null, val revision: String? = null,
    /** The same file once more, for another reader of it. */
    val reopen: () -> ParcelFileDescriptor? = { null },
) : Closeable {
    override fun close() {
        try {
            renderer.close()
        } finally {
            copy?.delete()
        }
    }
}

private const val THUMB_EDGE = 480
private const val MAX_COPY_BYTES = 256L * 1024 * 1024

internal fun parsePdfMetadataText(raw: String): Metadata {
    var title = ""
    var author = ""
    var series = ""
    var seriesIndex = 0
    val tags = linkedSetOf<String>()

    val xmpStart = raw.indexOf("<x:xmpmeta")
    val xmpEnd = if (xmpStart >= 0) raw.indexOf("</x:xmpmeta>", xmpStart) else -1
    if (xmpStart >= 0 && xmpEnd > xmpStart) {
        val xmp = raw.substring(xmpStart, xmpEnd + "</x:xmpmeta>".length)
        runCatching {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
                setInput(xmp.byteInputStream(Charsets.UTF_8), "UTF-8")
            }
            var section = ""
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "title", "creator", "subject" -> section = parser.name
                        "li" -> {
                            val text = parser.nextText().trim()
                            if (text.isNotEmpty()) when (section) {
                                "title" -> if (title.isEmpty()) title = text
                                "creator" -> if (author.isEmpty()) author = text
                                "subject" -> if (tags.size < 8) tags.add(text.take(48))
                            }
                        }
                        "Keywords" -> parser.nextText().split(',', ';').map { it.trim() }
                            .filter { it.isNotEmpty() }.forEach { if (tags.size < 8) tags.add(it.take(48)) }
                        "series" -> if (series.isEmpty()) series = parser.nextText().trim()
                        "series_index" -> if (seriesIndex == 0) {
                            seriesIndex = parser.nextText().trim().toDoubleOrNull()?.roundToInt()?.coerceAtLeast(0) ?: 0
                        }
                    }
                    XmlPullParser.END_TAG -> if (parser.name in setOf("title", "creator", "subject")) section = ""
                }
            }
        }
    }

    // The document's own title and author live in its Info dictionary. Looked for across the whole
    // file, the first /Title is often a bookmark: LaTeX writes the outline ahead of Info, and the
    // book then took the name of its first chapter.
    val info = pdfInfoDictionary(raw)
    if (title.isEmpty()) title = extractPdfDictValue(info ?: raw, "Title")
    if (author.isEmpty()) author = extractPdfDictValue(info ?: raw, "Author")
    if (series.isEmpty()) series = extractPdfDictValue(raw, "Series")
    if (seriesIndex == 0) {
        seriesIndex = extractPdfDictValue(raw, "SeriesIndex").toDoubleOrNull()?.roundToInt()?.coerceAtLeast(0) ?: 0
    }
    if (tags.isEmpty()) {
        val kw = extractPdfDictValue(info ?: raw, "Keywords").ifEmpty { extractPdfDictValue(info ?: raw, "Subject") }
        kw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
            if (tags.size < 8) tags.add(it.take(48))
        }
    }
    return Metadata(
        title = cleanMetadataText(title).take(512),
        author = cleanMetadataText(author).take(512),
        series = cleanMetadataText(series).take(256),
        seriesIndex = seriesIndex,
        tags = tags.map(::cleanMetadataText).filter { it.isNotEmpty() },
    )
}

private val PDF_INFO_REFERENCE = Regex("""/Info\s+(\d+)\s+(\d+)\s+R""")
private val PDF_INFO_INLINE = Regex("""/Info\s*<<""")

/**
 * The text of the Info dictionary the trailer names, or null when it is not in the part of the
 * file that was read. The last trailer wins, as it does in a file saved with later changes.
 */
private fun pdfInfoDictionary(raw: String): String? {
    PDF_INFO_REFERENCE.findAll(raw).lastOrNull()?.let { reference ->
        val (number, generation) = reference.destructured
        val start = Regex("""(?<![0-9])$number\s+$generation\s+obj""").findAll(raw).lastOrNull()?.range?.last ?: return null
        val end = raw.indexOf("endobj", start).takeIf { it > start } ?: return null
        return raw.substring(start, end)
    }
    val inline = PDF_INFO_INLINE.findAll(raw).lastOrNull() ?: return null
    val end = raw.indexOf(">>", inline.range.last).takeIf { it > 0 } ?: return null
    return raw.substring(inline.range.last, end)
}

/** Whether the /Title at [index] is a bookmark's: its object also names the outline it hangs from. */
private fun isOutlineEntry(raw: String, index: Int): Boolean {
    val start = raw.lastIndexOf(" obj", index).coerceAtLeast(0)
    val end = raw.indexOf("endobj", index).takeIf { it >= 0 } ?: raw.length
    return raw.indexOf("/Parent", start).let { it in 0 until end }
}

private fun extractPdfDictValue(raw: String, key: String): String {
    val needle = "/$key"
    var searchFrom = 0
    while (true) {
        val idx = raw.indexOf(needle, searchFrom)
        if (idx < 0) return ""
        if (key == "Title" && isOutlineEntry(raw, idx)) {
            searchFrom = idx + needle.length
            continue
        }
        var pos = idx + needle.length
        while (pos < raw.length && raw[pos].isWhitespace()) pos++
        if (pos >= raw.length) return ""
        when (raw[pos]) {
            '(' -> {
                val sb = StringBuilder()
                pos++
                var depth = 1
                while (pos < raw.length && depth > 0) {
                    val ch = raw[pos++]
                    when (ch) {
                        '\\' -> if (pos < raw.length) {
                            val esc = raw[pos++]
                            when (esc) {
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                '(', ')', '\\' -> sb.append(esc)
                                else -> sb.append(esc)
                            }
                        }
                        '(' -> {
                            depth++
                            sb.append('(')
                        }
                        ')' -> if (--depth > 0) sb.append(')')
                        else -> sb.append(ch)
                    }
                }
                val candidate = decodePdfBytes(sb.toString())
                if (candidate.isNotBlank()) return candidate
            }
            '<' -> if (pos + 1 < raw.length && raw[pos + 1] != '<') {
                val close = raw.indexOf('>', pos + 1)
                if (close > pos + 1) {
                    val hex = raw.substring(pos + 1, close).filter { !it.isWhitespace() }
                    val decoded = decodePdfHex(hex)
                    if (decoded.isNotBlank()) return decoded
                }
            }
        }
        searchFrom = pos + 1
    }
}

private fun decodePdfBytes(raw: String): String = decodePdfText(ByteArray(raw.length) { raw[it].code.toByte() })

private fun decodePdfHex(hex: String): String {
    if (hex.length < 2) return ""
    val even = if (hex.length % 2 == 1) "${hex}0" else hex
    val bytes = ByteArray(even.length / 2) { i ->
        even.substring(i * 2, i * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
    }
    return decodePdfText(bytes)
}

private fun FileInputStream.readUpTo(limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var total = 0
    while (total < limit) {
        val read = read(buffer, total, limit - total)
        if (read <= 0) break
        total += read
    }
    return if (total == limit) buffer else buffer.copyOf(total)
}

internal fun String.digest(): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(toByteArray())
    val hex = "0123456789abcdef"
    return buildString(bytes.size * 2) {
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            append(hex[value ushr 4])
            append(hex[value and 15])
        }
    }
}
