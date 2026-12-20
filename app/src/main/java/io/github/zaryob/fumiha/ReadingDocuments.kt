package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import io.github.zaryob.fumiha.data.DocumentMetadata
import io.github.zaryob.fumiha.data.OpenPdf
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import java.io.Closeable
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.epub.layoutOf
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.r2.shared.publication.services.content.content
import org.readium.r2.shared.publication.services.PositionsService
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.positionsServiceFactory
import org.readium.r2.shared.publication.services.search.StringSearchService
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.publication.services.search.searchServiceFactory
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpError
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.epub.EpubParser

internal sealed interface ReadingDocument : Closeable {
    val timeline: DocumentTimeline
}

internal sealed interface FixedPageDocument : ReadingDocument {
    /** Whether the book says of itself that its next page lies to the left, as a manga does. */
    val rightToLeft: Boolean get() = false

    suspend fun render(viewport: PdfViewport): PdfFrame?
    suspend fun thumbnail(page: Int): Bitmap?
    suspend fun renderForText(index: Int, edge: Int = 2160): PdfRaster?

    /**
     * Lets go of the pages kept for going back and forth, when the system asks for memory. A page on
     * screen is held by what draws it and is not recycled, so dropping it from here is safe.
     */
    fun trimMemory()
}

internal data class ResolvedViewportFrame(
    val region: RectF,
    val scale: Float,
    val maxX: Int,
    val maxY: Int,
    val density: Float,
    val clip: Rect,
    val area: Rect,
    val offsetX: Float,
    val offsetY: Float,
    val rasterBounds: RectF,
)

internal fun resolveViewportFrame(
    viewport: PdfViewport,
    fullPage: RectF,
    trimMargins: Boolean,
    cachedBounds: () -> RectF?,
    computeBounds: () -> RectF,
    computeSplitBounds: ((halfIndex: Int, rtl: Boolean) -> RectF)? = null,
): ResolvedViewportFrame {
    val manualRegion = viewport.cropRect.takeIf { it.isNotEmpty() }
        ?.let { parseNormalizedRegion(it, fullPage.width(), fullPage.height()) }
    val customRegion = if (viewport.layout == "custom") {
        viewport.customRegions.getOrNull(viewport.column)
            ?.let { parseNormalizedRegion(it, fullPage.width(), fullPage.height()) }
    } else null
    val region = when (viewport.layout) {
        "page" -> RectF(fullPage)
        "custom" -> RectF(customRegion ?: fullPage)
        "columns" -> {
            val detected = viewport.columnRegions.getOrNull(viewport.column)
                ?.let { parseNormalizedRegion(it, fullPage.width(), fullPage.height()) }
            if (detected != null) {
                RectF(detected)
            } else {
                val fallback = RectF(manualRegion ?: cachedBounds() ?: computeBounds())
                val center = fallback.centerX()
                if (viewport.column == 0) fallback.right = center else fallback.left = center
                fallback
            }
        }
        "comic" -> {
            val base = RectF(cachedBounds() ?: computeBounds())
            if (fullPage.width() > fullPage.height() * 1.05f) {
                val center = base.centerX()
                if (viewport.column % 2 == 0) base.left = center else base.right = center
            }
            base
        }
        "split" -> {
            if (computeSplitBounds != null) {
                computeSplitBounds(viewport.column, viewport.splitRtl)
            } else {
                val base = RectF(cachedBounds() ?: computeBounds())
                if (PdfSpreadSplit.isSpreadPage(fullPage.width(), fullPage.height())) {
                    val center = base.centerX()
                    val wantRight = (viewport.column % 2 == 1) xor viewport.splitRtl
                    if (wantRight) base.left = center else base.right = center
                }
                base
            }
        }
        else -> RectF(manualRegion ?: cachedBounds() ?: computeBounds())
    }
    val width = viewport.width.toFloat()
    val height = viewport.height.toFloat()
    val widthScale = width / region.width()
    val fit = min(widthScale, height / region.height())
    val scale = when (viewport.mode) {
        "width" -> widthScale
        "manual" -> fit * viewport.zoom
        else -> if (viewport.layout == "columns") widthScale else fit
    }
    val contentWidth = region.width() * scale
    val contentHeight = region.height() * scale
    val maxX = (contentWidth - width).roundToInt().coerceAtLeast(0)
    val maxY = (contentHeight - height).roundToInt().coerceAtLeast(0)
    val x = if (maxX == 0) (width - contentWidth) / 2 else -viewport.panX.coerceIn(0, maxX).toFloat()
    val y = if (maxY == 0) (height - contentHeight) / 2 else -viewport.panY.coerceIn(0, maxY).toFloat()
    val density = min(1f, sqrt(viewport.pixelBudget / (width * height)))
    val rasterWidth = (width * density).roundToInt().coerceAtLeast(1)
    val rasterHeight = (height * density).roundToInt().coerceAtLeast(1)
    val clip = Rect(
        floor(x * density).toInt().coerceIn(0, rasterWidth - 1),
        floor(y * density).toInt().coerceIn(0, rasterHeight - 1),
        ceil((x + contentWidth) * density).toInt().coerceIn(1, rasterWidth),
        ceil((y + contentHeight) * density).toInt().coerceIn(1, rasterHeight),
    )
    val area = if (trimMargins) clip else Rect(0, 0, rasterWidth, rasterHeight)
    val offsetX = x - region.left * scale
    val offsetY = y - region.top * scale
    val rasterBounds = RectF(
        area.left.toFloat() / rasterWidth,
        area.top.toFloat() / rasterHeight,
        area.right.toFloat() / rasterWidth,
        area.bottom.toFloat() / rasterHeight,
    )
    return ResolvedViewportFrame(region, scale, maxX, maxY, density, clip, area, offsetX, offsetY, rasterBounds)
}

internal data class PdfViewport(
    val page: Int,
    val width: Int,
    val height: Int,
    val mode: String,
    val zoom: Float,
    val panX: Int,
    val panY: Int,
    val layout: String = "page",
    val column: Int = 0,
    val pixelBudget: Int = PDF_PIXEL_BUDGET,
    val cropRect: String = "",
    val customRegions: List<String> = emptyList(),
    val columnRegions: List<String> = emptyList(),
    val splitRtl: Boolean = false,
)

internal const val PDF_PIXEL_BUDGET = 4_000_000

internal data class PdfFrame(
    val page: Int,
    val bitmap: Bitmap,
    val rasterBounds: RectF,
    val maxPanX: Int,
    val maxPanY: Int,
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val region: RectF,
    val pageWidth: Float,
    val pageHeight: Float,
    /** Four bytes a pixel wherever the picture lives: a GPU copy reports its padded rows instead. */
    val byteCount: Int = bitmap.width * bitmap.height * 4,
)

/**
 * One drawing surface a document renders its pages into before they move to graphics memory, so a
 * page turn does not set aside a new screen-sized bitmap (about 18 MB on a large E Ink panel) that
 * lingers until the next collection. Only used under the document's own lock.
 *
 * A published page lives once, on the GPU, instead of once in the app's memory and again as the
 * texture drawn from it, and its upload happens here, off the main thread, rather than in the frame
 * that first shows it. Its pixels can no longer be read, so only pictures that are only drawn take
 * this path.
 */
internal class PageScratch {
    private var bitmap: Bitmap? = null

    /** A white surface of this size, reused while pages keep the same size. */
    fun take(width: Int, height: Int): Bitmap {
        val current = bitmap?.takeIf { !it.isRecycled && it.width == width && it.height == height }
        val surface = current ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            bitmap?.recycle()
            bitmap = it
        }
        surface.eraseColor(Color.WHITE)
        return surface
    }

    /** The page drawn on [surface] as a picture of its own, in graphics memory when it can be. */
    fun publish(surface: Bitmap): Bitmap =
        runCatching { surface.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: surface.copy(Bitmap.Config.ARGB_8888, false)

    fun release() {
        bitmap?.recycle()
        bitmap = null
    }
}

internal data class TextTarget(
    val page: Int,
    val text: String,
    val locator: String? = null,
    val boxes: List<RectF> = emptyList(),
)

internal fun PageBox.rect() = RectF(left, top, right, bottom)
internal fun RectF.pageBox() = PageBox(left, top, right, bottom)

internal data class PdfRaster(val bitmap: Bitmap, val width: Int, val height: Int)

internal const val READER_SEARCH_LIMIT = 120

internal class PdfDocument private constructor(
    private val source: OpenPdf,
    outline: List<PdfOutlineEntry>,
    override val rightToLeft: Boolean,
) : FixedPageDocument {
    val sourceStamp get() = source.stamp
    val sessionCacheKey by lazy { java.util.UUID.randomUUID().toString() }
    override val timeline = DocumentTimeline(
        source.renderer.pageCount,
        pdfChapters(outline, source.renderer.pageCount),
        emptyList(),
        pdfSections(outline, source.renderer.pageCount),
    )
    private var closed = false

    /** Gives the words before Android 15; there the renderer only draws. */
    private val pdfium = if (PdfiumText.needed) PdfiumText(source.reopen) else null
    private val frames = object : LruCache<PdfViewport, PdfFrame>(24 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val thumbnails = object : LruCache<PdfViewport, PdfFrame>(4 * 1024 * 1024) {
        override fun sizeOf(key: PdfViewport, value: PdfFrame) = value.byteCount
    }
    private val pageBounds = LruCache<Int, RectF>(128)
    private val splitBounds = LruCache<Triple<Int, Int, Boolean>, RectF>(128)
    private val figures = object : LruCache<Pair<Int, PageBox>, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: Pair<Int, PageBox>, value: Bitmap) = value.allocationByteCount
    }
    private val scratch = PageScratch()

    override suspend fun render(viewport: PdfViewport): PdfFrame? = render(viewport, frames, trimMargins = true)

    override suspend fun thumbnail(page: Int): Bitmap? =
        render(PdfViewport(page, 192, 256, "fit", 1f, 0, 0), thumbnails, trimMargins = false)?.bitmap

    private suspend fun render(
        viewport: PdfViewport, cache: LruCache<PdfViewport, PdfFrame>, trimMargins: Boolean,
    ): PdfFrame? = withActiveRenderer {
        if (closed) return@withActiveRenderer null
        cache.get(viewport)?.let { return@withActiveRenderer it }
        source.renderer.openPage(viewport.page - 1).use { page ->
            val fullPage = RectF(0f, 0f, page.width.toFloat(), page.height.toFloat())
            val layout = resolveViewportFrame(
                viewport = viewport,
                fullPage = fullPage,
                trimMargins = trimMargins,
                cachedBounds = { pageBounds.get(viewport.page) },
                computeBounds = { page.contentBounds().also { pageBounds.put(viewport.page, it) } },
                computeSplitBounds = { halfIndex, rtl ->
                    val normalizedHalf = halfIndex % 2
                    splitBounds.get(Triple(viewport.page, normalizedHalf, rtl)) ?: run {
                        val (pixels, sw, sh) = page.renderSample()
                        val half0 = PdfSpreadSplit.splitHalfBounds(pixels, sw, sh, fullPage.width(), fullPage.height(), 0, rtl)
                        val half1 = PdfSpreadSplit.splitHalfBounds(pixels, sw, sh, fullPage.width(), fullPage.height(), 1, rtl)
                        val r0 = RectF(half0.left, half0.top, half0.right, half0.bottom)
                        val r1 = RectF(half1.left, half1.top, half1.right, half1.bottom)
                        splitBounds.put(Triple(viewport.page, 0, rtl), r0)
                        splitBounds.put(Triple(viewport.page, 1, rtl), r1)
                        if (normalizedHalf == 0) r0 else r1
                    }
                },
            )
            val matrix = Matrix().apply {
                setScale(layout.scale * layout.density, layout.scale * layout.density)
                postTranslate(layout.offsetX * layout.density - layout.area.left, layout.offsetY * layout.density - layout.area.top)
            }
            val display = cache === frames
            val bitmap = if (display) scratch.take(layout.area.width(), layout.area.height())
            else Bitmap.createBitmap(layout.area.width(), layout.area.height(), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            try {
                page.render(bitmap, if (trimMargins) null else layout.clip, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            } catch (error: Exception) {
                if (!display) bitmap.recycle()
                throw error
            }
            PdfFrame(
                viewport.page, if (display) scratch.publish(bitmap) else bitmap,
                layout.rasterBounds, layout.maxX, layout.maxY, layout.scale,
                layout.offsetX, layout.offsetY, layout.region, page.width.toFloat(), page.height.toFloat(),
            )
        }.also { cache.put(viewport, it) }
    }

    suspend fun search(query: String): List<TextTarget> {
        val results = mutableListOf<TextTarget>()
        for (page in 1..timeline.pages) {
            val limit = READER_SEARCH_LIMIT - results.size
            results += if (pdfium != null) {
                coroutineContext.ensureActive()
                if (!pdfium.mayHold(page, query)) continue
                val layout = pdfium.layout(page)?.takeIf { it.hasReadableText() } ?: continue
                // Looked for as in recognized text, which finds a word broken at a line's end too.
                PdfPageText(layout.width, layout.height, orderPdfText(layout), recognized = true).findText(page, query, limit)
            } else if (Build.VERSION.SDK_INT >= 35) searchPage(page, query, limit) else return emptyList()
            if (results.size == READER_SEARCH_LIMIT) break
        }
        return results
    }

    @RequiresApi(35)
    private suspend fun searchPage(index: Int, query: String, limit: Int): List<TextTarget> = withActiveRenderer {
        if (closed) return@withActiveRenderer emptyList()
        source.renderer.openPage(index - 1).use { page ->
            val matches = page.searchText(query).take(limit)
            if (matches.isEmpty()) return@use emptyList()
            val text = page.textContents.joinToString(" ") { it.text }
            matches.map { match ->
                val offset = match.textStartIndex.coerceIn(0, text.length)
                val context = text.substring((offset - 42).coerceAtLeast(0), (offset + query.length + 48).coerceAtMost(text.length))
                TextTarget(index, context.ifBlank { query }, boxes = match.bounds.map(::RectF))
            }
        }
    }

    private suspend inline fun <T> withActiveRenderer(action: () -> T): T {
        val context = coroutineContext
        return synchronized(this) {
            // A viewport or search can be cancelled while waiting for another page operation.
            context.ensureActive()
            action()
        }
    }

    fun select(index: Int, from: Point, to: Point): TextTarget? {
        if (pdfium == null) return if (Build.VERSION.SDK_INT >= 35) selectNative(index, from, to) else null
        val words = pdfium.layout(index)?.takeIf { it.hasReadableText() }
            ?.passage(from.x.toFloat() to from.y.toFloat(), to.x.toFloat() to to.y.toFloat()) ?: return null
        return TextTarget(index, words.joinToString(" ") { it.text }, boxes = words.map { it.bounds.rect() })
    }

    @RequiresApi(35)
    @Synchronized
    private fun selectNative(index: Int, from: Point, to: Point): TextTarget? {
        if (closed) return null
        return source.renderer.openPage(index - 1).use { page ->
            val selected = runCatching { page.selectContent(SelectionBoundary(from), SelectionBoundary(to)) }
                .getOrNull()?.selectedTextContents.orEmpty()
            val content = selected.filter { it.text.isNotBlank() }.ifEmpty {
                val bounds = RectF(minOf(from.x, to.x) - 6f, minOf(from.y, to.y) - 6f,
                    maxOf(from.x, to.x) + 6f, maxOf(from.y, to.y) + 6f)
                page.textContents.filter { item -> item.text.isNotBlank() && item.bounds.any { RectF.intersects(it, bounds) } }
            }
            val text = content.joinToString(" ") { it.text }.trim()
            if (text.isBlank()) return@use null
            TextTarget(index, text, boxes = content.flatMap { item -> item.bounds.map(::RectF) })
        }
    }

    suspend fun wordsUnder(index: Int, mark: PdfInkMark): List<PdfTextWord> = wordsAt(index, mark::covers)

    suspend fun wordsUnder(index: Int, marks: List<PdfInkMark>): List<PdfTextWord> =
        wordsAt(index) { box -> marks.any { it.covers(box) } }

    suspend fun wordAt(index: Int, point: Point): TextTarget? {
        val word = wordsAt(index) { box ->
            point.x.toFloat() in box.left..box.right && point.y.toFloat() in box.top..box.bottom
        }.firstOrNull() ?: return null
        return TextTarget(index, word.text, boxes = listOf(word.bounds.rect()))
    }

    private suspend fun wordsAt(index: Int, contains: (PageBox) -> Boolean): List<PdfTextWord> = when {
        pdfium != null -> pdfium.layout(index)?.takeIf { it.hasReadableText() }?.lines?.flatMap { line -> line.words.filter { contains(it.bounds) } }.orEmpty()
        Build.VERSION.SDK_INT >= 35 -> nativeWordsAt(index, contains)
        else -> emptyList()
    }

    @RequiresApi(35)
    private suspend fun nativeWordsAt(index: Int, contains: (PageBox) -> Boolean): List<PdfTextWord> = withActiveRenderer {
        if (closed) return@withActiveRenderer emptyList()
        val job = coroutineContext
        source.renderer.openPage(index - 1).use { page ->
            val candidates = page.textContents.asSequence()
                .filter { part ->
                    val bounds = part.bounds.filterNot { it.isEmpty }
                    bounds.isEmpty() || bounds.any { contains(it.pageBox()) }
                }
                .flatMap { it.text.splitToSequence(Regex("\\s+")) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(400)
            val words = mutableMapOf<Int, PdfTextWord>()
            for (term in candidates) {
                job.ensureActive()
                for (match in page.searchText(term)) {
                    val box = match.bounds.map { it.pageBox() }.reduceOrNull(PageBox::union) ?: continue
                    if (!contains(box)) continue
                    val previous = words[match.textStartIndex]
                    if (previous == null || previous.text.length < term.length) {
                        words[match.textStartIndex] = PdfTextWord(term, box)
                    }
                }
            }
            var coveredEnd = -1
            words.toSortedMap().mapNotNull { (at, word) ->
                if (at < coveredEnd) null
                else word.also { coveredEnd = at + word.text.length }
            }
        }
    }

    /** The page's own text, or null when it has none to be read. */
    suspend fun embeddedLayout(index: Int): PdfTextLayout? = when {
        pdfium != null -> pdfium.layout(index)
        Build.VERSION.SDK_INT >= 35 -> nativeLayout(index)
        else -> null
    }

    @RequiresApi(35)
    private suspend fun nativeLayout(index: Int): PdfTextLayout? = withActiveRenderer {
        if (closed) return@withActiveRenderer null
        source.renderer.openPage(index - 1).use { page ->
            val lookups = mutableMapOf<String, ArrayDeque<PageBox>>()
            val lines = page.textContents.flatMap { content ->
                val text = content.text.lines().map(String::trim).filter(String::isNotEmpty)
                val boxes = content.bounds.filterNot { it.isEmpty }.map { it.pageBox() }
                when {
                    text.isEmpty() -> emptyList()
                    text.size == 1 && boxes.isNotEmpty() -> listOf(PdfTextLine(text.single(), boxes.reduce(PageBox::union)))
                    text.size == boxes.size -> text.zip(boxes) { line, box -> PdfTextLine(line, box) }
                    else -> {
                        val paragraphBox = boxes.reduceOrNull(PageBox::union)
                        val maxLineHeight = paragraphBox?.let { (it.height / text.size) * 1.9f }
                        val estimated = paragraphBox?.let { subdivideParagraphBox(text, it) }
                        text.mapIndexed { lineIdx, line ->
                            val candidates = lookups.getOrPut(line) {
                                ArrayDeque(page.searchText(line).sortedBy { it.textStartIndex }.mapNotNull { occurrence ->
                                    occurrence.bounds.filterNot { it.isEmpty }.map { it.pageBox() }.reduceOrNull(PageBox::union)
                                })
                            }
                            val matched = candidates.removeFirstOrNull()?.takeIf { box ->
                                maxLineHeight == null || box.height <= maxLineHeight
                            }
                            PdfTextLine(line, matched ?: estimated?.getOrNull(lineIdx)?.bounds)
                        }
                    }
                }
            }
            PdfTextLayout(page.width, page.height, lines)
        }
    }

    suspend fun splitEmbeddedColumns(index: Int, layout: PdfTextLayout, gaps: Map<Int, PdfRowGap>): PdfTextLayout = when {
        pdfium != null -> layout.splitAtGaps(gaps)
        Build.VERSION.SDK_INT >= 35 -> splitNativeColumns(index, layout, gaps)
        else -> layout
    }

    @RequiresApi(35)
    private suspend fun splitNativeColumns(
        index: Int, layout: PdfTextLayout, gaps: Map<Int, PdfRowGap>,
    ): PdfTextLayout = withActiveRenderer {
        if (closed || gaps.isEmpty()) return@withActiveRenderer layout
        val context = coroutineContext
        source.renderer.openPage(index - 1).use { page ->
            val lines = layout.lines.flatMapIndexed { i, line ->
                val gap = gaps[i]
                val row = line.bounds
                if (gap == null || row == null) return@flatMapIndexed listOf(line)
                context.ensureActive()
                fun find(part: String): PageBox? = page.searchText(part).asSequence().mapNotNull { hit ->
                    hit.bounds.map { it.pageBox() }.reduceOrNull(PageBox::union)
                }.firstOrNull { it.top < row.bottom && it.bottom > row.top && it.left >= row.left - 3f && it.right <= row.right + 3f }
                val estimated = line.text.length * gap.textFraction
                val words = line.text.indices.filter { it > 0 && !line.text[it - 1].isWhitespace() && line.text[it].isWhitespace() }
                    .sortedBy { kotlin.math.abs(it - estimated) }.take(5)
                words.firstNotNullOfOrNull { cut ->
                    val left = line.text.substring(0, cut)
                    val right = line.text.substring(cut).trim()
                    val leftBounds = find(left) ?: return@firstNotNullOfOrNull null
                    if (leftBounds.right > gap.left + 5f) return@firstNotNullOfOrNull null
                    val rightBounds = find(right) ?: return@firstNotNullOfOrNull null
                    if (rightBounds.left < gap.right - 5f) return@firstNotNullOfOrNull null
                    listOf(PdfTextLine(left, leftBounds), PdfTextLine(right, rightBounds))
                } ?: listOf(line)
            }
            layout.copy(lines = lines)
        }
    }

    override suspend fun renderForText(index: Int, edge: Int): PdfRaster? = withActiveRenderer {
        if (closed) return@withActiveRenderer null
        source.renderer.openPage(index - 1).use { page ->
            val scale = edge.toFloat() / maxOf(page.width, page.height)
            val bitmap = Bitmap.createBitmap(
                (page.width * scale).roundToInt().coerceAtLeast(1),
                (page.height * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            try {
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                PdfRaster(bitmap, page.width, page.height)
            } catch (error: Exception) {
                bitmap.recycle()
                throw error
            }
        }
    }

    suspend fun renderOcrRegion(index: Int, left: Int, right: Int): Bitmap? = withActiveRenderer {
        if (closed) return@withActiveRenderer null
        source.renderer.openPage(index - 1).use { page ->
            val width = right - left
            if (left < 0 || right > page.width || width <= 0) return@withActiveRenderer null
            val scale = 2160f / maxOf(width, page.height)
            val bitmap = Bitmap.createBitmap(
                (width * scale).roundToInt().coerceAtLeast(1),
                (page.height * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            try {
                bitmap.eraseColor(Color.WHITE)
                val matrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(-left * scale, 0f)
                }
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            } catch (error: Exception) {
                bitmap.recycle()
                throw error
            }
        }
    }

    suspend fun renderFigure(index: Int, bounds: PageBox): Bitmap? = withActiveRenderer {
        if (closed) return@withActiveRenderer null
        val key = index to bounds
        figures.get(key)?.let { return@withActiveRenderer it }
        source.renderer.openPage(index - 1).use { page ->
            val region = bounds.rect()
            if (!region.intersect(0f, 0f, page.width.toFloat(), page.height.toFloat())) return@withActiveRenderer null
            val scale = 768f / maxOf(region.width(), region.height())
            val bitmap = Bitmap.createBitmap((region.width() * scale).roundToInt().coerceAtLeast(1),
                (region.height() * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                val matrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(-region.left * scale, -region.top * scale)
                }
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap.also { figures.put(key, it) }
            } catch (error: Exception) {
                bitmap.recycle()
                throw error
            }
        }
    }

    @Synchronized
    override fun trimMemory() {
        frames.evictAll()
        thumbnails.evictAll()
        figures.evictAll()
        pageBounds.evictAll()
        splitBounds.evictAll()
        scratch.release()
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        frames.evictAll()
        thumbnails.evictAll()
        figures.evictAll()
        pageBounds.evictAll()
        splitBounds.evictAll()
        scratch.release()
        pdfium?.close()
        source.close()
    }

    companion object {
        suspend fun open(context: Context, uri: Uri): PdfDocument {
            val source = DocumentMetadata(context.contentResolver, context.cacheDir).openPdf(uri)
            if (source.renderer.pageCount > 0) {
                val structure = structure(context, uri)
                return PdfDocument(source, structure.outline, structure.rightToLeft)
            }
            source.close()
            throw IOException("PDF has no pages")
        }

        /**
         * The file's bookmarks and its reading direction, read from the file itself since the
         * renderer does not give them. A file that cannot be read at any position, or has none,
         * opens without chapters.
         */
        private suspend fun structure(context: Context, uri: Uri): PdfBookStructure =
            withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                        java.io.FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                            val size = channel.size()
                            readPdfStructure(size, { position, length ->
                                val buffer = java.nio.ByteBuffer.allocate(length.toLong().coerceIn(0, (size - position).coerceAtLeast(0)).toInt())
                                var at = position
                                while (buffer.hasRemaining()) {
                                    val read = channel.read(buffer, at)
                                    if (read <= 0) break
                                    at += read
                                }
                                buffer.array().copyOf(buffer.position())
                            })
                        }
                    } ?: PdfBookStructure()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    PdfBookStructure()
                }
            }
    }
}

private data class PageSample(val pixels: IntArray, val width: Int, val height: Int)

private fun PdfRenderer.Page.renderSample(): PageSample {
    val factor = 192f / maxOf(width, height)
    val sampleWidth = (width * factor).roundToInt().coerceAtLeast(1)
    val sampleHeight = (height * factor).roundToInt().coerceAtLeast(1)
    val sample = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(sampleWidth * sampleHeight)
    try {
        sample.eraseColor(Color.WHITE)
        render(sample, null, Matrix().apply { setScale(factor, factor) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        sample.getPixels(pixels, 0, sampleWidth, 0, 0, sampleWidth, sampleHeight)
    } finally {
        sample.recycle()
    }
    return PageSample(pixels, sampleWidth, sampleHeight)
}

private fun PdfRenderer.Page.contentBounds(): RectF {
    val (pixels, sampleWidth, sampleHeight) = renderSample()
    val box = PdfAutoCrop.detectContentBounds(pixels, sampleWidth, sampleHeight, width.toFloat(), height.toFloat())
    return RectF(box.left, box.top, box.right, box.bottom)
}

internal class EpubDocument private constructor(
    val publication: Publication,
    val positions: List<Locator>,
    private val chapters: Map<Int, Locator>,
    val mapChapters: List<Pair<String, Locator>>,
    override val timeline: DocumentTimeline,
    private val flows: WritingFlows,
    /** Lets the page the reader goes to load ahead of its neighbours; armed just before going there. */
    val pageGate: PageGate,
) : ReadingDocument {
    private val resourcePositions = buildMap {
        var start = 0
        for ((href, count) in positions.groupingBy { it.href }.eachCount()) {
            put(href, start until start + count)
            start += count
        }
    }
    private val fixedResources = publication.readingOrder.filter { publication.metadata.presentation.layoutOf(it) == EpubLayout.FIXED }
        .mapTo(hashSetOf()) { it.url() }
    var current: Locator? = null

    private val fixed = publication.metadata.presentation.layout == EpubLayout.FIXED
    private val cjk = publication.isCjk()

    // The style sheets say how the book is written; one that says nothing is judged by its spine.
    private val ownVertical = !fixed && flows.vertical >= flows.horizontal &&
        (flows.vertical > 0 || publication.isVerticalCjk())

    /** The reader's choice for this book: "vertical", "horizontal", or anything else to follow the book. */
    var flow = "auto"

    /** Whether the book is laid out in vertical lines, which the reader pages itself. */
    val vertical get() = !fixed && when (flow) {
        "vertical" -> true
        "horizontal" -> false
        else -> ownVertical
    }

    /** Whether the next page lies to the left. Vertical lines run that way; the same book in rows does not. */
    val rightToLeft get() = when {
        vertical -> true
        fixed -> publication.isRightToLeft()
        cjk || flows.vertical > 0 -> false
        else -> publication.isRightToLeft()
    }

    /** Whether the book's own vertical styling has to be overruled to lay it in rows. */
    val horizontalOverride get() = !fixed && !vertical && (flow == "horizontal" || flows.vertical > 0)

    /** Whether the reader is offered the choice between vertical lines and rows. */
    val flowChoice = !fixed && (cjk || flows.vertical > 0)

    fun progressFraction(locator: Locator): Double {
        val locations = locator.locations
        val resource = resourcePositions[locator.href]
        val withinResource = if (locator.href in fixedResources) 1.0
        else locations.progression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        val fraction = if (resource != null && withinResource != null) {
            val count = resource.last - resource.first + 1
            (resource.first + count * withinResource) / positions.size
        } else {
            locations.totalProgression?.takeIf { it.isFinite() }
                ?: locations.position?.let { (it - 1).toDouble() / positions.size } ?: 0.0
        }
        return fraction.coerceIn(0.0, 1.0)
    }

    fun progress(locator: Locator): Int {
        val fraction = progressFraction(locator)
        return (fraction * 100).roundToInt().coerceAtMost(if (fraction >= 1.0) 100 else 99)
    }

    fun locator(position: Int, chapter: Boolean = false): Locator? =
        (if (chapter) chapters[position] else null) ?: positions.getOrNull(position - 1)

    fun locatorForProgress(percent: Int): Locator {
        val fraction = percent.coerceIn(0, 100) / 100.0
        val offset = fraction * positions.size
        val locator = positions[offset.toInt().coerceAtMost(positions.lastIndex)]
        val resource = resourcePositions.getValue(locator.href)
        if (locator.href in fixedResources) return locator
        val size = resource.last - resource.first + 1
        return locator.copyWithLocations(progression = ((offset - resource.first) / size).coerceIn(0.0, 1.0), totalProgression = fraction)
    }

    /** Where the file [locator] stands in begins. */
    fun resourceStart(locator: Locator): Locator? = resourcePositions[locator.href]?.let { positions.getOrNull(it.first) }

    fun restore(location: String?): Locator? =
        location?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }

    @OptIn(ExperimentalReadiumApi::class)
    fun speechIterator(start: Locator? = current): EpubSpeechIterator? =
        publication.content(start)?.iterator()?.let { EpubSpeechIterator(publication, it) }

    @OptIn(ExperimentalReadiumApi::class)
    suspend fun search(query: String): List<TextTarget> {
        val iterator = publication.search(query) ?: return emptyList()
        try {
            val results = mutableListOf<TextTarget>()
            val texts = HashMap<Url, SearchText?>()
            while (results.size < READER_SEARCH_LIMIT) {
                coroutineContext.ensureActive()
                val batch = iterator.next().getOrElse { throw IOException(it.message) } ?: break
                results += batch.locators.take(READER_SEARCH_LIMIT - results.size).map { locator ->
                    val context = listOfNotNull(locator.text.before?.takeLast(42), locator.text.highlight, locator.text.after?.take(42))
                        .joinToString("").trim().ifBlank { locator.title ?: query }
                    TextTarget(locator.locations.position ?: 0, context, printedPlace(locator, texts).toJSON().toString())
                }
            }
            return results
        } finally {
            iterator.close()
        }
    }

    /**
     * The place of a search result as the page can find it again: the search reads a chapter
     * without its furigana, and the page holds them.
     */
    private suspend fun printedPlace(found: Locator, texts: MutableMap<Url, SearchText?>): Locator {
        if (found.href !in texts) {
            texts[found.href] = publication.get(found.href)?.let { resource ->
                try {
                    resource.read().getOrNull()?.decodeToString()
                } finally {
                    resource.close()
                }
            }?.let(::searchText)?.takeIf { it.aided }
        }
        val text = texts[found.href] ?: return found
        val printed = text.printed(found.text.highlight ?: return found, found.locations.progression ?: return found)
        return found.copy(text = printed ?: return found)
    }

    override fun close() = publication.close()

    companion object {
        @OptIn(ExperimentalReadiumApi::class)
        private val searchWithoutAids = StringSearchService.createDefaultFactory(extractorFactory = SearchTextExtractorFactory())

        suspend fun open(context: Context, uri: Uri): EpubDocument {
            val url = uri.toAbsoluteUrl() ?: throw IOException("EPUB URI unavailable")
            val offline = object : HttpClient {
                override suspend fun stream(request: org.readium.r2.shared.util.http.HttpRequest) =
                    Try.failure(HttpError.IO(IOException("Network resources are disabled")))
            }
            val asset = AssetRetriever(context.contentResolver, offline).retrieve(url)
                .getOrElse { throw IOException(it.message) }
            val gate = PageGate()
            val publication = try {
                PublicationOpener(EpubParser()).open(
                    asset,
                    allowUserInteraction = false,
                    onCreatePublication = {
                        hyphenatePages(gate)
                        servicesBuilder.searchServiceFactory = searchWithoutAids
                        // The positions are the same for an unchanged file: take them from its cache
                        // instead of reading every chapter again.
                        val keptPositions = EpubPositionsCache.forBook(
                            context, uri, manifest.readingOrder.map { it.url().toString() },
                        )
                        if (keptPositions != null) {
                            val enginePositions = servicesBuilder.positionsServiceFactory
                            servicesBuilder.positionsServiceFactory = { services ->
                                val engine = enginePositions?.invoke(services) as? PositionsService
                                val cached = keptPositions.read()
                                if (engine == null && cached == null) null
                                else CachedPositionsService(engine, cached, keptPositions::write)
                            }
                        }
                    },
                )
                    .getOrElse { throw IOException(it.message) }
            } catch (error: Exception) {
                asset.close()
                throw error
            }
            try {
                if (publication.isRestricted) throw IOException("EPUB is restricted")
                val positions = publication.positions()
                val flows = try {
                    publication.writingFlows()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    WritingFlows()
                }
                if (positions.isEmpty()) throw IOException("EPUB has no reading positions")
                val firstPosition = positions.asReversed().associateBy { it.href }
                val chapterLinks = publication.tableOfContents.flatMap { it.withChildren() }.mapNotNull { link ->
                    val locator = publication.locatorFromLink(link) ?: return@mapNotNull null
                    val position = firstPosition[locator.href]?.locations?.position ?: return@mapNotNull null
                    val label = link.title?.takeUnless { it.isBlank() } ?: return@mapNotNull null
                    DocumentChapter(label, position) to locator
                }
                val timelineChapters = chapterLinks.distinctBy { it.first.page }
                return EpubDocument(
                    publication, positions, timelineChapters.associate { (chapter, locator) -> chapter.page to locator },
                    chapterLinks.map { (chapter, locator) -> chapter.title to locator },
                    DocumentTimeline(positions.size, timelineChapters.map { it.first }.sortedBy { it.page }, emptyList()),
                    flows,
                    gate,
                )
            } catch (error: Exception) {
                publication.close()
                throw error
            }
        }
    }
}

private fun parseNormalizedRegion(raw: String, pageWidth: Float, pageHeight: Float): RectF? {
    val parts = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
    if (parts.size != 4) return null
    val l = (parts[0].coerceIn(0f, 1f) * pageWidth)
    val t = (parts[1].coerceIn(0f, 1f) * pageHeight)
    val r = (parts[2].coerceIn(0f, 1f) * pageWidth)
    val b = (parts[3].coerceIn(0f, 1f) * pageHeight)
    if (r - l < 4f || b - t < 4f) return null
    return RectF(l, t, r, b)
}

private fun org.readium.r2.shared.publication.Link.withChildren(): List<org.readium.r2.shared.publication.Link> =
    listOf(this) + children.flatMap { it.withChildren() }
