package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.zaryob.fumiha.engine.CUSTOM_TEMPLATE_PREFIX
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A paper the user brought. One made [forPage] is a page of a PDF turned into a notebook, and is not offered in the picker. */
typealias CustomPaperTemplate = io.github.zaryob.fumiha.prototype.reader.CustomPaperTemplate

/** A page of a PDF made into paper, and whether it lies on its side. */
data class PdfPagePaper(val paper: CustomPaperTemplate, val sideways: Boolean)

sealed interface CustomTemplateImportResult {
    data class Imported(val template: CustomPaperTemplate) : CustomTemplateImportResult
    data class NeedsPdfPageChoice(val uri: Uri, val displayName: String, val pageCount: Int) : CustomTemplateImportResult
    data object Failed : CustomTemplateImportResult
}

internal val LocalPickCustomTemplateFile = staticCompositionLocalOf<(((String) -> Unit) -> Unit)?> { null }

private const val TEMPLATE_WIDTH = 1500
private const val TEMPLATE_HEIGHT = 2000
private const val PAPER_BG_COLOR = 0xFFFAF8F4.toInt()
private const val TEMPLATE_CACHE_BYTES = 24 * 1024 * 1024
private const val THUMBNAIL_CACHE_BYTES = 12 * 1024 * 1024
private const val THUMBNAIL_SAMPLE = 4
/** The most pages of a PDF made into one notebook. */
internal const val PDF_NOTEBOOK_MAX_PAGES = io.github.zaryob.fumiha.prototype.reader.PDF_NOTEBOOK_MAX_PAGES
private val PDF_MAGIC = byteArrayOf('%'.code.toByte(), 'P'.code.toByte(), 'D'.code.toByte(), 'F'.code.toByte(), '-'.code.toByte())

internal class CustomPaperTemplateStore(
    private val context: Context,
    private val rootDir: File = File(context.filesDir, "templates"),
) {
    private val indexLock = Any()
    private val indexFile get() = File(rootDir, "index.json")

    private val bitmapCache = object : LruCache<String, Bitmap>(TEMPLATE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun list(): List<CustomPaperTemplate> = synchronized(indexLock) { readIndexLocked() }

    /** Small copies for cards and previews, so a screen full of them never crowds out the open page's paper. */
    private val thumbnailCache = object : LruCache<String, Bitmap>(THUMBNAIL_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private fun cache(thumbnail: Boolean) = if (thumbnail) thumbnailCache else bitmapCache

    /** Drops the decoded papers; the open page's is decoded again in the background when drawn. */
    fun trimMemory() {
        bitmapCache.evictAll()
        thumbnailCache.evictAll()
    }

    /** What is already in memory. Safe to call while drawing: it never touches a file. */
    fun cached(id: String, thumbnail: Boolean = false): Bitmap? = cache(thumbnail).get(id)?.takeIf { !it.isRecycled }

    /** Decodes the template unless it is in memory already; call this off the main thread. */
    fun load(id: String, thumbnail: Boolean = false): Bitmap? {
        val target = pngFile(id) ?: return null
        cached(id, thumbnail)?.let { return it }
        if (!target.isFile) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (thumbnail) inSampleSize = THUMBNAIL_SAMPLE
        }
        val decoded = runCatching { BitmapFactory.decodeFile(target.absolutePath, opts) }.getOrNull() ?: return null
        cache(thumbnail).put(id, decoded)
        return decoded
    }

    fun bitmap(id: String): Bitmap? = load(id)

    suspend fun inspectOrImport(uri: Uri): CustomTemplateImportResult = withContext(Dispatchers.IO) {
        try {
            val rawName = queryDisplayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            val displayName = stripExtension(rawName).ifEmpty { context.getString(io.github.zaryob.fumiha.prototype.ui.R.string.paper_tpl_custom) }
            if (isPdfUri(uri, rawName)) {
                val pfd = openPdfDescriptor(uri) ?: return@withContext CustomTemplateImportResult.Failed
                pfd.use { descriptor ->
                    val renderer = PdfRenderer(descriptor)
                    try {
                        val pageCount = renderer.pageCount
                        when {
                            pageCount < 1 -> CustomTemplateImportResult.Failed
                            pageCount == 1 -> {
                                val rendered = renderPdfPageToTemplateBitmap(renderer, 0)
                                val saved = persistTemplateBitmap(rendered, displayName)
                                CustomTemplateImportResult.Imported(saved)
                            }
                            else -> CustomTemplateImportResult.NeedsPdfPageChoice(uri, displayName, pageCount)
                        }
                    } finally {
                        renderer.close()
                    }
                }
            } else {
                val rendered = decodeImageToTemplateBitmap(uri) ?: return@withContext CustomTemplateImportResult.Failed
                val saved = persistTemplateBitmap(rendered, displayName)
                CustomTemplateImportResult.Imported(saved)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            CustomTemplateImportResult.Failed
        }
    }

    suspend fun importPdfPage(uri: Uri, displayName: String, pageIndex: Int): CustomPaperTemplate? = withContext(Dispatchers.IO) {
        try {
            val pfd = openPdfDescriptor(uri) ?: return@withContext null
            pfd.use { descriptor ->
                val renderer = PdfRenderer(descriptor)
                try {
                    if (pageIndex !in 0 until renderer.pageCount) return@withContext null
                    val rendered = renderPdfPageToTemplateBitmap(renderer, pageIndex)
                    val cleanName = displayName.trim().ifEmpty {
                        val fallback = queryDisplayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
                        stripExtension(fallback).ifEmpty { context.getString(io.github.zaryob.fumiha.prototype.ui.R.string.paper_tpl_custom) }
                    }
                    persistTemplateBitmap(rendered, cleanName)
                } finally {
                    renderer.close()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Makes every page of a PDF, up to [PDF_NOTEBOOK_MAX_PAGES], a paper of its own for a page of a
     * notebook, in order. [onProgress] hears how many are done. Null if the file cannot be read.
     */
    suspend fun importPdfPages(uri: Uri, displayName: String, onProgress: (Int) -> Unit = {}): List<PdfPagePaper>? =
        withContext(Dispatchers.IO) {
            val made = mutableListOf<PdfPagePaper>()
            try {
                val pfd = openPdfDescriptor(uri) ?: return@withContext null
                pfd.use { descriptor ->
                    val renderer = PdfRenderer(descriptor)
                    try {
                        val count = min(renderer.pageCount, PDF_NOTEBOOK_MAX_PAGES)
                        for (index in 0 until count) {
                            // A page wider than it is tall keeps its shape, on a page turned on its side.
                            val rendered = renderPdfPageToTemplateBitmap(renderer, index, keepSideways = true)
                            val sideways = rendered.width > rendered.height
                            made += PdfPagePaper(persistTemplateBitmap(rendered, "$displayName · ${index + 1}", forPage = true), sideways)
                            rendered.recycle()
                            onProgress(index + 1)
                        }
                    } finally {
                        renderer.close()
                    }
                }
                made.takeIf { it.isNotEmpty() }
            } catch (e: Exception) {
                // Half a notebook is no use: what was made is taken away again.
                forgetPagePapers(made.mapTo(HashSet()) { it.paper.id })
                if (e is CancellationException) throw e
                null
            }
        }

    /** Deletes the papers among [ids] that were made for pages, once the notebook they belonged to is gone. */
    suspend fun deletePagePapers(ids: Set<String>) = withContext(Dispatchers.IO) { forgetPagePapers(ids) }

    /**
     * Deletes the papers made for pages that no page stands on any more, such as one whose page was
     * given other paper or taken out. Only those made before [madeBefore] go, so a PDF being made
     * into a notebook right now keeps the pages it has not stored yet.
     */
    suspend fun sweepPagePapers(inUse: Set<String>, madeBefore: Long) = withContext(Dispatchers.IO) {
        val unused = list().filter { it.forPage && it.createdAt < madeBefore && it.id !in inUse }
        forgetPagePapers(unused.mapTo(HashSet()) { it.id })
    }

    private fun forgetPagePapers(ids: Set<String>) {
        if (ids.isEmpty()) return
        val gone = synchronized(indexLock) {
            val entries = readIndexLocked()
            val gone = entries.filter { it.forPage && it.id in ids }.map { it.id }.toSet()
            if (gone.isNotEmpty()) writeIndexLocked(entries.filterNot { it.id in gone })
            gone
        }
        gone.forEach { id ->
            bitmapCache.remove(id)
            thumbnailCache.remove(id)
            pngFile(id)?.delete()
        }
    }

    suspend fun renderPdfPageThumbnail(uri: Uri, pageIndex: Int, maxWidth: Int = 300): Bitmap? = withContext(Dispatchers.IO) {
        if (maxWidth <= 0) return@withContext null
        try {
            val pfd = openPdfDescriptor(uri) ?: return@withContext null
            pfd.use { descriptor ->
                val renderer = PdfRenderer(descriptor)
                try {
                    if (pageIndex !in 0 until renderer.pageCount) return@withContext null
                    val page = renderer.openPage(pageIndex)
                    try {
                        val pw = page.width.coerceAtLeast(1)
                        val ph = page.height.coerceAtLeast(1)
                        val maxHeight = (maxWidth * 4).coerceAtLeast(1)
                        val fit = min(maxWidth.toFloat() / pw.toFloat(), maxHeight.toFloat() / ph.toFloat())
                        val thumbW = (pw * fit).roundToInt().coerceAtLeast(1)
                        val thumbH = (ph * fit).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    } finally {
                        page.close()
                    }
                } finally {
                    renderer.close()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        if (!isCustomTemplateId(id)) return@withContext
        synchronized(indexLock) {
            if (indexFile.exists()) {
                val updated = readIndexLocked().filterNot { it.id == id }
                writeIndexLocked(updated)
            }
        }
        bitmapCache.remove(id)
        thumbnailCache.remove(id)
        pngFile(id)?.delete()
        Unit
    }

    private fun renderPdfPageToTemplateBitmap(renderer: PdfRenderer, pageIndex: Int, keepSideways: Boolean = false): Bitmap {
        val page = renderer.openPage(pageIndex)
        try {
            val pw = page.width.coerceAtLeast(1).toFloat()
            val ph = page.height.coerceAtLeast(1).toFloat()
            val sideways = keepSideways && pw > ph
            val outWidth = if (sideways) TEMPLATE_HEIGHT else TEMPLATE_WIDTH
            val outHeight = if (sideways) TEMPLATE_WIDTH else TEMPLATE_HEIGHT
            val scale = min(outWidth / pw, outHeight / ph)
            val dstW = pw * scale
            val dstH = ph * scale
            val left = (outWidth - dstW) / 2f
            val top = (outHeight - dstH) / 2f
            val matrix = Matrix().apply {
                postScale(scale, scale)
                postTranslate(left, top)
            }
            val clip = Rect(
                left.roundToInt().coerceIn(0, outWidth),
                top.roundToInt().coerceIn(0, outHeight),
                (left + dstW).roundToInt().coerceIn(0, outWidth),
                (top + dstH).roundToInt().coerceIn(0, outHeight),
            )
            val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            output.eraseColor(Color.WHITE)
            page.render(output, clip, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return output
        } finally {
            page.close()
        }
    }

    private fun decodeImageToTemplateBitmap(uri: Uri): Bitmap? {
        val orientation = runCatching {
            openStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = openStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        val rotatedW = if (swapped) bounds.outHeight else bounds.outWidth
        val rotatedH = if (swapped) bounds.outWidth else bounds.outHeight

        var sampleSize = 1
        while (rotatedW / (sampleSize * 2) >= TEMPLATE_WIDTH && rotatedH / (sampleSize * 2) >= TEMPLATE_HEIGHT) {
            sampleSize *= 2
        }
        while (max(bounds.outWidth, bounds.outHeight) / sampleSize > 4096) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = openStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) } ?: return null
        val oriented = applyExifOrientation(decoded, orientation)

        val output = Bitmap.createBitmap(TEMPLATE_WIDTH, TEMPLATE_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(PAPER_BG_COLOR)
        val fit = min(TEMPLATE_WIDTH.toFloat() / oriented.width, TEMPLATE_HEIGHT.toFloat() / oriented.height)
        val dstW = oriented.width * fit
        val dstH = oriented.height * fit
        val left = (TEMPLATE_WIDTH - dstW) / 2f
        val top = (TEMPLATE_HEIGHT - dstH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(oriented, null, RectF(left, top, left + dstW, top + dstH), paint)
        if (oriented !== output) oriented.recycle()
        return output
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            else -> return source
        }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    private fun persistTemplateBitmap(bmp: Bitmap, name: String, forPage: Boolean = false): CustomPaperTemplate {
        val uuid = UUID.randomUUID().toString()
        val id = "$CUSTOM_TEMPLATE_PREFIX$uuid"
        rootDir.mkdirs()
        val tmpPng = File(rootDir, "$uuid.png.tmp")
        val finalPng = File(rootDir, "$uuid.png")
        try {
            tmpPng.outputStream().use { out ->
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IOException("Failed to compress template PNG")
                }
            }
            Files.move(tmpPng.toPath(), finalPng.toPath(), StandardCopyOption.REPLACE_EXISTING)
            val created = CustomPaperTemplate(
                id = id,
                name = name,
                createdAt = System.currentTimeMillis(),
                forPage = forPage,
            )
            synchronized(indexLock) {
                val updated = readIndexLocked() + created
                writeIndexLocked(updated)
            }
            // The pages of a PDF are many; they are read back as each is drawn.
            if (!forPage) bitmapCache.put(id, bmp)
            return created
        } catch (e: Exception) {
            tmpPng.delete()
            finalPng.delete()
            throw e
        }
    }

    private fun readIndexLocked(): List<CustomPaperTemplate> {
        if (!indexFile.isFile) return emptyList()
        val array = runCatching { JSONArray(indexFile.readText()) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                val createdAt = obj.optLong("createdAt", 0L)
                if (isCustomTemplateId(id) && name.isNotEmpty() && pngFile(id)?.isFile == true) {
                    add(CustomPaperTemplate(id = id, name = name, createdAt = createdAt, forPage = obj.optBoolean("forPage", false)))
                }
            }
        }
    }

    private fun writeIndexLocked(entries: List<CustomPaperTemplate>) {
        rootDir.mkdirs()
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("name", entry.name)
                    .put("createdAt", entry.createdAt)
                    .apply { if (entry.forPage) put("forPage", true) },
            )
        }
        val tmp = File(rootDir, "index.json.tmp")
        tmp.writeText(array.toString())
        Files.move(tmp.toPath(), indexFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun pngFile(id: String): File? {
        if (!isCustomTemplateId(id)) return null
        val uuid = id.removePrefix(CUSTOM_TEMPLATE_PREFIX)
        if (uuid.isEmpty() || '/' in uuid || '\\' in uuid || uuid == "." || uuid == "..") return null
        return File(rootDir, "$uuid.png")
    }

    private fun isPdfUri(uri: Uri, rawName: String): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (mime.equals("application/pdf", ignoreCase = true)) return true
        if (rawName.endsWith(".pdf", ignoreCase = true)) return true
        return hasPdfHeader(uri)
    }

    private fun hasPdfHeader(uri: Uri): Boolean = runCatching {
        openStream(uri)?.use { stream ->
            val header = ByteArray(PDF_MAGIC.size)
            var offset = 0
            while (offset < header.size) {
                val read = stream.read(header, offset, header.size - offset)
                if (read <= 0) return@use false
                offset += read
            }
            header.contentEquals(PDF_MAGIC)
        } ?: false
    }.getOrDefault(false)

    private fun openStream(uri: Uri): InputStream? =
        if (uri.scheme == "file") {
            uri.path?.let(::File)?.takeIf(File::isFile)?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun openPdfDescriptor(uri: Uri): ParcelFileDescriptor? =
        if (uri.scheme == "file") {
            val file = uri.path?.let(::File)?.takeIf(File::isFile) ?: return null
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            context.contentResolver.openFileDescriptor(uri, "r")
        }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment?.substringAfterLast('/')
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun stripExtension(fileName: String): String {
        val clean = fileName.substringAfterLast('/').trim()
        val dot = clean.lastIndexOf('.')
        return (if (dot > 0) clean.substring(0, dot) else clean).trim()
    }
}
