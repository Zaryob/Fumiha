package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import kotlin.math.roundToInt

data class DemoBook(
    val id: Int,
    val t: String,
    val a: String,
    val f: String,
    val p: Int,
    val series: String,
    val sn: Int,
    val tags: List<String>,
    val mb: Double,
    val dir: String,
    val last: Int,
    val added: Int,
    val pages: Int,
    val fixed: Boolean,
    val filename: String = "",
    val favorite: Boolean = false,
    val folderIds: Set<String> = emptySet(),
    val openedAt: Long = -last.toLong(),
    val addedAt: Long = added.toLong(),
    val positionLabel: String = "",
)

data class DemoShelf(val n: String, val ids: List<Int>, val catalogId: Long? = null)
data class CatalogFolder(val id: String, val name: String, val parent: String?, val bookCount: Int)
data class CatalogSource(val uri: String, val name: String, val bookCount: Int)
data class ReaderResult(
    val id: String,
    val text: String,
    val page: Int,
    val style: String = "",
    val colorIndex: Int = -1,
    val chapter: String = "",
    val createdAt: Long = 0L,
    val note: String = "",
    val quote: String = "",
)
enum class CatalogNoteKind { HIGHLIGHT, UNDERLINE, NOTEBOOK }
data class CatalogNoteResult(val id: String, val book: Int, val page: Int?, val quote: String, val note: String, val kind: CatalogNoteKind)
/**
 * Reading time for the statistics screen. [daysMillis] runs Monday to Sunday of this week; [booksMillis] is every
 * book's time ever, and the two other maps are each book's time today and this week.
 */
data class CatalogReadingStats(
    val todayMillis: Long,
    val daysMillis: List<Long>,
    val totalMillis: Long,
    val booksMillis: Map<Int, Long>,
    val todayBooksMillis: Map<Int, Long> = emptyMap(),
    val weekBooksMillis: Map<Int, Long> = emptyMap(),
)
data class InkProjection(val left: Float, val top: Float, val width: Float, val height: Float)
data class CatalogView(
    val folders: List<CatalogFolder> = emptyList(),
    val shelves: List<DemoShelf> = emptyList(),
    val recent: List<DemoBook> = emptyList(),
    val sources: List<CatalogSource> = emptyList(),
    val loading: Boolean = false,
    val hasSources: Boolean = false,
    val appVersion: String = "",
)
data class DemoStroke(
    val w: Float,
    val c: String,
    val pts: String,
    val kind: String = "",
    val pageWidth: Float = 0f,
    val paperAspect: Float = 0f,
    /** A shape's line style, one of [shapeLineStyles]; empty for a solid line. */
    val dash: String = "",
    /** Text content for a keyboard text-box annotation on the ink layer (`kind == "textbox"`). */
    val text: String = "",
)

fun DemoStroke.inkFields(): Map<String, Any> =
    mapOf("w" to w, "c" to c, "pts" to pts, "kind" to kind, "pageWidth" to pageWidth, "paperAspect" to paperAspect) +
        (if (dash.isNotEmpty()) mapOf("dash" to dash) else emptyMap()) +
        (if (text.isNotEmpty()) mapOf("text" to text) else emptyMap())

val penMarkTools = setOf("marker", "underline", "strike")

/**
 * A passage marked line by line is one mark to the reader, not one per line. Marks of the same
 * kind and colour drawn one after another on neighbouring lines are grouped; each group lists the
 * positions of its strokes in [strokes], in drawing order.
 */
fun inkMarkGroups(strokes: List<DemoStroke>): List<List<Int>> {
    val groups = mutableListOf<MutableList<Int>>()
    var previous: DemoStroke? = null
    var previousTop = 0f
    var previousBottom = 0f
    strokes.forEachIndexed { index, stroke ->
        if (stroke.kind !in penMarkTools) return@forEachIndexed
        val ys = parseStrokePoints(stroke.pts).map { it.second }.filter { it.isFinite() }
        if (ys.isEmpty()) return@forEachIndexed
        val top = ys.min() - stroke.pageWidth / 2
        val bottom = ys.max() + stroke.pageWidth / 2
        val reach = maxOf(stroke.pageWidth * INK_MARK_LINE_REACH, INK_MARK_MIN_REACH)
        val last = previous
        val joins = last != null && last.kind == stroke.kind && last.c == stroke.c &&
            top - previousBottom <= reach && previousTop - bottom <= reach
        if (joins) groups.last() += index else groups += mutableListOf(index)
        previous = stroke
        previousTop = top
        previousBottom = bottom
    }
    return groups
}

// How far apart, in page ink units, two marks may sit and still belong to neighbouring lines.
private const val INK_MARK_LINE_REACH = 1.6f
private const val INK_MARK_MIN_REACH = 34f

fun penToolWidth(tool: String, width: Float): Float = width * when (tool) {
    "pencil" -> 0.75f
    "brush" -> 1.9f
    "marker" -> 4.8f
    "underline", "strike" -> 0.7f
    "lasso" -> 1.1f
    "charcoal" -> 1.6f
    "calligraphy", "calligraphyLeft" -> 2.5f
    else -> 1f
}

/** The colour a notebook stroke keeps from the pen in hand, including marker transparency. */
fun notebookInkColor(tool: String, hex: String): String {
    val clean = hex.trim().removePrefix("#")
    val rgb = when (clean.length) {
        3 -> clean.map { "$it$it" }.joinToString("")
        6 -> clean
        8 -> clean.takeLast(6)
        else -> "1E1D1B"
    }
    return if (tool == "marker") "#66$rgb" else "#$rgb"
}

fun penEraserRadius(mode: String): Float = if (mode == "area") 34f else 18f

/**
 * The eraser's modes: "stroke" takes whole strokes it touches, "partial" rubs out only the ink
 * under it like a real eraser, and "area" also clears what a closed loop encloses.
 */
fun penEraseMode(saved: String): String = saved.takeIf { it == "area" || it == "partial" } ?: "stroke"

fun parseDemoStroke(map: Map<*, *>): DemoStroke = DemoStroke(
    w = (map["w"] as? Number)?.toFloat() ?: 3f,
    c = map["c"]?.toString() ?: "#1E1D1B",
    pts = map["pts"]?.toString().orEmpty(),
    kind = map["kind"]?.toString().orEmpty(),
    pageWidth = (map["pageWidth"] as? Number)?.toFloat() ?: 0f,
    paperAspect = (map["paperAspect"] as? Number)?.toFloat() ?: 0f,
    dash = map["dash"]?.toString()?.takeIf { it in shapeLineStyles }.orEmpty(),
    text = map["text"]?.toString().orEmpty(),
)

fun parseInkFieldsList(items: List<Any?>): List<DemoStroke> = items.mapNotNull { item ->
    (item as? Map<*, *>)?.let(::parseDemoStroke)
}

fun encodeInkFieldsList(strokes: List<DemoStroke>): List<Map<String, Any>> = strokes.map(DemoStroke::inkFields)

fun snapLinearMarkPoints(points: List<Pair<Float, Float>>, tool: String): List<Pair<Float, Float>> {
    if (tool != "underline" && tool != "strike" || points.size < 2) return points
    val start = points.first()
    val end = points.last()
    val dx = kotlin.math.abs(end.first - start.first)
    val dy = kotlin.math.abs(end.second - start.second)
    val horizontalSnap = dx >= maxOf(dy * 0.5f, 12f) || dy <= 18f
    return if (horizontalSnap) {
        val avgY = points.map { it.second }.average().toFloat()
        listOf(start.first to avgY, end.first to avgY)
    } else {
        listOf(start, end)
    }
}

// A marker keeps its full colour but is multiplied onto the page, so the print underneath stays
// black instead of being washed out (translucent) or painted over (opaque). Only untyped wide
// strokes from older saves keep the translucent highlighter look.
fun inkMultipliesOntoPage(kind: String): Boolean = kind == "marker" || kind == "fill"

fun inkStrokeOpacity(kind: String, width: Float): Float = when {
    kind.isEmpty() && width >= 10f -> 0.32f
    kind == "fill" -> 0.42f
    kind == "pencil" -> 0.74f
    kind == "charcoal" -> 0.82f
    else -> 1f
}

/** Minutes the screen may be left untouched before it sleeps; 0 is off. Settings and the reader offer the same ones. */
val screenSleepMinutes = listOf(0, 15, 30, 45, 60, 90)

val readerPenTips = listOf("pen", "brush", "ballpoint", "pencil", "marker", "charcoal", "calligraphy", "calligraphyLeft")

const val PEN_SLOT_MIN = 1
const val PEN_SLOT_DEFAULT = 3
const val PEN_SLOT_MAX = 5

fun defaultPenPreset(index: Int): ReaderPenPreset {
    val tool = when (index) {
        0 -> "pen"
        1, 2 -> "marker"
        3 -> "ballpoint"
        else -> "pencil"
    }
    val color = when (index) {
        1 -> "#D4A017"
        2 -> "#2E5E8E"
        3 -> "#B84336"
        4 -> "#3D7051"
        else -> "#1E1D1B"
    }
    val width = if (index >= 4) 4 else 3
    return ReaderPenPreset(tool, width, color)
}

/** 16 e-ink-friendly pen colors (preserving the original 5 in front). */
val penPalette16: List<Pair<String, String>> = listOf(
    "#1E1D1B" to "Siyah",
    "#2E5E8E" to "Mavi",
    "#D4A017" to "Sarı",
    "#B84336" to "Kırmızı",
    "#3D7051" to "Yeşil",
    "#6B4E9B" to "Mor",
    "#C86A28" to "Turuncu",
    "#1E7A8C" to "Turkuaz",
    "#6E473B" to "Kahverengi",
    "#B44B7D" to "Pembe",
    "#4E5D6C" to "Arduvaz",
    "#7D8C38" to "Zeytin",
    "#8C867C" to "Gri",
    "#3A7BD5" to "Gök mavisi",
    "#D98C5F" to "Mercan",
    "#F2EFE9" to "Beyaz",
)

/**
 * The nibs the fountain pen tip writes with, as on the device's own pen bar: the round nib and the
 * square calligraphy nib held for the right hand or the left.
 */
val fountainPenNibs = listOf("pen", "calligraphy", "calligraphyLeft")
val readerPenPresetKeys = (0 until PEN_SLOT_MAX).flatMap { index -> listOf("tool", "w", "color").map { "r.pen.presets.$index.$it" } }
data class ReaderPenPreset(val tool: String, val width: Int, val color: String)

const val PEN_WIDTH_MIN = 1
const val PEN_WIDTH_MAX = 18

/** Tools whose options panel opens with the tool and is hidden by tapping the selected tool again. */
val penPanelTools = listOf("eraser", "shapes", "lasso")

/** Maps a position along the thickness rail (0 = thin end, 1 = thick end) to a stored pen width. */
fun penWidthAtFraction(fraction: Float): Int {
    if (fraction.isNaN()) return PEN_WIDTH_MIN
    val span = PEN_WIDTH_MAX - PEN_WIDTH_MIN
    return PEN_WIDTH_MIN + (fraction.coerceIn(0f, 1f) * span).roundToInt()
}

fun penWidthFraction(width: Int): Float =
    (width.coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX) - PEN_WIDTH_MIN).toFloat() / (PEN_WIDTH_MAX - PEN_WIDTH_MIN)

const val READER_INK_WIDTH = 1000
const val READER_INK_HEIGHT = 1333

/**
 * An EPUB page has no fixed number: the same position starts other text at another font size,
 * margin or screen size. Its ink is saved on a sheet of the layout it was written in, numbered
 * `layout * EPUB_INK_LAYOUT_STRIDE + turn * EPUB_INK_TURN_STRIDE + position`, so it shows again
 * only on that layout.
 *
 * One position can take more than one screen, and each screen has its own sheet: the turn says
 * which screen of its chapter it is. Sheets written before screens were told apart have no turn (0).
 */
const val EPUB_INK_LAYOUT_STRIDE = 10_000_000
private const val EPUB_INK_LAYOUTS = 199
private const val EPUB_INK_TURN_STRIDE = 100_000
private const val EPUB_INK_TURNS = 97

/** The layout number an EPUB ink sheet is saved under, from a description of the layout. */
fun epubInkLayout(signature: String): Int = (signature.hashCode() and Int.MAX_VALUE) % EPUB_INK_LAYOUTS + 1

/**
 * The sheet of [position] on [layout]: the one of the [screen]th screen of its chapter, or with
 * null the one every screen of the position shared before screens were told apart.
 */
fun epubInkSheet(layout: Int, position: Int, screen: Int? = null): Int =
    layout * EPUB_INK_LAYOUT_STRIDE + (screen?.let { it.mod(EPUB_INK_TURNS) + 1 } ?: 0) * EPUB_INK_TURN_STRIDE +
        position.coerceIn(1, EPUB_INK_TURN_STRIDE - 1)

/** Where ink goes for the moment between a page turn and the page saying which screen it shows. */
fun epubInkWaitingSheet(layout: Int, position: Int): Int =
    layout * EPUB_INK_LAYOUT_STRIDE + (EPUB_INK_TURNS + 1) * EPUB_INK_TURN_STRIDE + position.coerceIn(1, EPUB_INK_TURN_STRIDE - 1)

/** The page, or the EPUB position, an ink sheet is shown under in lists and exports. */
fun inkSheetPage(sheet: Int): Int = sheet % EPUB_INK_LAYOUT_STRIDE % EPUB_INK_TURN_STRIDE

internal data class Fixture(
    val initial: Map<String, Any?>,
    val tours: List<Map<String, Any?>>,
    val books: List<DemoBook>,
    val shelves: List<DemoShelf>,
    val sampleDocument: DocumentTimeline?,
)

@ConsistentCopyVisibility
data class UiState internal constructor(
    internal val fields: Map<String, Any?>,
    internal val fixture: Fixture,
    val books: List<DemoBook>,
    val catalog: CatalogView? = null,
    private val openDocument: DocumentTimeline? = null,
) {
    fun value(path: String): Any? = path.split('.').fold(fields as Any?) { node, key ->
        (node as? Map<*, *>)?.get(key)
    }
    fun s(path: String, default: String = "") = value(path)?.toString() ?: default
    fun b(path: String, default: Boolean = false) = value(path) as? Boolean ?: default
    fun i(path: String, default: Int = 0) = (value(path) as? Number)?.toInt() ?: default
    /** A wall clock value, which an Int would cut down; the profile's save time is one. */
    fun l(path: String, default: Long = 0L) = (value(path) as? Number)?.toLong() ?: default
    fun n(path: String, default: Double = 0.0) = (value(path) as? Number)?.toDouble() ?: default
    fun list(path: String): List<Any?> = value(path) as? List<*> ?: emptyList()
    fun strings(path: String) = list(path).filterIsInstance<String>()
    fun ints(path: String) = list(path).filterIsInstance<Number>().map(Number::toInt)

    val shelves get() = catalog?.shelves ?: fixture.shelves
    val recent get() = catalog?.recent ?: books.filter { it.p in 1..99 }.sortedBy { it.last }.take(12)
    val leftHand get() = s("hand") == "left"
    /** The open book runs from right to left, so the page after this one lies to the left. */
    val rightToLeft get() = b("r.rtl")
    /** Forward lies on the left: in a right-to-left book, and for the left hand, which has it there already. */
    val forwardOnLeft get() = rightToLeft && !leftHand
    /** The touch zones as the open book has them. */
    fun readerZones(): List<String> = strings("zones").let { if (forwardOnLeft) mirrorTouchZones(it) else it }
    val color get() = b("color")
    /** Marks are drawn in their colours, unless the screen shows only greys, where they are a light grey. */
    val markColors get() = color && !b("dev.mono")
    val document get() = openDocument ?: fixture.sampleDocument ?: emptyDocument

    fun withCatalog(books: List<DemoBook>, catalog: CatalogView) = copy(books = books, catalog = catalog)
    fun withDocument(document: DocumentTimeline?) = copy(openDocument = document)
    fun reduce(action: String) = Reducer(this).dispatch(action)
    fun update(vararg values: Pair<String, Any?>) = Reducer(this).update(values)

    /**
     * The sheet the page in view writes its ink on: the page number, or in an EPUB its position
     * on the layout it is read in (see [EPUB_INK_LAYOUT_STRIDE]).
     */
    fun inkSheet(): Int = if (b("r.epub")) {
        // A sheet of another position is left from before a chapter turn and is not this page's.
        i("r.inkSheet").takeIf { it > 0 && inkSheetPage(it) == i("r.page") } ?: i("r.page")
    } else {
        i("r.page")
    }

    internal fun inkKey(split: Boolean = false) = if (split) {
        "r.splitInk.${i("r.book")}"
    } else {
        "r.ink.${i("r.book")}:${inkSheet()}"
    }

    fun undoKey(split: Boolean = false) = if (split) {
        "r.undoSplitInk.${i("r.book")}"
    } else {
        "r.undoInk.${i("r.book")}:${inkSheet()}"
    }

    fun redoKey(split: Boolean = false) = if (split) {
        "r.redoSplitInk.${i("r.book")}"
    } else {
        "r.redoInk.${i("r.book")}:${inkSheet()}"
    }

    fun canUndoInk(split: Boolean = false): Boolean = list(undoKey(split)).isNotEmpty()
    fun canRedoInk(split: Boolean = false): Boolean = list(redoKey(split)).isNotEmpty()
    fun canUndoPadInk(prefix: String): Boolean = list(if (prefix == "note") "r.tool.undo" else "r.live.undo").isNotEmpty()

    fun ink(split: Boolean = false) = inkStrokes(list(inkKey(split)))

    fun pageInk(page: Int) = inkStrokes(list("r.ink.${i("r.book")}:$page"))

    private fun inkStrokes(strokes: List<Any?>) = strokes.mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke(
                (it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString(),
                it["kind"] as? String ?: "", (it["pageWidth"] as? Number)?.toFloat() ?: 0f,
                (it["paperAspect"] as? Number)?.toFloat() ?: 0f,
                (it["dash"] as? String)?.takeIf { dash -> dash in shapeLineStyles }.orEmpty(),
                it["text"] as? String ?: "",
            )
        }
    }

    fun redoInk(split: Boolean = false): List<DemoStroke> {
        val raw = list(redoKey(split))
        val last = raw.lastOrNull()
        return if (last is List<*>) inkStrokes(last) else inkStrokes(raw)
    }

    /** The handwriting on the note card of a highlight. */
    fun noteCardInk() = padInk("r.tool.ink")
    fun liveNoteInk() = padInk("r.live.ink")
    private fun padInk(key: String) = list(key).mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke(
                (it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString(),
                paperAspect = (it["paperAspect"] as? Number)?.toFloat() ?: 0f,
            )
        }
    }

    fun penSlotCount(): Int = i("r.pen.slotCount", PEN_SLOT_DEFAULT).coerceIn(PEN_SLOT_MIN, PEN_SLOT_MAX)

    fun penPreset(index: Int): ReaderPenPreset {
        val prefix = "r.pen.presets.$index"
        val def = defaultPenPreset(index)
        val fallbackTool = if (index == 0) s("r.pen.tool").takeIf { it in readerPenTips } ?: def.tool else def.tool
        val fallbackColor = if (index == 0) s("r.pen.color", def.color).ifBlank { def.color } else def.color
        val fallbackWidth = if (index == 0) i("r.pen.w", def.width) else def.width
        return ReaderPenPreset(
            s("$prefix.tool").takeIf { it in readerPenTips } ?: fallbackTool,
            i("$prefix.w", fallbackWidth).coerceIn(1, 18),
            s("$prefix.color").ifBlank { fallbackColor },
        )
    }

    /**
     * Whether the pen's tools are showing. With the floating tool bar in use they show while that
     * bar is open, which only the pen button or a tap on the page closes.
     */
    fun penExpanded(): Boolean = if (b("r.quick")) b("r.quickOpen") else value("r.pen.expanded") != false
    /**
     * Where the folded pen button rests, as fractions of the reading area. It always sits on a side
     * edge; until the reader drags it, it waits at the bottom on the writing hand's side.
     */
    fun fabX(): Double = (value("r.fab.x") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        ?: if (leftHand) 0.0 else 1.0
    fun fabY(): Double = (value("r.fab.y") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: DEFAULT_FAB_Y
    fun fabSide(): String = if (fabX() >= .5) "right" else "left"
    /** The pen bar opens on the edge its folded button rests on, unless the reader pinned it to the top or bottom. */
    fun penDock(): String = s("r.pen.dock").takeIf { it in listOf("top", "bottom") } ?: fabSide()
    fun penSub(): String = s("r.pen.sub")

    /** Which settings panel is open beside the pen bar, or null when only the bar shows. */
    fun penPanel(): String? {
        val sub = penSub()
        val tool = s("r.pen.tool")
        return when {
            sub == "more" || sub == "dock" -> sub
            sub == "style" -> "style".takeIf { tool in readerPenTips }
            sub == "hide" -> null
            tool in penPanelTools -> tool
            else -> null
        }
    }
    /**
     * Whether the pen's bars or a panel beside them are open, rather than folded into the pen
     * button. Any touch on the page, by hand or by pen, folds them.
     */
    fun penToolsOpen(): Boolean = when {
        b("r.quick") && b("r.quickOpen") -> true
        !b("r.pen.on") -> false
        !b("r.quick") && value("r.pen.expanded") != false -> true
        else -> penPanel() != null
    }
    fun notePenTool(): String = s("r.pen.tool").takeIf { it in readerPenTips || it == "eraser" } ?: "pen"

    /** The physical eraser on the back of a pen always removes whole strokes. */
    fun eraseModeFor(tool: String): String = if (tool == "eraser") penEraseMode(s("r.pen.erase")) else "stroke"

    fun penShape(): String = s("r.pen.shape", "line").takeIf { it in penShapes } ?: "line"
    /** The line style shapes are drawn with: one of [shapeLineStyles]. */
    fun penDash(): String = s("r.pen.dash").takeIf { it in shapeLineStyles } ?: "solid"
    fun penPalmLock(): Boolean = b("r.pen.palm")
    fun penScribbleErase(): Boolean = b("r.pen.scribbleErase")
    fun penCircleHighlight(): Boolean = value("r.pen.circleHighlight") != false
    fun isNightMode(): Boolean = b("r.night") || s("r.bg") == "night"
    fun readingBackground(): String = if (b("r.night")) "night" else s("r.bg", "doc").takeIf { it in readingBackgrounds } ?: "doc"
    fun customTheme(slot: Int): CustomReadingTheme {
        val clean = slot.coerceIn(0, CUSTOM_THEME_COUNT - 1)
        val prefix = "r.customThemes.$clean"
        val defaultName = if (clean == 0) "Özel 1" else "Özel 2"
        val name = s("$prefix.name").ifBlank { defaultName }
        val saved = b("$prefix.saved")
        val raw = value("$prefix.values") as? Map<*, *>
        val values = raw?.entries?.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }?.toMap().orEmpty()
        return CustomReadingTheme(clean, name, saved, values)
    }

    /** Returns the subset of `r.notes.selected` annotation IDs that pass the active Notes panel filters. */
    fun visibleSelectedNoteIds(): Set<String> {
        val rawSelected = strings("r.notes.selected").toSet()
        if (rawSelected.isEmpty()) return emptySet()
        val annotations = list("r.annotations").filterIsInstance<ReaderResult>()
        val query = s("r.notes.q").trim()
        val type = s("r.notes.type").ifEmpty { "all" }
        val color = i("r.notes.color", -2)
        val chapterFilter = s("r.notes.chapter").ifEmpty { "all" }
        val chapters = document.chapters
        val currentChapterIdx = if (chapters.isNotEmpty()) document.chapterAt(i("r.page", 1)) else -1
        return annotations.asSequence()
            .filter { item ->
                val style = item.style.ifEmpty { "highlight" }
                val matchesQuery = query.isEmpty() ||
                    item.text.contains(query, ignoreCase = true) ||
                    item.chapter.contains(query, ignoreCase = true) ||
                    item.page.toString().contains(query)
                val matchesType = type == "all" || style == type
                val matchesColor = color < -1 || item.colorIndex == color
                val matchesChapter = chapterFilter == "all" ||
                    (chapterFilter == "current" && chapters.isNotEmpty() && document.chapterAt(item.page) == currentChapterIdx)
                matchesQuery && matchesType && matchesColor && matchesChapter
            }
            .map(ReaderResult::id)
            .filter { it in rawSelected }
            .toSet()
    }
    fun readerTouchEnabled(): Boolean = b("r.touch") && !(b("r.pen.on") && penPalmLock())
    fun liveNoteOpen(): Boolean = b("r.live.open")
    fun noteTemplate(): String = s("notes.template", "dot")

    fun studyNotebooks(): List<StudyNotebookView> = notebooksAt("notes.list")

    /** Notebooks deleted lately, which can still be brought back, the last deleted first. */
    fun deletedNotebooks(): List<StudyNotebookView> = notebooksAt("notes.bin")

    private fun notebooksAt(path: String): List<StudyNotebookView> = list(path).mapNotNull { item ->
        (item as? Map<*, *>)?.let {
            StudyNotebookView(
                id = it["id"]?.toString().orEmpty(),
                title = it["title"]?.toString().orEmpty(),
                template = it["template"]?.toString()?.ifEmpty { "dot" } ?: "dot",
                count = (it["count"] as? Number)?.toInt() ?: 0,
                book = (it["book"] as? Number)?.toInt() ?: 0,
                bookTitle = it["bookTitle"]?.toString().orEmpty(),
                updatedAt = (it["updated"] as? Number)?.toLong() ?: 0L,
                cover = it["cover"]?.toString().orEmpty(),
                deletedAt = (it["deleted"] as? Number)?.toLong() ?: 0L,
            )
        }?.takeIf { it.id.isNotEmpty() }
    }

    fun studyEntries(): List<StudyEntryView> = list("notes.entries").mapNotNull { item ->
        (item as? Map<*, *>)?.let {
            val parsedStrokes = (it["ink"] as? List<*>)?.mapNotNull { raw ->
                (raw as? Map<*, *>)?.let { stroke ->
                    val pts = stroke["pts"]?.toString().orEmpty()
                    if (pts.isBlank()) null else DemoStroke(
                        (stroke["w"] as? Number)?.toFloat() ?: 3f,
                        stroke["c"]?.toString() ?: "#1E1D1B",
                        pts,
                        paperAspect = (stroke["paperAspect"] as? Number)?.toFloat() ?: 0f,
                    )
                }
            }.orEmpty()
            StudyEntryView(
                id = it["id"]?.toString().orEmpty(),
                noteId = it["noteId"]?.toString().orEmpty(),
                kind = it["kind"]?.toString()?.ifEmpty { "text" } ?: "text",
                body = it["body"]?.toString().orEmpty(),
                quote = it["quote"]?.toString().orEmpty(),
                bookId = (it["bookId"] as? Number)?.toInt(),
                bookKey = it["bookKey"]?.toString(),
                bookTitle = it["bookTitle"]?.toString().orEmpty(),
                page = (it["page"] as? Number)?.toInt() ?: 0,
                citation = it["citation"]?.toString().orEmpty(),
                location = it["location"]?.toString().orEmpty(),
                hasInk = parsedStrokes.isNotEmpty(),
                inkStrokes = parsedStrokes,
            )
        }?.takeIf { it.id.isNotEmpty() }
    }

    fun libraryBooks(): List<DemoBook> {
        val shelf = (value("lib.shelf") as? Number)?.toInt()?.let(shelves::getOrNull)
        fun matches(group: String, value: String) = strings("lib.f.$group").let { it.isEmpty() || value in it }
        val candidates = if (s("lib.source") == "recent" && catalog != null) catalog.recent else books
        return candidates.filter { book ->
            val status = when (book.p) { 0 -> "new"; 100 -> "done"; else -> "reading" }
            (s("lib.source") != "folders" || s("lib.dir").let {
                it.isEmpty() || if (catalog == null) it == book.dir else it in book.folderIds
            }) &&
                (s("lib.source") != "shelves" || shelf == null || book.id in shelf.ids) &&
                (s("lib.source") != "favorites" || book.favorite) &&
                (!b("lib.favorites") || book.favorite) &&
                matches("status", status) && matches("fmt", book.f) && matches("series", book.series) &&
                matches("author", book.a) &&
                strings("lib.f.tag").let { it.isEmpty() || it.any(book.tags::contains) }
        }
    }
}

data class StudyNotebookView(
    val id: String,
    val title: String,
    val template: String,
    val count: Int,
    /** The book this notebook belongs with, as the library numbers it; 0 when it belongs with none. */
    val book: Int = 0,
    val bookTitle: String = "",
    /** When the notebook was last written in, in milliseconds; 0 when not known. */
    val updatedAt: Long = 0,
    /** Its cover as chosen, empty when it wears its default one; see [notebookCover]. */
    val cover: String = "",
    /** When it was deleted, for one waiting among the deleted notebooks; otherwise 0. */
    val deletedAt: Long = 0,
)

data class StudyEntryView(
    val id: String,
    val noteId: String,
    val kind: String,
    val body: String,
    val quote: String,
    val bookId: Int?,
    val bookKey: String?,
    val bookTitle: String,
    val page: Int,
    val citation: String,
    val location: String = "",
    val hasInk: Boolean = false,
    val inkStrokes: List<DemoStroke> = emptyList(),
)

fun parseStrokePoints(pts: String): List<Pair<Float, Float>> =
    parseInkSamples(pts).map { it.x to it.y }

fun encodeStudyInk(strokes: List<DemoStroke>): String =
    strokes.filter { it.pts.isNotBlank() }.joinToString(";") { stroke ->
        val cleanColor = stroke.c.replace('|', ' ').replace(';', ' ').ifBlank { "#1E1D1B" }
        val cleanPts = stroke.pts.replace('|', ' ').replace(';', ' ').trim()
        val aspect = stroke.paperAspect.takeIf { it.isFinite() && it > 0f }
        "${stroke.w}|$cleanColor|$cleanPts" + (aspect?.let { "|$it" } ?: "")
    }

fun decodeStudyInk(raw: String): List<DemoStroke> = raw.split(';').mapNotNull { token ->
    val parts = token.split('|')
    if (parts.size < 3) return@mapNotNull null
    val w = parts[0].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 3f
    val c = parts[1].ifBlank { "#1E1D1B" }
    val pts = parts[2].trim()
    val aspect = parts.getOrNull(3)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 0f
    if (pts.isBlank()) null else DemoStroke(w = w, c = c, pts = pts, paperAspect = aspect)
}

fun boundingBoxOfPoints(points: List<Pair<Float, Float>>): List<Float>? {
    if (points.isEmpty()) return null
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for ((x, y) in points) {
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
    }
    return listOf(minX, minY, maxX, maxY)
}

private fun pointNearSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, maxDistSq: Float): Boolean {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    val t = if (lenSq == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
    val cx = ax + t * dx
    val cy = ay + t * dy
    val rx = px - cx
    val ry = py - cy
    return rx * rx + ry * ry <= maxDistSq
}

private fun segmentsWithinDistance(
    ax: Float, ay: Float, bx: Float, by: Float,
    cx: Float, cy: Float, dx: Float, dy: Float,
    maxDistSq: Float,
): Boolean {
    fun orient(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Float =
        (qx - px) * (ry - py) - (qy - py) * (rx - px)

    fun onSeg(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Boolean =
        rx in minOf(px, qx) - 1e-3f..maxOf(px, qx) + 1e-3f &&
            ry in minOf(py, qy) - 1e-3f..maxOf(py, qy) + 1e-3f

    val o1 = orient(ax, ay, bx, by, cx, cy)
    val o2 = orient(ax, ay, bx, by, dx, dy)
    val o3 = orient(cx, cy, dx, dy, ax, ay)
    val o4 = orient(cx, cy, dx, dy, bx, by)
    if ((o1 > 0f && o2 < 0f || o1 < 0f && o2 > 0f) && (o3 > 0f && o4 < 0f || o3 < 0f && o4 > 0f)) {
        return true
    }
    if (kotlin.math.abs(o1) < 1e-4f && onSeg(ax, ay, bx, by, cx, cy)) return true
    if (kotlin.math.abs(o2) < 1e-4f && onSeg(ax, ay, bx, by, dx, dy)) return true
    if (kotlin.math.abs(o3) < 1e-4f && onSeg(cx, cy, dx, dy, ax, ay)) return true
    if (kotlin.math.abs(o4) < 1e-4f && onSeg(cx, cy, dx, dy, bx, by)) return true

    return pointNearSegment(ax, ay, cx, cy, dx, dy, maxDistSq) ||
        pointNearSegment(bx, by, cx, cy, dx, dy, maxDistSq) ||
        pointNearSegment(cx, cy, ax, ay, bx, by, maxDistSq) ||
        pointNearSegment(dx, dy, ax, ay, bx, by, maxDistSq)
}

fun findErasedStrokeIndices(
    strokes: List<DemoStroke>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
): Set<Int> {
    if (strokes.isEmpty() || eraserPoints.isEmpty()) return emptySet()
    val hit = linkedSetOf<Int>()
    strokes.forEachIndexed { index, stroke ->
        if (strokeErasedBy(stroke, parseStrokePoints(stroke.pts), eraserPoints, radius)) hit.add(index)
    }
    return hit
}

/** Whether the eraser path touches [stroke], whose points [pts] the caller has already read. */
internal fun strokeErasedBy(
    stroke: DemoStroke,
    pts: List<Pair<Float, Float>>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
): Boolean {
    if (pts.isEmpty() || eraserPoints.isEmpty()) return false
    val maxD = radius + maxOf(stroke.w, stroke.pageWidth) / 2f
    val maxDSq = maxD * maxD
    return when {
        stroke.kind == "fill" && pts.size >= 3 -> {
            eraserPoints.any { (ex, ey) -> pointInLoop(ex, ey, pts) } ||
                eraserPoints.any { (ex, ey) -> pts.zipWithNext().any { (a, b) -> pointNearSegment(ex, ey, a.first, a.second, b.first, b.second, maxDSq) } }
        }
        stroke.kind == "textbox" && pts.isNotEmpty() -> {
            val (tx, ty) = pts[0]
            val lines = stroke.text.lines().ifEmpty { listOf("") }
            val lineH = (stroke.w * 2.2f).coerceAtLeast(22f)
            val boxW = (lines.maxOf { it.length } * stroke.w * 1.15f).coerceIn(90f, 520f)
            val boxH = (lines.size * lineH).coerceAtLeast(lineH)
            eraserPoints.any { (ex, ey) ->
                ex in (tx - radius)..(tx + boxW + radius) && ey in (ty - lineH - radius)..(ty + boxH + radius)
            }
        }
        pts.size == 1 -> {
            val (sx, sy) = pts[0]
            eraserPoints.any { (ex, ey) -> (ex - sx) * (ex - sx) + (ey - sy) * (ey - sy) <= maxDSq } ||
                eraserPoints.zipWithNext().any { (e0, e1) ->
                    pointNearSegment(sx, sy, e0.first, e0.second, e1.first, e1.second, maxDSq)
                }
        }
        else -> {
            // A lone eraser point is a segment of no length.
            val last = (eraserPoints.lastIndex - 1).coerceAtLeast(0)
            (0..last).any { i ->
                val (ax, ay) = eraserPoints[i]
                val (bx, by) = eraserPoints[minOf(i + 1, eraserPoints.lastIndex)]
                val left = minOf(ax, bx) - maxD
                val right = maxOf(ax, bx) + maxD
                val top = minOf(ay, by) - maxD
                val bottom = maxOf(ay, by) + maxD
                (0 until pts.lastIndex).any { j ->
                    val (cx, cy) = pts[j]
                    val (dx, dy) = pts[j + 1]
                    // Most pairs are nowhere near each other, and this is far cheaper to find out.
                    maxOf(cx, dx) >= left && minOf(cx, dx) <= right && maxOf(cy, dy) >= top && minOf(cy, dy) <= bottom &&
                        segmentsWithinDistance(ax, ay, bx, by, cx, cy, dx, dy, maxDSq)
                }
            }
        }
    }
}

/**
 * The eraser path as a closed region when it was drawn as a loop, so the area eraser clears what
 * the loop encloses and not only the ink under its outline. A back-and-forth rub also ends near
 * where it began but encloses almost nothing, and stays a plain rub.
 */
fun eraserLoop(points: List<Pair<Float, Float>>): List<Pair<Float, Float>>? {
    if (points.size < 6) return null
    val perimeter = points.zipWithNext().sumOf { (a, b) ->
        kotlin.math.hypot((b.first - a.first).toDouble(), (b.second - a.second).toDouble())
    }.toFloat()
    val first = points.first()
    val last = points.last()
    val gap = kotlin.math.hypot((last.first - first.first).toDouble(), (last.second - first.second).toDouble()).toFloat()
    if (perimeter < 90f || gap > perimeter * 0.25f) return null
    var twiceArea = 0.0
    for (i in points.indices) {
        val (x1, y1) = points[i]
        val (x2, y2) = points[(i + 1) % points.size]
        twiceArea += x1.toDouble() * y2 - x2.toDouble() * y1
    }
    val area = kotlin.math.abs(twiceArea) / 2.0
    return points.takeIf { area >= perimeter.toDouble() * perimeter * 0.012 }
}

fun pointInLoop(x: Float, y: Float, loop: List<Pair<Float, Float>>): Boolean {
    var inside = false
    var j = loop.lastIndex
    for (i in loop.indices) {
        val (xi, yi) = loop[i]
        val (xj, yj) = loop[j]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

fun eraseStrokesWithMode(
    strokes: List<DemoStroke>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
    areaMode: Boolean,
    // The partial eraser rubs only along its path; a loop it closes does not clear its inside.
    fillLoop: Boolean = true,
): List<DemoStroke> {
    if (strokes.isEmpty() || eraserPoints.isEmpty()) return strokes
    val hitIndices = findErasedStrokeIndices(strokes, eraserPoints, radius)
    if (!areaMode) {
        return if (hitIndices.isEmpty()) strokes else strokes.filterIndexed { index, _ -> index !in hitIndices }
    }
    val loop = if (fillLoop) eraserLoop(eraserPoints) else null
    if (hitIndices.isEmpty() && loop == null) return strokes
    val eraserSegs = eraserPoints.zipWithNext()
    fun pointErased(x: Float, y: Float, extraHalfW: Float): Boolean {
        if (loop != null && pointInLoop(x, y, loop)) return true
        val dSq = (radius + extraHalfW) * (radius + extraHalfW)
        return eraserPoints.any { (ex, ey) -> (ex - x) * (ex - x) + (ey - y) * (ey - y) <= dSq } ||
            eraserSegs.any { (a, b) -> pointNearSegment(x, y, a.first, a.second, b.first, b.second, dSq) }
    }
    val out = ArrayList<DemoStroke>(strokes.size + 4)
    strokes.forEachIndexed { index, stroke ->
        if (index !in hitIndices && loop == null) {
            out += stroke
            return@forEachIndexed
        }
        val samples = parseInkSamples(stroke.pts)
        if (samples.size < 2) {
            val only = samples.firstOrNull()
            if (index !in hitIndices && (only == null || loop == null || !pointInLoop(only.x, only.y, loop))) out += stroke
            return@forEachIndexed
        }
        val halfW = (maxOf(stroke.w, stroke.pageWidth) / 4f).coerceAtMost(8f)
        // Resample long spans so area eraser splits clean gaps even on 2-point straight strokes.
        val dense = ArrayList<InkSample>(samples.size)
        for (i in samples.indices) {
            val cur = samples[i]
            if (i > 0) {
                val prev = samples[i - 1]
                val dx = cur.x - prev.x
                val dy = cur.y - prev.y
                val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val steps = (dist / 6f).toInt().coerceIn(1, 200)
                for (step in 1 until steps) {
                    val f = step.toFloat() / steps
                    val p = if (prev.pressure != null && cur.pressure != null) {
                        prev.pressure!! + (cur.pressure!! - prev.pressure!!) * f
                    } else prev.pressure ?: cur.pressure
                    dense += InkSample(prev.x + dx * f, prev.y + dy * f, p, prev.tiltX, prev.tiltY)
                }
            }
            dense += cur
        }
        if (dense.none { pointErased(it.x, it.y, halfW) }) {
            out += stroke
            return@forEachIndexed
        }
        val run = ArrayList<InkSample>()
        fun flushRun() {
            if (run.size >= 2) {
                out += stroke.copy(pts = encodeInkSamples(run))
            }
            run.clear()
        }
        for (sample in dense) {
            if (pointErased(sample.x, sample.y, halfW)) {
                flushRun()
            } else {
                // Coalesce nearly-collinear dense points inside surviving runs to keep stroke size small.
                if (run.size >= 2) {
                    val a = run[run.size - 2]
                    val b = run.last()
                    val cross = kotlin.math.abs((b.x - a.x) * (sample.y - a.y) - (b.y - a.y) * (sample.x - a.x))
                    val segLen = kotlin.math.hypot((sample.x - a.x).toDouble(), (sample.y - a.y).toDouble())
                    if (segLen > 0.0 && cross / segLen < 0.25 && sample.pressure == b.pressure) {
                        run[run.lastIndex] = sample
                    } else {
                        run += sample
                    }
                } else {
                    run += sample
                }
            }
        }
        flushRun()
    }
    return out
}

fun applyEraseInkAtPayload(
    before: List<Any?>,
    payload: String,
    defaultEraseMode: String,
): Pair<List<Any?>, Boolean> {
    val parts = payload.split(':')
    // Support both legacy "<surface>:<radius>:<pts>" and "<surface>:<area|partial|stroke>:<radius>:<pts>".
    val explicitMode = parts.getOrNull(1)?.takeIf { it == "area" || it == "partial" || it == "stroke" }
    val mode = penEraseMode(explicitMode ?: defaultEraseMode)
    val areaMode = mode != "stroke"
    val radiusIndex = if (explicitMode != null) 2 else 1
    val radius = parts.getOrNull(radiusIndex)?.toFloatOrNull() ?: 28f
    val ptsRaw = parts.drop(radiusIndex + 1).joinToString(":")
    val pts = parseStrokePoints(ptsRaw)
    if (before.isEmpty() || pts.isEmpty()) return before to false
    val strokes = parseInkFieldsList(before)
    if (!areaMode) {
        val removed = findErasedStrokeIndices(strokes, pts, radius)
        if (removed.isEmpty()) return before to false
        return before.filterIndexed { index, _ -> index !in removed } to true
    }
    val updated = eraseStrokesWithMode(strokes, pts, radius, areaMode = true, fillLoop = mode == "area")
    if (updated == strokes) return before to false
    return encodeInkFieldsList(updated) to true
}

/** The shapes the pen draws, in the order the shape picker shows them, as on the device's own reader. */
val penShapes = listOf("line", "wave", "arrow", "triangle", "circle", "rect", "trapezoid", "pentagon", "hexagon")

/** A shape's line styles: solid, then dotted and the dashed kinds, as on the device's own reader. */
val shapeLineStyles = listOf("solid", "dot", "dash", "longdash", "dashdot", "dashdotdot", "longshort")

/**
 * A line style's on and off lengths for a line [width] wide, in the same units; null for a solid
 * line. A zero-length "on" with a round cap draws a dot.
 */
fun shapeDashIntervals(style: String, width: Float): FloatArray? {
    val w = width.coerceAtLeast(1f)
    val dot = 0.01f
    return when (style) {
        "dot" -> floatArrayOf(dot, w * 2.4f)
        "dash" -> floatArrayOf(w * 3f, w * 2.2f)
        "longdash" -> floatArrayOf(w * 6f, w * 2.4f)
        "dashdot" -> floatArrayOf(w * 4.5f, w * 2f, dot, w * 2f)
        "dashdotdot" -> floatArrayOf(w * 4.5f, w * 1.8f, dot, w * 1.8f, dot, w * 1.8f)
        "longshort" -> floatArrayOf(w * 6.5f, w * 2f, w * 2f, w * 2f)
        else -> null
    }
}

/** The corners of a regular polygon with [sides] sides fitted in a box, one corner at the top. */
private fun regularPolygon(sides: Int, cx: Float, cy: Float, rx: Float, ry: Float): List<Pair<Float, Float>> =
    (0..sides).map { step ->
        val theta = -kotlin.math.PI / 2 + step * 2 * kotlin.math.PI / sides
        (cx + rx * kotlin.math.cos(theta)).toFloat() to (cy + ry * kotlin.math.sin(theta)).toFloat()
    }

fun buildShapeStrokePoints(
    shape: String,
    start: Pair<Float, Float>,
    end: Pair<Float, Float>,
): List<Pair<Float, Float>> {
    val (x1, y1) = start
    val (x2, y2) = end
    val left = minOf(x1, x2)
    val right = maxOf(x1, x2)
    val top = minOf(y1, y2)
    val bottom = maxOf(y1, y2)
    return when (shape) {
        "rect" -> listOf(x1 to y1, x2 to y1, x2 to y2, x1 to y2, x1 to y1)
        // Point up, between the two corners the drag spans.
        "triangle" -> listOf((left + right) / 2f to top, right to bottom, left to bottom, (left + right) / 2f to top)
        "trapezoid" -> {
            val inset = (right - left) / 4f
            listOf(left + inset to top, right - inset to top, right to bottom, left to bottom, left + inset to top)
        }
        "pentagon" -> regularPolygon(5, (left + right) / 2f, (top + bottom) / 2f, (right - left) / 2f, (bottom - top) / 2f)
        "hexagon" -> regularPolygon(6, (left + right) / 2f, (top + bottom) / 2f, (right - left) / 2f, (bottom - top) / 2f)
        // The head's two barbs are drawn out from the tip and back, so the arrow stays one line.
        "arrow" -> {
            val angle = kotlin.math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val length = kotlin.math.hypot((x2 - x1).toDouble(), (y2 - y1).toDouble())
            val barb = (length * 0.22).coerceIn(10.0, 48.0)
            fun barbAt(turn: Double) = (x2 - barb * kotlin.math.cos(angle + turn)).toFloat() to
                (y2 - barb * kotlin.math.sin(angle + turn)).toFloat()
            listOf(start, end, barbAt(0.5), end, barbAt(-0.5))
        }
        // A wave along the drag, a few crests long however far it reaches.
        "wave" -> {
            val dx = x2 - x1
            val dy = y2 - y1
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length < 1f) listOf(start, end) else {
                val nx = -dy / length
                val ny = dx / length
                val waves = (length / 46f).coerceAtLeast(1f)
                val amplitude = 9f
                (0..96).map { step ->
                    val t = step / 96f
                    val offset = amplitude * kotlin.math.sin(t * waves * 2 * kotlin.math.PI).toFloat()
                    (x1 + dx * t + nx * offset) to (y1 + dy * t + ny * offset)
                }
            }
        }
        "circle" -> {
            val cx = (x1 + x2) / 2f
            val cy = (y1 + y2) / 2f
            val rx = kotlin.math.abs(x2 - x1) / 2f
            val ry = kotlin.math.abs(y2 - y1) / 2f
            (0..32).map { step ->
                val theta = (step / 32.0) * 2.0 * kotlin.math.PI
                (cx + rx * kotlin.math.cos(theta)).toFloat() to (cy + ry * kotlin.math.sin(theta)).toFloat()
            }
        }
        else -> listOf(start, end)
    }
}

private val emptyDocument = DocumentTimeline(1, emptyList(), emptyList())

val liveReaderQuickTools = setOf("pen", "eraser", "touchx", "menu", "bm", "toc", "prev", "next", "zoomreset",
    "refresh", "tts", "backpos", "find", "fminus", "fplus", "prevch", "nextch", "split", "progress", "look", "display",
    "refreshpanel", "notebook", "night")

val readingBackgrounds = setOf("doc", "light", "sepia", "night")
const val CUSTOM_THEME_COUNT = 2
data class CustomReadingTheme(val slot: Int, val name: String, val saved: Boolean, val values: Map<String, Any?>)
val customThemeSnapshotKeys = listOf(
    "r.f.size", "r.f.family", "r.f.weight", "r.f.line", "r.f.margin", "r.f.marginTop", "r.f.marginBottom",
    "r.a.align", "r.a.cols", "r.a.hyph", "r.a.indent", "r.a.para", "r.a.letter", "r.a.nopub",
    "r.bg", "r.night",
)

/** The pen button starts above the bottom corner, where the BOOX system's own floating button sits. */
const val DEFAULT_FAB_Y = 0.72

/** How many shortcuts the floating tool bar holds. */
const val QUICK_TOOL_LIMIT = 12

fun UiState.pdfSpread(): Boolean {
    val book = books.firstOrNull { it.id == i("r.book") }
    return catalog != null && book?.fixed == true && b("r.landscape") && b("r.pdf.spread") &&
        s("r.pdf.layout", "page") == "page" && s("r.pdf.zoom") == "fit" && i("r.pdf.grid", 1) == 1 &&
        s("r.split").isEmpty() && !b("r.pen.on") && !b("r.pdf.select")
}

/** How many books can stay open as reader tabs. */
const val READER_TAB_LIMIT = 5

/** The books kept open as reader tabs, in the order they are shown. */
fun UiState.readerTabs(): List<Int> = (value("r.tabs") as? List<*>).orEmpty().filterIsInstance<Number>().map(Number::toInt)

/**
 * Joins the tabs saved by an earlier run with the ones opened since, leaving out books that are gone.
 * Returns the tabs in display order and in order of use, most recent last.
 */
fun restoreReaderTabs(
    saved: List<Int>,
    savedUsed: List<Int>,
    current: List<Int>,
    currentUsed: List<Int>,
    known: Set<Int>,
): Pair<List<Int>, List<Int>> {
    val used = (savedUsed.filter { it !in currentUsed } + currentUsed).filter { it in known }.distinct()
    val all = (saved + current).filter { it in known }.distinct()
    val recency = all.filter { it !in used } + used
    val kept = recency.takeLast(READER_TAB_LIMIT).toSet()
    return all.filter { it in kept } to recency.filter { it in kept }
}

const val DAILY_GOAL_DEFAULT = 30
const val DAILY_GOAL_MIN = 5
const val DAILY_GOAL_MAX = 240
const val DAILY_GOAL_STEP = 5

fun initialCatalogState(): UiState {
    val defaults = mapOf(
        "screen" to "library",
        "color" to true,
        "hand" to "right",
        "lib" to mapOf("source" to "all", "view" to "cover", "sort" to "recent", "page" to 0),
        "opt" to mapOf(
            "autoScan" to false,
            "volKeys" to true,
            "exitConfirm" to false,
            "goal" to DAILY_GOAL_DEFAULT,
            "exp" to "pdf",
            "expFolder" to "ask",
            "expChapter" to true,
            "expTime" to true,
            "expPage" to true,
        ),
        "zp" to "classic",
        "zones" to touchZonePreset("classic", false),
        "profile" to mapOf(
            "name" to "", "bio" to "", "genres" to emptyList<String>(), "current" to "",
            "accent" to PROFILE_ACCENT_DEFAULT, "photo" to "", "photoRev" to 0,
            "edit" to false,
            "genre" to mapOf("input" to ""),
            "draft" to mapOf(
                "name" to "", "bio" to "", "current" to "",
                "accent" to PROFILE_ACCENT_DEFAULT, "genres" to emptyList<String>(),
                "photo" to "", "photoRev" to 0,
            ),
        ),
        "notes" to mapOf(
            "active" to "",
            "template" to "dot",
            "query" to "",
            "list" to emptyList<Any>(),
            "entries" to emptyList<Any>(),
        ),
        "r" to mapOf(
            "page" to 1, "prev" to 1, "toc" to "toc", "touch" to true,
            "gest" to true, "status" to true, "scope" to "all", "theme" to "Varsayılan",
            "night" to false, "bg" to "doc", "exitConfirm" to false,
            "notes" to mapOf(
                "q" to "", "type" to "all", "color" to -2, "chapter" to "all",
                "select" to false, "selected" to emptyList<String>(), "confirmDelete" to false,
            ),
            "qb" to listOf("pen", "eraser", "touchx", "menu", "toc", "notebook", "bm", "prev", "next", "tts"),
            "quick" to true, "quickOpen" to false, "splitStyle" to "h",
            "f" to mapOf(
                "size" to 19, "family" to "serif", "line" to 1.55, "margin" to 56, "weight" to 400,
                "marginTop" to PAGE_MARGIN_LEGACY_EDGE.toInt(),
                "marginBottom" to PAGE_MARGIN_LEGACY_EDGE.toInt(),
            ),
            "a" to mapOf("align" to "auto"),
            "pdf" to mapOf("zoom" to "fit", "manual" to 100, "grid" to 1),
            "pen" to mapOf("on" to false, "tool" to "pen", "shape" to "line", "w" to 3, "color" to "#1E1D1B", "expanded" to true, "palm" to false, "scribbleErase" to false, "circleHighlight" to true, "sub" to null),
            "live" to mapOf("open" to false, "mode" to "text", "quote" to "", "text" to "", "page" to 1, "ink" to emptyList<Any>()),
        ),
    )
    return UiState(defaults, Fixture(defaults, emptyList(), emptyList(), emptyList(), null), emptyList(), CatalogView(loading = true))
}

interface PrototypeRepository {
    val tourCount: Int
    fun initial(): UiState
    fun tour(number: Int): UiState
    fun dispatch(state: UiState, action: String): UiState
}
