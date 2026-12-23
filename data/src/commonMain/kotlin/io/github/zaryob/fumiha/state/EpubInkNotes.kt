package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.READER_INK_HEIGHT
import io.github.zaryob.fumiha.ink.READER_INK_WIDTH
import io.github.zaryob.fumiha.ink.parseInkSamples
import kotlin.math.abs

/*
 * How the strokes just written on an EPUB page become notes, and which letter of the page each
 * note stands by. See EpubInkAnchors.kt for what is saved of it.
 */

/** How long after a note's last stroke another stroke still belongs to it. */
const val EPUB_INK_NOTE_GAP_MS = 3_000L

/** How far from a note, in ink units across and down, a stroke may begin and still belong to it. */
const val EPUB_INK_NOTE_REACH_X = 90f
const val EPUB_INK_NOTE_REACH_Y = 70f

/** How tall a note may grow, in ink units, before the next line written under it begins a note of its own. */
const val EPUB_INK_NOTE_TALLEST = 240f

/** How many times a page is asked about a note it gave no answer for. */
private const val EPUB_INK_NOTE_ASKS = 3

/** The most notes that wait for their page to come back into view. */
private const val EPUB_INK_NOTES_WAITING = 64

/** A stroke as it was written: its box in ink units, and when. */
data class WrittenInk(val id: String, val left: Float, val top: Float, val right: Float, val bottom: Float, val at: Long)

/** The box of a stroke's points in ink units, or null when it has none. */
fun writtenInk(id: String, points: String, at: Long): WrittenInk? {
    val samples = parseInkSamples(points)
    if (samples.isEmpty()) return null
    return WrittenInk(id, samples.minOf { it.x }, samples.minOf { it.y }, samples.maxOf { it.x }, samples.maxOf { it.y }, at)
}

/** The same for a saved stroke. Typed text has one point, where its first line begins, and is as large as its letters. */
fun writtenInk(id: String, stroke: DemoStroke, at: Long): WrittenInk? {
    val box = writtenInk(id, stroke.pts, at) ?: return null
    if (stroke.kind != "textbox") return box
    val lines = stroke.text.lines()
    val size = stroke.w * TEXT_BOX_TYPE
    return box.copy(
        top = box.top - size, right = box.left + lines.maxOf { it.length } * size * 0.5f,
        bottom = box.top + (lines.size - 1) * size * 1.28f,
    )
}

/** Typed text is drawn this many times its width setting tall. */
private const val TEXT_BOX_TYPE = 1.9f

/** A note being written: the box of its strokes so far and when the last of them was made. */
data class InkNoteBox(val left: Float, val top: Float, val right: Float, val bottom: Float, val lastAt: Long) {
    fun with(stroke: WrittenInk) = InkNoteBox(
        minOf(left, stroke.left), minOf(top, stroke.top), maxOf(right, stroke.right), maxOf(bottom, stroke.bottom),
        maxOf(lastAt, stroke.at),
    )

    /**
     * Whether [stroke] was written soon enough after the note and near enough to it to be part of
     * it. A page written full without a pause is not one note: once the note is as tall as it may
     * be, a stroke under or over it begins the next, while one beside or within it still belongs.
     */
    fun takes(stroke: WrittenInk): Boolean {
        if (stroke.at - lastAt !in 0..EPUB_INK_NOTE_GAP_MS) return false
        if (stroke.left > right + EPUB_INK_NOTE_REACH_X || stroke.right < left - EPUB_INK_NOTE_REACH_X) return false
        if (stroke.top > bottom + EPUB_INK_NOTE_REACH_Y || stroke.bottom < top - EPUB_INK_NOTE_REACH_Y) return false
        val height = maxOf(bottom, stroke.bottom) - minOf(top, stroke.top)
        return height <= EPUB_INK_NOTE_TALLEST || (stroke.top + stroke.bottom) / 2f in top..bottom
    }
}

fun WrittenInk.noteBox() = InkNoteBox(left, top, right, bottom, at)

/**
 * The page strokes are written on: the [layout], the chapter [file], the [place] the book is at,
 * and which [screen] of the chapter that is, null until the page has said; [viewWidth] and
 * [viewHeight] are the view's.
 */
data class InkNotePage(val layout: Int, val file: String, val place: Any?, val screen: Int?, val viewWidth: Float, val viewHeight: Float)

/** One note on its way to its text: its strokes that do not have the anchor yet, and the anchor once it is known. */
class InkNote internal constructor(val group: String, page: InkNotePage, first: WrittenInk) {
    var page: InkNotePage = page
        internal set
    var box: InkNoteBox = first.noteBox()
        internal set
    var anchor: String? = null
        internal set
    internal val ids = mutableSetOf(first.id)
    internal val waiting = mutableSetOf(first.id)
    internal var asked = false
    internal var asks = 0
}

/** The strokes named in [ids], to be told their note [group] and its [anchor]. */
data class InkNoteAnchor(val ids: Set<String>, val group: String, val anchor: String)

/**
 * The notes written on the pages of a book while it is open, until each stroke has its anchor. A
 * stroke stays here until its anchor is handed out to be saved: one written while the page is
 * being asked waits for the same answer, and a note whose page has been left waits for it to come
 * back. What never gets an answer is only forgotten here; it is saved on its own layout already.
 */
class EpubInkNotes {
    private val notes = mutableListOf<InkNote>()

    /** Whether any stroke still waits for its anchor. */
    val waiting: Boolean get() = notes.any { it.waiting.isNotEmpty() }

    /** Takes in a [stroke] just written on [page]: into the note written last, or as the first of a new one. */
    fun add(stroke: WrittenInk, page: InkNotePage) {
        val open = notes.lastOrNull()
        if (open != null && open.page == page && open.box.takes(stroke)) {
            open.box = open.box.with(stroke)
            open.ids += stroke.id
            open.waiting += stroke.id
            return
        }
        // Only the note written last can still grow; one that is done and anchored is let go.
        notes.removeAll { it.waiting.isEmpty() }
        while (notes.size >= EPUB_INK_NOTES_WAITING) notes.removeAt(0)
        notes += InkNote(stroke.id, page, stroke)
    }

    /** Puts [stroke] in the note of the stroke named [id], whenever that was written; false when it is not here. */
    fun addTo(id: String, stroke: WrittenInk): Boolean {
        val note = notes.lastOrNull { id in it.ids } ?: return false
        note.ids += stroke.id
        note.waiting += stroke.id
        return true
    }

    /** The page at [place] of [file] has said it is the [screen]th of its chapter: notes written before that know it now. */
    fun shown(file: String, place: Any?, screen: Int) {
        for (note in notes) {
            val page = note.page
            if (page.screen == null && page.file == file && (page.place == null || page.place == place)) {
                note.page = page.copy(place = place, screen = screen)
            }
        }
    }

    /** A turn the notes were written ahead of did not come: which page they are on cannot be told. */
    fun forgetUnplaced() {
        notes.removeAll { it.page.place == null && it.page.screen == null }
    }

    /** The notes the page showing [screen] of [file] on [layout] can be asked about now. They count as asked until answered. */
    fun toAsk(layout: Int, file: String, screen: Int): List<InkNote> = notes.filter {
        !it.asked && it.anchor == null && it.waiting.isNotEmpty() &&
            it.page.layout == layout && it.page.file == file && it.page.screen == screen
    }.onEach { it.asked = true }

    /**
     * The page's answer about [note]: its anchor, or null when no text is by it, which settles it
     * too. The strokes to be told are handed back, also when the book has been closed meanwhile.
     */
    fun answered(note: InkNote, anchor: String?): InkNoteAnchor? {
        note.asked = false
        note.anchor = anchor
        if (anchor == null) notes.remove(note)
        return handOut(note)
    }

    /** The page gave no answer about [note]: it is asked again, but not for ever. */
    fun unanswered(note: InkNote) {
        note.asked = false
        note.asks++
        if (note.asks >= EPUB_INK_NOTE_ASKS) notes.remove(note)
    }

    /** The strokes whose anchors are known, each handed out once, to be saved. */
    fun takeAnchored(): List<InkNoteAnchor> = notes.mapNotNull(::handOut)

    private fun handOut(note: InkNote): InkNoteAnchor? {
        val anchor = note.anchor ?: return null
        if (note.waiting.isEmpty()) return null
        return InkNoteAnchor(note.waiting.toSet(), note.group, anchor).also { note.waiting.clear() }
    }

    fun clear() = notes.clear()
}

/** [strokes] with every one of [anchors] written on its own; the same list when none of them is in it. */
fun withInkAnchors(strokes: List<Any?>, anchors: List<InkNoteAnchor>): List<Any?> =
    anchors.fold(strokes) { list, note -> withInkAnchor(list, note.ids, note.group, note.anchor) }

/**
 * [next], the list [before] became when an area was filled or text was typed, with a name on every
 * stroke that is new in it. A fill belongs with the outline it was poured into and takes its note
 * and its anchor; typed text put in the place of what stood there keeps what that had.
 */
fun nameNewInk(before: List<Any?>, next: List<Any?>, newId: () -> String): List<Any?> {
    val known = before.toSet()
    return next.mapIndexed { index, stroke ->
        if (stroke !is Map<*, *> || stroke in known || inkId(stroke) != null) return@mapIndexed stroke
        val replaced = before.getOrNull(index)?.takeIf { before.size == next.size && (it as? Map<*, *>)?.get("pts") == stroke["pts"] }
        val kept = replaced?.let(::inkAnchorFields) ?: (inkFillOutline(before, stroke)?.let(::inkAnchorFields).orEmpty() - INK_ID)
        LinkedHashMap<Any?, Any?>(stroke).apply {
            putAll(kept)
            if (INK_ID !in kept) put(INK_ID, newId())
        }
    }
}

/** The stroke of [strokes] that [fill] was poured into: the last one whose box is the fill's. */
fun inkFillOutline(strokes: List<Any?>, fill: Any?): Any? {
    val map = fill as? Map<*, *> ?: return null
    if (map["kind"] != "fill") return null
    val box = writtenInk("", map["pts"].toString(), 0) ?: return null
    return strokes.lastOrNull { stroke ->
        val other = (stroke as? Map<*, *>)?.takeIf { it["kind"] != "fill" }?.let { writtenInk("", it["pts"].toString(), 0) }
        other != null && abs(other.left - box.left) <= 2f && abs(other.top - box.top) <= 2f &&
            abs(other.right - box.right) <= 2f && abs(other.bottom - box.bottom) <= 2f
    }
}

/** One letter of a line as the page draws it, in the page's units, with the size of its type. */
data class EpubInkLetter(val x: Float, val y: Float, val width: Float, val height: Float, val font: Float)

/**
 * One line of text near a note: its first letter is the [from]th of the chapter, its column runs
 * from [columnLeft] to [columnRight]. [letters] has one entry for each letter of the line, null for
 * one that is not drawn, as a space is not; [text] has the same letters and some that follow.
 */
data class EpubInkLine(val from: Int, val columnLeft: Float, val columnRight: Float, val letters: List<EpubInkLetter?>, val text: String)

/** What a page answered about the lines near a note: its screen, its view and the lines. */
data class EpubInkLines(val screen: Int, val viewWidth: Float, val viewHeight: Float, val lines: List<EpubInkLine>)

/**
 * Reads the page's answer to "what text is by these boxes", one answer for each box with a form
 * feed between them: "ok", the screen, the view's width and height, then three lines for each line
 * of text: where it begins in the chapter and its column's edges; its letters, each as left, top,
 * width, height and type size, or "-"; and the letters themselves. Null for a box without text.
 */
fun parseEpubInkLines(answer: String?): List<EpubInkLines?> = answer?.split('\u000c')?.map(::parseEpubInkLinesOfOne).orEmpty()

private fun parseEpubInkLinesOfOne(answer: String): EpubInkLines? {
    val rows = answer.split('\n').takeIf { it.size >= 7 && it[0] == "ok" && (it.size - 4) % 3 == 0 } ?: return null
    fun number(text: String) = text.toFloatOrNull()?.takeIf(Float::isFinite)
    val screen = rows[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val viewWidth = number(rows[2])?.takeIf { it > 0f } ?: return null
    val viewHeight = number(rows[3])?.takeIf { it > 0f } ?: return null
    val lines = rows.drop(4).chunked(3).mapNotNull { (head, letters, text) ->
        val parts = head.split(',').takeIf { it.size == 3 } ?: return@mapNotNull null
        EpubInkLine(
            parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return@mapNotNull null,
            number(parts[1]) ?: return@mapNotNull null, number(parts[2]) ?: return@mapNotNull null,
            letters.split(';').map { letter ->
                letter.split(',').mapNotNull(::number).takeIf { it.size == 5 && it[3] > 0f && it[4] > 0f }
                    ?.let { EpubInkLetter(it[0], it[1], it[2], it[3], it[4]) }
            },
            text,
        ).takeIf { line -> line.letters.size <= text.length && line.letters.any { it != null } }
    }
    return EpubInkLines(screen, viewWidth, viewHeight, lines).takeIf { lines.isNotEmpty() }
}

/** The letters from the [at]th of [text] on that a note keeps to find its place, never half of a letter that takes two. */
fun inkSnippet(text: String, at: Int): String {
    val end = minOf(text.length, at + EPUB_INK_SNIPPET)
    return text.substring(at, if (end - at > 1 && text[end - 1].isHighSurrogate()) end - 1 else end)
}

/**
 * The anchor of a note that fills [box] of a view in ink units, in the chapter [href], from the
 * lines [found] near it. The line is the one the note covers or underlines, and the letter the one
 * nearest the note's left end on it, so the note stays on its word wherever the line is broken. A
 * note whose middle lies outside the column is a margin note: it keeps its distance from the
 * column's edge, and stands by the head of the nearest line. Null when there is no letter to use.
 */
fun epubInkAnchorOf(found: EpubInkLines, href: String, box: InkNoteBox): EpubInkAnchor? {
    val left = box.left / READER_INK_WIDTH * found.viewWidth
    val right = box.right / READER_INK_WIDTH * found.viewWidth
    val top = box.top / READER_INK_HEIGHT * found.viewHeight
    val bottom = box.bottom / READER_INK_HEIGHT * found.viewHeight
    val line = found.lines.minByOrNull { inkLineDistance(it, left, top, right, bottom) } ?: return null
    val middle = (left + right) / 2f
    val margin = when {
        middle < line.columnLeft -> "l"
        middle > line.columnRight -> "r"
        else -> ""
    }
    val at = if (margin.isEmpty()) inkLetterNearest(line, left, right) else line.letters.indexOfFirst { it != null }
    val letter = line.letters.getOrNull(at) ?: return null
    val snippet = inkSnippet(line.text, at).ifBlank { return null }
    val marginEm = when (margin) {
        "l" -> (left - line.columnLeft) / letter.font
        "r" -> (left - line.columnRight) / letter.font
        else -> 0f
    }
    return EpubInkAnchor(
        line.from + at, letter.x, letter.y, letter.width, letter.height, letter.font, found.viewWidth, found.viewHeight,
        line.columnLeft, line.columnRight, margin, marginEm, href, snippet,
    )
}

/** How far [line] is from being the line that a note with these edges, in the page's units, covers or underlines. */
private fun inkLineDistance(line: EpubInkLine, left: Float, top: Float, right: Float, bottom: Float): Float {
    val drawn = line.letters.filterNotNull()
    // A raised figure or a large initial does not speak for its line.
    val usual = drawn.sortedBy { it.height }[drawn.size / 2]
    val height = bottom - top
    val flat = height < usual.height * 0.5f && right - left > height * 2f
    // A flat stroke is an underline more often than not, and belongs to the line over it. A note
    // over several lines stands by the first of them.
    val at = if (flat) (top + bottom) / 2f - usual.height * 0.3f else top + minOf(height / 2f, usual.height)
    val down = when {
        at < usual.y -> usual.y - at
        at > usual.y + usual.height -> (at - usual.y - usual.height) * 0.5f
        else -> 0f
    }
    val across = maxOf(0f, drawn.minOf { it.x } - right, left - drawn.maxOf { it.x + it.width })
    return down + across * 0.05f + abs(at - usual.y - usual.height / 2f) * 0.01f
}

/**
 * Which letter of [line] is nearest the left end of a note from [left] to [right]: the first one
 * whose middle lies under the note, else the one closest to its left end. A loop drawn round a word
 * reaches over the end of the word before it; the word it is drawn round is meant.
 */
private fun inkLetterNearest(line: EpubInkLine, left: Float, right: Float): Int {
    fun middle(index: Int) = line.letters[index]?.let { it.x + it.width / 2f }
    val drawn = line.letters.indices.filter { line.letters[it] != null }
    val under = drawn.firstOrNull { index -> middle(index)!!.let { it >= left && it <= right } }
        ?: return drawn.minBy { abs(middle(it)!! - left) }
    var begin = under
    while (begin > 0 && line.text[begin - 1] != ' ') begin--
    var end = under
    while (end + 1 < line.letters.size && line.text[end + 1] != ' ') end++
    val next = drawn.firstOrNull { it > end }
    return if (next != null && (end - under + 1) * 3 <= end - begin + 1 && middle(next)!! <= right) next else under
}

/** What the eraser touched, in the words of the lists as they are now: carried strokes by name, the page's own by name or place. */
data class ErasedInk(val carried: List<String>, val own: List<String>)

/**
 * The strokes the eraser touched, for lists that may have changed under it. [touched] counts in
 * [carried] and then [own] as they were when the pen came down. A stroke with a name is told by it.
 * One without is told by its place, as long as the page's own list is [ownNow] what it was; when
 * it is not, the place may be another stroke's, and nothing is erased for it.
 */
fun erasedInk(touched: Collection<Int>, carried: List<Any?>, own: List<Any?>, ownNow: List<Any?>): ErasedInk {
    val same = own === ownNow || own.size == ownNow.size && own.indices.all { samePlainInk(own[it], ownNow[it]) }
    return ErasedInk(
        touched.filter { it < carried.size }.mapNotNull { inkId(carried.getOrNull(it)) },
        touched.filter { it >= carried.size }.mapNotNull { index ->
            val at = index - carried.size
            inkId(own.getOrNull(at))?.let { "#$it" } ?: at.takeIf { same && it in own.indices }?.toString()
        },
    )
}

/** Whether two strokes are the same drawing; one may have been told its text meanwhile. */
private fun samePlainInk(one: Any?, other: Any?): Boolean {
    if (one == other) return true
    val keys = setOf<Any?>(INK_ID, INK_GROUP, INK_ANCHOR)
    return one is Map<*, *> && other is Map<*, *> && one.filterKeys { it !in keys } == other.filterKeys { it !in keys }
}
