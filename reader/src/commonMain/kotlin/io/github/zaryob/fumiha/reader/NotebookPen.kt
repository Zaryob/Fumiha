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
import io.github.zaryob.fumiha.state.notebookShapeTools

/**
 * The one pen a book and a notebook beside it share. The notebook's bar is the only pen menu on
 * screen; it picks the pen, the eraser, the colour and the width, which both surfaces already keep
 * in `r.pen.*`. The link remembers the order the two were written in, so undo goes back through the
 * strokes as they were made, across both, and redo comes forward the same way.
 */
class NotebookPenLink {
    /** A notebook stands beside the book with its pen picked, so the book writes with that pen too. */
    var penPicked by mutableStateOf(false)

    /** The notebook's bar is open; folded, it leaves the finger to the page, see [fingerWritesWithPen]. */
    var barOpen by mutableStateOf(true)

    /** The notebook's bar has a panel open beside it: a tap on the book folds it, as one on the notebook does. */
    var panelOpen by mutableStateOf(false)

    /** Counts the taps on the book that asked the notebook's bar to fold its panel. */
    var folds by mutableStateOf(0)
        private set

    fun foldPanel() {
        folds++
    }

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

    /** Takes the pen of the notebook beside the book, which writes on both; null while there is no sheet to write on. */
    var takePen by mutableStateOf<(() -> Unit)?>(null)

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
fun NotebookPenBarLasts(place: String, vararg notebooks: ScrapbookController?, onLeave: () -> Unit = {}) {
    val leave by rememberUpdatedState(onLeave)
    val held = remember { arrayOf(place) }
    val all by rememberUpdatedState(notebooks)
    LaunchedEffect(place) {
        if (held[0] == place) return@LaunchedEffect
        held[0] = place
        all.forEach { it?.putPenAway() }
        leave()
    }
}

/**
 * What a notebook's bar does as it goes: a shape or the fill in hand is a tool of the page drawn on,
 * and the book opened next begins with its pen.
 */
fun penAfterNotebook(state: UiState): String? =
    "penPick:${state.i("r.pen.slot")}".takeIf { state.s("r.pen.tool") in notebookShapeTools }

/**
 * How much of its foot a page lying at [page] in the window keeps free for the pen bar at [bar]:
 * from the bar's top edge down, and nothing where the bar lies on another page or beside this one.
 */
fun pageFootRoom(page: Rect, bar: Rect?): Float {
    if (bar == null || bar.right <= page.left || bar.left >= page.right) return 0f
    if (bar.top >= page.bottom || bar.bottom <= page.top) return 0f
    return (page.bottom - bar.top).coerceIn(0f, page.height)
}

/** Takes the pen and opens its bar. */
internal fun ScrapbookController.takePen() {
    finishEditing()
    selection = emptySet()
    mode = "pen"
    penBarOpen = true
}

/** Folds the pen bar with whatever stands open beside it; the pen stays in hand. False when none was open. */
fun ScrapbookController.foldPenBar(): Boolean {
    if (mode != "pen" || !penBarOpen) return false
    penBarOpen = false
    penPanel = null
    return true
}

/**
 * Whether a touch on a notebook's page is the menu's. With a tool in hand it belongs to the tool;
 * but where the device's own pen writes ([ScrapbookController.nativePen]) and a finger does not
 * ([fingerWrites]), the finger opens the menu as it does on a book's page.
 */
fun ScrapbookController.touchOpensMenu(fingerWrites: Boolean): Boolean =
    pending == null && (!penBarOpen || (mode == "pen" && nativePen && !fingerWrites))

/** Closes the pen bar and lays the pen down; Select is what a notebook opens with. */
fun ScrapbookController.putPenAway() {
    penBarOpen = false
    if (mode == "pen") mode = "select"
}

/** How the pen bar stands over a page. */
enum class PenBarState {
    /** The pen is in hand and its bar is on the page. */
    OPEN,
    /** The bar has made way for the page and the pen is still in hand. */
    FOLDED,
    /** The pen is laid down, as "Done" does it. */
    CLOSED,
}

fun penBarStateOf(penOut: Boolean, barOpen: Boolean): PenBarState = when {
    !penOut -> PenBarState.CLOSED
    barOpen -> PenBarState.OPEN
    else -> PenBarState.FOLDED
}

/**
 * Whether a touch on the page writes, the same on every device. A real pen ([stylus]) writes for as
 * long as it is in hand, its bar folded or not. A finger writes only while the bar is open, and
 * there only where [fingerAllowed]; with the bar folded or closed it turns pages and selects.
 */
fun touchWrites(stylus: Boolean, bar: PenBarState, fingerAllowed: Boolean): Boolean = when (bar) {
    PenBarState.OPEN -> stylus || fingerAllowed
    PenBarState.FOLDED -> stylus
    PenBarState.CLOSED -> false
}

/**
 * Whether a finger writes on a page: one rule for a book alone, two books, a book beside a
 * notebook and the notebook itself. While a pen is out ([penOut]) and its bar open ([barOpen]) the
 * finger is the pen's; pages are turned and menus opened once the bar is folded or put away. A device with a pen engine of its own
 * ([nativeStylus]), one where only the stylus draws ([penOnly]) and the reader's touch lock
 * ([touchLock]) leave writing to the stylus, unless the finger is let in beside that pen
 * ([besidePen], see [LocalFingerBesidePen]).
 */
fun fingerWritesWithPen(
    penOut: Boolean, nativeStylus: Boolean, penOnly: Boolean, touchLock: Boolean, besidePen: Boolean = false, barOpen: Boolean = true,
): Boolean = touchWrites(
    stylus = false, bar = penBarStateOf(penOut, barOpen),
    fingerAllowed = !touchLock && (besidePen || (!nativeStylus && !penOnly)),
)

/** The action that undoes on [surface]. */
fun sharedUndoAction(surface: String?): String = if (surface == PEN_ON_BOOK) "undo:page" else "scrapUndo"

/** The action that redoes on [surface]. */
fun sharedRedoAction(surface: String?): String = if (surface == PEN_ON_BOOK) "redo:page" else "scrapRedo"

/**
 * Whether the book's page keeps its taps and zone turns. A pen that is out takes them, the book's
 * own ([bookPen]) or the notebook's beside it where a finger writes with it ([fingerWrites]),
 * unless the device's pen engine leaves a finger the page (then [fingerPage] holds).
 */
fun pageZonesActive(zoneEnabled: Boolean, bookPen: Boolean, fingerPage: Boolean, fingerWrites: Boolean = false): Boolean =
    zoneEnabled && ((!bookPen && !fingerWrites) || fingerPage)

/**
 * Whether the pen shared with the notebook beside the book writes from the stylus alone, leaving
 * a finger the page's own taps and turns. That is so only where a finger does not write
 * ([fingerMayWrite] false: a device with its own pen, a pen-only setting, the touch lock).
 */
fun sharedPenStylusOnly(sharedPen: Boolean, bookPen: Boolean, fingerMayWrite: Boolean): Boolean =
    sharedPen && !bookPen && !fingerMayWrite

/**
 * Whether only the stylus draws on a device that has no pen engine of its own: the system is set
 * to draw with the pen alone ([systemPenOnly]), or a pen has touched the screen in this run
 * ([penSeen]), after which a finger or a resting palm is no longer taken for one.
 */
fun penOnlyDrawing(systemPenOnly: Boolean, penSeen: Boolean): Boolean = systemPenOnly || penSeen

/**
 * Whether the pen shared with the notebook takes a finger on the book. Where a finger writes, it
 * does unless the touch lock is on. On a device where only the stylus draws ([deviceStylusOnly])
 * nothing is changed: the ink layer holds a finger only while the book's own pen was left out
 * with its touch lock off, as it always has, and otherwise the finger is the page's.
 */
fun sharedPenTakesFinger(deviceStylusOnly: Boolean, bookPenOn: Boolean, touchLock: Boolean): Boolean =
    if (deviceStylusOnly) bookPenOn && !touchLock else !touchLock

/**
 * What a finger's tap on a page does while a pen is out there. Where a finger writes, the tap is
 * the tool's own (a dot), and it reaches the reader only to fold the pen's open panels; the menu
 * is reached from the status line. Everywhere else the tap is the page's, as it was.
 */
fun <T> fingerTapWithPen(fingerWrites: Boolean, penPanelsOpen: Boolean, pageTap: T): T? =
    if (fingerWrites && !penPanelsOpen) null else pageTap
