package io.github.zaryob.fumiha.notebook

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import io.github.zaryob.fumiha.notebook.StudyNoteEntry
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.ink.DemoStroke
import io.github.zaryob.fumiha.ink.READER_INK_HEIGHT
import io.github.zaryob.fumiha.ink.READER_INK_WIDTH
import io.github.zaryob.fumiha.ink.decodeStudyInk
import io.github.zaryob.fumiha.ink.findScribbleErasedIndices
import io.github.zaryob.fumiha.ink.buildShapeStrokePoints
import io.github.zaryob.fumiha.ink.eraseStrokesWithMode
import io.github.zaryob.fumiha.ink.fillsSameArea
import io.github.zaryob.fumiha.ink.findEnclosingClosedPolygon
import io.github.zaryob.fumiha.ink.notebookInkColor
import io.github.zaryob.fumiha.ink.parseStrokePoints
import io.github.zaryob.fumiha.ink.penEraserRadius
import io.github.zaryob.fumiha.ink.pointInLoop
import io.github.zaryob.fumiha.ink.scribbleEraseTools
import io.github.zaryob.fumiha.ink.shapeLineStyles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A notebook page is laid out on a fixed sheet, so a composition survives rotation unchanged. */
const val SCRAP_WIDTH = 1000f
const val SCRAP_HEIGHT = 1333f
internal const val SCRAP_MARGIN = 60f
internal const val SCRAP_CONTENT = SCRAP_WIDTH - SCRAP_MARGIN * 2f
internal const val SCRAP_GAP = 28f

/** How far a copy of a box lies from the box it was made from, down and aside. */
internal const val SCRAP_COPY_STEP = 28f
private const val SCRAP_UNDO_STEPS = 100
private const val RESTING_NOTEBOOKS = 8
/** Saved in place of a page's payload when its number no longer exists; storage then deletes the row. */
const val SCRAP_PAGE_GONE = ""
const val PDF_NOTEBOOK_MAX_PAGES = 300
/** The version of the notebook page record this code writes, unchanged from the app's saves. */
const val NOTEBOOK_RECORD_FORMAT = 1

data class CustomPaperTemplate(
    val id: String,
    val name: String,
    val createdAt: Long,
    val forPage: Boolean = false,
)

data class PendingPdfTemplate(
    val handle: String,
    val displayName: String,
    val pageCount: Int,
)

/** Platform backend and host state driving the shared Scrapbook, Shelf, and Template Picker UI. */
interface NotebookHost {
    val scrapbook: ScrapbookController
    val notebookPreviews: Map<String, NotebookPreview>
    val customTemplates: List<CustomPaperTemplate>
    val recentTemplates: List<String>
    val templateBitmapRevision: Int
    val pendingPdfTemplate: PendingPdfTemplate?
    val pdfNotebookProgress: Pair<Int, Int>?

    fun createNotebook(
        title: String,
        paperTemplate: String,
        cloth: String = "",
        firstPages: List<ScrapPage> = emptyList(),
        landscape: Boolean = false,
    )

    fun applyTemplateToCurrentPage(template: String?)
    fun applyTemplateToNotebook(template: String, everyPage: Boolean = false)
    fun deleteCustomTemplate(id: String)
    fun customTemplateThumbnail(id: String): ImageBitmap?
    suspend fun renderPdfTemplateThumb(handle: String, pageIndex: Int): ImageBitmap?
    fun confirmPdfTemplatePage(pageIndex: Int)
    fun makeNotebookFromPdf(onMade: () -> Unit = {})
    fun dismissPdfTemplateChoice()
    fun requestCustomTemplateImport(onImported: (String) -> Unit)
    fun currentScrapHighlights(): List<ScrapItem>
    suspend fun libraryScrapHighlights(): List<ScrapItem>

    /** Opens the book [item] was marked in, at its place. */
    fun openHighlight(item: ScrapItem) {}
    fun stageScrapQuote(item: ScrapItem)
}

/**
 * Something placed on a page: a quote copied from a book, which keeps where it came from, or a box
 * of typed text. Position and width are in sheet units; the height is what the page last measured.
 */
data class ScrapItem(
    val id: String,
    val kind: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val text: String,
    val h: Float = 0f,
    val bookKey: String = "",
    val bookTitle: String = "",
    val page: Int = 0,
    val location: String = "",
    val pageLabel: String = "",
    /** How large typed text is, against the size every box had before it could be chosen. */
    val textScale: Float = 1f,
) {
    val isQuote get() = kind == "quote"
    val bottom get() = y + max(h, 40f)
    fun contains(px: Float, py: Float) = px in x..(x + w) && py in y..bottom
}

/** The sizes typed text goes through with A− and A+, each against the size a new box has. */
val scrapTextScales = listOf(0.75f, 1f, 1.25f, 1.5f, 2f, 2.5f)

/** The size next to [scale] among [scrapTextScales], larger or smaller; [scale] itself where there is none. */
fun nextTextScale(scale: Float, larger: Boolean): Float =
    (if (larger) scrapTextScales.firstOrNull { it > scale + 0.01f } else scrapTextScales.lastOrNull { it < scale - 0.01f }) ?: scale

/** How the pen was held at one point of a stroke. */
data class PenFeel(
    val pressure: Float? = null,
    val tiltX: Int? = null,
    val tiltY: Int? = null,
    /** Pencil Pro barrel roll in degrees, kept only for the calligraphy nibs. */
    val roll: Int? = null,
)

data class ScrapStroke(
    val id: String,
    val width: Float,
    val color: String,
    val points: List<Pair<Float, Float>>,
    /** The pen tip it was written with; blank for strokes saved as a plain line. */
    val kind: String = "",
    /** One for each of [points], or empty when the pen told nothing. */
    val feel: List<PenFeel> = emptyList(),
    /** A shape's line style; empty for a solid line. */
    val dash: String = "",
) {
    fun samples(): List<InkSample> = points.mapIndexed { index, (x, y) ->
        val held = feel.getOrNull(index)
        InkSample(x, y, held?.pressure, held?.tiltX, held?.tiltY, held?.roll)
    }

    val left get() = points.minOf { it.first }
    val top get() = points.minOf { it.second }
    val right get() = points.maxOf { it.first }
    val bottom get() = points.maxOf { it.second }
    fun near(px: Float, py: Float, slop: Float) =
        px in (left - slop)..(right + slop) && py in (top - slop)..(bottom + slop) && when (kind) {
            "fill" -> pointInLoop(px, py, points)
            // A shape is kept as its corners alone, so its sides count too.
            "shapes" -> points.zipWithNext().any { (from, to) -> nearSide(px, py, from, to, slop * 2) }
            else -> points.any { (x, y) -> (x - px) * (x - px) + (y - py) * (y - py) <= slop * slop * 4 }
        }
}

private fun nearSide(px: Float, py: Float, from: Pair<Float, Float>, to: Pair<Float, Float>, reach: Float): Boolean {
    val dx = to.first - from.first
    val dy = to.second - from.second
    val length = dx * dx + dy * dy
    val along = if (length == 0f) 0f else (((px - from.first) * dx + (py - from.second) * dy) / length).coerceIn(0f, 1f)
    val x = from.first + dx * along - px
    val y = from.second + dy * along - py
    return x * x + y * y <= reach * reach
}

fun penStroke(id: String, width: Float, color: String, kind: String, samples: List<InkSample>) = ScrapStroke(
    id, width, color, samples.map { it.x to it.y }, kind,
    if (samples.all { it.pressure == null && it.tiltX == null && it.roll == null }) emptyList()
    else samples.map { PenFeel(it.pressure, it.tiltX, it.tiltY, it.roll) },
)

private fun ScrapStroke.encodeFeel(): String = feel.joinToString(" ") { held ->
    val pressure = held.pressure?.let { (it.coerceIn(0f, 1f) * 1_000f).roundToInt() } ?: -1
    val tilt = if (held.tiltX != null && held.tiltY != null) "${held.tiltX}:${held.tiltY}" else ":"
    if (held.roll != null) "$pressure:$tilt:${held.roll}" else "$pressure:$tilt".trimEnd(':')
}

private fun decodeFeel(raw: String): List<PenFeel> = if (raw.isEmpty()) emptyList() else raw.split(' ').map { token ->
    val parts = token.split(':')
    PenFeel(
        parts[0].toIntOrNull()?.takeIf { it in 0..1_000 }?.div(1_000f),
        parts.getOrNull(1)?.toIntOrNull(), parts.getOrNull(2)?.toIntOrNull(),
        parts.getOrNull(3)?.toIntOrNull()?.takeIf { it in -180..180 },
    )
}

/** A page's drawings count together as one item. */
fun scrapPageItemCount(items: Int, hasInk: Boolean): Int = items + if (hasInk) 1 else 0

data class ScrapPage(
    val items: List<ScrapItem> = emptyList(),
    val strokes: List<ScrapStroke> = emptyList(),
    val template: String? = null,
    /** A page turned on its side: wider than it is tall. */
    val landscape: Boolean = false,
) {
    val isEmpty get() = items.isEmpty() && strokes.isEmpty() && template == null && !landscape

    /** The sheet's size in sheet units. */
    val width: Float get() = if (landscape) SCRAP_HEIGHT else SCRAP_WIDTH
    val height: Float get() = if (landscape) SCRAP_WIDTH else SCRAP_HEIGHT

    fun itemAt(x: Float, y: Float): ScrapItem? = items.lastOrNull { it.contains(x, y) }
    fun strokeAt(x: Float, y: Float): ScrapStroke? = strokes.lastOrNull { it.near(x, y, 14f) }

    /** Everything that lies wholly inside the rectangle, for a rubber-band selection. */
    fun idsInside(left: Float, top: Float, right: Float, bottom: Float): Set<String> =
        items.filter { it.x >= left && it.y >= top && it.x + it.w <= right && it.bottom <= bottom }.map { it.id }.toSet() +
            strokes.filter { it.left >= left && it.top >= top && it.right <= right && it.bottom <= bottom }.map { it.id }

    fun moved(ids: Set<String>, dx: Float, dy: Float): ScrapPage {
        val boxes = items.filter { it.id in ids }.map { Rect(it.x, it.y, it.x + it.w, it.bottom) } +
            strokes.filter { it.id in ids }.map { Rect(it.left, it.top, it.right, it.bottom) }
        if (boxes.isEmpty()) return this
        val x = dx.coerceIn(-boxes.minOf { it.left }.coerceAtLeast(0f), (width - boxes.maxOf { it.right }).coerceAtLeast(0f))
        val y = dy.coerceIn(-boxes.minOf { it.top }.coerceAtLeast(0f), (height - boxes.maxOf { it.bottom }).coerceAtLeast(0f))
        return copy(
            items = items.map { item ->
                if (item.id !in ids) item else item.copy(x = item.x + x, y = item.y + y)
            },
            strokes = strokes.map { stroke ->
                if (stroke.id !in ids) stroke else stroke.copy(points = stroke.points.map { (px, py) -> px + x to py + y })
            },
        )
    }

    fun without(ids: Set<String>): ScrapPage =
        copy(items = items.filterNot { it.id in ids }, strokes = strokes.filterNot { it.id in ids })

    /** An item dropped at a point, kept inside the sheet. */
    fun placed(item: ScrapItem, x: Float, y: Float): ScrapPage = copy(items = items + item.at(x, y, width, height))

    /**
     * The page with a copy of each box named in [ids], a step down and aside from the box it was made
     * from, and the names the copies were given by [newId]. Ink is never copied this way.
     */
    fun withCopies(ids: Set<String>, newId: (String) -> String): Pair<ScrapPage, Set<String>> {
        val copies = items.filter { it.id in ids }.map { it.copy(id = newId(it.id.substringBefore('-').ifEmpty { "t" })) }
        val page = copies.fold(this) { sheet, copy -> sheet.placed(copy, copy.x + SCRAP_COPY_STEP, copy.y + SCRAP_COPY_STEP) }
        return page to copies.map { it.id }.toSet()
    }

    /**
     * The first free spot for an item of this size, scanning down the left margin: where
     * "place here" puts a quote when the page is not touched. Null when the page is full.
     */
    fun firstFreeSpot(width: Float, height: Float): Pair<Float, Float>? {
        var y = SCRAP_MARGIN
        while (y + height <= this.height - SCRAP_MARGIN) {
            val blocker = items.filter { it.x < SCRAP_MARGIN + width && it.x + it.w > SCRAP_MARGIN && it.y < y + height && it.bottom > y }
                .maxOfOrNull { it.bottom }
            val ink = strokes.filter { it.left < SCRAP_MARGIN + width && it.right > SCRAP_MARGIN && it.top < y + height && it.bottom > y }
                .maxOfOrNull { it.bottom }
            val next = listOfNotNull(blocker, ink).maxOrNull() ?: return SCRAP_MARGIN to y
            y = next + SCRAP_GAP
        }
        return null
    }
}

fun ScrapItem.at(x: Float, y: Float, sheetWidth: Float = SCRAP_WIDTH, sheetHeight: Float = SCRAP_HEIGHT): ScrapItem {
    val width = w.coerceIn(1f, sheetWidth)
    val height = (if (h > 0f) h else estimateScrapHeight(text, width, isQuote)).coerceIn(40f, sheetHeight)
    return copy(x = x.coerceIn(0f, sheetWidth - width), y = y.coerceIn(0f, sheetHeight - height), w = width, h = height)
}

/** What a notebook shows in the list of notebooks. */
data class NotebookPreview(val page: ScrapPage, val pageNumber: Int, val pageCount: Int)

/** A cover on the first page always stands for the notebook; otherwise prefer the last page with content. */
fun notebookPreview(pages: List<ScrapPage>): NotebookPreview {
    pages.firstOrNull()?.takeIf { isCoverTemplateId(it.template) }?.let { cover ->
        return NotebookPreview(cover, 1, pages.size.coerceAtLeast(1))
    }
    val index = pages.indexOfLast { it.items.isNotEmpty() || it.strokes.isNotEmpty() }
        .takeIf { it >= 0 }
        ?: pages.indexOfLast { !it.isEmpty }.coerceAtLeast(0)
    return NotebookPreview(pages.getOrNull(index) ?: ScrapPage(), index + 1, pages.size.coerceAtLeast(1))
}

/** A rough height for text that has not been laid out yet, in sheet units. */
fun estimateScrapHeight(text: String, width: Float, quote: Boolean): Float {
    val perLine = max(8f, width / 17f)
    val lines = text.split('\n').sumOf { ceil(max(1, it.length) / perLine).toInt() }
    return 44f + lines * 44f + if (quote) 64f else 0f
}

private fun entryParts(entry: StudyNoteEntry): Triple<ScrapItem?, ScrapItem?, List<ScrapStroke>> {
    val quote = entry.quote.takeIf(String::isNotBlank)?.let {
        ScrapItem("q-${entry.id}", "quote", 0f, 0f, SCRAP_CONTENT, it, bookKey = entry.bookId.orEmpty(),
            bookTitle = entry.bookTitle, page = entry.page ?: 0, location = entry.location.orEmpty())
    }
    val text = entry.body.takeIf(String::isNotBlank)?.let { ScrapItem("t-${entry.id}", "text", 0f, 0f, SCRAP_CONTENT, it) }
    return Triple(quote, text, legacyStrokes(entry))
}

/** Lays a notebook's older list of text and quote entries out on pages, top to bottom. */
fun pagesFromEntries(entries: List<StudyNoteEntry>): List<ScrapPage> {
    val pages = mutableListOf(ScrapPage())
    var y = SCRAP_MARGIN
    fun ensureRoom(height: Float) {
        if (y + height > SCRAP_HEIGHT - SCRAP_MARGIN && !pages.last().isEmpty) {
            pages += ScrapPage()
            y = SCRAP_MARGIN
        }
    }
    for (entry in entries) {
        val (quote, text, ink) = entryParts(entry)
        // Keep a short note's quote, text and drawing together when they fit on a fresh page.
        val items = listOfNotNull(quote, text)
        val height = items.sumOf { (estimateScrapHeight(it.text, it.w, it.isQuote) + SCRAP_GAP).toDouble() }.toFloat()
        val drawingHeight = if (ink.isEmpty()) 0f else ink.maxOf { it.bottom } + SCRAP_GAP
        if (height + drawingHeight <= SCRAP_HEIGHT - 2 * SCRAP_MARGIN) ensureRoom(height + drawingHeight)
        for (item in items) {
            val itemHeight = estimateScrapHeight(item.text, item.w, item.isQuote)
            ensureRoom(itemHeight)
            pages[pages.lastIndex] = pages.last().placed(item, SCRAP_MARGIN, y)
            y += itemHeight + SCRAP_GAP
        }
        if (ink.isNotEmpty()) {
            ensureRoom(drawingHeight)
            val moved = ink.map { stroke -> stroke.copy(points = stroke.points.map { (x, dy) -> x + SCRAP_MARGIN to dy + y }) }
            pages[pages.lastIndex] = pages.last().copy(strokes = pages.last().strokes + moved)
            y += drawingHeight
        }
    }
    return pages
}

/**
 * The page to put after these: on the same paper and the same way round as the last one, except
 * that a cover is not repeated.
 */
fun List<ScrapPage>.followingPage(): ScrapPage {
    val last = lastOrNull()?.template
    val landscape = lastOrNull()?.landscape == true
    // A planner goes on to the next day or week.
    datedTemplate(last)?.let { return ScrapPage(template = it.next().id, landscape = landscape) }
    return ScrapPage(template = last?.takeUnless(::isCoverTemplateId), landscape = landscape)
}

/** The pages with the one at [index] taken out. */
fun List<ScrapPage>.withoutPage(index: Int): List<ScrapPage> = filterIndexed { at, _ -> at != index }

/** The pages with the one at [from] taken out and put back at [to]. */
fun List<ScrapPage>.movingPage(from: Int, to: Int): List<ScrapPage> =
    toMutableList().apply { add(to, removeAt(from)) }

/** The pages with a copy of the one at [index] right after it; the copy's items and strokes get new ids. */
fun List<ScrapPage>.withDuplicate(index: Int, newId: (String) -> String): List<ScrapPage> {
    val source = this[index]
    val copy = source.copy(
        items = source.items.map { it.copy(id = newId(it.id.substringBefore('-').ifEmpty { "i" })) },
        strokes = source.strokes.map { it.copy(id = newId("s")) },
    )
    return toMutableList().apply { add(index + 1, copy) }
}

/** Appends a single live/study note into free spots at the end of existing free-form pages. */
fun appendEntryToPages(existing: List<ScrapPage>, entry: StudyNoteEntry): Pair<List<ScrapPage>, Int> {
    val (quote, text, ink) = entryParts(entry)
    val items = listOfNotNull(quote, text)
    if (items.isEmpty() && ink.isEmpty()) {
        val safe = if (existing.isEmpty()) listOf(ScrapPage()) else existing
        return safe to safe.lastIndex
    }
    if (existing.isEmpty()) {
        val built = pagesFromEntries(listOf(entry))
        return built to built.lastIndex
    }
    val pages = existing.toMutableList()
    fun placeOnTail(w: Float, h: Float, apply: (ScrapPage, Float, Float) -> ScrapPage) {
        var target = pages.last()
        // A cover takes only what the user puts on it by hand; saved notes start on the paper after it.
        var spot = if (isCoverTemplateId(target.template)) null else target.firstFreeSpot(w, h)
        if (spot == null) {
            pages += pages.followingPage()
            target = pages.last()
            spot = SCRAP_MARGIN to SCRAP_MARGIN
        }
        pages[pages.lastIndex] = apply(target, spot.first, spot.second)
    }
    for (item in items) {
        val itemHeight = estimateScrapHeight(item.text, item.w, item.isQuote)
        placeOnTail(item.w, itemHeight) { target, x, y -> target.placed(item, x, y) }
    }
    if (ink.isNotEmpty()) {
        val inkWidth = (ink.maxOf { it.right } - ink.minOf { it.left }).coerceIn(1f, SCRAP_CONTENT)
        val drawingHeight = ink.maxOf { it.bottom } + SCRAP_GAP
        placeOnTail(inkWidth, drawingHeight) { target, x, y ->
            val moved = ink.map { stroke ->
                stroke.copy(points = stroke.points.map { (px, py) -> (px + x).coerceIn(0f, target.width) to (py + y).coerceIn(0f, target.height) })
            }
            target.copy(strokes = target.strokes + moved)
        }
    }
    return pages to pages.lastIndex
}

/**
 * A page of its own holding only [entry]'s drawing, on paper like [template]. Nothing already on
 * the notebook's pages is touched, so a sketch never lands on top of ink.
 */
fun sketchOnlyPage(entry: StudyNoteEntry, template: String?): ScrapPage {
    val page = ScrapPage(template = template?.takeUnless(::isCoverTemplateId))
    val ink = entryParts(entry).third
    if (ink.isEmpty()) return page
    val inkWidth = (ink.maxOf { it.right } - ink.minOf { it.left }).coerceIn(1f, SCRAP_CONTENT)
    val drawingHeight = ink.maxOf { it.bottom } + SCRAP_GAP
    val spot = page.firstFreeSpot(inkWidth, drawingHeight) ?: (SCRAP_MARGIN to SCRAP_MARGIN)
    val moved = ink.map { stroke ->
        stroke.copy(points = stroke.points.map { (px, py) ->
            (px + spot.first).coerceIn(0f, page.width) to (py + spot.second).coerceIn(0f, page.height)
        })
    }
    return page.copy(strokes = moved)
}

private data class RawLegacyStroke(val width: Float, val color: String, val points: List<Pair<Float, Float>>, val aspect: Float)

private fun legacyStrokes(entry: StudyNoteEntry): List<ScrapStroke> {
    val raw = entry.inkPayload?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
    val specs = if (raw.startsWith("[")) {
        val array = runCatching { ScrapJson.parseArray(raw) }.getOrNull() ?: return emptyList()
        array.mapNotNull { elem ->
            val source = elem as? Map<*, *> ?: return@mapNotNull null
            val points = parseStrokePoints((source["pts"] as? String).orEmpty())
            if (points.isEmpty()) return@mapNotNull null
            val color = (source["c"] as? String)?.trim()?.takeIf { it.startsWith("#") } ?: "#1E1D1B"
            val width = (source["w"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 3f
            val aspect = (source["paperAspect"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 0f
            RawLegacyStroke(width, color, points, aspect)
        }
    } else {
        decodeStudyInk(raw).mapNotNull { stroke ->
            val points = parseStrokePoints(stroke.pts)
            if (points.isEmpty()) return@mapNotNull null
            val color = stroke.c.trim().takeIf { it.startsWith("#") } ?: "#1E1D1B"
            val width = stroke.w.takeIf { it.isFinite() && it > 0f } ?: 3f
            val aspect = stroke.paperAspect.takeIf { it.isFinite() && it > 0f } ?: 0f
            RawLegacyStroke(width, color, points, aspect)
        }
    }
    if (specs.isEmpty()) return emptyList()
    val rawMaxY = specs.maxOf { spec -> spec.points.maxOf { it.second } }
    val sourceHeight = if (rawMaxY <= READER_INK_HEIGHT.toFloat() + 1f) READER_INK_HEIGHT.toFloat() else 1400f
    val sourceWidth = READER_INK_WIDTH.toFloat()
    val aspect = specs.firstOrNull { it.aspect > 0f }?.aspect ?: (sourceWidth / sourceHeight)
    val maxHeight = SCRAP_HEIGHT - 2 * SCRAP_MARGIN
    val width = min(SCRAP_CONTENT, min(480f * aspect, maxHeight * aspect)).coerceAtLeast(1f)
    val height = (width / aspect).coerceIn(1f, maxHeight)
    val scaled = specs.mapIndexed { index, spec ->
        val points = spec.points.map { (x, y) ->
            (x * width / sourceWidth).coerceIn(0f, width) to (y * height / sourceHeight).coerceIn(0f, height)
        }
        ScrapStroke("s-${entry.id}-$index", (spec.width * width / sourceWidth).coerceAtLeast(2f), spec.color, points)
    }
    val minTop = scaled.minOf { it.top }
    return scaled.map { stroke -> stroke.copy(points = stroke.points.map { (x, y) -> x to (y - minTop).coerceIn(0f, maxHeight) }) }
}

fun decodeScrapPages(rows: List<Pair<Int, String>>): List<ScrapPage> {
    if (rows.isEmpty()) return emptyList()
    val byPage = rows.toMap()
    return List(byPage.keys.max() + 1) { index -> byPage[index]?.let(::decodeScrapPage) ?: ScrapPage() }
}

fun List<ScrapPage>.encodeNonEmptyPages(): List<Pair<Int, String>> =
    mapIndexedNotNull { index, page -> (index to page.encode()).takeUnless { page.isEmpty } }

fun ScrapPage.encode(): String = buildString {
    val w = ScrapJson.Writer(this)
    w.obj {
        w.field("v", NOTEBOOK_RECORD_FORMAT.toLong())
        if (!template.isNullOrEmpty()) w.field("template", template)
        if (landscape) w.field("landscape", true)
        w.fieldArray("items", items) { item ->
            w.obj {
                w.field("id", item.id)
                w.field("kind", item.kind)
                w.field("x", item.x.toDouble())
                w.field("y", item.y.toDouble())
                w.field("w", item.w.toDouble())
                w.field("h", item.h.toDouble())
                w.field("text", item.text)
                w.field("bookKey", item.bookKey)
                w.field("bookTitle", item.bookTitle)
                w.field("page", item.page.toLong())
                w.field("location", item.location)
                w.field("pageLabel", item.pageLabel)
                // Only where one was chosen: every other box is written as it always was.
                if (item.textScale != 1f) w.field("textScale", item.textScale.toDouble())
            }
        }
        w.fieldArray("strokes", strokes) { stroke ->
            w.obj {
                w.field("id", stroke.id)
                w.field("w", stroke.width.toDouble())
                w.field("c", stroke.color)
                w.field("pts", stroke.points.joinToString(" ") { (x, y) -> "${(x * 10).toInt() / 10f},${(y * 10).toInt() / 10f}" })
                if (stroke.kind.isNotEmpty()) w.field("kind", stroke.kind)
                if (stroke.feel.isNotEmpty()) w.field("feel", stroke.encodeFeel())
                if (stroke.dash.isNotEmpty()) w.field("dash", stroke.dash)
            }
        }
    }
}

fun decodeScrapPage(raw: String): ScrapPage = runCatching {
    val json = ScrapJson.parseObject(raw)
    val items = (json["items"] as? List<*>) ?: emptyList<Any?>()
    val strokes = (json["strokes"] as? List<*>) ?: emptyList<Any?>()
    ScrapPage(
        items = items.map { elem ->
            val item = elem as Map<*, *>
            val id = item["id"] as? String ?: throw IllegalArgumentException("Missing item id")
            ScrapItem(
                id = id,
                kind = (item["kind"] as? String) ?: "text",
                x = (item["x"] as? Number)?.toFloat() ?: 0f,
                y = (item["y"] as? Number)?.toFloat() ?: 0f,
                w = (item["w"] as? Number)?.toFloat() ?: 400f,
                text = (item["text"] as? String).orEmpty(),
                h = (item["h"] as? Number)?.toFloat() ?: 0f,
                bookKey = (item["bookKey"] as? String).orEmpty(),
                bookTitle = (item["bookTitle"] as? String).orEmpty(),
                page = (item["page"] as? Number)?.toInt() ?: 0,
                location = (item["location"] as? String).orEmpty(),
                pageLabel = (item["pageLabel"] as? String).orEmpty(),
                textScale = (item["textScale"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f }
                    ?.coerceIn(scrapTextScales.first(), scrapTextScales.last()) ?: 1f,
            )
        },
        strokes = strokes.map { elem ->
            val stroke = elem as Map<*, *>
            val id = stroke["id"] as? String ?: throw IllegalArgumentException("Missing stroke id")
            ScrapStroke(
                id = id,
                width = (stroke["w"] as? Number)?.toFloat() ?: 3f,
                color = (stroke["c"] as? String) ?: "#1E1D1B",
                points = (stroke["pts"] as? String).orEmpty().split(' ').mapNotNull { point ->
                    val x = point.substringBefore(',').toFloatOrNull()
                    val y = point.substringAfter(',', "").toFloatOrNull()
                    if (x != null && y != null) x to y else null
                },
                kind = (stroke["kind"] as? String).orEmpty(),
                feel = decodeFeel((stroke["feel"] as? String).orEmpty()),
                dash = (stroke["dash"] as? String)?.takeIf { it in shapeLineStyles }.orEmpty(),
            )
        }.filter { it.points.isNotEmpty() },
        template = (json["template"] as? String)?.trim()?.takeIf(::isValidPaperTemplateId),
        landscape = (json["landscape"] as? Boolean) ?: false,
    )
}.getOrDefault(ScrapPage())

internal object ScrapJson {
    class Writer(private val out: StringBuilder) {
        private var needsComma = false

        fun obj(block: () -> Unit) {
            out.append('{')
            val previous = needsComma
            needsComma = false
            block()
            needsComma = previous
            out.append('}')
        }

        private fun array(block: () -> Unit) {
            out.append('[')
            val previous = needsComma
            needsComma = false
            block()
            needsComma = previous
            out.append(']')
        }

        fun fieldName(name: String) {
            if (needsComma) out.append(',')
            string(name)
            out.append(':')
            needsComma = true
        }

        fun field(name: String, value: String) {
            fieldName(name)
            string(value)
        }

        fun field(name: String, value: Long) {
            fieldName(name)
            out.append(value)
        }

        fun field(name: String, value: Double) {
            fieldName(name)
            out.append(if (value.isFinite()) value.toString() else "0.0")
        }

        fun field(name: String, value: Boolean) {
            fieldName(name)
            out.append(if (value) "true" else "false")
        }

        fun <T> fieldArray(name: String, items: List<T>, writeItem: (T) -> Unit) {
            fieldName(name)
            array {
                items.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    writeItem(item)
                }
            }
        }

        fun string(value: String) {
            out.append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> out.append("\\\"")
                    '\\' -> out.append("\\\\")
                    '\b' -> out.append("\\b")
                    '\u000C' -> out.append("\\f")
                    '\n' -> out.append("\\n")
                    '\r' -> out.append("\\r")
                    '\t' -> out.append("\\t")
                    else -> if (ch.code < 0x20) {
                        out.append("\\u")
                        out.append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(ch)
                    }
                }
            }
            out.append('"')
        }
    }

    fun parseObject(input: String): Map<String, Any?> {
        val reader = Reader(input)
        val map = reader.readObject()
        reader.ensureEnd()
        return map
    }

    fun parseArray(input: String): List<Any?> {
        val reader = Reader(input)
        val list = reader.readArray()
        reader.ensureEnd()
        return list
    }

    private class Reader(private val input: String) {
        private var pos = 0

        fun ensureEnd() {
            skipWhitespace()
            require(pos == input.length) { "Unexpected trailing JSON at $pos" }
        }

        fun readObject(): Map<String, Any?> {
            expect('{')
            skipWhitespace()
            val map = linkedMapOf<String, Any?>()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                val key = readString()
                expect(':')
                map[key] = readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        fun readArray(): List<Any?> {
            expect('[')
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        fun readValue(): Any? {
            skipWhitespace()
            require(pos < input.length) { "Unexpected end of JSON" }
            return when (input[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expectLiteral("true"); true }
                'f' -> { expectLiteral("false"); false }
                'n' -> { expectLiteral("null"); null }
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected char '${input[pos]}' at $pos")
            }
        }

        private fun readString(): String {
            skipWhitespace()
            require(pos < input.length && input[pos] == '"') { "Expected string at $pos" }
            pos++
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < input.length) { "Unterminated escape" }
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(pos + 4 <= input.length) { "Invalid unicode escape" }
                                val code = input.substring(pos, pos + 4).toInt(16)
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readNumber(): Number {
            skipWhitespace()
            val start = pos
            var isFloat = false
            if (input[pos] == '-') pos++
            require(pos < input.length && input[pos] in '0'..'9') { "Invalid number at $start" }
            while (pos < input.length && input[pos] in '0'..'9') pos++
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                require(pos < input.length && input[pos] in '0'..'9') { "Invalid fraction at $start" }
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                require(pos < input.length && input[pos] in '0'..'9') { "Invalid exponent at $start" }
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            val token = input.substring(start, pos)
            return if (!isFloat) {
                token.toLongOrNull() ?: token.toDouble()
            } else {
                token.toDouble()
            }
        }

        private fun expectLiteral(literal: String) {
            require(input.startsWith(literal, pos)) { "Expected '$literal' at $pos" }
            pos += literal.length
        }

        private fun expect(ch: Char) {
            skipWhitespace()
            require(pos < input.length && input[pos] == ch) { "Expected '$ch' at $pos" }
            pos++
        }

        private fun peek(): Char? = input.getOrNull(pos)

        private fun skipWhitespace() {
            while (pos < input.length && input[pos] in " \t\r\n") pos++
        }
    }
}

/**
 * The open notebook's pages and what is being done to them. Every edit goes through [edit], which
 * keeps the step for undo and saves the page shortly after; nothing has to be saved by hand.
 */
class ScrapbookController(
    private val scope: CoroutineScope,
    /** Where pages are written: one that outlives the screen, so a page still waiting when it closes is saved. */
    private val savingScope: CoroutineScope = scope,
    private val loadPages: suspend (String) -> List<Pair<Int, String>>,
    private val loadLegacy: suspend (String) -> List<StudyNoteEntry>,
    private val savePages: suspend (String, List<Pair<Int, String>>) -> Unit,
    private val loadPosition: (String) -> Int,
    private val savePosition: (String, Int) -> Unit,
    private val onStorageError: (Exception) -> Unit,
    private val onPlaced: ((notebookId: String, pageIndex: Int, item: ScrapItem) -> Unit)? = null,
    /** Pages were deleted, moved or copied, so anything that points at a page by its number is stale. */
    private val onPagesRearranged: ((notebookId: String) -> Unit)? = null,
) {
    var notebookId by mutableStateOf("")
        private set
    val pages = mutableStateListOf<ScrapPage>()
    var pageIndex by mutableStateOf(0)
        private set
    var mode by mutableStateOf("select")
    /** Beside a book the pen bar opens from the round button and stays until it is closed. */
    var penBarOpen by mutableStateOf(false)
    var selection by mutableStateOf(emptySet<String>())
    /** The box the reader has just come to from its book, while it lights up. */
    var lit by mutableStateOf<LitBox?>(null)
    /** A quote taken from the book that is waiting for a place on the page. */
    var pending by mutableStateOf<ScrapItem?>(null)
    /**
     * Touches on the sheet do not place the waiting quote before this time: right after a notebook
     * opens, or the notebook list closes, a touch is not a choice of place.
     */
    var placementHoldUntil = 0L

    /** True when a tap on the sheet may place the waiting quote now. */
    fun acceptsPlacementTap(now: Long = notebookUptimeMillis()) =
        pending != null && loaded && now >= placementHoldUntil

    var editing by mutableStateOf<String?>(null)
    var loaded by mutableStateOf(false)
        private set
    /** True while the device's own pen engine is taking the stylus on the sheet. */
    var nativePen by mutableStateOf(false)
    /** Where the sheet is on screen while the pen may write on it; null otherwise. */
    var penSheet by mutableStateOf<Rect?>(null)
    /** Counts pen touches on the sheet; each one folds the pen bar's open panel, as on a book page. */
    var penTouches by mutableStateOf(0)
    /** The pen bar's open panel, if any: the pen engine has to let the screen redraw when it opens or folds. */
    var penPanel by mutableStateOf<String?>(null)
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set
    var sheetBounds: Rect? = null
    /** Whether the open page is shown dark: the pen engine then writes in the ink that page shows. */
    var sheetDark by mutableStateOf(false)
    var dragPreview by mutableStateOf<ScrapItem?>(null)
        private set

    /** One undo step: a page as it was, or the whole run of pages before one was deleted, moved or copied. */
    private sealed interface UndoStep
    private data class PageStep(val index: Int, val before: ScrapPage) : UndoStep
    private data class LayoutStep(val pages: List<ScrapPage>, val index: Int) : UndoStep

    private val history = ArrayDeque<UndoStep>()
    /** The steps taken back, newest last, until something new is done on a page. */
    private val undone = ArrayDeque<UndoStep>()
    /** The steps of notebooks put away while the app runs, with the pages they apply to. */
    private class Resting(val pages: List<ScrapPage>, val history: List<UndoStep>, val undone: List<UndoStep>)
    private val resting = LinkedHashMap<String, Resting>()

    /** Puts the open notebook's steps aside, to be taken up when it is opened again as it was left. */
    private fun restHistory() {
        if (!loaded || notebookId.isEmpty() || history.isEmpty() && undone.isEmpty()) return
        resting.remove(notebookId)
        resting[notebookId] = Resting(pages.toList(), history.toList(), undone.toList())
        while (resting.size > RESTING_NOTEBOOKS) resting.remove(resting.keys.first())
    }

    private val dirty = mutableSetOf<Int>()
    private val queueLock = PlatformLock()
    private val queuedPages = linkedMapOf<String, MutableMap<Int, String>>()
    private var saveTimer: Job? = null
    private var writer: Job? = null
    private var loading: Job? = null
    private var nextId = 0L
    private var pendingSelection: Triple<String, Int, String>? = null

    val page: ScrapPage get() = pages.getOrNull(pageIndex) ?: ScrapPage()
    val itemCount: Int by derivedStateOf {
        pages.sumOf { scrapPageItemCount(it.items.size, it.strokes.isNotEmpty()) }
    }

    companion object {
        const val PLACEMENT_HOLD_MS = 600L
    }

    fun newId(prefix: String) = "$prefix-${notebookEpochMillis().toString(36)}-${nextId++}"

    fun requestSelection(id: String, page: Int, itemId: String) {
        if (id == notebookId && loaded) {
            goTo(page)
            selection = if (itemId.isNotEmpty()) setOf(itemId) else emptySet()
            lit = itemId.takeIf { it.isNotEmpty() }?.let(::LitBox)
            mode = "select"
            pendingSelection = null
        } else {
            pendingSelection = Triple(id, page, itemId)
        }
    }

    private fun updateCanUndo() {
        canUndo = history.any(::changesSomething)
        canRedo = undone.any(::changesSomething)
    }

    /** A new change ends the chance to bring back what was undone before it. */
    private fun forgetUndone() {
        undone.clear()
        canRedo = false
    }

    private fun changesSomething(step: UndoStep): Boolean = when (step) {
        is PageStep -> step.index in pages.indices && step.before != pages[step.index]
        is LayoutStep -> step.pages != pages.toList()
    }

    fun open(id: String, reload: Boolean = false) {
        if (id.isEmpty() || (id == notebookId && !reload && (loaded || loading?.isActive == true))) return
        finishEditing()
        flush()
        restHistory()
        loading?.cancel()
        saveTimer?.cancel()
        saveTimer = null
        dirty.clear()
        notebookId = id
        loaded = false
        // A quote waiting for a place follows the reader to the notebook they switch to.
        placementHoldUntil = notebookUptimeMillis() + PLACEMENT_HOLD_MS
        dragPreview = null
        pages.clear()
        history.clear()
        canUndo = false
        forgetUndone()
        selection = emptySet()
        editing = null
        loading = scope.launch {
            try {
                writer?.join()
                val queued = withPlatformLock(queueLock) { queuedPages[id]?.toMap().orEmpty() }
                // A queued empty payload is a page number that no longer exists.
                val stored = (loadPages(id).toMap() + queued).filterValues { it.isNotEmpty() }
                val restored = if (stored.isNotEmpty()) {
                    List(stored.keys.max() + 1) { index -> stored[index]?.let(::decodeScrapPage) ?: ScrapPage() }
                } else {
                    pagesFromEntries(loadLegacy(id)).also { migrated ->
                        val snapshot = migrated.encodeNonEmptyPages()
                        if (snapshot.isNotEmpty()) savePages(id, snapshot)
                    }
                }
                if (notebookId != id) return@launch
                pages.addAll(restored)
                val target = pendingSelection?.takeIf { it.first == id }
                pendingSelection = null
                pageIndex = (target?.second ?: loadPosition(id)).coerceIn(0, pages.lastIndex)
                if (target != null && target.third.isNotEmpty()) {
                    selection = setOf(target.third)
                    lit = LitBox(target.third)
                    mode = "select"
                }
                // Steps apply to the pages they were taken on; a notebook changed elsewhere since starts afresh.
                resting.remove(id)?.takeIf { it.pages == pages.toList() }?.let {
                    history.addAll(it.history)
                    undone.addAll(it.undone)
                }
                updateCanUndo()
                loaded = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onStorageError(error)
            }
        }
    }

    /** Drops queued and unsaved edits for a deleted notebook without flushing them to storage. */
    fun forget(id: String) {
        resting.remove(id)
        withPlatformLock(queueLock) { queuedPages.remove(id) }
        if (notebookId != id) return
        saveTimer?.cancel()
        saveTimer = null
        dirty.clear()
        loading?.cancel()
        loading = null
        dragPreview = null
        history.clear()
        canUndo = false
        forgetUndone()
        selection = emptySet()
        editing = null
        notebookId = ""
        pages.clear()
        loaded = false
    }

    /** Forgets the open notebook, for example after it is deleted. */
    fun close() {
        finishEditing()
        flush()
        restHistory()
        loading?.cancel()
        pending = null
        dragPreview = null
        history.clear()
        canUndo = false
        forgetUndone()
        selection = emptySet()
        editing = null
        notebookId = ""
        pages.clear()
        loaded = false
    }

    private fun selectPage(index: Int) {
        if (index !in pages.indices) return
        pageIndex = index
        savePosition(notebookId, index)
        selection = emptySet()
        editing = null
    }

    fun goTo(index: Int) {
        if (index !in pages.indices) return
        finishEditing()
        selectPage(index)
    }

    fun addPage() {
        if (!loaded) return
        finishEditing()
        // A page added after a step was undone would be lost if that step were taken forward again.
        forgetUndone()
        pages += pages.followingPage()
        selectPage(pages.lastIndex)
        markDirty(pageIndex)
    }

    fun edit(remember: Boolean = true, transform: (ScrapPage) -> ScrapPage) {
        if (!loaded || pageIndex !in pages.indices) return
        val before = pages[pageIndex]
        val after = transform(before)
        if (after == before) return
        forgetUndone()
        if (remember) remember(before)
        pages[pageIndex] = after
        updateCanUndo()
        markDirty(pageIndex)
    }

    fun setPageTemplate(template: String?) {
        val normalized = template?.trim()?.takeIf(::isValidPaperTemplateId)
        finishEditing()
        edit(remember = true) { it.copy(template = normalized) }
    }

    /**
     * Lets every page take the notebook's paper again: a page given a paper of its own loses it,
     * as one step that can be undone. A cover stays, since it is not paper.
     */
    fun clearPageTemplates() {
        if (!loaded) return
        finishEditing()
        val updated = pages.map { page ->
            if (page.template != null && !isCoverTemplateId(page.template)) page.copy(template = null) else page
        }
        if (updated != pages.toList()) changeLayout(updated, pageIndex)
    }

    /** Whether some page has a paper of its own, other than a cover. */
    val hasOwnPapers: Boolean
        get() = pages.any { it.template != null && !isCoverTemplateId(it.template) }

    /** Turns an empty page on its side or upright again; a page with something on it stays as it is. */
    fun setPageLandscape(landscape: Boolean) {
        finishEditing()
        edit(remember = true) { if (it.items.isEmpty() && it.strokes.isEmpty()) it.copy(landscape = landscape) else it }
    }

    /** Keeps the page as it is now as one undo step, for an edit that then changes it many times. */
    fun checkpoint() {
        if (loaded && pageIndex in pages.indices) remember(pages[pageIndex])
    }

    private fun remember(before: ScrapPage, index: Int = pageIndex) = remember(PageStep(index, before))

    private fun remember(step: UndoStep) {
        if (history.lastOrNull() == step) return
        history.addLast(step)
        while (history.size > SCRAP_UNDO_STEPS) history.removeFirst()
        updateCanUndo()
    }

    fun undo() = stepBack(history, undone)

    /** Brings back the last step undone, as long as nothing new was done since. */
    fun redo() = stepBack(undone, history)

    /**
     * Takes the newest step of [from] that changes anything, puts the pages back as it has them,
     * and keeps what they were on [to], so the step can be taken the other way.
     */
    private fun stepBack(from: ArrayDeque<UndoStep>, to: ArrayDeque<UndoStep>) {
        editing = null
        while (from.isNotEmpty()) {
            val step = from.removeLast()
            if (!changesSomething(step)) continue
            when (step) {
                is PageStep -> {
                    to.addLast(PageStep(step.index, pages[step.index]))
                    pages[step.index] = step.before
                    updateCanUndo()
                    selectPage(step.index)
                    markDirty(step.index)
                }
                is LayoutStep -> {
                    to.addLast(LayoutStep(pages.toList(), pageIndex))
                    rearrange(step.pages, step.index)
                }
            }
            while (to.size > SCRAP_UNDO_STEPS) to.removeFirst()
            updateCanUndo()
            return
        }
        updateCanUndo()
    }

    /** Takes out the page at [index]; the last page left is never taken out. */
    fun deletePage(index: Int = pageIndex) {
        if (!loaded || pages.size <= 1 || index !in pages.indices) return
        finishEditing()
        changeLayout(pages.toList().withoutPage(index), min(index, pages.size - 2))
    }

    /** Moves the page at [from] to [to], and goes with it. */
    fun movePage(from: Int, to: Int) {
        if (!loaded || from == to || from !in pages.indices || to !in pages.indices) return
        finishEditing()
        changeLayout(pages.toList().movingPage(from, to), to)
    }

    /** Puts a copy of the page at [index] right after it, and goes to the copy. */
    fun duplicatePage(index: Int = pageIndex) {
        if (!loaded || index !in pages.indices) return
        finishEditing()
        changeLayout(pages.toList().withDuplicate(index, ::newId), index + 1)
    }

    private fun changeLayout(updated: List<ScrapPage>, target: Int) {
        forgetUndone()
        remember(LayoutStep(pages.toList(), pageIndex))
        rearrange(updated, target)
    }

    /**
     * Replaces the run of pages and saves every page number whose content changed. A number past the
     * new end is saved as gone, so its row is taken out of storage and the page does not come back.
     */
    private fun rearrange(updated: List<ScrapPage>, target: Int) {
        val changed = (0 until max(pages.size, updated.size)).filter { pages.getOrNull(it) != updated.getOrNull(it) }
        pages.clear()
        pages.addAll(updated)
        changed.forEach(::markDirty)
        updateCanUndo()
        selectPage(target.coerceIn(0, pages.lastIndex))
        if (changed.isNotEmpty()) onPagesRearranged?.invoke(notebookId)
    }

    fun addEntry(entry: StudyNoteEntry) {
        if (!loaded) return
        finishEditing()
        val current = pages.toList()
        forgetUndone()
        val (updated, targetPage) = appendEntryToPages(current, entry)
        while (pages.size < updated.size) pages += ScrapPage()
        for (index in updated.indices) {
            if (pages[index] != updated[index]) {
                if (index == targetPage) remember(pages[index], index)
                pages[index] = updated[index]
                markDirty(index)
            }
        }
        updateCanUndo()
        selectPage(targetPage)
    }

    /**
     * Puts [quote] at the end of notebook [id], open here or not, and returns where it stands once it
     * is stored. Throws when it could not be stored, so nobody is told of a quote that is not there.
     */
    suspend fun storeQuote(id: String, quote: ScrapItem): QuotePlace {
        lateinit var place: QuotePlace
        changeStored(id) { pages -> pages.withQuoteAtEnd(quote).also { place = it.second }.first }
        // On the page in sight it lights up, so it is found at once.
        if (id == notebookId && loaded && place.page == pageIndex) lit = LitBox(quote.id)
        return place
    }

    /**
     * Puts [entry] at the end of notebook [id], open here or not, and returns where it stands once
     * it is stored. Its quote, the words written to it and the hand's own lines land together, as a
     * live note's do.
     */
    suspend fun storeEntry(id: String, entry: StudyNoteEntry): QuotePlace {
        lateinit var place: QuotePlace
        changeStored(id) { pages ->
            val (updated, at) = appendEntryToPages(pages, entry)
            place = QuotePlace(at, madePage = updated.size > pages.size)
            updated
        }
        return place
    }

    /**
     * Takes the quote [itemId] from the end of one notebook to the end of another. It is stored in
     * the second before it leaves the first; null when it is no longer in the first.
     */
    suspend fun moveQuote(from: String, to: String, itemId: String, madePage: Boolean): QuotePlace? {
        var found: ScrapItem? = null
        changeStored(from) { pages ->
            found = pages.firstNotNullOfOrNull { page -> page.items.firstOrNull { it.id == itemId } }
            pages
        }
        val quote = found ?: return null
        val place = storeQuote(to, quote)
        if (from != to) changeStored(from) { it.withoutQuote(itemId, madePage) }
        return place
    }

    /**
     * Takes the quotes [items] off the pages of notebook [id], and nothing else. [taken] is told of
     * them before that is stored, so a store that fails halfway leaves nothing without its way back.
     */
    suspend fun takeQuotes(id: String, items: Set<String>, taken: (List<TakenQuote>) -> Unit) =
        changeStored(id) { pages -> pages.takingQuotes(items).also { taken(it.second) }.first }

    /** Puts quotes taken by [takeQuotes] back on their pages of notebook [id]. */
    suspend fun putQuotesBack(id: String, taken: List<TakenQuote>) = changeStored(id) { it.withQuotesBack(taken) }

    /** Changes the pages of notebook [id] and waits until they are stored; an open notebook is changed as one step that can be undone. */
    private suspend fun changeStored(id: String, change: (List<ScrapPage>) -> List<ScrapPage>) {
        if (id == notebookId) loading?.join()
        if (id == notebookId && loaded) {
            finishEditing()
            val before = pages.toList()
            val after = change(before)
            if (after == before) return
            changeLayout(after, pageIndex)
            awaitWrites()
            return
        }
        // What was last written there may still be on its way to storage.
        awaitWrites()
        val stored = loadPages(id).filter { it.second.isNotEmpty() }
        val before = if (stored.isNotEmpty()) decodeScrapPages(stored) else pagesFromEntries(loadLegacy(id))
        val after = change(before)
        if (after == before) return
        val known = stored.map { it.first }.toSet()
        savePages(id, (0 until max(before.size, after.size)).mapNotNull { index ->
            val page = after.getOrNull(index)
            when {
                page == null -> (index to SCRAP_PAGE_GONE).takeIf { index in known }
                page != before.getOrNull(index) || (index !in known && !page.isEmpty) -> index to page.encode()
                else -> null
            }
        })
        // Opened while this was being stored, it was read without the change.
        if (id == notebookId) open(id, reload = true)
    }

    /** Puts the waiting quote at a point on the page, with its top-left corner there. */
    fun place(x: Float, y: Float) {
        val item = pending?.takeIf { loaded } ?: return
        pending = null
        placeItem(item, x, y)
    }

    private fun placeItem(item: ScrapItem, x: Float, y: Float) {
        finishEditing()
        edit { it.placed(item, x, y) }
        selection = setOf(item.id)
        mode = "select"
        onPlaced?.invoke(notebookId, pageIndex, item)
    }

    fun previewDrop(item: ScrapItem, root: Offset) {
        val at = dropPosition(root)
        dragPreview = at?.let { item.at(it.x, it.y) }
    }

    fun drop(item: ScrapItem, root: Offset): Boolean {
        val at = dropPosition(root)
        dragPreview = null
        if (at == null) return false
        pending = null
        placeItem(item, at.x, at.y)
        return true
    }

    fun cancelDrag() {
        dragPreview = null
    }

    private fun dropPosition(root: Offset): Offset? {
        if (root == Offset.Unspecified) return null
        val sheet = sheetBounds?.takeIf { loaded && !it.isEmpty && it.contains(root) } ?: return null
        return Offset((root.x - sheet.left) * page.width / sheet.width, (root.y - sheet.top) * page.height / sheet.height)
    }

    /** Puts the waiting quote in the first free spot, on a new page if this one is full. */
    fun placeAuto() {
        val item = pending?.takeIf { loaded } ?: return
        val height = estimateScrapHeight(item.text, item.w, item.isQuote)
        val spot = page.firstFreeSpot(item.w, height)
        if (spot == null) {
            forgetUndone()
            pages += pages.followingPage()
            goTo(pages.lastIndex)
            markDirty(pageIndex)
            place(SCRAP_MARGIN, SCRAP_MARGIN)
        } else place(spot.first, spot.second)
    }

    fun addText(x: Float, y: Float): String {
        val id = newId("t")
        val width = min(520f, page.width - x.coerceIn(0f, page.width - 200f))
        edit { it.placed(ScrapItem(id, "text", 0f, 0f, max(200f, width), ""), x, y) }
        editing = id
        return id
    }

    /** Sets the box being typed in one size larger or smaller; like the typing, it is one step with the rest of it. */
    fun resizeTyping(larger: Boolean) {
        val id = editing ?: return
        edit(remember = false) { page ->
            page.copy(items = page.items.map { if (it.id == id && !it.isQuote) it.copy(textScale = nextTextScale(it.textScale, larger)) else it })
        }
    }

    /** Ends typing in a box; a box left empty is taken off the page again. */
    fun finishEditing() {
        val id = editing ?: return
        editing = null
        if (page.items.firstOrNull { it.id == id }?.text.isNullOrBlank()) edit(remember = false) { it.without(setOf(id)) }
        updateCanUndo()
    }

    fun deleteSelection() {
        val ids = selection
        if (ids.isEmpty()) return
        edit { it.without(ids) }
        selection = emptySet()
    }

    /** Lays a copy beside each picked box and picks the copies, so that they can be moved at once. */
    fun duplicateSelection() {
        if (!loaded || pageIndex !in pages.indices) return
        val (copied, ids) = page.withCopies(selection, ::newId)
        if (ids.isEmpty()) return
        edit { copied }
        selection = ids
    }

    /** Both pen engines edit the same page and undo history. Returns true for a scribble erase. */
    fun commitPenStroke(
        samples: List<InkSample>,
        tool: String,
        width: Float,
        color: String,
        eraseMode: String?,
        scribbleErase: Boolean,
    ): Boolean {
        if (samples.isEmpty()) return false
        // The pens measure every sheet as an upright one; a sheet on its side is stretched to fit.
        val sheet = page
        @Suppress("NAME_SHADOWING")
        val samples = if (!sheet.landscape) samples else samples.map {
            it.copy(x = it.x * sheet.width / READER_INK_WIDTH, y = it.y * sheet.height / READER_INK_HEIGHT)
        }
        if (eraseMode != null) {
            val sweep = samples.map { it.x to it.y }
            edit { it.erased(eraseMode, penEraserRadius(eraseMode), sweep) { newId("s") } }
            return false
        }
        if (scribbleErase && tool in scribbleEraseTools) {
            val erased = page.scribbleErased(samples.map { it.x to it.y })
            if (erased !== page) {
                edit { erased }
                return true
            }
        }
        val stroke = penStroke(newId("s"), width, notebookInkColor(tool, color), tool, samples)
        edit { it.copy(strokes = it.strokes + stroke) }
        return false
    }

    /** Draws [shape] between the two ends of a drag, all in the sheet's own units. */
    fun commitShape(shape: String, dash: String, from: Pair<Float, Float>, to: Pair<Float, Float>, width: Float, color: String) {
        val points = shapeOnSheet(page, shape, from, to) ?: return
        val stroke = ScrapStroke(newId("s"), width, color, points, "shapes", dash = dash.takeIf { it != "solid" }.orEmpty())
        edit { it.copy(strokes = it.strokes + stroke) }
    }

    /** Fills the closed line round a touched place; false where no line closes round it. */
    fun fillAt(x: Float, y: Float, color: String): Boolean {
        val lines = page.strokes.map { DemoStroke(it.width, it.color, encodeInkSamples(it.samples()), it.kind) }
        val area = findEnclosingClosedPolygon(lines, x, y) ?: return false
        val fill = ScrapStroke(newId("s"), 2f, color, area, "fill")
        edit { page ->
            val old = page.strokes.indexOfLast { it.kind == "fill" && fillsSameArea(it.samples().map { at -> at.x to at.y }, area) }
            page.copy(strokes = if (old < 0) page.strokes + fill else page.strokes.toMutableList().also { it[old] = fill })
        }
        return true
    }

    private fun markDirty(index: Int) {
        dirty += index
        saveTimer?.cancel()
        saveTimer = scope.launch {
            delay(400)
            queueDirty()
            startWriter()
        }
    }

    /** Saves what is waiting right away, before the notebook or the screen goes away. */
    fun flush() {
        saveTimer?.cancel()
        queueDirty()
        startWriter()
    }

    suspend fun awaitWrites() {
        flush()
        while (true) {
            val active = writer ?: break
            active.join()
        }
        check(withPlatformLock(queueLock) { queuedPages.isEmpty() }) { "Notebook pages could not be written" }
    }

    private fun queueDirty() {
        if (dirty.isEmpty() || notebookId.isEmpty()) return
        withPlatformLock(queueLock) {
            val queue = queuedPages.getOrPut(notebookId) { linkedMapOf() }
            for (index in dirty) queue[index] = pages.getOrNull(index)?.encode() ?: SCRAP_PAGE_GONE
        }
        dirty.clear()
    }

    /** Never cancel an in-flight write. The next batch replaces only older versions of its pages. */
    private fun startWriter() {
        val hasQueued = withPlatformLock(queueLock) { queuedPages.isNotEmpty() }
        if (writer?.isActive == true || !hasQueued) return
        // Created idle and recorded before it starts: on an immediate dispatcher a write that does not
        // suspend would otherwise finish, and clear the writer, before the writer was ever set.
        lateinit var launched: Job
        launched = savingScope.launch(start = CoroutineStart.LAZY) {
            var failed = false
            try {
                while (true) {
                    val (id, snapshot) = withPlatformLock(queueLock) {
                        val entry = queuedPages.entries.firstOrNull() ?: return@withPlatformLock null
                        entry.key to entry.value.toList()
                    } ?: break
                    savePages(id, snapshot)
                    withPlatformLock(queueLock) {
                        val queue = queuedPages[id] ?: return@withPlatformLock
                        for ((index, payload) in snapshot) if (queue[index] == payload) queue.remove(index)
                        if (queue.isEmpty()) queuedPages.remove(id)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                failed = true
                onStorageError(error)
            } finally {
                if (writer === launched) writer = null
                if (!failed && withPlatformLock(queueLock) { queuedPages.isNotEmpty() }) startWriter()
            }
        }
        writer = launched
        launched.start()
    }
}

/**
 * Takes the eraser's sweep off a notebook page, in the reader's eraser modes: "stroke" removes the
 * strokes it touches, "partial" rubs out only the ink under it, and "area" also clears a closed
 * loop's inside. Untouched strokes keep their ids; the pieces left of a rubbed stroke get new ones.
 */
fun ScrapPage.erased(mode: String, radius: Float, sweep: List<Pair<Float, Float>>, newId: () -> String): ScrapPage {
    if (strokes.isEmpty() || sweep.isEmpty()) return this
    val demo = strokes.map { stroke ->
        DemoStroke(stroke.width, stroke.color, encodeInkSamples(stroke.samples()), stroke.kind, dash = stroke.dash)
    }
    val originals = demo.zip(strokes).toMap()
    val left = eraseStrokesWithMode(
        demo, sweep, radius, areaMode = mode != "stroke", fillLoop = mode == "area",
    )
    if (left == demo) return this
    return copy(strokes = left.map { piece ->
        originals[piece] ?: penStroke(newId(), piece.w, piece.c, piece.kind, parseInkSamples(piece.pts)).copy(dash = piece.dash)
    })
}

fun ScrapPage.scribbleErased(
    sweep: List<Pair<Float, Float>>,
    radius: Float = penEraserRadius("stroke"),
): ScrapPage {
    if (strokes.isEmpty() || sweep.size < 6) return this
    val demo = strokes.map { stroke ->
        DemoStroke(stroke.width, stroke.color, encodeInkSamples(stroke.samples()), stroke.kind, dash = stroke.dash)
    }
    val removed = findScribbleErasedIndices(demo, sweep, radius)
    if (removed.isEmpty()) return this
    return copy(strokes = strokes.filterIndexed { index, _ -> index !in removed })
}

/** The points of [shape] dragged [from] one place [to] another on [sheet], or null for a touch that never moved. */
fun shapeOnSheet(sheet: ScrapPage, shape: String, from: Pair<Float, Float>, to: Pair<Float, Float>): List<Pair<Float, Float>>? {
    fun held(at: Pair<Float, Float>) = at.first.coerceIn(0f, sheet.width) to at.second.coerceIn(0f, sheet.height)
    val start = held(from)
    val end = held(to)
    if (max(kotlin.math.abs(end.first - start.first), kotlin.math.abs(end.second - start.second)) < SHAPE_LEAST) return null
    return buildShapeStrokePoints(shape, start, end).map(::held)
}

/** A drag shorter than this, in sheet units, is a touch and not a shape. */
private const val SHAPE_LEAST = 6f

/** One coming to the box [id] of a page: a new one each time, so that the same box lights up again. */
class LitBox(val id: String)
