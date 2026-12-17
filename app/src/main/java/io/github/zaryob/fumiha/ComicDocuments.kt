package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import android.util.Xml
import io.github.zaryob.fumiha.data.Metadata
import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlinx.coroutines.ensureActive
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class CompressedRarUnsupportedException : IOException("Compressed RAR entries require non-free UnRAR and are not supported")

internal class ComicDocument private constructor(
    private val archive: ComicArchive,
    private val ownedTempFile: File?,
) : FixedPageDocument {
    override val timeline = DocumentTimeline(archive.pageCount, emptyList(), emptyList())
    override val rightToLeft = archive.readInfo().rightToLeft
    private var closed = false
    private val frames = object : LruCache<PdfViewport, PdfFrame>(24 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val thumbnails = object : LruCache<PdfViewport, PdfFrame>(4 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val pageBounds = LruCache<Int, RectF>(128)
    private val dimensions = LruCache<Int, Pair<Int, Int>>(256)
    private val scratch = PageScratch()

    override suspend fun render(viewport: PdfViewport): PdfFrame? = render(viewport, frames, trimMargins = true)

    override suspend fun thumbnail(page: Int): Bitmap? =
        render(PdfViewport(page, 192, 256, "fit", 1f, 0, 0), thumbnails, trimMargins = false)?.bitmap

    private suspend fun render(
        viewport: PdfViewport,
        cache: LruCache<PdfViewport, PdfFrame>,
        trimMargins: Boolean,
    ): PdfFrame? {
        val context = coroutineContext
        return synchronized(this) {
            context.ensureActive()
            if (closed) return@synchronized null
            cache.get(viewport)?.let { return@synchronized it }
            val pageIndex = viewport.page - 1
            if (pageIndex !in 0 until archive.pageCount) return@synchronized null
            val encoded = archive.readPageBytes(pageIndex) ?: return@synchronized null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@synchronized null
            dimensions.put(viewport.page, srcW to srcH)

            val fullPage = RectF(0f, 0f, srcW.toFloat(), srcH.toFloat())
            val layout = resolveViewportFrame(
                viewport = viewport,
                fullPage = fullPage,
                trimMargins = trimMargins,
                cachedBounds = { pageBounds.get(viewport.page) },
                computeBounds = {
                    val sample = decodeSampledBitmap(encoded, 720, 720)
                    try {
                        computeComicContentBounds(sample, fullPage).also { pageBounds.put(viewport.page, it) }
                    } finally {
                        sample?.recycle()
                    }
                },
            )
            val targetEdge = maxOf(layout.clip.width(), layout.clip.height(), 1)
            val regionFracW = (layout.region.width() / fullPage.width()).coerceIn(0.05f, 1f)
            val regionFracH = (layout.region.height() / fullPage.height()).coerceIn(0.05f, 1f)
            val desiredFullW = (targetEdge / regionFracW).roundToInt().coerceAtLeast(1)
            val desiredFullH = (targetEdge / regionFracH).roundToInt().coerceAtLeast(1)
            val sourceBitmap = decodeSampledBitmap(encoded, desiredFullW, desiredFullH) ?: return@synchronized null

            val display = cache === frames
            val bitmap = if (display) scratch.take(layout.area.width(), layout.area.height())
            else Bitmap.createBitmap(layout.area.width(), layout.area.height(), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            try {
                val canvas = Canvas(bitmap)
                val sampleScaleX = sourceBitmap.width.toFloat() / srcW
                val sampleScaleY = sourceBitmap.height.toFloat() / srcH
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                val drawMatrix = android.graphics.Matrix().apply {
                    setScale(
                        (layout.scale * layout.density) / sampleScaleX,
                        (layout.scale * layout.density) / sampleScaleY,
                    )
                    postTranslate(
                        layout.offsetX * layout.density - layout.area.left,
                        layout.offsetY * layout.density - layout.area.top,
                    )
                }
                if (!trimMargins) {
                    canvas.clipRect(
                        layout.clip.left.toFloat(),
                        layout.clip.top.toFloat(),
                        layout.clip.right.toFloat(),
                        layout.clip.bottom.toFloat(),
                    )
                }
                canvas.drawBitmap(sourceBitmap, drawMatrix, paint)
            } catch (error: Exception) {
                if (!display) bitmap.recycle()
                throw error
            } finally {
                sourceBitmap.recycle()
            }

            PdfFrame(
                page = viewport.page,
                bitmap = if (display) scratch.publish(bitmap) else bitmap,
                rasterBounds = layout.rasterBounds,
                maxPanX = layout.maxX,
                maxPanY = layout.maxY,
                scale = layout.scale,
                offsetX = layout.offsetX,
                offsetY = layout.offsetY,
                region = layout.region,
                pageWidth = fullPage.width(),
                pageHeight = fullPage.height(),
            ).also { cache.put(viewport, it) }
        }
    }

    override suspend fun renderForText(index: Int, edge: Int): PdfRaster? {
        val job = coroutineContext
        return synchronized(this) {
            job.ensureActive()
            if (closed) return@synchronized null
            val encoded = archive.readPageBytes(index - 1) ?: return@synchronized null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@synchronized null
            val bitmap = decodeSampledBitmap(encoded, edge, edge) ?: return@synchronized null
            PdfRaster(bitmap, bounds.outWidth, bounds.outHeight)
        }
    }

    fun isSpreadPage(page: Int): Boolean {
        val dims = dimensions.get(page) ?: return false
        return dims.first > dims.second * 1.05f
    }

    override fun trimMemory() = synchronized(this) {
        frames.evictAll()
        thumbnails.evictAll()
        scratch.release()
    }

    override fun close() {
        synchronized(this) {
            closed = true
            frames.evictAll()
            thumbnails.evictAll()
            scratch.release()
            archive.close()
            ownedTempFile?.delete()
        }
    }

    companion object {
        fun openFile(file: File, deleteOnClose: Boolean): ComicDocument {
            val archive = openComicArchive(file)
            if (archive.pageCount == 0) {
                archive.close()
                if (deleteOnClose) file.delete()
                throw IOException("Comic archive has no image pages")
            }
            return ComicDocument(archive, file.takeIf { deleteOnClose })
        }
    }
}

internal interface ComicArchive : Closeable {
    val pageCount: Int
    fun readPageBytes(index: Int): ByteArray?
    fun readInfo(): ComicInfo
    fun readMetadata(): Metadata = readInfo().metadata
}

/** What a comic's ComicInfo.xml says of it. A manga names itself one that is read towards the left. */
internal class ComicInfo(val metadata: Metadata = Metadata(), val rightToLeft: Boolean = false)

internal fun openComicArchive(file: File): ComicArchive {
    val header = ByteArray(8)
    val read = file.inputStream().use { it.read(header) }
    return when {
        read >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte() -> ZipComicArchive(ZipFile(file))
        read >= 7 && header.matchesPrefix(RAR4_SIGNATURE) -> RarComicArchive.openRar4(file)
        read >= 8 && header.matchesPrefix(RAR5_SIGNATURE) -> RarComicArchive.openRar5(file)
        else -> ZipComicArchive(ZipFile(file))
    }
}

private class ZipComicArchive(private val zip: ZipFile) : ComicArchive {
    private val imageEntries = zip.entries().asSequence()
        .filter { !it.isDirectory && isComicImagePath(it.name) }
        .sortedWith { a, b -> compareNaturalPaths(a.name, b.name) }
        .toList()

    override val pageCount get() = imageEntries.size

    override fun readPageBytes(index: Int): ByteArray? {
        val entry = imageEntries.getOrNull(index) ?: return null
        if (entry.size > MAX_IMAGE_BYTES) return null
        return zip.getInputStream(entry).use { it.readBytesLimit(MAX_IMAGE_BYTES) }
    }

    override fun readInfo(): ComicInfo {
        val infoEntry = zip.entries().asSequence().firstOrNull {
            !it.isDirectory && it.name.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true)
        }
        val base = infoEntry?.takeIf { it.size in 1..XML_LIMIT }?.let { entry ->
            runCatching { zip.getInputStream(entry).use(::parseComicInfoXml) }.getOrNull()
        } ?: ComicInfo()
        return ComicInfo(base.metadata.copy(pages = pageCount.takeIf { it > 0 }), base.rightToLeft)
    }

    override fun close() = zip.close()
}

private class RarComicArchive(
    private val raf: RandomAccessFile,
    private val pages: List<RarEntry>,
    private val infoEntry: RarEntry?,
) : ComicArchive {
    data class RarEntry(val name: String, val offset: Long, val size: Int, val stored: Boolean)

    override val pageCount get() = pages.size

    override fun readPageBytes(index: Int): ByteArray? {
        val entry = pages.getOrNull(index) ?: return null
        if (!entry.stored) throw CompressedRarUnsupportedException()
        if (entry.size <= 0 || entry.size > MAX_IMAGE_BYTES) return null
        raf.seek(entry.offset)
        val out = ByteArray(entry.size)
        raf.readFully(out)
        return out
    }

    override fun readInfo(): ComicInfo {
        val info = infoEntry?.takeIf { it.stored && it.size in 1..XML_LIMIT }?.let { entry ->
            runCatching {
                raf.seek(entry.offset)
                val data = ByteArray(entry.size)
                raf.readFully(data)
                data.inputStream().use(::parseComicInfoXml)
            }.getOrNull()
        } ?: ComicInfo()
        return ComicInfo(info.metadata.copy(pages = pageCount.takeIf { it > 0 }), info.rightToLeft)
    }

    override fun close() = raf.close()

    companion object {
        fun openRar4(file: File): RarComicArchive {
            val raf = RandomAccessFile(file, "r")
            try {
                val length = raf.length()
                var pos = 7L
                val entries = mutableListOf<RarEntry>()
                while (pos + 7 <= length) {
                    raf.seek(pos)
                    val header = ByteArray(7)
                    raf.readFully(header)
                    val headType = header[2].toInt() and 0xFF
                    val flags = le16(header, 3)
                    val headSize = le16(header, 5)
                    if (headSize < 7 || pos + headSize > length) break
                    val hasAddSize = headType == 0x74 || (flags and 0x8000) != 0
                    val fullHeader = ByteArray(headSize)
                    System.arraycopy(header, 0, fullHeader, 0, 7)
                    if (headSize > 7) raf.readFully(fullHeader, 7, headSize - 7)

                    val addSizeLow = if (hasAddSize && headSize >= 11) le32(fullHeader, 7) else 0L
                    var dataSize = addSizeLow
                    if (headType == 0x74 && headSize >= 32) {
                        val isDir = (flags and 0x00E0) == 0x00E0
                        val large = (flags and 0x0100) != 0
                        val method = fullHeader[25].toInt() and 0xFF
                        val nameSize = le16(fullHeader, 26)
                        val nameOffset = if (large) 40 else 32
                        if (large && headSize >= 40) {
                            val high = le32(fullHeader, 32)
                            dataSize = (high shl 32) or addSizeLow
                        }
                        if (!isDir && nameOffset + nameSize <= headSize) {
                            val rawName = decodeRar4Name(fullHeader, nameOffset, nameSize, (flags and 0x0200) != 0)
                            val dataOffset = pos + headSize
                            if (dataSize in 0..MAX_IMAGE_BYTES.toLong() && dataOffset + dataSize <= length) {
                                entries += RarEntry(rawName, dataOffset, dataSize.toInt(), stored = method == 0x30)
                            }
                        }
                    }
                    val nextPos = pos + headSize + dataSize
                    if (nextPos <= pos || headType == 0x7B) break
                    pos = nextPos
                }
                return finalizeRar(raf, entries)
            } catch (error: Exception) {
                raf.close()
                throw error
            }
        }

        fun openRar5(file: File): RarComicArchive {
            val raf = RandomAccessFile(file, "r")
            try {
                val length = raf.length()
                var pos = 8L
                val entries = mutableListOf<RarEntry>()
                while (pos + 6 <= length) {
                    raf.seek(pos)
                    raf.skipBytes(4) // CRC32
                    val headerSize = readVint(raf) ?: break
                    val headerStart = raf.filePointer
                    if (headerSize <= 0 || headerStart + headerSize > length) break
                    val headerType = readVint(raf) ?: break
                    val headerFlags = readVint(raf) ?: break
                    if ((headerFlags and 0x0001L) != 0L) readVint(raf) ?: break // extra area size
                    val dataSize = if ((headerFlags and 0x0002L) != 0L) readVint(raf) ?: break else 0L
                    if (headerType == 2L) {
                        val fileFlags = readVint(raf) ?: break
                        readVint(raf) ?: break // unpacked size
                        readVint(raf) ?: break // attributes
                        if ((fileFlags and 0x0002L) != 0L) raf.skipBytes(4) // mtime
                        if ((fileFlags and 0x0004L) != 0L) raf.skipBytes(4) // crc32
                        val compInfo = readVint(raf) ?: break
                        val method = ((compInfo ushr 7) and 0x07L).toInt()
                        readVint(raf) ?: break // host OS
                        val nameLen = (readVint(raf) ?: break).toInt()
                        val isDir = (fileFlags and 0x0001L) != 0L
                        if (!isDir && nameLen in 1..4096 && raf.filePointer + nameLen <= headerStart + headerSize) {
                            val nameBytes = ByteArray(nameLen)
                            raf.readFully(nameBytes)
                            val name = String(nameBytes, Charsets.UTF_8)
                            val dataOffset = headerStart + headerSize
                            if (dataSize in 0..MAX_IMAGE_BYTES.toLong() && dataOffset + dataSize <= length) {
                                entries += RarEntry(name, dataOffset, dataSize.toInt(), stored = method == 0)
                            }
                        }
                    }
                    val nextPos = headerStart + headerSize + dataSize
                    if (nextPos <= pos || headerType == 5L) break
                    pos = nextPos
                }
                return finalizeRar(raf, entries)
            } catch (error: Exception) {
                raf.close()
                throw error
            }
        }

        private fun finalizeRar(raf: RandomAccessFile, entries: List<RarEntry>): RarComicArchive {
            val imageEntries = entries
                .filter { isComicImagePath(it.name) }
                .sortedWith { a, b -> compareNaturalPaths(a.name, b.name) }
            if (imageEntries.isNotEmpty() && imageEntries.none { it.stored }) {
                throw CompressedRarUnsupportedException()
            }
            val comicInfo = entries.firstOrNull { it.name.substringAfterLast('/').equals("ComicInfo.xml", ignoreCase = true) }
            return RarComicArchive(raf, imageEntries, comicInfo)
        }
    }
}

internal fun parseComicInfoXml(stream: InputStream): ComicInfo {
    val parser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        setInput(stream, null)
    }
    var title = ""
    var writer = ""
    var penciller = ""
    var series = ""
    var seriesIndex = 0
    val tags = linkedSetOf<String>()
    var manga = ""
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType != XmlPullParser.START_TAG) continue
        when (parser.name.lowercase()) {
            "title" -> if (title.isEmpty()) title = parser.nextText().trim()
            "writer" -> if (writer.isEmpty()) writer = parser.nextText().trim()
            "penciller" -> if (penciller.isEmpty()) penciller = parser.nextText().trim()
            "series" -> if (series.isEmpty()) series = parser.nextText().trim()
            "number" -> if (seriesIndex == 0) {
                seriesIndex = parser.nextText().trim().toDoubleOrNull()?.roundToInt()?.coerceAtLeast(0) ?: 0
            }
            "manga" -> manga = parser.nextText().trim()
            "genre", "tags" -> {
                parser.nextText().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                    .forEach { if (tags.size < 8) tags.add(it.take(48)) }
            }
        }
    }
    val metadata = Metadata(
        title = title.take(512),
        author = writer.ifEmpty { penciller }.take(512),
        series = series.take(256),
        seriesIndex = seriesIndex,
        tags = tags.toList(),
    )
    return ComicInfo(metadata, manga.equals("YesAndRightToLeft", ignoreCase = true))
}

private fun decodeSampledBitmap(encoded: ByteArray, targetWidth: Int, targetHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply { inSampleSize = 1 }
    while (bounds.outWidth / (options.inSampleSize * 2) >= targetWidth.coerceAtLeast(1) &&
        bounds.outHeight / (options.inSampleSize * 2) >= targetHeight.coerceAtLeast(1)
    ) {
        options.inSampleSize *= 2
    }
    return BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)
}

internal fun computeComicContentBounds(bitmap: Bitmap?, fullPage: RectF): RectF {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return RectF(fullPage)
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    var left = w
    var top = h
    var right = -1
    var bottom = -1
    for (y in 0 until h step 2) {
        val row = y * w
        for (x in 0 until w step 2) {
            val px = pixels[row + x]
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            if (r < 245 || g < 245 || b < 245) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
    }
    if (right <= left || bottom <= top) return RectF(fullPage)
    val padX = (w * 0.02f).roundToInt()
    val padY = (h * 0.02f).roundToInt()
    val sx = fullPage.width() / w
    val sy = fullPage.height() / h
    return RectF(
        ((left - padX).coerceAtLeast(0)) * sx,
        ((top - padY).coerceAtLeast(0)) * sy,
        ((right + padX).coerceAtMost(w)) * sx,
        ((bottom + padY).coerceAtMost(h)) * sy,
    )
}

private fun isComicImagePath(path: String): Boolean {
    val clean = path.replace('\\', '/')
    if (clean.startsWith("__MACOSX/", ignoreCase = true)) return false
    val file = clean.substringAfterLast('/')
    if (file.startsWith(".")) return false
    val ext = file.substringAfterLast('.', "").lowercase()
    return ext in COMIC_IMAGE_EXTENSIONS
}

private fun compareNaturalPaths(a: String, b: String): Int {
    val pa = a.lowercase()
    val pb = b.lowercase()
    var ia = 0
    var ib = 0
    while (ia < pa.length && ib < pb.length) {
        val ca = pa[ia]
        val cb = pb[ib]
        if (ca.isDigit() && cb.isDigit()) {
            var ea = ia
            while (ea < pa.length && pa[ea].isDigit()) ea++
            var eb = ib
            while (eb < pb.length && pb[eb].isDigit()) eb++
            val na = pa.substring(ia, ea).trimStart('0')
            val nb = pb.substring(ib, eb).trimStart('0')
            if (na.length != nb.length) return na.length.compareTo(nb.length)
            val cmp = na.compareTo(nb)
            if (cmp != 0) return cmp
            ia = ea
            ib = eb
        } else {
            if (ca != cb) return ca.compareTo(cb)
            ia++
            ib++
        }
    }
    return pa.length.compareTo(pb.length)
}

private fun ByteArray.matchesPrefix(prefix: ByteArray): Boolean =
    size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

private fun le16(buf: ByteArray, off: Int): Int =
    (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

private fun le32(buf: ByteArray, off: Int): Long =
    (buf[off].toLong() and 0xFFL) or
        ((buf[off + 1].toLong() and 0xFFL) shl 8) or
        ((buf[off + 2].toLong() and 0xFFL) shl 16) or
        ((buf[off + 3].toLong() and 0xFFL) shl 24)

private fun readVint(raf: RandomAccessFile): Long? {
    var result = 0L
    var shift = 0
    repeat(10) {
        val next = raf.read()
        if (next < 0) return null
        result = result or ((next.toLong() and 0x7FL) shl shift)
        if ((next and 0x80) == 0) return result
        shift += 7
    }
    return null
}

private fun decodeRar4Name(buf: ByteArray, off: Int, len: Int, unicode: Boolean): String {
    if (!unicode) return String(buf, off, len, Charsets.UTF_8)
    var zero = -1
    for (i in 0 until len) {
        if (buf[off + i] == 0.toByte()) {
            zero = i
            break
        }
    }
    val end = if (zero > 0) zero else len
    return String(buf, off, end, Charsets.UTF_8)
}

private fun InputStream.readBytesLimit(limit: Int): ByteArray? {
    val buffer = ByteArray(16 * 1024)
    val out = java.io.ByteArrayOutputStream()
    var total = 0
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        if (total > limit) return null
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

private val COMIC_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val RAR4_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
private val RAR5_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024
private const val XML_LIMIT = 2 * 1024 * 1024L
