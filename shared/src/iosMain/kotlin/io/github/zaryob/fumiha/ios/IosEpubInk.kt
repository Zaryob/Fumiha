package io.github.zaryob.fumiha.ios

import io.github.zaryob.fumiha.state.AnchoredInk
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.CARRIED_INK_SHEET_SHOWN
import io.github.zaryob.fumiha.state.CarriedInk
import io.github.zaryob.fumiha.state.EPUB_INK_LAYOUT_STRIDE
import io.github.zaryob.fumiha.state.EpubAnchorPlace
import io.github.zaryob.fumiha.state.EpubInkNotes
import io.github.zaryob.fumiha.state.EpubInkPlaces
import io.github.zaryob.fumiha.state.INK_ANCHOR
import io.github.zaryob.fumiha.state.InkNoteAnchor
import io.github.zaryob.fumiha.state.InkNotePage
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.anchoredInkElsewhere
import io.github.zaryob.fumiha.state.anchorsAsked
import io.github.zaryob.fumiha.state.applyEraseInkAtPayload
import io.github.zaryob.fumiha.state.carriedInkByScreen
import io.github.zaryob.fumiha.state.decodeEpubInkAnchor
import io.github.zaryob.fumiha.state.encodeCarriedInk
import io.github.zaryob.fumiha.state.encoded
import io.github.zaryob.fumiha.state.epubInkAnchorOf
import io.github.zaryob.fumiha.state.epubInkLinesScript
import io.github.zaryob.fumiha.state.epubInkPlacesScript
import io.github.zaryob.fumiha.state.eraseInkById
import io.github.zaryob.fumiha.state.inkAnchorFields
import io.github.zaryob.fumiha.state.inkFillOutline
import io.github.zaryob.fumiha.state.inkId
import io.github.zaryob.fumiha.state.inkPath
import io.github.zaryob.fumiha.state.inkSheetPage
import io.github.zaryob.fumiha.state.inkSheetsReadAgain
import io.github.zaryob.fumiha.state.parseDemoStroke
import io.github.zaryob.fumiha.state.parseEpubInkLines
import io.github.zaryob.fumiha.state.parseEpubInkPlaces
import io.github.zaryob.fumiha.state.sameEpubFile
import io.github.zaryob.fumiha.state.sameInkPlaces
import io.github.zaryob.fumiha.state.savedInkSheets
import io.github.zaryob.fumiha.state.withInkAnchors
import io.github.zaryob.fumiha.state.writtenInk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import kotlin.math.abs
import kotlin.random.Random

/** Takes what a page answered, or null when it could not. */
interface IosPageAnswer {
    fun answered(text: String?)
}

/** The page of the open EPUB, as the host shows it. */
interface FumihaIosEpubPage {
    /** Runs [script] in the page in view. Questions are put in the order they are asked, before any later turn. */
    fun ask(script: String, answer: IosPageAnswer)

    /** Saves the handwriting of [sheet] of the open book. */
    fun saveInk(sheet: String, strokes: List<Map<String, Any>>)
}

/**
 * Handwriting that stays by its text in an EPUB. A stroke is saved on the sheet of the layout it was
 * written in and told a moment later which words it stands by; a page laid out another way, on this
 * device or another, shows it by those words. The same is done on Android, in the same fields.
 */
internal class IosEpubInk(
    private val scope: CoroutineScope,
    private val read: () -> UiState,
    private val write: (UiState) -> Unit,
) {
    var host: FumihaIosEpubPage? = null

    /** The files of the book's chapters, in reading order. */
    var files: List<String> = emptyList()

    /** The screen in view: its layout, its file, and whether its lines run across and from the left. */
    private data class View(
        val page: Int, val layout: Int, val file: String, val screen: Int, val plain: Boolean, val width: Float, val height: Float,
    )

    /** The notes of one chapter that other layouts hold, and where the page said their words are now. */
    private class Chapter(val found: List<AnchoredInk>, val cutAt: Int?) {
        var places: Map<String, EpubAnchorPlace> = emptyMap()
        var known: Set<String> = emptySet()
        var width = 0f
        var height = 0f
        var byScreen: Map<Int, List<CarriedInk>> = emptyMap()
        val placed: Boolean get() = found.all { it.anchorText in known }

        fun place() {
            byScreen = if (width > 0f) carriedInkByScreen(found, places, width, height) else emptyMap()
        }
    }

    /** An erasure of carried strokes, to be taken back while the page's own list had [steps] steps. */
    private class Erased(val steps: Int, val ids: Set<String>, val before: Map<Int, List<Any?>>, val after: Map<Int, List<Any?>>)

    private var view: View? = null
    private val notes = EpubInkNotes()
    private var rest: Job? = null
    private var waitingSince = 0L
    private val chapters = mutableMapOf<Pair<Int, String>, Chapter>()
    private var asking: Job? = null
    private val erased = mutableMapOf<String, ArrayDeque<Erased>>()
    private var count = Random.nextInt(ID_COUNTS)

    /** A name for a stroke, short and its own among the strokes of a book: the time and a count. */
    fun newId(): String {
        count = (count + 1) % ID_COUNTS
        return now().toString(36) + count.toString(36).padStart(2, '0')
    }

    private fun now(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

    /** Another book is opened: nothing of the last one is carried on. */
    fun forget() {
        rest?.cancel()
        asking?.cancel()
        notes.clear()
        chapters.clear()
        erased.clear()
        view = null
        files = emptyList()
    }

    /** Whether strokes written now are told their text. */
    val names: Boolean get() = view?.plain == true && abs(read().inkSheet()) >= EPUB_INK_LAYOUT_STRIDE

    /** Where the strokes of a saved [sheet] are kept: beside the pages when it is of another device's numbering. */
    fun pathOf(book: Int, sheet: Int, strokes: List<Any?>): String? {
        if (sheet < EPUB_INK_LAYOUT_STRIDE) return null
        val anchor = strokes.firstNotNullOfOrNull { decodeEpubInkAnchor(inkAnchorFields(it)[INK_ANCHOR]) } ?: return null
        val file = files.getOrNull(inkSheetPage(sheet) - 1)
        return if (file != null && sameEpubFile(file, anchor.href)) null else "$ELSEWHERE.$book:$sheet"
    }

    private fun sheets(book: Int): Map<Int, List<Any?>> {
        val own = read().savedInkSheets(book)
        return own + elsewhere(book)
    }

    private fun elsewhere(book: Int): Map<Int, List<Any?>> {
        val prefix = "$book:"
        return (read().value(ELSEWHERE) as? Map<*, *>).orEmpty().mapNotNull { (key, strokes) ->
            val sheet = (key as? String)?.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.toIntOrNull() ?: return@mapNotNull null
            sheet to (strokes as? List<*> ?: return@mapNotNull null)
        }.toMap()
    }

    /** The page in view, each time it is turned or laid out anew. */
    fun shown(layout: Int, file: String, screen: Int, plain: Boolean, width: Float, height: Float) {
        view = View(read().i("r.page"), layout, file, screen, plain, width, height)
        show()
        if (!plain) return
        if (notes.waiting) askLines()
        if (chapter()?.placed == false) askPlaces()
    }

    /** The saved strokes changed: the chapters are found anew, keeping where their text is. */
    private fun findAgain() {
        val kept = chapters.toMap()
        chapters.clear()
        for ((key, old) in kept) {
            chapters[key] = find(key.first, key.second).also {
                it.places = old.places
                it.known = old.known
                it.width = old.width
                it.height = old.height
                it.place()
            }
        }
    }

    private fun find(layout: Int, file: String): Chapter {
        val state = read()
        val sheets = sheets(state.i("r.book"))
        val page = state.i("r.page")
        val found = anchoredInkElsewhere(sheets, layout, file, page)
        val all = if (found.isEmpty()) 0 else anchoredInkElsewhere(sheets, layout, file, page, Int.MAX_VALUE).size
        return Chapter(found, page.takeIf { all > found.size })
    }

    private fun chapter(): Chapter? {
        val at = view?.takeIf { it.plain } ?: return null
        return chapters.getOrPut(at.layout to at.file) { find(at.layout, at.file) }
    }

    private fun show() {
        val state = read()
        val at = view ?: return
        val strokes = encodeCarriedInk(chapter()?.byScreen?.get(at.screen).orEmpty())
        val sheet = state.inkSheet()
        if (state.list(CARRIED_INK_PATH) != strokes || state.i(CARRIED_INK_SHEET_SHOWN) != sheet) {
            write(state.update(CARRIED_INK_PATH to strokes, CARRIED_INK_SHEET_SHOWN to sheet))
        }
    }

    private suspend fun ask(script: String): String? {
        val page = host ?: return null
        val said = CompletableDeferred<String?>()
        page.ask(script, object : IosPageAnswer {
            override fun answered(text: String?) {
                said.complete(text)
            }
        })
        return withTimeoutOrNull(ANSWER_WAIT_MS) { said.await() }
    }

    /** Asks the page where the words of the carried notes are, until it is sure: fonts may still move them. */
    private fun askPlaces() {
        asking?.cancel()
        asking = scope.launch {
            var once = false
            for (attempt in 0 until PLACES_ASKS) {
                val at = view ?: return@launch
                val chapter = chapter()?.takeIf { it.found.isNotEmpty() } ?: return@launch
                val asked = anchorsAsked(chapter.found)
                val said = parseEpubInkPlaces(ask(epubInkPlacesScript(asked.mapNotNull(::decodeEpubInkAnchor))))
                if (view != at) continue
                if (said == null || !settled(said, at, asked.size)) {
                    delay(PLACES_AGAIN_MS)
                    continue
                }
                take(chapter, asked, said)
                show()
                if (once) return@launch
                once = true
                delay(PLACES_SURE_MS)
            }
        }
    }

    private fun settled(said: EpubInkPlaces, at: View, asked: Int): Boolean =
        said.ready && said.screen == at.screen && said.places.size == asked &&
            sameShape(said.viewWidth, said.viewHeight, at.width, at.height)

    private fun take(chapter: Chapter, asked: List<String>, said: EpubInkPlaces) {
        val places = asked.zip(said.places).mapNotNull { (text, place) -> place?.let { text to it } }.toMap()
        val same = said.viewWidth == chapter.width && said.viewHeight == chapter.height && sameInkPlaces(places, chapter.places)
        chapter.known = asked.toSet()
        if (same) return
        chapter.places = places
        chapter.width = said.viewWidth
        chapter.height = said.viewHeight
        chapter.place()
    }

    private fun sameShape(width: Float, height: Float, viewWidth: Float, viewHeight: Float): Boolean {
        if (width <= 0f || height <= 0f || viewWidth <= 0f || viewHeight <= 0f) return false
        val shown = viewWidth / viewHeight
        return abs(width / height - shown) <= shown * SHAPE_SLACK
    }

    /** Asks, once the pen has rested, which text the [strokes] just written stand by; [before] is the page as it was. */
    fun wrote(strokes: List<Any?>, before: List<Any?>) {
        val at = view?.takeIf { it.plain } ?: return
        val page = InkNotePage(at.layout, at.file, at.file, at.screen, at.width, at.height)
        val now = now()
        if (!notes.waiting) waitingSince = now
        for (stroke in strokes) {
            val written = writtenInk(inkId(stroke) ?: continue, parseDemoStroke(stroke as? Map<*, *> ?: continue), now) ?: continue
            val outline = inkFillOutline(before, stroke)?.let(::inkId)
            if (outline == null || !notes.addTo(outline, written)) notes.add(written, page)
        }
        askLater(if (now - waitingSince >= LONGEST_REST_MS) 0L else REST_MS)
    }

    private fun askLater(afterMs: Long) {
        rest?.cancel()
        rest = scope.launch {
            delay(afterMs)
            rest = null
            askLines()
        }
    }

    /** Asks the page in view about every note on it without an anchor; called too before anything takes the page away. */
    fun askLines() {
        if (!notes.waiting) return
        rest?.cancel()
        rest = null
        val book = read().i("r.book")
        save(book, notes.takeAnchored())
        val at = view ?: return
        val page = host ?: return
        val asked = notes.toAsk(at.layout, at.file, at.screen)
        if (asked.isEmpty()) return
        val boxes = asked.map { it.box }
        page.ask(epubInkLinesScript(boxes), object : IosPageAnswer {
            override fun answered(text: String?) {
                val found = parseEpubInkLines(text)
                var open = false
                val anchors = asked.mapIndexedNotNull { index, note ->
                    val lines = found.getOrNull(index)
                    if (found.size != asked.size || lines != null &&
                        (lines.screen != note.page.screen || !sameShape(lines.viewWidth, lines.viewHeight, note.page.viewWidth, note.page.viewHeight))
                    ) {
                        notes.unanswered(note)
                        open = true
                        null
                    } else notes.answered(note, lines?.let { epubInkAnchorOf(it, note.page.file, boxes[index]) }?.encoded())
                }
                save(book, anchors)
                if (open && rest == null) askLater(AGAIN_MS)
            }
        })
    }

    /** Writes [anchors] on their strokes: where they are saved, in the list the page shows, and in the steps to take back. */
    private fun save(book: Int, anchors: List<InkNoteAnchor>) {
        val state = read()
        if (anchors.isEmpty() || state.i("r.book") != book) return
        val changed = state.savedInkSheets(book).mapNotNull { (sheet, ink) ->
            withInkAnchors(ink, anchors).takeIf { it !== ink }?.let { sheet to it }
        }
        val updates = mutableListOf<Pair<String, Any?>>()
        changed.forEach { (sheet, ink) -> updates += inkPath(book, sheet) to ink }
        fun lists(root: String): List<Pair<String, List<*>>> = (state.value(root) as? Map<*, *>).orEmpty()
            .mapNotNull { (key, list) -> (key as? String)?.takeIf { it.startsWith("$book:") }?.let { "$root.$it" to (list as? List<*> ?: return@mapNotNull null) } }
        for ((path, ink) in lists("r.inkJoined")) withInkAnchors(ink, anchors).takeIf { it !== ink }?.let { updates += path to it }
        for (root in listOf("r.undoInk", "r.redoInk")) for ((path, steps) in lists(root)) {
            val next = steps.map { step -> (step as? List<*>)?.let { withInkAnchors(it, anchors) } ?: step }
            if (next.indices.any { next[it] !== steps[it] }) updates += path to next
        }
        if (updates.isEmpty()) return
        write(state.update(*updates.toTypedArray()))
        for ((sheet, ink) in changed) host?.saveInk(sheet.toString(), fields(ink))
        findAgain()
        show()
        if (chapter()?.placed == false) askPlaces()
    }

    /** Erases what a sweep over the page took of the carried strokes; on another layout a stroke goes whole. */
    fun eraseAt(payload: String, mode: String): Boolean {
        val shown = shownCarried()
        if (shown.isEmpty()) return false
        val (left, changed) = applyEraseInkAtPayload(shown, payload, mode)
        if (!changed) return false
        val kept = left.mapNotNull(::inkId).toSet()
        return erase(shown.mapNotNull(::inkId).filterNot { it in kept }.toSet())
    }

    private fun shownCarried(): List<Any?> {
        val state = read()
        return if (state.i(CARRIED_INK_SHEET_SHOWN) == state.inkSheet()) state.list(CARRIED_INK_PATH) else emptyList()
    }

    /** Erases the strokes named in [ids] from the sheets of other layouts they are saved on. */
    fun erase(ids: Set<String>): Boolean {
        if (ids.isEmpty()) return false
        val state = read()
        val book = state.i("r.book")
        val sheets = sheets(book).filterKeys { it >= EPUB_INK_LAYOUT_STRIDE }
        val after = eraseInkById(sheets, ids)
        if (after.isEmpty()) return false
        val steps = state.list(state.undoKey()).size
        for ((sheet, ink) in after) writeSheet(book, sheet, ink)
        val path = inkPath(book, state.inkSheet())
        erased.getOrPut(path) { ArrayDeque() }.addLast(Erased(steps, ids, after.keys.associateWith { sheets.getValue(it) }, after))
        write(read().update("r.pen.surface" to "page", "r.inkHistory.$path.undo" to true))
        findAgain()
        show()
        return true
    }

    /** Whether an erasure of carried strokes can be taken back from the page at [path]. */
    fun canUndo(path: String): Boolean = erased[path]?.isNotEmpty() == true

    /** Takes back the last erasure of carried strokes, when no later step of the page's own stands before it. */
    fun undoErase(): Boolean {
        val state = read()
        val book = state.i("r.book")
        val path = inkPath(book, state.inkSheet())
        val steps = erased[path] ?: return false
        val own = state.list(state.undoKey()).size
        val last = steps.lastOrNull()?.takeIf { it.steps >= own } ?: return false
        steps.removeLast()
        val now = sheets(book)
        for ((sheet, before) in last.before) {
            val held = now[sheet].orEmpty()
            val back = if (held == last.after[sheet]) before
            else held + before.filter { stroke -> inkId(stroke)?.let { it in last.ids } == true && held.none { inkId(it) == inkId(stroke) } }
            writeSheet(book, sheet, back)
        }
        write(read().update("r.inkHistory.$path.undo" to (own > 0 || steps.isNotEmpty())))
        findAgain()
        show()
        return true
    }

    private fun writeSheet(book: Int, sheet: Int, ink: List<Any?>) {
        val state = read()
        val path = if (sheet in elsewhere(book)) "$ELSEWHERE.$book:$sheet" else inkPath(book, sheet)
        write(state.update(
            path to ink, "r.undoInk.$book:$sheet" to null, "r.redoInk.$book:$sheet" to null,
            "r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false,
        ))
        host?.saveInk(sheet.toString(), fields(ink))
    }

    /** The handwriting of the open book read again after a sync: [saved] are its sheets as they are kept now. */
    fun readAgain(saved: Map<Int, List<Any?>>) {
        val state = read()
        val book = state.i("r.book")
        // Every change here is saved as it is made, so what is kept is never behind what is shown.
        val changed = inkSheetsReadAgain(sheets(book), saved) { false }
        if (changed.isEmpty()) return
        val updates = mutableListOf<Pair<String, Any?>>()
        for ((sheet, ink) in changed) {
            val beside = pathOf(book, sheet, ink) ?: "$ELSEWHERE.$book:$sheet".takeIf { sheet in elsewhere(book) }
            updates += (beside ?: inkPath(book, sheet)) to ink
            updates += listOf("r.undoInk.$book:$sheet" to null, "r.redoInk.$book:$sheet" to null)
            updates += listOf("r.inkHistory.${inkPath(book, sheet)}.undo" to false, "r.inkHistory.${inkPath(book, sheet)}.redo" to false)
        }
        erased.clear()
        write(state.update(*updates.toTypedArray()))
        findAgain()
        show()
        if (chapter()?.placed == false) askPlaces()
    }

    companion object {
        /** Sheets numbered as another device numbers them. They are shown by their text alone. */
        const val ELSEWHERE = "r.inkElsewhere"
        private const val ID_COUNTS = 36 * 36
        private const val REST_MS = 300L
        private const val LONGEST_REST_MS = 2_000L
        private const val AGAIN_MS = 700L
        private const val ANSWER_WAIT_MS = 3_000L
        private const val PLACES_ASKS = 60
        private const val PLACES_AGAIN_MS = 60L
        private const val PLACES_SURE_MS = 400L
        private const val SHAPE_SLACK = 0.02f

        /** The strokes of [ink] with everything they carry, as they are saved. */
        @Suppress("UNCHECKED_CAST")
        fun fields(ink: List<Any?>): List<Map<String, Any>> =
            ink.filterIsInstance<Map<*, *>>().map { stroke -> stroke.filterValues { it != null } as Map<String, Any> }
    }
}
