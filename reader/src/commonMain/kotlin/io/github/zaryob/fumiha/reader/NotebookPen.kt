package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import io.github.zaryob.fumiha.notebook.ScrapbookController
import io.github.zaryob.fumiha.state.UiState

/**
 * The one pen a book and a notebook beside it share. The notebook's bar is the only pen menu on
 * screen; it picks the pen, the eraser, the colour and the width, which both surfaces already keep
 * in `r.pen.*`. The link remembers the order the two were written in, so undo goes back through the
 * strokes as they were made, across both, and redo comes forward the same way.
 */
class NotebookPenLink {
    /** A notebook stands beside the book with its pen picked, so the book writes with that pen too. */
    var penPicked by mutableStateOf(false)

    /** The notebook's menu, kept here so the reader knows of it while the notebook stands beside a book. */
    val frame = NotebookFrameState()

    /**
     * Where the pen bar lies in the window while it is open along the foot of a small screen, and
     * null otherwise. The notebook page under it keeps that much of its foot free, so the bar stands
     * on the ground below the sheet and no part of the sheet is out of the pen's reach.
     */
    var footBar by mutableStateOf<Rect?>(null)

    /** Where the notebook's page beside a book lies in the window; the bar along the foot is that page's. */
    var besidePane by mutableStateOf<Rect?>(null)

    private var written by mutableStateOf(emptyList<String>())
    private var undone by mutableStateOf(emptyList<String>())

    /** The pen wrote or erased on [surface], [PEN_ON_BOOK] or [PEN_ON_NOTEBOOK]. */
    fun wrote(surface: String) {
        written = (written + surface).takeLast(PEN_ORDER_KEPT)
        undone = emptyList()
    }

    /**
     * The surface undo takes back now: the one written on last that still has something to take
     * back. Turning the book's page or the notebook's changes what each can undo, so an entry whose
     * surface has nothing left is passed over rather than leaving the button dead.
     */
    fun undoSurface(book: Boolean, notebook: Boolean): String? = written.nextOf(book, notebook)

    /** The surface redo brings back now, by the same rule. */
    fun redoSurface(book: Boolean, notebook: Boolean): String? = undone.nextOf(book, notebook)

    fun undid(surface: String) {
        written = written.withoutLast(surface)
        undone = undone + surface
    }

    fun redid(surface: String) {
        undone = undone.withoutLast(surface)
        written = written + surface
    }
}

/**
 * The menu of the notebook on screen: whether it is open, which of its four pages is shown, and
 * what it asked the notebook's page to show in the sheet's place. A notebook alone draws the menu
 * itself; beside a book the reader draws it across both pages, as it draws a book's.
 */
class NotebookFrameState {
    var menu by mutableStateOf(false)
        private set
    /** The open page: "" for the place in the notebook, "pages", "look", "split" or "more". */
    var panel by mutableStateOf("")
        private set
    /** A page of its own inside the open page, such as the screen's light; "" for the page itself. */
    var sub by mutableStateOf("")
    /** What takes the sheet's place: "template" for the papers, "new" for a new notebook, "" for the sheet. */
    var asked by mutableStateOf("")
    /** The book's highlights stand beside a notebook that is alone on screen. */
    var highlights by mutableStateOf(false)

    fun open(page: String = "") {
        panel = page
        sub = ""
        menu = true
    }

    /** The page whose button was touched: opened, or shut again if it was the one open. */
    fun show(page: String) {
        panel = if (panel == page) "" else page
        sub = ""
    }

    fun close() {
        menu = false
        panel = ""
        sub = ""
    }
}

internal const val PEN_ON_BOOK = "book"
internal const val PEN_ON_NOTEBOOK = "notebook"
private const val PEN_ORDER_KEPT = 200

private fun List<String>.nextOf(book: Boolean, notebook: Boolean): String? =
    lastOrNull { if (it == PEN_ON_BOOK) book else notebook }
        ?: PEN_ON_NOTEBOOK.takeIf { notebook }
        ?: PEN_ON_BOOK.takeIf { book }

private fun List<String>.withoutLast(surface: String): List<String> {
    val at = lastIndexOf(surface)
    return if (at < 0) this else filterIndexed { index, _ -> index != at }
}

val LocalNotebookPen = staticCompositionLocalOf { null as NotebookPenLink? }

/**
 * Whether a notebook stands beside the book in this layout. A notebook split, and the third panel
 * of a window that folds in three, put the two on screen together; a notebook opened full or in a
 * window of its own has no book beside it to write on.
 */
fun notebookBesideBook(split: String, threePanels: Boolean): Boolean =
    split == "text" || (threePanels && split in listOf("doc", "other"))

/**
 * Where a notebook stands on screen in [state]: "notes" on its own screen, "over" laid over a
 * book or "beside" it, with that book's number, and "" when none is shown here.
 */
fun notebookPlace(state: UiState, threePanels: Boolean): String = when {
    // Handed to a window of its own, the notebook is not written on here.
    state.b("notes.elsewhere") -> ""
    state.s("screen") == "notes" -> if (state.b("notes.browse")) "" else "notes"
    state.s("screen") == "reader" -> when {
        // Another book has another notebook beside it: the place is the book's.
        state.b("r.scrap.full") -> "over:${state.i("r.book")}"
        notebookBesideBook(state.s("r.split").let { if (it == "ink") "text" else it }, threePanels) -> "beside:${state.i("r.book")}"
        else -> ""
    }
    else -> ""
}

/**
 * The notebook's pen bar and the tool in hand last as long as the notebook keeps its [place] on
 * screen. The frame around it may be built again, by a turned or resized window, a fold or a new
 * layout of the two pages, and the bar is still there afterwards. When the notebook leaves its
 * place the bar goes with it, so it is never found open on a notebook opened later.
 */
@Composable
fun NotebookPenBarLasts(place: String, vararg notebooks: ScrapbookController?) {
    val held = remember { arrayOf(place) }
    val all by rememberUpdatedState(notebooks)
    LaunchedEffect(place) {
        if (held[0] == place) return@LaunchedEffect
        held[0] = place
        all.forEach { it?.putPenAway() }
    }
}

/**
 * How much of its foot a page lying at [page] in the window keeps free for the pen bar at [bar]:
 * from the bar's top edge down, and nothing where the bar lies on another page or beside this one.
 */
fun pageFootRoom(page: Rect, bar: Rect?): Float {
    if (bar == null || bar.right <= page.left || bar.left >= page.right) return 0f
    if (bar.top >= page.bottom || bar.bottom <= page.top) return 0f
    return (page.bottom - bar.top).coerceIn(0f, page.height)
}

/** Closes the pen bar and lays the pen down; Select is what a notebook opens with. */
fun ScrapbookController.putPenAway() {
    penBarOpen = false
    if (mode == "pen") mode = "select"
}

/**
 * Whether the book's own pen lets a finger draw: its pen is out and its touch lock is off. Beside a
 * notebook that rule stays the book's own; the notebook's bar never overrides it.
 */
fun bookPenLetsFingerDraw(state: UiState): Boolean = state.b("r.pen.on") && !state.penPalmLock()

/** The action that undoes on [surface]. */
fun sharedUndoAction(surface: String?): String = if (surface == PEN_ON_BOOK) "undo:page" else "scrapUndo"

/** The action that redoes on [surface]. */
fun sharedRedoAction(surface: String?): String = if (surface == PEN_ON_BOOK) "redo:page" else "scrapRedo"

/**
 * Whether the book's page keeps its taps and zone turns. The book's own pen takes them while it is
 * out, unless the device's pen engine leaves a finger the page (then [fingerPage] holds). Beside a
 * notebook the book's own pen is down ([bookPen] false), so a finger still turns the page.
 */
fun pageZonesActive(zoneEnabled: Boolean, bookPen: Boolean, fingerPage: Boolean): Boolean =
    zoneEnabled && (!bookPen || fingerPage)

/**
 * Whether the shared pen writes from the stylus alone. A finger on the book is the page's, unless
 * the book's own rule lets a finger draw ([bookLetsFingerDraw]); then that rule stays the book's.
 */
fun sharedPenStylusOnly(sharedPen: Boolean, bookPen: Boolean, bookLetsFingerDraw: Boolean): Boolean =
    sharedPen && !bookPen && !bookLetsFingerDraw
