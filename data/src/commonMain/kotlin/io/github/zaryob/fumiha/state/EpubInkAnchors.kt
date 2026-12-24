package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.READER_INK_HEIGHT
import io.github.zaryob.fumiha.ink.READER_INK_WIDTH
import io.github.zaryob.fumiha.ink.encodeInkSamples
import io.github.zaryob.fumiha.ink.parseInkSamples
import kotlin.math.roundToInt

/*
 * Handwriting on an EPUB page is saved on a sheet of the layout it was written in, so it showed
 * only on that layout. A stroke now also says which text it stands by: its sheet and its points
 * stay as they were, and three fields are added that a reader which does not know them leaves out.
 *
 *  - "id": the stroke's own name, so it can be taken away from the sheet it is saved on while
 *    another layout shows it.
 *  - "g": the note it belongs to. Strokes written close in time and place are one note and move
 *    together; a handwritten word is never broken over two lines.
 *  - "a": where the note stands, as [EpubInkAnchor] writes it.
 */
const val INK_ID = io.github.zaryob.fumiha.ink.INK_ID
const val INK_GROUP = io.github.zaryob.fumiha.ink.INK_GROUP
const val INK_ANCHOR = io.github.zaryob.fumiha.ink.INK_ANCHOR

/** How much a note may grow or shrink with the type it stands by. */
const val EPUB_INK_SCALE_MIN = 0.6f
const val EPUB_INK_SCALE_MAX = 1.6f

/** The most notes of one chapter a page is asked about at once: the ones nearest the page in view. */
const val EPUB_INK_NOTES_ASKED = 48

/** How many letters of the text a note keeps to find its place again. */
const val EPUB_INK_SNIPPET = 16

/**
 * Where a note stands in its chapter: the letter nearest the note's left end on the line it was
 * written on (for a note in the margin, the letter at the head of the line beside it), counted in
 * the chapter's text with its white space folded ([index]), and the letters from there on
 * ([snippet]) to find it again should the count be off. The rest is how the page looked when the
 * note was written, in the page's own units: where that letter was drawn, the size of its type,
 * the size of the view, and the edges of its column. A note in the margin ([margin] "l" or "r")
 * keeps how far it began from that edge, in ems.
 */
data class EpubInkAnchor(
    val index: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val font: Float,
    val viewWidth: Float,
    val viewHeight: Float,
    val columnLeft: Float,
    val columnRight: Float,
    val margin: String,
    val marginEm: Float,
    val href: String,
    val snippet: String,
)

private fun tenths(value: Float): Int = (value * 10f).roundToInt()
private fun hundredths(value: Float): Int = (value * 100f).roundToInt()

/** The anchor as a stroke keeps it: numbers in tenths, the file and the letters last. */
fun EpubInkAnchor.encoded(): String = listOf(
    "1",
    index.toString(),
    listOf(x, y, width, height).joinToString(",") { tenths(it).toString() },
    tenths(font).toString(),
    "${tenths(viewWidth)},${tenths(viewHeight)}",
    "${tenths(columnLeft)},${tenths(columnRight)}",
    if (margin == "l" || margin == "r") margin + hundredths(marginEm) else "",
    href.replace("%", "%25").replace("|", "%7C"),
    snippet,
).joinToString("|")

/** The anchor a stroke keeps, or null when it has none or it was written in a form not known here. */
fun decodeEpubInkAnchor(raw: String?): EpubInkAnchor? {
    val parts = raw?.split('|', limit = 9)?.takeIf { it.size == 9 && it[0] == "1" } ?: return null
    fun numbers(text: String, count: Int): List<Float>? =
        text.split(',').mapNotNull { it.toIntOrNull()?.div(10f) }.takeIf { it.size == count }
    val index = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val rect = numbers(parts[2], 4) ?: return null
    val font = parts[3].toIntOrNull()?.div(10f)?.takeIf { it > 0f } ?: return null
    val view = numbers(parts[4], 2)?.takeIf { it[0] > 0f && it[1] > 0f } ?: return null
    val column = numbers(parts[5], 2) ?: return null
    val margin = parts[6].take(1).takeIf { it == "l" || it == "r" }.orEmpty()
    val marginEm = if (margin.isEmpty()) 0f else parts[6].drop(1).toIntOrNull()?.div(100f) ?: return null
    if (margin.isEmpty() && parts[6].isNotEmpty()) return null
    val snippet = parts[8].takeIf { it.isNotEmpty() } ?: return null
    return EpubInkAnchor(
        index, rect[0], rect[1], rect[2], rect[3], font, view[0], view[1], column[0], column[1], margin, marginEm,
        parts[7].replace("%7C", "|").replace("%25", "%"), snippet,
    )
}

/** The name of a saved stroke, when it has one. */
fun inkId(stroke: Any?): String? = ((stroke as? Map<*, *>)?.get(INK_ID) as? String)?.takeIf { it.isNotEmpty() }

/** The three fields a stroke may carry beside its drawing, as they are saved. */
fun inkAnchorFields(stroke: Any?): Map<String, String> {
    val map = stroke as? Map<*, *> ?: return emptyMap()
    return listOf(INK_ID, INK_GROUP, INK_ANCHOR).mapNotNull { key ->
        (map[key] as? String)?.takeIf { it.isNotEmpty() }?.let { key to it }
    }.toMap()
}

/** [strokes] with the note [group] and its [anchor] written on the ones named in [ids]; the others are the same objects. */
fun withInkAnchor(strokes: List<Any?>, ids: Set<String>, group: String, anchor: String): List<Any?> {
    if (strokes.none { inkId(it) in ids }) return strokes
    return strokes.map { stroke ->
        val id = inkId(stroke)
        if (id == null || id !in ids || stroke !is Map<*, *>) stroke
        else LinkedHashMap<Any?, Any?>(stroke).apply {
            put(INK_GROUP, group)
            put(INK_ANCHOR, anchor)
        }
    }
}

/** Where an anchor's letter is drawn now: on which screen of the chapter, and as that screen shows it. */
data class EpubAnchorPlace(
    val screen: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val font: Float,
    val columnLeft: Float,
    val columnRight: Float,
)

/**
 * What a page answered about the anchors it was asked for: its screen, its view, and a place for
 * each it found. A page still loading, or that has not counted its letters yet, says its screen
 * and is not [ready]; it is asked for the places again.
 */
data class EpubInkPlaces(
    val screen: Int, val viewWidth: Float, val viewHeight: Float, val ready: Boolean, val places: List<EpubAnchorPlace?>,
)

/**
 * Reads the page's answer to "where are these anchors now": the screen in view, the view's width
 * and height, "ready" or "wait", then a line for each anchor, "-" for one it could not find, else
 * the screen it is on, its left, top, width and height there, the type size and the column's left and right.
 */
fun parseEpubInkPlaces(answer: String?): EpubInkPlaces? {
    val lines = answer?.split('\n')?.takeIf { it.size >= 4 } ?: return null
    val screen = lines[0].toIntOrNull() ?: return null
    val viewWidth = lines[1].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return null
    val viewHeight = lines[2].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: return null
    val places = lines.drop(4).map { line ->
        val numbers = line.split(',').mapNotNull { it.toFloatOrNull()?.takeIf(Float::isFinite) }
        if (numbers.size != 8 || numbers[0] < 0f || numbers[5] <= 0f) null
        else EpubAnchorPlace(numbers[0].toInt(), numbers[1], numbers[2], numbers[3], numbers[4], numbers[5], numbers[6], numbers[7])
    }
    return EpubInkPlaces(screen, viewWidth, viewHeight, lines[3] == "ready", places)
}

/** Whether two answers put every anchor in the same place, up to what rounding makes of it. */
fun sameInkPlaces(one: Map<String, EpubAnchorPlace>, other: Map<String, EpubAnchorPlace>): Boolean {
    fun near(a: Float, b: Float) = kotlin.math.abs(a - b) <= EPUB_INK_PLACE_SLACK
    return one.keys == other.keys && one.all { (anchor, a) ->
        val b = other.getValue(anchor)
        a.screen == b.screen && near(a.x, b.x) && near(a.y, b.y) && near(a.font, b.font) &&
            near(a.columnLeft, b.columnLeft) && near(a.columnRight, b.columnRight)
    }
}

/** How far apart, in the page's units, two answers about one letter may be and still be the same place. */
private const val EPUB_INK_PLACE_SLACK = 0.6f

/** A saved stroke that says where it stands, with the sheet it is saved on. */
data class AnchoredInk(val sheet: Int, val id: String, val group: String, val anchorText: String, val anchor: EpubInkAnchor, val stroke: DemoStroke)

/** The layout number of an EPUB ink sheet. */
fun epubInkSheetLayout(sheet: Int): Int = kotlin.math.abs(sheet) / EPUB_INK_LAYOUT_STRIDE

/**
 * The anchored strokes of the chapter [href] that are saved for another layout than [layout], out
 * of the saved [sheets] of one book: the ones a page of [layout] has to carry over to show. Ink of
 * [layout] itself is the page's own and is left to it, so no stroke is ever shown twice, also when
 * two layouts fall on one number. Only the [limit] notes nearest [position] are taken.
 */
fun anchoredInkElsewhere(
    sheets: Map<Int, List<Any?>>, layout: Int, href: String, position: Int, limit: Int = EPUB_INK_NOTES_ASKED,
): List<AnchoredInk> {
    val seen = mutableSetOf<String>()
    val found = mutableListOf<AnchoredInk>()
    for ((sheet, strokes) in sheets) {
        if (sheet < EPUB_INK_LAYOUT_STRIDE || epubInkSheetLayout(sheet) == layout) continue
        for (stroke in strokes) {
            val map = stroke as? Map<*, *> ?: continue
            val id = inkId(map) ?: continue
            val group = map[INK_GROUP] as? String ?: continue
            val text = map[INK_ANCHOR] as? String ?: continue
            val anchor = decodeEpubInkAnchor(text)?.takeIf { sameEpubFile(it.href, href) } ?: continue
            if (!seen.add(id)) continue
            found += AnchoredInk(sheet, id, group, text, anchor, parseDemoStroke(map))
        }
    }
    val notes = found.groupBy { it.group to it.anchorText }.entries
        .sortedBy { (_, strokes) -> strokes.minOf { kotlin.math.abs(inkSheetPage(it.sheet) - position) } }
    return notes.take(limit).flatMap { it.value }
}

/** Whether two names mean one file of a book: one engine writes the letters of a name out, another escapes them. */
fun sameEpubFile(one: String, other: String): Boolean = one == other || plainFile(one) == plainFile(other)

private fun plainFile(name: String): String {
    val path = name.trimStart('/')
    if ('%' !in path) return path
    val bytes = ArrayList<Byte>(path.length)
    var at = 0
    while (at < path.length) {
        val code = if (path[at] == '%') path.substring(at + 1, minOf(at + 3, path.length)).takeIf { it.length == 2 }?.toIntOrNull(16) else null
        if (code != null) {
            bytes += code.toByte()
            at += 3
        } else {
            val end = if (path[at].isHighSurrogate()) minOf(at + 2, path.length) else at + 1
            path.substring(at, end).encodeToByteArray().forEach { bytes += it }
            at = end
        }
    }
    return bytes.toByteArray().decodeToString()
}

/** The anchors [found] has, each once, in the order the page is asked about them. */
fun anchorsAsked(found: List<AnchoredInk>): List<String> = found.map { it.anchorText }.distinct()

/**
 * The strokes of one note, written by [anchor], as a view [viewWidth] by [viewHeight] shows them
 * with the anchor's letter now at [now]. The note is moved as one rigid shape: it keeps its place
 * by that letter (a margin note by the edge of its column, and by the letter's line), grows or
 * shrinks with the type between [EPUB_INK_SCALE_MIN] and [EPUB_INK_SCALE_MAX], and is pushed back
 * inside the view if it would leave it, made smaller only when it is larger than the view.
 */
fun projectInkNote(
    strokes: List<DemoStroke>, anchor: EpubInkAnchor, now: EpubAnchorPlace, viewWidth: Float, viewHeight: Float,
): List<DemoStroke> {
    if (strokes.isEmpty() || viewWidth <= 0f || viewHeight <= 0f) return emptyList()
    val scale = (now.font / anchor.font).coerceIn(EPUB_INK_SCALE_MIN, EPUB_INK_SCALE_MAX)
    val fromX: Float
    val toX: Float
    when (anchor.margin) {
        "l" -> {
            fromX = anchor.columnLeft
            toX = now.columnLeft
        }
        "r" -> {
            fromX = anchor.columnRight
            toX = now.columnRight
        }
        else -> {
            fromX = anchor.x
            toX = now.x
        }
    }
    fun moved(samples: List<io.github.zaryob.fumiha.ink.InkSample>) = samples.map { sample ->
        val x = sample.x / READER_INK_WIDTH * anchor.viewWidth
        val y = sample.y / READER_INK_HEIGHT * anchor.viewHeight
        sample.copy(x = toX + (x - fromX) * scale, y = now.y + (y - anchor.y) * scale)
    }
    val moved = strokes.map { moved(parseInkSamples(it.pts)) }
    // Typed text has one point and takes more room than that.
    val typed = strokes.filter { it.kind == "textbox" }.mapNotNull { writtenInk("", it, 0) }.flatMap { box ->
        moved(listOf(io.github.zaryob.fumiha.ink.InkSample(box.left, box.top), io.github.zaryob.fumiha.ink.InkSample(box.right, box.bottom)))
    }
    val all = moved.flatten() + typed
    if (all.isEmpty()) return emptyList()
    val left = all.minOf { it.x }
    val top = all.minOf { it.y }
    val right = all.maxOf { it.x }
    val bottom = all.maxOf { it.y }
    val edge = minOf(EPUB_INK_VIEW_EDGE, viewWidth / 8f, viewHeight / 8f)
    val roomX = viewWidth - 2 * edge
    val roomY = viewHeight - 2 * edge
    // A note larger than the view is made to fit it; it is never cut in two.
    val fit = minOf(1f, if (right - left > roomX) roomX / (right - left) else 1f, if (bottom - top > roomY) roomY / (bottom - top) else 1f)
    val width = (right - left) * fit
    val height = (bottom - top) * fit
    // A note written within its column stays within it: by a word that now ends its line, or is
    // broken there, it moves in from the margin. What reached past an edge of the column when it
    // was written may reach as far past it now, and any note a little.
    // Of two columns side by side, the margin between them ends where the other begins: twice the outer one.
    val within = if (anchor.margin == "l" && now.columnLeft > viewWidth / 2) {
        maxOf(left, now.columnLeft - 2 * (viewWidth - now.columnRight))
    } else if (anchor.margin == "r" && now.columnRight < viewWidth / 2) {
        minOf(left, now.columnRight + 2 * now.columnLeft - width)
    } else if (anchor.margin.isNotEmpty()) left else {
        val pastLeft = maxOf(now.font / 2, toX + (anchor.columnLeft - fromX) * scale - left)
        val pastRight = maxOf(now.font / 2, right - toX - (anchor.columnRight - fromX) * scale)
        val from = now.columnLeft - pastLeft
        left.coerceIn(from, maxOf(from, now.columnRight + pastRight - width))
    }
    val originX = within.coerceIn(edge, maxOf(edge, viewWidth - edge - width))
    val originY = top.coerceIn(edge, maxOf(edge, viewHeight - edge - height))
    return strokes.mapIndexed { index, stroke ->
        val points = moved[index].map { sample ->
            sample.copy(
                x = (originX + (sample.x - left) * fit) / viewWidth * READER_INK_WIDTH,
                y = (originY + (sample.y - top) * fit) / viewHeight * READER_INK_HEIGHT,
            )
        }
        stroke.copy(
            // Typed text is drawn in a size that is a share of the view's width; a pen's width is not.
            w = stroke.w * scale * fit * if (stroke.kind == "textbox") anchor.viewWidth / viewWidth else 1f,
            pts = encodeInkSamples(points),
            // A mark's width is kept as a share of the view's width.
            pageWidth = stroke.pageWidth * anchor.viewWidth / viewWidth * scale * fit,
        )
    }
}

/** How near the edge of the view a carried note may come, in the page's units. */
private const val EPUB_INK_VIEW_EDGE = 4f

/** A stroke another layout's sheet holds, as the page in view shows it: where to draw it, and where it is saved. */
data class CarriedInk(val sheet: Int, val id: String, val stroke: DemoStroke)

/**
 * The strokes of [found] by the screen of the chapter each note now stands on, moved to where
 * [places] says their anchors are in a view [viewWidth] by [viewHeight]. A note whose anchor the
 * page could not find is on no screen and is not shown.
 */
fun carriedInkByScreen(
    found: List<AnchoredInk>, places: Map<String, EpubAnchorPlace>, viewWidth: Float, viewHeight: Float,
): Map<Int, List<CarriedInk>> {
    val screens = mutableMapOf<Int, MutableList<CarriedInk>>()
    for ((key, note) in found.groupBy { it.group to it.anchorText }) {
        val place = places[key.second] ?: continue
        val shown = projectInkNote(note.map { it.stroke }, note.first().anchor, place, viewWidth, viewHeight)
        if (shown.size != note.size) continue
        screens.getOrPut(place.screen) { mutableListOf() } += note.mapIndexed { index, ink -> CarriedInk(ink.sheet, ink.id, shown[index]) }
    }
    return screens
}

/** Carried strokes as the state keeps them for the page to draw. */
fun encodeCarriedInk(carried: List<CarriedInk>): List<Map<String, Any>> =
    carried.map { it.stroke.inkFields() + mapOf(INK_ID to it.id, CARRIED_INK_SHEET to it.sheet) }

/** The field of a carried stroke that names the sheet it is saved on. It is never saved. */
const val CARRIED_INK_SHEET = "sheet"

/** Where the strokes carried over from other layouts are kept for the page in view. They are never saved. */
const val CARRIED_INK_PATH = "r.inkCarried"

/** The sheet in view when the carried strokes were found, where a page is turned before it is asked. */
const val CARRIED_INK_SHEET_SHOWN = "r.inkCarriedSheet"

/** The strokes of other layouts the page in view shows by their text, in the order they are drawn. */
fun UiState.carriedInk(): List<DemoStroke> =
    if (b("r.epub") && i(CARRIED_INK_SHEET_SHOWN, inkSheet()) == inkSheet()) parseInkFieldsList(list(CARRIED_INK_PATH)) else emptyList()

/**
 * The saved sheets that hold a stroke named in [ids], each without those strokes: what has to be
 * written back when they are erased from a page that only carries them. A sheet none of them is
 * on is not in the answer, and is not written.
 */
fun eraseInkById(sheets: Map<Int, List<Any?>>, ids: Set<String>): Map<Int, List<Any?>> {
    if (ids.isEmpty()) return emptyMap()
    val changed = mutableMapOf<Int, List<Any?>>()
    for ((sheet, strokes) in sheets) {
        if (strokes.none { inkId(it) in ids }) continue
        changed[sheet] = strokes.filter { inkId(it).let { id -> id == null || id !in ids } }
    }
    return changed
}

/** The saved sheets of [book] that are open in the state, by their number. */
fun UiState.savedInkSheets(book: Int): Map<Int, List<Any?>> {
    val all = value("r.ink") as? Map<*, *> ?: return emptyMap()
    val prefix = "$book:"
    val sheets = mutableMapOf<Int, List<Any?>>()
    for ((key, strokes) in all) {
        val name = key as? String ?: continue
        if (!name.startsWith(prefix)) continue
        val sheet = name.removePrefix(prefix).toIntOrNull() ?: continue
        sheets[sheet] = strokes as? List<*> ?: continue
    }
    return sheets
}

/**
 * The open sheets of a book that change when its handwriting is read again, after a sync or a
 * restored backup: a sheet in [saved] that is not what is [open], and, emptied, an open sheet that
 * is no longer saved, as its strokes were deleted on another device. A sheet for which [unsaved]
 * holds has strokes of this device that the saved ones do not know yet; it is left as it is.
 */
fun inkSheetsReadAgain(
    open: Map<Int, List<Any?>>, saved: Map<Int, List<Any?>>, unsaved: (Int) -> Boolean,
): Map<Int, List<Any?>> {
    val changed = mutableMapOf<Int, List<Any?>>()
    for ((sheet, strokes) in saved) {
        if (!unsaved(sheet) && open[sheet]?.let { sameInk(it, strokes) } != true) changed[sheet] = strokes
    }
    for ((sheet, strokes) in open) {
        if (strokes.isNotEmpty() && sheet !in saved && !unsaved(sheet)) changed[sheet] = emptyList()
    }
    return changed
}

/** Whether any stroke of the page in view belongs to its layout alone, and whether any stands by its text. */
fun UiState.inkBoundToLayout(): Pair<Boolean, Boolean> {
    val strokes = list(inkPath(i("r.book"), inkSheet())).filterNot { io.github.zaryob.fumiha.ink.isInkSheetBreak(it) }
    val (free, bound) = strokes.partition { decodeEpubInkAnchor(inkAnchorFields(it)[INK_ANCHOR]) != null }
    return bound.isNotEmpty() to free.isNotEmpty()
}
