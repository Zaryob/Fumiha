package io.github.zaryob.fumiha.ios

import kotlinx.coroutines.Job
import io.github.zaryob.fumiha.notebook.QuotePlace
import io.github.zaryob.fumiha.state.quoteJustAdded
import io.github.zaryob.fumiha.state.quoteAddedFields
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.reader.pageGround
import io.github.zaryob.fumiha.reader.pagePaper
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.bottomRule
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import io.github.zaryob.fumiha.data.StudyNoteEntry
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.SpokenNames
import io.github.zaryob.fumiha.engine.TurkishWordAutomaton
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import io.github.zaryob.fumiha.engine.loadTurkishWordAutomaton
import io.github.zaryob.fumiha.engine.looksLikeTurkishOcrPage
import io.github.zaryob.fumiha.engine.normalizePaperTemplateId
import io.github.zaryob.fumiha.engine.restoreTurkishOcrText
import io.github.zaryob.fumiha.state.CUSTOM_THEME_COUNT
import io.github.zaryob.fumiha.state.CatalogNoteKind
import io.github.zaryob.fumiha.state.CatalogNoteResult
import io.github.zaryob.fumiha.state.CatalogReadingStats
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.DemoShelf
import io.github.zaryob.fumiha.state.DictionarySource
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.parseStrokePoints
import io.github.zaryob.fumiha.state.PageBox
import io.github.zaryob.fumiha.state.PdfTextLayout
import io.github.zaryob.fumiha.state.PdfTextLine
import io.github.zaryob.fumiha.state.PdfTextWord
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.StudyEntryView
import io.github.zaryob.fumiha.state.NOTE_KEPT
import io.github.zaryob.fumiha.state.NOTE_KEPT_ALONE
import io.github.zaryob.fumiha.state.QUOTE_OF_NOTE
import io.github.zaryob.fumiha.state.QUOTE_TOO
import io.github.zaryob.fumiha.state.visibleSelectedQuotes
import io.github.zaryob.fumiha.state.withoutQuotes
import io.github.zaryob.fumiha.state.quoteGoesWith
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.backLeavesBook
import io.github.zaryob.fumiha.state.changesScreen
import io.github.zaryob.fumiha.state.closesSheet
import io.github.zaryob.fumiha.state.closesOnly
import io.github.zaryob.fumiha.state.draftsLeftBy
import io.github.zaryob.fumiha.state.draftsPutAway
import io.github.zaryob.fumiha.state.noteLeftBy
import io.github.zaryob.fumiha.state.storedDrafts
import io.github.zaryob.fumiha.state.withStoredDrafts
import io.github.zaryob.fumiha.state.toldAfter
import io.github.zaryob.fumiha.state.unkeptNote
import io.github.zaryob.fumiha.state.writingNote
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.BackLayer
import io.github.zaryob.fumiha.state.EdgeSwipe
import io.github.zaryob.fumiha.state.backLayer
import io.github.zaryob.fumiha.state.edgeSwipe
import io.github.zaryob.fumiha.state.epubInkLayout
import io.github.zaryob.fumiha.state.epubInkSheet
import io.github.zaryob.fumiha.state.INK_ANCHOR
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.CARRIED_INK_SHEET_SHOWN
import io.github.zaryob.fumiha.state.inkAnchorFields
import io.github.zaryob.fumiha.state.inkId
import io.github.zaryob.fumiha.state.nameNewInk
import io.github.zaryob.fumiha.state.inkJoinedSheet
import io.github.zaryob.fumiha.state.inkPath
import io.github.zaryob.fumiha.state.inkSheetPage
import io.github.zaryob.fumiha.state.joinInkSheets
import io.github.zaryob.fumiha.state.splitInkSheets
import io.github.zaryob.fumiha.state.decodeStudyInk
import io.github.zaryob.fumiha.state.encodeStudyInk
import io.github.zaryob.fumiha.state.initialCatalogState
import io.github.zaryob.fumiha.state.inkFields
import io.github.zaryob.fumiha.state.orderPdfText
import io.github.zaryob.fumiha.state.readerPenPresetKeys
import io.github.zaryob.fumiha.state.snapMarkToPdfTextLines
import io.github.zaryob.fumiha.state.shownPage
import io.github.zaryob.fumiha.state.whileFinished
import io.github.zaryob.fumiha.state.withBookFinished
import io.github.zaryob.fumiha.library.BookOpening
import io.github.zaryob.fumiha.library.CalibreDialogState
import io.github.zaryob.fumiha.library.CatalogCovers
import io.github.zaryob.fumiha.library.LocalCatalogCovers
import io.github.zaryob.fumiha.library.LocalProfilePhoto
import io.github.zaryob.fumiha.library.ProfilePhotoLoader
import io.github.zaryob.fumiha.library.PrototypeLibrary
import io.github.zaryob.fumiha.library.SharedCalibreCatalogDialog
import io.github.zaryob.fumiha.ink.PENCIL_ACTION_SHOW_COLOR_PALETTE
import io.github.zaryob.fumiha.ink.PENCIL_ACTION_SHOW_CONTEXTUAL_PALETTE
import io.github.zaryob.fumiha.ink.PENCIL_ACTION_SHOW_INK_ATTRIBUTES
import io.github.zaryob.fumiha.ink.PENCIL_ACTION_SWITCH_ERASER
import io.github.zaryob.fumiha.ink.PENCIL_ACTION_SWITCH_PREVIOUS
import io.github.zaryob.fumiha.ink.pencilToolForAction
import io.github.zaryob.fumiha.reader.CustomPaperTemplate
import io.github.zaryob.fumiha.reader.DeviceVoice
import io.github.zaryob.fumiha.reader.DeviceVoicesPage
import io.github.zaryob.fumiha.reader.ExportedFileNotice
import io.github.zaryob.fumiha.reader.LocalMarkSnapper
import io.github.zaryob.fumiha.reader.NotebookHost
import io.github.zaryob.fumiha.reader.NotebookPreview
import io.github.zaryob.fumiha.reader.PDF_NOTEBOOK_MAX_PAGES
import io.github.zaryob.fumiha.reader.PageBrowserHead
import io.github.zaryob.fumiha.reader.pageBrowserPageName
import io.github.zaryob.fumiha.reader.PdfFigureBox
import io.github.zaryob.fumiha.reader.PdfOcrRun
import io.github.zaryob.fumiha.reader.putPenAway
import io.github.zaryob.fumiha.reader.PdfOcrSnapshot
import io.github.zaryob.fumiha.reader.PdfOcrView
import io.github.zaryob.fumiha.reader.PdfTextDialog
import io.github.zaryob.fumiha.reader.PendingPdfTemplate
import io.github.zaryob.fumiha.reader.LocalPencilHover
import io.github.zaryob.fumiha.reader.PencilHoverState
import io.github.zaryob.fumiha.reader.PencilInteractionHost
import io.github.zaryob.fumiha.reader.PrototypeReader
import io.github.zaryob.fumiha.reader.ReflowedText
import io.github.zaryob.fumiha.reader.ScrapItem
import io.github.zaryob.fumiha.reader.ScrapPage
import io.github.zaryob.fumiha.reader.ScrapbookController
import io.github.zaryob.fumiha.reader.ScrapbookDragHandle
import io.github.zaryob.fumiha.reader.ScrapbookPane
import io.github.zaryob.fumiha.reader.SharedBookMap
import io.github.zaryob.fumiha.reader.SharedBookMapEntry
import io.github.zaryob.fumiha.reader.SharedBookMapSnapshot
import io.github.zaryob.fumiha.reader.SharedOwnNamesSection
import io.github.zaryob.fumiha.reader.SharedReaderToolDialog
import io.github.zaryob.fumiha.reader.appendEntryToPages
import io.github.zaryob.fumiha.reader.decodeScrapPage
import io.github.zaryob.fumiha.reader.decodeScrapPages
import io.github.zaryob.fumiha.notebook.pagesFromEntries
import io.github.zaryob.fumiha.reader.writeNotebookPdf
import io.github.zaryob.fumiha.core.ui.logWarning
import io.github.zaryob.fumiha.reader.encode
import io.github.zaryob.fumiha.reader.notebookPreview
import io.github.zaryob.fumiha.reader.toStudyExportViews
import io.github.zaryob.fumiha.core.ui.FoldBounds
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalCustomTemplateImageBitmap
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import androidx.compose.foundation.layout.imePadding
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PrototypeTheme
import io.github.zaryob.fumiha.reader.DemoTourScreen
import io.github.zaryob.fumiha.core.ui.ProvideWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.core.ui.foldLineOf
import io.github.zaryob.fumiha.core.ui.foldPosture
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.posix.memcpy

data class IosPdfTextBox(val left: Float, val top: Float, val right: Float, val bottom: Float)
data class IosPdfTextLineSnapshot(val bounds: IosPdfTextBox, val words: List<IosPdfTextBox>, val text: String = "")
data class IosPdfTextLayoutSnapshot(val pageWidth: Float, val pageHeight: Float, val lines: List<IosPdfTextLineSnapshot>)
data class IosPdfTextLineInput(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isFigure: Boolean,
)

interface FumihaIosPlatform {
    fun handleAction(action: String, state: UiState): Boolean
    fun createReaderPageView(bookId: Int, page: Int): UIView
    fun updateReaderPageView(view: UIView, state: UiState)
    /** Calls [done] once, when the page in [view] is drawn in the size the view has now. */
    fun whenPageStands(view: UIView, done: () -> Unit)
    /** Calls [done] once the page the book was just turned to is drawn on [view]. */
    fun readerPageDrawn(view: UIView, done: () -> Unit)
    fun createComparisonPageView(): UIView
    fun updateComparisonPageView(view: UIView, bookId: Int, page: Int, background: String)
    fun loadCoverBytes(bookId: Int): ByteArray?
    fun loadProfilePhotoBytes(name: String): ByteArray?
    fun loadPageThumbnailBytes(bookId: Int, page: Int): ByteArray?
    fun currentPdfTextLayout(bookId: Int, page: Int): IosPdfTextLayoutSnapshot?
    fun loadPdfFigureBytes(page: Int, left: Float, top: Float, right: Float, bottom: Float): ByteArray?
    /** Takes the tour's [sample] book, whose file lies at [path], into the library with what is written in it. */
    fun keepSampleBook(path: String, sample: io.github.zaryob.fumiha.data.SampleBook)
    /** What is marked in the sample book [bookId] and quoted from it. */
    fun sampleShelf(bookId: Int): io.github.zaryob.fumiha.data.SampleShelf?
    /** A flowing page for the tour's sample book, apart from the open book and its store. */
    fun createTourPageView(): UIView
    /**
     * Sets [html], one chapter of the tour's book, with the reading settings in [state], and marks
     * on it the [selected], [marked] and [spoken] sentences; an empty one marks nothing.
     */
    fun updateTourPageView(
        view: UIView,
        state: UiState,
        key: String,
        html: String,
        selected: String,
        marked: String,
        markStyle: String,
        spoken: String,
    )
}

/**
 * The tour's page, set by the same flowing page a book is read in. The page takes no touch of its
 * own: the tour answers every tap, hold and swipe on it, so none can reach the open book.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TourBookPage(page: io.github.zaryob.fumiha.reader.TourPage, platform: FumihaIosPlatform, modifier: Modifier) {
    val html = remember(page.key, page.chapter, page.paragraphs, page.language) {
        fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        "<!doctype html><html lang=\"${escape(page.language)}\"><head><meta charset=\"utf-8\"></head><body>" +
            "<h2>${escape(page.chapter)}</h2>" +
            page.paragraphs.joinToString("\n") { "<p>${escape(it)}</p>" } +
            "</body></html>"
    }
    val hold = remember { PageHold() }
    UIKitView(
        factory = { platform.createTourPageView() },
        onRelease = hold::letGo,
        update = { view ->
            hold.placed(view)
            platform.updateTourPageView(
                view = view,
                state = page.state,
                key = page.key + ":" + page.language,
                html = html,
                selected = page.selected.orEmpty(),
                marked = page.marked.orEmpty(),
                markStyle = page.markStyle,
                spoken = page.spoken.orEmpty(),
            )
        },
        modifier = modifier,
        properties = androidx.compose.ui.viewinterop.UIKitInteropProperties(interactionMode = null),
    )
}

data class IosStudyPageSnapshot(val page: Int, val payload: String)

data class IosStudyNotebookPagesSnapshot(val notebookId: String, val pages: List<IosStudyPageSnapshot>)

data class IosCustomTemplateSnapshot(val id: String, val name: String, val createdAt: Long, val forPage: Boolean)

data class IosScrapHighlightSnapshot(
    val id: String,
    val text: String,
    val bookKey: String,
    val bookTitle: String,
    val page: Int,
    val location: String,
    val pageLabel: String,
) {
    internal fun toScrapItem(): ScrapItem = ScrapItem(
        id = id,
        kind = "quote",
        x = 0f,
        y = 0f,
        w = if (text.length > 330) 880f else 460f,
        text = text,
        bookKey = bookKey,
        bookTitle = bookTitle,
        page = page,
        location = location,
        pageLabel = pageLabel,
    )
}

data class IosPdfPagePaperSnapshot(val templateId: String, val sideways: Boolean)

interface IosPdfImportObserver {
    fun onProgress(done: Int, total: Int)
    fun onComplete(pages: List<IosPdfPagePaperSnapshot>?)
}

interface FumihaIosNotebookBackend {
    fun loadStudyPages(notebookId: String): List<IosStudyPageSnapshot>
    fun loadAllStudyPages(): List<IosStudyNotebookPagesSnapshot>
    fun loadLegacyStudyEntries(notebookId: String): List<IosStudyEntrySnapshot>
    /** Throws when the store refused the write, so a failed save is never mistaken for a saved one. */
    @Throws(Throwable::class)
    fun saveStudyPages(notebookId: String, pages: List<IosStudyPageSnapshot>)
    fun loadNotebookPagePosition(notebookId: String): Int
    fun saveNotebookPagePosition(notebookId: String, page: Int)
    fun createNotebook(
        title: String,
        paperTemplate: String,
        cloth: String,
        firstPages: List<String>,
        landscape: Boolean,
    ): String
    fun loadRecentTemplates(): List<String>
    fun saveRecentTemplates(templates: List<String>)
    fun listCustomTemplates(): List<IosCustomTemplateSnapshot>
    fun deleteCustomTemplate(id: String)
    fun loadCustomTemplateBytes(id: String, thumbnail: Boolean): ByteArray?
    fun requestCustomTemplateImport()
    fun renderPdfTemplateThumbBytes(handle: String, pageIndex: Int): ByteArray?
    fun importPdfTemplatePage(handle: String, displayName: String, pageIndex: Int): String?
    fun importPdfPagesAsync(handle: String, displayName: String, observer: IosPdfImportObserver)
    fun currentBookHighlights(): List<IosScrapHighlightSnapshot>
    fun allLibraryHighlights(): List<IosScrapHighlightSnapshot>
    fun onScrapQuotePlaced(notebookId: String, pageIndex: Int, itemId: String)
    fun openScrapSource(bookKey: String, bookTitle: String, page: Int, location: String)
}

class FumihaIosController(internal val platform: FumihaIosPlatform) {
    var state: UiState by mutableStateOf(initialIosState())

    /** The reader this one stands beside as a second book; null for the reader the window opens with. */
    private var leader: FumihaIosController? = null

    /**
     * A second book open beside this one: a whole reader of its own, so the book keeps its place,
     * its marks, its look and its handwriting exactly as it does when read alone.
     */
    var beside: FumihaIosController? by mutableStateOf(null)
        private set

    /** Of the two books side by side, the second was touched last: the menu and the tools are its. */
    var besideFront: Boolean by mutableStateOf(false)
        private set

    /** The reader whose book was touched last. */
    val front: FumihaIosController get() = beside?.takeIf { besideFront } ?: this

    /** The reader whose page was written on last, where undoing starts. */
    private var lastWritten: FumihaIosController? = null

    /** Where this reader's page stands in the window, for the tools that open over a selection on it. */
    internal var pageOrigin by mutableStateOf(Offset.Zero)

    /** This reader's page as a sheet of paper, while a turned page curls; see PagePull. */
    internal var pageCurl: io.github.zaryob.fumiha.core.ui.PageCurl? = null

    /** Stands [reader] beside this one as a second book, or takes the second book away with null. */
    fun attachBeside(reader: FumihaIosController?) {
        beside?.leader = null
        reader?.leader = this
        if (reader != null) {
            // The library is one: the second reader lists the books by the same numbers.
            reader.state = reader.state.withCatalog(state.books, state.catalog ?: reader.state.catalog ?: return)
                .update("r.landscape" to state.b("r.landscape"), "r.pen" to state.value("r.pen"))
        }
        beside = reader
        besideFront = false
        lastWritten = null
    }

    /** Whether this reader stands beside another as its second book. */
    fun standsBeside(): Boolean = leader != null

    private fun touched(reader: FumihaIosController) {
        val second = beside ?: return
        val onSecond = reader === second
        if (onSecond == besideFront) return
        // One menu on screen: the book left behind closes its own.
        front.let { if (it.state.b("r.menu")) it.state = it.state.update("r.menu" to false, "r.panel" to null, "r.more" to null) }
        besideFront = onSecond
    }

    /**
     * The reader's hand is on this reader's page, as the page itself saw it: words picked or a mark
     * touched in a flowing page reach the state without an action, and the tools are the front book's.
     */
    fun takeFront() = (leader ?: this).touched(this)

    private fun takeShared(from: FumihaIosController) {
        val pen = from.state.value("r.pen")
        if (state.value("r.pen") != pen) state = state.update("r.pen" to pen)
    }

    private fun canStepInk(step: String): Boolean =
        state.b("r.inkHistory.${inkPath(state.i("r.book"), state.inkSheet())}.$step")

    /** The state the screen is drawn from: the book touched last, with the two pages' layout over it. */
    fun frontState(): UiState {
        val second = beside ?: return state
        val title = state.books.firstOrNull { it.id == state.i("r.book") }?.t.orEmpty()
        val shown = if (besideFront) {
            io.github.zaryob.fumiha.reader.besideFrontView(second.state, state, title, "${state.i("r.page")} / ${state.document.pages}")
        } else state.update(
            // The book beside is named as it is now: another may have been opened in its place.
            "r.compare.title" to (second.state.books.firstOrNull { it.id == second.state.i("r.book") }?.t ?: state.s("r.compare.title")),
            "r.compare.place" to "${second.state.i("r.page")} / ${second.state.document.pages}",
        )
        val other = if (besideFront) this else second
        return shown.update("r.compare.undo" to other.canStepInk("undo"), "r.compare.redo" to other.canStepInk("redo"))
    }

    /**
     * Puts [action] to [reader], one of two books side by side. What stands beside what, and how
     * the two pages are laid, is the first reader's to keep, whichever book the menu is open on.
     */
    private fun route(reader: FumihaIosController, action: String) {
        val second = beside
        if (second == null) {
            perform(action)
            return
        }
        val command = action.substringBefore(':')
        if (io.github.zaryob.fumiha.reader.isBesideFrameAction(action)) {
            if (reader === second && io.github.zaryob.fumiha.reader.besideFrameActionEnds(action)) {
                // The book the menu is open on stays; the other one makes way for what was chosen.
                perform("besidePromote:" + if (action == "compare:close" || action == "set:r.split:null") "" else action)
            } else perform(action)
            return
        }
        if (reader === this && command == "tabclose" && action.substringAfter(':').toIntOrNull() == state.i("r.book")) {
            // This book is closed; the one beside it stays, alone.
            perform("besidePromote:$action")
            return
        }
        val target = if (command == "undo" || command == "redo") {
            // Undoing starts on the page written last and goes on to the other when that one has no step left.
            val written = lastWritten?.takeIf { it === this || it === second } ?: reader
            val unwritten = if (written === second) this else second
            if (!written.canStepInk(command) && unwritten.canStepInk(command)) unwritten else written
        } else reader
        if (command in INK_WRITES) lastWritten = reader
        if (command != "undo" && command != "redo") touched(reader)
        val inReader = target.state.s("screen") == "reader"
        // One voice at a time: the host silences the other book before this one starts to be read aloud.
        target.perform(action)
        if (target === second && inReader && beside === second && second.state.s("screen") != "reader") {
            // The book beside was closed or left: it goes, and leaving the reader takes this one too.
            perform("compare:close")
            if (command != "tabclose" && command != "back") perform(action)
        }
    }

    /** The book and what its columns were before it was laid in two, to go back to when the second closes. */
    private var columnsBeforeSpread: Pair<Int, String>? = null

    /** Two pages of this book stand side by side and turn together. */
    private fun pagesLinked(): Boolean =
        state.s("r.split") == "doc" && state.b("r.compare.linked") && !state.b("r.compare.reader") &&
            state.i("r.compare.book") == state.i("r.book") && state.i("r.compare.total") > 0
    var coverRevision: Long by mutableLongStateOf(0L)
    /**
     * Whether the notebook's More menu offers a window of its own. Set by the iOS host from the
     * device and the system, so a phone never shows an entry that could not work; Android leaves it
     * false and is unchanged.
     */
    var canOpenNotebookWindow: Boolean by mutableStateOf(false)
    /**
     * The notebook a window of its own shows. Empty in the main window and in a notebook window
     * that still asks which notebook to open; the window's Swift session is its owner meanwhile.
     */
    internal var notebookWindowId: String by mutableStateOf("")

    /** Whether the sync question is put in this run; the host tells it what it can offer before the first frame. */
    val syncOfferGate = io.github.zaryob.fumiha.library.SyncOfferGate()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notebookBackend: FumihaIosNotebookBackend? = null
    internal val notebookHost = IosNotebookHost(scope, this) { notebookBackend }

    internal var handles by mutableStateOf<PdfHandles?>(null)
    /// How far down the page a flowing selection reaches, in points, so the tools can stay off
    /// the page's own end handle. Null when nothing is selected.
    /// Set by the iOS bridge from the page's own selection message.
    var flowSelectionBottom by mutableStateOf<Float?>(null)
    /// How far down it begins.
    var flowSelectionTop by mutableStateOf<Float?>(null)
    /// The finger is still picking words: the tools about them would lie over the line it is on.
    var selectionDragging by mutableStateOf(false)

    // The hinge the host last reported. Every device without a division or occlusion region has none.
    private var windowFold by mutableStateOf<FoldLine?>(null)
    private var windowPosture by mutableStateOf(WindowPosture.Flat)

    /**
     * Reports the reserved regions of the hosting view, which the Swift host reads whenever the
     * view lays out. [orientation] is "vertical" for a fold running top to bottom and "horizontal"
     * for one running left to right; [startDp] and [endDp] are the region's edges in dp. A null
     * orientation means the window has no hinge and leaves the layout flat.
     */
    fun reportReservedRegion(
        orientation: String?,
        startDp: Float,
        endDp: Float,
        separatesWindow: Boolean,
        occludes: Boolean,
        halfOpened: Boolean,
    ) {
        if (orientation == null) {
            windowFold = null
            windowPosture = WindowPosture.Flat
            return
        }
        val foldOrientation =
            if (orientation == "vertical") FoldOrientation.Vertical else FoldOrientation.Horizontal
        windowFold = foldLineOf(
            orientation = foldOrientation,
            bounds = FoldBounds(startDp = startDp, endDp = endDp),
            separatesWindow = separatesWindow,
            occludes = occludes,
        )
        windowPosture = foldPosture(halfOpened = halfOpened, orientation = foldOrientation)
    }

    fun attachNotebookBackend(backend: FumihaIosNotebookBackend) {
        notebookBackend = backend
        notebookHost.recentTemplates = backend.loadRecentTemplates()
        refreshCustomTemplates()
        refreshNotebookPreviews()
    }

    fun openScrapbook(notebookId: String, reload: Boolean = false) {
        // One notebook is never open on both pages, so two readers never write the same pages: the
        // page beside gives way, its last strokes stored first.
        notebookBeside?.takeIf { io.github.zaryob.fumiha.reader.heldByOtherReader(notebookId, it.notebookHost.scrapbook.notebookId) }
            ?.let { closeNotebookBeside() }
        notebookHost.scrapbook.open(notebookId, reload = reload)
        // Pages brought in from outside, by a sync or a restored copy, are read again on the page beside too.
        if (reload) notebookBeside?.notebookHost?.scrapbook?.let { second ->
            if (second.notebookId.isNotEmpty()) second.open(second.notebookId, reload = true)
        }
    }

    fun closeScrapbook() {
        notebookHost.scrapbook.close()
    }

    /** The whole notebook's paper, asked on this reader's notebook: on the second of two side by side, for that one. */
    internal fun dispatchNotebookTemplate(template: String) {
        val first = pairLeader
        if (first != null) first.dispatchToNotebook(second = true, "noteTemplate:$template") else dispatch("noteTemplate:$template")
    }

    fun forgetScrapbook(notebookId: String) {
        notebookBeside?.takeIf { it.notebookHost.scrapbook.notebookId == notebookId }?.let { second ->
            // A notebook deleted for good takes nothing with it: what the page beside held is dropped.
            second.notebookHost.scrapbook.forget(notebookId)
            closeNotebookBeside()
        }
        notebookHost.scrapbook.forget(notebookId)
    }

    fun flushScrapbook() {
        notebookHost.scrapbook.finishEditing()
        notebookHost.scrapbook.flush()
        notebookBeside?.notebookHost?.scrapbook?.let { second ->
            second.finishEditing()
            second.flush()
        }
    }

    /**
     * The reader of the second notebook, while two notebooks stand side by side on the notebook's
     * own screen. It holds that notebook and nothing else: each of the two saves to its own
     * notebook only.
     */
    var notebookBeside: FumihaIosController? by mutableStateOf(null)
        private set

    /** Of the two notebooks side by side, the second was touched last: the menu and the pen bar are its. */
    var notebookBesideFront: Boolean by mutableStateOf(false)
        private set

    /** The reader this one stands beside as a second notebook. */
    private var pairLeader: FumihaIosController? = null

    /** Set while the host does something the second notebook asked for, so this window keeps its own. */
    private var pairAsking = false

    /** The state the host is to act on: the second notebook's while it does something that one asked for. */
    fun stateForHost(): UiState = if (pairAsking && notebookBeside != null) notebookPairState() else state

    /** Whether two notebooks stand side by side in this window. */
    fun notebookPairOpen(): Boolean = notebookBeside != null

    /**
     * The notebook this window is to show after its list was read again with [preferred] named. What
     * the second of two notebooks asked for (a new name, a new paper, a new notebook) changes that
     * notebook and leaves this window's own where it is.
     */
    fun notebookAfterRefresh(preferred: String?): String? = if (notebookBeside != null && pairAsking) null else preferred

    /** The notebook of the first or the [second] page was touched: the menu and the pen bar are its now. */
    fun notebookTouched(second: Boolean) {
        if (notebookBeside != null) notebookBesideFront = second
    }

    private fun pairNotebookId(): String = notebookHost.scrapbook.notebookId.ifEmpty { state.s("notes.active") }

    /** The state the first notebook's page is drawn from, naming the notebook that stands beside it now. */
    fun notebookFirstState(): UiState {
        val beside = notebookBeside?.pairNotebookId() ?: return state
        return if (beside == state.s("notes.pair")) state else state.update("notes.pair" to beside)
    }

    /**
     * The state the second notebook's page and menu are drawn from: this window's own, with the
     * second notebook as the one that is open. So the list of notebooks, the pen in hand and the
     * settings are one for both.
     */
    fun notebookPairState(): UiState {
        val second = notebookBeside ?: return state
        val id = second.pairNotebookId()
        return state.update(
            "notes.active" to id,
            "notes.template" to (state.studyNotebooks().firstOrNull { it.id == id }?.template ?: "dot"),
            "notes.pair" to pairNotebookId(), "notes.elsewhere" to false, "notes.browse" to false,
            "r.scrapToast" to second.state.value("r.scrapToast"),
        )
    }

    /**
     * Opens the notebook [id] beside the one on screen, in a reader of its own. The notebook that
     * is open already is never opened again beside itself, nor one a window of its own holds.
     */
    private fun openNotebookBeside(id: String) {
        val own = pairNotebookId()
        if (leader != null || pairLeader != null || notebookWindowId.isNotEmpty()) return
        if (state.s("screen") != "notes" || state.b("notes.browse") || state.b("notes.elsewhere")) return
        if (!io.github.zaryob.fumiha.reader.notebookPairAllowed(id, own, state.studyNotebooks().map { it.id })) return
        if (platform.handleAction("notebookTaken:$id", state)) return
        if (notebookBeside?.notebookHost?.scrapbook?.notebookId == id) return
        closeNotebookBeside()
        notebookHost.scrapbook.finishEditing()
        val reader = FumihaIosController(platform)
        reader.pairLeader = this
        reader.notebookBackend = notebookBackend
        reader.notebookHost.recentTemplates = notebookHost.recentTemplates
        reader.state = state.update("notes.active" to id, "notes.pair" to null, "notes.browse" to false)
        notebookBeside = reader
        notebookBesideFront = false
        state = state.update("notes.pair" to id).reduce("noteOpened:$id")
        reader.notebookHost.scrapbook.open(id)
    }

    /**
     * Closes the second notebook. What was written in it is stored before this returns: here a
     * save runs to its end where it is asked for, so whoever opens that notebook next reads it whole.
     */
    fun closeNotebookBeside() {
        val second = notebookBeside ?: return
        val book = second.notebookHost.scrapbook
        book.pending = null
        book.cancelDrag()
        book.finishEditing()
        book.flush()
        second.pairLeader = null
        notebookBeside = null
        notebookBesideFront = false
        // Its reader goes once nothing of its is left to store.
        scope.launch {
            try {
                book.awaitWrites()
            } catch (_: IllegalStateException) {
                // The write failure is already reported.
            }
            second.scope.cancel()
        }
        if (state.value("notes.pair") != null) state = state.update("notes.pair" to null)
        notebookHost.refreshNotebookPreviews()
    }

    /** The second notebook stays, alone, in this reader's place; [then] is done once it is open here. */
    private fun keepNotebookBeside(then: String?) {
        val second = notebookBeside ?: return
        val id = second.pairNotebookId()
        closeNotebookBeside()
        if (id.isEmpty()) return
        flushScrapbook()
        perform("noteSelect:$id")
        if (then != null && pairNotebookId() == id) perform(then)
    }

    /**
     * Puts [action] to the first or the [second] of two notebooks side by side. What is a
     * notebook's own is done to that notebook; the pen in hand, the settings and how the pages are
     * laid are this window's, whichever notebook the menu is open on.
     */
    fun dispatchToNotebook(second: Boolean, action: String) {
        val beside = notebookBeside
        if (beside == null) {
            dispatch(action)
            return
        }
        when (io.github.zaryob.fumiha.reader.notebookPairRoute(action, second, pairNotebookId(), beside.pairNotebookId())) {
            io.github.zaryob.fumiha.reader.NotebookPairRoute.Own -> if (second) performOnSecond(beside, action) else dispatch(action)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.First -> dispatch(action)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.EndThenFirst -> {
                closeNotebookBeside()
                dispatch(action)
            }
            io.github.zaryob.fumiha.reader.NotebookPairRoute.KeepThenFirst -> keepNotebookBeside(action)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.Close -> if (second) closeNotebookBeside() else keepNotebookBeside(null)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.CloseOther -> if (second) keepNotebookBeside(null) else closeNotebookBeside()
        }
    }

    /** Something only the second notebook can answer: done to its own pages, or by the host for it. */
    private fun performOnSecond(second: FumihaIosController, action: String) {
        val book = second.notebookHost.scrapbook
        when (action.substringBefore(':')) {
            "scrapUndo" -> {
                book.finishEditing()
                book.undo()
            }
            "scrapRedo" -> {
                book.finishEditing()
                book.redo()
            }
            "scrapClearInk" -> book.edit { it.copy(strokes = emptyList()) }
            "noteNewPage" -> {
                book.addPage()
                book.flush()
            }
            "noteSelect", "noteOpen" -> {
                val id = action.substringAfter(':', "")
                // A notebook a window of its own holds is not opened a second time here.
                if (id.isEmpty() || state.studyNotebooks().none { it.id == id } || platform.handleAction("notebookTaken:$id", state)) return
                second.state = second.state.update("notes.active" to id)
                state = state.reduce("noteOpened:$id")
                book.open(id)
            }
            // Its name, its paper, a file written out of it: the host does it for the second notebook.
            else -> askForSecond { platform.handleAction(action, stateForHost()) }
        }
    }

    /** Runs [ask], something the second notebook asked the host for, so this window's own notebook stays as it is. */
    internal fun <T> askForSecond(ask: () -> T): T {
        val first = pairLeader ?: this
        val before = first.pairAsking
        first.pairAsking = true
        try {
            return ask()
        } finally {
            first.pairAsking = before
        }
    }

    /** Whether this reader holds the second of two notebooks side by side. */
    internal fun isPairSecond(): Boolean = pairLeader != null

    /** Two notebooks stand side by side only on the notebook's own screen: leaving it ends the pair. */
    private fun endPairWhenLeft() {
        val second = notebookBeside ?: return
        val gone = state.studyNotebooks().none { it.id == second.pairNotebookId() }
        if (gone || state.s("screen") != "notes" || state.b("notes.browse") || state.b("notes.elsewhere")) closeNotebookBeside()
    }

    fun refreshNotebookPreviews() {
        notebookHost.refreshNotebookPreviews()
    }

    fun refreshCustomTemplates() {
        notebookHost.refreshCustomTemplates()
    }

    fun stageScrapQuote(
        id: String,
        text: String,
        bookKey: String,
        bookTitle: String,
        page: Int,
        location: String,
        pageLabel: String,
    ) {
        notebookHost.stageScrapQuote(scrapQuote(id, text, bookKey, bookTitle, page, location, pageLabel) ?: return)
        notebookHost.scrapbook.mode = "select"
    }

    private fun scrapQuote(
        id: String, text: String, bookKey: String, bookTitle: String, page: Int, location: String, pageLabel: String,
    ): ScrapItem? {
        val clean = text.trim().take(1_200)
        if (clean.isEmpty()) return null
        return ScrapItem(
            id = id,
            kind = "quote",
            x = 0f,
            y = 0f,
            w = if (clean.length > 330) 880f else 460f,
            text = clean,
            bookKey = bookKey,
            bookTitle = bookTitle,
            page = page.coerceAtLeast(1),
            location = location,
            pageLabel = pageLabel,
        )
    }

    /** One quote at a time is taken to a notebook: what is asked next waits for it. */
    private var quoteWrite: Job? = null

    /** What [failed] says stands in for the error's own message. */
    private fun writeQuote(failed: (() -> Unit)? = null, work: suspend (ScrapbookController) -> Unit) {
        val before = quoteWrite
        // The first of two readers side by side has the one open copy of a notebook.
        val pages = (leader ?: this).notebookHost.scrapbook
        quoteWrite = scope.launch {
            before?.join()
            try {
                work(pages)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (failed != null) failed() else state = setMessageInState(state, error.message ?: "Defter kaydedilemedi.")
            }
        }
    }

    /**
     * Puts a quote at the end of [notebookId] and says so on the book's page, once it is stored.
     * [ofNote] is the mark whose note was kept with it, or empty: where the quote finds no place, the
     * page then says that the note was kept without it.
     */
    fun addQuote(
        notebookId: String, id: String, text: String, bookKey: String, bookTitle: String, page: Int, location: String, pageLabel: String,
        ofNote: String,
    ) {
        val quote = scrapQuote(id, text, bookKey, bookTitle, page, location, pageLabel) ?: return
        val book = state.i("r.book")
        val alone = { if (state.i("r.book") == book) state = state.update(NOTE_KEPT to ofNote, NOTE_KEPT_ALONE to true) }
        writeQuote(alone.takeIf { ofNote.isNotEmpty() }) { pages ->
            val place = pages.storeQuote(notebookId, quote)
            if (state.i("r.book") == book) sayQuoteAdded(notebookId, id, place, withNote = ofNote.isNotEmpty())
        }
    }

    /**
     * Puts a saved mark into [notebookId] whole: its words, the note written to it and the hand's
     * own lines. The page says so once it is stored, and the mark keeps its note where it was.
     */
    fun markToNotebook(
        notebookId: String, entryId: String, quote: String, note: String, bookId: String, bookTitle: String,
        page: Int, location: String, inkPayload: String,
    ) {
        if (notebookId.isEmpty() || quote.isEmpty()) return
        val ink = inkPayload.takeIf { it.isNotEmpty() && it != "[]" }
        val entry = StudyNoteEntry(
            id = entryId,
            notebookId = notebookId,
            kind = if (ink == null) "quote" else "sketch",
            body = note.trim(),
            quote = quote.trim(),
            bookId = bookId,
            bookTitle = bookTitle,
            page = page.coerceAtLeast(1),
            location = location.takeIf { it.isNotEmpty() },
            inkPayload = ink,
            createdAt = 0L,
        )
        val book = state.i("r.book")
        writeQuote { pages ->
            val place = pages.storeEntry(notebookId, entry)
            if (state.i("r.book") == book) {
                sayQuoteAdded(notebookId, "q-$entryId", place, withNote = true)
                notebookHost.refreshNotebookPreviews()
            }
        }
        platform.handleAction("dismissTool", state)
    }

    /** Takes the quote just added to the end of [notebookId]. */
    fun moveAddedQuote(notebookId: String) {
        val book = state.i("r.book")
        writeQuote { pages ->
            val from = state.s("r.scrapToast.noteId")
            val id = state.s("r.scrapToast.itemId")
            if (!state.quoteJustAdded() || from == notebookId) return@writeQuote
            val place = pages.moveQuote(from, notebookId, id, state.b("r.scrapToast.madePage"))
            if (place != null && state.i("r.book") == book) sayQuoteAdded(notebookId, id, place)
        }
    }

    /** Quotes of the book [takenOf] deleted last, by notebook, for as long as they can be put back. */
    private var takenQuotes: List<Pair<String, List<io.github.zaryob.fumiha.notebook.TakenQuote>>> = emptyList()
    private var takenOf = 0

    /** The quotes chosen among the open book's notes, but for those in a notebook that has a window of its own, which writes there itself. */
    private fun chosenQuotes() = state.visibleSelectedQuotes().groupBy { it.notebook }.filterKeys { !platform.handleAction("notebookTaken:$it", state) }

    /** Whether some of the chosen quotes stay where they are because their notebook has a window of its own. */
    fun choosesQuotesElsewhere(): Boolean = state.visibleSelectedQuotes().size > chosenQuotes().values.sumOf { it.size }

    /** Takes the chosen quotes off their notebooks' pages, and off nothing else; says how many they are. [putQuotesBack] undoes it. */
    fun takeChosenQuotes(): Int {
        val chosen = chosenQuotes()
        takenQuotes = emptyList()
        takenOf = state.i("r.book")
        if (chosen.isEmpty()) return 0
        state = state.withoutQuotes(chosen.values.flatten())
        writeQuote { pages ->
            try {
                for ((notebook, quotes) in chosen) {
                    pages.takeQuotes(notebook, quotes.map { it.item }.toSet()) { if (it.isNotEmpty()) takenQuotes += notebook to it }
                }
            } finally {
                quotesChanged()
            }
        }
        return chosen.values.sumOf { it.size }
    }

    /** Puts the quotes deleted last back on their pages. Those that cannot be stored can still be asked for. */
    fun putQuotesBack() {
        val taken = takenQuotes
        forgetTakenQuotes()
        if (taken.isEmpty() || takenOf != state.i("r.book")) return
        writeQuote { pages ->
            var left = taken
            try {
                while (left.isNotEmpty()) {
                    pages.putQuotesBack(left.first().first, left.first().second)
                    left = left.drop(1)
                }
            } finally {
                if (left.isNotEmpty() && takenQuotes.isEmpty() && takenOf == state.i("r.book") && state.value("r.removed") == null) {
                    takenQuotes = left
                    state = state.update("r.removed" to mapOf("marks" to 0, "bookmarks" to 0, "quotes" to left.sumOf { it.second.size }))
                }
                quotesChanged()
            }
        }
    }

    fun forgetTakenQuotes() {
        takenQuotes = emptyList()
    }

    private fun quotesChanged() {
        platform.handleAction("bookQuotes", state)
        notebookHost.refreshNotebookPreviews()
    }

    private fun sayQuoteAdded(notebookId: String, id: String, place: QuotePlace, withNote: Boolean = false) {
        val title = state.studyNotebooks().firstOrNull { it.id == notebookId }?.title.orEmpty()
        state = state.update("r.scrapToast" to quoteAddedFields(notebookId, title, place.page, id, place.madePage, withNote))
        quotesChanged()
    }

    /** The notebook made last from this reader, for the quote that was waiting for it; empty when none was. */
    fun lastMadeNotebook(): String = notebookHost.lastMade

    /** Whether the reader is asking which notebook the quote just added belongs in, or still says it was added. */
    fun quoteWasJustAdded(): Boolean = state.quoteJustAdded()

    fun requestScrapSelection(notebookId: String, page: Int, itemId: String) {
        notebookHost.scrapbook.requestSelection(notebookId, page, itemId)
    }

    fun addEntryToOpenScrapbook(entry: IosStudyEntrySnapshot): Int {
        val book = notebookHost.scrapbook
        if (!book.loaded || book.notebookId != entry.noteId) return -1
        book.addEntry(entry.toStudyNoteEntry())
        book.flush()
        return book.pageIndex
    }

    fun undoOpenScrapbookIfMatching(notebookId: String, pageIndex: Int): Boolean {
        val book = notebookHost.scrapbook
        if (!book.loaded || book.notebookId != notebookId || book.pageIndex != pageIndex || !book.canUndo) return false
        book.finishEditing()
        book.undo()
        book.flush()
        return true
    }

    fun scrapbookPlaceAuto(): Boolean {
        val book = notebookHost.scrapbook
        if (!book.loaded || book.pending == null) return false
        book.placeAuto()
        book.flush()
        return true
    }

    fun scrapbookAddPage() {
        notebookHost.scrapbook.addPage()
        notebookHost.scrapbook.flush()
    }

    fun scrapbookAddText(x: Float, y: Float, text: String) = scrapbookAddText(x, y, text, flush = true)

    fun scrapbookAddText(x: Float, y: Float, text: String, flush: Boolean) {
        val book = notebookHost.scrapbook
        if (!book.loaded) return
        val id = book.addText(x, y)
        book.edit(remember = false) { current ->
            current.copy(items = current.items.map { if (it.id == id) it.copy(text = text) else it })
        }
        book.finishEditing()
        if (flush) book.flush()
    }

    fun scrapbookCommitPenStroke(tool: String, width: Float, color: String, pointsFlat: List<Float>) =
        scrapbookCommitPenStroke(tool, width, color, pointsFlat, flush = true)

    fun scrapbookCommitPenStroke(
        tool: String,
        width: Float,
        color: String,
        pointsFlat: List<Float>,
        flush: Boolean,
    ) {
        val book = notebookHost.scrapbook
        if (!book.loaded || pointsFlat.size < 2) return
        val samples = pointsFlat.chunked(2).mapNotNull { pair ->
            if (pair.size == 2) io.github.zaryob.fumiha.engine.InkSample(pair[0], pair[1]) else null
        }
        book.commitPenStroke(samples, tool, width, color, eraseMode = null, scribbleErase = false)
        if (flush) book.flush()
    }

    fun scrapbookDuplicatePage() {
        notebookHost.scrapbook.duplicatePage()
        notebookHost.scrapbook.flush()
    }

    fun scrapbookMovePage(from: Int, to: Int) {
        notebookHost.scrapbook.movePage(from, to)
        notebookHost.scrapbook.flush()
    }

    fun scrapbookDeletePage() {
        notebookHost.scrapbook.deletePage()
        notebookHost.scrapbook.flush()
    }

    fun scrapbookUndo() {
        notebookHost.scrapbook.finishEditing()
        notebookHost.scrapbook.undo()
        notebookHost.scrapbook.flush()
    }

    fun relinkScrapBookKey(oldKey: String, newKey: String, newTitle: String, entryId: String) {
        val book = notebookHost.scrapbook
        if (!book.loaded) return
        val currentIdx = book.pageIndex
        book.pages.forEachIndexed { idx, page ->
            var changed = false
            val updated = page.items.map { item ->
                val matches = item.id == entryId || (oldKey.isNotEmpty() && item.bookKey == oldKey)
                if (matches) {
                    changed = true
                    item.copy(bookKey = newKey, bookTitle = newTitle)
                } else item
            }
            if (changed) {
                book.goTo(idx)
                book.edit(remember = false) { it.copy(items = updated) }
            }
        }
        book.goTo(currentIdx)
        book.flush()
    }

    fun scrapbookRedo() {
        notebookHost.scrapbook.finishEditing()
        notebookHost.scrapbook.redo()
        notebookHost.scrapbook.flush()
    }

    fun scrapbookLoaded(): Boolean = notebookHost.scrapbook.loaded
    fun notebookWindowHasPendingQuote(): Boolean = notebookHost.scrapbook.pending != null
    fun scrapbookNotebookId(): String = notebookHost.scrapbook.notebookId
    fun scrapbookActivePageCount(): Int = notebookHost.scrapbook.pages.size
    fun scrapbookCurrentPageIndex(): Int = notebookHost.scrapbook.pageIndex
    fun scrapbookCurrentTemplate(): String? = notebookHost.scrapbook.page.template
    fun scrapbookCurrentLandscape(): Boolean = notebookHost.scrapbook.page.landscape
    fun scrapbookCurrentItemCount(): Int = notebookHost.scrapbook.page.items.size
    fun scrapbookCurrentStrokeCount(): Int = notebookHost.scrapbook.page.strokes.size

    fun notifyCustomTemplateImported(templateId: String) {
        notebookHost.onCustomTemplateImported(templateId)
    }

    fun notifyPendingPdfTemplate(handle: String, displayName: String, pageCount: Int) {
        notebookHost.onPendingPdfTemplate(PendingPdfTemplate(handle, displayName, pageCount))
    }

    fun currentScrapExportViews(notebookId: String): List<StudyEntryView> =
        currentScrapPages(notebookId).toStudyExportViews(notebookId)

    private fun currentScrapPages(notebookId: String): List<ScrapPage> {
        // Of two notebooks side by side, the one asked for is written out as it stands on its page.
        val book = notebookBeside?.notebookHost?.scrapbook?.takeIf { it.notebookId == notebookId } ?: notebookHost.scrapbook
        return if (notebookId == book.notebookId && book.loaded) {
            book.finishEditing()
            book.flush()
            book.pages.toList()
        } else {
            val rows = notebookBackend?.loadStudyPages(notebookId).orEmpty().map { it.page to it.payload }
            if (rows.isEmpty()) return emptyList()
            decodeScrapPages(rows)
        }
    }

    /**
     * Writes the notebook to a PDF at [path], page by page as it looks, away from the main thread.
     * [onDone] is told on the main thread whether the file was written; [notebookHasPages] tells
     * beforehand whether there is anything to write.
     */
    fun exportNotebookPdf(notebookId: String, path: String, onDone: (Boolean) -> Unit) {
        val pages = printedScrapPages(notebookId)
        val template = state.studyNotebooks().firstOrNull { it.id == notebookId }?.template ?: state.noteTemplate()
        scope.launch {
            val written = try {
                withContext(Dispatchers.Default) {
                    pages.isNotEmpty() && writeNotebookPdf(pages, template, path) { id ->
                        // The store belongs to the main thread; only the reading of the picture is done here.
                        val bytes = if (!isCustomTemplateId(id)) null
                        else withContext(Dispatchers.Main) { notebookBackend?.loadCustomTemplateBytes(id, thumbnail = false) }
                        bytes?.let(::decodeCoverBitmap)
                    }
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Throwable) {
                logWarning("Notebook PDF was not written: ${error.message}")
                false
            }
            onDone(written)
        }
    }

    /** Whether the notebook has anything to print; a page with nothing but its own paper counts. */
    fun notebookHasPages(notebookId: String): Boolean = printedScrapPages(notebookId).isNotEmpty()

    private fun printedScrapPages(notebookId: String): List<ScrapPage> {
        // A notebook not opened since it was a list of entries is laid out on pages as opening it would.
        val pages = currentScrapPages(notebookId).takeIf { pages -> pages.any { !it.isEmpty } }
            ?: pagesFromEntries(notebookBackend?.loadLegacyStudyEntries(notebookId).orEmpty().map { it.toStudyNoteEntry() })
        return if (pages.all { it.isEmpty }) emptyList() else pages
    }

    fun projectSelection(x1: Float, top: Float, height1: Float, x2: Float, bottom: Float, height2: Float) {
        handles = if (height1 > 0 && height2 > 0) {
            PdfHandles(Offset(x1, top), height1, Offset(x2, bottom), height2)
        } else null
    }

    fun currentState(): UiState = state

    fun replaceState(next: UiState) {
        state = next
        endPairWhenLeft()
    }

    fun reduceAction(action: String) {
        state = state.reduce(action)
        endPairWhenLeft()
    }

    fun dispatch(action: String) {
        // The paper is the app's, not one page's: a ground chosen on one of two books is the other's too.
        if (action.startsWith("set:r.bg:") || action.startsWith("set:r.night:") || action == "zact:night") {
            beside?.dispatch(action)
        }
        // Sent by links and widgets: the library comes at once.
        val quiet = action == "libDirect"
        if (quiet) io.github.zaryob.fumiha.library.BookOpening.leaveQuietly()
        val first = leader ?: this
        val reading = first.state.s("screen") == "reader"
        first.route(this, action)
        // The page's view still shows the book here; by the next frame it has been told that none is open.
        if (reading && !quiet && !io.github.zaryob.fumiha.core.ui.LeftPage.carried && first.state.s("screen") != "reader") pictureLeftPages()
    }

    /** Whether a book that is finished now closes over its page: not beside another one, nor when its page is on its way out under a finger. */
    fun finishedBookCloses(): Boolean = leader == null && beside == null && state.s("screen") == "reader" &&
        !io.github.zaryob.fumiha.library.BookOpening.leavesQuietly && state.books.any { it.id == state.i("r.book") }

    /** Has the cover of the book just finished close over its last page; [by] is what it was being left with, or empty. */
    fun closeFinishedBook(day: String, read: io.github.zaryob.fumiha.data.BookRead?, by: String) {
        notebookHost.scrapbook.putPenAway()
        pictureLeftPages()
        state = state.withBookFinished(day, read, by)
    }

    /** The book being opened is given up; the screen it was asked from is still there. */
    internal fun giveUpOpening() {
        platform.handleAction("openingCancel", state)
    }

    /** What Back closes now, with what only this side knows: the notebook's pen and the sync question. */
    private fun backLayerNow(): BackLayer {
        val notebook = notebookHost.scrapbook
        return state.backLayer(
            notebookPen = state.s("r.split") == "text" && (notebook.mode == "pen" || notebook.penBarOpen),
            syncOffer = syncOfferGate.showing != null,
        )
    }

    /** The pages open inside a screen, like a new notebook's papers, that close themselves. */
    internal val innerBacks = io.github.zaryob.fumiha.core.ui.InnerBacks()

    /** What a swipe in from the screen's left edge closes now. The list of voices lies over all else. */
    private fun edgeSwipeNow(): EdgeSwipe =
        if (voices != null) EdgeSwipe.Layer else backLayerNow().edgeSwipe(innerOver = innerBacks.top?.over)

    /** Whether a swipe in from the screen's left edge has anything to close; nothing while a book is being opened. */
    fun canEdgeBack(): Boolean = openingBook == 0 && edgeSwipeNow() != EdgeSwipe.Nothing

    /** The swipe from the edge as the library's screens follow it. */
    internal val backSwipe = io.github.zaryob.fumiha.core.ui.BackSwipe()

    /** Whether Back would leave the open book and nothing else. */
    private fun backLeavesBook(): Boolean = bookMap == null && ocr == null && pageText == null && state.backLeavesBook(backLayerNow())

    /** The finger has come [x] points in from the edge and [y] down, over a view [width] points wide. */
    fun edgeBackMoved(x: Double, y: Double, width: Double) {
        if (!backSwipe.underWay) {
            when (edgeSwipeNow()) {
                // A page inside the screen that shows nothing of what it lies on closes where it lies.
                EdgeSwipe.InnerPage -> if (innerBacks.top?.showsBeneath != true) return
                EdgeSwipe.Layer -> if (voices != null) return
                    else if (backLeavesBook()) pictureLeftPages()
                    else if (!backLayerNow().let { it.changesScreen || it.closesSheet }) return
                EdgeSwipe.Nothing -> return
            }
            backSwipe.begin()
        }
        backSwipe.move(io.github.zaryob.fumiha.core.ui.backProgress(x.toFloat(), width.toFloat()), y.toFloat())
    }

    /**
     * The finger is lifted [x] points from the edge, at [speed] points a second away from it. Far
     * enough in, it is the same Back the drawn buttons send; short of that nothing has changed.
     */
    fun edgeBackEnded(x: Double, speed: Double) {
        backSwipe.end()
        if (!io.github.zaryob.fumiha.core.ui.backFinishes(x.toFloat(), speed.toFloat())) return
        when (edgeSwipeNow()) {
            EdgeSwipe.InnerPage -> innerBacks.close()
            EdgeSwipe.Layer -> dispatch("back")
            EdgeSwipe.Nothing -> Unit
        }
    }

    /** The system took the swipe away: nothing has changed. */
    fun edgeBackCancelled() = backSwipe.end()

    private fun perform(action: String) {
        try {
            performAction(action)
        } finally {
            // The pen is one for both books: what was chosen on one is the other's too.
            (leader ?: beside)?.takeShared(this)
            endPairWhenLeft()
            // The page beside is the one after the book's own, for as long as the two turn together.
            if (pagesLinked()) {
                val next = (state.i("r.page") + 1).coerceAtMost(state.i("r.compare.total"))
                if (state.i("r.compare.page") != next) state = state.update("r.compare.page" to next, "r.compare.previous" to 0)
            }
        }
    }

    /**
     * Keeps what was written in the open note as its Done does, and leaves the note open. With [tell]
     * the page says so once the note is put away. False when it could not be written down.
     */
    fun keepOpenNote(tell: Boolean): Boolean {
        val note = state.unkeptNote() ?: return true
        fun marks() = state.list("r.annotations").filterIsInstance<io.github.zaryob.fumiha.state.ReaderResult>().map { it.id }
        val before = marks()
        // Its mark is gone, or no words are left to mark: there is nothing to keep it on.
        if (if (note.mark == null) state.s("r.tool.text").isBlank() else note.mark !in before) return true
        platform.handleAction(note.action, state)
        if (state.writingNote()) return false
        val kept = note.mark ?: marks().firstOrNull { it !in before } ?: return true
        val quoteToo = state.b(QUOTE_TOO)
        platform.handleAction("annotationInspect:$kept", state)
        state = state.reduce("noteTool").update(QUOTE_TOO to quoteToo)
        if (tell) state = state.update(NOTE_KEPT to kept)
        return true
    }

    /** Puts away what is being written over the page, as its own save does, before the page goes. */
    fun keepOpenDrafts() = state.draftsPutAway().forEach(::performAction)

    /** What is being written over the page, for the device to keep while the app is away; null when nothing is. */
    fun draftsToStore(): String? = state.storedDrafts()

    /** Opens again what [draftsToStore] gave for the book that is open now. False when it has to wait for another page. */
    fun restoreDrafts(drafts: String): Boolean {
        val opened = state.withStoredDrafts(drafts)
        if (opened === state) return false
        state = opened
        return true
    }

    private fun performAction(asked: String) {
        val action = state.whileFinished(asked) ?: return
        // A shortcut on the quick bar is drawn and named the same here as on the other system, so
        // it does the same thing: what it asks for is read here, in the words every screen knows.
        if (action.startsWith("quick:")) {
            performAction(io.github.zaryob.fumiha.reader.quickToolRequest(action.substringAfter(':')))
            return
        }
        // However the page is left, what was being written over it stays. The list of voices closes before it.
        if (voices == null || action != "back") {
            val drafts = state.draftsLeftBy(action)
            drafts.forEach(::performAction)
            if (drafts.isNotEmpty() && closesOnly(action)) return
        }
        // However a note is left, what was written in it stays. One that could not be written down stays open.
        val left = state.noteLeftBy(action)
        val withQuote = left != null && state.quoteGoesWith(left, action)
        if (left != null && !keepOpenNote(tell = left.toldAfter(action))) return
        if (withQuote) platform.handleAction("$QUOTE_OF_NOTE:${state.s("r.tool.id")}", state)
        // A note that could not be written down is still open: its quote does not go ahead of it.
        if (action.substringBefore(':') == QUOTE_OF_NOTE && state.writingNote()) return
        // Anything done before the library is drawn leaves the sync question for the next launch.
        if (!action.startsWith("sync:")) syncOfferGate.touched()
        // A second page of a book laid out for the page is the second column of the same layout.
        if (action == "compare:same" && state.b("r.epub")) {
            if (state.s("r.split").isNotEmpty()) performAction(io.github.zaryob.fumiha.reader.sideCloseActionOf(state))
            performAction("set:r.a.cols:2")
            return
        }
        if (action == "compare:close" && state.b("r.epub") && state.s("r.split").isEmpty()) {
            if (state.s("r.a.cols") == "2") {
                // The columns go back to what they were; "automatic" is one page here.
                val before = columnsBeforeSpread?.takeIf { it.first == state.i("r.book") }?.second
                performAction("set:r.a.cols:${io.github.zaryob.fumiha.reader.columnsAfterSpread(before, autoIsTwo = false)}")
            }
            return
        }
        if (action == "set:r.a.cols:2" && state.s("r.a.cols", "auto") != "2") {
            columnsBeforeSpread = state.i("r.book") to state.s("r.a.cols", "auto")
        }
        // Two pages of one book of fixed pages turn as one; a page sent somewhere of its own is
        // turned apart from then on.
        when (action.substringBefore(':')) {
            "compareLink" -> {
                if (state.s("r.split") == "doc" && state.i("r.compare.book") == state.i("r.book")) {
                    state = state.update("r.compare.linked" to !state.b("r.compare.linked"))
                }
                return
            }
            "compareJump", "compareReturn" -> if (state.b("r.compare.linked")) state = state.update("r.compare.linked" to false)
            "compareTurn" -> if (pagesLinked()) {
                performAction("turn:${action.substringAfter(':').toIntOrNull() ?: 0}")
                return
            }
            "turn" -> if (pagesLinked()) {
                val delta = action.substringAfter(':').toIntOrNull() ?: 0
                val page = state.i("r.page")
                val target = (page + 2 * delta).coerceIn(1, (state.document.pages - 1).coerceAtLeast(1))
                if (target != page) performAction("jump:$target")
                // Past the last two pages the platform is asked, which keeps the books.
                else if (delta > 0) platform.handleAction("pastLastPage", state)
                return
            }
        }
        if (voices != null && (action == "dismissTool" || action == "back")) {
            voices = null
            return
        }
        // Back asks the one list what lies on top. What only the platform can close goes through
        // the action its own button sends; the rest is the reducer's, by the same list.
        if (action == "back") {
            val notebook = notebookHost.scrapbook
            val layer = backLayerNow()
            val closes = when (layer) {
                BackLayer.NearbyReceive -> "share:refuse"
                BackLayer.NearbySend -> "share:stop"
                BackLayer.SyncOffer -> "sync:later"
                BackLayer.ToolCard -> "dismissTool"
                BackLayer.Selection -> if (state.s("r.tool.mode").isNotEmpty()) "dismissTool" else null
                BackLayer.SidePage -> io.github.zaryob.fumiha.reader.sideCloseActionOf(state)
                else -> null
            }
            if (layer == BackLayer.NotebookPen) {
                notebook.penPanel = null
                notebook.putPenAway()
                return
            }
            if (closes != null) {
                performAction(closes)
                return
            }
        }
        if (action == "closeBookMap" || action.startsWith("pdfPreview:")) {
            bookMap = null
        }
        if (action.startsWith("pdfTextSize:")) {
            textSize = (textSize + action.substringAfter(':').toInt()).coerceIn(14, 32)
            return
        }
        if (action == "closePdfText") pageText = null
        when (action.substringBefore(':')) {
            io.github.zaryob.fumiha.reader.NOTEBOOK_PAIR_OPEN -> {
                openNotebookBeside(action.substringAfter(':', ""))
                return
            }
            io.github.zaryob.fumiha.reader.NOTEBOOK_PAIR_CLOSE, io.github.zaryob.fumiha.reader.NOTEBOOK_PAIR_LEAVE -> {
                closeNotebookBeside()
                return
            }
            "noteNewPage" -> {
                // The notebook opens beside the book if it is not there already, with a blank page.
                val screen = state.s("screen")
                if (screen != "reader" && screen != "notes") return
                if (screen == "reader" && state.s("r.split") != "text") {
                    state = state.update(
                        "r.split" to "text", "r.scrap.highlights" to false, "r.menu" to false, "r.pen.on" to false,
                    )
                }
                notebookHost.scrapbook.addPage()
                notebookHost.scrapbook.flush()
                return
            }
            "scrapUndo" -> {
                notebookHost.scrapbook.finishEditing()
                notebookHost.scrapbook.undo()
                return
            }
            "scrapRedo" -> {
                notebookHost.scrapbook.finishEditing()
                notebookHost.scrapbook.redo()
                return
            }
            "scrapClearInk" -> {
                notebookHost.scrapbook.edit { it.copy(strokes = emptyList()) }
                return
            }
            "scrapHighlights" -> {
                if (state.s("r.tool.mode").isNotEmpty()) platform.handleAction("dismissTool", state)
                state = state.update("r.scrap.highlights" to !state.b("r.scrap.highlights"))
                return
            }
            "scrapClose" -> {
                notebookHost.scrapbook.pending = null
                notebookHost.scrapbook.cancelDrag()
                notebookHost.scrapbook.finishEditing()
                notebookHost.scrapbook.flush()
                state = state.update("r.scrap.full" to false, "r.scrap.highlights" to false)
                return
            }
            "scrapSource" -> {
                val itemId = action.substringAfter(':', "")
                val item = notebookHost.scrapbook.page.items.firstOrNull { it.id == itemId && it.isQuote }
                if (item != null && item.bookKey.isNotEmpty()) {
                    notebookHost.scrapbook.finishEditing()
                    notebookHost.scrapbook.flush()
                    state = state.update(
                        "r.returnNote" to mapOf(
                            "noteId" to notebookHost.scrapbook.notebookId,
                            "noteTitle" to (state.studyNotebooks().firstOrNull { it.id == notebookHost.scrapbook.notebookId }?.title ?: ""),
                            "page" to item.page,
                            "entryId" to item.id,
                            "scrapPage" to notebookHost.scrapbook.pageIndex,
                            "returnToOverlay" to state.b("r.scrap.full"),
                        ),
                    )
                    notebookBackend?.openScrapSource(item.bookKey, item.bookTitle, item.page.coerceAtLeast(1), item.location)
                }
                return
            }
        }
        if (!platform.handleAction(action, state)) {
            state = state.reduce(action)
        }
        if (action == "compare:same" && state.s("r.split") == "doc" && state.i("r.compare.book") == state.i("r.book") &&
            !state.b("r.compare.reader")) {
            // Asked for on the last page, the last two pages are shown, never the last one twice.
            val total = state.i("r.compare.total")
            if (total > 1 && state.i("r.page") >= total) performAction("jump:${total - 1}")
            // The second page of this book opens on the page after, and the two turn together.
            state = state.update(
                "r.compare.linked" to true,
                // The two pages open in the order they are read in, and stay so if they are later turned apart.
                "r.splitSwap" to false,
                "r.compare.page" to (state.i("r.page") + 1).coerceAtMost(state.i("r.compare.total").coerceAtLeast(1)),
            )
        }
    }

    fun updateOrientation(landscape: Boolean) {
        if (state.b("r.landscape") != landscape) state = state.update("r.landscape" to landscape)
        beside?.updateOrientation(landscape)
    }

    fun bumpCovers() {
        coverRevision++
    }

    /** A page of fixed size is drawn on the screen: a cover still waiting over it may go. */
    fun fixedPageDrawn(book: Int) {
        if (book != state.i("r.book")) return
        BookOpening.pageShown(book)
        drawnBook = book
    }

    fun projectPage(book: Int, page: Int, left: Float, top: Float, width: Float, height: Float) {
        if (book != state.i("r.book") || page != state.i("r.page") || width <= 0f || height <= 0f) return
        val projection = InkProjection(left, top, width, height)
        if (state.i("r.inkPage") != page || state.value("r.inkProjection") != projection) {
            state = state.update("r.inkPage" to page, "r.inkProjection" to projection)
        }
    }

    /**
     * The EPUB page in view is drawn [left] pixels to the side in its view of [width] by [height], and
     * its handwriting with it; 0 where it stands in its place. Answers whether it may: a page with
     * handwriting in the half that would leave the view stays, so that no stroke is lost from sight.
     */
    fun placeEpubPaper(left: Float, width: Float, height: Float): Boolean {
        if (!state.b("r.epub") || width <= 0f || height <= 0f) return false
        val reach = READER_INK_WIDTH * (1f - left / width)
        val held = left > 0f && state.ink().any { stroke -> parseStrokePoints(stroke.pts).any { (x, _) -> x > reach } }
        val paper = InkProjection(left, 0f, width, height).takeIf { left > 0f && !held }
        // A page moved so is one page to the bookmark's ribbon, which hangs at the screen's corner.
        val lone = paper != null
        if (state.value("r.inkProjection") != paper || state.b("r.pos.lone") != lone) {
            state = state.update("r.inkProjection" to paper, "r.pos.lone" to lone)
        }
        return !held
    }

    /**
     * The EPUB view, laid out as [signature] says, shows the [screen]th screen (from 0) of its
     * chapter: ink written now goes on that screen's own sheet, not on every screen of the chapter.
     * Ink written before screens were told apart shows on the first screen, together with that
     * screen's own, as one joined sheet: neither hides the other.
     */
    fun epubScreen(signature: String, screen: Int, file: String, plain: Boolean, width: Float, height: Float) {
        epubScreen(signature, screen)
        if (state.b("r.epub") && file.isNotEmpty()) epubInk.shown(epubInkLayout(signature), file, screen, plain, width, height)
    }

    internal val epubInk by lazy { IosEpubInk(scope, { state }, { state = it }) }

    /** The page the open EPUB is shown on and the files of its chapters; nothing of the last book's handwriting is kept. */
    fun openEpubInk(page: FumihaIosEpubPage?, files: List<String>) {
        epubInk.forget()
        epubInk.host = page
        epubInk.files = files
    }

    /** The page is about to be turned or laid out anew: what was just written on it is asked about first. */
    fun leavingEpubScreen() = epubInk.askLines()

    /** Shows the handwriting a sync has brought for the open book. */
    fun inkReadAgain(slots: Map<String, List<Map<String, Any>>>) {
        epubInk.readAgain(slots.mapNotNull { (slot, strokes) -> slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to strokes } }.toMap())
    }

    /** The book whose page has been drawn since the reader opened, or 0. */
    var drawnBook by mutableStateOf(0)
        internal set

    /** The book being read from its file, which the screen says until it is there; 0 for none. */
    var openingBook by mutableStateOf(0)


    fun epubScreen(signature: String, screen: Int) {
        if (!state.b("r.epub")) return
        val position = state.i("r.page")
        val book = state.i("r.book")
        // The chapter is laid out and drawn: a cover still waiting over it may go.
        BookOpening.pageShown(book)
        drawnBook = book
        val own = epubInkSheet(epubInkLayout(signature), position, screen)
        val sheet = if (screen == 0) joinedSheet(book, own, shared = position) else own
        if (state.i("r.inkSheet") != sheet) state = state.update("r.inkSheet" to sheet)
    }

    /** The sheet to write on where [own] and [shared] show together: the two joined, or [own] alone. */
    private fun joinedSheet(book: Int, own: Int, shared: Int): Int {
        val sharedInk = state.list(inkPath(book, shared))
        val ownInk = state.list(inkPath(book, own))
        val joined = inkJoinedSheet(own)
        val path = inkPath(book, joined)
        // A joined sheet in use stays in use, with its steps to take back, even once it is empty.
        if (state.i("r.inkSheet") == joined && splitInkSheets(state.list(path)) == (sharedInk to ownInk)) return joined
        if (sharedInk.isEmpty()) return own
        val both = joinInkSheets(sharedInk, ownInk)
        if (state.list(path) != both) {
            // The sheets changed while they were not shown together: the old steps are not theirs.
            val view = state.update("r.inkSheet" to joined)
            state = state.update(
                path to both, view.undoKey() to null, view.redoKey() to null,
                "r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false,
            )
        }
        return joined
    }

    fun restoreInk(slot: String, strokes: List<Map<String, Any>>) {
        val book = state.i("r.book")
        val beside = slot.toIntOrNull()?.takeIf { state.b("r.epub") }?.let { epubInk.pathOf(book, it, strokes) }
        val path = when {
            beside != null -> beside
            slot == "notebook" -> "r.splitInk.$book"
            slot.toIntOrNull()?.takeIf { it > 0 }?.let { inkSheetPage(it) } in 1..state.document.pages -> "r.ink.$book:$slot"
            else -> return
        }
        state = state.update(path to strokes)
    }

    /**
     * Where the paper of the page beside the book lies inside that page's own view, in pixels; the
     * handwriting on it is drawn and taken there. A page that is not the one shown is not measured.
     */
    fun projectSidePage(book: Int, page: Int, left: Float, top: Float, width: Float, height: Float) {
        if (book != state.i("r.compare.book") || page != state.i("r.compare.page", 1) || width <= 0f || height <= 0f) return
        val projection = InkProjection(left, top, width, height)
        if (state.value("r.compare.paper") != projection || state.i("r.compare.paperPage") != page) {
            state = state.update("r.compare.paper" to projection, "r.compare.paperPage" to page)
        }
    }

    /** The saved handwriting of the second book, put with that book's own key so its pages show it. */
    fun restoreSideInk(book: Int, slot: String, strokes: List<Map<String, Any>>) {
        if (book <= 0 || book == state.i("r.book") || slot.toIntOrNull()?.takeIf { it > 0 } == null) return
        state = state.update("r.ink.$book:$slot" to strokes)
    }

    /**
     * A stroke, an erasure or an undone step on the page beside the book. The page's ink is kept
     * with the book it belongs to under its own number, as it is when that book is the one being
     * read. Returns that number when the ink changed, so it can be saved.
     */
    fun editSideInk(action: String): String? {
        val book = state.i("r.compare.book")
        val page = state.i("r.compare.page", 1)
        if (state.s("r.split") != "doc" || book <= 0 || page <= 0) return null
        val path = "r.ink.$book:$page"
        // The reducer edits the page it is told is the one being read; it is told this page.
        val view = state.update("r.book" to book, "r.page" to page, "r.epub" to false)
        val edited = view.reduce(action)
        if (view.value(path) == edited.value(path)) return null
        val undo = view.undoKey()
        val redo = view.redoKey()
        state = state.update(
            path to edited.value(path), undo to edited.value(undo), redo to edited.value(redo),
            "r.inkHistory.$path.undo" to edited.canUndoInk(),
            "r.inkHistory.$path.redo" to edited.canRedoInk(),
            "r.pen.surface" to "side",
        )
        return page.toString()
    }

    /** The handwriting now on the page beside the book. */
    fun sidePageInk(): List<io.github.zaryob.fumiha.state.DemoStroke> =
        state.update("r.book" to state.i("r.compare.book"), "r.page" to state.i("r.compare.page", 1), "r.epub" to false).ink()

    /**
     * Applies a pen [action] to the page in view and returns the sheets whose ink it changed, to be
     * saved. Erasing several lines and undoing that erase both write a single attachment. A joined
     * sheet is not saved itself: its strokes go back to the two sheets they came from, and only a
     * sheet that changed is named.
     */
    fun editInk(action: String): List<String> {
        val command = action.substringBefore(':')
        val payload = action.substringAfter(':', "")
        when (command) {
            "undo" -> if (epubInk.undoErase()) return emptyList()
            "eraseInkAt" -> epubInk.eraseAt(payload, state.s("r.pen.erase", "stroke"))
            "eraseInkCarried" -> {
                epubInk.erase(payload.substringAfter(':').split(',').filter { it.isNotEmpty() }.toSet())
                return emptyList()
            }
        }
        val previous = state
        state = state.reduce(action)
        val book = state.i("r.book")
        val page = state.inkSheet()
        val path = inkPath(book, page)
        if (command in INK_WRITTEN && epubInk.names) {
            // A stroke on an EPUB page has a name, so the text it stands by can be written on it afterwards.
            val before = previous.list(path)
            val known = before.mapNotNull(::inkId).toSet()
            val named = nameNewInk(before, state.list(path), epubInk::newId)
            state = state.update(path to named)
            epubInk.wrote(named.filter { stroke -> inkId(stroke)?.let { it !in known } == true && INK_ANCHOR !in inkAnchorFields(stroke) }, before)
        }
        if (previous.value(path) == state.value(path)) return emptyList()
        state = state.update(
            "r.inkHistory.$path.undo" to (state.canUndoInk() || epubInk.canUndo(path)),
            "r.inkHistory.$path.redo" to state.canRedoInk(),
        )
        if (page > 0) return listOf(page.toString())
        // Here the sheet written before screens were told apart is the position's own number.
        val shared = inkSheetPage(page)
        val (sharedInk, ownInk) = splitInkSheets(state.list(path))
        return listOf(shared to sharedInk, -page to ownInk).mapNotNull { (sheet, ink) ->
            val sheetPath = inkPath(book, sheet)
            // An eraser that cut one stroke wrote the whole list out anew: a sheet whose strokes are the same is left alone.
            if (io.github.zaryob.fumiha.state.sameInk(state.list(sheetPath), ink)) return@mapNotNull null
            // The steps taken on this sheet while it was shown alone no longer lead back to what it holds.
            state = state.update(
                sheetPath to ink, "r.undoInk.$book:$sheet" to null, "r.redoInk.$book:$sheet" to null,
                "r.inkHistory.$sheetPath.undo" to false, "r.inkHistory.$sheetPath.redo" to false,
            )
            sheet.toString()
        }
    }

    /** The handwriting now on [sheet] of the book being read, as it is saved. */
    fun sheetInk(sheet: String): List<io.github.zaryob.fumiha.state.DemoStroke> =
        sheet.toIntOrNull()?.let(state::pageInk).orEmpty()

    /** The same with all a stroke carries: its name and the text it stands by are saved with it. */
    fun sheetInkFields(sheet: String): List<Map<String, Any>> =
        IosEpubInk.fields(state.list(inkPath(state.i("r.book"), sheet.toIntOrNull() ?: return emptyList())))

    internal var voices by mutableStateOf<List<DeviceVoice>?>(null)

    fun showVoices(options: List<DeviceVoice>?) { voices = options }

    fun hasOpenVoices(): Boolean = voices != null

    fun speechState(active: Boolean, paused: Boolean, waiting: Boolean, speed: Double,
                    sleep: Int, voice: String, name: String) {
        if (!active) voices = null
        state = state.update(
            "r.tts" to active, "r.ttsPaused" to paused, "r.ttsWaiting" to waiting,
            "r.speed" to speed, "r.sleep" to sleep, "r.tool.voice" to voice, "r.voice.name" to name,
            "r.ttsOptions" to (active && state.b("r.ttsOptions")),
        )
    }

    internal var ocr by mutableStateOf<PdfOcrSnapshot?>(null)
    internal var pageText by mutableStateOf<PageText?>(null)
    internal var textSize by mutableStateOf(18)
    internal var bookMap by mutableStateOf<SharedBookMapSnapshot?>(null)

    fun currentBookMap(): SharedBookMapSnapshot? = bookMap

    fun showBookMap(
        title: String,
        progress: Int,
        page: Int,
        pages: Int,
        epub: Boolean,
        canReturn: Boolean,
        entries: List<SharedBookMapEntry>,
        visitedPages: List<Int>,
    ) {
        val ranges = mutableListOf<IntRange>()
        visitedPages.distinct().sorted().forEach { idx ->
            if (ranges.lastOrNull()?.last == idx - 1) {
                ranges[ranges.lastIndex] = ranges.last().first..idx
            } else {
                ranges.add(idx..idx)
            }
        }
        bookMap = SharedBookMapSnapshot(
            title = title,
            progress = progress,
            page = page,
            pages = pages.coerceAtLeast(1),
            epub = epub,
            canReturn = canReturn,
            entries = entries,
            visited = ranges,
        )
    }

    fun closeBookMap() { bookMap = null }

    fun showOcr() {
        ocr = PdfOcrSnapshot(state.i("r.page"), state.document.pages)
    }

    fun closeOcr() { ocr = null }

    fun stopOcr() { ocr = ocr?.copy(run = ocr?.run?.copy(stopping = true)) }

    fun ocrCoverage(pages: List<Int>?, preview: ByteArray?) {
        val ranges = mutableListOf<IntRange>()
        pages?.sorted()?.forEach { page ->
            if (ranges.lastOrNull()?.last == page - 1) {
                ranges[ranges.lastIndex] = ranges.last().first..page
            } else ranges.add(page..page)
        }
        ocr = ocr?.copy(searchable = ranges, coverageFailed = pages == null,
            preview = preview?.let(::decodeCoverBitmap) ?: ocr?.preview)
    }

    fun ocrProgress(total: Int, recognized: Int, cached: Int, empty: Int, failures: Int, running: Boolean) {
        val completed = recognized + cached + empty + failures
        ocr = ocr?.copy(run = PdfOcrRun(total, completed, cached, recognized, empty, failures, running))
    }

    fun showText(page: Int, text: String?, recognized: Boolean, failed: Boolean) {
        pageText = PageText(page, text, recognized, failed)
    }

    fun showTextWithLayout(
        page: Int,
        text: String?,
        recognized: Boolean,
        failed: Boolean,
        pageWidth: Float,
        pageHeight: Float,
        lines: List<IosPdfTextLineInput>,
        hasSelectableWords: Boolean,
    ) {
        if (text == null || lines.isEmpty() || pageWidth <= 0f || pageHeight <= 0f) {
            pageText = PageText(
                page = page,
                text = text,
                recognized = recognized,
                failed = failed,
                canSelect = recognized && hasSelectableWords,
                blocks = emptyList(),
            )
            return
        }
        val ordered = orderPdfText(
            PdfTextLayout(
                width = pageWidth.roundToInt().coerceAtLeast(1),
                height = pageHeight.roundToInt().coerceAtLeast(1),
                lines = lines.map { line ->
                    PdfTextLine(
                        text = line.text,
                        bounds = PageBox(line.left, line.top, line.right, line.bottom),
                        isFigure = line.isFigure,
                    )
                },
            ),
        )
        val blocks = ordered.map { block ->
            val fig = block.figure
            if (fig != null) {
                IosPdfTextBlock(
                    text = "",
                    isFigure = true,
                    left = fig.left,
                    top = fig.top,
                    right = fig.right,
                    bottom = fig.bottom,
                )
            } else {
                val box = block.bounds
                IosPdfTextBlock(
                    text = block.text,
                    isFigure = false,
                    left = box?.left ?: 0f,
                    top = box?.top ?: 0f,
                    right = box?.right ?: 0f,
                    bottom = box?.bottom ?: 0f,
                )
            }
        }
        val combinedText = blocks.filterNot { it.isFigure }.joinToString("\n\n") { it.text }.ifBlank { text }
        pageText = PageText(
            page = page,
            text = combinedText,
            recognized = recognized,
            failed = failed,
            canSelect = recognized && (hasSelectableWords || blocks.any { !it.isFigure && it.width > 0f && it.height > 0f }),
            blocks = blocks,
        )
    }

    fun closeText() {
        pageText = null
    }

    fun canSelectPageText(): Boolean = pageText?.canSelect == true

    fun hasOpenPageText(): Boolean = pageText != null

    var calibreState by mutableStateOf(CalibreDialogState())
        internal set

    fun updateCalibreState(next: CalibreDialogState) {
        calibreState = next
    }

    fun applyAnnotations(annotations: List<ReaderResult>) {
        state = state.update("r.annotations" to annotations)
    }

    fun applyDictionarySources(sources: List<DictionarySource>) {
        state = state.update("dictionarySources" to sources, "r.tool.sources" to sources)
    }

    fun searchResults(query: String, status: String, pages: List<Int>, excerpts: List<String>) {
        // A flowing chapter can hold the words many times over: each place is named by its own number.
        val flowing = state.b("r.epub")
        val results = pages.zip(excerpts).mapIndexed { index, (page, text) ->
            ReaderResult((if (flowing) index else page).toString(), text, page)
        }
        state = state.update("r.search.query" to query, "r.search.results" to results,
            "r.search.status" to status, "r.tocPage" to 0)
    }

    var activeBookKey: String = ""
        private set

    fun setActiveBookKey(key: String) {
        activeBookKey = key
    }

    fun makeViewController(): UIViewController = ComposeUIViewController {
        // The hosting view's window, not the display: Stage Manager and Split View are measured
        // by the space they really have.
        // A small iPad window in Stage Manager or Split View is a real reader window, not a flip
        // phone's cover: iOS has no cover screens, whatever size the window happens to be.
        ProvideWindowLayout(fold = windowFold, posture = windowPosture, hasCoverScreen = false) {
            FumihaIosAppRoot(controller = this, platform = platform)
        }
    }

    // MARK: - A notebook's own window

    /**
     * The Compose view for a window that shows one notebook and nothing else: no library, no
     * reader, no shelf. Its Swift session owns the notebook; this side only draws it.
     */
    fun makeNotebookWindowViewController(): UIViewController = ComposeUIViewController {
        // A window has no hinge of its own to follow and needs no cover-screen rule.
        ProvideWindowLayout(fold = null, posture = WindowPosture.Flat, hasCoverScreen = false) {
            FumihaIosNotebookWindowRoot(this)
        }
    }

    fun hasNotebookWindowNotebook(): Boolean = notebookWindowId.isNotEmpty()

    /**
     * Opens [notebookId] in this window. The Swift session has already claimed it from the
     * coordinator, so the pages come from the one shared database connection.
     */
    fun openNotebookWindow(notebookId: String) {
        if (notebookId.isEmpty()) return
        notebookWindowId = notebookId
        openScrapbook(notebookId, reload = true)
    }

    /** Forgets the window's notebook, after its pages were saved or the notebook was deleted. */
    fun closeNotebookWindow() {
        notebookWindowId = ""
        closeScrapbook()
    }

    /**
     * Fills this window's state with the notebooks it can offer and the entries of its own
     * notebook. Only the list and the active notebook matter here: no library is shown.
     */
    fun applyNotebookWindowState(
        notebooks: List<IosStudyNotebookSnapshot>,
        entries: List<IosStudyEntrySnapshot>,
        activeId: String,
    ) {
        val open = notebooks.filter { it.deletedAt == 0L }
        val binned = notebooks.filter { it.deletedAt != 0L }
        val active = activeId.takeIf { id -> open.any { it.id == id } }
        state = applyStudyNotebooks(
            state = state,
            active = open,
            binned = binned,
            entries = entries,
            byBook = emptyMap(),
            preferredActiveId = active,
        ).update("notes.browse" to false, "notes.elsewhere" to false)
    }

    /**
     * Saves what the window's notebook is holding and waits until the database has it. The sync, a
     * backup and a restore read the store; they must not read it while a stroke is still in memory.
     */
    @Throws(Throwable::class)
    suspend fun awaitNotebookWindowWrites() {
        try {
            flushScrapbook()
            notebookHost.scrapbook.awaitWrites()
            notebookBeside?.notebookHost?.scrapbook?.awaitWrites()
        } catch (error: CancellationException) {
            throw error
        }
    }

    /** Drops unsaved changes, for a notebook deleted elsewhere: its window closes without saving. */
    fun forgetNotebookWindowNotebook() {
        val id = notebookWindowId
        notebookWindowId = ""
        if (id.isNotEmpty()) forgetScrapbook(notebookId = id)
    }

    /** The page a notebook window last showed, so the main bridge can keep it as a preference. */
    fun notebookWindowPageIndex(): Int = notebookHost.scrapbook.pageIndex

    /** How many pages the open notebook has in memory, so a sketch can go after every one of them. */
    fun scrapbookPageCount(): Int = notebookHost.scrapbook.pages.size
}

internal data class IosPdfTextBlock(
    val text: String,
    val isFigure: Boolean = false,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

internal data class PageText(
    val page: Int,
    val text: String?,
    val recognized: Boolean,
    val failed: Boolean,
    val canSelect: Boolean = false,
    val blocks: List<IosPdfTextBlock> = emptyList(),
)

/** The page of [reader]'s book as a piece of the screen: the one place either of two books side by side is drawn from. */
private fun iosBookPage(reader: FumihaIosController): @Composable (Modifier) -> Unit =
    movableContentOf { mod: Modifier -> IosBookPage(reader, mod) }

/** One book's page, drawn from its own reader: its document, its marks and its place. */
@Composable
private fun IosBookPage(reader: FumihaIosController, mod: Modifier) {
    val state = reader.state
    val platform = reader.platform
    if (state.i("r.pdf.grid", 1) > 1) {
        PdfThumbnailGrid(state, platform, reader::dispatch, mod)
    } else {
        val bookId = state.i("r.book")
        val page = state.i("r.page", 1)
        val shown = remember { arrayOfNulls<UIView>(1) }
        PageFollowsFinger(reader) { shown[0] }
        PicturedPageView(
            factory = { platform.createReaderPageView(bookId, page).also { shown[0] = it } },
            update = { view -> platform.updateReaderPageView(view, state) },
            modifier = mod.onGloballyPositioned { reader.pageOrigin = it.positionInRoot() },
        )
    }
}

@Composable
private fun FumihaIosAppRoot(
    controller: FumihaIosController,
    platform: FumihaIosPlatform,
) {
    // With two books side by side the screen is drawn from the one touched last; the first reader
    // keeps the library, the notebooks and how the two pages are laid.
    val front = controller.front
    val state = controller.frontState()
    // A notebook opened over the pages is the touched book's own; beside the book it is the first reader's.
    val notebookReader = if (front !== controller && front.state.b("r.scrap.full")) front else controller
    // Whether the screen is in its dark appearance, and the ground the whole app is read on: what the
    // reader chose for the page is the paper of the library and the notebooks too.
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val ground = state.readingBackground()
    val groundTablet = io.github.zaryob.fumiha.core.ui.tabletLayout()
    androidx.compose.runtime.DisposableEffect(systemDark, ground, groundTablet) {
        io.github.zaryob.fumiha.state.SystemAppearance.dark = systemDark
        io.github.zaryob.fumiha.core.ui.useGround(ground, groundTablet)
        onDispose { }
    }
    // The tour draws over the app on its own state; all it leaves behind is its sample book.
    var tourOpen by remember { mutableStateOf(false) }
    var tourLeaving by remember { mutableStateOf(false) }
    val tourScope = androidx.compose.runtime.rememberCoroutineScope()
    // While the sample book is the only one, the library's page says what is marked in it, as it is then.
    val onlySample = controller.state.books.singleOrNull()?.takeIf { it.sample && controller.state.s("screen") == "library" }?.id
    LaunchedEffect(onlySample) {
        val shelf = onlySample?.let(platform::sampleShelf) ?: return@LaunchedEffect
        controller.replaceState(controller.state.update("lib.sample" to shelf))
    }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val covers = remember(controller.coverRevision, platform) {
        CatalogCovers(controller.coverRevision) { id ->
            withContext(Dispatchers.Default) {
                platform.loadCoverBytes(id)?.let(::decodeCoverBitmap)
            }
        }
    }
    val readerCovers = remember(covers) { io.github.zaryob.fumiha.reader.ReaderCoverLoader(covers.revision, covers.load) }
    // A phone's contents show the pages of a book of fixed pages small.
    val pagePictures = remember(platform) {
        io.github.zaryob.fumiha.reader.ReaderPagePictures { book, page ->
            withContext(Dispatchers.Default) { platform.loadPageThumbnailBytes(book, page)?.let(::decodeCoverBitmap) }
        }
    }
    val profilePhoto = remember(platform) {
        ProfilePhotoLoader { name ->
            withContext(Dispatchers.Default) {
                platform.loadProfilePhotoBytes(name)?.let(::decodeCoverBitmap)
            }
        }
    }
    // One Pencil hover per window: a second window on an iPad must not draw the first one's hover.
    val pencilHover = remember { PencilHoverState() }
    val pageViews = remember(platform) { IosPageViews(platform) }
    // The one pen a book and a notebook beside it share; its bar lives in the notebook.
    val notebookPenLink = remember { io.github.zaryob.fumiha.reader.NotebookPenLink() }
    // Its bar is still open after the two pages are laid out again for a turned or resized window.
    io.github.zaryob.fumiha.reader.NotebookPenBarLasts(
        io.github.zaryob.fumiha.reader.notebookPlace(
            if (notebookReader === front) state else controller.state,
            io.github.zaryob.fumiha.core.ui.LocalWindowLayout.current.threePanels,
        ),
        controller.notebookHost.scrapbook, front.notebookHost.scrapbook, controller.notebookBeside?.notebookHost?.scrapbook,
        onLeave = { io.github.zaryob.fumiha.reader.penAfterNotebook(front.currentState())?.let(front::dispatch) },
    )
    // No iPhone or iPad has an e-ink screen.
    io.github.zaryob.fumiha.core.ui.useLook(eInk = false)
    val phone = isPhoneScreen()
    val awaited = phone && pageAwaited(controller, state)
    // A large book takes a while to be read. Until then the screen it was asked from stays as it is, under its cover.
    val opening = controller.openingBook.takeIf { it != 0 }?.let { state.update("r.book" to it) }
    // On a phone the page's own ground goes on under the clock and behind the home bar.
    val readerShown = phone && state.s("screen") == "reader" && !state.b("r.scrap.full")
    // On an iPad the strip under the clock is the reader's paper, which is dark under a night page.
    val darkStrip = !phone && state.s("screen") == "reader" && state.isNightMode()
    PhoneStatusText(light = darkStrip || phone && if (opening != null) openingIsDark(opening) else (awaited && openingIsDark(state) || !awaited && readerShown && state.isNightMode()))
    val screen = if (phone) phoneScreen() else null
    PrototypeTheme(
        labels = state.b("labels"),
        leftHand = state.leftHand,
        // The library's one quiet way in; nothing else can start the tour.
        dispatch = { action -> if (action == "tour") { tourLeaving = false; tourOpen = true } else controller.front.dispatch(action) },
        motion = io.github.zaryob.fumiha.core.ui.motionAllowed(eInk = false, reduceMotion = state.b("opt.reduceMotion")),
    ) {
        Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            io.github.zaryob.fumiha.core.ui.LocalScreenEdges provides (screen?.edges ?: io.github.zaryob.fumiha.core.ui.ScreenEdges()),
            io.github.zaryob.fumiha.reader.LocalReaderCover provides readerCovers,
            io.github.zaryob.fumiha.reader.LocalReaderPagePictures provides pagePictures,
            LocalPencilHover provides pencilHover,
            io.github.zaryob.fumiha.reader.LocalPageTurnsItself provides true,
            io.github.zaryob.fumiha.reader.LocalPageViews provides pageViews,
            io.github.zaryob.fumiha.core.ui.LocalInnerBacks provides controller.innerBacks,
            io.github.zaryob.fumiha.reader.LocalPenOnlyDrawing provides io.github.zaryob.fumiha.reader.rememberPencilOnlyDrawing(),
            io.github.zaryob.fumiha.reader.LocalNotebookPen provides notebookPenLink,
            LocalCatalogCovers provides covers,
            LocalProfilePhoto provides profilePhoto,
            io.github.zaryob.fumiha.core.ui.LocalBackSwipe provides controller.backSwipe,
            LocalNotebookPane provides { mod, placement ->
                val besideNotebook = controller.notebookBeside
                val beneath = io.github.zaryob.fumiha.library.LocalStateBeneath.current
                if (beneath != null) ScrapbookPane(notebookReader.notebookHost, beneath, placement, mod, {})
                // Two notebooks side by side are drawn each from its own reader.
                else if (placement == "full" && besideNotebook != null) {
                    io.github.zaryob.fumiha.reader.NotebookPair(
                        io.github.zaryob.fumiha.reader.NotebookSide(controller.notebookHost, controller.notebookFirstState()) { action ->
                            controller.notebookTouched(second = false)
                            controller.dispatchToNotebook(second = false, action)
                        },
                        io.github.zaryob.fumiha.reader.NotebookSide(besideNotebook.notebookHost, controller.notebookPairState()) { action ->
                            controller.notebookTouched(second = true)
                            controller.dispatchToNotebook(second = true, action)
                        },
                        secondFront = controller.notebookBesideFront,
                        onTouched = controller::notebookTouched,
                        modifier = mod,
                    )
                } else ScrapbookPane(
                    notebookReader.notebookHost, if (notebookReader === front) state else controller.state, placement, mod,
                    notebookReader::dispatch,
                    canOpenWindow = controller.canOpenNotebookWindow,
                )
            },
            LocalCustomTemplateImageBitmap provides { id ->
                notebookReader.notebookHost.customTemplateBitmap(id)
            },
            LocalMarkSnapper provides { samples, tool ->
                snapPdfMarkSamples(
                    samples = samples,
                    tool = tool,
                    layout = front.platform.currentPdfTextLayout(state.i("r.book"), state.i("r.page", 1)),
                )
            },
        ) {
            // The Apple Pencil's double tap and squeeze follow the system preference and reach the
            // same pen state in the reader and in a notebook.
            PencilInteractionHost(enabled = state.s("screen") == "reader", hoverState = pencilHover) { action ->
                when (action) {
                    PENCIL_ACTION_SWITCH_ERASER, PENCIL_ACTION_SWITCH_PREVIOUS -> {
                        val target = pencilToolForAction(action, state.s("r.pen.tool"), state.s("r.pen.previous"))
                        if (target != null) front.dispatch("penTool:$target")
                    }
                    PENCIL_ACTION_SHOW_COLOR_PALETTE, PENCIL_ACTION_SHOW_CONTEXTUAL_PALETTE ->
                        front.dispatch("penPalette")
                    PENCIL_ACTION_SHOW_INK_ATTRIBUTES -> front.dispatch("penAttributes")
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .pageGround(if (readerShown) state.pagePaper() else Paper, ofPage = readerShown)
                    .windowInsetsPadding(screen?.insets ?: WindowInsets.safeDrawing)
                    .onGloballyPositioned { rootOrigin = it.positionInRoot() }
                    .onSizeChanged { controller.updateOrientation(it.width > it.height) },
            ) {
                when (state.s("screen")) {
                    "reader", "zones", "qbset" -> {
                        // Each book's page is drawn by its own reader and goes with it wherever the
                        // layout puts it: alone, in a half, in the other half or under another menu.
                        // The page's view, and the chapter laid out in it, is never made a second
                        // time, so a pane whose book is open does not stand empty while it loads again.
                        val second = controller.beside
                        val other = second?.let { if (controller.besideFront) controller else it }
                        val firstPage = remember(controller) { iosBookPage(controller) }
                        val secondPage = remember(second) { second?.let(::iosBookPage) }
                        val frontPage = if (front === controller) firstPage else secondPage ?: firstPage
                        val otherPage = if (other == null) null else if (other === controller) firstPage else secondPage
                        PrototypeReader(
                            state = state,
                            modifier = Modifier.fillMaxSize(),
                            comparisonContent = { mod ->
                                val own = controller.state
                                val compareBook = own.i("r.compare.book")
                                val comparePage = own.i("r.compare.page", 1)
                                val bg = own.readingBackground()
                                Box(mod) {
                                    PicturedPageView(
                                        factory = { platform.createComparisonPageView() },
                                        update = { view -> platform.updateComparisonPageView(view, compareBook, comparePage, bg) },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // The page's handwriting, and the pen on it, once the view has said where its paper lies.
                                    val paper = (own.value("r.compare.paper") as? InkProjection)
                                        ?.takeIf { own.i("r.compare.paperPage") == comparePage }
                                    if (paper != null) {
                                        io.github.zaryob.fumiha.reader.SidePageInk(own, paper, Modifier.fillMaxSize())
                                    }
                                }
                            },
                            pageContent = frontPage,
                            companion = if (other != null && otherPage != null) {
                                io.github.zaryob.fumiha.reader.ReaderCompanion(
                                    other.state, other::dispatch, otherPage,
                                    snapMark = { samples, tool ->
                                        snapPdfMarkSamples(
                                            samples = samples, tool = tool,
                                            layout = other.platform.currentPdfTextLayout(other.state.i("r.book"), other.state.i("r.page", 1)),
                                        )
                                    },
                                )
                            } else null,
                        )
                    }
                    else -> PrototypeLibrary(state = state, modifier = Modifier.fillMaxSize(), supportedFormats = "PDF · EPUB · CBZ · CBR · TXT · FB2 · MOBI · DJVU")
                }
                // Until its first page is drawn a flowing book is an empty sheet: its cover stands there with the way out.
                if (opening != null) CompositionLocalProvider(io.github.zaryob.fumiha.core.ui.LocalDispatch provides { controller.giveUpOpening() }) {
                    io.github.zaryob.fumiha.reader.OpeningScreen(opening, Modifier.consumeBackgroundTaps())
                } else if (awaited) io.github.zaryob.fumiha.reader.OpeningScreen(state, Modifier.consumeBackgroundTaps())
                io.github.zaryob.fumiha.library.BookOpeningOverlay(state)
                io.github.zaryob.fumiha.library.NearbyReceiveDialog(state)
                io.github.zaryob.fumiha.library.SyncOfferDialog(state, controller.syncOfferGate)
                front.voices?.let {
                    DeviceVoicesPage(
                        voices = it,
                        selected = state.s("r.tool.voice"),
                        dispatch = front::dispatch,
                        beforeVoices = { item { SharedOwnNamesSection(state, front::dispatch) } },
                    )
                }
                front.bookMap?.let { SharedBookMap(it, front::dispatch) }
                front.ocr?.let { io.github.zaryob.fumiha.reader.TabletBookCloth(front.state) { PdfOcrView(it, front::dispatch) } }
                front.pageText?.let { pageText ->
                    val hasFigures = pageText.blocks.any { it.isFigure }
                    PdfTextDialog(
                        page = pageText.page,
                        pages = state.document.pages,
                        fontSize = front.textSize,
                        text = pageText.text,
                        recognized = pageText.recognized,
                        failed = pageText.failed,
                        dispatch = front::dispatch,
                        canSelect = pageText.canSelect,
                        figures = if (!hasFigures) null else {
                            {
                                SelectionContainer {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(pageText.blocks) { block ->
                                            if (!block.isFigure) {
                                                ReflowedText(block.text, front.textSize)
                                            } else {
                                                val figureBytes by produceState<ImageBitmap?>(
                                                    null,
                                                    pageText.page,
                                                    block.left,
                                                    block.top,
                                                    block.right,
                                                    block.bottom,
                                                ) {
                                                    value = withContext(Dispatchers.Default) {
                                                        front.platform.loadPdfFigureBytes(
                                                            pageText.page,
                                                            block.left,
                                                            block.top,
                                                            block.right,
                                                            block.bottom,
                                                        )?.let(::decodeCoverBitmap)
                                                    }
                                                }
                                                PdfFigureBox(
                                                    aspectRatio = block.width / block.height,
                                                    bitmap = figureBytes,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
                val endHeld = front.selectionDragging && state.s("r.tool.mode") in listOf("selection", "annotation")
                io.github.zaryob.fumiha.reader.ToolSheets(state, held = endHeld) {
                    if (state.s("r.tool.mode").isNotEmpty()) {
                        val handles = front.handles?.takeIf { state.s("r.tool.mode") == "selection" }
                        val origin = front.pageOrigin - rootOrigin
                        val dragQuote = remember(
                            state.s("r.tool.mode"),
                            state.s("r.tool.text"),
                            state.s("r.tool.id"),
                            state.s("r.split"),
                            state.b("r.scrap.full"),
                            state.i("r.book"),
                            state.i("r.page", 1),
                        ) {
                            val toolMode = state.s("r.tool.mode")
                            val rawText = state.s("r.tool.text").trim().take(1_200)
                            if (toolMode in listOf("selection", "annotation") &&
                                state.s("r.split") == "text" &&
                                !state.b("r.scrap.full") &&
                                rawText.isNotEmpty()
                            ) {
                                val activeUiBook = state.i("r.book")
                                val book = state.books.firstOrNull { it.id == activeUiBook }
                                val pg = state.i("r.page", 1).coerceAtLeast(1)
                                ScrapItem(
                                    id = state.s("r.tool.id").ifEmpty { "selection" },
                                    kind = "quote",
                                    x = 0f,
                                    y = 0f,
                                    w = if (rawText.length > 330) 880f else 460f,
                                    text = rawText,
                                    bookKey = front.activeBookKey,
                                    bookTitle = book?.t ?: state.s("r.title"),
                                    page = pg,
                                    pageLabel = if (state.b("r.epub")) "${state.shownPage}" else "s. $pg",
                                )
                            } else null
                        }
                        // The page tells where its words lie in points; the screen is laid out in pixels.
                        val perPoint = androidx.compose.ui.platform.LocalDensity.current.density
                        if (!endHeld) SharedReaderToolDialog(
                            state = state,
                            dispatch = front::dispatch,
                            selectionTopPx = handles?.let { origin.y + it.start.y - it.firstHeight }
                                ?: front.flowSelectionTop?.let { origin.y + it * perPoint },
                            selectionBottomPx = handles?.let { origin.y + it.end.y }
                                ?: front.flowSelectionBottom?.let { origin.y + it * perPoint },
                            // A flowing page keeps the page's own selection handles under the tools, so
                            // the screen must not swallow the touches that drag them.
                            dismissOnBackgroundTap = !state.b("r.epub"),
                            dragHandle = dragQuote?.let { quote ->
                                {
                                    ScrapbookDragHandle(
                                        notebookReader.notebookHost.scrapbook,
                                        quote,
                                        onClick = { front.dispatch("scrapAdd:split") },
                                        onDrop = { front.dispatch("dismissTool") },
                                    )
                                }
                            },
                        )
                        if (handles != null) {
                            PdfHandle(front, origin, handles.start, handles.firstHeight, start = true)
                            PdfHandle(front, origin, handles.end, handles.lastHeight, start = false)
                        }
                    }
                }
                if (controller.calibreState.visible) {
                    val calibre = controller.calibreState
                    SharedCalibreCatalogDialog(
                        state = calibre,
                        onAddressChange = { controller.calibreState = calibre.copy(address = it) },
                        onUsernameChange = { controller.calibreState = calibre.copy(username = it) },
                        onPasswordChange = { controller.calibreState = calibre.copy(password = it) },
                        onConnect = { controller.dispatch("calibreConnect") },
                        onSearch = { query -> controller.dispatch("calibreSearch:$query") },
                        onLoad = { url -> controller.dispatch("calibreLoad:$url") },
                        onDownload = { entry, item ->
                            val row = calibre.feed?.entries?.indexOf(entry) ?: -1
                            controller.dispatch("calibreDownload:$row:${entry.downloads.indexOf(item)}")
                        },
                        onBack = { controller.dispatch("calibreBack") },
                        onClose = { controller.dispatch("calibreClose") },
                    )
                }
                val exportedUri = state.s("exportedFileUri")
                if (exportedUri.isNotEmpty()) {
                    val exportedName = state.s("exportedFileName").ifEmpty { exportedUri }
                    ExportedFileNotice(
                        state,
                        fileName = exportedName,
                        onOpen = { front.dispatch("openExportedFile") },
                        onDismiss = { front.dispatch("set:exportedFileUri:") },
                    )
                }
            }
        }
        if (tourOpen) CompositionLocalProvider(io.github.zaryob.fumiha.core.ui.LocalInnerBacks provides controller.innerBacks) {
            io.github.zaryob.fumiha.core.ui.InnerBackHandler { tourLeaving = true }
            Box(Modifier.fillMaxSize().background(Paper)) {
                DemoTourScreen(
                    onClose = { addBook, sample ->
                        tourOpen = false
                        if (sample != null) tourScope.launch { sampleBookPath(sample.language)?.let { platform.keepSampleBook(it, sample) } }
                        if (addBook) controller.dispatch("catalog:openFile")
                    },
                    // The sample page is set by the reader's own flowing page, with the person's
                    // reading settings, read once and never written back.
                    page = { page, pageModifier -> TourBookPage(page, platform, pageModifier) },
                    reading = state,
                    library = { tourState, libraryModifier ->
                        PrototypeLibrary(
                            state = tourState,
                            modifier = libraryModifier,
                            supportedFormats = "PDF · EPUB · CBZ · CBR · TXT · FB2 · MOBI · DJVU",
                        )
                    },
                    leaving = tourLeaving,
                )
            }
        }
        }
    }
}

/** Lays the sample book's file in a folder of its own among the temporary files, for the library to take; null when it cannot be written. */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private suspend fun sampleBookPath(language: String): String? = withContext(Dispatchers.Default) {
    val bytes = io.github.zaryob.fumiha.reader.sampleBookFile(language)
    val folder = platform.Foundation.NSTemporaryDirectory() + "sample-" + platform.Foundation.NSUUID().UUIDString
    platform.Foundation.NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
    val file = platform.posix.fopen("$folder/${io.github.zaryob.fumiha.data.SAMPLE_BOOK_FILE}", "wb") ?: return@withContext null
    val written = bytes.usePinned { platform.posix.fwrite(it.addressOf(0), 1u, bytes.size.toULong(), file) }
    val closed = platform.posix.fclose(file) == 0
    "$folder/${io.github.zaryob.fumiha.data.SAMPLE_BOOK_FILE}".takeIf { closed && written == bytes.size.toULong() }
}

/** What the pen does to a page: after one of these, undoing belongs to the page it was done on. */
private val INK_WRITES = setOf("ink", "inkFill", "inkTextCommit", "eraseink", "eraseInkAt", "eraseInkBatch", "eraseInkCarried", "inkCopy", "clearink")

/** What puts new strokes on a page. */
private val INK_WRITTEN = setOf("ink", "inkFill", "inkTextCommit", "inkCopy")

internal data class PdfHandles(val start: Offset, val firstHeight: Float, val end: Offset, val lastHeight: Float)

/** Keep the hit targets above the menu's dismissal surface. Deltas stay relative to the
 * original text edge even as PDFKit snaps the visible handle to the nearest character. */
@Composable
private fun PdfHandle(controller: FumihaIosController, origin: Offset, edge: Offset, height: Float, start: Boolean) {
    val direction = if (start) -1f else 1f
    val side = if (start) "start" else "end"
    val anchor by rememberUpdatedState(edge - Offset(0f, direction * height / 2f))
    Canvas(
        Modifier.offset {
            val center = origin + edge + Offset(0f, direction * 6.dp.toPx())
            IntOffset(center.x.roundToInt() - 22.dp.roundToPx(), center.y.roundToInt() - 22.dp.roundToPx())
        }.size(44.dp).testTag("pdf-handle-$side").pointerInput(controller, side) {
            var point = Offset.Zero
            detectDragGestures(
                onDragStart = { point = anchor; controller.selectionDragging = true },
                onDragEnd = { controller.selectionDragging = false },
                onDragCancel = { controller.selectionDragging = false },
            ) { change, delta ->
                change.consume()
                point += delta
                controller.dispatch("reader:adjust:$side:${point.x}:${point.y}")
            }
        },
    ) {
        val blue = Color(0xFF007AFF)
        drawLine(blue, center, center - Offset(0f, direction * (height + 6.dp.toPx())), 2.dp.toPx())
        drawCircle(blue, radius = 6.dp.toPx())
    }
}

private fun decodeCoverBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

fun initialIosState(): UiState = initialCatalogState()
    // Until the library is read nothing says that it is empty.
    .withCatalog(emptyList(), CatalogView(loading = true, appVersion = "1.0", removeDeletesBook = true, supportsVolumeKeys = false))
    // Each of two notebooks side by side has a reader of its own here, so they are offered.
    .update("screen" to "library", "lib.view" to "cover", "r.quick" to false, "notes.pairs" to true)

fun applyCatalogSnapshot(
    state: UiState,
    books: List<DemoBook>,
    shelves: List<DemoShelf>,
    recent: List<DemoBook>,
    loading: Boolean,
    appVersion: String,
    sources: List<io.github.zaryob.fumiha.state.CatalogSource> = emptyList(),
    elsewhere: List<DemoBook> = emptyList(),
    finishedElsewhere: Int = 0,
): UiState = state.withCatalog(
    books = books,
    catalog = CatalogView(
        shelves = shelves,
        recent = recent,
        loading = loading,
        appVersion = appVersion,
        sources = sources,
        hasSources = sources.isNotEmpty(),
        supportsVolumeKeys = false,
        // Removing a book here takes it and its marks away for good, unlike Android's hide.
        removeDeletesBook = true,
        elsewhere = elsewhere,
        finishedElsewhere = finishedElsewhere,
    ),
)

fun openBookInState(
    state: UiState,
    bookId: Int,
    page: Int,
    totalPages: Int,
    bookmarks: List<Int>,
    chapters: List<DocumentChapter>,
    isReflowable: Boolean = false,
    progress: Int? = null,
): UiState {
    val safePages = totalPages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, safePages)
    val fallbackProgress = ((safePage * 100f) / safePages).toInt().coerceIn(0, 100)
    return state
        .reduce("open:$bookId")
        .withDocument(DocumentTimeline(pages = safePages, chapters = chapters, passages = emptyList()))
        .update(
            "screen" to "reader",
            "r.book" to bookId,
            "r.page" to safePage,
            "r.prev" to safePage,
            // A book opens with no place to go back to; a jump from contents makes one.
            "r.canReturn" to false,
            "r.canForward" to false,
            // The chapter count belongs to the flowing view and is written when it reports.
            "r.part" to 0,
            "r.parts" to 0,
            "r.scr.counts" to null, "r.scr.starts" to null, "r.scr.file" to 0,
            "r.bms" to bookmarks,
            "r.progress" to (progress?.coerceIn(0, 100) ?: fallbackProgress),
            "r.ink" to null, "r.inkJoined" to null, IosEpubInk.ELSEWHERE to null, CARRIED_INK_PATH to null, CARRIED_INK_SHEET_SHOWN to null, "r.splitInk" to null, "r.inkHistory" to null,
            "r.undoInk" to null, "r.redoInk" to null, "r.undoSplitInk" to null, "r.redoSplitInk" to null,
            "r.split" to null, "r.pen.on" to false, "r.inkPage" to 0, "r.inkSheet" to 0, "r.inkProjection" to null, "r.pos.lone" to false,
            "r.loading" to false,
            "r.err" to false,
            "r.menu" to false,
            "r.panel" to null,
            "r.tool.mode" to "", "r.tool.id" to "", "r.tool.text" to "", "r.tool.note" to "",
            "r.tool.ink" to null, "r.tool.undo" to null, "r.pdf.select" to false,
            "r.epub" to isReflowable,
            "r.part" to 0, "r.parts" to 0, "r.scr.counts" to null, "r.scr.starts" to null, "r.scr.file" to 0,
            "r.searchSupported" to true,
            // A mark that is there already can be read aloud from as chosen words can, before any were chosen.
            "r.ttsHere" to true,
            "r.ttsSupported" to true,
            "r.find" to "",
            "r.search.scope" to "content",
            "r.search.results" to emptyList<ReaderResult>(),
            "r.search.status" to "",
        )
}

fun updatePageInState(
    state: UiState,
    page: Int,
    bookmarks: List<Int>? = null,
    progress: Int? = null,
): UiState {
    val total = state.document.pages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, total)
    val fallbackProgress = ((safePage * 100f) / total).toInt().coerceIn(0, 100)
    val base = state.update(
        "r.page" to safePage,
        "r.progress" to (progress?.coerceIn(0, 100) ?: fallbackProgress),
    )
    return if (bookmarks != null) base.update("r.bms" to bookmarks) else base
}

fun setMessageInState(state: UiState, message: String): UiState = state.update("msg" to message)

/**
 * How many pages [action] turns, forwards or back, in a book with a page on either side. A tap spent
 * on closing a menu turns none. The book's real ends are left out so that its first and last chapter,
 * which have pages of their own, still answer.
 */
fun pageTurnOf(state: UiState, action: String): Int =
    state.withDocument(DocumentTimeline(pages = 3, chapters = emptyList(), passages = emptyList()))
        .update("r.page" to 2)
        .reduce(action)
        .i("r.page") - 2

/**
 * The reader with the page of a book that would not open: which file it was and the ways on. The
 * book is no tab and nothing of it is kept; back leads to where it was opened from.
 */
fun openFailedInState(state: UiState, bookId: Int, filename: String): UiState {
    val from = state.s("screen")
    val stack = (state.value("stack") as? List<*>).orEmpty()
    return state.update(
        "screen" to "reader",
        "stack" to if (from == "reader" || from.isEmpty()) stack else stack + from,
        "sheet" to null,
        "r.book" to bookId,
        "r.filename" to filename,
        "r.loading" to false,
        "r.err" to true,
        // Why it would not open is known only in words no reader chose; the page says what may be tried.
        "r.errPlain" to true,
        "r.menu" to false,
        "r.panel" to null,
        "r.exitConfirm" to false,
        "msg" to "",
    )
}

fun applyReadingStats(
    state: UiState,
    todayMillis: Long,
    daysMillis: List<Long>,
    totalMillis: Long,
    booksMillis: Map<Int, Long>,
    todayBooksMillis: Map<Int, Long>,
    weekBooksMillis: Map<Int, Long>,
): UiState = state.update(
    "readingStats" to CatalogReadingStats(todayMillis, daysMillis, totalMillis, booksMillis, todayBooksMillis, weekBooksMillis),
)

/** The pace of a book for the iPhone's own store; [units] of 0 and [usual] of 0 say there are none. */
fun paceOfBook(readMillis: Long, visited: List<Int>, slots: Int, units: Int, usual: Long): io.github.zaryob.fumiha.state.BookPace? =
    io.github.zaryob.fumiha.state.bookPace(readMillis, visited.sorted().toIntArray(), slots, units.takeIf { it > 0 }, usual.takeIf { it > 0 })

/** A picture of the handwriting on the page in sight, for the page as it is turned; the writing is held back until [pageInkRelease]. */
fun pageInkTake(): platform.Foundation.NSData? = io.github.zaryob.fumiha.reader.PageInkPicture.take()

/** Where that picture lies in the window, in pixels: left, top, width, height. */
fun pageInkFrame(): List<Double> = io.github.zaryob.fumiha.reader.PageInkPicture.frame()

/** The turned page has left: the writing is drawn again. */
fun pageInkRelease() = io.github.zaryob.fumiha.reader.PageInkPicture.release()

/** The circle a page's new colour spreads in, for the page's own view; see [io.github.zaryob.fumiha.reader.SystemPageSpread.circle]. */
fun pageColourCircle(): List<Double> = io.github.zaryob.fumiha.reader.SystemPageSpread.circle()

/** A picture of the page in its old colour lies over it. */
fun pageColourHeld() = io.github.zaryob.fumiha.reader.SystemPageSpread.held()

/** That picture has begun to open on the new colour. */
fun pageColourBegun() = io.github.zaryob.fumiha.reader.SystemPageSpread.begun()

/** That picture is gone. */
fun pageColourGone() = io.github.zaryob.fumiha.reader.SystemPageSpread.gone()

/** How much of a new mark is on the page once [at] of its time has passed, both from 0 to 1. */
fun markSweptShare(at: Double): Double = io.github.zaryob.fumiha.core.ui.markSwept(at.toFloat()).toDouble()

/** Which shares of the line under the sentence before, and of the one under this sentence, are there: from, to, from, to. */
fun spokenLineShares(at: Double, both: Boolean, ahead: Boolean): List<Double> =
    io.github.zaryob.fumiha.core.ui.lineFlow(at.toFloat(), both, ahead).let {
        listOf(it.old.start, it.old.endInclusive, it.now.start, it.now.endInclusive).map(Float::toDouble)
    }

/** [finish] makes the marks that the app's own pages are still drawing whole, before a picture is taken of a page. */
fun finishSweepsWith(finish: () -> Unit) {
    io.github.zaryob.fumiha.core.ui.PageSweeps.finishElsewhere = finish
}

/** The number the foot line shows for the page [state] is at. */
fun shownPageNumber(state: UiState): Int = state.screenPage

fun updateFieldsInState(state: UiState, updates: Map<String, Any?>): UiState =
    state.update(*updates.entries.map { it.key to it.value }.toTypedArray())

data class IosStudyNotebookSnapshot(
    val id: String,
    val title: String,
    val template: String,
    val count: Int,
    val book: Int,
    val bookTitle: String,
    val updatedAt: Long,
    val cover: String,
    val deletedAt: Long,
    /** How many pages it has; 0 where that is not told. */
    val pages: Int,
) {
    constructor(
        id: String, title: String, template: String, count: Int, book: Int, bookTitle: String, updatedAt: Long, cover: String, deletedAt: Long,
    ) : this(id, title, template, count, book, bookTitle, updatedAt, cover, deletedAt, pages = 0)
}

data class IosStudyEntrySnapshot(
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
    val location: String,
    val inkPayload: String,
)

fun applyStudyNotebooks(
    state: UiState,
    active: List<IosStudyNotebookSnapshot>,
    binned: List<IosStudyNotebookSnapshot>,
    entries: List<IosStudyEntrySnapshot>,
    byBook: Map<String, String>,
    preferredActiveId: String? = null,
): UiState {
    fun mapNotebook(nb: IosStudyNotebookSnapshot) = mapOf<String, Any?>(
        "id" to nb.id,
        "title" to nb.title,
        "template" to nb.template.ifEmpty { "dot" },
        "count" to nb.count,
        "book" to nb.book,
        "bookTitle" to nb.bookTitle,
        "updated" to nb.updatedAt,
        "cover" to nb.cover,
        "deleted" to nb.deletedAt,
        "pages" to nb.pages,
    )
    fun mapEntry(entry: IosStudyEntrySnapshot) = mapOf<String, Any?>(
        "id" to entry.id,
        "noteId" to entry.noteId,
        "kind" to entry.kind.ifEmpty { "text" },
        "body" to entry.body,
        "quote" to entry.quote,
        "bookId" to entry.bookId,
        "bookKey" to entry.bookKey,
        "bookTitle" to entry.bookTitle,
        "page" to entry.page,
        "citation" to entry.citation,
        "location" to entry.location,
        "ink" to decodeStudyInk(entry.inkPayload).map { it.inkFields() },
    )
    val resolvedActiveId = preferredActiveId?.takeIf { id -> active.any { it.id == id } }
        ?: state.s("notes.active").takeIf { id -> active.any { it.id == id } }
        ?: active.firstOrNull()?.id.orEmpty()
    val resolvedTemplate = active.firstOrNull { it.id == resolvedActiveId }?.template?.ifEmpty { "dot" } ?: "dot"
    return state.update(
        "notes.list" to active.map(::mapNotebook),
        "notes.bin" to binned.map(::mapNotebook),
        "notes.entries" to entries.map(::mapEntry),
        "notes.byBook" to byBook,
        "notes.active" to resolvedActiveId,
        "notes.template" to resolvedTemplate,
    )
}

fun encodeLiveInkForStudy(state: UiState, prefix: String): String {
    val strokes = if (prefix == "note") state.noteCardInk() else state.liveNoteInk()
    return encodeStudyInk(strokes)
}

@Composable
private fun PdfThumbnailGrid(
    state: UiState,
    platform: FumihaIosPlatform,
    dispatch: (String) -> Unit,
    modifier: Modifier,
) {
    val grid = state.i("r.pdf.grid", 4)
    val columns = if (grid == 4) 2 else 3
    val bookId = state.i("r.book")
    val totalPages = state.document.pages.coerceAtLeast(1)
    val currentPage = state.i("r.page", 1).coerceIn(1, totalPages)
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = (currentPage - 1).coerceAtLeast(0))
    val target = state.i("r.pdf.previewTarget")

    LaunchedEffect(target, totalPages) {
        if (target in 1..totalPages) {
            gridState.scrollToItem(target - 1)
            dispatch("pdfPreviewArrived:$target")
        }
    }

    // A tablet's pages stand under a heading with the column buttons and a page number to go to; a phone keeps the one way back.
    val tablet = io.github.zaryob.fumiha.core.ui.tabletLayout()
    val focus = state.i("r.pdf.previewFocus")
    val inView by remember(gridState) {
        derivedStateOf { gridState.layoutInfo.visibleItemsInfo.map { it.index + 1 } }
    }
    Column(
        modifier.fillMaxSize().background(if (tablet) Paper else PaperTint)
            .then(if (tablet) Modifier.imePadding().padding(start = 12.dp, top = 12.dp, end = 12.dp) else Modifier),
        verticalArrangement = Arrangement.spacedBy(if (tablet) 8.dp else 0.dp),
    ) {
    if (tablet) {
        PageBrowserHead(columns, inView.minOrNull() ?: currentPage, inView.maxOrNull() ?: currentPage, totalPages,
            close = "previewJump:$currentPage", dispatch = dispatch)
    } else {
    // The way back to the page the grid was opened from; choosing a page was the only way out of it.
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(Paper).bottomRule(1.dp)
            .clickable(role = androidx.compose.ui.semantics.Role.Button) { dispatch("previewJump:$currentPage") }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("‹", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(tr("Geri"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = if (tablet) PaddingValues(bottom = 12.dp) else PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(if (tablet) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (tablet) 8.dp else 12.dp),
    ) {
        items(totalPages, key = { it + 1 }) { index ->
            val pageNumber = index + 1
            val isCurrent = pageNumber == currentPage
            // The page a number was typed for stands in a heavy black frame until one is chosen.
            val sought = tablet && pageNumber == focus
            val bitmap by produceState<ImageBitmap?>(initialValue = null, bookId, pageNumber) {
                value = withContext(Dispatchers.Default) {
                    platform.loadPageThumbnailBytes(bookId, pageNumber)?.let(::decodeCoverBitmap)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaperLift)
                    .border(
                        if (sought) 4.dp else if (isCurrent) 2.dp else 1.dp,
                        when {
                            sought -> Ink
                            tablet -> if (isCurrent) HairlineStrong else Hairline
                            isCurrent -> Ink
                            else -> InkSecondary.copy(alpha = 0.25f)
                        },
                    )
                    .clickable { dispatch("previewJump:$pageNumber") }
                    .padding(if (tablet) 4.dp else 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().aspectRatio(if (tablet) 0.75f else 0.72f).background(Paper),
                    contentAlignment = Alignment.Center,
                ) {
                    val img = bitmap
                    if (img != null) {
                        Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    } else {
                        Text("$pageNumber", color = InkSecondary, fontSize = 13.sp)
                    }
                }
                if (tablet) {
                    Text(
                        pageBrowserPageName(pageNumber),
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
                        color = Ink, fontSize = 14.sp,
                        fontWeight = if (sought || isCurrent) FontWeight.Bold else FontWeight.Normal,
                    )
                } else {
                    Text(
                        "$pageNumber",
                        color = if (isCurrent) Ink else InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
    }
}

@Throws(io.github.zaryob.fumiha.djvu.DjvuFormatException::class)
fun openDjvuFromBytes(bytes: ByteArray): io.github.zaryob.fumiha.djvu.DjvuFile =
    io.github.zaryob.fumiha.djvu.DjvuFile(io.github.zaryob.fumiha.djvu.ByteArrayDjvuSource(bytes))

@Throws(io.github.zaryob.fumiha.comic.CompressedRarArchiveException::class, IllegalStateException::class)
fun openRarFromSource(source: io.github.zaryob.fumiha.comic.RarSource): io.github.zaryob.fumiha.comic.RarArchive =
    io.github.zaryob.fumiha.comic.RarArchive.open(source)

@Throws(io.github.zaryob.fumiha.comic.CompressedRarArchiveException::class)
fun readRarPageBytes(archive: io.github.zaryob.fumiha.comic.RarArchive, index: Int): ByteArray? =
    archive.readPageBytes(index)

fun refreshDocumentTimelineInState(
    state: UiState,
    pages: Int,
    chapters: List<DocumentChapter>,
    progress: Int? = null,
): UiState {
    val safePages = pages.coerceAtLeast(1)
    val safePage = state.i("r.page", 1).coerceIn(1, safePages)
    val fallbackProgress = ((safePage * 100f) / safePages).toInt().coerceIn(0, 100)
    return state
        .withDocument(DocumentTimeline(pages = safePages, chapters = chapters, passages = emptyList()))
        .update(
            "r.page" to safePage,
            "r.progress" to (progress?.coerceIn(0, 100) ?: fallbackProgress),
            "r.search.results" to emptyList<ReaderResult>(),
            "r.search.status" to "",
        )
}

fun customThemeSlotCount(): Int = CUSTOM_THEME_COUNT

fun customThemeName(state: UiState, slot: Int): String = state.customTheme(slot).name

fun customThemeSaved(state: UiState, slot: Int): Boolean = state.customTheme(slot).saved

fun customThemeValues(state: UiState, slot: Int): Map<String, Any?> = state.customTheme(slot).values

fun penPresetKeys(): List<String> = readerPenPresetKeys

fun makeCatalogNoteResult(
    id: String,
    book: Int,
    page: Int?,
    kind: String,
    quote: String,
    note: String,
): CatalogNoteResult {
    val resolvedKind = when (kind) {
        "underline" -> CatalogNoteKind.UNDERLINE
        "notebook" -> CatalogNoteKind.NOTEBOOK
        else -> CatalogNoteKind.HIGHLIGHT
    }
    return CatalogNoteResult(id = id, book = book, page = page, kind = resolvedKind, quote = quote, note = note)
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
fun loadTurkishOcrAutomatonFromFile(path: String): TurkishWordAutomaton? {
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val len = data.length.toInt()
    if (len <= 0 || data.bytes == null) return null
    val bytes = ByteArray(len)
    bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), data.bytes, data.length) }
    return loadTurkishWordAutomaton(bytes)
}

fun looksLikeTurkishOcr(lines: List<String>): Boolean = looksLikeTurkishOcrPage(lines)

fun repairTurkishOcrLines(lines: List<String>, automaton: TurkishWordAutomaton?): List<String> =
    lines.map { restoreTurkishOcrText(it, automaton) }

private fun IosStudyEntrySnapshot.toStudyNoteEntry(): StudyNoteEntry = StudyNoteEntry(
    id = id,
    notebookId = noteId,
    kind = kind,
    body = body,
    quote = quote,
    bookId = bookKey,
    bookTitle = bookTitle,
    page = page.takeIf { it > 0 },
    location = location.takeIf { it.isNotEmpty() },
    inkPayload = inkPayload.takeIf { it.isNotEmpty() },
    createdAt = 0L,
    sortOrder = 0,
)

internal class IosNotebookHost(
    private val scope: CoroutineScope,
    private val controller: FumihaIosController,
    private val backendProvider: () -> FumihaIosNotebookBackend?,
) : NotebookHost {
    override var notebookPreviews by mutableStateOf<Map<String, NotebookPreview>>(emptyMap())
        private set
    override var customTemplates by mutableStateOf<List<CustomPaperTemplate>>(emptyList())
        private set
    override var recentTemplates by mutableStateOf<List<String>>(emptyList())
        internal set
    override var templateBitmapRevision by mutableStateOf(0)
        private set
    override var pendingPdfTemplate by mutableStateOf<PendingPdfTemplate?>(null)
        private set
    override var pdfNotebookProgress by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** The notebook made last; empty before one was. */
    var lastMade = ""
        private set
    private var pendingCustomCallback: ((String) -> Unit)? = null
    private val fullBitmaps = mutableMapOf<String, ImageBitmap>()
    private val thumbBitmaps = mutableMapOf<String, ImageBitmap>()

    override val scrapbook: ScrapbookController = ScrapbookController(
        scope = scope,
        loadPages = { id -> backendProvider()?.loadStudyPages(id).orEmpty().map { it.page to it.payload } },
        loadLegacy = { id -> backendProvider()?.loadLegacyStudyEntries(id).orEmpty().map { it.toStudyNoteEntry() } },
        savePages = { id, pages ->
            backendProvider()?.saveStudyPages(id, pages.map { (p, payload) -> IosStudyPageSnapshot(p, payload) })
            refreshNotebookPreviews()
        },
        loadPosition = { id -> backendProvider()?.loadNotebookPagePosition(id) ?: 0 },
        savePosition = { id, page -> backendProvider()?.saveNotebookPagePosition(id, page) },
        onStorageError = { error ->
            controller.state = setMessageInState(controller.state, error.message ?: "Defter kaydedilemedi.")
        },
        onPlaced = { noteId, pageIdx, item ->
            val title = controller.state.studyNotebooks().firstOrNull { it.id == noteId }?.title.orEmpty()
            controller.state = controller.state.update(
                "r.scrapToast" to mapOf(
                    "noteId" to noteId,
                    "noteTitle" to title,
                    "page" to pageIdx,
                    "itemId" to item.id,
                ),
            )
            backendProvider()?.onScrapQuotePlaced(noteId, pageIdx, item.id)
        },
        onPagesRearranged = { _ -> refreshNotebookPreviews() },
    )

    fun refreshNotebookPreviews() {
        val backend = backendProvider() ?: return
        val pagesById = backend.loadAllStudyPages().associate { entry ->
            entry.notebookId to entry.pages.map { it.page to it.payload }
        }
        val activeIds = controller.state.studyNotebooks().map { it.id }
        val previews = buildMap {
            for (id in activeIds) {
                val raw = pagesById[id].orEmpty()
                put(id, notebookPreview(decodeScrapPages(raw)))
            }
            pagesById.forEach { (id, raw) ->
                if (id !in this) put(id, notebookPreview(decodeScrapPages(raw)))
            }
        }
        notebookPreviews = previews
    }

    fun refreshCustomTemplates() {
        val backend = backendProvider() ?: return
        customTemplates = backend.listCustomTemplates()
            .filterNot { it.forPage }
            .map { CustomPaperTemplate(it.id, it.name, it.createdAt, it.forPage) }
    }

    fun customTemplateBitmap(id: String): ImageBitmap? {
        if (!isCustomTemplateId(id)) return null
        fullBitmaps[id]?.let { return it }
        val bytes = backendProvider()?.loadCustomTemplateBytes(id, thumbnail = false) ?: return null
        return decodeCoverBitmap(bytes)?.also { fullBitmaps[id] = it }
    }

    override fun customTemplateThumbnail(id: String): ImageBitmap? {
        if (!isCustomTemplateId(id)) return null
        thumbBitmaps[id]?.let { return it }
        val bytes = backendProvider()?.loadCustomTemplateBytes(id, thumbnail = true) ?: return null
        return decodeCoverBitmap(bytes)?.also { thumbBitmaps[id] = it }
    }

    private fun recordRecentTemplate(template: String) {
        val clean = template.trim()
        if (clean.isEmpty() || isCoverTemplateId(clean) || !isValidPaperTemplateId(clean)) return
        val updated = (listOf(clean) + recentTemplates.filterNot { it == clean }).take(8)
        if (updated != recentTemplates) {
            recentTemplates = updated
            backendProvider()?.saveRecentTemplates(updated)
        }
    }

    override fun createNotebook(
        title: String,
        paperTemplate: String,
        cloth: String,
        firstPages: List<ScrapPage>,
        landscape: Boolean,
    ) {
        val backend = backendProvider() ?: return
        val paper = normalizePaperTemplateId(paperTemplate)
        val firstPayloads = firstPages.map { it.encode() }
        // Made from the second of two notebooks side by side, it opens there and the first keeps its own.
        val second = controller.isPairSecond()
        val createdId = if (second) controller.askForSecond { backend.createNotebook(title, paper, cloth, firstPayloads, landscape) }
        else backend.createNotebook(title, paper, cloth, firstPayloads, landscape)
        lastMade = createdId
        recordRecentTemplate(paper)
        refreshNotebookPreviews()
        if (createdId.isNotEmpty()) {
            if (second) controller.state = controller.state.update("notes.active" to createdId)
            scrapbook.open(createdId, reload = true)
        }
    }

    override fun applyTemplateToCurrentPage(template: String?) {
        if (template != null) {
            val clean = template.trim().takeIf(::isValidPaperTemplateId) ?: return
            scrapbook.setPageTemplate(clean)
            recordRecentTemplate(clean)
        } else {
            scrapbook.setPageTemplate(null)
        }
        refreshNotebookPreviews()
    }

    override fun applyTemplateToNotebook(template: String, everyPage: Boolean) {
        val clean = template.trim().takeIf(::isValidPaperTemplateId) ?: return
        controller.dispatchNotebookTemplate(clean)
        recordRecentTemplate(clean)
        if (everyPage) {
            scrapbook.clearPageTemplates()
        }
        refreshNotebookPreviews()
    }

    override fun deleteCustomTemplate(id: String) {
        if (!isCustomTemplateId(id)) return
        if (id in recentTemplates) {
            val filtered = recentTemplates.filterNot { it == id }
            recentTemplates = filtered
            backendProvider()?.saveRecentTemplates(filtered)
        }
        fullBitmaps.remove(id)
        thumbBitmaps.remove(id)
        backendProvider()?.deleteCustomTemplate(id)
        refreshCustomTemplates()
        templateBitmapRevision++
    }

    override suspend fun renderPdfTemplateThumb(handle: String, pageIndex: Int): ImageBitmap? =
        withContext(Dispatchers.Default) {
            backendProvider()?.renderPdfTemplateThumbBytes(handle, pageIndex)?.let(::decodeCoverBitmap)
        }

    override fun confirmPdfTemplatePage(pageIndex: Int) {
        val pending = pendingPdfTemplate ?: return
        val savedCallback = pendingCustomCallback
        pendingPdfTemplate = null
        pendingCustomCallback = null
        val backend = backendProvider() ?: return
        scope.launch {
            val importedId = withContext(Dispatchers.Default) {
                backend.importPdfTemplatePage(pending.handle, pending.displayName, pageIndex)
            }
            if (!importedId.isNullOrEmpty()) {
                refreshCustomTemplates()
                templateBitmapRevision++
                savedCallback?.invoke(importedId)
            }
        }
    }

    override fun makeNotebookFromPdf(onMade: () -> Unit) {
        val pending = pendingPdfTemplate ?: return
        if (pdfNotebookProgress != null) return
        pendingPdfTemplate = null
        pendingCustomCallback = null
        val backend = backendProvider() ?: return
        val total = minOf(pending.pageCount, PDF_NOTEBOOK_MAX_PAGES)
        pdfNotebookProgress = 0 to total
        backend.importPdfPagesAsync(
            pending.handle,
            pending.displayName,
            object : IosPdfImportObserver {
                override fun onProgress(done: Int, total: Int) {
                    scope.launch {
                        if (pdfNotebookProgress != null) pdfNotebookProgress = done to total
                    }
                }

                override fun onComplete(pages: List<IosPdfPagePaperSnapshot>?) {
                    scope.launch {
                        pdfNotebookProgress = null
                        if (!pages.isNullOrEmpty()) {
                            templateBitmapRevision++
                            createNotebook(
                                title = pending.displayName,
                                paperTemplate = controller.state.noteTemplate(),
                                cloth = "",
                                firstPages = pages.map { ScrapPage(template = it.templateId, landscape = it.sideways) },
                                landscape = false,
                            )
                            onMade()
                        }
                    }
                }
            },
        )
    }

    override fun dismissPdfTemplateChoice() {
        pendingPdfTemplate = null
        pendingCustomCallback = null
    }

    override fun requestCustomTemplateImport(onImported: (String) -> Unit) {
        pendingCustomCallback = onImported
        backendProvider()?.requestCustomTemplateImport()
    }

    fun onCustomTemplateImported(templateId: String) {
        pendingPdfTemplate = null
        val callback = pendingCustomCallback
        pendingCustomCallback = null
        refreshCustomTemplates()
        templateBitmapRevision++
        callback?.invoke(templateId)
    }

    fun onPendingPdfTemplate(pending: PendingPdfTemplate) {
        pendingPdfTemplate = pending
    }

    override fun currentScrapHighlights(): List<ScrapItem> =
        backendProvider()?.currentBookHighlights().orEmpty().map { it.toScrapItem() }

    override suspend fun libraryScrapHighlights(): List<ScrapItem> = withContext(Dispatchers.Default) {
        backendProvider()?.allLibraryHighlights().orEmpty().map { it.toScrapItem() }
    }

    override fun openHighlight(item: ScrapItem) {
        backendProvider()?.openScrapSource(item.bookKey, item.bookTitle, item.page.coerceAtLeast(1), item.location)
    }

    override fun stageScrapQuote(item: ScrapItem) {
        scrapbook.finishEditing()
        scrapbook.pending = item
    }
}

fun snapPdfMarkSamples(
    samples: List<InkSample>,
    tool: String,
    layout: IosPdfTextLayoutSnapshot?,
): List<List<InkSample>> {
    val converted = layout?.takeIf { it.pageWidth > 0f && it.pageHeight > 0f }?.let { snap ->
        PdfTextLayout(
            width = snap.pageWidth.roundToInt().coerceAtLeast(1),
            height = snap.pageHeight.roundToInt().coerceAtLeast(1),
            lines = snap.lines.map { line ->
                PdfTextLine(
                    text = "",
                    bounds = PageBox(line.bounds.left, line.bounds.top, line.bounds.right, line.bounds.bottom),
                    words = line.words.map { w ->
                        PdfTextWord("", PageBox(w.left, w.top, w.right, w.bottom))
                    },
                )
            },
        )
    }
    return snapMarkToPdfTextLines(samples, tool, READER_INK_HEIGHT.toFloat(), converted)
}

fun spokenNameCandidate(selected: String): String =
    SpokenNames.named(selected)

fun spokenNameReading(name: String, languageTag: String, own: Map<String, String>): String? =
    SpokenNames(own).reading(name, languageTag)

fun applySpokenNames(text: String, languageTag: String, own: Map<String, String>): String =
    SpokenNames(own).apply(text, languageTag)

fun updateSpokenNameEntriesInState(state: UiState, own: Map<String, String>): UiState =
    state.update("r.voice.names" to own.entries.sortedBy { it.key.lowercase() }.map { it.key to it.value })

fun openRelinkInState(
    state: UiState,
    missingTitle: String,
    matchIds: List<String>,
    matchTitles: List<String>,
): UiState {
    val matches = matchIds.zip(matchTitles)
    val screen = if (state.s("screen") == "reader") "notes" else state.s("screen")
    return state.update(
        "r.loading" to false,
        "r.err" to false,
        "screen" to screen,
        "r.returnNote" to null,
        "r.tool.mode" to "relink",
        "r.tool.text" to missingTitle.trim(),
        "r.tool.relinkMatches" to matches,
    )
}

fun relinkScrapPagesPayload(
    payload: String,
    oldKey: String,
    newKey: String,
    newTitle: String,
    entryId: String,
): String? {
    val decoded = decodeScrapPage(payload)
    var changed = false
    val newItems = decoded.items.map { item ->
        val matches = item.id == entryId || (oldKey.isNotEmpty() && item.bookKey == oldKey)
        if (matches) {
            changed = true
            item.copy(bookKey = newKey, bookTitle = newTitle)
        } else item
    }
    return if (changed) decoded.copy(items = newItems).encode() else null
}
