package io.github.zaryob.fumiha.state

/**
 * What Back closes, one name for each thing that can stand open. [UiState.backLayer] picks the one
 * that was opened last; the reducer and both platforms read the same answer, so the key, the drawn
 * buttons and the system's own Back never disagree about what goes first.
 */
enum class BackLayer {
    /** The question whether to take a book from a nearby device; it stands over every screen. */
    NearbyReceive,

    // In a book, from what lies on top down to the book itself.
    ExitQuestion,
    NoteCard,
    ToolCard,
    MenuPage,
    Menu,
    Selection,
    PageGrid,
    TextDraft,
    /** A panel open beside the pen's bar: it is shut first, and the pen stays in hand. */
    PenPanel,
    Pen,
    /** The pen of the notebook beside the book. Its state is the platform's, which also puts it away. */
    NotebookPen,
    /** The notebook in front of its book on a phone: Back shows the book again, and the notebook keeps its tab. */
    NotebookTab,
    Panel,
    SpeechOptions,
    Speech,
    /** The offer to read a PDF of small type as text. The platform remembers that it was answered. */
    TextOffer,
    /** The notebook, translation or second book beside the book. The platform closes it. */
    SidePage,
    Book,

    // In the library.
    NearbySend,
    FolderQuestion,
    /** The sync question. Whether it is showing is the platform's to say, and to settle. */
    SyncOffer,
    Sheet,
    BookSelection,
    Folder,
    Source,
    Filters,

    /** Another screen with a screen behind it to go back to. */
    Screen,

    /** Nothing is open on the library: Back leaves the app. */
    Leave,
}

/**
 * Whether Back can lead from here to another screen of the library, and not only close what lies over
 * it. Only then does a Back gesture show the screen underneath.
 */
val BackLayer.changesScreen: Boolean
    get() = this == BackLayer.Sheet || this == BackLayer.Folder || this == BackLayer.Source || this == BackLayer.Screen

/** What a swipe in from the screen's edge closes. */
enum class EdgeSwipe { Nothing, InnerPage, Layer }

/** What is drawn over every screen, and so over a page that is open inside one. */
private val OVER_INNER_PAGES =
    setOf(BackLayer.NearbyReceive, BackLayer.ExitQuestion, BackLayer.ToolCard, BackLayer.NearbySend, BackLayer.FolderQuestion, BackLayer.SyncOffer)

/**
 * What a swipe from the edge closes where this is what lies on top. A page open inside the screen, of
 * which the state does not know, goes first, as with Android's Back; [innerOver] says whether it lies
 * over what is written on, and is null when none is open. An app is not left by a swipe. While a pen is
 * out the swipe is the pen's: a finger writes from the very edge of the page. Only a page that lies
 * over the writing is closed then.
 */
fun BackLayer.edgeSwipe(innerOver: Boolean?): EdgeSwipe {
    val pen = this == BackLayer.PenPanel || this == BackLayer.Pen || this == BackLayer.NotebookPen
    return when {
        innerOver != null && this !in OVER_INNER_PAGES && (innerOver || !pen) -> EdgeSwipe.InnerPage
        pen || this == BackLayer.Leave -> EdgeSwipe.Nothing
        else -> EdgeSwipe.Layer
    }
}

/** Whether what Back closes is a question or a choice that rose from the foot of the screen, which a Back gesture draws down again. */
val BackLayer.closesSheet: Boolean
    get() = this == BackLayer.FolderQuestion || this == BackLayer.ExitQuestion || this == BackLayer.SpeechOptions

/** What a book's page is marked, cut or read for: each is ended by Back before the book is left. */
private val PAGE_TASKS = listOf("r.scrap.full", "r.scrap.highlights", "r.pdf.cropSelect", "r.pdf.regionSelect", "r.pdf.select")

/**
 * Whether Back, which closes [layer] now, leaves the book and does nothing else first: no task on
 * the page is ended, nothing written is kept and no notebook is gone back to.
 */
fun UiState.backLeavesBook(layer: BackLayer): Boolean =
    layer == BackLayer.Book && !b("r.finished") && PAGE_TASKS.none(::b) && value("r.returnNote.scrapPage") == null && draftsLeftBy("back").isEmpty()

/** The filters of the library, as `lib.f.<name>` keeps them. */
internal val libraryFilterGroups = listOf("status", "fmt", "tag", "series", "author")

/** A selection of words, with the tools that belong to it; it lies under the menu, not over it. */
private val SELECTION_TOOLS = setOf("selection", "annotation")

/**
 * The one thing Back closes now. [notebookPen] and [syncOffer] are what the state does not hold:
 * whether the notebook beside the book has its pen out, and whether the sync question is showing.
 */
fun UiState.backLayer(notebookPen: Boolean = false, syncOffer: Boolean = false): BackLayer {
    val screen = s("screen")
    val tool = s("r.tool.mode")
    return when {
        s("receive.host").isNotEmpty() -> BackLayer.NearbyReceive
        screen == "reader" && !b("r.err") -> when {
            // A finished book stands closed over everything of its page: Back leaves it.
            b("r.finished") -> BackLayer.Book
            b("r.exitConfirm") -> BackLayer.ExitQuestion
            b("r.live.open") -> BackLayer.NoteCard
            tool.isNotEmpty() && tool !in SELECTION_TOOLS -> BackLayer.ToolCard
            // A page inside one of the menu's pages goes back to that page; any other is shut with the menu.
            b("r.menu") -> if (s("r.more").isNotEmpty()) BackLayer.MenuPage else BackLayer.Menu
            s("r.sel").isNotEmpty() || tool.isNotEmpty() -> BackLayer.Selection
            i("r.pdf.grid") > 1 -> BackLayer.PageGrid
            // The text box is opened with the pen in hand, so it goes before the pen is put down.
            b("r.pen.textDraft.open") -> BackLayer.TextDraft
            // A bar folded into its button shows no panel, so there is none to shut.
            b("r.pen.on") -> if (penExpanded() && penPanel() != null) BackLayer.PenPanel else BackLayer.Pen
            notebookPen -> BackLayer.NotebookPen
            notebookTabInFront() -> BackLayer.NotebookTab
            s("r.more").isNotEmpty() -> BackLayer.MenuPage
            s("r.panel").isNotEmpty() -> BackLayer.Panel
            b("r.ttsOptions") -> BackLayer.SpeechOptions
            b("r.tts") -> BackLayer.Speech
            b("r.pdf.textOffer") -> BackLayer.TextOffer
            s("r.split").isNotEmpty() -> BackLayer.SidePage
            else -> BackLayer.Book
        }
        screen != "reader" && s("share.link").isNotEmpty() -> BackLayer.NearbySend
        screen != "reader" && b("folders.askScan") -> BackLayer.FolderQuestion
        screen == "library" -> when {
            syncOffer -> BackLayer.SyncOffer
            s("sheet").isNotEmpty() -> BackLayer.Sheet
            b("lib.select") -> BackLayer.BookSelection
            s("lib.dir").isNotEmpty() || value("lib.shelf") != null -> BackLayer.Folder
            s("lib.source", "all") != "all" -> BackLayer.Source
            // Filters kept for this collection are a saved choice, and Back never erases one.
            !b("lib.pinned") && libraryFilterGroups.any { list("lib.f.$it").isNotEmpty() } -> BackLayer.Filters
            else -> BackLayer.Leave
        }
        else -> BackLayer.Screen
    }
}

/**
 * The page Back shows from one of the menu's pages: the page it was opened from, which stands
 * before the last stroke of its name, or none when it was opened from the menu's first page.
 */
fun menuPageAbove(page: String): String? = page.substringBeforeLast('/', "").ifEmpty { null }
