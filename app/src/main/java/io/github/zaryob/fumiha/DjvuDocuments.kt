package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.FixedPageDocument
import io.github.zaryob.fumiha.pdf.PageScratch
import io.github.zaryob.fumiha.pdf.PdfFrame
import io.github.zaryob.fumiha.pdf.PdfRaster
import io.github.zaryob.fumiha.pdf.PdfViewport
import io.github.zaryob.fumiha.pdf.READER_SEARCH_LIMIT
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.pdf.resolveViewportFrame

import android.graphics.Bitmap
import android.graphics.RectF
import android.util.LruCache
import io.github.zaryob.fumiha.djvu.DjvuFile
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/** A DjVu book shown with the same page viewer as PDFs and comics; its hidden text layer is searchable. */
internal class DjvuDocument private constructor(
    private val file: DjvuFile,
    private val ownedTempFile: File?,
) : FixedPageDocument {
    override val timeline = DocumentTimeline(
        file.pageCount,
        file.outline().filter { it.page in 1..file.pageCount && it.title.isNotBlank() }
            .map { DocumentChapter(it.title.trim().take(160), it.page) }.distinctBy { it.page },
        emptyList(),
    )
    private var closed = false
    private val frames = object : LruCache<PdfViewport, PdfFrame>(24 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val thumbnails = object : LruCache<PdfViewport, PdfFrame>(4 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val pageBounds = LruCache<Int, RectF>(128)
    private val scratch = PageScratch()

    override suspend fun render(viewport: PdfViewport): PdfFrame? = render(viewport, frames, trimMargins = true)

    override suspend fun thumbnail(page: Int): Bitmap? =
        render(PdfViewport(page, 192, 256, "fit", 1f, 0, 0), thumbnails, trimMargins = false)?.bitmap

    private suspend fun render(viewport: PdfViewport, cache: LruCache<PdfViewport, PdfFrame>, trimMargins: Boolean): PdfFrame? {
        val job = coroutineContext
        return synchronized(this) {
            job.ensureActive()
            if (closed) return@synchronized null
            cache.get(viewport)?.let { return@synchronized it }
            val index = viewport.page - 1
            if (index !in 0 until file.pageCount) return@synchronized null
            val info = file.pageInfo(index)
            if (info.width <= 0 || info.height <= 0) return@synchronized null
            val fullPage = RectF(0f, 0f, info.width.toFloat(), info.height.toFloat())
            val layout = resolveViewportFrame(
                viewport = viewport,
                fullPage = fullPage,
                trimMargins = trimMargins,
                cachedBounds = { pageBounds.get(viewport.page) },
                computeBounds = {
                    val sample = pageBitmap(index, 360f / maxOf(info.width, info.height))
                    try {
                        computeComicContentBounds(sample, fullPage).also { pageBounds.put(viewport.page, it) }
                    } finally {
                        sample.recycle()
                    }
                },
            )
            job.ensureActive()
            val scale = layout.scale * layout.density
            val left = (layout.area.left - layout.offsetX * layout.density).roundToInt()
            val top = (layout.area.top - layout.offsetY * layout.density).roundToInt()
            val width = layout.area.width().coerceAtLeast(1)
            val height = layout.area.height().coerceAtLeast(1)
            val pixels = file.render(index, scale, left, top, width, height)
            val bitmap = if (cache === frames) {
                scratch.take(width, height).let { surface ->
                    surface.setPixels(pixels, 0, width, 0, 0, width, height)
                    scratch.publish(surface)
                }
            } else Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            PdfFrame(
                viewport.page, bitmap, layout.rasterBounds, layout.maxX, layout.maxY, layout.scale,
                layout.offsetX, layout.offsetY, layout.region, fullPage.width(), fullPage.height(),
            ).also { cache.put(viewport, it) }
        }
    }

    private fun pageBitmap(index: Int, scale: Float): Bitmap {
        val info = file.pageInfo(index)
        val width = (info.width * scale).roundToInt().coerceAtLeast(1)
        val height = (info.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createBitmap(file.render(index, scale, 0, 0, width, height), width, height, Bitmap.Config.ARGB_8888)
    }

    override suspend fun renderForText(index: Int, edge: Int): PdfRaster? {
        val job = coroutineContext
        return synchronized(this) {
            job.ensureActive()
            if (closed || index - 1 !in 0 until file.pageCount) return@synchronized null
            val info = file.pageInfo(index - 1)
            PdfRaster(pageBitmap(index - 1, edge.toFloat() / maxOf(info.width, info.height)), info.width, info.height)
        }
    }

    /** Searches the hidden text layer; hits carry word boxes in page pixels. */
    suspend fun search(query: String): List<TextTarget> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val results = mutableListOf<TextTarget>()
        for (index in 0 until file.pageCount) {
            coroutineContext.ensureActive()
            val text = synchronized(this) { if (closed) null else file.pageText(index) } ?: continue
            var cursor = 0
            while (results.size < READER_SEARCH_LIMIT) {
                val hit = text.text.indexOf(needle, cursor, ignoreCase = true)
                if (hit < 0) break
                val end = hit + needle.length
                val boxes = text.words.filter { it.start < end && it.start + it.text.length > hit }
                    .map { RectF(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
                val context = text.text.substring((hit - 42).coerceAtLeast(0), (end + 48).coerceAtMost(text.text.length))
                    .replace(Regex("\\s+"), " ").trim()
                results += TextTarget(index + 1, context.ifBlank { needle }, boxes = boxes)
                cursor = end
            }
            if (results.size >= READER_SEARCH_LIMIT) break
        }
        return results
    }

    /** The page's hidden text, for read-aloud and quoting; empty for scans without a text layer. */
    fun pageText(page: Int): String = synchronized(this) {
        if (closed || page - 1 !in 0 until file.pageCount) "" else file.pageText(page - 1)?.text.orEmpty()
    }

    override fun trimMemory() = synchronized(this) {
        frames.evictAll()
        thumbnails.evictAll()
        scratch.release()
    }

    override fun close() {
        synchronized(this) {
            if (closed) return
            closed = true
            frames.evictAll()
            thumbnails.evictAll()
            scratch.release()
            file.close()
            ownedTempFile?.delete()
        }
    }

    companion object {
        fun openFile(file: File, deleteOnClose: Boolean): DjvuDocument {
            val djvu = try {
                DjvuFile(file)
            } catch (error: Exception) {
                if (deleteOnClose) file.delete()
                throw if (error is IOException) error else IOException(error)
            }
            if (djvu.pageCount == 0) {
                djvu.close()
                if (deleteOnClose) file.delete()
                throw IOException("DjVu document has no pages")
            }
            return DjvuDocument(djvu, file.takeIf { deleteOnClose })
        }
    }
}
