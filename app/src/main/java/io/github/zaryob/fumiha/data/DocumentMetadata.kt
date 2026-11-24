package io.github.zaryob.fumiha.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.ensureActive
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

internal data class Metadata(val title: String = "", val author: String = "", val pages: Int? = null)

internal class DocumentMetadata(private val resolver: ContentResolver, private val cache: File) {
    suspend fun read(uri: Uri, format: BookFormat): Metadata = when (format) {
        BookFormat.PDF -> withPdf(uri) { Metadata(pages = it.pageCount) }
        BookFormat.EPUB -> withEpub(uri) { archive ->
            val pkg = epubPackage(archive)
            Metadata(pkg.title, pkg.author)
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
        val revision = runCatching { Os.fstat(descriptor.fileDescriptor) }.getOrNull()?.takeIf {
            OsConstants.S_ISREG(it.st_mode) && it.st_mtime > 0 && it.st_size > 0
        }?.let { "${it.st_dev}:${it.st_ino}:${it.st_mtime}:${it.st_size}" }
        return try {
            OpenPdf(PdfRenderer(descriptor), revision = revision)
        } catch (_: IllegalArgumentException) {
            descriptor.close()
            val file = localCopy(uri)
            try {
                val local = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                try {
                    OpenPdf(PdfRenderer(local), file)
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

internal class OpenPdf(val renderer: PdfRenderer, private val copy: File? = null, val revision: String? = null) : Closeable {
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
