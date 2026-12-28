package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline

/**
 * The demo tour is its own little world. Everything it shows comes from the words below and from
 * the plain reducer running over a [UiState] this file builds; the app's state, its store and its
 * preferences are never passed in, so the tour has no way to reach them.
 */
data class DemoTourTexts(
    val book: String,
    val author: String,
    val chapter: String,
    /** The second chapter's title; each chapter opens on a page of its own. */
    val chapterTwo: String,
    /** The first chapter, one paragraph per entry; one sentence stands between two `|` marks. */
    val pageOne: List<String>,
    /** The second chapter; its second paragraph holds the sentence between two `|` marks. */
    val pageTwo: List<String>,
    /** The sentences the listening step marks, one after another; each sits in page two. */
    val spoken: List<String>,
    val notebook: String,
    val quote: String,
    val citation: String,
    /** The tour card's own words, one line per step. */
    val steps: List<String>,
    val showMe: String,
    val next: String,
    val addBook: String,
)

const val DEMO_TOUR_STEPS = 7
const val DEMO_TOUR_END = 6
const val TOUR_BOOK = 0
private const val TOUR_NOTEBOOK = "demo-tour-notebook"
private const val TOUR_ENTRY = "demo-tour-entry"

/** The pen line the writing step draws, in the page's own 1000 × 1333 measures. */
val DEMO_TOUR_POINTS: List<Pair<Float, Float>> = listOf(
    150f to 1010f, 210f to 995f, 270f to 1015f, 330f to 1000f, 390f to 1020f, 450f to 1005f,
    510f to 1025f, 570f to 1010f, 630f to 1028f,
)
const val DEMO_TOUR_INK_WIDTH = 1000f
const val DEMO_TOUR_INK_HEIGHT = 1333f

/** The reading settings the tour borrows, read only, so its page is set the way the person reads. */
private val DEMO_TOUR_READING = listOf("r.f", "r.a", "r.bg", "r.night")

/**
 * The tour's page, book, notebook and everything the reader needs, built without a store: the same
 * in-memory shape the debug prototype and the UI tests read, with a catalog view that only tells the
 * reader where the menu is. [reading] is the app's state, only read: its type and page settings are
 * copied, so the sample book is set as the person's own books are. Nothing is ever written back.
 */
fun demoTourState(
    texts: DemoTourTexts, reading: UiState? = null,
    /** The number the sample book goes by, where it must not be one of the reader's own. */
    bookId: Int = TOUR_BOOK,
): UiState {
    val book = DemoBook(
        id = bookId, t = texts.book, a = texts.author, f = "EPUB", p = 45, series = "", sn = 0,
        tags = emptyList(), mb = 0.4, dir = "", last = 0, added = 0, pages = 2,
        // A flowing book, like the books most readers bring: its page takes ink, and its look panel
        // holds the type size the second step asks for.
        fixed = false,
    )
    val document = DocumentTimeline(2, listOf(DocumentChapter(texts.chapter, 1)), emptyList())
    val notebooks = listOf(
        mapOf(
            "id" to TOUR_NOTEBOOK, "title" to texts.notebook, "template" to "dot", "count" to 1,
            "book" to bookId, "bookTitle" to texts.book, "updated" to 0, "cover" to "",
        ),
    )
    val entries = listOf(
        mapOf(
            "id" to TOUR_ENTRY, "noteId" to TOUR_NOTEBOOK, "kind" to "text",
            "quote" to texts.quote, "bookId" to bookId, "bookTitle" to texts.book,
            "page" to 2, "citation" to texts.citation,
        ),
    )
    val base = initialCatalogState()
    val borrowed = reading?.let { app ->
        DEMO_TOUR_READING.mapNotNull { key -> app.value(key)?.let { key to it } }
    }.orEmpty()
    val copied = if (borrowed.isEmpty()) base else base.update(*borrowed.toTypedArray())
    // A book's pages are hyphenated until the person turns it off, as the reader's own defaults say.
    val settled = if (copied.value("r.a.hyph") == null) copied.update("r.a.hyph" to true) else copied
    return settled
        // A plain catalog view, not a store: it is what lets the reader show its own menu (with the
        // type size right under Theme) and its notebook beside the page. It holds no library and
        // reaches nothing.
        .copy(books = listOf(book), catalog = CatalogView(loading = false), openDocument = document)
        .update(
            "screen" to "reader",
            "r.book" to bookId,
            "r.page" to 1,
            "r.prev" to 1,
            "r.touch" to true,
            "r.gest" to true,
            "r.status" to true,
            "r.menu" to false,
            "r.panel" to null,
            "r.sel" to null,
            "r.hl" to null,
            "r.tts" to false,
            "r.ttsSupported" to true,
            "r.speed" to 1.0,
            "r.split" to null,
            "r.pen.on" to false,
            // The tour writes with its own ink surface over the page, so the floating pen button
            // stays away from the demonstration.
            "r.quick" to false,
            // A still page on every screen: the tour never needs a frame of animation.
            "r.turnAnim" to "none",
            "r.pdf.grid" to 1,
            // An EPUB: the status line leaves out a chapter count that a flowing book cannot give.
            "r.epub" to true,
            // One page across and left to right, whatever the person's books ask for: the tour is
            // one short book in rows.
            "r.a.cols" to 1,
            "r.a.dir" to "ltr",
            // The size the type step starts from, so a larger one can be told apart.
            "tour.size" to settled.i("r.f.size", 19),
            "r.bms" to emptyList<Int>(),
            "notes.active" to TOUR_NOTEBOOK,
            "notes.template" to "dot",
            "notes.list" to notebooks,
            "notes.entries" to entries,
        )
}

/**
 * Where the tour is, and the little world it is showing. [step] counts from 0; the last card is
 * [DEMO_TOUR_END]. [done] is a step whose thing the reader just did by hand, waiting for the card to
 * move on; [showNonce] asks the screen to play the current step once.
 */
data class DemoTour(
    val state: UiState,
    val step: Int = 0,
    val closed: Boolean = false,
    val addBook: Boolean = false,
    val done: Int = -1,
    val showNonce: Int = 0,
    /** Whether the reader has written on the page with their own hand. */
    val inked: Boolean = false,
    /** The page the last mark was made on, or 0. */
    val marked: Int = 0,
) {
    val finished get() = step >= DEMO_TOUR_END

    /**
     * Every action the screen sends. The tour's own actions are answered here; anything else is the
     * reader's, and runs on the tour's own [state] through the plain reducer. No host dispatch is
     * ever called, and no host state is ever touched.
     */
    fun dispatch(action: String): DemoTour = when (action) {
        "tour:close" -> copy(closed = true)
        "tour:addbook" -> copy(closed = true, addBook = true)
        "tour:next" -> advance()
        "tour:show" -> copy(showNonce = showNonce + 1)
        // The real pen layer wants a live book's page behind it, so the tour's own sheet of glass
        // keeps the stroke and only the fact that the reader wrote is kept here. Nothing is added to
        // the page's ink, where it would hide the words the next steps speak of.
        "tour:ink" -> if (step == 3 && !inked) {
            copy(inked = true, done = step)
        } else this
        else -> {
            val next = state.reduce(action)
            val marked = markedOn(next)
            if (!finished && demoTourStepDone(step, next)) copy(state = next, done = step, marked = marked)
            else copy(state = next, marked = marked)
        }
    }

    /** The card moves on: the step is over, the next one starts still. */
    fun advance(): DemoTour = if (finished) {
        this
    } else {
        val next = step + 1
        // Each step starts on a clean page: the menu that belonged to the last one folds away, and
        // so does the selection bar and the notebook before listening. What the reader made — the
        // larger type, the mark, their writing — stays.
        val cleared = when (next) {
            2 -> state.update("r.menu" to false, "r.panel" to null)
            3 -> state.update("r.sel" to null)
            4 -> state.update("r.menu" to false, "r.panel" to null, "r.sel" to null)
            // The listening step is shown as soon as it opens: its page is read, silently, with
            // the sentence being read marked, so its card speaks of what is on the screen.
            5 -> demoTourShow(5).fold(state.update("r.split" to null)) { s, group -> group.fold(s) { t, a -> t.reduce(a) } }
            else -> state
        }
        copy(state = cleared, step = next, done = -1, inked = false)
    }

    /** Plays a step's still states. What the tour does itself never counts as done by hand. */
    fun show(groups: List<List<String>>): DemoTour =
        groups.fold(this) { tour, group ->
            val next = group.fold(tour.state) { s, a -> s.reduce(a) }
            tour.copy(state = next, marked = tour.markedOn(next))
        }

    /** The page the mark in [next] lies on: this one when it has just been made. */
    private fun markedOn(next: UiState): Int = when (next.s("r.hl")) {
        "" -> 0
        state.s("r.hl") -> marked
        else -> state.i("r.page")
    }
}

/** Whether the reader has done what [step] asks, looking only at the tour's own state. */
fun demoTourStepDone(step: Int, state: UiState): Boolean = when (step) {
    0 -> state.i("r.page") != 1
    1 -> state.i("r.f.size") != state.i("tour.size")
    2 -> state.s("r.hl").isNotEmpty()
    // The tour's stroke stays in its own overlay, so writing is answered by `tour:ink` instead.
    3 -> false
    4 -> state.s("r.split") == "text"
    5 -> state.b("r.tts")
    else -> true
}

/**
 * The still states "Show me" plays, in the order it shows them. A group changes together; the next
 * group comes a moment later, so the eye can follow one thing at a time.
 */
fun demoTourShow(step: Int): List<List<String>> = when (step) {
    0 -> listOf(listOf("turn:1"))
    1 -> listOf(
        listOf("set:r.menu:true"),
        listOf("panel:look"),
        listOf("step:r.f.size:2:12:36"),
    )
    2 -> listOf(
        listOf("set:r.menu:false"),
        listOf("sel:bar"),
        listOf("hl:fill"),
    )
    3 -> listOf(
        listOf("set:r.menu:false"),
        listOf("set:r.sel:null"),
        // The tour's own pen line is drawn by the screen, in the same sheet of glass the reader
        // writes on; the reader's ink must never be added to the page and cover its words.
    )
    4 -> listOf(
        listOf("set:r.menu:false"),
        listOf("set:r.split:text"),
    )
    5 -> listOf(
        listOf("set:r.menu:false"),
        listOf("set:r.split:null"),
        // The sentences being read are on the second page, whichever page the reader left open.
        listOf("jump:2"),
        listOf("set:r.tts:true"),
    )
    else -> emptyList()
}
