package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.notebook.QuotePlace
import io.github.zaryob.fumiha.state.japaneseTerms
import io.github.zaryob.fumiha.state.splitTabAction
import io.github.zaryob.fumiha.state.quoteJustAdded
import io.github.zaryob.fumiha.state.quoteAddedFields
import io.github.zaryob.fumiha.state.notebookForQuotes
import io.github.zaryob.fumiha.state.choosesQuoteNotebook
import io.github.zaryob.fumiha.state.QUOTE_NOTEBOOK_NEW
import io.github.zaryob.fumiha.state.OPEN_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.MOVE_QUOTE
import io.github.zaryob.fumiha.state.CHOOSE_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.ADD_QUOTE_HERE
import io.github.zaryob.fumiha.core.ui.PageSweeps
import io.github.zaryob.fumiha.state.CHAPTER_HEAD
import io.github.zaryob.fumiha.state.backInApp
import io.github.zaryob.fumiha.state.comingBack
import io.github.zaryob.fumiha.state.movedOn
import io.github.zaryob.fumiha.state.saysWereHere
import io.github.zaryob.fumiha.state.turnTakenBack
import io.github.zaryob.fumiha.state.LINE_FLOW_MS
import io.github.zaryob.fumiha.state.PACK_WIFI
import io.github.zaryob.fumiha.state.packStates
import io.github.zaryob.fumiha.state.translationAwaits
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.REMOVED_BOOKS_MS
import io.github.zaryob.fumiha.state.puttingBack
import io.github.zaryob.fumiha.state.REMOVED_NOTEBOOK_MS
import io.github.zaryob.fumiha.state.notebookBackTime
import io.github.zaryob.fumiha.state.offeringNotebook
import io.github.zaryob.fumiha.state.puttingNotebookBack
import io.github.zaryob.fumiha.state.removedBooks
import io.github.zaryob.fumiha.state.removedNotebook
import io.github.zaryob.fumiha.state.withoutNotebookOffer
import io.github.zaryob.fumiha.state.removing
import io.github.zaryob.fumiha.state.placeOfScreen
import io.github.zaryob.fumiha.state.BOOK_FINISHED
import io.github.zaryob.fumiha.state.LastMove
import io.github.zaryob.fumiha.state.bookEnds
import io.github.zaryob.fumiha.state.moveOf
import io.github.zaryob.fumiha.state.onLastPage
import io.github.zaryob.fumiha.state.whileFinished
import io.github.zaryob.fumiha.state.withBookFinished
import io.github.zaryob.fumiha.state.BookScreens
import io.github.zaryob.fumiha.state.epubInkLinesScript
import io.github.zaryob.fumiha.state.epubInkPlacesScript
import io.github.zaryob.fumiha.boox.BooxDisplay
import io.github.zaryob.fumiha.boox.FrontLightLevel
import io.github.zaryob.fumiha.pdf.pageReadTo
import io.github.zaryob.fumiha.pdf.findText
import io.github.zaryob.fumiha.pdf.pdfViewport
import io.github.zaryob.fumiha.pdf.rect
import io.github.zaryob.fumiha.pdf.selectText
import io.github.zaryob.fumiha.pdf.selectInside
import io.github.zaryob.fumiha.pdf.wordsUnder
import io.github.zaryob.fumiha.pdf.FixedPageDocument
import io.github.zaryob.fumiha.pdf.PdfAppearance
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.PdfFrame
import io.github.zaryob.fumiha.pdf.PdfInkMark
import io.github.zaryob.fumiha.pdf.PdfOcrOptions
import io.github.zaryob.fumiha.pdf.PdfOcrPage
import io.github.zaryob.fumiha.pdf.PdfPageTextReader
import io.github.zaryob.fumiha.pdf.PdfReadingPosition
import io.github.zaryob.fumiha.pdf.PdfReflow
import io.github.zaryob.fumiha.pdf.PdfReflowState
import io.github.zaryob.fumiha.pdf.PdfSpeechSentence
import io.github.zaryob.fumiha.pdf.PdfSpreadSplit
import io.github.zaryob.fumiha.pdf.PdfTextBlock
import io.github.zaryob.fumiha.pdf.PdfTextLayout
import io.github.zaryob.fumiha.pdf.PdfTextSnapshot
import io.github.zaryob.fumiha.pdf.PdfTextWord
import io.github.zaryob.fumiha.pdf.PdfViewport
import io.github.zaryob.fumiha.pdf.READER_SEARCH_LIMIT
import io.github.zaryob.fumiha.pdf.ReadingDocument
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.pdf.defaultPdfLayout
import io.github.zaryob.fumiha.pdf.defaultPdfZoom
import io.github.zaryob.fumiha.pdf.detectColumnRegions
import io.github.zaryob.fumiha.pdf.nextVerticalStep
import io.github.zaryob.fumiha.pdf.orderPdfText
import io.github.zaryob.fumiha.pdf.parseEpubCircleHighlightStrokes
import io.github.zaryob.fumiha.pdf.recognizedPages
import io.github.zaryob.fumiha.pdf.snapCircleToPdfTextLines
import io.github.zaryob.fumiha.pdf.snapMarkToPdfTextLines
import io.github.zaryob.fumiha.pdf.writeInkPdf
import io.github.zaryob.fumiha.notebook.splitPadCopiedKey
import io.github.zaryob.fumiha.notebook.SPLIT_PAD_SLOT
import io.github.zaryob.fumiha.notebook.SplitPadPage
import io.github.zaryob.fumiha.notebook.planSplitPadCopy
import io.github.zaryob.fumiha.pdf.writeReaderNotesPdf
import io.github.zaryob.fumiha.pdf.writeNotebookPdf
import io.github.zaryob.fumiha.engine.SpeechProgress
import io.github.zaryob.fumiha.engine.speechOffset
import io.github.zaryob.fumiha.engine.speechPageTurns
import io.github.zaryob.fumiha.engine.SpeechSegment
import io.github.zaryob.fumiha.engine.SpokenNames
import io.github.zaryob.fumiha.engine.spokenText
import io.github.zaryob.fumiha.engine.sentenceStart
import io.github.zaryob.fumiha.engine.speechSegments

import io.github.zaryob.fumiha.reader.R as ReaderR
import io.github.zaryob.fumiha.library.BookOpening
import io.github.zaryob.fumiha.reader.PdfOcrMode
import io.github.zaryob.fumiha.reader.putPenAway
import io.github.zaryob.fumiha.reader.sideCloseActionOf
import io.github.zaryob.fumiha.state.BackLayer
import io.github.zaryob.fumiha.state.backLayer
import io.github.zaryob.fumiha.state.backLeavesBook
import io.github.zaryob.fumiha.reader.PdfOcrRun
import io.github.zaryob.fumiha.reader.PdfOcrSnapshot
import androidx.compose.ui.graphics.asImageBitmap
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.text.Html
import android.os.Bundle
import android.os.SystemClock
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.DriveSync
import io.github.zaryob.fumiha.data.isNearbyAddress
import io.github.zaryob.fumiha.data.SyncProfile
import io.github.zaryob.fumiha.data.SyncUnreadableException
import io.github.zaryob.fumiha.share.NearbyShare
import io.github.zaryob.fumiha.convert.MobiDrmException
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import io.github.zaryob.fumiha.engine.normalizePaperTemplateId
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.LibrarySnapshot
import io.github.zaryob.fumiha.data.LocalDictionary
import io.github.zaryob.fumiha.data.MissingStarDictFiles
import io.github.zaryob.fumiha.data.NotePaperTemplate
import io.github.zaryob.fumiha.data.OPENED_BOOKS
import io.github.zaryob.fumiha.data.SAMPLE_BOOK_ID
import io.github.zaryob.fumiha.data.SampleBook
import io.github.zaryob.fumiha.data.StudyNoteEntry
import io.github.zaryob.fumiha.data.StudyNotebook
import io.github.zaryob.fumiha.data.UnsupportedDictionary
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.data.holdsSingleBooks
import io.github.zaryob.fumiha.core.ui.percentText
import io.github.zaryob.fumiha.data.resolveBookTitle
import io.github.zaryob.fumiha.state.CatalogFolder
import io.github.zaryob.fumiha.state.CatalogNoteKind
import io.github.zaryob.fumiha.state.CatalogNoteResult
import io.github.zaryob.fumiha.state.CatalogReadingStats
import io.github.zaryob.fumiha.state.bookReadingMillis
import io.github.zaryob.fumiha.state.coveredSlots
import io.github.zaryob.fumiha.state.estimatedBookMillis
import io.github.zaryob.fumiha.state.PAGE_READING_MILLIS
import io.github.zaryob.fumiha.state.POSITION_READING_MILLIS
import io.github.zaryob.fumiha.state.PROFILE_ACCENT_DEFAULT
import io.github.zaryob.fumiha.state.PROFILE_BIO_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_CURRENT_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_GENRE_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_NAME_LIMIT
import io.github.zaryob.fumiha.state.normalizedProfileGenres
import io.github.zaryob.fumiha.state.profileAccent
import io.github.zaryob.fumiha.state.minutesLeftAt
import io.github.zaryob.fumiha.state.CatalogSource
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.DemoShelf
import io.github.zaryob.fumiha.state.shelfTickOf
import io.github.zaryob.fumiha.state.shelfUndo
import io.github.zaryob.fumiha.state.ShelfTick
import io.github.zaryob.fumiha.state.ShelfUndo
import io.github.zaryob.fumiha.state.ticked
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.DictionarySource
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.BookLeft
import io.github.zaryob.fumiha.state.readerTabs
import io.github.zaryob.fumiha.state.readingStreakDays
import io.github.zaryob.fumiha.state.READING_STREAK_WINDOW_DAYS
import io.github.zaryob.fumiha.state.restoreReaderTabs
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.NEW_NOTE
import io.github.zaryob.fumiha.state.NOTE_KEPT
import io.github.zaryob.fumiha.state.NOTE_KEPT_ALONE
import io.github.zaryob.fumiha.state.NOTE_READ
import io.github.zaryob.fumiha.state.MARK_TO_NOTEBOOK
import io.github.zaryob.fumiha.state.noteDraft
import io.github.zaryob.fumiha.state.QUOTE_INTO_ASKED
import io.github.zaryob.fumiha.state.wholeNoteInk
import io.github.zaryob.fumiha.state.ChosenQuote
import io.github.zaryob.fumiha.state.DELETE_NOTES_AND_QUOTES
import io.github.zaryob.fumiha.state.quoteNoteId
import io.github.zaryob.fumiha.state.quoteOfNoteId
import io.github.zaryob.fumiha.state.visibleSelectedQuotes
import io.github.zaryob.fumiha.state.withoutQuotes
import io.github.zaryob.fumiha.notebook.TakenQuote
import io.github.zaryob.fumiha.data.ReaderNotes
import io.github.zaryob.fumiha.state.QUOTE_INTO
import io.github.zaryob.fumiha.state.QUOTE_OF_NOTE
import io.github.zaryob.fumiha.state.QUOTE_TOO
import io.github.zaryob.fumiha.state.TELL_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.quoteGoesWith
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.closesOnly
import io.github.zaryob.fumiha.state.draftsLeftBy
import io.github.zaryob.fumiha.state.draftsPutAway
import io.github.zaryob.fumiha.state.noteLeftBy
import io.github.zaryob.fumiha.state.BOOKMARK_WORDS
import io.github.zaryob.fumiha.data.bookmarkWithWords
import io.github.zaryob.fumiha.data.firstWords
import io.github.zaryob.fumiha.data.wordsOfBookmark
import io.github.zaryob.fumiha.state.textEncoding
import io.github.zaryob.fumiha.state.storedDrafts
import io.github.zaryob.fumiha.state.withStoredDrafts
import io.github.zaryob.fumiha.state.toldAfter
import io.github.zaryob.fumiha.state.unkeptNote
import io.github.zaryob.fumiha.state.applyEraseInkAtPayload
import io.github.zaryob.fumiha.state.circleHighlightTools
import io.github.zaryob.fumiha.state.decodeStudyInk
import io.github.zaryob.fumiha.state.detectCircleHighlightLoop
import io.github.zaryob.fumiha.state.findErasedStrokeIndices
import io.github.zaryob.fumiha.state.findScribbleErasedIndices
import io.github.zaryob.fumiha.state.highlightMarkerColor
import io.github.zaryob.fumiha.state.parseInkFieldsList
import io.github.zaryob.fumiha.state.readerPenPresetKeys
import io.github.zaryob.fumiha.state.scribbleEraseTools
import io.github.zaryob.fumiha.state.initialCatalogState
import io.github.zaryob.fumiha.state.JumpTrail
import io.github.zaryob.fumiha.state.pdfTypeIsSmall
import io.github.zaryob.fumiha.state.returnOfferAfter
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.bookNotebooks
import io.github.zaryob.fumiha.state.notebookBooks
import io.github.zaryob.fumiha.state.liveReaderQuickTools
import io.github.zaryob.fumiha.state.QUICK_TOOL_LIMIT
import io.github.zaryob.fumiha.state.parseStrokePoints
import io.github.zaryob.fumiha.state.inkMarkGroups
import io.github.zaryob.fumiha.state.penMarkTools
import io.github.zaryob.fumiha.state.inkFields
import io.github.zaryob.fumiha.state.pdfSpread
import io.github.zaryob.fumiha.state.epubInkLayout
import io.github.zaryob.fumiha.state.epubInkScreen
import io.github.zaryob.fumiha.state.epubInkSheet
import io.github.zaryob.fumiha.state.epubInkStepAfterAnswer
import io.github.zaryob.fumiha.state.epubInkWaitingSheet
import io.github.zaryob.fumiha.state.epubInkAfterEdit
import io.github.zaryob.fumiha.state.epubInkBeforeAnswer
import io.github.zaryob.fumiha.state.epubInkSharedSheet
import io.github.zaryob.fumiha.state.epubInkSheetLayout
import io.github.zaryob.fumiha.state.isEpubInkWaitingSheet
import io.github.zaryob.fumiha.state.inkJoinedSheet
import io.github.zaryob.fumiha.state.sameInk
import io.github.zaryob.fumiha.state.AnchoredInk
import io.github.zaryob.fumiha.reader.firstMeaning
import io.github.zaryob.fumiha.reader.singleWord
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.LASSO_PATH
import io.github.zaryob.fumiha.state.EPUB_INK_LAYOUT_STRIDE
import io.github.zaryob.fumiha.state.CarriedInk
import io.github.zaryob.fumiha.state.EpubAnchorPlace
import io.github.zaryob.fumiha.state.EpubInkPlaces
import io.github.zaryob.fumiha.state.INK_ID
import io.github.zaryob.fumiha.state.EpubInkNotes
import io.github.zaryob.fumiha.state.INK_ANCHOR
import io.github.zaryob.fumiha.state.InkNote
import io.github.zaryob.fumiha.state.InkNoteAnchor
import io.github.zaryob.fumiha.state.InkNotePage
import io.github.zaryob.fumiha.state.anchoredInkElsewhere
import io.github.zaryob.fumiha.state.anchorsAsked
import io.github.zaryob.fumiha.state.carriedInkByScreen
import io.github.zaryob.fumiha.state.decodeEpubInkAnchor
import io.github.zaryob.fumiha.state.encodeCarriedInk
import io.github.zaryob.fumiha.state.encoded
import io.github.zaryob.fumiha.state.eraseInkById
import io.github.zaryob.fumiha.state.epubInkAnchorOf
import io.github.zaryob.fumiha.state.inkId
import io.github.zaryob.fumiha.state.inkAnchorFields
import io.github.zaryob.fumiha.state.inkFillOutline
import io.github.zaryob.fumiha.state.inkSheetsReadAgain
import io.github.zaryob.fumiha.state.nameNewInk
import io.github.zaryob.fumiha.state.parseDemoStroke
import io.github.zaryob.fumiha.state.parseEpubInkLines
import io.github.zaryob.fumiha.state.parseEpubInkPlaces
import io.github.zaryob.fumiha.state.savedInkSheets
import io.github.zaryob.fumiha.state.sameInkPlaces
import io.github.zaryob.fumiha.state.withInkAnchors
import io.github.zaryob.fumiha.state.writtenInk
import io.github.zaryob.fumiha.state.inkPath
import io.github.zaryob.fumiha.state.inkSheetPage
import io.github.zaryob.fumiha.state.joinInkSheets
import io.github.zaryob.fumiha.state.splitInkSheets
import java.util.concurrent.TimeUnit
import java.util.UUID
import java.util.Locale
import java.io.File
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

internal class ReadingModel(
    application: Application,
    private val savedState: SavedStateHandle,
    /** The reader this one stands beside as a second book; null for the reader the screen opens with. */
    private val leader: ReadingModel?,
) : AndroidViewModel(application) {
    constructor(application: Application, savedState: SavedStateHandle) : this(application, savedState, null)

    private val repository = LibraryRepository.get(application)
    private val engine = AndroidDocumentEngine(application, repository::copyToLocalTemp)
    private val preferences = application.getSharedPreferences("reading", Application.MODE_PRIVATE)

    init {
        // On a phone that is new to the app the page curls under the finger from the first day.
        // One that had the app before keeps the turn it had: the choice is written down once.
        if (!preferences.contains("r.turnAnim")) {
            val newPhone = preferences.all.isEmpty() && application.resources.configuration.smallestScreenWidthDp < 600
            preferences.edit().putString("r.turnAnim", if (newPhone) "curl" else "none").apply()
        }
    }

    /** The book whose open drafts were put by while the app is away. */
    private var storedDraftsBook: String? = null
    private val pdfAppearance = PdfAppearance(preferences)
    private var pdfFolder: String? = null
    // Two readers side by side name the books by the same numbers.
    private val uiIds: MutableMap<String, Int> = leader?.uiIds ?: mutableMapOf()
    /** The notebooks as last read from storage, to name their books again when the catalogue changes. */
    private var knownNotebooks: List<StudyNotebook> = emptyList()
    private var books = emptyMap<Int, Book>()
    private var lastSnapshot: LibrarySnapshot? = null
    private var readingBook: Book? = null
    private var tabsRestored = false
    private var persistedTabs: Pair<List<Int>, List<Int>>? = null
    private var readerForeground = false
    /** Our own permission dialog covers the reader: the book is still in front, only the dialog is. */
    private var notificationPromptOpen = false
    private var readingSession: ReadingSession? = null
    private var statsLoad: Job? = null
    private var opening: Job? = null
    private var comparisonOpening: Job? = null
    /** The second book, while a page of it stands beside the one being read; its handwriting is kept with it. */
    private var comparisonBook: Book? = null
    var comparisonDocument by mutableStateOf<FixedPageDocument?>(null)
        private set
    // Two readers side by side save in one line, so neither reads what the other has not stored yet.
    private val writes: WriteQueue = leader?.writes ?: WriteQueue()
    private var lastWrite: Job?
        get() = writes.last
        set(value) { writes.last = value }

    /** Where saving runs: on the main thread like the screen's own work, but for as long as the app lives. */
    private val savingScope get() = SAVING

    private val inkHistories = mutableMapOf<String, InkEditHistory<Any?>>()
    private var currentLocation: String? = null
    private var queuedPosition: ReadingPosition? = null
    private var lastPositionWriteAt = 0L
    private var coverage = ReadingCoverage()
    private var displayedCoverage: IntRange? = null
    private var pdfPreviewFirstPage = 1
    private val pdfTextReader = PdfPageTextReader(application, recognizedPages(application))
    private var pdfTextJob: Job? = null
    private var pdfReflowJob: Job? = null
    private var pdfReflowPrefetchJob: Job? = null
    private var pdfOcrJob: Job? = null
    private var pdfTextSize = preferences.getInt("pdf.textSize", 20).coerceIn(14, 32)
    private var pendingPosition: ReadingPosition? = null
    private var positionTimer: Job? = null
    private var shownPdf: ShownPdf? = null
    private var cachedPageTextLayout: Triple<FixedPageDocument, Int, PdfTextLayout?>? = null
    private var pageLayoutWarmJob: Job? = null
    private var pendingPdfReveal: TextTarget? = null
    private var pdfSelectionJob: Job? = null
    private var pendingPagedCharOffset: Int? = null
    private var pagedVisualPages: List<IntRange>? = null
    /** Where the reader was before each jump in the open book: contents, search, links, marks and the progress rail. */
    private val trail = JumpTrail<Place>()
    private var lastSeekAt = 0L

    /** A place in the open book, exact enough to show the page again as it was left. */
    private data class Place(val page: Int, val locator: EpubPlace? = null, val pdf: PdfReadingPosition? = null, val offset: Int? = null)
    private var searchJob: Job? = null
    private var searchHits = emptyList<TextTarget>()
    private var catalogNotesJob: Job? = null
    private var catalogNotebooksJob: Job? = null
    private var catalogNotes = emptyMap<String, CatalogNoteMatch>()
    private val dictionary by lazy { LocalDictionary(application) }
    private var draftSelection: TextTarget? = null
    private var pdfSelectionEnds: Pair<Point, Point>? = null
    /** For the list of notebooks: each one's most recent page with something on it, and its page count. */
    var notebookPreviews by mutableStateOf<Map<String, NotebookPreview>>(emptyMap())
        private set

    private val customTemplateStore = CustomPaperTemplateStore(application)
    var customTemplates by mutableStateOf<List<CustomPaperTemplate>>(emptyList())
        private set
    var recentTemplates by mutableStateOf(loadRecentTemplates())
        private set
    var pendingPdfTemplate by mutableStateOf<CustomTemplateImportResult.NeedsPdfPageChoice?>(null)
        private set
    private var pendingPdfTemplateCallback: ((String) -> Unit)? = null
    var templateBitmapRevision by mutableIntStateOf(0)
        private set
    private var lastCreatedNotebookMs = 0L

    private fun loadNotebookPreviews() {
        viewModelScope.launch {
            // Wait for edits still being written, so the page just left shows as it was left.
            scrapbook.awaitWrites()
            val previews = repository.studyNotebooks().associate { notebook ->
                notebook.id to notebookPreview(decodeScrapPages(repository.studyPages(notebook.id)))
            }
            notebookPreviews = previews
        }
    }

    private fun loadNotebookBin() {
        viewModelScope.launch {
            val binned = repository.binnedStudyNotebooks().map { nb ->
                mapOf("id" to nb.id, "title" to nb.title, "template" to nb.template.id, "count" to nb.entryCount,
                    "cover" to nb.cover, "updated" to nb.updatedAt, "deleted" to nb.deletedAt)
            }
            state = state.update("notes.bin" to binned)
        }
    }

    private fun loadRecentTemplates(): List<String> {
        val raw = preferences.getString("notes.recentTemplates", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        val items = runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }
        }.getOrElse { raw.split(',') }
        return items.map(String::trim).filter(::isValidPaperTemplateId).distinct().take(8)
    }

    private fun saveRecentTemplates(items: List<String>) {
        preferences.edit { putString("notes.recentTemplates", JSONArray(items).toString()) }
    }

    private fun recordRecentTemplate(template: String) {
        val clean = template.trim().takeIf(::isValidPaperTemplateId) ?: return
        val updated = (listOf(clean) + recentTemplates.filterNot { it == clean }).take(8)
        if (updated != recentTemplates) {
            recentTemplates = updated
            saveRecentTemplates(updated)
        }
    }

    private fun warmCustomTemplateBitmap(id: String) {
        if (!isCustomTemplateId(id)) return
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { customTemplateStore.bitmap(id) }
            if (bmp != null) templateBitmapRevision++
        }
    }

    private val loadingTemplates = HashSet<Pair<String, Boolean>>()

    /**
     * The paper for [id] if it is in memory. Otherwise null while it is decoded in the background;
     * [templateBitmapRevision] changes when it is ready. This is called while drawing.
     */
    fun customTemplateBitmap(id: String): Bitmap? = lookUpTemplate(id, thumbnail = false)

    /** The same for a card or a preview, at a size that lets a whole screen of them stay in memory. */
    fun customTemplateThumbnail(id: String): Bitmap? = lookUpTemplate(id, thumbnail = true)

    private fun lookUpTemplate(id: String, thumbnail: Boolean): Bitmap? {
        customTemplateStore.cached(id, thumbnail)?.let { return it }
        val key = id to thumbnail
        // A file that cannot be read stays in the set, so drawing does not keep asking for it.
        if (loadingTemplates.add(key)) {
            viewModelScope.launch {
                if (withContext(Dispatchers.IO) { customTemplateStore.load(id, thumbnail) } != null) {
                    loadingTemplates.remove(key)
                    templateBitmapRevision++
                }
            }
        }
        return null
    }

    /** Opens a notebook from the home screen, or the list of notebooks when none is named. */
    fun openNotebook(id: String?) {
        if (id.isNullOrBlank()) dispatch("notesIndex") else dispatch("noteOpen:$id")
    }

    /** Starts a notebook from the home screen on the paper used last, apart from any open book. */
    fun openNewNotebook(numberedTitle: String) {
        viewModelScope.launch {
            val count = repository.studyNotebooks().size
            val id = createNotebook(numberedTitle.format(count + 1), state.noteTemplate(), linkToBook = false)
            dispatch("noteOpen:$id")
        }
    }

    /**
     * Makes a numbered notebook on the paper used last and opens it. Its own write refreshes the
     * notebooks once it is stored, so no second default notebook is made meanwhile.
     */
    private fun openFreshNotebook() {
        val id = createNotebook("", state.noteTemplate(), linkToBook = false)
        reduce("noteOpen:$id")
    }

    fun createNotebook(
        title: String,
        paperTemplate: String,
        coverTemplate: String? = null,
        linkToBook: Boolean = true,
        cloth: String = "",
        /** The notebook's first pages, as a planner or a PDF lays them out; empty for one page of [paperTemplate]. */
        firstPages: List<ScrapPage> = emptyList(),
        /** Whether the first page lies on its side; pages added after follow it. */
        landscape: Boolean = false,
    ): String {
        val now = maxOf(System.currentTimeMillis(), lastCreatedNotebookMs + 1L)
        lastCreatedNotebookMs = now
        val id = "nb-$now"
        val cleanTitle = title.trim().ifEmpty { getApplication<Application>().getString(R.string.notebook_default_numbered, state.studyNotebooks().size + 1) }
        val paper = normalizePaperTemplateId(paperTemplate)
        val cover = coverTemplate?.trim()?.takeIf(::isCoverTemplateId)
        val bookKey = readingBook?.id?.takeIf { linkToBook }
        preferences.edit { putInt("notes.page.$id", 0) }
        state = state.update("notes.template" to paper)
        reduce("noteCreate:$cleanTitle")
        noteOpened(id)
        recordRecentTemplate(paper)
        if (isCustomTemplateId(paper)) warmCustomTemplateBitmap(paper)
        write {
            repository.createStudyNotebook(id, cleanTitle, NotePaperTemplate(paper), bookKey, cloth)
            if (firstPages.isNotEmpty()) {
                repository.saveStudyPages(id, firstPages.mapIndexed { index, page -> index to page.encode() })
            } else if (cover != null || landscape) {
                repository.saveStudyPages(id, listOf(0 to ScrapPage(template = cover, landscape = landscape).encode()))
            }
            refreshStudyNotebooks(id, reload = true)
            loadNotebookPreviews()
        }
        return id
    }

    fun applyTemplateToCurrentPage(template: String?) {
        if (template != null) {
            val clean = template.trim().takeIf(::isValidPaperTemplateId) ?: return
            scrapbook.setPageTemplate(clean)
            recordRecentTemplate(clean)
            if (isCustomTemplateId(clean)) warmCustomTemplateBitmap(clean)
        } else {
            scrapbook.setPageTemplate(null)
        }
        loadNotebookPreviews()
    }

    /** Makes [template] the notebook's paper; with [everyPage], pages with a paper of their own take it too. */
    fun applyTemplateToNotebook(template: String, everyPage: Boolean = false) {
        val clean = template.trim().takeIf(::isValidPaperTemplateId) ?: return
        dispatch("noteTemplate:$clean")
        recordRecentTemplate(clean)
        if (everyPage) {
            scrapbook.clearPageTemplates()
            loadNotebookPreviews()
        }
    }

    fun importCustomTemplate(uri: Uri, onImported: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            when (val result = customTemplateStore.inspectOrImport(uri)) {
                is CustomTemplateImportResult.Imported -> {
                    pendingPdfTemplate = null
                    pendingPdfTemplateCallback = null
                    customTemplates = withContext(Dispatchers.IO) { customTemplateStore.list().filterNot { it.forPage } }
                    templateBitmapRevision++
                    onImported?.invoke(result.template.id)
                }
                is CustomTemplateImportResult.NeedsPdfPageChoice -> {
                    pendingPdfTemplate = result
                    pendingPdfTemplateCallback = onImported
                }
                CustomTemplateImportResult.Failed -> {
                    pendingPdfTemplate = null
                    pendingPdfTemplateCallback = null
                    report(getApplication<Application>().getString(R.string.scrap_custom_import_failed))
                }
            }
        }
    }

    fun confirmPdfTemplatePage(pageIndex: Int, onImported: ((String) -> Unit)? = null) {
        val pending = pendingPdfTemplate ?: return
        val savedCallback = onImported ?: pendingPdfTemplateCallback
        pendingPdfTemplate = null
        pendingPdfTemplateCallback = null
        viewModelScope.launch {
            val imported = customTemplateStore.importPdfPage(pending.uri, pending.displayName, pageIndex)
            if (imported != null) {
                customTemplates = withContext(Dispatchers.IO) { customTemplateStore.list().filterNot { it.forPage } }
                templateBitmapRevision++
                savedCallback?.invoke(imported.id)
            } else {
                report(getApplication<Application>().getString(R.string.scrap_custom_import_failed))
            }
        }
    }

    /** How many pages of a PDF are made into a notebook so far, and of how many; null when none is being made. */
    var pdfNotebookProgress by mutableStateOf<Pair<Int, Int>?>(null)
        private set

    /** Makes a notebook whose pages are the pages of the PDF waiting for a choice, and opens it. */
    fun makeNotebookFromPdf(onMade: () -> Unit = {}) {
        val pending = pendingPdfTemplate ?: return
        if (pdfNotebookProgress != null) return
        pendingPdfTemplate = null
        pendingPdfTemplateCallback = null
        val total = minOf(pending.pageCount, PDF_NOTEBOOK_MAX_PAGES)
        pdfNotebookProgress = 0 to total
        viewModelScope.launch {
            try {
                val papers = customTemplateStore.importPdfPages(pending.uri, pending.displayName) { done ->
                    viewModelScope.launch { if (pdfNotebookProgress != null) pdfNotebookProgress = done to total }
                }
                if (papers == null) {
                    report(getApplication<Application>().getString(R.string.scrap_pdf_notebook_failed))
                    return@launch
                }
                templateBitmapRevision++
                createNotebook(pending.displayName, state.noteTemplate(), linkToBook = false,
                    firstPages = papers.map { ScrapPage(template = it.paper.id, landscape = it.sideways) })
                onMade()
            } finally {
                pdfNotebookProgress = null
            }
        }
    }

    /** Deletes the pages of PDFs made before [madeBefore] that no notebook page stands on any more. */
    internal suspend fun sweepPagePapers(madeBefore: Long) {
        if (withContext(Dispatchers.IO) { customTemplateStore.list() }.none { it.forPage }) return
        runCatching { customTemplateStore.sweepPagePapers(repository.customTemplatesOnPages(), madeBefore) }
    }

    fun dismissPdfTemplateChoice() {
        pendingPdfTemplate = null
        pendingPdfTemplateCallback = null
    }

    fun deleteCustomTemplate(id: String) {
        if (!isCustomTemplateId(id)) return
        if (id in recentTemplates) {
            val filtered = recentTemplates.filterNot { it == id }
            recentTemplates = filtered
            saveRecentTemplates(filtered)
        }
        viewModelScope.launch {
            customTemplateStore.delete(id)
            customTemplates = withContext(Dispatchers.IO) { customTemplateStore.list().filterNot { it.forPage } }
            templateBitmapRevision++
        }
    }

    suspend fun renderPdfTemplateThumb(uri: Uri, pageIndex: Int): Bitmap? =
        customTemplateStore.renderPdfPageThumbnail(uri, pageIndex)

    /** The open notebook's free-form pages. */
    val scrapbook: ScrapbookController = ScrapbookController(
        scope = viewModelScope,
        savingScope = savingScope,
        loadPages = repository::studyPages,
        loadLegacy = repository::studyEntries,
        savePages = repository::saveStudyPages,
        loadPosition = { id -> preferences.getInt("notes.page.$id", 0) },
        savePosition = { id, page -> preferences.edit().putInt("notes.page.$id", page).apply() },
        onStorageError = {
            android.util.Log.w("Fumiha", "Could not store notebook pages", it)
            report(application.getString(R.string.scrap_storage_error))
        },
        onPlaced = { noteId, pageIdx, item ->
            val title = state.studyNotebooks().firstOrNull { it.id == noteId }?.title.orEmpty()
            state = state.update(
                "r.scrapToast" to mapOf(
                    "noteId" to noteId,
                    "noteTitle" to title,
                    "page" to pageIdx,
                    "itemId" to item.id,
                ),
            )
            readQuotesOnceSaved()
        },
        // The book's list of quotes names notebook pages by number.
        onPagesRearranged = { readQuotesOnceSaved() },
    )
    private var notebookRefresh: Job? = null
    /** One choice of a book's notebook at a time: two first opens must not make two notebooks. */
    private val notebookChoice = Mutex()
    /** Where the selection sits on screen, so its menu can open beside it instead of over it. */
    var selectionAnchor by mutableStateOf<SelectionGeometry?>(null)
    /** A handle of the selection is being dragged: its strip would lie over the lines the finger is on. */
    var selectionDragging by mutableStateOf(false)
    private var pendingRelink: PendingRelink? = null
    private var pendingDeepLink: Pair<String, Int?>? = null
    /** A book to be opened and read aloud, waiting for the library to name it. */
    private var pendingListen: String? = null
    private var dictionaryWrite: Job? = null
    private var dictionaryLookup: Job? = null
    private var dictionarySourcesLoad: Job? = null
    private val offlineTranslator = OfflineTranslator(application, viewModelScope, ::packChanged)
    /** The words whose translation waits for a pack last asked for; null when it is the page beside the book that waits. */
    private var textAwaitingPack: String? = null
    private var selectionTranslationJob: Job? = null
    private var pageTranslationJob: Job? = null
    /** Opens the device's page where the app is allowed to set the sleep time. */
    var onSleepPermission: (() -> Unit)? = null
    private var narration: Job? = null
    private var speechEngine: SpeechEngine? = null
    /** A page turn the person asked for, which the engine has not answered with a move yet. */
    private var personMove = false
    /** A page turn the voice asked for, which the engine has not answered with a move yet. */
    private var voiceMove = false
    /** Set when the person turned while the reading was paused: the resume goes on from the page in view. */
    private var speechResumeAtView = false
    private val voicePace by lazy { VoicePace(preferences) { screenIsOff(application) } }
    private var slowVoiceTold = false
    private val neuralVoice = NeuralVoiceStore(application)

    /** Speaks a few words in the voice just chosen, while the voices are on the screen. */
    private var sampler: SpeechEngine? = null
    private var sample: Job? = null

    /** Whether the natural voice reads: when one was chosen, or none was and it is on the device. */
    private fun speaksNaturally() = neuralVoice.installed && speechVoice().let { it.isEmpty() || it.startsWith(NEURAL_VOICE) }
    private var voiceLookup: Job? = null
    private val speechPaused = MutableStateFlow(false)
    /** Counts the times the voice was cut off on purpose, to tell that from an engine giving up. */
    private var speechInterrupts = 0

    /** How many sentences the reader asked to move, not yet acted on. */
    private var speechSkip = 0
    private var speedSettle: Job? = null
    private var sleepTimer: Job? = null
    private var narrationRun = 0
    private var notebookTimer: Job? = null
    private var pendingNotebook: Pair<Book, String>? = null
    private val bookmarks = mutableMapOf<Int, String>()
    /**
     * What the reader last deleted from the open book's marks and bookmarks, kept so one tap puts
     * it back. It is the last deletion only, and is let go when the book closes.
     */
    private var removedMarks: List<ReaderAnnotation> = emptyList()
    private var removedBookmarks: Map<Int, String> = emptyMap()
    private var folderWork: Job? = null
    private var fileWork: Job? = null
    private var backupWork: Job? = null

    var state by mutableStateOf(restoreSettings())
        private set
    var document by mutableStateOf<ReadingDocument?>(null)
        private set
    var bookMap by mutableStateOf<BookMapSnapshot?>(null)
        private set
    var pdfText by mutableStateOf<PdfTextSnapshot?>(null)
        private set
    var pdfReflow by mutableStateOf<PdfReflowState?>(null)
        private set
    var pdfOcr by mutableStateOf<PdfOcrSnapshot?>(null)
        private set
    var annotations by mutableStateOf(emptyList<ReaderAnnotation>())
        private set
    var textFocus by mutableStateOf<TextTarget?>(null)
        private set
    /** The mark just made, while it is drawn over its words; none where nothing may move. */
    var madeMark by mutableStateOf<MadeMark?>(null)
        private set
    /** Whether things may move on the page, as the screen that shows it says. */
    var pageMoves = false
    /** Whether a page is still turning over the one it was turned to, as the same screen says. */
    var pageTurning: () -> Boolean = { false }

    /** [made] is whole on the page, or the page takes its drawing over. */
    fun markDrawn(made: MadeMark) {
        if (madeMark === made) madeMark = null
    }
    /** The words just gone to, while they light up. */
    var litPlace by mutableStateOf<LitPlace?>(null)
        private set

    fun unlight(place: LitPlace) {
        if (litPlace === place) litPlace = null
    }
    var epubNavigator: EpubView? = null
        set(value) {
            if (value != null && value !== field) holdEpubInk()
            field = value
        }

    private var epubInkHold: Job? = null

    /**
     * A view just made has no words on it yet, and which screen it will show is only guessed: its
     * handwriting stood on an empty page, or was another screen's for a moment. It waits until the
     * page has said where it is, and no longer than [INK_HOLD_MOST_MS] should the page never say.
     */
    private fun holdEpubInk() {
        epubInkHold?.cancel()
        state = state.update("r.inkHeld" to true)
        epubInkHold = viewModelScope.launch {
            delay(INK_HOLD_MOST_MS)
            state = state.update("r.inkHeld" to false)
        }
    }

    private fun showHeldEpubInk() {
        epubInkHold?.cancel()
        epubInkHold = null
        if (state.b("r.inkHeld")) state = state.update("r.inkHeld" to false)
    }
    val coverChanges = repository.coverUpdates

    init {
        viewModelScope.launch { repository.library.collect(::updateCatalog) }
        loadSpokenNames()
        followPreparing()
        // The library, the voices and the notebooks are the first reader's to look after.
        if (leader == null) {
            // Here each of two notebooks side by side has a reader of its own, so they are offered.
            state = state.update("notes.pairs" to true)
            startShared()
            followSampleBook()
        }
    }

    /** While the tour's sample book is the only one, the library's page says what is marked in it, as it is then. */
    private fun followSampleBook() {
        viewModelScope.launch {
            snapshotFlow { state.s("screen") == "library" && state.books.singleOrNull()?.sample == true }.collectLatest { shown ->
                if (!shown) return@collectLatest
                try {
                    scrapbook.awaitWrites()
                } catch (_: IllegalStateException) {
                    // The write failure is already reported; the quotes are counted as storage has them.
                }
                lastWrite?.join()
                state = state.update("lib.sample" to repository.sampleShelf())
            }
        }
    }

    /** The tour is over: its sample book stays in the library, with what is written in it. */
    fun keepSampleBook(sample: SampleBook) = write {
        val notebook = repository.keepSampleBook(sample, io.github.zaryob.fumiha.reader.sampleBookFile(sample.language))
        if (notebook != null) refreshStudyNotebooks(state.s("notes.active").ifEmpty { notebook }, reload = state.s("notes.active") == notebook)
        state = state.update("lib.sample" to repository.sampleShelf())
    }

    private fun startShared() {
        VoiceDownload.resume(neuralVoice, preferences)
        VoiceDownload.upgrade(neuralVoice, getApplication())
        offerFasterVoice()
        followVoiceDownload()
        viewModelScope.launch {
            val warmed = withContext(Dispatchers.IO) {
                customTemplateStore.list().filterNot { it.forPage }.also { list ->
                    list.take(2).forEach { customTemplateStore.bitmap(it.id) }
                }
            }
            customTemplates = warmed
            if (warmed.isNotEmpty()) templateBitmapRevision++
            // Nothing can be undone yet, so a page paper no page stands on is of no more use.
            sweepPagePapers(System.currentTimeMillis() - PAGE_PAPER_GRACE_MS)
        }
        scan {
            repository.load()
            refreshStudyNotebooks()
            if (state.b("opt.autoScan")) refreshFolders()
            showDriveState()
            syncDrive(quiet = true)
        }
    }

    fun book(id: Int): Book? = books[id]
    /**
     * Whether the device let the app hold its screen on. A Boox sleeps by its own time whatever is
     * chosen here, until the app may set that time: this is asked for once as it happens (see
     * [SleepPermissionDialog]), and stays under the setting for as long as it is so.
     */
    fun noteScreenHold(refused: Boolean) {
        if (state.b("opt.awakeRefused") != refused) state = state.update("opt.awakeRefused" to refused)
        if (!refused) {
            if (state.b("r.sleepAsk")) state = state.update("r.sleepAsk" to false)
            return
        }
        if (preferences.getBoolean("screenHoldAsked", false)) return
        preferences.edit { putBoolean("screenHoldAsked", true) }
        state = state.update("r.sleepAsk" to true)
    }

    fun setDisplayCapabilities(refresh: Boolean, temperature: Boolean) {
        state = state.update("r.epd" to refresh, "r.light.temperature" to temperature)
        beside?.setDisplayCapabilities(refresh, temperature)
    }
    fun updateFrontLightLevels(cold: FrontLightLevel?, warm: FrontLightLevel?) {
        beside?.updateFrontLightLevels(cold, warm)
        state = state.update(
            "r.light.cold.step" to cold?.index, "r.light.cold.max" to cold?.maxIndex,
            "r.light.warm.step" to warm?.index, "r.light.warm.max" to warm?.maxIndex,
        )
    }

    fun updateFrontLightLevel(warm: Boolean, level: FrontLightLevel) {
        beside?.updateFrontLightLevel(warm, level)
        val key = if (warm) "warm" else "cold"
        state = state.update("r.light.$key.step" to level.index, "r.light.$key.max" to level.maxIndex)
    }

    fun setLandscape(landscape: Boolean) {
        if (state.b("r.landscape") != landscape) state = state.update("r.landscape" to landscape)
        beside?.setLandscape(landscape)
    }

    /**
     * Answers the system's call to give memory back: the pages, covers, papers and recognised text
     * kept for going back to them are dropped, and come back from the book or from disk when needed.
     */
    fun trimMemory() {
        beside?.let { (it.document as? FixedPageDocument)?.trimMemory() }
        (document as? FixedPageDocument)?.trimMemory()
        pdfTextReader.trimMemory()
        customTemplateStore.trimMemory()
        repository.trimMemory()
    }

    fun setReaderForeground(foreground: Boolean) {
        beside?.setReaderForeground(foreground)
        readerForeground = foreground
        // Our own permission dialog pauses the screen without leaving it, so the page may keep following.
        if (foreground) pendingSpeechFollow?.invoke() else if (!notificationPromptOpen) speechFollow?.cancel()
        updateCoverage()
        updateReadingSession()
    }

    /** The activity is paused behind the system's own permission dialog, not left: the page still follows the voice. */
    fun setNotificationPromptOpen(open: Boolean) {
        notificationPromptOpen = open
        if (!open) pendingSpeechFollow?.invoke()
    }

    private fun updateReadingSession() {
        // Of two books side by side, only the one touched last is being read.
        val read = leader?.besideFront ?: !besideFront
        val book = readingBook.takeIf { read && readerForeground && document != null && state.s("screen") == "reader" && !state.b("r.finished") }
        if (book?.id == readingSession?.book) return
        finishReadingSession()
        if (book != null) readingSession = ReadingSession(book.id, System.currentTimeMillis(), SystemClock.elapsedRealtime())
    }

    /**
     * A touch, a key or a spoken sentence: the book is being read. A book left open and untouched stops
     * counting once [READING_IDLE_MILLIS] has passed, and reading picks up again from the next activity.
     */
    fun noteReadingActivity() {
        // Of two books side by side, the one touched last is the one being read.
        val second = beside
        if (second != null && besideFront) {
            second.noteReadingActivity()
            return
        }
        val session = readingSession ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - session.lastActive > READING_IDLE_MILLIS) {
            finishReadingSession()
            readingSession = ReadingSession(session.book, System.currentTimeMillis(), now)
        } else {
            readingSession = session.copy(lastActive = now)
        }
    }

    private fun finishReadingSession() {
        val session = readingSession ?: return
        readingSession = null
        // The time after the last activity counts only up to the idle limit.
        val end = minOf(SystemClock.elapsedRealtime(), session.lastActive + READING_IDLE_MILLIS)
        val duration = end - session.elapsedStarted
        if (duration > 0) repository.recordReadingSession(session.book, session.started, duration)
    }

    /** Reads the time spent reading; with [keep] what was known stays until then, where only a line of it is shown. */
    private fun loadReadingStats(keep: Boolean = false) {
        // A load still running would write its older numbers over the ones asked for now.
        statsLoad?.cancel()
        if (!keep) state = state.update("readingStats" to null, "readingStatsError" to false)
        statsLoad = viewModelScope.launch {
            try {
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val firstDay = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val week = (0L..7L).map { firstDay.plusDays(it).atStartOfDay(zone).toInstant().toEpochMilli() }
                val totals = repository.readingSessions(week, today.atStartOfDay(zone).toInstant().toEpochMilli())
                fun byUiId(millis: Map<String, Long>) = millis.mapNotNull { (book, duration) -> uiIds[book]?.let { it to duration } }.toMap()
                val stats = CatalogReadingStats(
                    totals.daysMillis[today.dayOfWeek.value - 1],
                    totals.daysMillis,
                    totals.totalMillis,
                    byUiId(totals.booksMillis),
                    todayBooksMillis = byUiId(totals.todayBooksMillis),
                    weekBooksMillis = byUiId(totals.weekBooksMillis),
                )
                // The statistics list runs Monday first; the streak counts back through the whole window.
                val firstStreakDay = today.minusDays((READING_STREAK_WINDOW_DAYS - 1).toLong())
                val streakBoundaries = (0L..READING_STREAK_WINDOW_DAYS.toLong()).map {
                    firstStreakDay.plusDays(it).atStartOfDay(zone).toInstant().toEpochMilli()
                }
                val streak = readingStreakDays(repository.readingDays(streakBoundaries))
                state = state.update("readingStats" to stats, "readingStreak" to streak)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                state = state.update("readingStatsError" to true)
            }
        }
    }
    suspend fun cover(id: Int): Bitmap? = books[id]?.let { repository.cover(it) }

    /** The profile photo by its file name; the loader above keeps the last one. */
    suspend fun profilePhoto(name: String): Bitmap? = withContext(Dispatchers.IO) {
        if (name.isEmpty()) return@withContext null
        runCatching {
            BitmapFactory.decodeFile(File(getApplication<Application>().filesDir, "$PROFILE_PHOTO_DIR/$name").absolutePath)
        }.getOrNull()
    }

    /** Processes a picked image in the background and names it as the edit draft's photo. */
    fun importProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            val target = File(getApplication<Application>().filesDir, "$PROFILE_PHOTO_DIR/$PROFILE_PHOTO_DRAFT")
            val written = withContext(Dispatchers.IO) {
                runCatching { writeProfilePhoto(getApplication(), uri, target) }.getOrDefault(false)
            }
            if (written) {
                dispatch("profilePhotoChosen:$PROFILE_PHOTO_DRAFT")
            } else {
                report(getApplication<Application>().getString(R.string.profile_photo_failed))
            }
        }
    }

    /** Drops a chosen photo the reader discarded; the saved photo is untouched before Save. */
    fun discardProfilePhotoDraft() {
        if (!state.b("profile.edit")) return
        File(getApplication<Application>().filesDir, "$PROFILE_PHOTO_DIR/$PROFILE_PHOTO_DRAFT").delete()
    }

    /** The Remove button: the draft file goes now, the saved photo when Save is pressed. */
    fun removeProfilePhotoDraft() {
        if (!state.b("profile.edit")) return
        File(getApplication<Application>().filesDir, "$PROFILE_PHOTO_DIR/$PROFILE_PHOTO_DRAFT").delete()
        dispatch("profilePhotoRemoved")
    }

    /** Puts the draft in the photo's place before Save; false keeps the edit open if it cannot. */
    fun commitProfilePhotoDraft(): Boolean {
        if (!state.b("profile.edit")) return true
        val dir = File(getApplication<Application>().filesDir, PROFILE_PHOTO_DIR)
        val draft = state.s("profile.draft.photo")
        val saved = state.s("profile.photo")
        if (draft == saved) {
            if (draft != PROFILE_PHOTO_NAME) File(dir, PROFILE_PHOTO_DRAFT).delete()
            return true
        }
        if (draft.isEmpty()) {
            // The profile no longer names the old file, so it can go once Save is written.
            val old = File(dir, saved)
            viewModelScope.launch(Dispatchers.IO) { runCatching { old.delete() } }
            return true
        }
        val moved = runCatching {
            dir.mkdirs()
            val source = File(dir, draft).toPath()
            val target = File(dir, PROFILE_PHOTO_NAME).toPath()
            try {
                java.nio.file.Files.move(
                    source,
                    target,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
            true
        }.getOrDefault(false)
        if (!moved) {
            report(getApplication<Application>().getString(R.string.profile_photo_save_failed))
            return false
        }
        state = state.update("profile.draft.photo" to PROFILE_PHOTO_NAME)
        return true
    }

    /** The profile this device sends with a sync, or null when it was never saved here. */
    private fun localSyncProfile(): SyncProfile? {
        val savedName = preferences.getString("profile.photo", "") ?: ""
        // A photo the profile no longer names, or one whose file is gone, is not sent.
        val bytes = savedName.takeIf { it.isNotEmpty() }?.let { name ->
            File(getApplication<Application>().filesDir, "$PROFILE_PHOTO_DIR/$name")
                .takeIf { it.isFile }?.let { runCatching { it.readBytes() }.getOrNull() }
        }
        val genres = preferences.getString("profile.genres", null)?.let { raw ->
            runCatching { JSONArray(raw).let { array -> List(array.length()) { array.optString(it) } } }.getOrNull()
        }.orEmpty()
        val name = preferences.getString("profile.name", "") ?: ""
        val bio = preferences.getString("profile.bio", "") ?: ""
        val current = preferences.getString("profile.current", "") ?: ""
        val filled = name.isNotEmpty() || bio.isNotEmpty() || current.isNotEmpty() ||
            genres.isNotEmpty() || bytes != null
        var updatedAt = preferences.getLong("profile.updatedAt", 0L)
        // A profile saved before this version kept no time. It was written all the same, so it
        // travels with the oldest time there is: any later save on another device wins over it.
        if (updatedAt == 0L && filled) updatedAt = 1L
        if (updatedAt == 0L) return null
        return SyncProfile(
            name = name,
            bio = bio,
            genres = genres,
            current = current,
            accent = preferences.getString("profile.accent", PROFILE_ACCENT_DEFAULT) ?: PROFILE_ACCENT_DEFAULT,
            photoHash = bytes?.let(::profilePhotoHash) ?: "",
            photo = bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) } ?: "",
            updatedAt = updatedAt,
            photoRemoved = preferences.getBoolean("profile.photoRemoved", false),
        )
    }

    /**
     * Takes the profile a sync merged in. An edit in progress keeps its draft and the sync tries
     * again next time. The photo goes in in one step and the revision is bumped so the screen
     * reloads it; removing one clears the revision and the file.
     */
    private fun applySyncedProfile(profile: SyncProfile) {
        if (state.s("screen") == "profile" && state.b("profile.edit")) return
        val bytes = if (profile.photo.isEmpty()) null else {
            runCatching { Base64.decode(profile.photo, Base64.NO_WRAP) }.getOrNull() ?: return
        }
        val dir = File(getApplication<Application>().filesDir, PROFILE_PHOTO_DIR)
        val rev = applySyncedProfilePhoto(dir, bytes, profile.photoHash, preferences.getInt("profile.photoRev", 0)) ?: return
        val name = if (bytes == null || bytes.isEmpty()) "" else PROFILE_PHOTO_NAME
        val genres = normalizedProfileGenres(profile.genres)
        val accent = profileAccent(profile.accent)
        val text = profile.name.trim().take(PROFILE_NAME_LIMIT)
        val bio = profile.bio.trim().take(PROFILE_BIO_LIMIT)
        val current = profile.current.trim().take(PROFILE_CURRENT_LIMIT)
        // A file from before removal was stated says it by having no photo at all; record that
        // plainly here, so the next sync does not send silence that reads as a removal.
        val removed = profile.photoRemoved ?: profile.photo.isEmpty()
        preferences.edit {
            putString("profile.name", text)
            putString("profile.bio", bio)
            putString("profile.current", current)
            putString("profile.accent", accent)
            putString("profile.genres", JSONArray(genres).toString())
            putString("profile.photo", name)
            putInt("profile.photoRev", rev)
            putLong("profile.updatedAt", profile.updatedAt)
            putBoolean("profile.photoRemoved", removed)
        }
        // The screen reads the profile from the state, so it is told as well as the preferences.
        state = state.update(
            "profile.name" to text,
            "profile.bio" to bio,
            "profile.current" to current,
            "profile.accent" to accent,
            "profile.genres" to genres,
            "profile.photo" to name,
            "profile.photoRev" to rev,
            "profile.updatedAt" to profile.updatedAt,
            "profile.photoRemoved" to removed,
        )
    }

    fun openedExternally(book: Book) = write { repository.markOpened(book.id) }

    /** Says [message]; [failed] marks it as news of something that did not work, which a tablet's settings show in red. */
    fun report(message: String?, failed: Boolean = false) {
        state = state.update("msg" to message, "msgError" to message.takeIf { failed })
    }

    fun lastFolderUri(): Uri? = preferences.getString("lastFolderUri", null)?.toUri()

    /**
     * Whether books put in a folder later are to come by themselves is asked once, with the first
     * folder added: the setting for it is off, and nothing told of it.
     */
    private fun offerFolderScan() {
        if (state.b("opt.autoScan") || preferences.getBoolean("folderScanAsked", false)) return
        preferences.edit { putBoolean("folderScanAsked", true) }
        state = state.update("folders.askScan" to true)
    }

    fun addFolder(uri: android.net.Uri) = scan(queueAfterActive = true) {
        val beforeIds = repository.library.value.books.mapTo(mutableSetOf(), Book::id)
        preferences.edit { putString("lastFolderUri", uri.toString()) }
        repository.addFolder(uri)
        offerFolderScan()
        val docId = if (uri.scheme == "file") uri.path.orEmpty() else android.provider.DocumentsContract.getTreeDocumentId(uri)
        val key = folderKey(uri.toString(), docId)
        val after = repository.library.value
        val addedCount = after.books.count { it.id !in beforeIds }
        val folderName = after.sources.firstOrNull { it.uri == uri.toString() }?.name
            ?: docId.substringAfterLast(':').substringAfterLast('/').ifEmpty { getApplication<Application>().getString(R.string.folder_untitled) }
        if (state.s("lib.source") == "folders") {
            state = state.update("lib.dir" to key, "lib.page" to 0)
        }
        report(getApplication<Application>().getString(R.string.tools_folder_added, folderName, addedCount))
    }

    /**
     * Replaces a folder an earlier build saved by its file path with [uri], the same folder
     * chosen in Android's file picker. Positions, notes, ink and settings of its books move to
     * the books found there.
     */
    fun relinkFolder(previousUri: String, uri: android.net.Uri) = scan(queueAfterActive = true) {
        val app = getApplication<Application>()
        preferences.edit { putString("lastFolderUri", uri.toString()) }
        repository.addFolder(uri)
        val previous = repository.library.value.sources.firstOrNull { it.uri == previousUri } ?: return@scan
        val (merged, total) = repository.mergeLegacyFolder(previous) { legacyDocumentUri(it)?.toString() }
        movePreferences(merged)
        state = state.update("lib.legacyLater" to false)
        report(if (merged.size == total) app.getString(R.string.legacy_folder_done, previous.name, total)
            else app.getString(R.string.legacy_folder_partial, previous.name, merged.size, total))
    }

    /** Carries settings saved under a book's old id, raw or digested, over to its new id. */
    private fun movePreferences(ids: Map<String, String>) {
        if (ids.isEmpty()) return
        val renames = ids.flatMap { (old, new) -> listOf(old to new, old.digest() to new.digest()) }
        val entries = preferences.all
        preferences.edit {
            for ((key, value) in entries) {
                val newKey = renames.fold(key) { k, (old, new) -> k.replace(old, new) }
                val newValue = if (value is String) renames.fold(value) { v, (old, new) -> v.replace(old, new) } else value
                if (newKey == key && newValue == value) continue
                if (newKey != key) {
                    if (entries.containsKey(newKey)) continue
                    remove(key)
                }
                when (newValue) {
                    is String -> putString(newKey, newValue)
                    is Int -> putInt(newKey, newValue)
                    is Long -> putLong(newKey, newValue)
                    is Float -> putFloat(newKey, newValue)
                    is Boolean -> putBoolean(newKey, newValue)
                    is Set<*> -> putStringSet(newKey, newValue.filterIsInstance<String>().toSet())
                }
            }
        }
    }

    /** Opens a book from a link: at [page] when it names one, else where it was left. */
    fun openDeepLink(bookId: String, page: Int?) {
        val match = books.entries.firstOrNull { (_, b) -> b.id == bookId }
        if (match == null) {
            pendingDeepLink = bookId to page
            return
        }
        pendingDeepLink = null
        open(match.value, match.key, citationPage = page)
    }

    /** Opens a book from a link and reads it aloud from where it was left, as the app icon's Listen asks. */
    fun listenDeepLink(bookId: String) {
        val match = books.entries.firstOrNull { (_, b) -> b.id == bookId }
        if (match == null) {
            pendingListen = bookId
            return
        }
        pendingListen = null
        open(match.value, match.key, onOpened = { startSpeech() })
    }

    fun openFile(uri: Uri, mime: String?) {
        fileWork?.cancel()
        fileWork = viewModelScope.launch {
            val app = getApplication<Application>()
            report(app.getString(R.string.tools_open_file_loading))
            try {
                val book = repository.openFile(uri, mime)
                updateCatalog(repository.library.value, loading = false)
                val id = checkNotNull(uiIds[book.id])
                report(null)
                open(book, id)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_open_file_error))
            }
        }
    }

    /**
     * Books chosen all at once in Android's file picker. One of them opens as a single choice always
     * has; several join the library and are counted in one message, with none of them opened. Each
     * file is kept as the single one is, with its read permission held for later openings.
     */
    fun addBooks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) return openFile(uris.first(), null)
        fileWork?.cancel()
        fileWork = viewModelScope.launch {
            val app = getApplication<Application>()
            report(app.getString(R.string.tools_files_adding))
            var added = 0
            for (uri in uris) {
                try {
                    repository.openFile(uri, null)
                    added++
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // A file that cannot be read does not keep the others out of the library.
                }
            }
            updateCatalog(repository.library.value, loading = false)
            report(
                if (added == 0) app.getString(R.string.tools_open_file_error)
                else app.getString(R.string.tools_files_added, added),
            )
        }
    }

    fun backup(uri: Uri, restore: Boolean) {
        if (backupWork?.isActive == true) return
        flushReaderEdits()
        val app = getApplication<Application>()
        backupWork = viewModelScope.launch {
            report(app.getString(R.string.tools_backup_working))
            try {
                lastWrite?.join()
                scrapbook.awaitWrites()
                beside?.scrapbook?.awaitWrites()
                notebookBeside?.scrapbook?.awaitWrites()
                if (restore) {
                    // The notebooks are about to be replaced: the page beside must not write its old pages over them.
                    closeNotebookBeside()
                    lastWrite?.join()
                    val result = repository.restoreBackup(uri)
                    inkHistories.clear()
                    carriedErased.clear()
                    refreshOpenBookAttachments()
                    refreshStudyNotebooks(reload = true)
                    report(if (result.unmatched == 0) {
                        app.getString(R.string.tools_backup_restored)
                    } else {
                        app.getString(R.string.tools_backup_partial, result.matched, result.unmatched)
                    })
                } else {
                    repository.exportBackup(uri)
                    report(app.getString(R.string.tools_backup_saved))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(if (restore) R.string.tools_backup_read_error else R.string.tools_backup_write_error))
            }
        }
    }

    private suspend fun refreshOpenBookAttachments() {
        val book = readingBook ?: return
        val active = document ?: return
        val since = inkWrites
        val notes = repository.readerNotes(book.id)
        val marks = repository.readerAttachments(book, "bookmark")
        val brought = notes.annotations.mapNotNull { (key, raw) -> ReaderAnnotation.decode(key, raw) }
        (active as? EpubDocument)?.learn(brought.map { it.target.locator } + marks.values)
        if (document !== active) return
        val id = state.i("r.book")
        updateAnnotations(brought)
        restoreInk(id, notes.ink, since)
        state = state.update("r.splitText.$id" to notes.text)
        loadBookmarks(marks)
        // A sync or a restored backup may have brought strokes the old drawing split kept.
        migrateSplitPad(book, notes.ink, notes.text)
    }

    fun scopeLocation(book: Book): Pair<String?, String?> {
        val folderId = state.s("lib.dir")
        val location = book.locations.firstOrNull { folderKey(it.source, it.folder) == folderId }
        return location?.let { it.source to it.folder } ?: (null to null)
    }

    fun dispatch(action: String) {
        // The paper is the app's, not one page's: a ground chosen on one of two books is the other's too.
        if (action.startsWith("set:r.bg:") || action.startsWith("set:r.night:") || action == "zact:night") {
            beside?.dispatch(action)
        }
        try {
            state.whileFinished(action)?.let(::dispatchAction)
        } finally {
            persistTabs()
            updateCoverage()
            // The pen is one for both books: what was chosen on one is the other's too.
            (leader ?: beside)?.takeShared(this)
            followLinkedPage()
            // Two notebooks stand side by side only on the notebook's own screen: leaving it ends the pair.
            if (notebookBeside != null && (state.s("screen") != "notes" || state.b("notes.browse"))) closeNotebookBeside()
        }
    }

    private var columnsBeforeSpread: String? = null

    /**
     * The columns setting to go back to when the second page of a book laid out for the page is
     * closed: what it was before, unless that would still show two ([autoIsTwo]: "automatic"
     * lays two columns in the view as it is), in which case one.
     */
    fun columnsAfterSpread(autoIsTwo: Boolean): String =
        io.github.zaryob.fumiha.reader.columnsAfterSpread(columnsBeforeSpread, autoIsTwo)

    /** Two pages of this book stand side by side and turn together. */
    private fun pagesLinked(): Boolean =
        state.s("r.split") == "doc" && state.b("r.compare.linked") && comparisonDocument != null && comparisonDocument === document

    private fun unlinkPages() {
        if (state.b("r.compare.linked")) state = state.update("r.compare.linked" to false)
    }

    /** The page beside is the one after the book's own, for as long as the two turn together. */
    private fun followLinkedPage() {
        if (!pagesLinked()) return
        val next = (state.i("r.page") + 1).coerceAtMost(state.document.pages)
        if (state.i("r.compare.page") != next) state = state.update("r.compare.page" to next, "r.compare.previous" to 0)
    }

    /**
     * A second book open beside this one: a whole reader of its own, so the book keeps its place,
     * its marks, its look and its handwriting exactly as it does when read alone.
     */
    var beside: ReadingModel? by mutableStateOf(null)
        private set

    /** Of the two books side by side, the second was touched last. */
    private var besideTouched by mutableStateOf(false)

    /**
     * The second book is the one the menu and the tools belong to: it was touched last, and the
     * two books are what is on screen. Away from them, in the library or a notebook, this reader
     * is the only one there is.
     */
    val besideFront: Boolean get() = besideTouched && beside != null && state.s("screen") == "reader"

    /** The reader whose book was touched last. */
    val front: ReadingModel get() = beside?.takeIf { besideFront } ?: this

    /** The reader whose page was written on last, where undoing starts. */
    private var lastWritten: ReadingModel? = null

    /** The book of [reader] was touched: the menu, the tools and the keys are that book's now. */
    fun touched(reader: ReadingModel) {
        val second = beside ?: return
        val onSecond = reader === second
        if (onSecond == besideTouched) return
        // One menu on screen: the book left behind closes its own.
        front.putMenuAway()
        besideTouched = onSecond
        updateReadingSession()
        second.updateReadingSession()
    }

    private fun putMenuAway() {
        if (state.b("r.menu")) state = state.update("r.menu" to false, "r.panel" to null, "r.more" to null)
    }

    private fun takeShared(from: ReadingModel) {
        val pen = from.state.value("r.pen")
        if (state.value("r.pen") != pen) state = state.update("r.pen" to pen)
    }

    /** The state the screen is drawn from: the book touched last, with the two pages' layout over it. */
    fun frontState(): UiState {
        val second = beside ?: return state
        val place = if (document != null) "${state.i("r.page")} / ${state.document.pages}" else ""
        val shown = if (besideFront) {
            io.github.zaryob.fumiha.reader.besideFrontView(second.state, state, readingBook?.title.orEmpty(), place)
        } else state.update(
            // The book beside is named as it is now: another may have been opened in its place.
            "r.compare.title" to (second.readingBook?.title ?: state.s("r.compare.title")),
            "r.compare.place" to if (second.document != null) "${second.state.i("r.page")} / ${second.state.document.pages}" else "",
        )
        // The pen bar's undo reaches the other book's page too, once this one has nothing left.
        val other = if (besideFront) this else second
        return shown.update("r.compare.undo" to other.canStepInk("undo"), "r.compare.redo" to other.canStepInk("redo"))
    }

    /** Whether the page in view has a pen step to take back ("undo") or to do again ("redo"). */
    private fun canStepInk(step: String): Boolean =
        state.b("r.inkHistory.${inkPath(state.i("r.book"), state.inkSheet())}.$step")

    /**
     * Puts [action] to [reader], one of the two books side by side. What stands beside what, and
     * how the two pages are laid, is this reader's to keep, whichever book the menu is open on.
     */
    fun dispatchTo(reader: ReadingModel, action: String) {
        val second = beside
        if (second == null) {
            dispatch(action)
            return
        }
        val command = action.substringBefore(':')
        if (io.github.zaryob.fumiha.reader.isBesideFrameAction(action)) {
            if (reader === second && io.github.zaryob.fumiha.reader.besideFrameActionEnds(action)) {
                // The book the menu is open on stays; the other one makes way for what was chosen.
                promoteBeside(action.takeUnless { it == "compare:close" || it == "set:r.split:null" })
            } else dispatch(action)
            return
        }
        if (reader === this && command == "tabclose" && action.substringAfter(':').toIntOrNull() == state.i("r.book")) {
            // This book is closed; the one beside it stays, alone.
            promoteBeside(action)
            return
        }
        val target = if (command == "undo" || command == "redo") {
            // Undoing starts on the page written last and goes on to the other when that one has no step left.
            val written = lastWritten?.takeIf { it === this || it === second } ?: reader
            val unwritten = if (written === second) this else second
            if (!written.canStepInk(command) && unwritten.canStepInk(command)) unwritten else written
        } else reader
        if (command in INK_WRITES) lastWritten = reader
        val inReader = target.state.s("screen") == "reader"
        target.dispatch(action)
        if (target === second && inReader && second.state.s("screen") != "reader") {
            // The book beside was closed or left: it goes, and leaving the reader takes this one too.
            closeComparison()
            if (command != "tabclose" && command != "back") dispatch(action)
        }
    }

    /** A stroke the pen engine wrote on [reader]'s page, so undoing starts there. */
    fun wroteOn(reader: ReadingModel) {
        lastWritten = reader
    }

    /** The page of the book beside, kept on the screen while its book opens in this reader. */
    var heldPage by mutableStateOf<io.github.zaryob.fumiha.reader.HeldPage?>(null)

    /** Takes the picture of a reader's page, given the number of its book; the screen's to do. */
    var pagePicture: ((ReadingModel, Int) -> io.github.zaryob.fumiha.reader.HeldPage?)? = null

    /** The book beside takes this reader's place, alone; [then] is done once it has opened. */
    private fun promoteBeside(then: String?) {
        val second = beside ?: return
        val book = second.readingBook
        val id = book?.let { uiIds[it.id] }
        heldPage = id?.let { pagePicture?.invoke(second, it) }
        closeComparison()
        if (book == null || id == null) return
        open(book, id, onOpened = then?.let { action -> { dispatch(action) } })
    }

    /**
     * A page that is put beside the book for the first time closes the pen, as it changes what the
     * pen would write on. Choosing another book for a side that already stands does not: the pen
     * bar was opened to stay, and stays through the change.
     */
    private fun penStaysBesideAnother(): Boolean = state.b("r.pen.on") && state.s("r.split") in listOf("doc", "other")

    private fun openBeside(id: Int) {
        val book = book(id) ?: return
        val menu = sidePageMenuStays()
        val pen = penStaysBesideAnother()
        closeComparison()
        val reader = ReadingModel(getApplication(), SavedStateHandle(), this)
        reader.state = reader.state.update(
            "r.epd" to state.b("r.epd"), "r.light.temperature" to state.b("r.light.temperature"),
            "r.landscape" to state.b("r.landscape"),
        )
        reader.windowSmallestWidthDp = windowSmallestWidthDp
        reader.readerForeground = readerForeground
        reader.onNotificationNeeded = onNotificationNeeded
        beside = reader
        besideTouched = false
        state = state.update(
            "r.split" to "doc", "r.menu" to menu, "r.pen.on" to pen,
            "r.compare" to mapOf("reader" to true, "book" to id, "title" to book.title),
        )
        reader.openDeepLink(book.id, null)
    }

    /** The reader of the second notebook, while two notebooks stand side by side. */
    var notebookBeside by mutableStateOf<ReadingModel?>(null)
        private set

    /** Of the two notebooks side by side, the second was touched last. */
    private var notebookBesideTouched by mutableStateOf(false)
    private var notebookPairFollow: Job? = null

    /** The notebook of the page beside that was closed last; its writes may still be on their way to the store. */
    private var closedNotebook: ScrapbookController? = null

    /** The reader whose notebook was touched last: the menu and the pen bar are that notebook's. */
    val notebookFront: ReadingModel get() = notebookBeside?.takeIf { notebookBesideTouched } ?: this

    /** The notebook of [reader] was touched: the menu and the pen bar are that notebook's now. */
    fun notebookTouched(reader: ReadingModel) {
        val second = notebookBeside ?: return
        notebookBesideTouched = reader === second
    }

    /** The state the first notebook's page is drawn from, naming the notebook that stands beside it now. */
    fun notebookFirstState(): UiState {
        val beside = notebookBeside?.let { second -> second.scrapbook.notebookId.ifEmpty { second.state.s("notes.active") } }
        return if (beside == null || beside == state.s("notes.pair")) state else state.update("notes.pair" to beside)
    }

    /** The state the second notebook's page is drawn from: its own notebook on this reader's screen. */
    fun notebookPairState(): UiState {
        val second = notebookBeside ?: return state
        return io.github.zaryob.fumiha.reader.notebookPairView(second.state, state, scrapbook.notebookId)
    }

    /** The notebook [id] was opened, here or on the page beside: the first reader keeps the order, for its library shows it. */
    private fun noteOpened(id: String) = (leader ?: this).reduce("noteOpened:$id")

    /**
     * Opens the notebook [id] beside the one on screen, in a reader of its own: each of the two
     * saves to its own notebook only. The notebook that is open already is never opened again
     * beside itself.
     */
    private fun openNotebookBeside(id: String) {
        val own = scrapbook.notebookId.ifEmpty { state.s("notes.active") }
        if (leader != null || state.s("screen") != "notes" || state.b("notes.browse")) return
        if (!io.github.zaryob.fumiha.reader.notebookPairAllowed(id, own, state.studyNotebooks().map { it.id })) return
        if (notebookBeside?.scrapbook?.notebookId == id) return
        closeNotebookBeside()
        scrapbook.finishEditing()
        val reader = ReadingModel(getApplication(), SavedStateHandle(), this)
        reader.state = reader.state.update(
            "r.epd" to state.b("r.epd"), "r.light.temperature" to state.b("r.light.temperature"),
            "r.landscape" to state.b("r.landscape"),
            "screen" to "notes", "notes.browse" to false, "notes.active" to id,
            "notes.list" to state.value("notes.list"), "notes.byBook" to state.value("notes.byBook"),
        )
        reader.windowSmallestWidthDp = windowSmallestWidthDp
        reader.readerForeground = readerForeground
        reader.onNotificationNeeded = onNotificationNeeded
        notebookBeside = reader
        notebookBesideTouched = false
        state = state.update("notes.pair" to id)
        noteOpened(id)
        // What the second notebook has to say, a file written out or a fault, is said on this screen.
        notebookPairFollow = viewModelScope.launch {
            snapshotFlow { reader.state.s("msg") to reader.state.s("exportedFileUri") }.collect { (message, exported) ->
                if (exported.isNotEmpty()) {
                    state = state.update(
                        "exportedFileUri" to exported, "exportedFileName" to reader.state.s("exportedFileName"),
                        "exportedFileMime" to reader.state.s("exportedFileMime"),
                    )
                }
                if (message.isNotEmpty()) report(message)
            }
        }
        reader.refreshStudyNotebooks(id)
    }

    /** Closes the second notebook: what was written in it is saved first, and whoever reads next waits for that. */
    private fun closeNotebookBeside() {
        val second = notebookBeside ?: return
        notebookPairFollow?.cancel()
        notebookPairFollow = null
        second.scrapbook.pending = null
        second.scrapbook.cancelDrag()
        second.scrapbook.finishEditing()
        second.scrapbook.flush()
        second.release()
        write { second.scrapbook.awaitWrites() }
        // Whoever opens that notebook next reads it only after its last pages are stored.
        closedNotebook = second.scrapbook
        notebookBeside = null
        notebookBesideTouched = false
        state = state.update("notes.pair" to null)
        loadNotebookPreviews()
    }

    /** The second notebook stays, alone, in this reader's place; [then] is done once it is open here. */
    private fun keepNotebookBeside(then: String?) {
        val second = notebookBeside ?: return
        val id = second.scrapbook.notebookId.ifEmpty { second.state.s("notes.active") }
        closeNotebookBeside()
        if (id.isEmpty()) return
        scrapbook.finishEditing()
        scrapbook.flush()
        reduce("noteSelect:$id")
        refreshStudyNotebooks(id)
        if (then != null) viewModelScope.launch {
            // The notebook is read from the store first: what comes next is done to it, not to the one that left.
            notebookRefresh?.join()
            if (scrapbook.notebookId == id) dispatch(then)
        }
    }

    /**
     * Puts [action] to [reader], one of two notebooks side by side. What is a notebook's own is
     * done by its own reader; the pen in hand, the settings and how the pages are laid are this
     * reader's, whichever notebook the menu is open on.
     */
    fun dispatchToNotebook(reader: ReadingModel, action: String) {
        val second = notebookBeside
        if (second == null) {
            dispatch(action)
            return
        }
        val firstId = scrapbook.notebookId.ifEmpty { state.s("notes.active") }
        val secondId = second.scrapbook.notebookId.ifEmpty { second.state.s("notes.active") }
        when (io.github.zaryob.fumiha.reader.notebookPairRoute(action, reader === second, firstId, secondId)) {
            io.github.zaryob.fumiha.reader.NotebookPairRoute.Own -> if (reader === second) second.dispatch(action) else dispatch(action)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.First -> dispatch(action)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.EndThenFirst -> {
                closeNotebookBeside()
                dispatch(action)
            }
            io.github.zaryob.fumiha.reader.NotebookPairRoute.KeepThenFirst -> keepNotebookBeside(action)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.Close ->
                if (reader === second) closeNotebookBeside() else keepNotebookBeside(null)
            io.github.zaryob.fumiha.reader.NotebookPairRoute.CloseOther ->
                if (reader === second) keepNotebookBeside(null) else closeNotebookBeside()
        }
    }

    /** Lets go of the second reader: what it still has to save is handed on, and its book is closed. */
    private fun release() {
        keepOpenDrafts()
        onCleared()
        viewModelScope.cancel()
    }

    private fun dispatchAction(action: String) {
        val command = action.substringBefore(':')
        // However the page is left, what was being written over it stays. Back has its own order, below.
        if (command != "back") {
            val left = state.draftsLeftBy(action)
            left.forEach(::dispatchAction)
            if (left.isNotEmpty() && closesOnly(action)) return
        }
        // Whatever is asked for other than more writing may take the page away: it says first what its notes stand by.
        if (command !in INK_WRITES && command != "undo" && command != "redo" && command != "messageOver") anchorWaitingInk()
        val payload = action.substringAfter(':', "")
        // However a note is left, what was written in it stays.
        state.noteLeftBy(action)?.let { note ->
            val withQuote = state.quoteGoesWith(note, action)
            keepOpenNote(tell = note.toldAfter(action))
            if (withQuote) quoteOfNote(state.s("r.tool.id"))
        }
        // What the columns were before the book was laid in two, to go back to when the second closes.
        if (action == "set:r.a.cols:2" && state.s("r.a.cols", "auto") != "2") columnsBeforeSpread = state.s("r.a.cols", "auto")
        when (command) {
            "catalog" -> catalogAction(payload)
            "openNote" -> catalogNotes[payload]?.let { result ->
                val id = uiIds[result.bookId] ?: return
                book(id)?.let { open(it, id, result) }
            }
            "resetBookAppearance" -> resetBookAppearance()
            "saveDefaultAppearance" -> saveDefaultAppearance()
            "resetPdfAppearance" -> resetPdfAppearance()
            "gotoOpen" -> state = state.update("r.goto" to true, "r.menu" to false, "r.panel" to null)
            "gotoClose" -> state = state.update("r.goto" to false)
            "highlightEpubSelection" -> saveMark("", "highlight")
            "savePdfFolderAppearance" -> savePdfFolderAppearance()
            "resetPdfFolderAppearance" -> resetPdfFolderAppearance()
            "tabclose" -> {
                val next = state.reduce(action).takeIf { it.s("screen") == "reader" }?.i("r.book")
                // The book taking over opens first, so the one being closed is saved under its own id.
                if (next != null && next != state.i("r.book")) book(next)?.let { open(it, next) }
                reduce(action)
            }
            "open", "book" -> {
                val id = payload.toIntOrNull() ?: return
                if (command == "book" && state.b("lib.select")) reduce(action)
                else book(id)?.let { open(it, id) }
            }
            "finish" -> payload.toIntOrNull()?.let(::book)?.let { book ->
                write { if (book.progress == 100) repository.resetReadingPosition(book) else repository.progress(book, BOOK_FINISHED) }
            }
            "zone" -> {
                if (closeFloatingBar()) return
                if (state.b("r.menu") || !state.readerTouchEnabled()) reduce(action)
                else when (val zone = state.readerZones().getOrNull(payload.toIntOrNull() ?: -1)) {
                    "next" -> dispatch("turn:1")
                    "prev" -> dispatch("turn:-1")
                    "nextch" -> dispatch("ch:1")
                    "prevch" -> dispatch("ch:-1")
                    "backpos", "bm" -> dispatch(zone)
                    "notebook" -> dispatch("notebookOpen")
                    "fplus", "fminus" -> if (document is EpubDocument || document is PagedTextDocument) {
                        reduce("step:r.f.size:${if (zone == "fplus") 1 else -1}:12:36")
                    }
                    "menu", "goto", "toc" -> reduce("zact:$zone")
                }
            }
            // A typed page of a flowing book opens the screen numbered so; before its screens are counted
            // the number is a position, sought by its share of the book.
            "epubPage" -> {
                val page = action.substringAfter(':').toIntOrNull() ?: 1
                val epub = document as? EpubDocument
                val place = state.placeOfScreen(page)?.let { (file, screen, screens) -> epub?.screenPlace(file, screen, screens) }
                if (epub != null && place != null) {
                    if (jumpEpub(epub, place)) state = state.update("r.menu" to false, "r.panel" to null, "r.goto" to false)
                } else navigate("epubSeek:${io.github.zaryob.fumiha.reader.typedPageShare(page, state.document.pages)}")
            }
            "turn", "unturn", "jump", "ch", "backpos", "forwardpos", "bookmarkGo", "epubSeek" -> navigate(action)
            CHAPTER_HEAD -> {
                val page = action.substringAfter(':').toIntOrNull() ?: return
                // The chapter may begin on the page in view, which a jump to that page would take as done.
                val epub = document as? EpubDocument
                if (epub != null) epub.locator(page, chapter = true)?.let { jumpEpub(epub, it) } else navigate("jump:$page")
            }
            "bookMap" -> showBookMap()
            "closeBookMap" -> bookMap = null
            "bookMapEntry" -> payload.toIntOrNull()?.let { bookMap?.entries?.getOrNull(it) }?.let(::jumpFromMap)
            "bookMapSeek" -> payload.toIntOrNull()?.let { target ->
                val map = bookMap ?: return
                bookMap = null
                navigate(if (map.epub) "epubSeek:$target" else "jump:$target")
            }
            "bookMapReturn" -> {
                bookMap = null
                navigate("backpos")
            }
            "pdfText" -> showPdfText()
            "pdfTextOffer" -> settleTextOffer(read = payload == "read")
            "pdfReflowOcr" -> loadPdfReflow(forceOcr = true)
            "pdfReflowRetry" -> loadPdfReflow(forceOcr = false, forceReload = true)
            "pdfReflowBack" -> dispatch("set:r.pdf.layout:${if (isPhoneScreen()) "crop" else "page"}")
            "pdfOcr" -> showPdfOcr()
            "pdfOcrScanPage" -> {
                val page = state.i("r.page").coerceAtLeast(1)
                showPdfOcr()
                startPdfOcr("$page:$page")
            }
            "pdfOcrStart" -> startPdfOcr(payload)
            "pdfOcrStop" -> stopPdfOcr()
            "share" -> when (payload) {
                "stop" -> stopNearbySend()
                "take" -> takeNearby()
                "refuse" -> refuseNearby()
            }
            "closePdfOcr" -> closePdfOcr()
            "pdfTextTurn" -> payload.toIntOrNull()?.takeIf { it == -1 || it == 1 }?.let { direction ->
                val view = pdfText ?: return
                val next = view.page + direction
                if (next in 1..view.pages) showPdfText(next)
            }
            "closePdfText" -> closePdfText()
            "pdfTextSelect" -> if (pdfText?.content?.recognized == true) {
                closePdfText()
                startPdfSelection()
            }
            "pdfTextSize" -> payload.toIntOrNull()?.takeIf { it == -2 || it == 2 }?.let { change ->
                pdfTextSize = (pdfTextSize + change).coerceIn(14, 32)
                preferences.edit { putInt("pdf.textSize", pdfTextSize) }
                pdfText = pdfText?.copy(fontSize = pdfTextSize)
            }
            "quick" -> quickTool(payload)
            "qbt", "qbm", "qbmove" -> if (payload.substringBefore(':') in liveReaderQuickTools) reduce(action)
            "find" -> if (state.b("r.searchSupported")) reduce(action)
            "searchBook" -> searchBook()
            "searchHit" -> if (payload.startsWith("bookmark:")) {
                payload.substringAfter(':').toIntOrNull()?.let { page ->
                    navigate("bookmarkGo:$page")
                    state = state.update("r.menu" to false, "r.panel" to null)
                }
            } else {
                searchHits.getOrNull(payload.toIntOrNull() ?: -1)?.let { openTarget(it, found = true) }
            }
            "pdfPreview" -> if (document is FixedPageDocument) {
                bookMap = null
                pdfPreviewFirstPage = state.i("r.page")
                state = state.update("r.pdf.grid" to (payload.toIntOrNull()?.takeIf { it == 4 || it == 9 } ?: 1),
                    "r.pdf.previewTarget" to null, "r.pdf.previewFocus" to null, "r.menu" to false)
            }
            "pdfPreviewColumns" -> payload.toIntOrNull()?.takeIf { it == 4 || it == 9 }?.let { columns ->
                if (state.i("r.pdf.grid") > 1) state = state.update("r.pdf.grid" to columns)
            }
            "pdfPreviewScroll" -> payload.toIntOrNull()?.takeIf { it in 1..state.document.pages }?.let { page ->
                if (state.i("r.pdf.grid") > 1) state = state.update("r.pdf.previewTarget" to page, "r.pdf.previewFocus" to page)
            }
            "pdfPreviewArrived" -> if (payload.toIntOrNull() == state.i("r.pdf.previewTarget")) {
                state = state.update("r.pdf.previewTarget" to null)
            }
            "previewJump" -> {
                state = state.update("r.pdf.grid" to 1)
                navigate("jump:$payload")
            }
            "pdfSelect" -> startPdfSelection()
            "pdfCropSelect" -> if (document is FixedPageDocument) {
                state = state.update(
                    "r.pdf.cropSelect" to true,
                    "r.pdf.regionSelect" to false,
                    "r.menu" to false,
                    "r.panel" to null,
                    "msg" to getApplication<Application>().getString(io.github.zaryob.fumiha.reader.R.string.tools_pdf_draw_crop_hint),
                )
            }
            "pdfRegionSelect" -> if (document is FixedPageDocument) {
                state = state.update(
                    "r.pdf.regionSelect" to true,
                    "r.pdf.cropSelect" to false,
                    "r.menu" to false,
                    "r.panel" to null,
                    "msg" to getApplication<Application>().getString(io.github.zaryob.fumiha.reader.R.string.tools_pdf_draw_region_hint),
                )
            }
            "pdfRegionClear" -> if (document is FixedPageDocument) {
                state = state.update("r.pdf.regions" to emptyList<String>(), "r.pdf.column" to 0, "r.pdf.panX" to 0, "r.pdf.panY" to 0)
            }
            "pdfManualCropReset" -> if (document is FixedPageDocument) {
                state = state.update("r.pdf.cropRect" to "", "r.pdf.cropRectOdd" to "", "r.pdf.panX" to 0, "r.pdf.panY" to 0)
            }
            "back" -> {
                val layer = backLayer()
                when {
                    // The question from a nearby device stands over everything else on screen.
                    layer == BackLayer.NearbyReceive -> refuseNearby()
                    pdfOcr != null -> closePdfOcr()
                    pdfText != null -> closePdfText()
                    bookMap != null -> bookMap = null
                    // A note, a dictionary card or any other open tool is on top of the page: Back
                    // puts it away before anything under it.
                    layer == BackLayer.ToolCard -> dismissTool()
                    state.b("r.scrap.full") -> closeScrapbookOverlay()
                    state.draftsLeftBy(action).isNotEmpty() -> state.draftsLeftBy(action).forEach(::dispatchAction)
                    state.value("r.returnNote.scrapPage") != null && !state.b("r.menu") -> returnToNotebook()
                    state.b("r.scrap.highlights") -> state = state.update("r.scrap.highlights" to false)
                    state.b("r.pdf.cropSelect") || state.b("r.pdf.regionSelect") -> {
                        state = state.update("r.pdf.cropSelect" to false, "r.pdf.regionSelect" to false, "msg" to "")
                    }
                    state.b("r.pdf.select") -> {
                        pdfSelectionJob?.cancel()
                        state = state.update("r.pdf.select" to false, "msg" to "")
                    }
                    layer == BackLayer.Selection && state.s("r.tool.mode").isNotEmpty() -> dismissTool()
                    layer == BackLayer.NotebookPen -> {
                        scrapbook.penPanel = null
                        scrapbook.putPenAway()
                    }
                    // The page beside the book closes as its own button closes it: the notebook is
                    // remembered and saved, a translation stopped, a second book put away.
                    layer == BackLayer.SidePage -> dispatch(sideCloseActionOf(state))
                    layer == BackLayer.NearbySend -> stopNearbySend()
                    layer == BackLayer.SyncOffer -> settleSyncOffer()
                    layer == BackLayer.TextOffer -> settleTextOffer(read = false)
                    state.s("screen") == "notes" && !state.b("notes.browse") && state.b("notes.fromShelf") -> dispatch("notesIndex")
                    else -> reduce(action)
                }
            }
            // An old shortcut may still name the removed drawing split; it opens the notebook.
            "set" -> {
                reduce(action)
                if (payload == "r.split:ink" || payload == "r.split:text") openBookNotebookBeside()
            }
            "bm" -> toggleBookmark()
            "bmdel" -> payload.toIntOrNull()?.let(::deleteBookmark)
            "reader" -> when (payload.substringBefore(':')) {
                "pan" -> movePdf(payload)
                "tap" -> if (!closeFloatingBar()) handlePdfTap(payload.substringAfter(':'))
                "select" -> selectPdf(payload.substringAfter(':'))
                "selectHandle" -> movePdfSelectionHandle(payload.substringAfter(':'))
                "cropRect" -> applyPdfDrawRect(payload.substringAfter(':'), regionMode = false)
                "customRegion" -> applyPdfDrawRect(payload.substringAfter(':'), regionMode = true)
            }
            "saveMark", "saveUnderline" -> saveMark(payload, if (command == "saveUnderline") "underline" else "highlight")
            "markSelection" -> if (payload in ANNOTATION_STYLES) {
                if (state.s("r.tool.mode") == "annotation") restyleMark(payload) else saveMark("", payload)
            }
            "annotationInspect" -> inspectMark(payload)
            "annotationGo" -> annotations.firstOrNull { it.id == payload }?.let { dismissTool(); openTarget(it.target) }
            "annotationEdit" -> editMark(payload)
            "annotationDelete" -> deleteMark(payload)
            "annotationDeleteBatch" -> deleteMarkBatch(withQuotes = action == DELETE_NOTES_AND_QUOTES)
            "removedRestore" -> restoreRemoved()
            "removedDismiss" -> forgetRemoved()
            "inkGo" -> openInk(payload)
            "inkMarks" -> showInkMarks()
            "inkMarkTexts" -> refreshInkMarkTexts()
            "inkMark", "inkMarkOcr" -> payload.toIntOrNull()?.let { extractInkMark(it, forceOcr = command == "inkMarkOcr") }
            "inkMarkAt" -> {
                val page = payload.substringBefore(':').toIntOrNull()
                val index = payload.substringAfter(':', "").toIntOrNull()
                if (page != null && index != null) {
                    if (document is EpubDocument) openEpubInk(page, index) else extractInkMark(index, page = page)
                }
            }
            "dictionary" -> lookupDefinition()
            "wordElsewhere" -> showTextApps(payload)
            "wordElsewhereTranslate" -> showTextApps(payload, toTranslate = true)
            "translateSelection" -> translateSelection()
            "translatePage" -> translateCurrentPage()
            "translateDownload" -> translateCurrentPage(allowDownload = true, wifiOnly = payload != "any")
            "translateSelDownload" -> translateSelection(allowDownload = true, wifiOnly = payload != "any")
            "translatePacks" -> lookForPacks()
            "translatePackStop" -> offlineTranslator.packs.stop(payload.split('+').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty {
                listOf(state.s("r.translate.src", "en").ifBlank { "en" }, state.s("r.translate.dst", "tr").ifBlank { "tr" })
            })
            "translateOpen" -> openAwaitedTranslation()
            "translateLang" -> {
                val side = payload.substringBefore(':')
                val code = normalizeTranslationLang(payload.substringAfter(':', ""), if (side == "src") "en" else "tr")
                if (side == "src" || side == "dst") {
                    preferences.edit { putString("r.translate.$side", code) }
                    val autoFlag = if (side == "src") arrayOf("r.translate.srcAuto" to false, "r.translate.unsupportedLang" to "") else emptyArray()
                    state = state.update("r.translate.$side" to code, *autoFlag)
                    if (state.s("r.tool.mode") == "translate") translateSelection()
                    if (state.s("r.split") == "translate") translateCurrentPage()
                }
            }
            "translateSwap" -> {
                val src = state.s("r.translate.src", "en").ifBlank { "en" }
                val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
                preferences.edit {
                    putString("r.translate.src", dst)
                    putString("r.translate.dst", src)
                }
                state = state.update("r.translate.src" to dst, "r.translate.dst" to src, "r.translate.srcAuto" to false, "r.translate.unsupportedLang" to "")
                if (state.s("r.tool.mode") == "translate") translateSelection()
                if (state.s("r.split") == "translate") translateCurrentPage()
            }
            "pdfTonePreview" -> {
                val key = payload.substringBefore(':')
                if (key in listOf("contrast", "enh", "bleach")) {
                    val preview = payload.substringAfter(':', "").toIntOrNull()?.coerceIn(0, 100)
                    state = state.update("r.tonePreview.$key" to preview)
                }
            }
            "findSelection" -> findSelection()
            "dictionarySource" -> payload.toLongOrNull()?.let { id ->
                preferences.edit { putLong("dictionary.source", id) }
                lookupDefinition(fallBack = false)
            }
            "dictionaryRemoveRequest" -> if (dictionaryWrite?.isActive != true) {
                val id = payload.toLongOrNull()
                val source = state.list("dictionarySources").filterIsInstance<DictionarySource>().firstOrNull { it.id == id }
                if (source != null) state = state.update("dictionaryPendingRemoval" to source)
            }
            "dictionaryRemoveCancel" -> state = state.update("dictionaryPendingRemoval" to null)
            "dictionaryRemoveConfirm" -> removeDictionary()
            "dismissTool" -> dismissTool()
            "tts" -> if (narration?.isActive == true) stopSpeech() else startSpeech()
            "ttsHere" -> draftSelection?.let { here ->
                stopSpeech()
                dismissTool()
                startSpeech(here)
            }
            "ttsPause" -> toggleSpeechPause()
            "ttsSkip" -> payload.toIntOrNull()?.let(::skipSpeech)
            "ttsHold" -> holdSpokenSentence()
            "ttsSpeed" -> payload.toDoubleOrNull()?.let(::setSpeechSpeed)
            "ttsVoices" -> showVoices()
            "showLicenses" -> showLicenses(payload)
            "ttsVoice" -> chooseVoice(payload)
            "ttsEngine" -> chooseEngine(payload)
            "ttsSoft" -> {
                preferences.edit { putBoolean(SOFT_VOICE, !softVoice()) }
                state = state.update("r.voice.soft" to softVoice())
            }
            "ttsDownload" -> VoiceDownload.start(neuralVoice, preferences)
            "ttsDownloadStop" -> VoiceDownload.stop(preferences)
            "ttsUpgrade" -> {
                state = state.update("r.voice.offer" to 0)
                VoiceDownload.upgrade(neuralVoice, getApplication(), asked = true)
            }
            "ttsUpgradeLater" -> state = state.update("r.voice.offer" to 0)
            "sleepAskLater" -> state = state.update("r.sleepAsk" to false)
            "sleepAllow" -> onSleepPermission?.invoke()
            "ttsRemoveAsk" -> state = state.update("r.voice.removing" to payload.toBoolean())
            "ttsRemove" -> {
                stopSampling()
                if (narration?.isActive == true && speaksNaturally()) stopSpeech()
                stopPreparing()
                // A faster network may be arriving behind the reader's back; it would leave a file behind.
                VoiceDownload.stop(preferences)
                neuralVoice.remove()
                preparedSpeech(getApplication()).clear()
                preferences.edit { remove(SPEECH_VOICE).remove(NATURAL_VOICE) }
                VoiceDownload.now.value = VoiceFetch()
                state = state.update("r.voice.removing" to false).update(*voiceFields())
            }
            "ttsName" -> showSpokenName(payload.ifEmpty { state.s("r.tool.text") })
            "ttsNameTry" -> sampleVoice(payload, speechLocale())
            "ttsNameSave" -> saveSpokenName(state.s("r.tool.name"), payload.trim().take(120))
            "ttsPrepare" -> prepareChapter()
            "ttsPreparedClear" -> viewModelScope.launch {
                withContext(Dispatchers.IO) { preparedSpeech(getApplication()).clear() }
                state = state.update("r.prep.megabytes" to 0)
            }
            "ttsSleep" -> setSleepTimer(payload.toIntOrNull() ?: 0)
            "compare" -> when (payload) {
                // A book laid out for the page shows its second page as the second column of the
                // same layout; a book of fixed pages shows it beside, turning with the first.
                "same" -> if (document is EpubDocument) {
                    closeComparison()
                    if (state.s("r.split").isNotEmpty()) dispatch("split:${state.s("r.split")}")
                    dispatch("set:r.a.cols:2")
                } else showSameDocument()

                "choose" -> {
                    val menu = sidePageMenuStays()
                    val pen = penStaysBesideAnother()
                    closeComparison()
                    state = state.update("r.split" to "other", "r.menu" to menu, "r.pen.on" to pen)
                }
                "close" -> closeComparison()
                else -> payload.toIntOrNull()?.let(::openComparison)
            }
            // Two pages of one book turn as one; a page sent somewhere of its own is turned apart from then on.
            "compareTurn" -> if (pagesLinked()) navigate("turn:${payload.toIntOrNull() ?: 0}")
                else changeComparisonPage(state.i("r.compare.page") + (payload.toIntOrNull() ?: 0))
            "compareJump" -> payload.toIntOrNull()?.let {
                unlinkPages()
                changeComparisonPage(it)
            }
            "compareReturn" -> {
                unlinkPages()
                changeComparisonPage(state.i("r.compare.previous"))
            }
            "compareLink" -> if (comparisonDocument != null && comparisonDocument === document) {
                state = state.update("r.compare.linked" to !state.b("r.compare.linked"))
            }
            "compareBookmark" -> {
                val page = state.i("r.compare.page")
                val marks = state.ints("r.compare.bookmarks")
                state = state.update("r.compare.bookmarks" to if (page in marks) marks - page else marks + page)
            }
            "split" -> {
                if (state.s("r.split") in listOf("doc", "other")) closeComparison()
                // A shortcut or a saved state from before the drawing split was removed names it.
                val mode = payload.let { if (it == "ink") "text" else it }
                    .takeIf { it == "text" || it == "translate" } ?: return
                val current = state.s("r.split").let { if (it == "ink") "text" else it }
                val next = if (mode == current) null else mode
                if (next != "text") {
                    // The notebook kept open beside the book is the book's, as one opened over it is.
                    if (current == "text") rememberBookNotebook()
                    scrapbook.pending = null
                    scrapbook.cancelDrag()
                    scrapbook.finishEditing()
                    scrapbook.flush()
                }
                if (next != "translate") pageTranslationJob?.cancel()
                state = state.update("r.split" to next, "r.scrap.highlights" to false,
                    "r.pen.on" to penAfterSplitChange(next, state.b("r.pen.on")), "r.menu" to sidePageMenuStays(), "r.pen.surface" to null)
                if (next == "text") openBookNotebookBeside()
                if (next == "translate") translateCurrentPage()
            }
            "ink", "inksplit", "inkFill", "inkTextCommit", "eraseink", "erasesplit", "eraseInkBatch", "eraseInkAt", "inkCopy", "undo", "redo", "clearink" -> changeInk(command, payload)
            // Strokes the page only carries from another layout, by their names.
            "eraseInkCarried" -> eraseCarried(payload.substringAfter(':').split(',').filter { it.isNotEmpty() }.toSet())
            // The same, on the page that stands beside the book.
            "side" -> changeSideInk(payload.substringBefore(':'), payload.substringAfter(':', ""))
            "splittext" -> changeNotebook(action, payload)
            "sel" -> if (payload == "note" && readingBook != null) {
                openLiveFromSelection("text")
            } else {
                reduce(action)
            }
            "liveOpen" -> openLiveFromSelection("text", payload)
            "lassoNote", "lassoRect" -> {
                // The loop has been told what it is for; the note takes it from here.
                state = state.update(LASSO_PATH to null)
                if (command == "lassoNote") openLiveFromSelection("ink", payload) else captureLassoRegion(payload)
            }
            "liveSave", "liveToSplit" -> persistLiveNote(openSplitAfter = command == "liveToSplit")
            "scrapAdd" -> if (action == ADD_QUOTE_HERE) addQuoteHere() else addSelectionToNotebook(payload)
            QUOTE_OF_NOTE -> quoteOfNote(payload)
            MARK_TO_NOTEBOOK -> markToNotebook()
            TELL_QUOTE_NOTEBOOK -> tellQuoteNotebook(payload)
            MOVE_QUOTE -> moveAddedQuote(payload)
            CHOOSE_QUOTE_NOTEBOOK -> {
                reduce(action)
                if (state.choosesQuoteNotebook()) loadNotebookPreviews()
            }
            OPEN_QUOTE_NOTEBOOK -> openAddedQuote()
            "scrapToastDismiss" -> state = state.update("r.scrapToast" to null)
            "scrapToastUndo" -> {
                val toastNote = state.s("r.scrapToast.noteId")
                val toastPage = state.i("r.scrapToast.page")
                if (toastNote.isNotEmpty() && scrapbook.notebookId == toastNote && scrapbook.pageIndex == toastPage && scrapbook.canUndo) {
                    scrapbook.undo()
                    refreshBookScrapQuotes()
                    report(getApplication<Application>().getString(io.github.zaryob.fumiha.reader.R.string.reader_scrap_undone))
                }
                state = state.update("r.scrapToast" to null)
            }
            "scrapToastOpen" -> {
                val targetNote = payload.substringBefore(':').ifEmpty { state.s("r.scrapToast.noteId") }
                val rest = payload.substringAfter(':', "")
                val targetPage = rest.substringBefore(':').toIntOrNull() ?: state.i("r.scrapToast.page")
                val targetItem = rest.substringAfter(':', "").ifEmpty { state.s("r.scrapToast.itemId") }
                state = state.update("r.scrapToast" to null, "r.panel" to null, "r.menu" to false)
                if (targetNote.isNotEmpty()) {
                    scrapbook.requestSelection(targetNote, targetPage, targetItem)
                    preferences.edit { putInt("notes.page.$targetNote", targetPage) }
                    reduce("noteOpen:$targetNote")
                    refreshStudyNotebooks(targetNote)
                }
            }
            "scrapClose" -> closeScrapbookOverlay()
            "notebookOpen" -> openBookNotebook(asItIs = action == io.github.zaryob.fumiha.reader.NOTEBOOK_STAYS)
            "noteBeside" -> payload.toIntOrNull()?.let(::openBookBesideNotebook)
            io.github.zaryob.fumiha.reader.NOTEBOOK_PAIR_OPEN -> openNotebookBeside(payload)
            io.github.zaryob.fumiha.reader.NOTEBOOK_PAIR_CLOSE, io.github.zaryob.fumiha.reader.NOTEBOOK_PAIR_LEAVE -> closeNotebookBeside()
            "noteNewPage" -> addNotebookPage()
            "scrapUndo" -> {
                scrapbook.finishEditing()
                scrapbook.undo()
            }
            "scrapRedo" -> {
                scrapbook.finishEditing()
                scrapbook.redo()
            }
            "scrapClearInk" -> scrapbook.edit { it.copy(strokes = emptyList()) }
            "scrapHighlights" -> {
                dismissTool()
                state = state.update("r.scrap.highlights" to !state.b("r.scrap.highlights"))
            }
            "scrapSource" -> openScrapSource(payload)
            "notesIndex" -> {
                scrapbook.finishEditing()
                scrapbook.flush()
                reduce(action)
                loadNotebookPreviews()
                loadNotebookBin()
                // With no notebook at all the list would be empty: a new notebook opens instead.
                viewModelScope.launch {
                    notebookRefresh?.join()
                    lastWrite?.join()
                    if (state.b("notes.browse") && repository.studyNotebooks().isEmpty()) openFreshNotebook()
                }
            }
            "noteSelect", "noteOpen" -> {
                reduce(action)
                if (leader != null) noteOpened(payload)
                refreshStudyNotebooks(payload)
            }
            "noteCreate" -> createNotebook(payload, state.noteTemplate(), null)
            "noteRename" -> {
                val targetId = payload.substringBefore(':')
                val title = payload.substringAfter(':', "").trim()
                if (targetId.isNotEmpty() && title.isNotEmpty()) {
                    reduce(action)
                    // Of two notebooks side by side each keeps its place: a new name opens nothing.
                    val paired = notebookBeside != null || leader?.notebookBeside === this
                    val shown = scrapbook.notebookId.takeIf { paired && it.isNotEmpty() } ?: targetId
                    write {
                        repository.renameStudyNotebook(targetId, title)
                        refreshStudyNotebooks(shown)
                    }
                }
            }
            "noteDelete" -> {
                val targetId = payload.trim()
                if (targetId.isNotEmpty()) {
                    val before = state
                    // It can be brought back for a while, so what was just written goes with it.
                    if (scrapbook.notebookId == targetId) scrapbook.close()
                    reduce(action)
                    val nextId = state.s("notes.active").ifEmpty { null }
                    val lastOne = state.studyNotebooks().isEmpty()
                    write {
                        scrapbook.awaitWrites()
                        val changedAt = repository.studyNotebooks().firstOrNull { it.id == targetId }?.updatedAt
                        removedNotebookTimes = changedAt?.let { it to System.currentTimeMillis() }
                        repository.binStudyNotebook(targetId, binned = true)
                        loadNotebookBin()
                        if (!lastOne) refreshStudyNotebooks(nextId)
                    }
                    // The last notebook gone, a new one opens, ready to write in.
                    if (lastOne) openFreshNotebook()
                    offerNotebookBack(targetId, before)
                }
            }
            io.github.zaryob.fumiha.reader.NOTEBOOK_PUT_BACK -> putNotebookBack()
            "noteRestore" -> write {
                state = state.withoutNotebookOffer(payload)
                repository.binStudyNotebook(payload, binned = false)
                loadNotebookBin()
                refreshStudyNotebooks(state.s("notes.active").ifEmpty { null })
                loadNotebookPreviews()
            }
            "notePurge" -> {
                state = state.withoutNotebookOffer(payload)
                scrapbook.forget(payload)
                write {
                    // The pages of a PDF made into this notebook are of no use once it is gone.
                    val papers = repository.studyPages(payload).mapNotNullTo(HashSet()) { (_, raw) ->
                        raw.takeIf { it.isNotEmpty() }?.let { runCatching { decodeScrapPage(it).template }.getOrNull() }
                            ?.takeIf(::isCustomTemplateId)
                    }
                    repository.deleteStudyNotebook(payload)
                    customTemplateStore.deletePagePapers(papers)
                    loadNotebookBin()
                }
            }
            "noteCover" -> {
                val targetId = payload.substringBefore(':')
                val cover = payload.substringAfter(':', "")
                if (targetId.isNotEmpty()) {
                    state = state.update("notes.list" to state.list("notes.list").map { item ->
                        (item as? Map<*, *>)?.takeIf { it["id"] == targetId }?.plus("cover" to cover) ?: item
                    })
                    write {
                        repository.setStudyNotebookCover(targetId, cover)
                        refreshStudyNotebooks(state.s("notes.active").ifEmpty { null })
                    }
                }
            }
            "noteTemplate" -> {
                val clean = payload.trim().takeIf(::isValidPaperTemplateId) ?: return
                val template = NotePaperTemplate(clean)
                val activeId = state.s("notes.active")
                reduce(action)
                if (isCustomTemplateId(clean)) warmCustomTemplateBitmap(clean)
                if (activeId.isNotEmpty()) {
                    write {
                        repository.updateStudyNotebookTemplate(activeId, template)
                        refreshStudyNotebooks(activeId)
                    }
                }
            }
            "noteAddEntry" -> {
                val head = payload.substringBefore(':')
                val targetId = head.takeIf { it.startsWith("nb-") } ?: state.s("notes.active").ifEmpty { "nb-default" }
                val kind = if (head.startsWith("nb-")) "text" else head.ifEmpty { "text" }
                val body = payload.substringAfter(':', "").trim()
                if (body.isNotEmpty()) {
                    val currentBook = readingBook
                    val splitBookId = state.i("r.book").takeIf { head.startsWith("nb-") && currentBook != null }
                    val draftKey = splitBookId?.let { "r.splitText.$it" }
                    val savingKey = splitBookId?.let { "r.splitSaving.$it" } ?: "notes.saving.$targetId"
                    val submitted = payload.substringAfter(':')
                    if (state.b(savingKey)) return
                    if (draftKey != null) flushNotebook()
                    state = state.update(savingKey to true)
                    val entry = StudyNoteEntry(
                        id = "entry-${UUID.randomUUID()}",
                        notebookId = targetId,
                        kind = kind,
                        body = body,
                        bookId = currentBook?.id,
                        bookTitle = currentBook?.title.orEmpty(),
                        page = if (currentBook != null) state.i("r.page").takeIf { it > 0 } else null,
                        location = if (currentBook != null) currentLocation else null,
                        createdAt = System.currentTimeMillis(),
                    )
                    write {
                        try {
                            repository.ensureDefaultStudyNotebook(getApplication<Application>().getString(R.string.notebook_default_name))
                            repository.addStudyEntry(entry, submitted.takeIf { draftKey != null })
                            if (draftKey != null && state.s(draftKey) == submitted) {
                                state = state.update(draftKey to "")
                            }
                            refreshStudyNotebooks(targetId)
                        } finally {
                            state = state.update(savingKey to null)
                        }
                    }
                }
            }
            "noteEntryEdit" -> {
                val entryId = payload.substringBefore(':')
                val body = payload.substringAfter(':', "").trim()
                val activeId = state.s("notes.active").ifEmpty { null }
                if (entryId.isNotEmpty() && body.isNotEmpty()) {
                    reduce(action)
                    write {
                        repository.updateStudyEntry(entryId, body)
                        refreshStudyNotebooks(activeId)
                    }
                }
            }
            "noteEntryDelete" -> {
                val entryId = payload.trim()
                val activeId = state.s("notes.active").ifEmpty { null }
                if (entryId.isNotEmpty()) {
                    reduce(action)
                    write {
                        repository.deleteStudyEntry(entryId)
                        refreshStudyNotebooks(activeId)
                    }
                }
            }
            "noteEntryMove" -> {
                val entryId = payload.substringBefore(':')
                val delta = payload.substringAfter(':', "").toIntOrNull() ?: 0
                val activeId = state.s("notes.active")
                if (entryId.isNotEmpty() && activeId.isNotEmpty() && delta != 0) {
                    reduce(action)
                    write {
                        repository.reorderStudyEntry(activeId, entryId, delta)
                        refreshStudyNotebooks(activeId)
                    }
                }
            }
            "noteAddSketch" -> {
                val strokes = decodeStudyInk(payload)
                if (strokes.isNotEmpty()) {
                    val activeId = state.s("notes.active").ifEmpty { "nb-default" }
                    reduce(action)
                    val json = JSONArray(strokes.map(DemoStroke::inkFields)).toString()
                    val entry = StudyNoteEntry(
                        id = "entry-${System.currentTimeMillis()}",
                        notebookId = activeId,
                        kind = "ink",
                        inkPayload = json,
                        createdAt = System.currentTimeMillis(),
                    )
                    write {
                        repository.ensureDefaultStudyNotebook(getApplication<Application>().getString(R.string.notebook_default_name))
                        repository.addStudyEntry(entry)
                        refreshStudyNotebooks(activeId)
                    }
                }
            }
            "noteCiteJump" -> openCitationSource(payload)
            "relinkSelect" -> relinkToBook(payload)
            "noteReturn" -> {
                state = state.update("notes.browse" to false)
                returnToNotebook()
            }
            "stub" -> Unit
            else -> {
                if (command == "set" && payload.startsWith("r.page:")) navigate(action)
                else if (command == "set" && payload.startsWith("r.search.scope:")) {
                    reduce(action)
                    searchBook()
                } else reduce(action)
            }
        }
    }

    fun onPdfPageRendered(document: FixedPageDocument, viewport: PdfViewport, rendered: PdfFrame, lastPage: Int = viewport.page): Boolean {
        if (this.document !== document || (document is PdfDocument && pdfText != null) ||
            viewport != state.pdfViewport(viewport.width, viewport.height)) return false
        if (revealPdfAnchor(viewport, rendered)) return false
        shownPdf = ShownPdf(viewport, rendered)
        val projection = InkProjection(rendered.offsetX, rendered.offsetY, rendered.pageWidth * rendered.scale, rendered.pageHeight * rendered.scale)
        if (projection != state.value("r.inkProjection") || state.i("r.inkPage") != rendered.page) {
            state = state.update("r.inkProjection" to projection, "r.inkPage" to rendered.page)
        }
        savePdfPosition(PdfReadingPosition.from(viewport, rendered), lastPage)
        displayedCoverage = (rendered.page - 1) until lastPage
        warmPageTextLayout(document, rendered.page)
        updateCoverage()
        findBookmarkWords()
        return true
    }

    private fun warmPageTextLayout(document: FixedPageDocument, page: Int) {
        val book = readingBook ?: return
        val existing = cachedPageTextLayout
        if (existing != null && existing.first === document && existing.second == page) return
        pageLayoutWarmJob?.cancel()
        pageLayoutWarmJob = viewModelScope.launch {
            val layout = withContext(Dispatchers.IO) {
                when (document) {
                    is PdfDocument -> {
                        val native = runCatching { document.embeddedLayout(page) }.getOrNull()
                        if (native != null && native.lines.isNotEmpty()) native
                        else pdfTextReader.cachedPage(book, document, page)?.let {
                            PdfTextLayout(it.width, it.height, it.blocks.flatMap(PdfTextBlock::lines))
                        }
                    }
                    else -> null
                }
            }
            if (this@ReadingModel.document === document) {
                cachedPageTextLayout = Triple(document, page, layout)
                if (layout != null && state.i("r.page") == page) {
                    val regions = detectColumnRegions(layout.width.toFloat(), layout.height.toFloat(), layout).map { box ->
                        String.format(
                            Locale.ROOT, "%.3f,%.3f,%.3f,%.3f",
                            (box.left / layout.width).coerceIn(0f, 1f),
                            (box.top / layout.height).coerceIn(0f, 1f),
                            (box.right / layout.width).coerceIn(0f, 1f),
                            (box.bottom / layout.height).coerceIn(0f, 1f),
                        )
                    }
                    state = state.update("r.pdf.columnRegions" to regions)
                    considerTextOffer(layout)
                }
            }
        }
    }

    /**
     * Offers to read a PDF as text when the type of the page in view stays small on a phone. The
     * offer is made until it is answered, and never again in that book after.
     */
    private fun considerTextOffer(layout: PdfTextLayout) {
        val book = readingBook ?: return
        if (book.format != BookFormat.PDF || !isPhoneScreen() || state.b("r.epd") || state.b("opt.eink")) return
        if (state.b("r.pdf.textOffer") || state.s("r.pdf.layout") == "reflow") return
        if (preferences.getBoolean(PDF_TEXT_OFFER_KEY + book.id, false)) return
        val lines = layout.lines.filterNot { it.isFigure }.mapNotNull { it.bounds }
        // How large the page is drawn now: by the picture on the screen, whatever its layout and zoom are.
        val frame = shownPdf?.frame?.takeIf { it.page == state.i("r.page") } ?: return
        val density = getApplication<Application>().resources.displayMetrics.density
        val dpPerUnit = frame.scale / density * frame.pageWidth / layout.width.coerceAtLeast(1)
        if (pdfTypeIsSmall(lines.map { it.height }, dpPerUnit)) state = state.update("r.pdf.textOffer" to true)
    }

    /** The offer is answered: it is not made in this book again, and taken up it turns the page into text. */
    private fun settleTextOffer(read: Boolean) {
        readingBook?.let { book -> preferences.edit { putBoolean(PDF_TEXT_OFFER_KEY + book.id, true) } }
        state = state.update("r.pdf.textOffer" to false)
        if (read) dispatch("set:r.pdf.layout:reflow")
    }

    fun selectPagedText(target: TextTarget) {
        if (document !is PagedTextDocument) return
        beginSelection(target)
    }

    fun onPagedTextMetrics(doc: PagedTextDocument, pageRanges: List<IntRange>) {
        if (this.document !== doc || pageRanges.isEmpty()) return
        val prevCount = doc.timeline.pages
        val anchorOffset = pendingPagedCharOffset ?: pagedVisualPages?.getOrNull(state.i("r.page") - 1)?.first
        doc.updateVisualTimeline(pageRanges)
        pagedVisualPages = pageRanges
        // A note keeps its words, not its old page number: the pages moved with the type, so the
        // notes list and the export now show where each note really is.
        if (annotations.isNotEmpty()) updateAnnotations(annotations)
        val targetPage = if (anchorOffset != null) {
            pendingPagedCharOffset = null
            (pageRanges.indexOfFirst { anchorOffset <= it.last }.takeIf { it >= 0 } ?: pageRanges.lastIndex) + 1
        } else {
            state.i("r.page", 1).coerceIn(1, pageRanges.size)
        }
        val progress = (targetPage * 100.0 / pageRanges.size).roundToInt().coerceIn(1, if (targetPage == pageRanges.size) 100 else 99)
        if (prevCount != pageRanges.size || state.i("r.page") != targetPage || state.document.pages != pageRanges.size) {
            state = state.withDocument(doc.timeline).update("r.page" to targetPage, "r.progress" to progress)
        }
    }

    fun onPagedTextShown(doc: PagedTextDocument, page: Int, charOffset: Int) {
        if (this.document !== doc) return
        val total = doc.timeline.pages.coerceAtLeast(1)
        val safePage = page.coerceIn(1, total)
        val progress = (safePage * 100.0 / total).roundToInt().coerceIn(1, if (safePage == total) 100 else 99)
        if (state.i("r.progress") != progress) state = state.update("r.progress" to progress)
        savePosition(encodePagedLocation(charOffset, safePage), progress)
        if (state.s("r.split") == "translate") translateCurrentPage()
        displayedCoverage = (safePage - 1) until safePage
        updateCoverage()
        findBookmarkWords()
    }

    private fun quickTool(tool: String) {
        if (document == null) return
        when (tool) {
            "prev" -> navigate("turn:-1")
            "next" -> navigate("turn:1")
            "prevch" -> navigate("ch:-1")
            "nextch" -> navigate("ch:1")
            "bm", "find", "backpos", "tts" -> dispatch(tool)
            "notebook" -> dispatch("notebookOpen")
            "split" -> dispatch("split:text")
            "zoomreset" -> if (document is FixedPageDocument) reduce("zact:$tool")
            "pen", "eraser" -> if (document is FixedPageDocument || document is EpubDocument) reduce("zact:$tool")
            "fminus", "fplus" -> if (document is EpubDocument || document is PagedTextDocument) reduce("zact:$tool")
            "menu", "toc", "touchx", "progress", "look", "display", "refreshpanel" -> reduce("zact:$tool")
        }
    }

    fun onEpubPosition(document: EpubDocument, locator: EpubPlace) {
        if (this.document !== document) return
        val prevLocatorJson = document.current?.encoded()
        document.current = locator
        val locatorJson = locator.encoded()
        val prevPage = state.i("r.page")
        val page = locator.position ?: prevPage
        val progress = document.progress(locator)
        // A page turned inside the book view puts away the menu of a selection left on the old page.
        if (page != prevPage && state.s("r.tool.mode") in listOf("selection", "annotation")) dismissTool()
        val shown = page.coerceIn(1, document.timeline.pages)
        // The voice turning the page is reading on; a page the person turned is where reading
        // starts again, instead of being pulled back to the sentence the voice had reached. Both
        // are marks tied to this one move: a new layout carries neither, and restarts nothing.
        val person = personMove
        val voice = voiceMove
        personMove = false
        voiceMove = false
        speechTurn(personMoved = person, voiceMoved = voice)
        val sheet = epubSheet(shown)
        state = state.update(
            "r.page" to shown,
            "r.progress" to progress,
            "r.canReturn" to trail.canGoBack, "r.canForward" to trail.canGoForward,
            "r.inkSheet" to sheet,
            // The book has said where it is: what was named ahead of it has done its work.
            "r.inkAhead" to null,
            *epubBookmarksShown(shown),
        )
        epubAheadEnd?.cancel()
        epubAheadEnd = null
        epubAheadFile = null
        showCarriedInk()
        // A page that could not say which screen it shows is asked again, not taken at its word.
        if (epubScreen?.first != locator || epubScreen?.second == null) askEpubScreen(document, locator)
        askEpubScreens(document)
        // A page here may begin before the place the book was left at, on another device or in other
        // type: until someone turns it, opening the book leaves that place as it was.
        val left = epubLeftAt
        if (person || voice || left == null || left.file != locator.file || movedFromLeft(document, left, locator)) {
            // Scrolled away from the place, a book has moved on as well as one whose page was turned.
            if (!person && !voice && (left != null || shown != prevPage)) state = state.movedOn()
            epubLeftAt = null
            savePosition(locatorJson, progress.coerceAtLeast(1))
        } else openPageOfLeft(document, locator)
        if (state.s("r.split") == "translate" && locatorJson != prevLocatorJson) translateCurrentPage()
        val slot = (document.progressFraction(locator) * EPUB_COVERAGE_SLOTS).toInt()
            .coerceIn(0, EPUB_COVERAGE_SLOTS - 1)
        displayedCoverage = slot..slot
        updateCoverage()
        findBookmarkWords()
    }

    /** The place an EPUB was opened at, until its page is turned. */
    private var epubLeftAt: EpubPlace? = null

    /** How many screens the one at [shown] stands from the one [left] lies on; null until the engine has counted them. */
    private fun screensFromLeft(document: EpubDocument, left: EpubPlace, shown: EpubPlace): Pair<Int, Int>? {
        val (screen, screens) = epubNavigator?.screensAt(shown, document.vertical) ?: return null
        val wanted = ((left.share ?: 0.0) * screens + 0.01).toInt().coerceIn(0, screens - 1)
        return (screen - wanted) to screens
    }

    private fun movedFromLeft(document: EpubDocument, left: EpubPlace, shown: EpubPlace): Boolean =
        screensFromLeft(document, left, shown)?.let { (away, _) -> away !in 0..1 } == true

    /**
     * A place kept on another device can fall inside a page here, and the engine opens the nearest
     * page, which may be the next one: the words between would be passed over. Goes back to the page
     * the place lies on, once.
     */
    private fun openPageOfLeft(document: EpubDocument, shown: EpubPlace) {
        val left = epubLeftAt?.takeIf { it.file == shown.file && !epubSteppedBack } ?: return
        val (away, screens) = screensFromLeft(document, left, shown) ?: return
        if (away != 1) return
        epubSteppedBack = true
        goEpub(shown.atShare(((left.share ?: 0.0) * screens + 0.01).toInt().toDouble() / screens))
    }

    private var epubSteppedBack = false

    /** The layout an EPUB page is laid out in, as the reader shows it now; its ink is kept with it. */
    private var epubLayout: Int? = null

    /** The place the book is at and which screen of its chapter that is, once the page has said. */
    private var epubScreen: Pair<EpubPlace, Int?>? = null
    private var epubScreenAsk: Job? = null
    private var epubScreensAsk: Job? = null

    /** The engine has laid the chapter out: how many screens it holds may have changed. */
    fun onEpubPageChanged(document: EpubDocument) {
        if (this.document !== document) return
        askEpubScreens(document)
        val counted = document.current?.let { epubNavigator?.screensAt(it, document.vertical) }
        document.current?.let { place ->
            openPageOfLeft(document, place)
            val layout = epubLayout
            if (layout != null && counted != null) {
                val before = epubChapterScreens.put("$layout|${place.file}", counted.second)
                // The chapter was laid out anew under the page: the notes it carries are asked for again.
                if (before != null && before != counted.second && !inkPlacesUnsettled) askInkPlaces(0)
            }
        }
        // The engine has just counted this place's screen: the page's own handwriting can be shown by it.
        if (epubScreen?.first != document.current) refreshEpubSheet()
        // The chapter was not there to answer when its place was first reported, or it answered
        // before it had been moved to that place and named its first screen; now it is asked again.
        if (epubScreenAskedAgain(epubScreen?.second, counted?.first)) document.current?.let { askEpubScreen(document, it) }
        // A view made anew for the page it showed before, as after the device slept: its screen is
        // known and is not asked for, so the handwriting comes as soon as the words are laid out.
        else if (counted != null && epubScreen?.first == document.current) showHeldEpubInk()
    }

    private var epubBlankGuard: Job? = null

    /**
     * A chapter has loaded. One that still cannot say how many screens it holds has been given no
     * room or has not been drawn: its page stands empty under the handwriting, with no count in
     * the status line, and stayed so until it was touched. It is asked again a few times, and each
     * time it has no answer [redraw] has its view measured and drawn anew.
     */
    fun guardEpubFirstPage(document: EpubDocument, redraw: () -> Unit) {
        if (this.document !== document) return
        epubBlankGuard?.cancel()
        epubBlankGuard = viewModelScope.launch {
            repeat(EPUB_BLANK_ATTEMPTS) {
                delay(EPUB_BLANK_WAIT_MS)
                if (this@ReadingModel.document !== document) return@launch
                // A pane taken away meanwhile has no view to ask or to draw again.
                val view = epubNavigator ?: return@launch
                val screens = withTimeoutOrNull(1_500) { view.screens(document.vertical, measured = true) }
                if (this@ReadingModel.document !== document || epubNavigator !== view) return@launch
                if (screens != null) {
                    // The page answers: the status line takes its count if it has none yet.
                    if (state.i("r.parts") == 0) onEpubPageChanged(document)
                    return@launch
                }
                android.util.Log.w("Fumiha", "EPUB chapter loaded without a page to measure; drawing it again")
                redraw()
            }
        }
    }

    /**
     * Asks the engine how many screens the chapter is laid out in and which one is in view. The row
     * counts what the person turns, so it needs the engine's screens, not the book's positions.
     * [afterMs] and [attempts] let a new layout settle before it is measured: a type size, a
     * rotation or the notebook beside the page breaks the chapter into other screens, and the
     * engine re-counts them a moment after the reader has asked.
     */
    private fun askEpubScreens(document: EpubDocument, afterMs: Long = 0, attempts: Int = 1, measured: Boolean = false) {
        epubScreensAsk?.cancel()
        epubScreensAsk = viewModelScope.launch {
            if (afterMs > 0) delay(afterMs)
            repeat(attempts) { attempt ->
                if (this@ReadingModel.document !== document) return@launch
                val screens = withTimeoutOrNull(1_500) { epubNavigator?.screens(document.vertical, measured) }
                // The measure is taken after the wait, so it speaks for the page as it is now.
                if (screens != null && this@ReadingModel.document === document) {
                    val counted = bookScreensNow(document, screens.second)
                    if (state.i("r.part") != screens.first || state.i("r.parts") != screens.second || counted.any { (key, value) -> state.value(key) != value }) {
                        state = state.update("r.part" to screens.first, "r.parts" to screens.second, *counted.toTypedArray())
                    }
                }
                askEpubColumns(document)
                if (attempt < attempts - 1) delay(EPUB_SCREENS_RETRY_MS)
            }
        }
    }

    /** What the chapters of the layout in view said of their columns, by file, and what the last one to answer said. */
    private var epubColumns: Pair<Int, Map<String, EpubColumns>>? = null
    private var epubColumnCount = 0

    /** Where the open book's bookmarks lie, by how they were written down. */
    private val epubBookmarkSpots = mutableMapOf<String, EpubBookmarkSpot?>()

    private fun epubBookmarkSpot(document: EpubDocument, location: String): EpubBookmarkSpot? =
        epubBookmarkSpots.getOrPut(location) {
            document.restore(location)?.let { EpubBookmarkSpot(it.file, it.share ?: 0.0) }
        }

    /**
     * Asks the chapter in view how many columns and screens it is laid out in, where it has bookmarks,
     * and shows these on the page of the two they lie on. Turning waits for none of it: what the
     * chapter said before holds until it answers again.
     */
    private suspend fun askEpubColumns(document: EpubDocument) {
        val layout = epubLayout ?: return
        val file = document.current?.file ?: return
        if (document.vertical || document.screenFiles.isEmpty()) return
        if (bookmarks.values.none { epubBookmarkSpot(document, it)?.file == file }) return
        val answer = withTimeoutOrNull(1_500) { runCatching { epubNavigator?.evaluateJavascript(EPUB_COLUMNS_SCRIPT) }.getOrNull() }
        val said = parseEpubColumns(epubScriptText(answer), file) ?: return
        if (this.document !== document || epubLayout != layout || document.current?.file != file) return
        epubColumns = layout to (epubColumns?.takeIf { it.first == layout }?.second.orEmpty() + (file to said))
        epubColumnCount = said.columns
        val shown = epubBookmarksShown()
        if (shown.any { (key, value) -> state.value(key) != value }) state = state.update(*shown)
    }

    /**
     * The bookmarks on the screen of an EPUB that shows [page], and those on the second of its two
     * pages, as the state keeps them; see `bookmarksHere`. Nothing where the screen is one page or the
     * chapter has not said yet how it is laid out.
     */
    private fun epubBookmarksShown(page: Int = state.i("r.page")): Array<Pair<String, Any?>> {
        val epub = document as? EpubDocument ?: return emptyArray()
        val place = epub.current
        val on = if (place == null || bookmarks.isEmpty() || epub.vertical || epub.screenFiles.isEmpty()) EpubScreenBookmarks() else {
            val said = epubColumns?.takeIf { it.first == epubLayout }?.second
            // A chapter not asked yet stands in the columns the others do, and the engine has counted it.
            val layout = said?.get(place.file) ?: said?.let {
                epubNavigator?.screensAt(place, false)?.let { (_, screens) -> EpubColumns(epubColumnCount, screens) }
            }
            val spots = buildMap {
                for ((number, location) in bookmarks) epubBookmarkSpot(epub, location)?.let { put(number, it) }
            }
            epubScreenBookmarks(spots, place.file, place.share ?: 0.0, layout)
        }
        return arrayOf("r.pos.page" to page, "r.pos.here" to on.here, "r.pos.far" to on.far)
    }

    /** The screens of the open EPUB in the layout it has now; see [BookScreens]. */
    private var bookScreens: Pair<Int, BookScreens>? = null

    /** What the pages shown are counted from, now that the chapter in view is known to hold [count] screens. */
    private fun bookScreensNow(document: EpubDocument, count: Int): List<Pair<String, Any?>> {
        val book = readingBook ?: return emptyList()
        val layout = epubLayout ?: return emptyList()
        val at = document.current?.file ?: return emptyList()
        // The view may already show another chapter than the one last reported: the count is not that one's.
        if (epubNavigator?.place?.file != at) return emptyList()
        val file = document.screenFiles.indexOf(at)
        if (file < 0) return emptyList()
        val key = "screens.${book.id}"
        val screens = bookScreens?.takeIf { it.first == layout }?.second ?: BookScreens(
            document.screenStarts, state.document.pages,
            preferences.getString(key, null)?.takeIf { it.startsWith("$layout;") }?.substringAfter(';').orEmpty(),
        ).also { bookScreens = layout to it }
        val before = screens.saved()
        screens.measured(file, count)
        val now = screens.saved()
        if (now != before) preferences.edit { putString(key, "$layout;$now") }
        return listOf("r.scr.starts" to document.screenStarts, "r.scr.counts" to screens.counts(file), "r.scr.file" to file)
    }

    /**
     * The sheet the ink of the screen in view is written on. A position can take two screens, and
     * each has its own; until the page has said which one it shows, a sheet that holds nothing
     * stands in. Ink written before screens were told apart stays where it shows, on every screen
     * of its position: a screen that has such ink shows it together with its own, as one joined
     * sheet, so no stroke is hidden by the way the page was reached. New strokes go to the
     * screen's own sheet.
     */
    private fun epubSheet(position: Int): Int? {
        val layout = epubLayout ?: return null
        val known = epubScreen?.takeIf { it.first == (document as? EpubDocument)?.current }
            ?: return epubSheetBeforeAnswer(layout, position)
        val shared = epubInkSheet(layout, position)
        val own = epubInkSheet(layout, position, known.second ?: return shared)
        val id = state.i("r.book")
        val sharedInk = state.list(inkPath(id, shared))
        val ownInk = state.list(inkPath(id, own))
        val joined = inkJoinedSheet(own)
        val path = inkPath(id, joined)
        // A joined sheet in use stays in use, with its steps to take back, even once it is empty.
        if (state.i("r.inkSheet") == joined && splitInkSheets(state.list(path)) == (sharedInk to ownInk)) return joined
        if (sharedInk.isEmpty()) return own
        val both = joinInkSheets(sharedInk, ownInk)
        if (state.list(path) != both) {
            // The sheets changed while they were not shown together: the old steps are not theirs.
            inkHistories.remove(path)
            state = state.update(path to both, "r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false)
        }
        return joined
    }

    /** Which screen of its chapter each place turned out to be, on each layout, while this book is open. */
    private val epubScreenSeen = mutableMapOf<String, Int>()

    private fun epubScreenKey(layout: Int, place: EpubPlace) = "$layout|${place.file}|${place.share}"

    /**
     * The screen [place] most likely is, before its page has said: the one it was the last time it
     * was in view, the first for the head of a chapter, else the one the engine counted when it
     * laid the place out. Null when none of them tells.
     */
    private fun likelyEpubScreen(layout: Int, place: EpubPlace): Int? =
        epubScreenSeen[epubScreenKey(layout, place)]
            ?: 0.takeIf { (place.share ?: 0.0) == 0.0 }
            ?: epubNavigator?.screenAt(place, (document as? EpubDocument)?.vertical == true)
            ?: epubAhead?.takeIf { it.first == place.position }?.second

    /**
     * The sheet of a page that has not said yet which screen it shows. Its handwriting is there
     * with its text all the same: what the position shares is every screen's, and the screen's own
     * is shown for the screen it most likely is. What is written meanwhile waits on the sheet that
     * stands in, last in the list, and goes to the screen's own once the page has answered.
     */
    private fun epubSheetBeforeAnswer(layout: Int, position: Int): Int =
        epubSheetBeforeAnswer(
            layout, position,
            (document as? EpubDocument)?.current?.let { likelyEpubScreen(layout, it) }?.let { epubInkSheet(layout, position, it) },
        )

    /** The same for the screen whose [own] sheet is given, or for none when it cannot be told. */
    private fun epubSheetBeforeAnswer(layout: Int, position: Int, own: Int?): Int {
        val id = state.i("r.book")
        val waiting = epubInkWaitingSheet(layout, position)
        val shown = inkJoinedSheet(waiting)
        val path = inkPath(id, shown)
        val list = epubInkBeforeAnswer(
            state.list(inkPath(id, epubInkSheet(layout, position))),
            own?.let { state.list(inkPath(id, it)) },
            state.list(inkPath(id, waiting)),
        )
        if (state.list(path) != list || state.i("r.inkGuess") != (own ?: 0)) {
            inkHistories.remove(path)
            state = state.update(
                path to list, "r.inkGuess" to (own ?: 0),
                "r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false,
            )
        }
        return shown
    }

    /** How many screens the engine laid each chapter out in, on each layout, while this book is open. */
    private val epubChapterScreens = mutableMapOf<String, Int>()

    /** The position and the screen of its chapter a turn or a jump under way is expected to bring. */
    private var epubAhead: Pair<Int, Int?>? = null
    /** The chapter that turn or jump leads into. */
    private var epubAheadFile: String? = null
    private var epubAheadEnd: Job? = null

    /**
     * Names ahead the sheet of the page a turn or a jump is bringing: [share] of the way through
     * [file], the [screen]th of its chapter when that is known. The engine draws the page a fifth
     * of a second before it says where the book is, and all that time the new page stood under the
     * handwriting of the one before. What is named here is confirmed, or put right, by that report.
     */
    private fun showEpubInkAhead(document: EpubDocument, file: String, share: Double, screen: Int?, at: Int? = null) {
        val layout = epubLayout ?: return
        val position = at
            ?: document.positions.lastOrNull { it.file == file && (it.share ?: 0.0) <= share + 1e-9 }?.position
            ?: return
        epubAhead = position to screen
        epubAheadFile = file
        val sheet = epubSheetBeforeAnswer(layout, position, screen?.let { epubInkSheet(layout, position, it) })
        if (state.i("r.inkAhead") != sheet) state = state.update("r.inkAhead" to sheet)
        showCarriedInk()
        // A turn the engine did not take after all leaves the page in view as it was.
        epubAheadEnd?.cancel()
        epubAheadEnd = viewModelScope.launch {
            delay(EPUB_AHEAD_MS)
            endEpubInkAhead()
        }
    }

    private fun endEpubInkAhead() {
        epubAheadEnd?.cancel()
        epubAheadEnd = null
        epubAhead = null
        epubAheadFile = null
        if (state.i("r.inkAhead") != 0) state = state.update("r.inkAhead" to null)
        inkNotes.forgetUnplaced()
        showCarriedInk()
    }

    /** The page one turn [forward] or back from the one in view, named ahead when it can be told for certain. */
    private fun showEpubTurnAhead(document: EpubDocument, forward: Boolean) {
        val place = document.current ?: return
        val layout = epubLayout ?: return
        val (screen, screens) = epubNavigator?.screensAt(place, document.vertical) ?: return
        val target = epubTurnTarget(
            document.positions.map { it.file }.distinct(), place.file, screen, screens, forward,
        ) { file -> epubChapterScreens["$layout|$file"] } ?: return
        showEpubInkAhead(document, target.file, target.share, target.screen)
    }

    /** Picks the sheet again after the saved ink or the screen in view changed under it. */
    private fun refreshEpubSheet() {
        if (document !is EpubDocument) return
        val sheet = epubSheet(state.i("r.page")) ?: return
        if (sheet != state.i("r.inkSheet")) state = state.update("r.inkSheet" to sheet)
        showCarriedInk()
    }

    private fun askEpubScreen(document: EpubDocument, locator: EpubPlace) {
        epubScreenAsk?.cancel()
        val navigator = epubNavigator
        epubScreenAsk = viewModelScope.launch {
            var screen: Int? = null
            // A chapter that carries notes written on other layouts says in the same answer where
            // their text is now; a chapter without any is asked exactly what it always was.
            val chapter = carriedChapter()?.takeIf { it.found.isNotEmpty() }
            val asked = chapter?.let { anchorsAsked(it.found) }
            val layout = chapter?.layout
            val script = asked?.let { texts -> epubInkPlacesScript(texts.mapNotNull(::decodeEpubInkAnchor)) } ?: EPUB_SCREEN_SCRIPT
            // A chapter still being loaded has no page to answer; it is asked again until it has.
            for (attempt in 0 until EPUB_SCREEN_ATTEMPTS) {
                val answer = navigator?.let {
                    withTimeoutOrNull(EPUB_SCREEN_WAIT_MS) { runCatching { it.evaluateJavascript(script) }.getOrNull() }
                }
                if (layout == null || chapter == null || asked == null) {
                    screen = answer?.trim('"')?.toIntOrNull()?.takeIf { it >= 0 }
                } else {
                    val places = parseEpubInkPlaces(epubScriptText(answer))
                    screen = places?.screen?.takeIf { it >= 0 }
                    if (places != null && screen != null && this@ReadingModel.document === document && document.current == locator) {
                        takeTurnedInkPlaces(layout, chapter.file, asked, places)
                    }
                }
                if (screen != null || this@ReadingModel.document !== document || document.current != locator) break
                // Meanwhile what is written waits on the sheet that stands in, and goes to the
                // screen's own once the page has said which one it is.
                delay(EPUB_SCREEN_RETRY_MS)
            }
            onEpubScreen(document, locator, screen)
        }
    }

    /** The page at [locator] shows the [screen]th screen of its chapter; null when it could not say. */
    private fun onEpubScreen(document: EpubDocument, locator: EpubPlace, screen: Int?) {
        if (this.document !== document || document.current != locator) return
        epubScreen = locator to screen
        val layout = epubLayout ?: return
        if (screen != null) {
            epubScreenSeen[epubScreenKey(layout, locator)] = screen
            inkNotes.shown(locator.file, locator, screen)
        }
        epubAhead = null
        val position = state.i("r.page")
        val id = state.i("r.book")
        val waiting = epubInkWaitingSheet(layout, position)
        // The sheet the page was written on before it answered, and the one that was guessed for it.
        val waitingPath = inkPath(id, inkJoinedSheet(waiting))
        val shownWaiting = state.i("r.inkSheet") == inkJoinedSheet(waiting)
        val guess = state.i("r.inkGuess").takeIf { it > 0 }
        val guessed = guess?.let { state.list(inkPath(id, it)) }.orEmpty()
        val sheet = epubSheet(position) ?: return
        val path = inkPath(id, sheet)
        val ownBefore = state.list(inkPath(id, kotlin.math.abs(sheet)))
        // What was written before the page answered moves to the sheet it belongs on.
        val early = state.list(inkPath(id, waiting))
        if (early.isNotEmpty() && sheet != waiting) {
            val all = state.list(path) + early
            state = state.update(path to all, inkPath(id, waiting) to emptyList<Any?>())
            readingBook?.let { book ->
                persistInk(book, sheet.toString(), all)
                persistInk(book, waiting.toString(), emptyList())
            }
        }
        // The steps taken in that first moment go along to the list the page shows now, after the
        // steps that sheet already had: a stroke written then, or one erased or undone then, is
        // taken back and brought again like any other. Steps that have no list here are let go.
        if (shownWaiting && path != waitingPath) {
            val steps = inkHistories.remove(waitingPath)?.rewritten { step ->
                epubInkStepAfterAnswer(
                    step, guessShown = guess != null, guessIsOwn = guess == kotlin.math.abs(sheet), guessed = guessed,
                    own = ownBefore.takeIf { screen != null }, joined = sheet < 0,
                )
            }
            state = state.update("r.inkHistory.$waitingPath.undo" to false, "r.inkHistory.$waitingPath.redo" to false)
            if (steps != null && (steps.canUndo || steps.canRedo)) {
                val history = inkHistories.getOrPut(path) { InkEditHistory() }
                history.append(steps)
                state = state.update("r.inkHistory.$path.undo" to history.canUndo, "r.inkHistory.$path.redo" to history.canRedo)
            }
        }
        if (sheet != state.i("r.inkSheet")) state = state.update("r.inkSheet" to sheet)
        showCarriedInk()
        showHeldEpubInk()
        // Notes written before the page had said which screen it is, or left unasked on it, are asked about now.
        if (inkNotes.waiting && inkAnchorRest?.isActive != true) anchorWaitingInk()
    }

    /**
     * The EPUB view, [width] by [height] pixels, laid out with [preferences]. Ink is written over
     * the whole view, on a sheet of this layout and the position in view.
     */
    fun onEpubLayout(document: EpubDocument, preferences: String, width: Int, height: Int) {
        if (this.document !== document || width <= 0 || height <= 0) return
        val layout = epubInkLayout("$preferences|${width}x$height")
        val relaid = layout != epubLayout
        val first = epubLayout == null
        // What was written and erased on the layout before may show on this one.
        if (relaid) refindCarried()
        epubLayout = layout
        epubPaperSize = width to height
        if (relaid) epubLoneColumns = emptyMap()
        // Another layout breaks the chapter into other screens.
        if (relaid || epubScreen == null) {
            epubScreen = null
            document.current?.let { askEpubScreen(document, it) }
        }
        // A new type size, a rotation or the notebook beside the chapter counts its screens anew;
        // the page is asked itself, as the engine has not counted the new layout yet.
        if (relaid) askEpubScreens(document, EPUB_SCREENS_SETTLE_MS, attempts = 3, measured = true)
        val sheet = epubSheet(state.i("r.page"))
        val projection = epubPaper()
        if (projection != state.value("r.inkProjection") || sheet != state.i("r.inkSheet")) {
            state = state.update("r.inkProjection" to projection, "r.inkPage" to state.i("r.page"), "r.inkSheet" to sheet)
        }
        showCarriedInk()
        // The notes written on other layouts are asked for once the page has taken its new shape.
        if (relaid) askInkPlaces(INK_PLACES_LAID_MS, relaid = !first)
    }

    /** The size of the EPUB view, in pixels, as its ink was last matched to it. */
    private var epubPaperSize = 0 to 0

    /** The last screen, from 0, of each chapter of this layout that is shown with its lone column in the middle. */
    private var epubLoneColumns = emptyMap<String, Int>()

    /**
     * The chapters in the book view have [said] what their last screens hold. One whose lone column
     * may be moved is kept; a page with handwriting where the empty half would leave the view stays
     * as it is, so that no stroke is lost from sight.
     */
    fun onEpubLoneColumns(document: EpubDocument, said: Collection<LoneColumnAnswer>) {
        if (this.document !== document) return
        val layout = epubLayout ?: return
        val files = document.positions.map { it.file }.distinct()
        val sheets by lazy { state.savedInkSheets(state.i("r.book")) }
        val found = epubLoneColumns.toMutableMap()
        for (answer in said) {
            val file = files.firstOrNull(answer::speaksFor) ?: continue
            if (answer.lone && !lastScreenInkReachesOut(document, layout, file, answer.last, sheets)) found[file] = answer.last
            else found.remove(file)
        }
        if (found == epubLoneColumns) return
        epubLoneColumns = found
        placeEpubPaper()
    }

    /** The book is shown in a way that moves no column. */
    fun forgetEpubLoneColumns(document: EpubDocument) {
        if (this.document !== document || epubLoneColumns.isEmpty()) return
        epubLoneColumns = emptyMap()
        placeEpubPaper()
    }

    private fun lastScreenInkReachesOut(document: EpubDocument, layout: Int, file: String, last: Int, sheets: Map<Int, List<Any?>>): Boolean {
        val places = document.positions.filter { it.file == file }
        // A sheet that does not name its screen may be the last one's from the position that screen begins in.
        val begins = places.lastOrNull { (it.share ?: 0.0) <= last / (last + 1.0) + 1e-9 }?.position ?: 0
        val positions = places.mapNotNull { it.position }.toSet()
        val own = epubInkScreen(epubInkSheet(layout, 1, last))
        return sheets.any { (sheet, strokes) ->
            sheet >= EPUB_INK_LAYOUT_STRIDE && sheet / EPUB_INK_LAYOUT_STRIDE == layout && inkSheetPage(sheet) in positions &&
                (epubInkScreen(sheet)?.let { it == own } ?: (inkSheetPage(sheet) >= begins)) && loneColumnHidesInk(strokes)
        }
    }

    /** How far to the side the view of the chapter [answer] speaks for is drawn while it shows its [screen]th screen. */
    fun epubColumnShift(answer: LoneColumnAnswer, screen: Int, width: Int): Int {
        val file = epubLoneColumns.entries.firstOrNull { answer.speaksFor(it.key) } ?: return 0
        return if (file.value == screen && answer.last == screen) loneColumnShift(width) else 0
    }

    /** How far to the side the page in view is drawn, in pixels; its handwriting is drawn and taken there too. */
    val epubPageShift: Float get() = (state.value("r.inkProjection") as? InkProjection)?.left?.takeIf { document is EpubDocument } ?: 0f

    /** Where the page's paper lies in the EPUB view: over all of it, or to the side with a lone column. */
    private fun epubPaper(): InkProjection {
        val (width, height) = epubPaperSize
        val epub = document as? EpubDocument
        val layout = epubLayout
        val ahead = epubAheadFile?.takeIf { state.i("r.inkAhead") != 0 }
        val place = epub?.current
        val file = ahead ?: place?.file
        val last = epubLoneColumns[file]
        val screen = when {
            last == null || layout == null || place == null -> null
            ahead != null -> epubAhead?.second
            else -> epubScreen?.takeIf { it.first == place }?.second ?: likelyEpubScreen(layout, place)
        }
        val left = if (last != null && screen == last) loneColumnShift(width) else 0
        return InkProjection(left.toFloat(), 0f, width.toFloat(), height.toFloat())
    }

    /**
     * Whether the page the book is at stands as a lone column in the middle. Unlike [epubPaper] it says
     * nothing of a page only being turned to: the ribbon hangs on the page shown until that one is.
     */
    private fun epubStandsAlone(): Boolean {
        val place = (document as? EpubDocument)?.current ?: return false
        val last = epubLoneColumns[place.file] ?: return false
        val layout = epubLayout ?: return false
        return last == (epubScreen?.takeIf { it.first == place }?.second ?: likelyEpubScreen(layout, place))
    }

    /** Moves the handwriting's paper and the bookmark's ribbon with the page. */
    private fun placeEpubPaper() {
        val alone = epubStandsAlone()
        if (alone != state.b("r.pos.lone")) state = state.update("r.pos.lone" to alone)
        if (document !is EpubDocument || epubPaperSize.first <= 0 || state.value("r.inkProjection") !is InkProjection) return
        val paper = epubPaper()
        if (paper != state.value("r.inkProjection")) state = state.update("r.inkProjection" to paper)
    }

    fun documentError(document: ReadingDocument) {
        if (this.document === document) {
            closeDocument()
            state = state.update("r.err" to true)
        }
    }

    fun currentPdfAccessibleText(page: Int): String? {
        val active = document as? FixedPageDocument ?: return null
        val cached = cachedPageTextLayout?.takeIf { it.first === active && it.second == page }?.third ?: return null
        val ordered = orderPdfText(cached)
        val joined = ordered.flatMap { it.lines }.joinToString(" ") { it.text.trim() }.replace(Regex("""\s+"""), " ").trim()
        return joined.take(400).takeIf { it.isNotEmpty() }
    }

    /** [run] holds the picked letters and the ones after them as the page prints them, without furigana. */
    fun selectEpub(locator: EpubPlace, run: Pair<String, String>? = null) {
        val text = locator.picked?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val target = TextTarget(locator.position ?: state.i("r.page"), text, locator.encoded())
        beginSelection(target)
        pickedRun = run?.let { target to it }
    }

    private var pickedRun: Pair<TextTarget, Pair<String, String>>? = null

    fun showFootnote(html: String) {
        if (document !is EpubDocument) return
        val text = Html.fromHtml(html.take(16_000), Html.FROM_HTML_MODE_COMPACT).toString().trim()
        if (text.isNotBlank()) state = state.update("r.tool.mode" to "footnote", "r.tool.text" to text)
    }

    fun selectedText(): String? = draftSelection?.text?.takeIf { state.s("r.tool.mode") in listOf("selection", "annotation") }

    fun refreshDictionarySources() {
        dictionarySourcesLoad?.cancel()
        dictionarySourcesLoad = viewModelScope.launch {
            try {
                val sources = withContext(Dispatchers.IO) { dictionary.sources() }
                state = state.update("dictionarySources" to sources, "dictionarySourcesError" to false)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not list offline dictionaries", error)
                state = state.update("dictionarySourcesError" to true)
            }
        }
    }

    fun importDictionary(files: List<Uri>) {
        if (dictionaryWrite?.isActive == true) return
        dictionaryWrite = viewModelScope.launch {
            val app = getApplication<Application>()
            state = state.update(
                "r.tool.importing" to true,
                "dictionaryImportStatus" to app.getString(R.string.tools_dictionary_importing),
            )
            val name = withContext(Dispatchers.IO) { io.github.zaryob.fumiha.data.dictionaryFileName(files.map { exportDisplayName(app, it, "") }) }
            state = state.update("dictionaryImportName" to name)
            val progress = MutableStateFlow(0)
            val feedback = launch {
                progress.collect { percent ->
                    if (percent > 0) state = state.update(
                        "dictionaryImportStatus" to app.getString(R.string.tools_dictionary_import_progress, percent),
                        "dictionaryImportPercent" to percent,
                    )
                }
            }
            try {
                val id = withContext(Dispatchers.IO) { dictionary.importFrom(files) { progress.value = it } }
                preferences.edit { putLong("dictionary.source", id) }
                if (state.s("r.tool.mode") == "dictionary") lookupDefinition()
                else report(app.getString(R.string.tools_dictionary_imported))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Dictionary import failed", error)
                val message = app.getString(when (error) {
                    is MissingStarDictFiles -> R.string.tools_stardict_import_error
                    is UnsupportedDictionary -> R.string.tools_dictionary_unsupported
                    else -> R.string.tools_dictionary_import_error
                })
                if (state.s("r.tool.mode") == "dictionary") {
                    state = state.update("r.tool.definition" to message)
                } else {
                    report(message, failed = true)
                }
            } finally {
                feedback.cancel()
                state = state.update("r.tool.importing" to false, "dictionaryImportStatus" to null,
                    "dictionaryImportPercent" to null, "dictionaryImportName" to null)
            }
        }
    }

    private fun removeDictionary() {
        val source = state.value("dictionaryPendingRemoval") as? DictionarySource ?: return
        state = state.update("dictionaryPendingRemoval" to null)
        if (dictionaryWrite?.isActive == true) return
        dictionaryWrite = viewModelScope.launch {
            val app = getApplication<Application>()
            state = state.update("dictionaryRemoving" to true)
            report(app.getString(R.string.tools_dictionary_removing))
            try {
                withContext(Dispatchers.IO) { dictionary.remove(source.id) }
                if (preferences.getLong("dictionary.source", -1) == source.id) {
                    preferences.edit { remove("dictionary.source") }
                }
                val remaining = state.list("dictionarySources").filterIsInstance<DictionarySource>().filterNot { it.id == source.id }
                state = state.update("dictionarySources" to remaining)
                refreshDictionarySources()
                if (state.s("r.tool.mode") == "dictionary") lookupDefinition()
                report(app.getString(R.string.tools_dictionary_removed))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not remove offline dictionary", error)
                report(app.getString(R.string.tools_dictionary_remove_error))
            } finally {
                state = state.update("dictionaryRemoving" to false)
            }
        }
    }

    fun importCustomFont(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        write {
            val family = try {
                withContext(Dispatchers.IO) { importCustomFontFamily(app.contentResolver, app.filesDir.resolve("fonts"), uris) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_font_import_error))
                return@write
            }
            val path = family.regular.path
            val faces = family.encode()
            preferences.edit {
                putString("custom.fontPath", path)
                putString("custom.fontName", family.name)
                putString("custom.fontFaces", faces)
            }
            state = state.update("r.f.customPath" to path, "r.f.customName" to family.name, "r.f.customFaces" to faces)
            dispatch("set:r.f.family:custom")
            report(app.getString(R.string.tools_font_imported, family.name))
        }
    }

    /** The notes chosen in the list that it shows: the marks by their ids, the quotes in notebooks by [quoteNoteId]. */
    private fun chosenNotes(): Set<String> =
        state.visibleSelectedNoteIds() + state.visibleSelectedQuotes().map { quoteNoteId(it.notebook, it.item) }

    /** These notes with the notebooks' quotes among [selected], each as a mark without a note that is named for what it is. */
    private suspend fun ReaderNotes.withQuotes(selected: Set<String>?): ReaderNotes {
        val chosen = selected.orEmpty().mapNotNull(::quoteOfNoteId).toSet()
        if (chosen.isEmpty()) return this
        val quotes = repository.allStudyPages().filter { (notebook) -> chosen.any { it.notebook == notebook } }.flatMap { (notebook, _, payload) ->
            decodeScrapPage(payload).items.filter { ChosenQuote(notebook, it.id) in chosen }.map { quote ->
                val id = quoteNoteId(notebook, quote.id)
                val target = decodeCitation(quote.location, quote.page) ?: TextTarget(quote.page, quote.text)
                id to ReaderAnnotation(id, target.copy(text = quote.text), "", underline = false).encode()
            }
        }
        return copy(annotations = annotations + quotes)
    }

    private fun notesExportOptions(selectedOnly: Boolean): NotesExportOptions {
        val selected = if (selectedOnly) chosenNotes().takeIf { it.isNotEmpty() } else null
        return NotesExportOptions(
            includeChapter = state.b("opt.expChapter", true),
            includeTime = state.b("opt.expTime", true),
            includePage = state.b("opt.expPage", true),
            selectedIds = selected,
        )
    }

    private fun notesExportFilename(book: Book, format: String): String {
        val app = getApplication<Application>()
        val name = book.title.ifBlank { book.filename.substringBeforeLast('.') }.take(100)
            .replace(Regex("""[/\\\p{Cntrl}]"""), "_")
        val pdfName = app.getString(R.string.tools_notes_export_filename, name)
        val stem = pdfName.removeSuffix(".pdf")
        return when (format) {
            "md" -> "$stem.md"
            "txt" -> "$stem.txt"
            else -> pdfName
        }
    }

    private fun notesExportMime(format: String): String = when (format) {
        "md" -> "text/markdown"
        "txt" -> "text/plain"
        else -> "application/pdf"
    }

    /**
     * When the user chose a fixed target folder ("notes" -> Documents/note, "beside" -> book's SAF folder),
     * writes the exported notes straight there and returns true. Otherwise returns false so the picker opens.
     */
    fun tryDirectNotesExport(selectedOnly: Boolean = false): Boolean {
        val folderMode = state.s("opt.expFolder", "ask")
        if (folderMode !in listOf("notes", "beside")) return false
        val book = readingBook ?: return false
        if (document == null) return false
        val app = getApplication<Application>()
        val options = notesExportOptions(selectedOnly)
        if (!hasNotesToExport(options.selectedIds)) {
            report(app.getString(R.string.tools_notes_export_empty))
            return true
        }
        val format = state.s("opt.exp", "pdf").takeIf { it in listOf("pdf", "md", "txt") } ?: "pdf"
        val filename = notesExportFilename(book, format)
        val mime = notesExportMime(format)
        val targetUri = when (folderMode) {
            "beside" -> createDocumentBesideBook(app, book, filename, mime).also { created ->
                if (created == null) report(app.getString(R.string.tools_notes_export_beside_unavailable))
            }
            "notes" -> createDocumentInNotesFolder(app, filename, mime)
            else -> null
        } ?: return false
        flushNotebook()
        val chapters = state.document.chapters
        write {
            try {
                val notes = repository.readerNotes(book.id).withQuotes(options.selectedIds)
                writeExportedNotesToUri(app, targetUri, book, notes, format, options, chapters)
                val displayName = exportDisplayName(app, targetUri, filename)
                state = state.update("exportedFileUri" to targetUri.toString(), "exportedFileName" to displayName, "exportedFileMime" to mime)
                if (selectedOnly) {
                    state = state.update("r.notes.select" to false, "r.notes.selected" to emptyList<String>())
                }
                // The card with the file's name and its Open button says so; a second notice only repeated it.
                report(null)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_notes_export_error))
            }
        }
        return true
    }

    private fun createDocumentBesideBook(app: Application, book: Book, filename: String, mime: String): Uri? = runCatching {
        val loc = book.location() ?: return null
        if (holdsSingleBooks(loc.source)) return null
        if (loc.source.startsWith("file:") || loc.uri.startsWith("file:")) {
            val bookFile = Uri.parse(loc.uri).path?.let { java.io.File(it) } ?: return null
            val parentDir = bookFile.parentFile?.takeIf { it.isDirectory && it.canWrite() } ?: return null
            val outFile = java.io.File(parentDir, filename)
            if (!outFile.exists()) outFile.createNewFile()
            return Uri.fromFile(outFile)
        }
        val treeUri = Uri.parse(loc.source)
        val canWriteTree = app.contentResolver.persistedUriPermissions.any { it.uri == treeUri && it.isWritePermission }
        if (!canWriteTree) return null
        val parentDocId = loc.folder.ifBlank { android.provider.DocumentsContract.getTreeDocumentId(treeUri) }
        val parentUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        android.provider.DocumentsContract.createDocument(app.contentResolver, parentUri, mime, filename)
    }.getOrNull()

    private fun createDocumentInNotesFolder(app: Application, filename: String, mime: String): Uri? = runCatching {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return null
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_DOCUMENTS}/note/")
        }
        app.contentResolver.insert(android.provider.MediaStore.Files.getContentUri("external"), values)
    }.getOrNull()

    /** The handwriting on this book's own pages; a second book beside it keeps its ink under its own key. */
    private fun ownPageInk(): Map<*, *> {
        val prefix = "${state.i("r.book")}:"
        return (state.value("r.ink") as? Map<*, *>).orEmpty().filterKeys { it.toString().startsWith(prefix) }
    }

    private fun hasNotesToExport(selectedIds: Set<String>?): Boolean {
        if (selectedIds != null) return annotations.any { it.id in selectedIds } || selectedIds.any { quoteOfNoteId(it) != null }
        val ink = ownPageInk()
        val hasInk = state.ink(split = true).isNotEmpty() || ink.values.any { (it as? List<*>)?.isNotEmpty() == true }
        val hasText = state.s("r.splitText.${state.i("r.book")}").isNotBlank()
        return annotations.isNotEmpty() || hasText || hasInk
    }

    private suspend fun writeExportedNotesToUri(
        app: Application,
        uri: Uri,
        book: Book,
        notes: io.github.zaryob.fumiha.data.ReaderNotes,
        format: String,
        options: NotesExportOptions,
        chapters: List<io.github.zaryob.fumiha.engine.DocumentChapter>,
    ) = withContext(Dispatchers.IO) {
        val output = if (uri.scheme == "file") {
            val file = uri.path?.let { java.io.File(it) } ?: throw IOException("Invalid file URI")
            file.outputStream()
        } else {
            app.contentResolver.openOutputStream(uri, "wt")
                ?: app.contentResolver.openOutputStream(uri)
                ?: throw IOException("Could not open notes output")
        }
        output.use { stream ->
            when (format) {
                "md" -> stream.bufferedWriter().use { it.writeReaderNotesMarkdown(app, book, notes, options, chapters) }
                "txt" -> stream.bufferedWriter().use { it.writeReaderNotesPlainText(app, book, notes, options, chapters) }
                else -> writeReaderNotesPdf(
                    app,
                    book,
                    app.getString(ReaderR.string.tools_annotations),
                    pdfNoteEntries(app, book, notes, options, chapters),
                    notes.text.takeIf { options.selectedIds == null },
                    pdfInkSheets(app, notes, options),
                    stream,
                )
            }
        }
    }

    fun beginNotesExport(selectedOnly: Boolean = false): String? {
        val book = readingBook ?: return null
        if (document == null || savedState.contains(NOTES_EXPORT_BOOK)) return null
        val app = getApplication<Application>()
        val selected = if (selectedOnly) chosenNotes().toList().takeIf { it.isNotEmpty() } else null
        if (!hasNotesToExport(selected?.toSet())) {
            report(app.getString(R.string.tools_notes_export_empty))
            return null
        }
        flushNotebook()
        val format = state.s("opt.exp", "pdf").takeIf { it in listOf("pdf", "md", "txt") } ?: "pdf"
        savedState[NOTES_EXPORT_BOOK] = bundleOf(
            "id" to book.id, "title" to book.title, "file" to book.filename, "author" to book.author,
            "format" to book.format.name, "exportFormat" to format,
            "includeChapter" to state.b("opt.expChapter", true),
            "includeTime" to state.b("opt.expTime", true),
            "includePage" to state.b("opt.expPage", true),
            "selectedIds" to selected?.let { ArrayList(it) },
        )
        return notesExportFilename(book, format)
    }

    fun finishNotesExport(uri: Uri?) {
        val pending = savedState.remove<Bundle>(NOTES_EXPORT_BOOK) ?: return
        if (uri == null) return
        val book = Book(
            id = pending.getString("id") ?: return,
            filename = pending.getString("file").orEmpty(),
            format = pending.getString("format")?.let { runCatching { BookFormat.valueOf(it) }.getOrNull() }
                ?: BookFormat.PDF,
            title = pending.getString("title").orEmpty(),
            author = pending.getString("author").orEmpty(),
        )
        val format = pending.getString("exportFormat") ?: "pdf"
        val mime = notesExportMime(format)
        val selectedIds = pending.getStringArrayList("selectedIds")?.toSet()
        val options = NotesExportOptions(
            includeChapter = pending.getBoolean("includeChapter", true),
            includeTime = pending.getBoolean("includeTime", true),
            includePage = pending.getBoolean("includePage", true),
            selectedIds = selectedIds,
        )
        val chapters = state.document.chapters
        // A text-flow book's pages are known on this thread; the export runs off it.
        val textPages = if (document is PagedTextDocument) pagedVisualPages else null
        val app = getApplication<Application>()
        write {
            try {
                val notes = repository.readerNotes(book.id).withQuotes(selectedIds).withCurrentNotePages(textPages)
                writeExportedNotesToUri(app, uri, book, notes, format, options, chapters)
                val fallback = notesExportFilename(book, format)
                val displayName = exportDisplayName(app, uri, fallback)
                state = state.update("exportedFileUri" to uri.toString(), "exportedFileName" to displayName, "exportedFileMime" to mime)
                if (selectedIds != null) {
                    state = state.update("r.notes.select" to false, "r.notes.selected" to emptyList<String>())
                }
                // The card with the file's name and its Open button says so; a second notice only repeated it.
                report(null)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_notes_export_error))
            }
        }
    }

    fun beginInkPdfExport(): String? {
        val book = readingBook ?: return null
        if (document == null || savedState.contains(INK_PDF_EXPORT_BOOK)) return null
        val app = getApplication<Application>()
        val hasPageInk = ownPageInk().values.any { (it as? List<*>)?.isNotEmpty() == true }
        if (state.ink(split = true).isEmpty() && !hasPageInk) {
            report(app.getString(R.string.tools_ink_pdf_empty))
            return null
        }
        val title = book.title.ifBlank { book.filename.substringBeforeLast('.') }
        savedState[INK_PDF_EXPORT_BOOK] = bundleOf("id" to book.id, "title" to title)
        val name = title.take(100).map { if (it == '/' || it == '\\' || it.isISOControl()) '_' else it }.joinToString("")
        return app.getString(R.string.tools_ink_pdf_filename, name)
    }

    fun finishInkPdfExport(uri: Uri?) {
        val pending = savedState.remove<Bundle>(INK_PDF_EXPORT_BOOK) ?: return
        if (uri == null) return
        val id = pending.getString("id") ?: return
        val title = pending.getString("title").orEmpty()
        val app = getApplication<Application>()
        write {
            try {
                val ink = repository.readerNotes(id).ink
                withContext(Dispatchers.IO) {
                    val output = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Could not open ink output")
                    output.use { writeInkPdf(app, title, ink, it) }
                }
                val displayName = exportDisplayName(app, uri, title.ifBlank { "ink" } + ".pdf")
                state = state.update("exportedFileUri" to uri.toString(), "exportedFileName" to displayName, "exportedFileMime" to "application/pdf")
                // The card with the file's name and its Open button says so; a second notice only repeated it.
                report(null)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_notes_export_error))
            }
        }
    }

    fun beginStudyExport(): String? {
        if (savedState.contains(STUDY_EXPORT_NOTEBOOK)) return null
        val app = getApplication<Application>()
        val notebooks = state.studyNotebooks()
        val activeId = state.s("notes.active").ifEmpty { notebooks.firstOrNull()?.id.orEmpty() }
        val activeNotebook = notebooks.firstOrNull { it.id == activeId }
        val hasOpenScrap = activeId == scrapbook.notebookId && scrapbook.loaded
        if (hasOpenScrap) {
            scrapbook.finishEditing()
            scrapbook.flush()
        }
        val legacyEntries = state.studyEntries().filter { it.noteId == activeId }
        val hasContent = when {
            activeNotebook == null -> false
            hasOpenScrap -> scrapbook.pages.any { !it.isEmpty } || legacyEntries.isNotEmpty()
            else -> activeNotebook.count > 0 || legacyEntries.isNotEmpty()
        }
        if (activeNotebook == null || !hasContent) {
            report(app.getString(R.string.tools_study_export_empty))
            return null
        }
        val format = state.s("opt.exp").takeIf { it in listOf("md", "txt") } ?: "pdf"
        savedState[STUDY_EXPORT_NOTEBOOK] = bundleOf("id" to activeId, "title" to activeNotebook.title, "format" to format)
        val clean = activeNotebook.title.ifBlank { "Calisma Defteri" }.take(80).replace(Regex("""[/\\\p{Cntrl}]"""), "_")
        return app.getString(when (format) {
            "txt" -> R.string.tools_study_export_txt_filename
            "md" -> R.string.tools_study_export_filename
            else -> R.string.tools_study_export_pdf_filename
        }, clean)
    }

    fun finishStudyExport(uri: Uri?) {
        val pending = savedState.remove<Bundle>(STUDY_EXPORT_NOTEBOOK) ?: return
        if (uri == null) return
        val activeId = pending.getString("id") ?: return
        val title = pending.getString("title").orEmpty()
        val format = pending.getString("format") ?: "pdf"
        val openPages = if (activeId == scrapbook.notebookId && scrapbook.loaded) {
            scrapbook.finishEditing()
            scrapbook.flush()
            scrapbook.pages.toList()
        } else null
        val cachedEntries = state.studyEntries().filter { it.noteId == activeId }
        val paper = state.studyNotebooks().firstOrNull { it.id == activeId }?.template ?: state.noteTemplate()
        val app = getApplication<Application>()
        write {
            try {
                val savedPages = openPages ?: decodeScrapPages(repository.studyPages(activeId))
                val entries = savedPages.toStudyExportViews(activeId).ifEmpty { cachedEntries }
                // A notebook not opened since it was a list of entries is laid out on pages as opening it would.
                val pages = if (savedPages.any { !it.isEmpty }) savedPages else pagesFromEntries(repository.studyEntries(activeId))
                // A page with nothing but its paper is still a page of the PDF.
                if (if (format == "pdf") pages.all { it.isEmpty } else entries.isEmpty()) {
                    report(app.getString(R.string.tools_study_export_empty))
                    return@write
                }
                withContext(Dispatchers.IO) {
                    val output = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Could not open study export")
                    if (format == "pdf") output.use { writeNotebookPdf(app, pages, paper, customTemplateStore::load, it) }
                    else output.bufferedWriter(Charsets.UTF_8).use { writer ->
                        if (format == "txt") writer.writeStudyNotebookPlainText(title, entries, app.getString(R.string.notes_export_handwriting))
                        else writer.writeStudyNotebookMarkdown(title, entries)
                    }
                }
                val displayName = exportDisplayName(app, uri, title.ifBlank { "defter" } + ".$format")
                val mime = when (format) {
                    "txt" -> "text/plain"
                    "md" -> "text/markdown"
                    else -> "application/pdf"
                }
                state = state.update("exportedFileUri" to uri.toString(), "exportedFileName" to displayName, "exportedFileMime" to mime)
                // The card with the file's name and its Open button says so; a second notice only repeated it.
                report(null)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_study_export_error))
            }
        }
    }

    private fun exportDisplayName(app: Application, uri: Uri, fallback: String): String = runCatching {
        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback

    private fun open(
        book: Book,
        id: Int,
        note: CatalogNoteMatch? = null,
        citationPage: Int? = null,
        citationTarget: TextTarget? = null,
        relinkOnFailure: PendingRelink? = null,
        onOpened: (() -> Unit)? = null,
    ) {
        // One book is never open in both readers: asked of the reader that does not hold it, the
        // side book closes and the first reader shows the book alone.
        val first = leader
        if (first != null && io.github.zaryob.fumiha.reader.heldByOtherReader(book.id, first.readingBook?.id)) {
            first.closeComparison()
            first.open(book, id, note, citationPage, citationTarget, relinkOnFailure, onOpened)
            return
        }
        if (io.github.zaryob.fumiha.reader.heldByOtherReader(book.id, beside?.readingBook?.id)) closeComparison()
        clearCatalogNotes()
        // A notebook's quotes open their book at a page or passage and leave a way back to the
        // notebook; any other opening, from a tab, the library or the home screen, puts it away, so it
        // no longer follows the reader from book to book.
        if (note == null && citationPage == null && citationTarget == null && state.value("r.returnNote") != null) {
            state = state.update("r.returnNote" to null)
        }
        if (note == null && readingBook?.id == book.id && document != null) {
            state = state.reduce("open:$id")
            persistTabs()
            // The view is not reloaded, so onPageLoaded will not fire again: the page it already
            // shows is drawn, and the cover held over it may go now.
            BookOpening.pageShown(id)
            if (citationTarget != null) openTarget(citationTarget)
            else if (citationPage != null) navigate("jump:$citationPage")
            onOpened?.invoke()
            return
        }
        closeDocument()
        readingBook = book
        // Words chosen in another book are not brought up over this one.
        textAwaitingPack = null
        state = state.reduce("open:$id").update(
            "r.filename" to book.filename, "r.loading" to true, "r.page" to 1,
            "r.prev" to 1, "r.canReturn" to false, "r.returnOffer" to 0, "r.progress" to (book.progress ?: 0),
            // The chapter count is the engine's to say; until it does, the row shows none.
            "r.part" to 0, "r.parts" to 0, "r.scr.counts" to null, "r.scr.starts" to null, "r.scr.file" to 0,
            "r.exitConfirm" to false, "r.rtl" to false, "r.flow" to "auto", "r.flowChoice" to false, "r.pdf.textOffer" to false,
            "r.translate.srcAuto" to true, "r.translate.unsupportedLang" to "", "r.translate.status" to "", "r.translate.text" to "",
            "r.epub" to (book.format == BookFormat.EPUB || book.format == BookFormat.MOBI || book.format == BookFormat.FB2), "r.pdf.panX" to 0, "r.pdf.panY" to 0,
            "r.pdf.column" to 0, "r.pdf.grid" to 1, "r.find" to "", "r.search.status" to "", "r.search.results" to emptyList<ReaderResult>(),
            "r.split" to null, "r.pen.on" to false, "r.pen.tool" to state.penPreset(state.i("r.pen.slot")).tool, "r.inkProjection" to null,
            "r.inkSheet" to null,
            "r.ink" to emptyMap<String, String>(), "r.splitInk" to emptyMap<String, String>(), "r.inkJoined" to null,
            CARRIED_INK_PATH to null,
        )
        // A book opening beside another shares the pen that is already out.
        leader?.let(::takeShared)
        persistTabs()
        // Each text file is read as was chosen for it; until something is, as was chosen for all of them.
        if (book.format == BookFormat.TXT) state = state.update(TEXT_ENCODING_KEY to textEncoding(
            preferences.getString(typographyPrefix(book) + TEXT_ENCODING_KEY, null), preferences.getString(TEXT_ENCODING_KEY, null),
        ))
        val flowText = book.format.isReflowable
        val fixedFormat = book.format.isFixedLayout
        if (flowText) {
            val prefix = typographyPrefix(book)
            val custom = epubAppearanceDefaults.keys.any { preferences.contains(prefix + it) }
            state = state.update("r.scope" to "book", "r.flow" to preferences.getString(prefix + EPUB_FLOW_KEY, "auto").orEmpty())
            loadTypography(book.takeIf { custom })
        }
        bookmarks.clear()
        wordlessBookmarks.clear()
        state = state.update("r.bms" to emptyList<Int>(), BOOKMARK_WORDS to null, "r.pos.page" to 0, "r.pos.lone" to false, "r.toc" to "toc", "r.tocPage" to 0)
        opening = viewModelScope.launch {
            var created: ReadingDocument? = null
            try {
                val (source, folder) = scopeLocation(book)
                val file = accessibleBookLocation(getApplication<Application>(), book, source, folder)
                    ?: throw SecurityException("Folder access unavailable")
                val uri = file.uri.toUri()
                if (fixedFormat) {
                    pdfFolder = file.takeUnless { it.source == OPENED_BOOKS }?.let { folderKey(it.source, it.folder) }
                    val isPdf = book.format == BookFormat.PDF
                    val phone = isPhoneScreen()
                    val hasSavedLayout = pdfAppearance.hasLayout(book.id, pdfFolder)
                    state = pdfAppearance.restore(state, book.id, pdfFolder, defaultLayout = defaultPdfLayout(isPdf, phone)).update(
                        "r.pdf.zoom" to defaultPdfZoom(isPdf, phone, hasSavedLayout),
                        "r.pdf.manual" to 100,
                        "r.pdf.folderAvailable" to (pdfFolder != null),
                        "r.pdf.folderProfile" to pdfAppearance.hasFolder(pdfFolder),
                    )
                }
                lastWrite?.join()
                val location = repository.readingPosition(book)
                // Before anything is saved for this opening.
                val lastRead = repository.lastReadAt(book)
                val visited = repository.readingCoverage(book)
                val readMillis = repository.readingMillis(book.id)
                val savedMarks = repository.readerAttachments(book, "annotation")
                val ink = repository.readerAttachments(book, "ink")
                val notebook = repository.readerAttachments(book, "notebook")["text"].orEmpty()
                val savedBookmarks = repository.readerAttachments(book, "bookmark")
                val encoding = state.s(TEXT_ENCODING_KEY, "UTF-8")
                withContext(Dispatchers.IO) {
                    created = engine.open(AndroidBookSource(uri, encoding), book.format)
                }
                val opened = checkNotNull(created)
                (opened as? EpubDocument)?.flow = state.s("r.flow", "auto")
                val marks = savedMarks.mapNotNull { (key, raw) -> ReaderAnnotation.decode(key, raw) }
                val mark = note?.mark?.let { requested -> marks.firstOrNull { it.id == requested.id } }
                (opened as? EpubDocument)?.learn(marks.map { it.target.locator } + savedBookmarks.values + location + citationTarget?.locator)
                val focusTarget = mark?.target ?: citationTarget
                val resolvedCitationPage = citationTarget?.page?.takeIf { it > 0 } ?: citationPage
                val pdfPosition = if (opened is FixedPageDocument) PdfReadingPosition.decode(location) else null
                val decodedPaged = if (opened is PagedTextDocument) decodePagedOffset(location) else null
                val citationPagedOffset = if (opened is PagedTextDocument) {
                    decodePagedOffset(focusTarget?.locator)?.first
                } else null
                pendingPagedCharOffset = citationPagedOffset ?: decodedPaged?.first
                val previous = when (opened) {
                    is FixedPageDocument -> resolvedCitationPage ?: pdfPosition?.page ?: location?.toIntOrNull() ?: 1
                    is EpubDocument -> {
                        // MOBI and FB2 books read before they were converted kept a plain-text position, and
                        // an iPhone kept the chapter alone: how much of the book was read is what they share.
                        val kept = opened.reopen(location)
                        val saved = kept
                            ?: book.progress?.takeIf { it > 0 && (decodePagedOffset(location) != null || PdfReadingPosition.decode(location) != null) }
                            ?.let(opened::locatorForProgress)
                        val exact = focusTarget?.let { opened.restore(it.locator) }
                        val target = exact ?: focusTarget?.let { opened.locator(it.page) }
                            ?: citationPage?.let { opened.locator(it) }
                        if (focusTarget != null && exact == null) {
                            report(getApplication<Application>().getString(R.string.tools_passage_not_found))
                        }
                        opened.current = target ?: saved
                        epubLeftAt = kept.takeIf { target == null }
                        epubSteppedBack = false
                        if (target != null && saved != null && target != saved) trail.leave(Place(saved.position ?: 1, saved))
                        saved?.position ?: 1
                    }
                    is PagedTextDocument -> decodedPaged?.second ?: location?.toIntOrNull() ?: 1
                    else -> location?.toIntOrNull() ?: 1
                }
                val page = when (opened) {
                    is FixedPageDocument -> focusTarget?.page?.takeIf { it > 0 } ?: resolvedCitationPage ?: previous
                    is EpubDocument -> opened.current?.position ?: previous
                    is PagedTextDocument -> {
                        val off = citationPagedOffset
                        when {
                            off != null -> opened.canonicalPageForOffset(off)
                            focusTarget?.page?.takeIf { it > 0 } != null -> focusTarget.page
                            resolvedCitationPage != null -> resolvedCitationPage
                            else -> previous
                        }
                    }
                    else -> previous
                }
                currentLocation = location
                queuedPosition = book.progress?.let { progress -> location?.let { ReadingPosition(it, progress) } }
                updateAnnotations(marks)
                restoreInk(id, ink)
                loadBookmarks(savedBookmarks)
                coverage = ReadingCoverage(visited)
                state = state.update("r.splitText.$id" to notebook)
                // The removed drawing split kept its work on the book; it belongs in the notebook.
                migrateSplitPad(book, ink, notebook)
                document = opened
                created = null
                if ((opened as? EpubDocument)?.hasForeign == true) {
                    updateAnnotations(marks)
                    loadBookmarks(savedBookmarks)
                }
                if (opened is EpubDocument) preferences.edit { putInt(BOOK_LENGTH + book.id, opened.timeline.pages) }
                val pace = bookPace(
                    readMillis, visited, if (opened is EpubDocument) EPUB_COVERAGE_SLOTS else opened.timeline.pages, opened.timeline.pages,
                    when (opened) {
                        is EpubDocument -> POSITION_READING_MILLIS
                        is ComicDocument -> null
                        else -> PAGE_READING_MILLIS
                    },
                )
                val view = when {
                    opened is FixedPageDocument && (mark != null || citationTarget?.boxes?.isNotEmpty() == true) ->
                        state.update("r.pdf.layout" to "page", "r.pdf.zoom" to "fit")
                    pdfPosition != null -> pdfPosition.restore(state,
                        preferAppearance = pdfPosition.usesAppearance || pdfAppearance.hasLayout(book.id, pdfFolder))
                    else -> state
                }
                state = view.withDocument(opened.timeline).update(
                    "r.page" to page.coerceIn(1, opened.timeline.pages),
                    "r.prev" to previous.coerceIn(1, opened.timeline.pages),
                    "r.canReturn" to run {
                        if (page != previous && opened !is EpubDocument) trail.leave(Place(previous, pdf = pdfPosition, offset = decodedPaged?.first))
                        trail.canGoBack
                    },
                    "r.canForward" to false,
                    "r.progress" to ((opened as? EpubDocument)?.let { epub -> epub.current?.let(epub::progress) } ?: book.progress ?: 0),
                    "r.split" to if (note?.kind == "notebook") "text" else null,
                    "r.loading" to false,
                    "r.epub" to (opened is EpubDocument),
                    "r.rtl" to rightToLeft(opened), "r.turned" to (if (opened is EpubDocument) 0 else null), "r.turnAsked" to null,
                    "r.flowChoice" to ((opened as? EpubDocument)?.flowChoice == true),
                    // The pace is taken once, as the book opens: time spent in it over how much of it has been seen.
                    "r.paceMs" to pace?.first,
                    // Until enough of the book is read the time is the usual one, and says so.
                    "r.paceGuess" to (pace?.second == true),
                    "r.searchSupported" to (opened !is ComicDocument),
                    "r.ttsHere" to (opened is EpubDocument || opened is PagedTextDocument || opened is PdfDocument),
                    "r.ttsSupported" to (opened is EpubDocument || opened is PagedTextDocument || opened is PdfDocument || opened is DjvuDocument),
                ).comingBack(lastRead, System.currentTimeMillis(), elsewhere = note != null || citationPage != null || citationTarget != null)
                textFocus = null
                litPlace = focusTarget?.let(::LitPlace)
                if (opened is FixedPageDocument) pendingPdfReveal = focusTarget
                if (opened is PdfDocument && state.s("r.pdf.layout") == "reflow") loadPdfReflow()
                refreshBookScrapQuotes(book.id)
                restoreDrafts(book)
                onOpened?.invoke()
                updateReadingSession()
                write { repository.markOpened(book.id) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not open document", error)
                if (relinkOnFailure != null) {
                    readingBook = null
                    showRelinkDialog(relinkOnFailure.copy(oldBookId = book.id, oldBookTitle = book.title))
                } else if (error is java.io.FileNotFoundException || error is SecurityException) {
                    // The file was moved or deleted: offer to choose it again, as opening a quote
                    // whose book has gone already does, instead of only saying it could not open.
                    readingBook = null
                    showRelinkDialog(
                        PendingRelink(
                            noteId = "", oldBookId = book.id, oldBookTitle = book.title,
                            page = state.i("r.page").coerceAtLeast(1), entryId = "", target = null,
                        ),
                        stayInReader = true,
                    )
                } else {
                    val errorRes = when (error) {
                        is SecurityException -> R.string.catalog_access_error
                        is CompressedRarUnsupportedException -> R.string.document_cbr_compressed_error
                        is DrmProtectedDocumentException, is MobiDrmException -> R.string.document_drm_error
                        is UnsupportedCompressionException -> R.string.document_mobi_compression_error
                        else -> R.string.document_open_error
                    }
                    state = state.update(
                        "r.loading" to false, "r.err" to true,
                        // Nothing more is known than that it would not open: the page then says what may be tried.
                        "r.errPlain" to (errorRes == R.string.document_open_error),
                        "msg" to getApplication<Application>().getString(errorRes),
                    )
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { created?.close() }
            }
        }
    }

    private fun here(): Place? = when (val active = document) {
        null -> null
        is EpubDocument -> active.current?.let { Place(state.i("r.page"), it) }
        is FixedPageDocument -> state.i("r.page").let { page ->
            Place(page, pdf = PdfReadingPosition.decode(currentLocation)?.takeIf { it.page == page })
        }
        is PagedTextDocument -> state.i("r.page").let { page -> Place(page, offset = pagedVisualPages?.getOrNull(page - 1)?.first) }
        else -> null
    }

    /** Keeps the place being left by a jump. Steps of one drag along the progress rail count as one. */
    private fun leavePlace(from: Place? = here(), seeking: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val sameDrag = seeking && now - lastSeekAt < SEEK_SETTLE_MS
        lastSeekAt = if (seeking) now else 0L
        val left = from != null && !sameDrag
        if (left) trail.leave(from)
        state = state.movedOn().update("r.canReturn" to trail.canGoBack, "r.canForward" to trail.canGoForward,
            "r.prev" to (trail.peekBack()?.page ?: state.i("r.prev")), "r.returnOffer" to returnOffer(jumped = true),
            // The page being left still has its number on the foot line: the offer names it by that.
            "r.returnPage" to if (left) state.screenPage else state.i("r.returnPage"))
    }

    /** What is left of the foot line's offer of the way back, after a jump or a page the reader turned. */
    private fun returnOffer(jumped: Boolean = false, turned: Boolean = false): Int =
        returnOfferAfter(state.i("r.returnOffer"), jumped, turned, trail.canGoBack)

    /** A link inside the book is about to be followed. */
    fun onEpubLink() {
        personMove = true
        leavePlace()
    }

    /** Steps back through the places left by jumping, or forward again. */
    private fun retrace(forward: Boolean) {
        val now = here() ?: return
        val place = (if (forward) trail.forward(now) else trail.back(now)) ?: return
        if (place.locator != null) {
            personMove = true
            if (!goEpub(place.locator)) personMove = false
        } else {
            state = state.update("r.page" to place.page.coerceIn(1, state.document.pages),
                "r.pdf.panX" to 0, "r.pdf.panY" to 0, "r.pdf.column" to 0)
            if (place.pdf != null) state = place.pdf.restore(state)
            if (place.offset != null) pendingPagedCharOffset = place.offset
            displayedCoverage = null
        }
        // The way back was taken, or undone: either way the foot line has nothing more to offer.
        state = state.update("r.canReturn" to trail.canGoBack, "r.canForward" to trail.canGoForward,
            "r.prev" to (trail.peekBack()?.page ?: now.page), "r.returnOffer" to 0)
    }

    /** The book finished since it was opened: the library's record of it says so a moment later. */
    private var finishedBook: String? = null

    /** Marks the open book finished, as the library's own switch does, if [move] is what ends it. */
    private fun finishBook(move: LastMove, onLastPage: () -> Boolean = ::atBookEnd): Boolean {
        if (move == LastMove.Elsewhere || document == null) return false
        val open = readingBook ?: return false
        val progress = if (finishedBook == open.id) BOOK_FINISHED else (book(state.i("r.book"))?.takeIf { it.id == open.id } ?: open).progress
        if (!bookEnds(move, onLastPage(), progress)) return false
        finishedBook = open.id
        flushPosition()
        write { repository.progress(open, BOOK_FINISHED) }
        // One that is being left has the way it is left by kept with it, by whoever asked.
        if (move != LastMove.ToLibrary) closeFinishedBook()
        return true
    }

    /**
     * Has the cover of the book just finished close over its last page; [by] is what it was being left with. False where
     * the book does not close: beside another one, and when its page is on its way out under a finger.
     */
    private fun closeFinishedBook(by: String = ""): Boolean {
        val book = readingBook ?: return false
        if (leader != null || beside != null || state.s("screen") != "reader" || BookOpening.leavesQuietly) return false
        if (state.books.none { it.id == state.i("r.book") }) return false
        finishReadingSession()
        viewModelScope.launch {
            // The words under the cover come with it, unless the library is slow to say what they are.
            val read = try {
                withTimeoutOrNull(FINISHED_READ_WAIT_MS) { repository.bookRead(book) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (finishedBook != book.id || state.s("screen") != "reader" || beside != null) return@launch
            stopSpeech()
            scrapbook.putPenAway()
            val locale = getApplication<Application>().resources.configuration.locales[0]
            val day = java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
            state = state.withBookFinished(LocalDate.now().format(day), read, by)
        }
        return true
    }

    /** Whether the last page of the book is in view. An EPUB's engine knows its screen before the state does. */
    private fun atBookEnd(): Boolean {
        val epub = document as? EpubDocument
        val place = epub?.current
        if (epub == null || place == null || epub.screenFiles.isEmpty()) return state.onLastPage()
        if (place.file != epub.screenFiles.last()) return false
        // A chapter of vertical lines pages itself, and says that its last page is all of it.
        if (epub.vertical) return place.share == 1.0 || state.onLastPage()
        val (screen, screens) = epubNavigator?.screensAt(place, vertical = false) ?: return state.onLastPage()
        return screen == screens - 1
    }

    /** [following] is the voice turning the page, which is reading on and not a jump. */
    private fun navigate(action: String, following: Boolean = false) {
        // The voice moves the page without the shared actions: what is written over the page is put
        // away on the page it was written on, as a turn by hand does.
        state.draftsLeftBy(action).forEach(::dispatchAction)
        epubInkGo?.cancel()
        anchorWaitingInk()
        // Leaving the page puts away the menu of a selection or a mark on it: what it points at is
        // no longer on screen. A note card being written stays.
        if (state.s("r.tool.mode") in listOf("inkMark", "inkMarks", "selection", "annotation")) dismissTool()
        pendingPdfReveal = null
        pdfSelectionJob?.cancel()
        val command = action.substringBefore(':')
        if (command == "backpos" || command == "forwardpos") return retrace(forward = command == "forwardpos")
        // A page let go of before it was over: an EPUB turns back the way it came, and any other book has
        // the page it was on, which a turn back need not reach where two pages are in view.
        val unturned = action.takeIf { command == "unturn" }?.split(':')?.getOrNull(1)?.toIntOrNull()
        if (unturned != null && document is EpubDocument) {
            val said = saidBeforeTurn
            navigate("turn:${-(action.substringAfterLast(':').toIntOrNull() ?: return)}")
            saidBeforeTurn = said
            takingBack = true
            return
        }
        takingBack = unturned != null
        if (command == "turn") saidBeforeTurn = state.saysWereHere
        val delta = action.substringAfterLast(':').toIntOrNull() ?: 0
        val seeking = command == "epubSeek" || command == "set"
        val jumping = command != "turn" && unturned == null && !following
        val epub = document as? EpubDocument
        if (epub != null) {
            val navigator = epubNavigator ?: return
            when (command) {
                "turn" -> {
                    if (delta > 0 && !following && finishBook(LastMove.Forward)) return
                    // The turn is marked as whoever asked for it, and only when the engine takes it.
                    val (person, voice) = turnMarks(personAsked = !following, taken = true)
                    personMove = person
                    voiceMove = voice
                    val moved = when {
                        epub.vertical -> {
                            state = state.update("r.turnAsked" to "asked")
                            viewModelScope.launch {
                                val came = navigator.turnVerticalPage(forward = delta > 0) { place -> onEpubPosition(epub, place) }
                                state = state.update("r.turnAsked" to if (came) "came" else "none")
                                if (!came) {
                                    personMove = false
                                    voiceMove = false
                                }
                            }
                            true
                        }
                        delta > 0 -> navigator.goForward()
                        else -> navigator.goBackward()
                    }
                    if (moved) state = state.update("r.turned" to state.i("r.turned") + if (delta > 0) 1 else -1,
                        "r.returnOffer" to returnOffer(turned = !following))
                    if (moved && !epub.vertical) showEpubTurnAhead(epub, forward = delta > 0)
                    if (!moved) {
                        personMove = false
                        voiceMove = false
                        // The engine alone knows the last pages of a book it lays out page by page.
                        if (delta > 0 && !following && epub.screenFiles.isEmpty()) finishBook(LastMove.Forward) { true }
                    }
                }
                else -> {
                    val target = when (command) {
                        "bookmarkGo" -> epub.restore(bookmarks[delta])
                        "epubSeek" -> epub.locatorForProgress(delta)
                        else -> {
                            val page = state.reduce(action).i("r.page")
                            if (page == state.i("r.page")) return
                            epub.locator(page, chapter = command == "ch" || command == "jump")
                        }
                    }
                    if (target != null) jumpEpub(epub, target, seeking)
                }
            }
        } else if (document is FixedPageDocument) {
            if (command == "turn" && state.i("r.pdf.grid") > 1) {
                val grid = state.i("r.pdf.grid")
                val target = state.i("r.pdf.previewTarget", pdfPreviewFirstPage)
                state = state.update("r.pdf.previewTarget" to (target + delta * grid).coerceIn(1, state.document.pages))
                return
            }
            val layout = state.s("r.pdf.layout", "page")
            val steppedLayout = layout in listOf("columns", "comic", "custom", "split")
            val zoomedScroll = state.s("r.pdf.zoom") == "width" || (state.s("r.pdf.zoom") == "manual" && state.n("r.pdf.manual") > 100.0)
            val verticalStepped = steppedLayout || (shownPdf?.frame?.maxPanY ?: 0) > 0
            if (command == "turn" && verticalStepped && moveColumn(delta)) return
            val page = state.i("r.page")
            val navigation = when {
                command == "bookmarkGo" -> "jump:$delta"
                unturned != null -> "jump:$unturned"
                // A voice reads one page after the other; a hand turns the two that are in view.
                command == "turn" && state.pdfSpread() -> {
                    if (delta > 0 && page >= state.document.pages - 1) {
                        if (!following) finishBook(LastMove.Forward)
                        return
                    }
                    "jump:${page + 2 * delta}"
                }
                // Two pages of the book beside each other: the last two stay in view together at
                // its end, so a book of an odd count never shows its last page twice.
                command == "turn" && pagesLinked() && !following ->
                    "jump:${(page + 2 * delta).coerceIn(1, (state.document.pages - 1).coerceAtLeast(1))}"
                else -> action
            }
            val next = state.reduce(navigation)
            if (next.i("r.page") == page) {
                if (command == "turn" && delta > 0 && !following) finishBook(LastMove.Forward)
                return
            }
            if (jumping) leavePlace(seeking = seeking)
            val lastColumnIndex = (pdfRegionCount(shownPdf?.frame) - 1).coerceAtLeast(0)
            state = next.update(
                "r.canReturn" to trail.canGoBack, "r.canForward" to trail.canGoForward, "r.prev" to state.i("r.prev"),
                "r.returnOffer" to returnOffer(turned = command == "turn" && !following),
                "r.pdf.panX" to 0,
                "r.pdf.panY" to if ((steppedLayout || zoomedScroll || verticalStepped) && command == "turn" && delta < 0) Int.MAX_VALUE else 0,
                "r.pdf.column" to if (steppedLayout && command == "turn" && delta < 0) lastColumnIndex else 0,
            )
            displayedCoverage = null
            if (state.i("r.page") != page) speechTurn(personMoved = !following, voiceMoved = following)
            if (document is PdfDocument && state.s("r.pdf.layout") == "reflow" && state.i("r.pdf.grid") <= 1) {
                loadPdfReflow()
            }
        } else if (document is PagedTextDocument) {
            val page = state.i("r.page")
            val navigation = if (command == "bookmarkGo") {
                val targetOffset = decodePagedOffset(bookmarks[delta])?.first
                val resolvedPage = if (targetOffset != null && !pagedVisualPages.isNullOrEmpty()) {
                    (pagedVisualPages!!.indexOfFirst { targetOffset <= it.last }.takeIf { it >= 0 } ?: pagedVisualPages!!.lastIndex) + 1
                } else delta
                "jump:$resolvedPage"
            } else if (unturned != null) "jump:$unturned" else action
            val next = state.reduce(navigation)
            if (next.i("r.page") == page) {
                if (command == "turn" && delta > 0 && !following) finishBook(LastMove.Forward)
                return
            }
            if (jumping) leavePlace(seeking = seeking)
            state = next.update("r.canReturn" to trail.canGoBack, "r.canForward" to trail.canGoForward, "r.prev" to state.i("r.prev"),
                "r.returnOffer" to returnOffer(turned = command == "turn" && !following))
            displayedCoverage = null
            if (state.i("r.page") != page) speechTurn(personMoved = !following, voiceMoved = following)
        }
    }

    fun onPreviewFirstVisible(page: Int) {
        pdfPreviewFirstPage = page
    }

    private fun jumpEpub(epub: EpubDocument, target: EpubPlace, seeking: Boolean = false): Boolean {
        val from = epub.current?.let { Place(state.i("r.page"), it) }
        personMove = true
        if (!goEpub(target)) {
            personMove = false
            return false
        }
        leavePlace(from, seeking)
        return true
    }

    private var verticalReveal: Job? = null

    /** Sends the book to [target]; a page of vertical lines is asked to show the place itself. */
    fun goEpub(target: EpubPlace): Boolean {
        val navigator = epubNavigator ?: return false
        anchorWaitingInk()
        (document as? EpubDocument)?.pageGate?.arm(target.gatePage, android.os.SystemClock.elapsedRealtime())
        if (!navigator.go(target)) return false
        (document as? EpubDocument)?.takeIf { !it.vertical }?.let { book ->
            // A place seen before is the screen it was then; the head of a chapter is its first.
            val screen = epubLayout?.let { epubScreenSeen[epubScreenKey(it, target)] } ?: 0.takeIf { (target.share ?: 0.0) == 0.0 }
            if (target.position != null || target.share != null) {
                showEpubInkAhead(book, target.file, target.share ?: 0.0, screen, at = target.position)
            }
        }
        settleEpubPlace(target)
        return true
    }

    /**
     * Sends the book, in a [view] now [width] by [height], to the page [letter] is on. False when the
     * page cannot say which that is, or the book has been taken elsewhere meanwhile.
     */
    suspend fun goEpubLetter(document: EpubDocument, view: EpubView, letter: EpubFirstLetter, width: Int, height: Int): Boolean {
        if (document.vertical || document.rightToLeft) return false
        val found = epubLetterPlace(withTimeoutOrNull(EPUB_LETTER_WAIT_MS) {
            runCatching { view.evaluateJavascript(epubLetterScript(letter.letter)) }.getOrNull()
        }) ?: return false
        val here = document.current ?: return false
        if (this.document !== document || here.file != letter.file) return false
        if (kotlin.math.abs((here.share ?: 0.0) - found.share) > 1e-6 && !goEpub(here.atShare(found.share))) return false
        document.firstLetter = letter.copy(share = found.share, screen = found.screen, width = width, height = height)
        return true
    }

    /**
     * [goEpubLetter] for a page that is just being laid out anew: it is asked where the letter is
     * until it says the same twice, so the book is sent once, and as soon as the page has its shape.
     */
    suspend fun returnToEpubLetter(document: EpubDocument, view: EpubView, letter: EpubFirstLetter, width: Int, height: Int): Boolean {
        if (document.vertical || document.rightToLeft) return false
        delay(EPUB_LETTER_SHAPE_MS)
        var last: EpubLetterPlace? = null
        repeat(EPUB_LETTER_ASKS) {
            val said = epubLetterPlace(withTimeoutOrNull(EPUB_LETTER_WAIT_MS) {
                runCatching { view.evaluateJavascript(epubLetterScript(letter.letter)) }.getOrNull()
            })
            if (said != null && said == last) return goEpubLetter(document, view, letter, width, height)
            last = said
            delay(EPUB_LETTER_AGAIN_MS)
        }
        return goEpubLetter(document, view, letter, width, height)
    }

    /**
     * Keeps the first letter of every page [view] comes to rest on, for as long as it is [width] by
     * [height]. The page the book was sent to by its letter keeps the letter it was sent by.
     */
    suspend fun keepEpubLetter(document: EpubDocument, view: EpubView, width: Int, height: Int) {
        if (document.vertical || document.rightToLeft) return
        view.places.collectLatest { place ->
            delay(EPUB_LETTER_REST_MS)
            val seen = epubLetterPlace(withTimeoutOrNull(EPUB_LETTER_WAIT_MS) {
                runCatching { view.evaluateJavascript(EPUB_FIRST_LETTER_SCRIPT) }.getOrNull()
            }) ?: return@collectLatest
            val kept = document.firstLetter
            val letter = kept?.letter?.takeIf { kept.file == place.file && kept.screen == seen.screen && kept.shownAt(width, height) } ?: seen.letter
            document.firstLetter = EpubFirstLetter(place.file, letter, place.share ?: 0.0, seen.screen, width, height)
        }
    }

    /**
     * Brings [target] into view in a book the reader lays out against the EPUB engine's own measure: pages of
     * vertical lines, or rows in a book written in vertical lines.
     */
    fun settleEpubPlace(target: EpubPlace) {
        val navigator = epubNavigator ?: return
        val epub = document as? EpubDocument ?: return
        verticalReveal?.cancel()
        verticalReveal = viewModelScope.launch { settleEpubPlace(navigator, epub, target) }
    }

    private suspend fun settleEpubPlace(navigator: EpubView, epub: EpubDocument, target: EpubPlace) {
        when {
            epub.vertical -> navigator.revealVerticalPlace(target)
            epub.horizontalOverride -> navigator.settleHorizontalPlace(target)
        }
    }

    private fun showBookMap() {
        val active = document ?: return
        val book = readingBook ?: return
        val epub = active as? EpubDocument
        val total = active.timeline.pages
        val current = state.i("r.page").coerceIn(1, total)
        fun fraction(page: Int, target: EpubPlace?): Double =
            if (epub != null && target != null) epub.progressFraction(target)
            else (page - 1).toDouble() / total

        val entries = buildList<BookMapEntry> {
            if (epub != null) {
                epub.mapChapters.forEach { (label, locator) ->
                    add(BookMapEntry(MapMark.SECTION, epub.progressFraction(locator), locator.position ?: 1, label, locator))
                }
            } else if (active is PagedTextDocument) {
                if (active.timeline.chapters.isNotEmpty()) {
                    active.timeline.chapters.forEach { chapter ->
                        add(BookMapEntry(MapMark.SECTION, fraction(chapter.page, null), chapter.page, chapter.title))
                    }
                } else {
                    for (page in 1..total step 10) {
                        add(BookMapEntry(MapMark.PAGES, fraction(page, null), page, endPage = minOf(total, page + 9)))
                    }
                }
            } else {
                for (page in 1..total step 25) {
                    add(BookMapEntry(MapMark.PAGES, fraction(page, null), page, endPage = minOf(total, page + 24)))
                }
                val id = state.i("r.book").toString()
                val ink = state.value("r.ink") as? Map<*, *>
                ink?.forEach { (key, strokes) ->
                    val page = key.toString().takeIf { it.substringBefore(':') == id }?.substringAfter(':')?.toIntOrNull()
                    if (page != null && page in 1..total && (strokes as? List<*>)?.isNotEmpty() == true) {
                        add(BookMapEntry(MapMark.INK, fraction(page, null), page))
                    }
                }
            }
            bookmarks.forEach { (page, location) ->
                val target = epub?.let { it.restore(location) ?: it.locator(page) }
                if (page in 1..total) add(BookMapEntry(MapMark.BOOKMARK, fraction(page, target), page, locator = target))
            }
            annotations.forEach { mark ->
                val page = mark.target.page.coerceIn(1, total)
                val target = epub?.let { it.restore(mark.target.locator) ?: it.locator(page) }
                val kind = if (mark.note.isBlank() && mark.ink.isEmpty()) MapMark.HIGHLIGHT else MapMark.NOTE
                add(BookMapEntry(kind, fraction(page, target), page, mark.note.ifBlank { mark.target.text }, target,
                    annotation = mark.target.takeIf { epub == null }))
            }
        }.sortedBy { it.progress }
        coverage.settle(SystemClock.elapsedRealtime())
        flushCoverage()
        state = state.update("r.menu" to false, "r.panel" to null)
        bookMap = BookMapSnapshot(book.title, state.i("r.progress"), current, total, epub != null, state.b("r.canReturn"),
            entries, coverage.ranges(if (epub == null) total else EPUB_COVERAGE_SLOTS))
    }

    private fun jumpFromMap(entry: BookMapEntry) {
        val epub = document as? EpubDocument
        val target = entry.locator
        bookMap = null
        if (entry.annotation != null) openTarget(entry.annotation)
        else if (epub == null) navigate("jump:${entry.page}")
        else if (target != null) jumpEpub(epub, target)
    }

    private fun showPdfText(page: Int = state.i("r.page")) {
        val active = document as? PdfDocument ?: return
        val book = readingBook ?: return
        val pages = active.timeline.pages
        if (page !in 1..pages || (pdfText?.page == page && pdfTextJob?.isActive == true)) return
        pdfTextJob?.cancel()
        pdfText = PdfTextSnapshot(page, pages, pdfTextSize)
        state = state.update("r.menu" to false, "r.panel" to null)
        if (page != state.i("r.page")) {
            state = state.update("r.page" to page, "r.pdf.panX" to 0, "r.pdf.panY" to 0, "r.pdf.column" to 0)
            displayedCoverage = null
            shownPdf = null
            val viewport = state.pdfViewport(1, 1)
            savePdfPosition(PdfReadingPosition.atPageStart(viewport))
        }
        pdfTextJob = viewModelScope.launch {
            try {
                val result = pdfTextReader.read(book, active, page)
                if (document === active && pdfText?.page == page) pdfText = pdfText?.copy(content = result)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (document === active && pdfText?.page == page) pdfText = pdfText?.copy(failed = true)
            } finally {
                updateCoverage()
            }
        }
    }

    private fun closePdfText() {
        pdfTextJob?.cancel()
        pdfTextJob = null
        pdfText = null
    }

    private fun closePdfReflow() {
        pdfReflowJob?.cancel()
        pdfReflowJob = null
        pdfReflowPrefetchJob?.cancel()
        pdfReflowPrefetchJob = null
        pdfReflow = null
    }

    private fun loadPdfReflow(forceOcr: Boolean = false, forceReload: Boolean = false) {
        val active = document as? PdfDocument ?: return
        val book = readingBook ?: return
        if (state.s("r.pdf.layout") != "reflow" || state.i("r.pdf.grid") > 1) return
        val page = state.i("r.page").coerceIn(1, active.timeline.pages)
        val existing = pdfReflow
        if (!forceOcr && !forceReload && existing?.page == page &&
            (pdfReflowJob?.isActive == true || (existing.content != null && !existing.loading && !existing.failed))) {
            return
        }
        pdfReflowJob?.cancel()
        pdfReflow = PdfReflowState(
            page = page,
            pages = active.timeline.pages,
            loading = !forceOcr,
            ocrRunning = forceOcr,
            content = if (forceOcr) existing?.content else null,
        )
        pdfReflowJob = viewModelScope.launch {
            try {
                val raw = if (forceOcr) {
                    pdfTextReader.read(book, active, page)
                } else {
                    pdfTextReader.readEmbeddedOrCached(book, active, page)
                }
                val built = PdfReflow.buildReflowPage(page, raw)
                if (document === active && state.s("r.pdf.layout") == "reflow" && state.i("r.page") == page) {
                    pdfReflow = PdfReflowState(
                        page = page,
                        pages = active.timeline.pages,
                        loading = false,
                        ocrRunning = false,
                        content = built,
                    )
                }
                if (!forceOcr && raw != null && !raw.recognized && page < active.timeline.pages) {
                    pdfReflowPrefetchJob?.cancel()
                    pdfReflowPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
                        runCatching { pdfTextReader.readEmbeddedOrCached(book, active, page + 1) }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (document === active && state.s("r.pdf.layout") == "reflow" && state.i("r.page") == page) {
                    pdfReflow = PdfReflowState(page, active.timeline.pages, loading = false, ocrRunning = false, failed = true)
                }
            } finally {
                updateCoverage()
            }
        }
    }

    private fun showPdfOcr() {
        val active = document as? PdfDocument ?: return
        val book = readingBook ?: return
        if (active.timeline.pages == 0 || pdfOcr != null) return
        pdfOcr = PdfOcrSnapshot(state.i("r.page").coerceIn(1, active.timeline.pages), active.timeline.pages)
        pdfOcrJob = viewModelScope.launch {
            val page = pdfOcr?.currentPage ?: return@launch
            val preview = withContext(Dispatchers.IO) { active.thumbnail(page) }
            pdfOcr = pdfOcr?.copy(preview = preview?.asImageBitmap())
            refreshPdfOcrCoverage(book, active)
        }
    }

    private fun startPdfOcr(payload: String) {
        val active = document as? PdfDocument ?: return
        val book = readingBook ?: return
        val snapshot = pdfOcr ?: return
        val parts = payload.split(':')
        val first = parts.getOrNull(0)?.toIntOrNull() ?: return
        val last = parts.getOrNull(1)?.toIntOrNull() ?: return
        val mode = PdfOcrMode.entries.firstOrNull { it.name == parts.getOrNull(2) } ?: PdfOcrMode.AUTO
        val options = PdfOcrOptions(mode, parts.getOrNull(3)?.toIntOrNull() ?: 50, parts.getOrNull(4) == "true")
        if (!readerForeground || snapshot.run?.running == true || first !in 1..last || last > snapshot.pageCount) return
        pdfOcrJob?.cancel()
        var run = PdfOcrRun(last - first + 1)
        pdfOcr = snapshot.copy(run = run)
        pdfOcrJob = viewModelScope.launch {
            pdfTextReader.ocrBatch().use { batch ->
                for (page in first..last) {
                    if (pdfOcr?.run?.stopping == true) break
                    val result = try {
                        pdfTextReader.prepareOcrPage(book, active, page, batch, options)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        null
                    }
                    run = run.copy(
                        completed = run.completed + 1,
                        cached = run.cached + if (result == PdfOcrPage.Cached) 1 else 0,
                        recognized = run.recognized + if (result == PdfOcrPage.Recognized) 1 else 0,
                        empty = run.empty + if (result == PdfOcrPage.Empty) 1 else 0,
                        failures = run.failures + if (result == null) 1 else 0,
                        stopping = pdfOcr?.run?.stopping == true,
                    )
                    pdfOcr = pdfOcr?.copy(run = run)
                }
            }
            refreshPdfOcrCoverage(book, active)
            pdfOcr = pdfOcr?.copy(run = run.copy(running = false, stopping = false))
            if (document === active && state.s("r.pdf.layout") == "reflow") loadPdfReflow(forceReload = true)
        }
    }

    fun stopPdfOcr() {
        val snapshot = pdfOcr ?: return
        val run = snapshot.run?.takeIf { it.running } ?: return
        pdfOcr = snapshot.copy(run = run.copy(stopping = true))
    }

    private fun closePdfOcr() {
        pdfOcrJob?.cancel()
        pdfOcrJob = null
        pdfOcr = null
    }

    private suspend fun refreshPdfOcrCoverage(book: Book, active: PdfDocument) {
        val searchable = try {
            pdfTextReader.ocrCoverage(book, active)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        if (document === active) pdfOcr = pdfOcr?.copy(searchable = searchable, coverageFailed = searchable == null)
    }

    private fun pdfRegionCount(frame: PdfFrame?): Int = when (state.s("r.pdf.layout", "page")) {
        "columns" -> state.strings("r.pdf.columnRegions").size.takeIf { it > 0 } ?: 2
        "comic", "split" -> if (frame != null && PdfSpreadSplit.isSpreadPage(frame.pageWidth, frame.pageHeight)) 2 else 1
        "custom" -> state.strings("r.pdf.regions").size.coerceAtLeast(1)
        else -> 1
    }

    private fun moveColumn(direction: Int): Boolean {
        val (viewport, shown) = currentPdf() ?: return true
        val count = pdfRegionCount(shown)
        val column = state.i("r.pdf.column").coerceIn(0, count - 1)
        val pan = state.i("r.pdf.panY").coerceIn(0, shown.maxPanY)
        val nextPan = nextVerticalStep(pan, shown.maxPanY, viewport.height, direction)
        when {
            nextPan != null -> state = state.update("r.pdf.panY" to nextPan)
            direction > 0 && column + 1 < count -> state = state.update("r.pdf.column" to column + 1, "r.pdf.panY" to 0)
            direction < 0 && column > 0 -> state = state.update("r.pdf.column" to column - 1, "r.pdf.panY" to shown.maxPanY)
            else -> return false
        }
        return true
    }

    private fun applyPdfDrawRect(coordsRaw: String, regionMode: Boolean) {
        val values = coordsRaw.split(':').mapNotNull { it.toFloatOrNull() }
        if (values.size != 4) {
            state = state.update("r.pdf.cropSelect" to false, "r.pdf.regionSelect" to false, "msg" to "")
            return
        }
        val (l, t, r, b) = values.map { it.coerceIn(0f, 1f) }
        if (r - l < 0.05f || b - t < 0.05f) {
            state = state.update("r.pdf.cropSelect" to false, "r.pdf.regionSelect" to false, "msg" to "")
            return
        }
        val rectSpec = String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.3f", l, t, r, b)
        val before = state
        if (regionMode) {
            val updated = (state.strings("r.pdf.regions") + rectSpec).take(8)
            state = state.update(
                "r.pdf.layout" to "custom",
                "r.pdf.regions" to updated,
                "r.pdf.column" to 0,
                "r.pdf.regionSelect" to false,
                "msg" to "",
            )
        } else {
            val key = if (state.b("r.pdf.odd") && state.i("r.page") % 2 == 1) "r.pdf.cropRectOdd" else "r.pdf.cropRect"
            state = state.update(
                "r.pdf.layout" to "crop",
                "r.pdf.crop" to "manual",
                key to rectSpec,
                "r.pdf.cropSelect" to false,
                "msg" to "",
            )
        }
        readingBook?.takeIf { it.format == BookFormat.PDF }?.let { pdfAppearance.remember(it.id, before, state) }
    }

    private fun searchBook() {
        val book = document ?: return
        val catalogBook = readingBook ?: return
        val query = state.s("r.find").trim().take(240)
        if (!state.b("r.searchSupported")) return
        searchJob?.cancel()
        if (state.s("r.search.scope") == "marks") {
            searchReadingMarks(query)
            return
        }
        searchHits = emptyList()
        state = state.update(
            "r.search.status" to if (query.isEmpty()) "" else "busy",
            "r.search.query" to query, "r.search.results" to emptyList<ReaderResult>(), "r.tocPage" to 0,
        )
        if (query.isEmpty()) return
        searchJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    when (book) {
                        is PdfDocument -> {
                            val native = book.search(query)
                            val recognized = pdfTextReader.searchCached(catalogBook, book, query,
                                native, READER_SEARCH_LIMIT - native.size)
                            (native + recognized).sortedBy { it.page }
                        }
                        is EpubDocument -> book.search(query)
                        is PagedTextDocument -> book.search(query)
                        is DjvuDocument -> book.search(query)
                        is ComicDocument -> emptyList()
                        else -> emptyList()
                    }
                }
                val places = (book as? EpubDocument)?.let { epub ->
                    withContext(Dispatchers.Default) {
                        result.mapIndexedNotNull { index, hit -> epub.foundPosition(hit.locator)?.let { index.toString() to it } }.toMap()
                    }
                }.orEmpty()
                if (document !== book) return@launch
                searchHits = result
                state = state.update(
                    "r.search.status" to if (result.isEmpty()) "empty" else "ready",
                    "r.search.results" to result.mapIndexed { index, hit -> ReaderResult(index.toString(), hit.text, hit.page) },
                    "r.search.places" to places,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                state = state.update("r.search.status" to "error")
            }
        }
    }

    private fun searchReadingMarks(query: String) {
        val matchingMarks = annotations.filter { mark ->
            mark.target.text.contains(query, ignoreCase = true) || mark.note.contains(query, ignoreCase = true)
        }
        searchHits = matchingMarks.map(ReaderAnnotation::target)
        val notes = matchingMarks.mapIndexed { index, mark ->
            ReaderResult(index.toString(), listOf(mark.target.text, mark.note).filter(String::isNotBlank).joinToString(" · "), mark.target.page)
        }
        val matchingBookmarks = bookmarks.keys.mapNotNull { page ->
            val chapter = state.document.chapters.lastOrNull { it.page <= page }?.title.orEmpty()
            val name = getApplication<Application>().getString(R.string.tools_search_bookmark, page)
            val label = if (chapter.isEmpty()) name else "$name · $chapter"
            label.takeIf { it.contains(query, ignoreCase = true) }?.let { ReaderResult("bookmark:$page", it, page) }
        }
        val results = (notes + matchingBookmarks).sortedBy { it.page }
        state = state.update(
            "r.search.status" to if (results.isEmpty()) "empty" else "ready",
            "r.search.query" to query, "r.search.results" to results, "r.tocPage" to 0,
        )
    }

    /**
     * Turns to the words at [target]. Those a search has [found] stay marked until the page is left;
     * a highlight, a note's or a quote's words light up for a moment and are then as they were.
     */
    private fun openTarget(target: TextTarget, found: Boolean = false) {
        val epub = document as? EpubDocument
        val paged = document as? PagedTextDocument
        when {
            epub != null -> {
                val location = epub.restore(target.locator) ?: epub.locator(target.page) ?: return
                if (!jumpEpub(epub, location)) return
            }
            paged != null -> {
                val offset = decodePagedOffset(target.locator)?.first
                val resolvedPage = if (offset != null && !pagedVisualPages.isNullOrEmpty()) {
                    (pagedVisualPages!!.indexOfFirst { offset <= it.last }.takeIf { it >= 0 } ?: pagedVisualPages!!.lastIndex) + 1
                } else target.page.coerceIn(1, paged.timeline.pages)
                if (offset != null && pagedVisualPages.isNullOrEmpty()) pendingPagedCharOffset = offset
                navigate("jump:$resolvedPage")
            }
            else -> {
                navigate("jump:${target.page}")
                if (state.s("r.pdf.layout") == "columns" && target.boxes.isNotEmpty()) {
                    state = state.update("r.pdf.layout" to "crop", "r.pdf.column" to 0, "r.pdf.panX" to 0, "r.pdf.panY" to 0)
                }
                revealPdfTarget(target)
            }
        }
        textFocus = target.takeIf { found }
        if (!found) litPlace = LitPlace(target)
        state = state.update("r.menu" to false, "r.panel" to null)
    }

    private fun revealPdfTarget(target: TextTarget) {
        pendingPdfReveal = target.takeIf { it.boxes.isNotEmpty() }
        currentPdf(includePan = true)?.let { (viewport, frame) -> revealPdfAnchor(viewport, frame) }
    }

    private fun revealPdfAnchor(viewport: PdfViewport, frame: PdfFrame): Boolean {
        val bounds = pendingPdfReveal?.takeIf { it.page == viewport.page }?.boxes?.firstOrNull() ?: return false
        pendingPdfReveal = null
        val x = bounds.centerX() * frame.scale + frame.offsetX
        val y = bounds.centerY() * frame.scale + frame.offsetY
        fun pan(value: Float, extent: Int, current: Int, max: Int): Int {
            if (value in 0f..extent.toFloat()) return current
            return (current.coerceIn(0, max) + (value - extent / 2f).roundToInt()).coerceIn(0, max)
        }
        val panX = pan(x, viewport.width, viewport.panX, frame.maxPanX)
        val panY = pan(y, viewport.height, viewport.panY, frame.maxPanY)
        if (panX == viewport.panX && panY == viewport.panY) return false
        state = state.update("r.pdf.panX" to panX, "r.pdf.panY" to panY)
        return true
    }

    private fun handlePdfTap(payload: String) {
        val parts = payload.split(':')
        val x = parts.getOrNull(0)?.toFloatOrNull()
        val y = parts.getOrNull(1)?.toFloatOrNull()
        val zone = parts.getOrNull(2)?.toIntOrNull() ?: -1
        val shown = currentPdf(includePan = true)?.frame
        if (x != null && y != null && shown != null) {
            val pageX = (x - shown.offsetX) / shown.scale
            val pageY = (y - shown.offsetY) / shown.scale
            val page = state.i("r.page")
            val markSlop = 14f / shown.scale
            val mark = state.ink().indexOfLast {
                it.kind in penMarkTools && PdfInkMark(it, shown.pageWidth, shown.pageHeight).hit(pageX, pageY, markSlop)
            }
            if (mark >= 0) {
                extractInkMark(mark)
                return
            }
            val boxSlop = 12f / shown.scale
            val hit = annotations.lastOrNull { item ->
                item.target.page == page && item.target.boxes.any { box ->
                    box.left - boxSlop <= pageX && pageX <= box.right + boxSlop &&
                        box.top - boxSlop <= pageY && pageY <= box.bottom + boxSlop
                }
            }
            if (hit != null) {
                inspectMark(hit.id)
                return
            }
        }
        if (zone >= 0) dispatch("zone:$zone")
    }

    private fun startPdfSelection() {
        if (document !is PdfDocument) return
        state = state.update("r.pdf.select" to true, "r.menu" to false, "r.panel" to null,
            "msg" to getApplication<Application>().getString(R.string.tools_pdf_drag_select))
    }

    private fun selectPdf(coordinates: String) {
        val fixed = document as? FixedPageDocument ?: return
        val (viewport, shown) = currentPdf(includePan = true) ?: return
        val page = viewport.page
        val values = coordinates.split(':').mapNotNull { it.toFloatOrNull() }
        if (values.size !in listOf(2, 4)) return
        if (values.size == 2 && !state.b("r.pdf.select")) {
            val x = (values[0] - shown.offsetX) / shown.scale
            val y = (values[1] - shown.offsetY) / shown.scale
            val mark = state.ink().indexOfLast {
                it.kind in penMarkTools && PdfInkMark(it, shown.pageWidth, shown.pageHeight).hit(x, y, 14f / shown.scale)
            }
            if (mark >= 0) {
                extractInkMark(mark)
                return
            }
            val selection = annotations.lastOrNull { item ->
                item.target.page == page && item.target.boxes.any { it.contains(x, y) }
            }
            if (selection != null) {
                inspectMark(selection.id)
                return
            }
        }
        val pdf = fixed as? PdfDocument ?: return
        val book = readingBook ?: return
        fun point(x: Float, y: Float) = Point(
            ((x - shown.offsetX) / shown.scale).coerceIn(shown.region.left, shown.region.right).roundToInt(),
            ((y - shown.offsetY) / shown.scale).coerceIn(shown.region.top, shown.region.bottom).roundToInt(),
        )
        val from = point(values[0], values[1])
        val to = if (values.size == 4) point(values[2], values[3]) else from
        selectPdfRange(pdf, book, page, from, to)
    }

    /** Moves one end of the current selection to a point on the page view; the other end stays. */
    private fun movePdfSelectionHandle(payload: String) {
        val pdf = document as? PdfDocument ?: return
        val book = readingBook ?: return
        val (viewport, shown) = currentPdf(includePan = true) ?: return
        val (from, to) = pdfSelectionEnds ?: return
        val parts = payload.split(':')
        val x = parts.getOrNull(1)?.toFloatOrNull() ?: return
        val y = parts.getOrNull(2)?.toFloatOrNull() ?: return
        val moved = Point(
            ((x - shown.offsetX) / shown.scale).coerceIn(shown.region.left, shown.region.right).roundToInt(),
            ((y - shown.offsetY) / shown.scale).coerceIn(shown.region.top, shown.region.bottom).roundToInt(),
        )
        if (parts[0] == "start") selectPdfRange(pdf, book, viewport.page, moved, to, keepEnds = true)
        else selectPdfRange(pdf, book, viewport.page, from, moved, keepEnds = true)
    }

    private fun selectPdfRange(pdf: PdfDocument, book: Book, page: Int, from: Point, to: Point, keepEnds: Boolean = false) {
        pdfSelectionJob?.cancel()
        pdfSelectionJob = viewModelScope.launch {
            val selection = withContext(Dispatchers.IO) {
                val native = try {
                    val word = if (from == to) pdf.wordAt(page, from) else null
                    word ?: pdf.select(page, from, to)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
                native ?: pdfTextReader.cachedPage(book, pdf, page)?.selectText(page, from, to)
            } ?: recognizeAndSelect(pdf, book, page, from, to)
            if (document !== pdf || state.i("r.page") != page) return@launch
            if (selection != null) {
                beginSelection(selection)
                // A long press picks a whole word, so its handles start at the word's own ends.
                pdfSelectionEnds = if (from == to && !keepEnds) selection.ends() ?: (from to to) else from to to
            } else if (state.b("r.pdf.select")) report(getApplication<Application>().getString(R.string.tools_ocr_select_help))
        }
    }

    /**
     * A press on a page that has neither a text layer there nor recognised text yet, as a scanned
     * page has: the page is read on the device first, which takes a few seconds and is kept, and the
     * selection is made from what was read. Without it a long press on such a page did nothing at all.
     */
    private suspend fun recognizeAndSelect(pdf: PdfDocument, book: Book, page: Int, from: Point, to: Point): TextTarget? {
        val app = getApplication<Application>()
        report(app.getString(R.string.tools_ocr_reading_page))
        val text = try {
            pdfTextReader.read(book, pdf, page)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val selection = withContext(Dispatchers.Default) { text?.selectText(page, from, to) }
        report(if (selection == null && document === pdf) app.getString(R.string.tools_ocr_no_text_here) else null)
        return selection
    }

    private fun TextTarget.ends(): Pair<Point, Point>? {
        val first = boxes.firstOrNull() ?: return null
        val last = boxes.last()
        return Point(first.left.roundToInt() + 1, first.centerY().roundToInt()) to
            Point(last.right.roundToInt() - 1, last.centerY().roundToInt())
    }

    /**
     * A finger tap on a pen mark on an EPUB page, at [x], [y] in the page view: reads the words the
     * mark covers out of the page, and offers them as a PDF mark's words are offered, to quote in a
     * notebook or look up. A passage marked line by line is read as one piece. Returns whether the
     * tap was on a mark.
     */
    fun openEpubInkMark(x: Float, y: Float): Boolean {
        if (document !is EpubDocument) return false
        val navigator = epubNavigator ?: return false
        val projection = state.value("r.inkProjection") as? InkProjection ?: return false
        val ink = state.ink()
        val index = ink.indexOfLast {
            it.kind in penMarkTools &&
                PdfInkMark(it, projection.width, projection.height).hit(x - projection.left, y - projection.top, EPUB_MARK_SLOP_PX)
        }
        if (index < 0) return false
        val strokes = inkMarkGroups(ink).firstOrNull { index in it }?.map(ink::get) ?: listOf(ink[index])
        draftSelection = null
        textFocus = null
        state = state.update(
            "r.menu" to false, "r.panel" to null, "r.pen.on" to false,
            "r.tool.mode" to "inkMark", "r.tool.inkIndex" to index, "r.tool.inkKind" to ink[index].kind,
            // The words come from the page itself, so there is nothing to recognise.
            "r.tool.text" to "", "r.tool.inkLoading" to true, "r.tool.inkOcr" to true,
        )
        val page = state.i("r.page")
        pdfSelectionJob?.cancel()
        pdfSelectionJob = viewModelScope.launch {
            val lines = JSONArray(strokes.mapNotNull { epubMarkLine(it, projection.copy(left = 0f)) }.map { JSONArray(it.toList()) })
            val raw = try {
                navigator.evaluateJavascript(EPUB_MARK_TEXT_SCRIPT.replace("/*LINES*/", lines.toString()))
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            val text = raw?.let { runCatching { JSONArray("[$it]").optString(0) }.getOrNull() }.orEmpty()
                .replace(Regex("\\s+"), " ").trim().take(4_000)
            if (document !is EpubDocument || state.s("r.tool.mode") != "inkMark") return@launch
            if (text.isNotBlank()) draftSelection = TextTarget(page, text)
            state = state.update("r.tool.text" to text, "r.tool.inkLoading" to false)
        }
        return true
    }

    /**
     * One marked line of an EPUB page as the page view shows it: where the mark starts and ends
     * across, and the height to read it at. An underline sits below its words, so it is read a
     * little higher up.
     */
    private fun epubMarkLine(stroke: io.github.zaryob.fumiha.state.DemoStroke, projection: InkProjection): FloatArray? {
        val points = io.github.zaryob.fumiha.state.parseStrokePoints(stroke.pts)
            .filter { (px, py) -> px.isFinite() && py.isFinite() }
            .map { (px, py) ->
                projection.left + px / READER_INK_WIDTH * projection.width to
                    projection.top + py / READER_INK_HEIGHT * projection.height
            }
        if (points.isEmpty()) return null
        val ys = points.map { it.second }.sorted()
        val lift = if (stroke.kind == "underline") stroke.pageWidth / READER_INK_WIDTH * projection.width * 2f + 6f else 0f
        return floatArrayOf(points.minOf { it.first }, points.maxOf { it.first }, ys[ys.size / 2] - lift)
    }

    private var epubInkGo: Job? = null

    /**
     * Takes the book to the page the stroke [index] of [sheet] is on now. A stroke that knows its
     * text goes where that text is, whatever the type size it was written at; one that does not goes
     * to the screen it was written on, while the book is laid out as it was then, else to its position.
     */
    private fun openEpubInk(sheet: Int, index: Int) {
        val epub = document as? EpubDocument ?: return
        val book = state.i("r.book")
        val anchor = decodeEpubInkAnchor(inkAnchorFields(state.list(inkPath(book, sheet)).getOrNull(index))[INK_ANCHOR])
        val written = epub.locator(inkSheetPage(sheet)) ?: return
        val start = anchor?.takeIf { it.href != written.file }?.let { epub.fileStart(it.href) } ?: written
        dismissTool()
        // Written on another layout and with no text to go by, it has only its position left.
        val told = anchor != null || (epubInkScreen(sheet) != null && sheet / EPUB_INK_LAYOUT_STRIDE == epubLayout)
        val there = epub.current?.takeIf { told && it.file == start.file }
        if (there == null && !jumpEpub(epub, start)) return
        textFocus = null
        state = state.update("r.menu" to false, "r.panel" to null, "r.pen.on" to false)
        epubInkGo?.cancel()
        if (!told) return
        epubInkGo = viewModelScope.launch {
            for (ask in 0 until INK_GO_ASKS) {
                val here = epub.current?.takeIf { document === epub && it.file == start.file }
                val place = here?.let { epubInkPlace(sheet, anchor) }
                if (here != null && place != null) {
                    val target = here.atShare(place.first.toDouble() / place.second)
                    if (kotlin.math.abs((here.share ?: 0.0) - (target.share ?: 0.0)) > 1e-6) {
                        if (there != null) jumpEpub(epub, target) else goEpub(target)
                    }
                    return@launch
                }
                delay(INK_GO_AGAIN_MS)
                if (document !== epub) return@launch
            }
            // The page could not say: the position the stroke was written at is as near as it gets.
            if (there != null) jumpEpub(epub, start)
        }
    }

    /** The screen of the chapter in view the strokes of [sheet] stand on, and how many it has; null when it cannot say yet. */
    private suspend fun epubInkPlace(sheet: Int, anchor: io.github.zaryob.fumiha.state.EpubInkAnchor?): Pair<Int, Int>? {
        val navigator = epubNavigator ?: return null
        suspend fun ask(script: String) =
            withTimeoutOrNull(EPUB_SCREEN_WAIT_MS) { runCatching { navigator.evaluateJavascript(script) }.getOrNull() }
        val screens = ask(EPUB_SCREENS_SCRIPT)?.trim('"')?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val screen = if (anchor != null) {
            val said = parseEpubInkPlaces(epubScriptText(ask(epubInkPlacesScript(listOf(anchor)))))?.takeIf { it.ready } ?: return null
            // Text the chapter no longer has leaves the screen it was written on.
            said.places.firstOrNull()?.screen ?: epubInkScreen(sheet) ?: said.screen
        } else {
            epubInkScreen(sheet) ?: return null
        }
        return screen.coerceIn(0, screens - 1) to screens
    }

    private fun showInkMarks() {
        if (document !is FixedPageDocument) return
        state = state.update("r.menu" to false, "r.panel" to null, "r.pen.on" to false,
            "r.tool.mode" to "inkMarks", "r.tool.text" to "")
    }

    private fun extractInkMark(index: Int, forceOcr: Boolean = false, page: Int = state.i("r.page")) {
        val fixed = document as? FixedPageDocument ?: return
        val book = readingBook ?: return
        if (page !in 1..fixed.timeline.pages) return
        val pageInk = state.pageInk(page)
        val stroke = pageInk.getOrNull(index)?.takeIf { it.kind in penMarkTools } ?: return
        // A passage marked line by line is read back as one piece of text.
        val strokes = inkMarkGroups(pageInk).firstOrNull { index in it }?.map(pageInk::get) ?: listOf(stroke)
        if (page != state.i("r.page")) openInk(page.toString())
        val frame = currentPdf(includePan = true)?.frame?.takeIf { it.page == page }
        draftSelection = null
        textFocus = null
        state = state.update(
            "r.menu" to false, "r.panel" to null, "r.pen.on" to false,
            "r.tool.mode" to "inkMark", "r.tool.inkIndex" to index, "r.tool.inkKind" to stroke.kind,
            "r.tool.text" to "", "r.tool.inkLoading" to true, "r.tool.inkOcr" to (forceOcr || fixed !is PdfDocument),
        )
        pdfSelectionJob?.cancel()
        pdfSelectionJob = viewModelScope.launch {
            val words = try {
                inkMarkWords(fixed, book, page, strokes, forceOcr, frame?.let { it.pageWidth to it.pageHeight })
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            if (document !== fixed || state.i("r.page") != page || state.s("r.tool.mode") != "inkMark") return@launch
            val text = words.joinToString(" ") { it.text }.take(4_000)
            if (text.isNotBlank()) draftSelection = TextTarget(page, text, boxes = words.map { it.bounds.rect() })
            state = state.update("r.tool.text" to text, "r.tool.inkLoading" to false)
        }
    }

    private suspend fun inkMarkWords(
        fixed: FixedPageDocument,
        book: Book,
        page: Int,
        strokes: List<DemoStroke>,
        forceOcr: Boolean,
        shownSize: Pair<Float, Float>?,
    ): List<PdfTextWord> = withContext(Dispatchers.IO) {
        val embedded = if (fixed is PdfDocument && !forceOcr) {
            val dimensions = shownSize ?: fixed.renderForText(page, edge = 1)?.let { raster ->
                raster.bitmap.recycle()
                raster.width.toFloat() to raster.height.toFloat()
            }
            dimensions?.let { (width, height) ->
                fixed.wordsUnder(page, strokes.map { PdfInkMark(it, width, height) })
            }.orEmpty()
        } else emptyList()
        embedded.ifEmpty {
            val recognized = pdfTextReader.readInkOcr(book, fixed, page)
            recognized.wordsUnder(strokes.map { PdfInkMark(it, recognized.width.toFloat(), recognized.height.toFloat()) })
        }
    }

    /**
     * Reads the opening words of every pen mark in the book, so the notes list can show what was
     * marked instead of only the page. Results are kept by page and first stroke, and a mark whose
     * strokes have not changed is not read again.
     */
    private fun refreshInkMarkTexts() {
        val fixed = document as? FixedPageDocument ?: return
        val book = readingBook ?: return
        val bookId = state.i("r.book")
        inkMarkTextJob?.cancel()
        inkMarkTextJob = viewModelScope.launch {
            val prefix = "$bookId:"
            val pages = (state.value("r.ink") as? Map<*, *>).orEmpty().keys.mapNotNull { key ->
                key.toString().takeIf { it.startsWith(prefix) }?.substringAfter(':')?.toIntOrNull()
            }.sorted()
            for (page in pages) {
                val pageInk = state.pageInk(page)
                for (group in inkMarkGroups(pageInk)) {
                    val strokes = group.map(pageInk::get)
                    val key = "$page:${group.first()}"
                    val signature = strokes.joinToString("|") { it.pts }.hashCode()
                    if (inkMarkTextSignatures[key] == signature) continue
                    val text = try {
                        inkMarkWords(fixed, book, page, strokes, forceOcr = false, shownSize = null)
                            .joinToString(" ") { it.text }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        ""
                    }
                    if (document !== fixed) return@launch
                    inkMarkTextSignatures[key] = signature
                    val known = (state.value("r.inkMarkText") as? Map<*, *>).orEmpty()
                    state = state.update("r.inkMarkText" to known + (key to text.take(INK_MARK_PREVIEW_LENGTH)))
                }
            }
        }
    }

    private var inkMarkTextJob: Job? = null
    private val inkMarkTextSignatures = mutableMapOf<String, Int>()

    private fun beginSelection(target: TextTarget) {
        draftSelection = target
        textFocus = target
        state = state.update("r.tool.mode" to "selection", "r.tool.text" to target.text.take(2_000), "r.pdf.select" to false,
            "r.tool.ink" to null, "r.tool.meaning" to null, "msg" to "")
        lookUpFirstMeaning(target)
    }

    private var meaningLookup: Job? = null

    /**
     * What a dictionary on the device says first about the one word chosen, for the head of the menu
     * over it. More words, no dictionary and a word it does not have leave the menu as it is.
     */
    private fun lookUpFirstMeaning(selection: TextTarget) {
        meaningLookup?.cancel()
        val word = singleWord(selection.text) ?: return
        meaningLookup = viewModelScope.launch {
            // While the handles are dragged the choice changes with every letter: it is asked about once it rests.
            delay(MEANING_REST_MS)
            val run = pickedRun?.takeIf { it.first === selection }?.second
            val terms = (listOf(word) + japaneseTerms(run?.first ?: word, run?.second.orEmpty(), whole = true)).distinct()
            val preferred = preferences.getLong("dictionary.source", -1)
            val found = try {
                withContext(Dispatchers.IO) {
                    val sources = dictionary.sources().sortedByDescending { it.id == preferred }
                    terms.firstNotNullOfOrNull { term ->
                        sources.firstNotNullOfOrNull { source ->
                            dictionary.definition(term, source.id)?.let { firstMeaning(term, it) }?.takeIf(String::isNotEmpty)?.let { it to source.name }
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Dictionary lookup failed", error)
                null
            }
            if (found == null || draftSelection !== selection || state.s("r.tool.mode") != "selection") return@launch
            state = state.update("r.tool.meaning" to mapOf("text" to found.first, "source" to found.second))
        }
    }

    private fun dismissTool() {
        if (state.s("r.tool.mode") == "inkMark") pdfSelectionJob?.cancel()
        if (state.s("r.tool.mode") in listOf("voices", "name")) stopSampling()
        dictionaryLookup?.cancel()
        meaningLookup?.cancel()
        voiceLookup?.cancel()
        if (state.s("r.tool.mode") in listOf("selection", "selectionNote", "dictionary", "translate", "elsewhere", "name", "annotation", "annotationNote", "inkMark")) textFocus = null
        draftSelection = null
        pdfSelectionEnds = null
        selectionAnchor = null
        pendingRelink = null
        state = state.update("r.tool.mode" to null, "r.tool.ink" to null)
    }

    private fun chooseVoice(voice: String) {
        val natural = speaksNaturally()
        val last = speechVoice()
        preferences.edit {
            putString(SPEECH_VOICE, voice)
            listOf(voice, last).firstOrNull { it.startsWith(NEURAL_VOICE) }?.let { putString(NATURAL_VOICE, it) }
        }
        state = state.update(*voiceFields())
        if (narration?.isActive != true) {
            sampleVoice()
            return
        }
        if (speaksNaturally() != natural) {
            // From the device's voice to the natural one or back the reading starts over on this page.
            stopSpeech()
            startSpeech()
        } else if (!speechPaused.value) {
            // The sentence being spoken starts over in the new voice; a paused one does on resuming.
            restartSentence()
        }
    }

    /** What the screens show of the voice that reads and of the natural one's download. */
    private fun voiceFields(): Array<Pair<String, Any?>> {
        val app = getApplication<Application>()
        val fetch = VoiceDownload.now.value
        fun megabytes(bytes: Long) = (bytes / 1_000_000).toInt()
        val installed = neuralVoice.installed
        val chosen = speechVoice()
        val name = when {
            fetch.bytes != null -> app.getString(R.string.tools_voice_downloading_short, (fetch.bytes * 100 / neuralVoice.downloadBytes).toInt())
            speaksNaturally() -> naturalVoiceName(chosen.removePrefix(NEURAL_VOICE).ifEmpty { neuralVoices.first() }).let { (label, number) -> app.getString(label, number) }
            // The screens localize this one; a stored string would keep the old language.
            else -> DEVICE_VOICE
        }
        return arrayOf(
            "r.tool.voice" to when {
                chosen.isEmpty() || chosen.startsWith(NEURAL_VOICE) && !installed -> if (installed) NEURAL_VOICE + neuralVoices.first() else DEVICE_VOICE
                else -> chosen
            },
            "r.voice.name" to name,
            "r.voice.supported" to NeuralVoiceStore.supported,
            "r.voice.installed" to installed,
            "r.voice.megabytes" to megabytes(neuralVoice.downloadBytes),
            "r.voice.arrived" to megabytes(fetch.bytes ?: neuralVoice.arrivedBytes),
            "r.voice.fetching" to (fetch.bytes != null),
            "lib.voiceStatus" to fetch.bytes?.let { app.getString(R.string.tools_voice_footer, megabytes(it), megabytes(neuralVoice.downloadBytes)) }.orEmpty(),
            "r.voice.failed" to fetch.failed,
            "r.voice.kept" to megabytes(neuralVoice.keptBytes),
            "r.voice.upgrade" to (installed && !neuralVoice.current),
            "r.voice.metered" to (installed && !neuralVoice.current && !VoiceDownload.offline(app) && VoiceDownload.paidByTheMegabyte(app)),
            "r.voice.upgradeMb" to megabytes(neuralVoice.downloadBytes - neuralVoice.arrivedBytes),
            "r.voice.soft" to softVoice(),
            "r.voice.ratio" to (voicePace.cost?.ratio?.toDouble() ?: 0.0),
            "r.prep.offered" to speaksNaturally(),
        )
    }

    private var gathering: Job? = null

    /**
     * Makes the speech of the chapter in view in the voice now chosen, from this page to its end first and then
     * from its head to this page; asked again, it stops.
     */
    /**
     * Speech that goes on behind a dark screen is stopped from its notification, which Android 13
     * shows only once the reader has allowed it. The screen that is in front asks.
     */
    var onNotificationNeeded: (() -> Unit)? = null

    private fun prepareChapter() {
        if (gathering?.isActive == true || VoicePrepare.now.value?.running == true) {
            stopPreparing()
            return
        }
        val active = document ?: return
        if (!speaksNaturally()) return
        stopSpeech()
        stopSampling()
        val app = getApplication<Application>()
        val firstPage = state.i("r.page")
        // A book without contents is taken twenty pages at a time.
        val lastPage = state.document.chapters.firstOrNull { it.page > firstPage }?.let { it.page - 1 } ?: (firstPage + 19)
        val chapterPage = state.document.chapters.lastOrNull { it.page <= firstPage }?.page ?: firstPage
        state = state.update("r.prep.running" to true, "r.prep.percent" to 0, "r.prep.minutes" to 0)
        gathering = viewModelScope.launch {
            val locale = learnSpeechLocale(active, firstPage)
            val texts = ArrayList<String>()
            var letters = 0
            var left = 0
            suspend fun gather(sentences: Flow<Spoken>, lastPage: Int, until: String? = null) {
                var home: String? = null
                sentences.takeWhile { sentence ->
                    if (sentence.before) return@takeWhile true
                    val start = home ?: sentence.place.also { home = it }
                    sentence.text != until && letters < PREPARED_LETTERS &&
                        (if (active is EpubDocument) sentence.place == start else (sentence.place.toIntOrNull() ?: 0) <= lastPage)
                }.collect { sentence ->
                    if (sentence.before) return@collect
                    texts += sentence.text
                    letters += sentence.text.length
                }
            }
            try {
                gather(spokenSentences(active, locale, null, firstPage), lastPage)
                // Then the chapter before this page, so going back to it finds the voice ready too.
                val ahead = texts.toHashSet()
                val until = texts.firstOrNull()
                if (until != null && (active is EpubDocument || chapterPage < firstPage)) {
                    val behind = texts.size
                    gather(spokenSentences(active, locale, null, chapterPage, chapterTop = true), firstPage, until)
                    texts.subList(behind, texts.size).removeAll(ahead)
                }
                // What an earlier start made is not made again.
                left = withContext(Dispatchers.IO) { preparedSpeech(app).lettersLeft(texts, speechVoice(), locale, draft = voicePace.behind) }
            } catch (error: CancellationException) {
                state = state.update("r.prep.running" to false)
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not gather the chapter", error)
            }
            if (texts.isEmpty()) {
                state = state.update("r.prep.running" to false)
                report(app.getString(R.string.tools_no_readable_text))
                return@launch
            }
            val minutes = voicePace.minutes(left.toFloat()) ?: 0
            notice(if (minutes > 1) app.getString(R.string.prepare_started_time, minutes) else app.getString(R.string.prepare_started))
            onNotificationNeeded?.invoke()
            VoicePrepare.start(app, preferences, speechVoice(), locale,
                readingBook?.title.orEmpty(), texts)
        }
    }

    private fun stopPreparing() {
        gathering?.cancel()
        gathering = null
        VoicePrepare.stop()
    }

    private fun followPreparing() = viewModelScope.launch {
        var running = false
        VoicePrepare.now.collect { now ->
            state = state.update("r.prep.running" to (now?.running == true), "r.prep.percent" to (now?.percent ?: 0), "r.prep.minutes" to (now?.minutes ?: 0))
            if (running && now?.finished == true) notice(R.string.prepare_done)
            if (running && now?.failed == true) report(getApplication<Application>().getString(R.string.tools_speech_error))
            running = now?.running == true
        }
    }

    /** Says once that this device makes the voice slower than it speaks, and what helps. */
    private fun tellSlowVoice() {
        // With the screen off nobody reads it; it is said at the next sound heard with the screen on.
        if (slowVoiceTold || !voicePace.failing || screenIsOff(getApplication())) return
        slowVoiceTold = true
        // Slow for want of the faster networks: they are fetched, or asked for even if put off before.
        if ((leader ?: this).fetchFasterVoice()) return
        notice(R.string.prepare_advice)
    }

    private fun notice(text: Int) = notice(getApplication<Application>().getString(text))

    /** A message nobody asked for, which leaves the page by itself. */
    private fun notice(message: String) {
        report(message)
        viewModelScope.launch {
            delay(NOTICE_MS)
            if (state.s("msg") == message) report(null)
        }
    }

    /**
     * Where the faster voice cannot come by itself, as the connection is paid for by the
     * megabyte, asks once, saying what it is and what it costs (see [FasterVoiceDialog]). It is
     * asked again only when the old voice cannot keep up with a reading.
     */
    private fun offerFasterVoice() {
        if (!preferences.getBoolean(FASTER_VOICE_OFFERED, false)) fetchFasterVoice()
    }

    /** Fetches the faster voice where that costs nothing, and asks where it does; true when it asks. */
    private fun fetchFasterVoice(): Boolean {
        val app = getApplication<Application>()
        if (!neuralVoice.installed || neuralVoice.current || VoiceDownload.offline(app) || VoiceDownload.now.value.bytes != null) return false
        if (!VoiceDownload.paidByTheMegabyte(app)) {
            VoiceDownload.upgrade(neuralVoice, app)
            return false
        }
        preferences.edit { putBoolean(FASTER_VOICE_OFFERED, true) }
        state = state.update("r.voice.offer" to ((neuralVoice.downloadBytes - neuralVoice.arrivedBytes) / 1_000_000).toInt())
        return true
    }

    private fun followVoiceDownload() = viewModelScope.launch {
        var fetching = false
        VoiceDownload.now.collect { fetch ->
            state = state.update(*voiceFields())
            if (fetch.finished && fetching && fetch.faster) {
                report(getApplication<Application>().getString(R.string.tools_voice_faster_ready))
            } else if (fetch.finished && fetching) {
                report(getApplication<Application>().getString(R.string.tools_voice_ready))
                // A book being read in the device's voice goes on in the one that has just arrived.
                if (narration?.isActive == true && speechEngine !is NeuralSpeech && !speechPaused.value) {
                    stopSpeech()
                    startSpeech()
                }
            }
            fetching = fetch.bytes != null
        }
    }

    /** The open book's language as its text showed it, once it was asked. */
    private var textLocale: Pair<ReadingDocument, Locale>? = null

    private fun speechLocale(): Locale = textLocale?.takeIf { it.first === document }?.second
        ?: currentBookMetadataLanguage()?.let(Locale::forLanguageTag) ?: getApplication<Application>().resources.configuration.locales[0]

    /** Reads a little of the book from [firstPage] on to learn its language, and remembers it. */
    private suspend fun learnSpeechLocale(active: ReadingDocument, firstPage: Int): Locale {
        textLocale?.takeIf { it.first === active }?.let { return it.second }
        val sample = StringBuilder()
        try {
            when (active) {
                is PdfDocument -> readingBook?.let { book ->
                    for (page in firstPage..minOf(firstPage + 3, active.timeline.pages)) {
                        if (sample.length >= LANGUAGE_SAMPLE) break
                        sample.append(pdfTextReader.read(book, active, page).text).append(' ')
                    }
                }
                is DjvuDocument -> for (page in firstPage..minOf(firstPage + 3, active.timeline.pages)) {
                    if (sample.length >= LANGUAGE_SAMPLE) break
                    sample.append(withContext(Dispatchers.IO) { active.pageText(page) }).append(' ')
                }
                is PagedTextDocument -> {
                    val start = (active.canonicalPages.getOrNull(firstPage - 1)?.first ?: 0).coerceIn(0, active.fullText.length)
                    sample.append(active.fullText, start, minOf(start + LANGUAGE_SAMPLE, active.fullText.length))
                }
                is EpubDocument -> active.speechIterator(active.current)?.let { iterator ->
                    var elements = 0
                    while (sample.length < LANGUAGE_SAMPLE && elements++ < 40) {
                        val element = withContext(Dispatchers.IO) { iterator.nextSpoken() } ?: break
                        element.text?.let { sample.append(it).append(' ') }
                    }
                }
                else -> Unit
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.w("Fumiha", "Could not tell the book's language", error)
        }
        val found = spokenLanguage(sample.toString(), currentBookMetadataLanguage(), getApplication<Application>().resources.configuration.locales[0])
        // Too little to judge by, as on a title page, is asked again at the next reading.
        if (sample.length >= LANGUAGE_SAMPLE / 4) textLocale = active to found
        return found
    }

    /** Opens the card on which a name is given its sound. */
    private fun showSpokenName(selected: String) {
        val name = SpokenNames.named(selected)
        if (name.isEmpty()) return
        nameFromVoices = state.s("r.tool.mode") == "voices"
        val names = SpokenNames.current
        dismissTool()
        state = state.update(
            "r.tool.mode" to "name", "r.tool.name" to name,
            "r.tool.reading" to (names.reading(name, speechLocale().toLanguageTag()) ?: name),
            "r.tool.nameOwn" to names.own.keys.any { it.equals(name, ignoreCase = true) },
        )
    }

    private var nameFromVoices = false

    /** Keeps how [name] is said; an empty [reading] gives it back to the voice. */
    private fun saveSpokenName(name: String, reading: String) {
        if (name.isEmpty()) return
        val own = SpokenNames.current.own.filterKeys { !it.equals(name, ignoreCase = true) } + (if (reading.isEmpty()) emptyMap() else mapOf(name to reading))
        SpokenNames.current = SpokenNames(own)
        preferences.edit { putString(SPOKEN_NAMES, JSONObject(own).toString()) }
        dismissTool()
        state = state.update("r.voice.names" to own.toList())
        if (nameFromVoices) showVoices()
        if (narration?.isActive == true && !speechPaused.value) restartSentence()
    }

    private fun loadSpokenNames() {
        val own = runCatching { JSONObject(preferences.getString(SPOKEN_NAMES, null) ?: "{}") }.getOrElse { JSONObject() }
        SpokenNames.current = SpokenNames(own.keys().asSequence().associateWith(own::getString))
        // The settings say how many there are before the voices' page has been opened.
        state = state.update("r.voice.names" to SpokenNames.current.own.toList())
    }

    private fun sampleVoice(text: String? = null, spokenIn: Locale? = null) {
        val app = getApplication<Application>()
        // The book waits while the sample sounds, and lends it its voice: the natural one is too large to open twice.
        val reading = speechEngine?.takeIf { narration?.isActive == true }
        setSpeechPaused(true)
        stopPreparing()
        val before = sample
        sample = viewModelScope.launch {
            before?.cancelAndJoin()
            val natural = speaksNaturally()
            // A voice of the device is tried in its own language: asked for another it would give way to that one's.
            val locale = spokenIn ?: (state.value("r.tool.voices") as? List<*>)?.filterIsInstance<OfflineVoice>()
                ?.firstOrNull { it.id == speechVoice() }?.locale ?: app.resources.configuration.locales[0]
            try {
                // Opening the natural voice takes a while, so it stays open while voices are tried.
                val kept = reading ?: sampler?.takeIf { (it is NeuralSpeech) == natural }
                kept?.interrupt()
                if (kept == null) {
                    sampler?.close()
                    sampler = null
                    state = state.update("r.voice.sampling" to true)
                }
                val engine = kept ?: (if (natural) NeuralSpeech(neuralVoice, voicePace, preparedSpeech(app), ::softVoice) else deviceSpeech()).also { sampler = it }
                val ready = when {
                    reading != null -> true
                    kept == null -> engine.prepare(locale, speechVoice())
                    else -> engine.selectVoice(locale, speechVoice())
                }
                if (!ready) {
                    report(app.getString(if (neuralVoice.installed) R.string.tools_voice_stands_in else R.string.tools_voice_unavailable, locale.displayLanguage))
                    return@launch
                }
                state = state.update("r.voice.sampling" to true)
                engine.enqueue(text ?: app.getString(R.string.tools_voice_sample), state.n("r.speed", 1.0).toFloat().coerceIn(.5f, 3f)) {
                    state = state.update("r.voice.sampling" to false)
                }.await()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not speak a sample", error)
                sampler?.close()
                sampler = null
                report(app.getString(R.string.tools_speech_error))
            } finally {
                state = state.update("r.voice.sampling" to false).update(*voiceFields())
            }
        }
    }

    private fun stopSampling() {
        sample?.cancel()
        sample = null
        sampler?.close()
        sampler = null
    }

    private fun showVoices() {
        voiceLookup?.cancel()
        val languages = listOfNotNull(
            speechLocale().language,
            getApplication<Application>().resources.configuration.locales[0].language,
        )
        state = state.update("r.tool.mode" to "voices", "r.tool.voices" to null, "r.voice.languages" to languages,
            "r.voice.removing" to false, "r.voice.names" to SpokenNames.current.own.toList()).update(*voiceFields())
        voiceLookup = viewModelScope.launch {
            val engines = withContext(Dispatchers.IO) { deviceEngines(getApplication()) }
            state = state.update("r.voice.engines" to engines,
                "r.voice.engine" to (engines.firstOrNull { it.id == speechEngineId() } ?: engines.firstOrNull())?.id)
            val made = withContext(Dispatchers.IO) { preparedSpeech(getApplication()).bytes }
            state = state.update("r.prep.megabytes" to ((made + 999_999) / 1_000_000).toInt())
            val voices = try {
                deviceSpeech().use { it.voices() }
            } catch (_: TimeoutCancellationException) {
                emptyList()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            if (state.s("r.tool.mode") == "voices") state = state.update("r.tool.voices" to voices)
        }
    }

    /** Shows Fumiha's own licence, or with [kind] "thirdParty" the bundled libraries' notices. */
    private fun showLicenses(kind: String) {
        voiceLookup?.cancel()
        val file = if (kind == "fumiha") "licenses/fumiha.txt" else "licenses/third_party.txt"
        val text = runCatching {
            getApplication<Application>().assets.open(file).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
        state = state.update("r.tool.mode" to "licenses", "r.tool.licenseKind" to kind, "r.tool.text" to text)
    }

    private fun speechVoice() = preferences.getString(SPEECH_VOICE, "").orEmpty()

    /** The device's own speech, from the engine the reader picked here or else the one Android uses. */
    private fun deviceSpeech() = OfflineSpeech(getApplication(), speechEngineId())

    private fun softVoice() = preferences.getBoolean(SOFT_VOICE, false)

    private fun speechEngineId() = preferences.getString(SPEECH_ENGINE, null)

    /** Shows another engine's voices. The natural voice goes on if it was the one reading. */
    private fun chooseEngine(id: String) {
        if (id == speechEngineId()) return
        val natural = speaksNaturally()
        preferences.edit {
            putString(SPEECH_ENGINE, id)
            // The voice of one engine is unknown to another.
            if (!natural) putString(SPEECH_VOICE, DEVICE_VOICE)
        }
        toldNoVoice = null
        stopSampling()
        if (!natural && narration?.isActive == true) {
            stopSpeech()
            startSpeech()
        }
        showVoices()
    }

    /** The voice asked of [engine]: the chosen one, or when the natural one stands in, the one last chosen of those. */
    private fun voiceFor(engine: SpeechEngine) = speechVoice().let { chosen ->
        if (engine !is NeuralSpeech || chosen.startsWith(NEURAL_VOICE)) chosen else preferences.getString(NATURAL_VOICE, "").orEmpty()
    }

    /** The language the reader was last told the device has no voice for. */
    private var toldNoVoice: String? = null

    /**
     * What reads a book in [locale]. With one of the device's voices chosen the natural one still
     * reads where the device has none for the language; the reader is told so once.
     */
    private suspend fun openSpeech(locale: Locale, onWaiting: (Boolean) -> Unit): SpeechEngine {
        val app = getApplication<Application>()
        fun natural() = NeuralSpeech(neuralVoice, voicePace, preparedSpeech(app), ::softVoice,
            hot = { deviceIsHot(app, android.os.PowerManager.THERMAL_STATUS_MODERATE) }, onWaiting = onWaiting)
        if (speaksNaturally()) return natural()
        val device = deviceSpeech()
        if (!neuralVoice.installed) return device
        var kept = false
        try {
            kept = try {
                // A voice picked by name from an engine picked by name is taken at its word: some read
                // every language and still call themselves English.
                device.speaks(locale) || speechEngineId() != null && speechVoice().let { it.isNotEmpty() && it != DEVICE_VOICE }
            } catch (_: TimeoutCancellationException) {
                false
            }
        } finally {
            if (!kept) device.close()
        }
        if (kept) return device
        if (toldNoVoice != locale.language) {
            toldNoVoice = locale.language
            notice(app.getString(R.string.tools_voice_stands_in, locale.displayLanguage))
        }
        return natural()
    }

    private fun toggleSpeechPause() = setSpeechPaused(!speechPaused.value)

    /** Moves the reading [by] sentences, back when negative. A paused reading goes on from there. */
    private fun skipSpeech(by: Int) {
        if (narration?.isActive != true) return
        speechSkip += by
        restartSentence()
        setSpeechPaused(false)
    }

    /** What sounds goes on at the new speed, or the sentence starts over once the reader has settled on one. */
    private fun setSpeechSpeed(speed: Double) {
        val rounded = ((speed * 10).roundToInt() / 10.0).coerceIn(0.5, 3.0)
        if (rounded == state.n("r.speed", 1.0)) return
        state = state.update("r.speed" to rounded)
        preferences.edit { putFloat("r.speed", rounded.toFloat()) }
        speedSettle?.cancel()
        speedSettle = viewModelScope.launch {
            // The natural voice reads on at the new speed; one of the device's starts its sentence over.
            if (speechEngine?.changeSpeed(rounded.toFloat()) == true) return@launch
            delay(SPEED_SETTLE_MS)
            if (narration?.isActive == true && !speechPaused.value) restartSentence()
        }
    }

    private fun restartSentence() {
        speechInterrupts++
        speechEngine?.interrupt()
    }

    private fun setSpeechPaused(paused: Boolean) {
        if (narration?.isActive != true) return
        // A reading paused while the person turned elsewhere goes on from the page in view, not
        // from the sentence the old run had reached, which would pull the book back to it.
        if (!paused && speechResumeAtView) {
            state = state.update("r.ttsPaused" to false)
            ReadAloud.paused(false)
            followPageInSpeech()
            return
        }
        if (speechPaused.value == paused) return
        speechPaused.value = paused
        if (paused) restartSentence()
        ReadAloud.paused(paused)
        state = state.update("r.ttsPaused" to paused)
    }

    private fun saveMark(note: String, style: String) {
        val book = readingBook ?: return
        val selected = draftSelection ?: return
        val colorIdx = if (io.github.zaryob.fumiha.data.markHasColour(style) && (state.color || io.github.zaryob.fumiha.core.ui.highlightsInGrey)) state.i("r.hlc") else -1
        val mark = ReaderAnnotation(
            UUID.randomUUID().toString(),
            selected.copy(text = selected.text.take(4_000)),
            note.trim().take(4_000),
            io.github.zaryob.fumiha.data.markSaysUnderline(style),
            colorIdx,
            style,
            noteCardInk(state.list("r.tool.ink")),
            createdAt = System.currentTimeMillis(),
        )
        // Kept first: what is drawn on the page is only its look.
        write { repository.saveReaderAttachment(book, "annotation", mark.id, mark.encode()) }
        madeMark = if (pageMoves) MadeMark(mark.id) else null
        updateAnnotations(annotations + mark)
        dismissTool()
    }

    /**
     * Keeps what was written in the open note as its Done does, and leaves the note open. With [tell]
     * the page says so once the note is put away.
     */
    fun keepOpenNote(tell: Boolean = false) {
        val note = state.unkeptNote() ?: return
        val before = annotations.mapTo(HashSet()) { it.id }
        if (note.mark == null) saveMark(note.text, "highlight") else editMark(note.text)
        val kept = note.mark ?: annotations.firstOrNull { it.id !in before }?.id ?: return
        if (annotations.none { it.id == kept }) return
        val quoteToo = state.b(QUOTE_TOO)
        inspectMark(kept)
        state = state.reduce("noteTool").update(QUOTE_TOO to quoteToo)
        if (tell) state = state.update(NOTE_KEPT to kept)
    }

    /** Puts away what is being written over the page, as its own save does, before the page goes. */
    private fun keepOpenDrafts() {
        if (readingBook == null) return
        state.draftsPutAway().forEach(::dispatchAction)
        forgetStoredDrafts()
    }

    /** The app is left and may be ended while it is away: what is being written is put by for the book it is in. */
    fun storeDrafts() {
        beside?.storeDrafts()
        val book = readingBook?.takeIf { document != null } ?: return
        val drafts = state.storedDrafts() ?: return
        preferences.edit { putString(OPEN_DRAFTS + book.id, drafts) }
        storedDraftsBook = book.id
    }

    private var leftAppAt: Long? = null

    /** The app is left with its books open. */
    fun leftApp() {
        leftAppAt = System.currentTimeMillis()
    }

    /** The app is back: after a long time the open book says where reading stopped. */
    fun backInApp() {
        val left = leftAppAt ?: return
        leftAppAt = null
        if (document != null && narration?.isActive != true) state = state.backInApp(left, System.currentTimeMillis())
    }

    /** The app is back with everything still open: what was put by is not needed. */
    fun forgetStoredDrafts() {
        beside?.forgetStoredDrafts()
        val id = storedDraftsBook ?: return
        storedDraftsBook = null
        preferences.edit { remove(OPEN_DRAFTS + id) }
    }

    /** Opens again what was being written in [book] when the app was ended. */
    private fun restoreDrafts(book: Book) {
        val drafts = preferences.getString(OPEN_DRAFTS + book.id, null) ?: return
        val opened = state.withStoredDrafts(drafts)
        if (opened === state) return
        state = opened
        preferences.edit { remove(OPEN_DRAFTS + book.id) }
        if (state.liveNoteOpen()) refreshStudyNotebooks(state.s("notes.active"))
    }

    private fun findSelection() {
        val query = draftSelection?.text?.trim()?.take(120).orEmpty()
        dismissTool()
        if (query.isNotEmpty() && state.b("r.searchSupported")) {
            state = state.update("r.menu" to true, "r.panel" to "toc", "r.toc" to "find", "r.find" to query)
            searchBook()
        }
    }

    private fun deleteMark(id: String) {
        val book = readingBook ?: return
        if (state.s("r.tool.mode") in listOf("annotation", "annotationNote") && state.s("r.tool.id") == id) dismissTool()
        rememberRemoved(marks = annotations.filter { it.id == id })
        updateAnnotations(annotations.filterNot { it.id == id })
        write { repository.saveReaderAttachment(book, "annotation", id, null) }
    }

    /** Quotes on their way out of the notebooks, by notebook, as each was taken. */
    private class RemovedQuotes(var taken: List<Pair<String, List<TakenQuote>>> = emptyList()) {
        val size get() = taken.sumOf { it.second.size }
    }

    private var removedQuotes: RemovedQuotes? = null

    private fun rememberRemoved(
        marks: List<ReaderAnnotation> = emptyList(), bookmarks: Map<Int, String> = emptyMap(), quotes: RemovedQuotes? = null, quoteCount: Int = 0,
    ) {
        if (marks.isEmpty() && bookmarks.isEmpty() && quoteCount == 0) return
        removedMarks = marks
        removedBookmarks = bookmarks
        removedQuotes = quotes
        state = state.update("r.removed" to mapOf("marks" to marks.size, "bookmarks" to bookmarks.size, "quotes" to quoteCount))
    }

    /** Takes [quotes] off their notebooks' pages, and off nothing else, each kept in [removed] until the offer to put them back has gone. */
    private fun takeQuotes(book: Book, quotes: List<ChosenQuote>, removed: RemovedQuotes) {
        val pages = (leader ?: this).scrapbook
        write {
            try {
                for ((notebook, items) in quotes.groupBy({ it.notebook }, { it.item })) {
                    pages.takeQuotes(notebook, items.toSet()) { if (it.isNotEmpty()) removed.taken += notebook to it }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    if (removedQuotes === removed && removed.size != quotes.size) {
                        if (removed.size == 0 && removedMarks.isEmpty()) forgetRemoved()
                        else state = state.update("r.removed.quotes" to removed.size)
                    }
                    if (readingBook?.id == book.id) refreshBookScrapQuotes()
                }
            }
        }
    }

    private fun putQuotesBack(book: Book, removed: RemovedQuotes) {
        val pages = (leader ?: this).scrapbook
        write {
            try {
                while (removed.taken.isNotEmpty()) {
                    val (notebook, taken) = removed.taken.first()
                    pages.putQuotesBack(notebook, taken)
                    removed.taken = removed.taken.drop(1)
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    if (readingBook?.id == book.id) {
                        // What could not be put back can still be asked for.
                        if (removed.size > 0 && state.value("r.removed") == null) rememberRemoved(quotes = removed, quoteCount = removed.size)
                        refreshBookScrapQuotes()
                    }
                }
            }
        }
    }

    private fun forgetRemoved() {
        removedMarks = emptyList()
        removedBookmarks = emptyMap()
        removedQuotes = null
        if (state.value("r.removed") != null) state = state.update("r.removed" to null)
    }

    /** Puts back the marks or the bookmark deleted last, as they were. */
    private fun restoreRemoved() {
        val book = readingBook ?: return forgetRemoved()
        val marks = removedMarks.filter { removed -> annotations.none { it.id == removed.id } }
        val pages = removedBookmarks.filterKeys { it !in bookmarks }
        val quotes = removedQuotes
        forgetRemoved()
        if (quotes != null) putQuotesBack(book, quotes)
        if (marks.isNotEmpty()) {
            updateAnnotations(annotations + marks)
            write { for (mark in marks) repository.saveReaderAttachment(book, "annotation", mark.id, mark.encode()) }
        }
        if (pages.isNotEmpty()) {
            bookmarks.putAll(pages)
            write { for ((page, location) in pages) repository.saveReaderAttachment(book, "bookmark", page.toString(), location) }
            state = state.update(*bookmarksKept(), *epubBookmarksShown())
        }
    }

    private fun deleteMarkBatch(withQuotes: Boolean) {
        val book = readingBook ?: return
        val ids = state.visibleSelectedNoteIds()
        val quotes = if (withQuotes) state.visibleSelectedQuotes() else emptyList()
        if (ids.isEmpty() && quotes.isEmpty()) return
        if (state.s("r.tool.mode") in listOf("annotation", "annotationNote") && state.s("r.tool.id") in ids) dismissTool()
        val removed = if (quotes.isEmpty()) null else RemovedQuotes()
        rememberRemoved(marks = annotations.filter { it.id in ids }, quotes = removed, quoteCount = quotes.size)
        updateAnnotations(annotations.filterNot { it.id in ids })
        state = state.withoutQuotes(quotes).update("r.notes.select" to false, "r.notes.selected" to emptyList<String>(), "r.notes.confirmDelete" to false)
        write {
            for (id in ids) repository.saveReaderAttachment(book, "annotation", id, null)
        }
        if (removed != null) takeQuotes(book, quotes, removed)
    }

    private fun restyleMark(style: String) {
        val book = readingBook ?: return
        val id = state.s("r.tool.id")
        val before = annotations.firstOrNull { it.id == id } ?: return
        val colorIdx = if (io.github.zaryob.fumiha.data.markHasColour(style) && (state.color || io.github.zaryob.fumiha.core.ui.highlightsInGrey)) state.i("r.hlc") else -1
        val mark = before.copy(underline = io.github.zaryob.fumiha.data.markSaysUnderline(style), colorIndex = colorIdx, style = style)
        updateAnnotations(annotations.map { if (it.id == id) mark else it })
        dismissTool()
        if (mark != before) write { repository.saveReaderAttachment(book, "annotation", mark.id, mark.encode()) }
    }

    private fun inspectMark(id: String) {
        val mark = annotations.firstOrNull { it.id == id } ?: return
        draftSelection = mark.target
        textFocus = mark.target
        state = state.update("r.tool.mode" to "annotation", "r.tool.id" to id,
            "r.tool.text" to mark.target.text, "r.tool.note" to mark.note, "r.tool.ink" to mark.ink,
            "r.tool.color" to (if (io.github.zaryob.fumiha.data.markHasColour(mark.style)) mark.colorIndex else -1),
            "r.tool.style" to mark.style,
            "r.tool.undo" to emptyList<Any>())
        // A mark that has a note shows it first, as it was written; its Edit opens the field and pad.
        if (mark.note.isNotBlank() || mark.ink.isNotEmpty()) {
            state = state.update("r.tool.mode" to "annotationNote", "r.tool.draft" to mark.note,
                "r.tool.inkBefore" to mark.ink, NOTE_READ to true, QUOTE_TOO to false, QUOTE_INTO_ASKED to false)
        }
    }

    private fun editMark(note: String) {
        val book = readingBook ?: return
        val id = state.s("r.tool.id")
        val before = annotations.firstOrNull { it.id == id } ?: return
        val mark = before.copy(note = note.trim().take(4_000), ink = noteCardInk(state.list("r.tool.ink")))
        updateAnnotations(annotations.map { if (it.id == id) mark else it })
        dismissTool()
        if (mark != before) write { repository.saveReaderAttachment(book, "annotation", mark.id, mark.encode()) }
    }

    private fun updateAnnotations(items: List<ReaderAnnotation>) {
        annotations = items
        val chapters = state.document.chapters
        state = state.update("r.annotations" to items.map {
            // A text-flow book is laid out again when the type changes; the page follows the words.
            val page = currentNotePage(it.target)
            ReaderResult(
                id = it.id,
                text = it.target.text,
                page = page,
                style = it.style,
                colorIndex = it.colorIndex,
                chapter = chapterForPage(page, chapters).orEmpty(),
                createdAt = it.createdAt,
                note = it.note,
                quote = it.target.text,
                // The hand's own lines stand in the list as a small picture, not as a sign of a note.
                ink = it.ink,
            )
        })
    }

    /** The page a note is on now, for a book whose pages move with the type. */
    private fun currentNotePage(target: TextTarget): Int {
        (document as? EpubDocument)?.let { return it.foreignPosition(target.locator) ?: target.page }
        if (document !is PagedTextDocument) return target.page
        return notePage(target, pagedVisualPages)
    }

    private fun notePage(target: TextTarget, pages: List<IntRange>?): Int =
        pagedNotePage(target.page, target.locator, pages)

    /**
     * The notes with the page each is on now, for the export of a text-flow book. Only the copy
     * being written is changed; what is stored keeps the page it was written at.
     */
    private fun ReaderNotes.withCurrentNotePages(pages: List<IntRange>?): ReaderNotes {
        if (pages.isNullOrEmpty()) return this
        return copy(annotations = annotations.mapValues { (id, raw) ->
            val mark = ReaderAnnotation.decode(id, raw) ?: return@mapValues raw
            val page = notePage(mark.target, pages)
            if (page == mark.target.page) raw else mark.copy(target = mark.target.copy(page = page)).encode()
        })
    }

    private fun currentBookMetadataLanguage(): String? =
        (document as? EpubDocument)?.bookLanguage

    private fun resolveSourceLangForText(text: String): String {
        val currentSrc = state.s("r.translate.src", "en").ifBlank { "en" }
        if (state.value("r.translate.srcAuto") == false) return currentSrc
        val (detected, unsupported) = detectTranslationSourceLanguage(text, currentBookMetadataLanguage())
        if (unsupported != null) {
            val locale = getApplication<Application>().resources.configuration.locales[0]
            val name = java.util.Locale.forLanguageTag(unsupported).getDisplayLanguage(locale)
            state = state.update("r.translate.unsupportedLang" to name.ifBlank { unsupported })
            return currentSrc
        }
        if (detected != null) {
            if (detected != currentSrc || state.s("r.translate.unsupportedLang").isNotEmpty()) {
                state = state.update("r.translate.src" to detected, "r.translate.unsupportedLang" to "")
            }
            return detected
        }
        return currentSrc
    }

    /** Puts into the state how the pack of every language is. */
    private fun lookForPacks() {
        viewModelScope.launch {
            val here = offlineTranslator.packsHere()
            state = state.update("r.translate.packs" to packStates(here, offlineTranslator.packs.coming()))
        }
    }

    private fun packChanged(fetch: LanguagePacks.Fetch) {
        val coming = offlineTranslator.packs.coming()
        state = state.update("r.translate.coming" to coming.keys.joinToString(" + "),
            "r.translate.comingWifi" to (coming.isNotEmpty() && coming.values.all { it == PACK_WIFI }))
        // Whoever waits for the translation sees it come; anyone else is told that it can be opened now.
        if (fetch.state.value == PackFetch.HERE && !state.translationAwaits(fetch.codes)) {
            state = state.update("r.translate.arrived" to fetch.codes.joinToString(" + "),
                "r.translate.arrivedPair" to "${fetch.pair.first}:${fetch.pair.second}")
        }
        lookForPacks()
    }

    /** Shows the translation a pack has come for: the words that waited, or the page beside the book. */
    private fun openAwaitedTranslation() {
        val pair = state.s("r.translate.arrivedPair")
        state = state.update("r.translate.arrived" to "", "r.translate.arrivedPair" to "")
        if (':' in pair) state = state.update("r.translate.src" to pair.substringBefore(':'), "r.translate.dst" to pair.substringAfter(':'))
        val words = textAwaitingPack
        if (words == null) {
            if (state.s("r.split") != "translate") dispatch("split:translate")
            return
        }
        draftSelection = null
        state = state.update("r.tool.text" to words)
        translateSelection()
    }

    private fun translateSelection(allowDownload: Boolean = false, wifiOnly: Boolean = true) {
        val text = draftSelection?.text?.trim()?.take(4_000)
            ?: state.s("r.tool.text").trim().take(4_000)
        if (text.isBlank()) return
        val src = resolveSourceLangForText(text)
        val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
        selectionTranslationJob?.cancel()
        if (allowDownload) textAwaitingPack = text
        state = state.update(
            "r.tool.mode" to "translate",
            "r.tool.text" to text,
            "r.translate.selStatus" to "translating",
            "r.translate.selResult" to "",
            "r.translate.selError" to "",
            "r.translate.selMissing" to "",
            "r.translate.arrived" to "",
        )
        selectionTranslationJob = viewModelScope.launch {
            val elsewhere = withContext(Dispatchers.IO) { textApps(getApplication()).isNotEmpty() }
            state = state.update("r.tool.elsewhere" to elsewhere)
            val outcome = offlineTranslator.translate(text, src, dst, allowDownload = allowDownload, wifiOnly = wifiOnly) { status ->
                if (state.s("r.tool.mode") == "translate") {
                    state = state.update("r.translate.selStatus" to status)
                }
            }
            if (state.s("r.tool.mode") != "translate") return@launch
            when (outcome) {
                is TranslationOutcome.Success -> state = state.update(
                    "r.translate.selStatus" to if (outcome.translated.isBlank()) "empty" else "",
                    "r.translate.selResult" to outcome.translated,
                    "r.translate.selError" to "",
                )
                is TranslationOutcome.ModelRequired -> state = state.update(
                    "r.translate.selStatus" to "need_model",
                    "r.translate.selMissing" to outcome.missingCodes.joinToString(" + "),
                    "r.translate.selResult" to "",
                )
                is TranslationOutcome.SameLanguage -> state = state.update(
                    "r.translate.selStatus" to "same_lang",
                    "r.translate.selResult" to "",
                )
                is TranslationOutcome.Offline -> {
                    lookForPacks()
                    state = state.update("r.translate.selStatus" to "offline")
                }
                is TranslationOutcome.Failure -> state = state.update(
                    "r.translate.selStatus" to "error",
                    "r.translate.selError" to "",
                )
            }
        }
    }

    private fun translateCurrentPage(allowDownload: Boolean = false, wifiOnly: Boolean = true) {
        val active = document ?: return
        val book = readingBook ?: return
        val page = state.i("r.page", 1)
        val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
        pageTranslationJob?.cancel()
        if (allowDownload) textAwaitingPack = null
        state = state.update("r.translate.status" to "translating", "r.translate.error" to "", "r.translate.missing" to "", "r.translate.arrived" to "")
        pageTranslationJob = viewModelScope.launch {
            val pageText = extractCurrentPageText(book, active, page).trim().take(6_000)
            if (document !== active || state.s("r.split") != "translate") return@launch
            if (pageText.isBlank()) {
                state = state.update("r.translate.status" to "empty", "r.translate.text" to "")
                return@launch
            }
            val src = resolveSourceLangForText(pageText)
            val outcome = offlineTranslator.translate(pageText, src, dst, allowDownload = allowDownload, wifiOnly = wifiOnly) { status ->
                if (document === active && state.s("r.split") == "translate") {
                    state = state.update("r.translate.status" to status)
                }
            }
            if (document !== active || state.s("r.split") != "translate") return@launch
            when (outcome) {
                is TranslationOutcome.Success -> state = state.update(
                    "r.translate.status" to if (outcome.translated.isBlank()) "empty" else "",
                    "r.translate.text" to outcome.translated,
                    "r.translate.error" to "",
                )
                is TranslationOutcome.ModelRequired -> state = state.update(
                    "r.translate.status" to "need_model",
                    "r.translate.missing" to outcome.missingCodes.joinToString(" + "),
                    "r.translate.text" to "",
                )
                is TranslationOutcome.SameLanguage -> state = state.update(
                    "r.translate.status" to "same_lang",
                    "r.translate.text" to "",
                )
                is TranslationOutcome.Offline -> {
                    lookForPacks()
                    state = state.update("r.translate.status" to "offline")
                }
                is TranslationOutcome.Failure -> state = state.update(
                    "r.translate.status" to "error",
                    "r.translate.error" to "",
                )
            }
        }
    }

    private suspend fun extractCurrentPageText(book: Book, active: ReadingDocument, page: Int): String = when (active) {
        is PdfDocument -> runCatching { pdfTextReader.read(book, active, page).text }.getOrDefault("")
        is PagedTextDocument -> {
            val range = pagedVisualPages?.getOrNull(page - 1)
            if (range != null && range.first in active.fullText.indices) {
                active.fullText.substring(range.first, (range.last + 1).coerceAtMost(active.fullText.length))
            } else {
                active.fullText.take(3_000)
            }
        }
        is EpubDocument -> runCatching {
            val nav = epubNavigator
            val jsText = nav?.evaluateJavascript(EPUB_VISIBLE_PAGE_TEXT_SCRIPT)?.let { raw ->
                runCatching { org.json.JSONArray("[$raw]").optString(0) }.getOrDefault(raw)
            }.orEmpty()
            jsText.trim()
        }.getOrDefault("")
        else -> ""
    }

    /** Asks which of the device's other apps [text] is to be looked up in, or with [toTranslate] translated in. */
    private fun showTextApps(text: String, toTranslate: Boolean = false) {
        val words = text.ifBlank { state.s("r.tool.text") }.trim()
        if (words.isEmpty()) return
        val apps = textApps(getApplication())
        state = state.update("r.tool.mode" to "elsewhere", "r.tool.text" to words, "r.tool.apps" to apps,
            "r.tool.appsTranslate" to toTranslate)
    }

    private fun lookupDefinition(fallBack: Boolean = true) {
        val selection = draftSelection ?: return
        val text = selection.text.replace("\u00ad", "").replace(Regex("[\\s\\p{Z}]+"), " ").trim()
        val firstWord = text.splitToSequence(' ').firstOrNull { it.any(Char::isLetterOrDigit) } ?: return
        // A Japanese word is looked for by its dictionary form, and may end past the picked letters.
        val run = pickedRun?.takeIf { it.first === selection }?.second
        val terms = (japaneseTerms(run?.first ?: text, run?.second.orEmpty()) + listOf(text, firstWord)).distinct()
        val app = getApplication<Application>()
        state = state.update(
            "r.tool.mode" to "dictionary", "r.tool.text" to text,
            "r.tool.definition" to app.getString(R.string.tools_dictionary_searching),
        )
        dictionaryLookup?.cancel()
        val preferred = preferences.getLong("dictionary.source", -1)
        dictionaryLookup = viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val sources = dictionary.sources()
                    val ordered = sources.sortedByDescending { it.id == preferred }
                    val searchable = if (fallBack) ordered else ordered.take(1)
                    val match = terms.firstNotNullOfOrNull { term ->
                        searchable.firstNotNullOfOrNull { source ->
                            dictionary.definition(term, source.id)?.let { Triple(term, source.id, it) }
                        }
                    }
                    Triple(sources, ordered.firstOrNull()?.id, match)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Dictionary lookup failed", error)
                null
            }
            val elsewhere = withContext(Dispatchers.IO) { textApps(app).isNotEmpty() }
            if (draftSelection !== selection || state.s("r.tool.mode") != "dictionary") return@launch
            val match = result?.third
            val message = when {
                match != null -> match.third
                result == null -> app.getString(R.string.tools_dictionary_lookup_error)
                state.b("r.tool.importing") -> ""
                result.first.isEmpty() -> app.getString(R.string.tools_dictionary_empty)
                else -> app.getString(R.string.tools_dictionary_missing)
            }
            state = state.update(
                "r.tool.sources" to result?.first, "r.tool.dictionary" to (match?.second ?: result?.second),
                "r.tool.text" to (match?.first ?: text), "r.tool.definition" to message, "r.tool.elsewhere" to elsewhere,
            )
        }
    }

    /** The sentence being read, whole, and the one before it, for the single-sentence view. */
    private fun showSpokenSentence(text: String, place: String, index: Int) {
        noteReadingActivity()
        // A chapter or page change starts a new run: the last sentence of the old place is not the
        // one before the first sentence here, even when the same words appear in both.
        if (spokenPlace != place) {
            spokenPlace = place
            spokenIndex = null
            spokenText = ""
            spokenBefore.clear()
        }
        val previous = if (spokenBefore.containsKey(index)) {
            // The same sentence again, or one the reader went back to: its own predecessor.
            spokenBefore[index]
        } else if (spokenIndex != null) {
            spokenText.also { spokenBefore[index] = it }
        } else {
            "".also { spokenBefore[index] = it }
        }
        spokenIndex = index
        spokenText = text
        state = state.update(
            "r.ttsSentence" to text.take(120),
            "r.ttsFull" to text,
            "r.ttsPrev" to previous.orEmpty(),
        )
    }

    private var spokenPlace: String? = null
    private var spokenIndex: Int? = null
    private var spokenText = ""
    private val spokenBefore = HashMap<Int, String>()

    private fun resetSpokenSentence() {
        spokenPlace = null
        spokenIndex = null
        spokenText = ""
        spokenBefore.clear()
    }

    /**
     * A long press in the single-sentence view: the reading stops, the page comes back and the
     * sentence is chosen on it, so the usual menu offers to highlight it, note it or copy it.
     */
    private fun holdSpokenSentence() {
        val sentence = state.s("r.ttsFull")
        if (sentence.isEmpty()) return
        setSpeechPaused(true)
        state = state.update("r.ttsSingle" to false)
        beginSelection(textFocus?.takeIf { it.text.isNotBlank() } ?: TextTarget(state.i("r.page"), sentence))
    }

    /** One sentence to read, in the chapter file or on the page [place]. One that stands [before] the place the reading starts is only gone back to. */
    private class Spoken(private val printed: String, private val locale: Locale, val place: String, val before: Boolean, val onStart: () -> SpeechProgress?) {
        /** Worked out when it is spoken, so that a name corrected while the book is read is heard at once. */
        val text: String get() = spokenText(printed, locale)
    }

    /**
     * The book from a place on as a row of sentences. Nothing is shown until one of them is spoken,
     * so the same row serves the reading and the making of a chapter ahead of it.
     */
    private fun spokenSentences(
        active: ReadingDocument, locale: Locale, from: TextTarget?, firstPage: Int, chapterTop: Boolean = false,
    ) = channelFlow<Spoken> {
        // Where a sentence stands in this run, not what it says: the same sentence can appear twice.
        var sequence = 0
        suspend fun say(text: String, place: String, begin: Int = 0, onStart: (SpeechSegment) -> SpeechProgress?) {
            for (segment in speechSegments(text, locale)) {
                val index = sequence++
                send(Spoken(segment.text, locale, place, before = segment.start < begin) {
                    showSpokenSentence(segment.text, place, index)
                    onStart(segment)
                })
            }
        }
        when (active) {
            is PdfDocument -> readingBook?.let { book ->
                val selected = from?.boxes?.firstOrNull()?.let { word ->
                    word.left + minOf(word.width(), word.height()) / 2 to word.centerY()
                }
                pdfTextReader.speechPages(book, active, firstPage, locale, selected).collect { page ->
                    for (sentence in page) {
                        val index = sequence++
                        send(Spoken(sentence.text, locale, "${sentence.page}", sentence.before) {
                            showSpokenSentence(sentence.text, "${sentence.page}", index)
                            fun show(part: PdfSpeechSentence) {
                                state = state.update("r.ttsSource" to if (part.recognized) "ocr" else "embedded")
                                if (part.page != state.i("r.page")) navigate("jump:" + part.page, following = true)
                                textFocus = if (part.boxes.isEmpty()) null else TextTarget(
                                    part.page, part.text, boxes = part.boxes.map { it.rect() },
                                )
                            }
                            show(sentence)
                            speechPageTurns(sentence.text, locale, sentence.continuations, ::show)
                        })
                    }
                }
            }
            is ComicDocument -> Unit
            is DjvuDocument -> {
                for (page in firstPage..active.timeline.pages) {
                    // Hidden text keeps the scan's line breaks; words split across lines are joined.
                    val text = withContext(Dispatchers.IO) { active.pageText(page) }
                    say(text, "$page") {
                        if (page != state.i("r.page")) navigate("jump:$page", following = true)
                        null
                    }
                }
            }
            is PagedTextDocument -> {
                // Keep the whole sentence in one utterance, including across visual pages.
                val full = active.fullText
                fun pages() = pagedVisualPages?.takeIf { it.isNotEmpty() } ?: active.canonicalPages
                val origin = pages().getOrNull(firstPage - 1)?.first ?: 0
                val chosen = from?.let { passageStart(full.substring(origin.coerceAtMost(full.length)), "", it.text, "") }?.plus(origin)
                for (range in active.blockOffsets) {
                    if (range.last < origin) continue
                    val start = range.first
                    val end = (range.last + 1).coerceAtMost(full.length)
                    if (start >= end) continue
                    val passage = full.substring(start, end)
                    val position = chosen ?: origin
                    val begin = when {
                        position <= start -> 0
                        position >= end -> Int.MAX_VALUE
                        else -> sentenceStart(passage, position - start, locale)
                    }
                    say(passage, "${pages().indexOfFirst { start <= it.last } + 1}", begin) { segment ->
                        val ranges = pages()
                        val first = start + segment.start
                        val index = ranges.indexOfFirst { maxOf(origin, first) <= it.last }
                        if (index < 0) return@say null
                        fun show(page: Int) {
                            if (page != state.i("r.page")) navigate("jump:$page", following = true)
                            textFocus = TextTarget(page, segment.text)
                        }
                        show(index + 1)
                        val breaks = buildList {
                            for (i in index + 1 until ranges.size) {
                                if (ranges[i].first >= start + segment.end) break
                                add((ranges[i].first - first) to i + 1)
                            }
                        }
                        speechPageTurns(segment.text, locale, breaks, ::show)
                    }
                }
            }
            is EpubDocument -> {
                // What the page shows first, so the voice starts where the eye is and not
                // at the head of the chapter.
                val visible = try {
                    withTimeoutOrNull(1_000) { epubNavigator?.firstVisiblePlace() }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
                val seenFirst = visible ?: active.current
                // [chapterTop] reads the chapter in view from its head instead.
                val origin = if (chapterTop) seenFirst?.let(active::resourceStart) ?: seenFirst else seenFirst
                var iterator = active.speechIterator(origin) ?: return@channelFlow
                // The passage the reader chose, until the paragraph it stands in comes by. One
                // that cannot be found again leaves the reading to start with the page.
                var wanted = active.restore(from?.locator)?.words
                // [shown] is a letter known to be on the page in view: a sentence that began on the
                // page before is followed from there, and the page is not turned back for its start.
                suspend fun read(text: String, locator: EpubPlace, begin: Int, shown: Int = 0) =
                    say(text, locator.file, begin) { segment ->
                        // Keep the locator tied to the original words, including any hidden hyphens.
                        val before = (locator.words.before + text.substring(0, segment.start)).takeLast(80)
                        val spoken = locator.withWords(before, segment.text, text.substring(segment.end).take(80))
                        followSpeech(spoken, segment, locale, shown - segment.start)
                    }
                val passed = ArrayList<Pair<String, EpubPlace>>()
                var first = !chapterTop
                while (true) {
                    val element = withContext(Dispatchers.IO) { iterator.nextSpoken() }
                    if (element == null && wanted == null) break
                    val text = element?.text
                    val chosen = wanted?.let { passage ->
                        val (before, picked, after) = passage
                        text?.let { passageStart(it, before, picked, after) ?: iterator.passageStart(before, picked, after) }
                    }
                    if (wanted != null && chosen == null) {
                        if (element != null && text != null) passed += text to element.place
                        if (element == null || passed.size >= PASSAGE_SEARCH_LIMIT) {
                            wanted = null
                            passed.clear()
                            iterator = active.speechIterator(origin) ?: return@channelFlow
                        }
                        continue
                    }
                    if (element == null || text == null) continue
                    val locator = element.place
                    // A paragraph that began on the page before is taken up at its first sentence on this one.
                    val visibleOffset = chosen ?: if (!first) 0 else withTimeoutOrNull(1_000) {
                        val script = epubFirstSeenScript(locator.selector)
                        runCatching { epubNavigator?.evaluateJavascript(script) }.getOrNull()?.toIntOrNull()
                    } ?: 0
                    // Read from the top of the page, a sentence cut by it is left out; one that was chosen is read whole.
                    val seen = if (chosen != null) sentenceStart(text, chosen, locale) else visibleOffset
                    first = false
                    wanted = null
                    // What stands above the chosen sentence on the page can be gone back to.
                    for ((passedText, passedAt) in passed) read(passedText, passedAt, Int.MAX_VALUE)
                    passed.clear()
                    read(text, locator, seen, chosen ?: 0)
                }
            }
        }
    }

    /**
     * The person turned the page while the book was being read aloud. The reading starts again
     * from the page in view, the way it does on iOS, instead of pulling them back to the old run.
     */
    private fun followPageInSpeech() {
        if (narration?.isActive != true || state.b("r.ttsPaused")) return
        // The run being replaced must not stop the reading in its finally: this is the same reading.
        narrationRun++
        narration?.cancel()
        narration = null
        // The old run's follow is dropped too, or it would turn the page on from the sentence it knew.
        quietSpeech()
        makingAhead?.cancel()
        makingAhead = null
        speechEngine = null
        speechPaused.value = false
        speechResumeAtView = false
        state = state.update("r.ttsPaused" to false)
        startSpeech()
    }

    /** Whether the foot line said that reading had stopped here before the last turn, and whether that turn is being taken back. */
    private var saidBeforeTurn = false
    private var takingBack = false

    /** A move of the place, read as what it means for the reading going on, if any. */
    private fun speechTurn(personMoved: Boolean, voiceMoved: Boolean) {
        if (personMoved || voiceMoved) state = if (takingBack) state.turnTakenBack(saidBeforeTurn) else state.movedOn()
        takingBack = false
        when (speechTurnFor(personMoved, voiceMoved, speaking = narration?.isActive == true, paused = state.b("r.ttsPaused"))) {
            SpeechTurn.FOLLOW -> followPageInSpeech()
            SpeechTurn.WAIT_FOR_RESUME -> speechResumeAtView = true
            SpeechTurn.NONE -> Unit
        }
    }

    /** Reads aloud from the page in view, or from the sentence [from] was chosen in. */
    private fun startSpeech(from: TextTarget? = null) {
        val active = document ?: return
        // One voice at a time: the book beside falls silent before this one starts.
        (leader ?: beside)?.let { if (it.narration?.isActive == true) it.stopSpeech() }
        stopSampling()
        stopPreparing()
        val app = getApplication<Application>()
        val run = ++narrationRun
        val firstPage = from?.page?.takeIf { active !is EpubDocument } ?: state.i("r.page")
        speechSkip = 0
        // A reading that starts here is the reading from here; an old paused move has nothing to say.
        speechResumeAtView = false
        state = state.update("r.tts" to true, "r.menu" to false, "r.panel" to null, "r.ttsOptions" to false, "r.speed" to state.n("r.speed", 1.0), "r.sleep" to 0)
        narration = viewModelScope.launch {
            var spoke = false
            var coverLoad: Job? = null
            try {
                // Start while the reader is visible, even if loading the voice takes several seconds.
                val book = readingBook
                val title = book?.title.orEmpty().ifBlank { app.getString(R.string.read_aloud_channel) }
                onNotificationNeeded?.invoke()
                ReadAloud.start(
                    app, ReadAloudNow(title, book?.author.orEmpty(), paused = false),
                    skip = { if (run == narrationRun) skipSpeech(it) },
                ) { paused ->
                    if (run != narrationRun) return@start
                    if (paused == null) stopSpeech() else setSpeechPaused(paused)
                }
                if (book != null) coverLoad = launch {
                    val cover = try {
                        repository.cover(book)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (run == narrationRun && cover != null) ReadAloud.cover(cover)
                }
                state = state.update("r.ttsWaiting" to speaksNaturally())
                val locale = learnSpeechLocale(active, firstPage)
                state = state.update(
                    "r.ttsLanguage" to locale.language,
                    // A book set in vertical lines is read one sentence at a time in vertical lines too.
                    "r.ttsVertical" to ((active as? EpubDocument)?.vertical == true),
                )
                val onWaiting = { waits: Boolean ->
                    if (run == narrationRun) {
                        state = state.update("r.ttsWaiting" to waits)
                        if (!waits) tellSlowVoice()
                    }
                }
                openSpeech(locale, onWaiting).use { speech ->
                    speechEngine = speech
                    val natural = speech is NeuralSpeech
                    state = state.update("r.ttsWaiting" to natural)
                    var voice = voiceFor(speech)
                    if (!speech.prepare(locale, voice)) {
                        report(app.getString(R.string.tools_voice_unavailable, locale.displayLanguage))
                        return@launch
                    }
                    if (active !is PdfDocument) state = state.update("r.ttsSource" to "embedded")
                    // The book as a row of sentences. Each one follows the page and marks itself when it
                    // is heard, not when it is handed to the engine, which holds the next one ready.
                    // A new run has no predecessor until its own first sentence is spoken.
                    resetSpokenSentence()
                    val sentences = spokenSentences(active, locale, from, firstPage).buffer(4)

                    // Every sentence met so far, so the reading can go back as well as on.
                    val source = sentences.produceIn(this)
                    val met = ArrayList<Spoken>()
                    val meeting = Mutex()
                    suspend fun sentence(index: Int): Spoken? = meeting.withLock {
                        while (met.size <= index) met += source.receiveCatching().getOrNull() ?: return null
                        met[index]
                    }
                    var at = 0
                    while (sentence(at)?.before == true) at++
                    // With the natural voice three sentences are made behind the one that sounds.
                    val held = if (natural) 4 else 2
                    val handed = ArrayDeque<Pair<Deferred<Boolean>, Int>>()
                    var current: Spoken? = null
                    // Sentences are made whole, so a long one is ready in time only when it was made well
                    // before: about a minute ahead, and a device that makes speech more slowly than it
                    // speaks, if only with its screen off, is never left idle: while a sentence sounds, or the reading is paused, it
                    // makes the next ten minutes.
                    makingAhead = if (speech is NeuralSpeech) launch {
                        var next = at
                        while (true) {
                            next = maxOf(next, at + held)
                            val letters = (at + held until minOf(next, met.size)).sumOf { met[it].text.length }
                            if (letters >= if (voicePace.behind) AHEAD_LETTERS else SOON_LETTERS) {
                                delay(1_000)
                                continue
                            }
                            val item = sentence(next) ?: break
                            val place = next++
                            speech.makeAhead(item.text) { place > at }
                        }
                    } else null
                    suspend fun resumed() = speechPaused.first { !it }
                    while (true) {
                        resumed()
                        if (handed.isEmpty() && speechSkip != 0) {
                            at = (at + speechSkip).coerceAtLeast(0)
                            speechSkip = 0
                        }
                        while (handed.size < held) {
                            val item = sentence(at + handed.size) ?: break
                            // Paused or moved while the next page was being read: what is held is dealt with first.
                            if (speechPaused.value || handed.any { it.second != speechInterrupts } || handed.isEmpty() && speechSkip != 0) break
                            val speed = state.n("r.speed", 1.0).toFloat().coerceIn(.5f, 3f)
                            val generation = speechInterrupts
                            var progress: SpeechProgress? = null
                            fun valid() = run == narrationRun && generation == speechInterrupts
                            handed.addLast(speech.enqueue(item.text, speed, onProgress = { offset ->
                                if (valid() && current === item) progress?.at(offset)
                            }) {
                                if (valid()) {
                                    current = item
                                    progress = item.onStart()
                                }
                            } to generation)
                        }
                        if (handed.isEmpty()) {
                            if (speechPaused.value || speechSkip != 0) continue
                            break
                        }
                        val (done, interrupts) = handed.first()
                        if (withTimeout(240_000) { done.await() }) {
                            handed.removeFirst()
                            at++
                            spoke = true
                            continue
                        }
                        check(interrupts != speechInterrupts) { "Speech engine rejected the text" }
                        resumed()
                        val desiredVoice = voiceFor(speech)
                        if (desiredVoice != voice) {
                            check(speech.selectVoice(locale, desiredVoice)) { "Offline voice is unavailable" }
                            voice = desiredVoice
                        }
                        // restartSentence already flushed the engine. Resume with the interrupted sentence.
                        handed.clear()
                    }
                    makingAhead?.cancel()
                    source.cancel()
                    if (!spoke) report(app.getString(R.string.tools_no_readable_text))
                    else if (run == narrationRun) finishBook(LastMove.VoiceEnded)
                }
            } catch (_: TimeoutCancellationException) {
                report(app.getString(R.string.tools_speech_error))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not continue reading aloud", error)
                report(app.getString(R.string.tools_speech_error))
            } finally {
                coverLoad?.cancel()
                if (run == narrationRun) {
                    makingAhead?.cancel()
                    ReadAloud.stop()
                    speechEngine = null
                    speechPaused.value = false
                    sleepTimer?.cancel()
                    quietSpeech()
                    textFocus = null
                    state = state.update("r.tts" to false, "r.ttsPaused" to false, "r.sleep" to 0, "r.ttsSource" to null, "r.ttsSentence" to null, "r.ttsOptions" to false, "r.ttsWaiting" to false, "r.ttsFull" to null, "r.ttsPrev" to null, "r.ttsSingle" to false)
                }
            }
        }
    }

    private var speechFollow: Job? = null
    /** A sentence of this reading has been underlined in an EPUB: the line passes on from it. */
    private var speechLined = false

    /** Hands the voice what comes after the sentences it holds, for as long as the reading goes on. */
    private var makingAhead: Job? = null
    private var pendingSpeechFollow: (() -> Unit)? = null

    /** Ask the laid-out EPUB for the first character on the next screen. Only revisit the
     * WebView on reaching that character, on a new sentence or on returning to the reader. */
    private fun followSpeech(target: EpubPlace, segment: SpeechSegment, locale: Locale, shown: Int = 0): SpeechProgress {
        var heard = 0
        var next = Int.MAX_VALUE
        var nextOffset = 0
        fun plain(text: String) = text.replace("\u00ad", "").replace(Regex("\\s+"), " ").trim()
        val printed = plain(segment.text)
        var offset = if (shown in 1 until segment.text.length) plain(segment.text.take(shown)).length else 0
        val selector = target.selector
        fun show() {
            speechFollow?.cancel()
            if (heard >= next) offset = nextOffset
            next = Int.MAX_VALUE
            if (!readerForeground && !notificationPromptOpen) return
            speechFollow = viewModelScope.launch {
                var sent = false
                var turned = false
                for (attempt in 0 until 12) {
                    val navigator = epubNavigator
                    if (navigator == null) {
                        delay(180)
                        continue
                    }
                    // The page turns first, then the line comes on the new one. The voice does not wait.
                    if (turned && pageMoves) withTimeoutOrNull(SPEECH_TURN_MS) { while (pageTurning()) delay(16) }
                    val here = navigator.place.inFileOf(target)
                    val flows = pageMoves && speechLined
                    val script = epubSpeakScript(selector, printed, segment.start, offset, flows,
                        epubSpeechCss(night = state.readingBackground() == "night"))
                    val answer = if (here) runCatching { navigator.evaluateJavascript(script) }.getOrNull()?.trim('"') else null
                    if (answer == "shown" || answer?.startsWith("next:") == true) {
                        speechLined = true
                        if (flows) viewModelScope.launch {
                            PageSweeps.away(LINE_FLOW_MS + 50L) { viewModelScope.launch { runCatching { navigator.finishSweeps() } } }
                        }
                    }
                    when {
                        answer == "shown" -> return@launch
                        answer?.startsWith("next:") == true -> {
                            nextOffset = answer.substringAfter(':').toIntOrNull()
                                ?.takeIf { it > offset && it < printed.length } ?: return@launch
                            next = speechOffset(printed, nextOffset, locale)
                            if (heard < next) return@launch
                            offset = nextOffset
                            next = Int.MAX_VALUE
                        }
                        answer == "forward" || answer == "backward" -> {
                            turned = true
                            val forward = answer == "forward"
                            // The voice moving to the next screen is reading on, not the person turning.
                            // The mark is tied to this one move: when the engine has nowhere to go,
                            // it is dropped at once, and the person's next turn stays theirs.
                            val (person, voice) = turnMarks(personAsked = false, taken = true)
                            personMove = person
                            voiceMove = voice
                            // The voice turns the page without the shared actions: what is written over
                            // the page stays on the page it was written on.
                            state.draftsLeftBy("turn").forEach(::dispatchAction)
                            val moved = when {
                                (document as? EpubDocument)?.vertical == true -> navigator.turnVerticalPage(forward)
                                forward -> navigator.goForward()
                                else -> navigator.goBackward()
                            }
                            if (!moved) {
                                personMove = false
                                voiceMove = false
                            }
                        }
                        !sent && (!here || attempt >= 3) -> {
                            // Going to the place the voice is at is a move of its own; already being
                            // there is not, and leaves no mark behind.
                            val changes = (document as? EpubDocument)?.current != target
                            val (person, voice) = turnMarks(personAsked = false, taken = changes)
                            personMove = person
                            voiceMove = voice
                            sent = goEpub(target)
                            turned = turned || sent
                            if (!sent) {
                                personMove = false
                                voiceMove = false
                            }
                        }
                    }
                    delay(180)
                }
            }
        }
        pendingSpeechFollow = ::show
        show()
        return SpeechProgress { position ->
            heard = position
            if (heard >= next) show()
        }
    }

    private fun quietSpeech() {
        speechFollow?.cancel()
        speechFollow = null
        speechLined = false
        pendingSpeechFollow = null
        val navigator = epubNavigator ?: return
        viewModelScope.launch { runCatching { navigator.evaluateJavascript(EPUB_SPEECH_QUIET) } }
    }

    /**
     * Stops the reading after [minutes], or with [SLEEP_CHAPTER] where the chapter ends. The voice
     * grows quieter before it stops, and the place it stopped at is kept as the reading position.
     */
    private fun setSleepTimer(minutes: Int) {
        if (narration?.isActive != true) return
        sleepTimer?.cancel()
        speechEngine?.volume = 1f
        state = state.update("r.sleep" to minutes)
        if (minutes > 0) sleepTimer = viewModelScope.launch {
            delay((minutes * 60_000L - SLEEP_FADE_MS).coerceAtLeast(0L))
            fadeAndStop(SLEEP_FADE_MS)
        } else if (minutes == SLEEP_CHAPTER) sleepTimer = viewModelScope.launch {
            val chapters = state.document.chapters
            if (chapters.isEmpty()) return@launch
            fun chapter(page: Int) = chapters.indexOfLast { it.page <= page }
            val reading = chapter(state.i("r.page"))
            val lastPage = (chapters.getOrNull(reading + 1)?.page ?: (state.document.pages + 1)) - 1
            // Quieter on the chapter's last page; the voice stops as the next chapter begins.
            snapshotFlow { state.i("r.page") }.first { it >= lastPage || chapter(it) != reading }
            speechEngine?.volume = 0.6f
            snapshotFlow { state.i("r.page") }.first { chapter(it) != reading }
            fadeAndStop(SLEEP_CHAPTER_FADE_MS)
        }
    }

    private suspend fun fadeAndStop(duration: Long) {
        val engine = speechEngine
        val from = engine?.volume ?: 1f
        for (step in 1..SLEEP_FADE_STEPS) {
            engine?.volume = from * (1f - step.toFloat() / SLEEP_FADE_STEPS)
            delay(duration / SLEEP_FADE_STEPS)
        }
        stopSpeech()
        engine?.volume = 1f
    }

    private fun stopSpeech() {
        narrationRun++
        // The notification and the voice are shared: only the reader that was speaking puts them away.
        if (narration?.isActive == true || (leader == null && beside == null)) ReadAloud.stop()
        narration?.cancel()
        narration = null
        speechEngine = null
        speechPaused.value = false
        sleepTimer?.cancel()
        sleepTimer = null
        if (state.b("r.tts") || state.b("r.ttsPaused")) {
            quietSpeech()
            textFocus = null
            state = state.update("r.tts" to false, "r.ttsPaused" to false, "r.sleep" to 0, "r.ttsSource" to null, "r.ttsSentence" to null, "r.ttsOptions" to false, "r.ttsWaiting" to false, "r.ttsFull" to null, "r.ttsPrev" to null, "r.ttsSingle" to false)
        }
    }

    /**
     * Shows the handwriting [saved] for the book [id]. When it is read again while the book is open,
     * [since] is how many sheets this device had saved when it was read: a sheet written later, or
     * not saved yet, keeps the strokes it has. Any other sheet becomes what is saved, and one that
     * is no longer saved is emptied, as its strokes were deleted on another device; left here, they
     * would be saved again by the next change.
     */
    private fun restoreInk(id: Int, saved: Map<String, String>, since: Long? = null) {
        val sheets = saved.mapNotNull { (slot, raw) -> slot.toIntOrNull()?.let { it to decodeInkFields(raw) } }.toMap()
        val open = state.savedInkSheets(id)
        val changed = if (since == null) sheets
        else inkSheetsReadAgain(open, sheets) { sheet -> readingBook?.let { inkUnsaved(it, sheet.toString(), since) } == true }
        val pad = saved["notebook"]?.let { "r.splitInk.$id" to decodeInkFields(it) }
        state = state.update(*(changed.map { (sheet, ink) -> inkPath(id, sheet) to ink } + listOfNotNull(pad)).toTypedArray())
        // The steps taken on a sheet that was deleted elsewhere would only bring its strokes back.
        if (since != null) for (sheet in changed.keys) if (sheet !in sheets) {
            val path = inkPath(id, sheet)
            inkHistories.remove(path)
            state = state.update("r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false)
        }
        for (path in carriedErased.keys) state = state.update("r.inkHistory.$path.undo" to (inkHistories[path]?.canUndo == true))
        carriedErased.clear()
        // The steps taken on this book's pages since the app started can still be taken back.
        for ((path, history) in inkHistories) if (path.startsWith("r.ink.$id:") || path == "r.splitInk.$id") {
            state = state.update("r.inkHistory.$path.undo" to history.canUndo, "r.inkHistory.$path.redo" to history.canRedo)
        }
        if (id != state.i("r.book")) return
        // Notes that did not change stay where they are shown; only ones that are new have to be placed.
        if (changed.isNotEmpty()) refindCarried()
        // The screen in view may now have ink on the sheet its position shares, or no longer have it.
        refreshEpubSheet()
        if (carriedChapter()?.placed == false) askInkPlaces(0)
    }

    /** How many sheets of handwriting were given to be saved, and for each sheet the last of them and the last that was. */
    private var inkWrites = 0L
    private val inkWritten = mutableMapOf<String, Long>()
    private val inkSaved = mutableMapOf<String, Long>()

    /** Whether the sheet [slot] of [book] holds strokes that were not saved when [since] sheets had been. */
    private fun inkUnsaved(book: Book, slot: String, since: Long): Boolean {
        val written = inkWritten["${book.id}:$slot"] ?: return false
        return written > since || written > (inkSaved["${book.id}:$slot"] ?: 0L)
    }

    fun commitPageStroke(bookId: Int, page: Int, stroke: DemoStroke) {
        commitPageStrokes(bookId, page, listOf(stroke))
    }

    fun commitPageStrokes(bookId: Int, page: Int, added: List<DemoStroke>) {
        if (added.isEmpty()) return
        val book = readingBook ?: return
        if (state.i("r.book") != bookId) return
        // The sheet may have changed under the pen while the page stayed; the stroke is not lost for that.
        val page = state.inkSheetFor(page) ?: return
        val path = inkPath(bookId, page)
        val before = state.list(path)
        // A stroke on an EPUB page has a name, so the text it stands by can be written on it afterwards.
        val named = document is EpubDocument && kotlin.math.abs(page) >= EPUB_INK_LAYOUT_STRIDE
        val fresh = added.map { stroke -> if (named) stroke.inkFields() + (INK_ID to newInkId()) else stroke.inkFields() }
        val strokes = before + fresh
        val history = inkHistories.getOrPut(path) { InkEditHistory() }
        history.record(before)
        state = state.update(path to strokes, "r.pen.surface" to "page",
            "r.inkHistory.$path.undo" to history.canUndo, "r.inkHistory.$path.redo" to history.canRedo)
        persistInk(book, page.toString(), strokes)
        lastInkSheet = page
        if (named) anchorWrittenInk(fresh)
    }

    fun snapPageMark(page: Int, tool: String, samples: List<InkSample>): List<List<InkSample>> {
        if (tool != "underline" && tool != "strike") return listOf(samples)
        val activeDoc = document
        val layout = cachedPageTextLayout?.takeIf { it.first === activeDoc && it.second == page }?.third
        return snapMarkToPdfTextLines(samples, tool, READER_INK_HEIGHT.toFloat(), layout)
    }

    fun commitSnappedPageStroke(
        bookId: Int,
        page: Int,
        tool: String,
        widthDp: Float,
        color: String,
        samples: List<InkSample>,
        markWidth: Float,
        dash: String = "",
        snapLinear: Boolean = true,
        onTransformed: (() -> Unit)? = null,
    ) {
        if (tryScribbleErasePage(bookId, page, tool, samples)) {
            onTransformed?.invoke()
            return
        }
        val original = DemoStroke(
            widthDp,
            color,
            encodeInkSamples(samples),
            tool,
            markWidth,
            dash = dash.takeIf { it != "solid" }.orEmpty(),
        )
        if (tryCircleHighlightPage(bookId, page, tool, samples, dash, original, onTransformed)) {
            return
        }
        if (snapLinear && (tool == "underline" || tool == "strike")) {
            val segments = snapPageMark(page, tool, samples)
            if (segments.isEmpty()) return
            commitPageStrokes(
                bookId,
                page,
                segments.map { DemoStroke(widthDp, color, encodeInkSamples(it), tool, markWidth) },
            )
        } else {
            commitPageStroke(bookId, page, original)
        }
    }

    private fun tryScribbleErasePage(
        bookId: Int,
        page: Int,
        tool: String,
        samples: List<InkSample>,
    ): Boolean {
        if (!state.penScribbleErase() || tool !in scribbleEraseTools || samples.size < 6) return false
        val book = readingBook ?: return false
        if (state.i("r.book") != bookId) return false
        val page = state.inkSheetFor(page) ?: return false
        val path = inkPath(bookId, page)
        val before = state.list(path)
        if (before.isEmpty()) return false
        val erased = findScribbleErasedIndices(parseInkFieldsList(before), samples.map { it.x to it.y })
        if (erased.isEmpty()) return false
        val next = before.filterIndexed { index, _ -> index !in erased }
        val history = inkHistories.getOrPut(path) { InkEditHistory() }
        history.record(before)
        state = state.update(
            path to next,
            "r.pen.surface" to "page",
            "r.inkHistory.$path.undo" to history.canUndo,
            "r.inkHistory.$path.redo" to history.canRedo,
        )
        persistInk(book, page.toString(), next)
        lastInkSheet = page
        return true
    }

    private fun tryCircleHighlightPage(
        bookId: Int,
        page: Int,
        tool: String,
        samples: List<InkSample>,
        dash: String,
        original: DemoStroke,
        onTransformed: (() -> Unit)?,
    ): Boolean {
        if (!state.penCircleHighlight() || tool !in circleHighlightTools || dash.isNotEmpty() || samples.size < 6) {
            return false
        }
        val loop = detectCircleHighlightLoop(samples.map { it.x to it.y }) ?: return false
        val highlightColor = highlightMarkerColor(state.color, state.i("r.hlc"))
        val projection = state.value("r.inkProjection") as? InkProjection
        val density = getApplication<Application>().resources.displayMetrics.density.coerceAtLeast(1f)
        fun markerWidthDp(pageWidth: Float): Float {
            val px = if (projection != null && projection.width > 0f) {
                pageWidth / READER_INK_WIDTH * projection.width
            } else {
                pageWidth
            }
            return (px / density).coerceIn(8f, 40f)
        }
        when (val activeDoc = document) {
            is FixedPageDocument -> {
                val cached = cachedPageTextLayout?.takeIf { it.first === activeDoc && it.second == page }?.third
                if (cached != null) {
                    val segments = snapCircleToPdfTextLines(loop, READER_INK_HEIGHT.toFloat(), cached)
                    if (segments.isEmpty()) return false
                    commitPageStrokes(
                        bookId,
                        page,
                        segments.map { seg ->
                            DemoStroke(markerWidthDp(seg.pageWidth), highlightColor, encodeInkSamples(seg.samples), "marker", seg.pageWidth)
                        },
                    )
                    onTransformed?.invoke()
                    return true
                }
                if (activeDoc is PdfDocument) {
                    val book = readingBook ?: return false
                    viewModelScope.launch {
                        val layout = withContext(Dispatchers.IO) {
                            val native = runCatching { activeDoc.embeddedLayout(page) }.getOrNull()
                            if (native != null && native.lines.isNotEmpty()) native
                            else pdfTextReader.cachedPage(book, activeDoc, page)?.let {
                                PdfTextLayout(it.width, it.height, it.blocks.flatMap(PdfTextBlock::lines))
                            }
                        }
                        if (this@ReadingModel.document === activeDoc && layout != null) {
                            cachedPageTextLayout = Triple(activeDoc, page, layout)
                        }
                        val segments = snapCircleToPdfTextLines(loop, READER_INK_HEIGHT.toFloat(), layout)
                        if (segments.isNotEmpty()) {
                            commitPageStrokes(
                                bookId,
                                page,
                                segments.map { seg ->
                                    DemoStroke(markerWidthDp(seg.pageWidth), highlightColor, encodeInkSamples(seg.samples), "marker", seg.pageWidth)
                                },
                            )
                            onTransformed?.invoke()
                        } else {
                            commitPageStroke(bookId, page, original)
                        }
                    }
                    return true
                }
                return false
            }
            is EpubDocument -> {
                val navigator = epubNavigator ?: return false
                // The page is asked in its own places, wherever it is drawn.
                val proj = projection?.takeIf { it.width > 0f && it.height > 0f }?.copy(left = 0f) ?: return false
                val viewLoop = JSONArray(loop.map { (ix, iy) ->
                    JSONArray(listOf(
                        proj.left + ix / READER_INK_WIDTH * proj.width,
                        proj.top + iy / READER_INK_HEIGHT * proj.height,
                    ))
                })
                viewModelScope.launch {
                    val raw = try {
                        navigator.evaluateJavascript(EPUB_CIRCLE_BOXES_SCRIPT.replace("/*LOOP*/", viewLoop.toString()))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        null
                    }
                    val strokes = parseEpubCircleHighlightStrokes(raw, proj, highlightColor, density)
                    if (strokes.isNotEmpty()) {
                        commitPageStrokes(bookId, page, strokes)
                        onTransformed?.invoke()
                    } else {
                        commitPageStroke(bookId, page, original)
                    }
                }
                return true
            }
            else -> return false
        }
    }

    fun erasePageInkAt(mode: String, radius: Float, samples: List<InkSample>): Boolean {
        if (samples.isEmpty()) return false
        val book = readingBook ?: return false
        val id = state.i("r.book")
        val page = state.inkSheet()
        val path = inkPath(id, page)
        val history = inkHistories.getOrPut(path) { InkEditHistory() }
        val before = state.list(path)
        val payload = "page:$mode:${radius.toInt()}:${encodeInkSamples(samples)}"
        val carriedGone = eraseCarriedAt(payload, mode)
        val (next, changed) = applyEraseInkAtPayload(before, payload, mode)
        if (!changed) return carriedGone
        history.record(before)
        state = state.update(
            path to next, "r.pen.surface" to "page",
            "r.inkHistory.$path.undo" to history.canUndo, "r.inkHistory.$path.redo" to history.canRedo,
        )
        persistInk(book, page.toString(), next)
        lastInkSheet = page
        return true
    }

    private fun changeInk(command: String, payload: String) {
        val book = readingBook ?: return
        val split = command in listOf("inksplit", "erasesplit") ||
            ((command == "eraseInkBatch" || command == "eraseInkAt" || command == "inkFill" || command == "inkTextCommit") && payload.startsWith("split:")) ||
            (command == "inkFill" && !payload.startsWith("page:") && state.s("r.split") == "ink") ||
            (command == "inkTextCommit" && !payload.startsWith("page:") && state.b("r.pen.textDraft.split")) ||
            (command in listOf("undo", "redo", "clearink") &&
                (payload == "split" || payload.isEmpty() && state.s("r.split") == "ink"))
        val id = state.i("r.book")
        val page = state.inkSheet()
        if (command == "ink" && !split) {
            val args = payload.split(':')
            val widthDp = args.getOrNull(0)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 3f
            val color = args.getOrNull(1)?.ifBlank { "#1E1D1B" } ?: "#1E1D1B"
            val samples = parseInkSamples(args.getOrNull(2).orEmpty())
            val tool = args.getOrNull(3)?.ifBlank { state.s("r.pen.tool", "pen") } ?: state.s("r.pen.tool", "pen")
            val markWidth = args.getOrNull(4)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 0f
            val dash = args.getOrNull(5).orEmpty()
            if (samples.isNotEmpty()) {
                commitSnappedPageStroke(id, page, tool, widthDp, color, samples, markWidth, dash, snapLinear = false)
            }
            return
        }
        val slot = if (split) "notebook" else page.toString()
        val path = if (split) "r.splitInk.$id" else inkPath(id, page)
        val history = inkHistories.getOrPut(path) { InkEditHistory() }
        if (!split && command == "undo" && undoCarriedErase(path, history)) return
        if (!split && (command == "undo" && !history.canUndo || command == "redo" && !history.canRedo) && stepElsewhere(book, id, command)) return
        if (!split && command == "eraseInkAt") eraseCarriedAt(payload, state.s("r.pen.erase", "stroke"))
        val before = state.list(path)
        val next = when (command) {
            "undo" -> history.undo(before) ?: before
            "redo" -> history.redo(before) ?: before
            "clearink" -> emptyList()
            "eraseInkAt" -> {
                val (updated, changed) = applyEraseInkAtPayload(before, payload, state.s("r.pen.erase", "stroke"))
                if (changed) updated else before
            }
            else -> {
                val changed = state.reduce("$command:$payload").list(path)
                // A filled area, typed text and a copied stroke stand by the page's text as a stroke of the pen does.
                val named = !split && document is EpubDocument && kotlin.math.abs(page) >= EPUB_INK_LAYOUT_STRIDE &&
                    (command == "inkFill" || command == "inkTextCommit" || command == "inkCopy")
                if (named && changed != before) nameNewInk(before, changed, ::newInkId) else changed
            }
        }
        if (next == before) {
            if (command == "inkTextCommit") state = state.update("r.pen.textDraft" to null)
            return
        }
        if (command != "undo" && command != "redo") history.record(before)
        state = state.update(
            path to next, "r.pen.surface" to if (split) "split" else "page",
            "r.inkHistory.$path.undo" to (history.canUndo || carriedErased[path]?.isNotEmpty() == true),
            "r.inkHistory.$path.redo" to history.canRedo,
            *(if (command == "inkTextCommit") arrayOf("r.pen.textDraft" to null) else emptyArray()),
        )
        if (command == "inkFill") report(null)
        persistInk(book, slot, next)
        if (!split) lastInkSheet = page
        if (!split && (command == "inkFill" || command == "inkTextCommit" || command == "inkCopy")) {
            val known = before.mapNotNull(::inkId).toSet()
            anchorWrittenInk(next.filter { stroke -> inkId(stroke)?.let { it !in known } == true && INK_ANCHOR !in inkAnchorFields(stroke) }, before)
        }
    }

    /** The book the page beside the one being read belongs to: this book itself, or the second one. */
    private fun sidePageBook(): Book? =
        if (state.i("r.compare.book") == state.i("r.book")) readingBook else comparisonBook

    /**
     * A stroke, an erasure or an undone step on the page beside the book. It is kept exactly as
     * that page's handwriting always is: with the book the page belongs to, under the page's own
     * number, so it is the same ink whichever side the page is read on.
     */
    private fun changeSideInk(command: String, payload: String) {
        if (state.s("r.split") != "doc" || comparisonDocument == null) return
        val book = sidePageBook() ?: return
        val id = state.i("r.compare.book")
        val page = state.i("r.compare.page")
        if (page <= 0) return
        val path = "r.ink.$id:$page"
        val history = inkHistories.getOrPut(path) { InkEditHistory() }
        val before = state.list(path)
        val next = when (command) {
            "undo" -> history.undo(before) ?: before
            "redo" -> history.redo(before) ?: before
            "ink" -> {
                val args = payload.split(':')
                val widthDp = args.getOrNull(0)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 3f
                val color = args.getOrNull(1)?.ifBlank { "#1E1D1B" } ?: "#1E1D1B"
                val samples = parseInkSamples(args.getOrNull(2).orEmpty())
                val tool = args.getOrNull(3)?.ifBlank { state.s("r.pen.tool", "pen") } ?: state.s("r.pen.tool", "pen")
                val markWidth = args.getOrNull(4)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 0f
                val dash = args.getOrNull(5).orEmpty().takeIf { it != "solid" }.orEmpty()
                if (samples.isEmpty()) before
                else before + DemoStroke(widthDp, color, encodeInkSamples(samples), tool, markWidth, dash = dash).inkFields()
            }
            "eraseInkAt" -> {
                val (updated, changed) = applyEraseInkAtPayload(before, payload, state.s("r.pen.erase", "stroke"))
                if (changed) updated else before
            }
            // The reducer takes the strokes away by their place in the page's own list.
            "eraseInkBatch" -> state.update("r.book" to id, "r.page" to page, "r.epub" to false)
                .reduce("$command:$payload").list(path)
            else -> before
        }
        if (next == before) return
        if (command != "undo" && command != "redo") history.record(before)
        state = state.update(
            path to next, "r.pen.surface" to "side",
            "r.inkHistory.$path.undo" to history.canUndo, "r.inkHistory.$path.redo" to history.canRedo,
        )
        persistInk(book, page.toString(), next)
    }

    /** A stroke from the device's own pen engine on the page beside the book. */
    fun commitSidePageStroke(tool: String, widthDp: Float, color: String, samples: List<InkSample>, markWidth: Float, dash: String = "") {
        changeSideInk("ink", "$widthDp:$color:${encodeInkSamples(samples)}:$tool:$markWidth:$dash")
    }

    /** The device's own pen engine erased on the page beside the book. */
    fun eraseSidePageInkAt(mode: String, radius: Float, samples: List<InkSample>) {
        if (samples.isNotEmpty()) changeSideInk("eraseInkAt", "page:$mode:${radius.toInt()}:${encodeInkSamples(samples)}")
    }

    // Handwriting that stays by its text. A stroke on an EPUB page is saved on a sheet of the layout
    // it was written in, and stays there untouched; it is also told which text it stands by, so a
    // page laid out another way can show it by that text.

    /** The notes written since the book was opened, until each has been told its text. */
    private val inkNotes = EpubInkNotes()
    private var inkAnchorRest: Job? = null
    private var inkAnchoringSince = 0L
    private var inkIdCount = kotlin.random.Random.nextInt(INK_ID_COUNTS)

    /** A name for a stroke, short and its own among the strokes of a book: the time and a count. */
    private fun newInkId(): String {
        inkIdCount = (inkIdCount + 1) % INK_ID_COUNTS
        return System.currentTimeMillis().toString(36) + inkIdCount.toString(36).padStart(2, '0')
    }

    /**
     * Asks, once the pen has rested, which text the [strokes] just written stand by. Nothing is
     * asked on the pen's own path: the stroke is saved first, as it always was, and learns its
     * text a moment later. [before] is the page as it was, for a fill to find what it was poured into.
     */
    private fun anchorWrittenInk(strokes: List<Any?>, before: List<Any?> = emptyList()) {
        val epub = document as? EpubDocument ?: return
        // Pages of vertical lines, or read right to left, keep their handwriting on its own layout.
        if (epub.vertical || epub.rightToLeft || strokes.isEmpty()) return
        val layout = epubLayout ?: return
        val view = state.value("r.inkProjection") as? InkProjection ?: return
        // The page a turn is bringing is written on before the book says it is there.
        val ahead = epubAheadFile?.takeIf { state.i("r.inkAhead") != 0 }
        val place = if (ahead == null) epub.current ?: return else null
        val screen = if (ahead == null) epubScreen?.takeIf { it.first == place }?.second else epubAhead?.second
        val page = InkNotePage(layout, ahead ?: place?.file ?: return, place, screen, view.width, view.height)
        val now = SystemClock.elapsedRealtime()
        if (!inkNotes.waiting) inkAnchoringSince = now
        for (stroke in strokes) {
            val written = writtenInk(inkId(stroke) ?: continue, parseDemoStroke(stroke as? Map<*, *> ?: continue), now) ?: continue
            val outline = inkFillOutline(before, stroke)?.let(::inkId)
            if (outline == null || !inkNotes.addTo(outline, written)) inkNotes.add(written, page)
        }
        inkAnchorRest?.cancel()
        // A hand that keeps writing is not waited on for ever.
        val rest = if (now - inkAnchoringSince >= INK_ANCHOR_LONGEST_MS) 0L else INK_ANCHOR_REST_MS
        inkAnchorRest = viewModelScope.launch {
            delay(rest)
            anchorWaitingInk()
        }
    }

    /**
     * Asks the page in view at once about every note on it that has no anchor yet. It is called
     * when the pen rests, and before anything that may take the page away (a turn, another layout,
     * closing the book): the question is then in the page's hands before the change is. An answer
     * is taken whenever it comes, also when the page or the book has been left by then.
     */
    private fun anchorWaitingInk() {
        if (!inkNotes.waiting) return
        inkAnchorRest?.cancel()
        inkAnchorRest = null
        val book = readingBook ?: return
        val id = state.i("r.book")
        saveInkAnchors(book, id, inkNotes.takeAnchored())
        val epub = document as? EpubDocument ?: return
        val navigator = epubNavigator ?: return
        val layout = epubLayout ?: return
        // While a turn is under way it cannot be told which page would answer.
        if (state.i("r.inkAhead") != 0) return
        val place = epub.current ?: return
        val screen = epubScreen?.takeIf { it.first == place }?.second ?: return
        val asked = inkNotes.toAsk(layout, place.file, screen)
        if (asked.isEmpty()) return
        val boxes = asked.map { it.box }
        // The reader of a second book ends with its screen; the answer still has to be saved.
        savingScope.launch {
            val answer = withTimeoutOrNull(INK_ANCHOR_WAIT_MS) { runCatching { navigator.evaluateJavascript(epubInkLinesScript(boxes)) }.getOrNull() }
            val found = parseEpubInkLines(epubScriptText(answer))
            var open = false
            val anchors = asked.mapIndexedNotNull { index, note ->
                val lines = found.getOrNull(index)
                if (found.size != asked.size || lines != null && (lines.screen != note.page.screen || !sameViewShape(lines.viewWidth, lines.viewHeight, note.page.viewWidth, note.page.viewHeight))) {
                    // No answer; or one from another screen or a view of another shape, which speaks for other text.
                    inkNotes.unanswered(note)
                    open = true
                    null
                } else inkNotes.answered(note, lines?.let { epubInkAnchorOf(it, note.page.file, boxes[index]) }?.encoded())
            }
            saveInkAnchors(book, id, anchors)
            // The page may only have been busy; it is asked again while it is there.
            if (open && document === epub && inkAnchorRest?.isActive != true) inkAnchorRest = viewModelScope.launch {
                delay(INK_ANCHOR_AGAIN_MS)
                anchorWaitingInk()
            }
        }
    }

    /**
     * Writes [anchors] on their strokes, wherever those are now: on the sheets they are saved on,
     * in the lists the page shows, and in the steps to take back and bring again, which lead to the
     * same strokes. The strokes of a book that has been closed are found where they are saved.
     */
    private fun saveInkAnchors(book: Book, id: Int, anchors: List<InkNoteAnchor>) {
        if (anchors.isEmpty()) return
        if (readingBook?.id != book.id || state.i("r.book") != id || document == null) {
            write {
                val names = anchors.flatMap { it.ids }.toSet()
                for ((slot, raw) in repository.readerAttachments(book, "ink")) {
                    val before = decodeInkFields(raw)
                    if (before.none { inkId(it) in names }) continue
                    repository.saveReaderAttachment(book, "ink", slot, JSONArray(withInkAnchors(before, anchors)).toString())
                }
            }
            return
        }
        val saved = state.savedInkSheets(id).filterKeys { it >= EPUB_INK_LAYOUT_STRIDE }
            .mapNotNull { (sheet, ink) -> withInkAnchors(ink, anchors).takeIf { it !== ink }?.let { sheet to it } }
        val joined = (state.value("r.inkJoined") as? Map<*, *>).orEmpty().mapNotNull { (key, ink) ->
            val list = ink as? List<*> ?: return@mapNotNull null
            if ((key as? String)?.startsWith("$id:") != true) return@mapNotNull null
            withInkAnchors(list, anchors).takeIf { it !== list }?.let { "r.inkJoined.$key" to it }
        }
        for ((path, history) in inkHistories.toMap()) if (path.startsWith("r.ink.$id:") || path.startsWith("r.inkJoined.$id:")) {
            history.rewritten { withInkAnchors(it, anchors) }?.let { inkHistories[path] = it }
        }
        if (saved.isEmpty() && joined.isEmpty()) return
        state = state.update(*(saved.map { (sheet, ink) -> inkPath(id, sheet) to ink } + joined).toTypedArray())
        for ((sheet, ink) in saved) persistInk(book, sheet.toString(), ink)
        // A layout chosen while the page was asked can show these notes from now on; so can any layout come back to.
        refindCarried()
        showCarriedInk()
        if (saved.any { (sheet, _) -> epubInkSheetLayout(sheet) != epubLayout } && carriedChapter()?.placed == false) askInkPlaces(0)
    }

    private fun sameViewShape(width: Float, height: Float, viewWidth: Float, viewHeight: Float): Boolean {
        if (width <= 0f || height <= 0f || viewWidth <= 0f || viewHeight <= 0f) return false
        val shape = width / height
        val shown = viewWidth / viewHeight
        return kotlin.math.abs(shape - shown) <= shown * INK_VIEW_SHAPE_SLACK
    }

    /**
     * The notes of one chapter that were written on other layouts, as the layout in view shows
     * them: the strokes found on the saved sheets, where the page said their text is now, and from
     * the two what each screen of the chapter carries.
     */
    private class CarriedChapter(val layout: Int, val file: String, val position: Int, val found: List<AnchoredInk>, val cut: Boolean) {
        var places: Map<String, EpubAnchorPlace> = emptyMap()
        /** The anchors the page has been asked about; one it did not find has no place, but is not asked for again. */
        var known: Set<String> = emptySet()
        var viewWidth = 0f
        var viewHeight = 0f
        var byScreen: Map<Int, List<CarriedInk>> = emptyMap()
        /** The saved strokes have changed since these were found. */
        var stale = false

        /** Whether the page has said where every note is, as far as it can. */
        val placed: Boolean get() = found.all { it.anchorText in known }

        fun place() {
            byScreen = if (viewWidth > 0f) carriedInkByScreen(found, places, viewWidth, viewHeight) else emptyMap()
        }
    }

    /**
     * The chapters whose carried notes have been worked out, by layout and file. A layout come back
     * to breaks its lines where it did before, so its notes are shown at once where they were.
     */
    private val carriedChapters = mutableMapOf<Pair<Int, String>, CarriedChapter>()
    /** The page has just been laid out anew: where its text is, is believed only when it says so twice. */
    private var inkPlacesUnsettled = false
    private var inkPlacesAsk: Job? = null

    private fun findCarried(layout: Int, file: String, position: Int, kept: CarriedChapter?): CarriedChapter {
        val sheets = state.savedInkSheets(state.i("r.book"))
        val found = anchoredInkElsewhere(sheets, layout, file, position)
        val all = if (found.isEmpty()) found else anchoredInkElsewhere(sheets, layout, file, position, Int.MAX_VALUE)
        return CarriedChapter(layout, file, position, found, cut = all.size > found.size).also {
            // Where the text is does not change with the strokes that stand by it.
            if (kept != null) {
                it.places = kept.places
                it.known = kept.known
                it.viewWidth = kept.viewWidth
                it.viewHeight = kept.viewHeight
                it.place()
            }
        }
    }

    /** The carried notes of the chapter in view; found on the saved sheets the first time it is asked for. */
    private fun carriedChapter(): CarriedChapter? {
        val epub = document as? EpubDocument ?: return null
        if (epub.vertical || epub.rightToLeft) return null
        val layout = epubLayout ?: return null
        val place = epub.current ?: return null
        return carriedChapter(layout, place.file)
    }

    private fun carriedChapter(layout: Int, file: String): CarriedChapter {
        val position = state.i("r.page")
        val kept = carriedChapters[layout to file]
        // A chapter with more notes than a page is asked about takes the ones nearest the page in view.
        if (kept != null && !kept.stale && (!kept.cut || kept.position == position)) return kept
        return findCarried(layout, file, position, kept).also { carriedChapters[layout to file] = it }
    }

    /** The saved strokes changed: every chapter is found again when it is next shown, keeping where its text is. */
    private fun refindCarried() {
        for (chapter in carriedChapters.values) chapter.stale = true
    }

    /** What the page answered about [asked], anchors of the chapter [file] on [layout]. */
    private fun takeInkPlaces(layout: Int, file: String, asked: List<String>, answer: EpubInkPlaces) {
        val chapter = carriedChapter(layout, file)
        val places = placesOf(asked, answer)
        val sameView = answer.viewWidth == chapter.viewWidth && answer.viewHeight == chapter.viewHeight
        chapter.known = if (sameView) chapter.known + asked else asked.toSet()
        // The same places again, but for rounding, are the ones shown already.
        if (sameView && sameInkPlaces(places, chapter.places.filterKeys { it in places || it in asked })) return
        chapter.places = if (sameView) chapter.places - asked.toSet() + places else places
        chapter.viewWidth = answer.viewWidth
        chapter.viewHeight = answer.viewHeight
        chapter.place()
    }

    private fun placesOf(asked: List<String>, answer: EpubInkPlaces): Map<String, EpubAnchorPlace> =
        asked.zip(answer.places).mapNotNull { (text, place) -> place?.let { text to it } }.toMap()

    /** Whether [answer] speaks for the page as it is laid out now, about all of [asked]. */
    private fun settledAnswer(answer: EpubInkPlaces, asked: List<String>): Boolean {
        val view = state.value("r.inkProjection") as? InkProjection ?: return false
        return answer.ready && answer.screen >= 0 && answer.places.size == asked.size &&
            sameViewShape(answer.viewWidth, answer.viewHeight, view.width, view.height)
    }

    /**
     * The answer that came with a page turn. It is shown at once when these notes had no place yet;
     * one that moves notes already shown is asked for again first, and they stay until it is sure.
     */
    private fun takeTurnedInkPlaces(layout: Int, file: String, asked: List<String>, answer: EpubInkPlaces) {
        if (epubLayout != layout) return
        val chapter = carriedChapter(layout, file)
        val moved = chapter.known.isNotEmpty() && !sameInkPlaces(placesOf(asked, answer), chapter.places.filterKeys { it in asked })
        if (inkPlacesUnsettled || moved || !settledAnswer(answer, asked)) {
            // The question put after a new layout is on its way already.
            if (!inkPlacesUnsettled || inkPlacesAsk?.isActive != true) askInkPlaces(0)
        } else takeInkPlaces(layout, file, asked, answer)
    }

    /**
     * Asks the page in view where the notes it carries are, apart from a page turn: after a new
     * layout, or new saved ink. Until it is sure, what is shown stays as it is. After a new layout
     * ([relaid]) or when notes would move, it is sure when the page answers the same twice; and a
     * new layout is looked at once more, for an engine that lays the page out again a moment later.
     */
    private fun askInkPlaces(afterMs: Long, relaid: Boolean = false) {
        inkPlacesAsk?.cancel()
        val epub = document as? EpubDocument ?: return
        if (relaid) inkPlacesUnsettled = true
        inkPlacesAsk = viewModelScope.launch {
            if (afterMs > 0) delay(afterMs)
            var again = inkPlacesUnsettled
            var last: Map<String, EpubAnchorPlace>? = null
            repeat(INK_PLACES_ASKS) { ask ->
                if (document !== epub) return@launch
                val chapter = carriedChapter()?.takeIf { it.found.isNotEmpty() }
                if (chapter == null) {
                    inkPlacesUnsettled = false
                    showCarriedInk()
                    return@launch
                }
                val asked = anchorsAsked(chapter.found)
                val script = epubInkPlacesScript(asked.mapNotNull(::decodeEpubInkAnchor))
                val answer = epubNavigator?.let { withTimeoutOrNull(1_500) { runCatching { it.evaluateJavascript(script) }.getOrNull() } }
                if (document !== epub) return@launch
                val said = parseEpubInkPlaces(epubScriptText(answer))
                    ?.takeIf { settledAnswer(it, asked) && epubLayout == chapter.layout && epub.current?.file == chapter.file }
                val places = said?.let { placesOf(asked, it) }
                if (said == null || places == null) {
                    last = null
                    // Counting its letters takes most chapters a few milliseconds.
                    delay(if (ask < 5) INK_PLACES_SOON_MS else INK_PLACES_AGAIN_MS)
                } else if ((inkPlacesUnsettled || chapter.known.isNotEmpty()) && last?.let { sameInkPlaces(it, places) } != true &&
                    !sameInkPlaces(places, chapter.places.filterKeys { it in asked })
                ) {
                    last = places
                    delay(INK_PLACES_SURE_MS)
                } else {
                    takeInkPlaces(chapter.layout, chapter.file, asked, said)
                    inkPlacesUnsettled = false
                    showCarriedInk()
                    if (!again) return@launch
                    again = false
                    last = null
                    delay(EPUB_SCREENS_RETRY_MS)
                }
            }
            inkPlacesUnsettled = false
        }
    }

    /** The strokes of other layouts that the screen in view, or the one a turn is bringing, carries. */
    private fun carriedShown(): List<Map<String, Any>> {
        val epub = document as? EpubDocument ?: return emptyList()
        val layout = epubLayout ?: return emptyList()
        val ahead = epubAheadFile?.takeIf { state.i("r.inkAhead") != 0 }
        val file: String
        val screen: Int?
        if (ahead != null) {
            file = ahead
            screen = epubAhead?.second
        } else {
            val place = epub.current ?: return emptyList()
            file = place.file
            screen = epubScreen?.takeIf { it.first == place }?.second ?: likelyEpubScreen(layout, place)
        }
        // Nothing is looked for on a turn into a chapter not seen yet; its page is asked when it is there.
        val chapter = carriedChapters[layout to file]?.let { carriedChapter(layout, file) } ?: return emptyList()
        return encodeCarriedInk(chapter.byScreen[screen ?: return emptyList()].orEmpty())
    }

    private fun showCarriedInk() {
        placeEpubPaper()
        val shown = carriedShown()
        if (state.list(CARRIED_INK_PATH) != shown) state = state.update(CARRIED_INK_PATH to shown)
        offerStepElsewhere()
    }

    /** The sheet of this book written on last; after a change of layout the page in view is another. */
    private var lastInkSheet: Int? = null

    /** What was taken back from this page off a sheet of another layout can be brought again from it. */
    private var steppedElsewhere: Pair<String, Int>? = null

    /**
     * The sheet of another layout whose last step the page in view shows: the type was changed after
     * the writing, and what was written is still there to take back.
     */
    private fun sheetToStepBack(id: Int): Int? {
        val sheet = lastInkSheet?.takeIf { it != state.inkSheet() && kotlin.math.abs(it) >= EPUB_INK_LAYOUT_STRIDE } ?: return null
        val path = inkPath(id, sheet)
        val before = inkHistories[path]?.peekUndo() ?: return null
        val shown = state.list(CARRIED_INK_PATH).mapNotNull(::inkId).toSet()
        val now = state.list(path).mapNotNull(::inkId).toSet()
        val then = before.mapNotNull(::inkId).toSet()
        return sheet.takeIf { (now - then).any { it in shown } }
    }

    /** The pen bar's undo and redo, for a page with no steps of its own that shows writing from another layout. */
    private fun offerStepElsewhere() {
        if (document !is EpubDocument) return
        val id = state.i("r.book")
        val path = inkPath(id, state.inkSheet())
        val own = inkHistories[path]
        val undo = own?.canUndo == true || carriedErased[path]?.isNotEmpty() == true || sheetToStepBack(id) != null
        val redo = own?.canRedo == true || steppedElsewhere?.let { it.first == path && inkHistories[inkPath(id, it.second)]?.canRedo == true } == true
        if (state.b("r.inkHistory.$path.undo") != undo || state.b("r.inkHistory.$path.redo") != redo) {
            state = state.update("r.inkHistory.$path.undo" to undo, "r.inkHistory.$path.redo" to redo)
        }
    }

    /** Takes a step on the sheet the writing in view is saved on, one of another layout. Returns whether there was one. */
    private fun stepElsewhere(book: Book, id: Int, command: String): Boolean {
        if (document !is EpubDocument) return false
        val here = inkPath(id, state.inkSheet())
        val sheet = if (command == "undo") sheetToStepBack(id) else steppedElsewhere?.takeIf { it.first == here }?.second
        val path = inkPath(id, sheet ?: return false)
        val history = inkHistories[path] ?: return false
        val before = state.list(path)
        val next = (if (command == "undo") history.undo(before) else history.redo(before)) ?: return false
        state = state.update(
            path to next, "r.pen.surface" to "page",
            "r.inkHistory.$path.undo" to history.canUndo, "r.inkHistory.$path.redo" to history.canRedo,
        )
        steppedElsewhere = here to sheet
        persistInk(book, sheet.toString(), next)
        refindCarried()
        showCarriedInk()
        return true
    }

    /** Strokes erased from a page that only carried them: the sheets they were on, as they were and as they became. */
    private class CarriedErase(val steps: Int, val ids: Set<String>, val before: Map<Int, List<Any?>>, val after: Map<Int, List<Any?>>)

    /** Such erasures by the list the page showed, in order, each with the number of that list's own steps before it. */
    private val carriedErased = mutableMapOf<String, ArrayDeque<CarriedErase>>()

    /** Takes the carried strokes the eraser touched in [payload] off the sheets they are saved on. */
    private fun eraseCarriedAt(payload: String, mode: String): Boolean {
        val shown = state.list(CARRIED_INK_PATH)
        if (shown.isEmpty()) return false
        val (left, changed) = applyEraseInkAtPayload(shown, payload, mode)
        if (!changed) return false
        // On another layout a stroke goes whole: the ones no longer in the list as they were are the ones touched.
        val kept = left.mapNotNull(::inkId).toSet()
        return eraseCarried(shown.mapNotNull(::inkId).filterNot { it in kept }.toSet())
    }

    /**
     * Erases the strokes named in [ids] from the sheets of other layouts they are saved on. Only a
     * sheet that held one of them is written again; every other stroke on it stays as it was.
     */
    private fun eraseCarried(ids: Set<String>): Boolean {
        if (ids.isEmpty()) return false
        val book = readingBook ?: return false
        val id = state.i("r.book")
        val sheets = state.savedInkSheets(id)
        val after = eraseInkById(sheets.filterKeys { it >= EPUB_INK_LAYOUT_STRIDE }, ids)
        if (after.isEmpty()) return false
        for ((sheet, ink) in after) writeSavedSheet(book, id, sheet, ink)
        val path = inkPath(id, state.inkSheet())
        val history = inkHistories.getOrPut(path) { InkEditHistory() }
        carriedErased.getOrPut(path) { ArrayDeque() }.addLast(CarriedErase(history.undoSteps, ids, after.keys.associateWith { sheets.getValue(it) }, after))
        state = state.update("r.pen.surface" to "page", "r.inkHistory.$path.undo" to true)
        refindCarried()
        showCarriedInk()
        return true
    }

    private fun writeSavedSheet(book: Book, id: Int, sheet: Int, ink: List<Any?>) {
        val path = inkPath(id, sheet)
        // The steps taken on this sheet while it was shown no longer lead back to what it holds.
        inkHistories.remove(path)
        state = state.update(path to ink, "r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false)
        persistInk(book, sheet.toString(), ink)
    }

    /** Takes back the last erasure of carried strokes, when no later step of the page's own list stands before it. */
    private fun undoCarriedErase(path: String, history: InkEditHistory<Any?>): Boolean {
        val steps = carriedErased[path] ?: return false
        val last = steps.lastOrNull()?.takeIf { it.steps >= history.undoSteps } ?: return false
        val book = readingBook ?: return false
        steps.removeLast()
        val id = state.i("r.book")
        for ((sheet, before) in last.before) {
            val now = state.list(inkPath(id, sheet))
            // A sheet changed since gets its strokes back after what it holds now.
            val back = if (now == last.after[sheet]) before
            else now + before.filter { stroke -> inkId(stroke)?.let { it in last.ids } == true && now.none { other -> inkId(other) == inkId(stroke) } }
            writeSavedSheet(book, id, sheet, back)
        }
        state = state.update("r.inkHistory.$path.undo" to (history.canUndo || steps.isNotEmpty()))
        refindCarried()
        showCarriedInk()
        return true
    }

    private fun forgetCarriedInk() {
        inkAnchorRest?.cancel()
        inkAnchorRest = null
        inkNotes.clear()
        inkPlacesAsk?.cancel()
        inkPlacesAsk = null
        inkPlacesUnsettled = false
        carriedChapters.clear()
        carriedErased.clear()
        lastInkSheet = null
        steppedElsewhere = null
        epubAheadFile = null
    }

    private fun persistInk(book: Book, slot: String, strokes: List<Any?>) {
        val joined = slot.toIntOrNull()?.takeIf { it < 0 }
        if (joined != null) {
            persistJoinedInk(book, joined, strokes)
            return
        }
        val key = "${book.id}:$slot"
        val turn = ++inkWrites
        inkWritten[key] = turn
        write {
            val encoded = withContext(Dispatchers.IO) { strokes.takeIf { it.isNotEmpty() }?.let { JSONArray(it).toString() } }
            repository.saveReaderAttachment(book, "ink", slot, encoded)
            inkSaved[key] = turn
        }
    }

    /**
     * A joined sheet is not saved itself: its [strokes] go back to the two sheets they came from,
     * the shared ones to the sheet of the position and the rest to the screen's own. Only a sheet
     * that changed is written, so ink that was not touched stays on disk as it was.
     */
    private fun persistJoinedInk(book: Book, joined: Int, strokes: List<Any?>) {
        val id = state.i("r.book")
        val own = -joined
        val sheets = if (isEpubInkWaitingSheet(own)) {
            // The page had not answered yet: three sheets were shown as one, and each goes back to its own.
            val guess = state.i("r.inkGuess").takeIf { it > 0 }
            val (sharedInk, guessInk, written) = epubInkAfterEdit(strokes, guess != null)
            listOfNotNull(epubInkSharedSheet(own) to sharedInk, guess?.let { it to guessInk.orEmpty() }, own to written)
        } else {
            val (sharedInk, ownInk) = splitInkSheets(strokes)
            listOf(epubInkSharedSheet(own) to sharedInk, own to ownInk)
        }
        for ((sheet, ink) in sheets) {
            val path = inkPath(id, sheet)
            // An eraser that cut one stroke wrote the whole list out anew: a sheet whose strokes are the same is left alone.
            if (sameInk(state.list(path), ink)) continue
            // The steps taken on this sheet while it was shown alone no longer lead back to what it holds.
            inkHistories.remove(path)
            state = state.update(path to ink, "r.inkHistory.$path.undo" to false, "r.inkHistory.$path.redo" to false)
            persistInk(book, sheet.toString(), ink)
        }
    }

    private fun openInk(slot: String) {
        if (document == null) return
        if (slot == "notebook") {
            // An old bookmark to the drawing split now opens the book's own notebook beside it.
            state = state.update(
                "r.split" to "text", "r.scrap.highlights" to false, "r.pen.on" to false,
                "r.menu" to false, "r.panel" to null,
            )
            openBookNotebookBeside()
            return
        }
        val pdf = document as? FixedPageDocument ?: return
        val page = slot.toIntOrNull()?.takeIf { it in 1..pdf.timeline.pages } ?: return
        navigate("jump:$page")
        textFocus = null
        state = state.update(
            "r.pdf.layout" to "page", "r.pdf.zoom" to "fit", "r.pdf.column" to 0, "r.pdf.grid" to 1,
            "r.pdf.panX" to 0, "r.pdf.panY" to 0, "r.menu" to false, "r.panel" to null,
        )
    }

    private fun changeNotebook(action: String, text: String) {
        val book = readingBook ?: return
        state = state.reduce(action)
        pendingNotebook = book to text
        notebookTimer?.cancel()
        notebookTimer = viewModelScope.launch {
            delay(600)
            flushNotebook()
        }
    }

    private fun flushNotebook() {
        notebookTimer?.cancel()
        notebookTimer = null
        val (book, text) = pendingNotebook ?: return
        pendingNotebook = null
        write { repository.saveReaderAttachment(book, "notebook", "text", text.takeUnless(String::isEmpty)) }
    }

    fun flushReaderEdits() {
        anchorWaitingInk()
        beside?.flushReaderEdits()
        notebookBeside?.flushReaderEdits()
        flushPosition()
        flushNotebook()
        flushCoverage()
        scrapbook.flush()
    }

    private fun updateCoverage() {
        val visible = readerForeground && state.s("screen") == "reader" && !state.b("r.menu") && !state.b("r.finished") &&
            state.i("r.pdf.grid") <= 1 && state.s("r.tool.mode").isEmpty() && bookMap == null && pdfOcr == null
        val text = pdfText
        val range = if (text == null) displayedCoverage
        else (text.page - 1 until text.page).takeIf { text.content?.text?.isNotBlank() == true }
        coverage.show(range.takeIf { visible }, SystemClock.elapsedRealtime())
        flushCoverage(force = false)
    }

    private fun flushCoverage(force: Boolean = true) {
        val book = readingBook ?: return
        val now = SystemClock.elapsedRealtime()
        if (force) coverage.settle(now)
        val changes = coverage.changes(now, force) ?: return
        write { repository.addReadingCoverage(book, changes) }
    }

    private fun movePdf(payload: String) {
        val rendered = currentPdf()?.frame ?: return
        val delta = payload.removePrefix("pan:").split(':')
        val x = delta.getOrNull(0)?.toFloatOrNull() ?: return
        val y = delta.getOrNull(1)?.toFloatOrNull() ?: return
        state = state.update(
            "r.pdf.panX" to (state.i("r.pdf.panX").coerceIn(0, rendered.maxPanX) - x.roundToInt()).coerceIn(0, rendered.maxPanX),
            "r.pdf.panY" to (state.i("r.pdf.panY").coerceIn(0, rendered.maxPanY) - y.roundToInt()).coerceIn(0, rendered.maxPanY),
        )
    }

    private fun currentPdf(includePan: Boolean = false): ShownPdf? {
        val shown = shownPdf ?: return null
        val viewport = shown.viewport
        val requested = state.pdfViewport(viewport.width, viewport.height)
        val target = if (includePan) requested else requested.copy(panX = viewport.panX, panY = viewport.panY)
        return shown.takeIf { viewport == target }
    }

    private fun reduce(action: String) {
        val before = state
        val next = before.reduce(action)
        // A book finished by leaving it closes first, and is left from there.
        if (finishBook(before.moveOf(action, next)) && closeFinishedBook(by = action)) return
        state = next
        // Saving the profile, a new photo or a removed one is a whole-profile write for the sync;
        // the time is taken here, where the wall clock lives, not in the shared reducer.
        if (action == "profileSave") state = state.update("profile.updatedAt" to System.currentTimeMillis())
        if (before.b("r.menuHint") && state.b("r.menu")) {
            preferences.edit { putBoolean("readerMenuSeen", true) }
            state = state.update("r.menuHint" to false)
        }
        updatePinnedFilters(before)
        // "Try again" on a statistics page that could not be read reads it once more.
        if (action == "statsRetry" && state.s("screen") == "stats") loadReadingStats()
        if (before.s("screen") != state.s("screen")) {
            updateReadingSession()
            if (state.s("screen") == "stats" || state.s("screen") == "profile") loadReadingStats()
            else if (before.s("screen") == "stats" || before.s("screen") == "profile") statsLoad?.cancel()
        }
        // A phone's page of everything else says how long was read today.
        fun UiState.onMorePage() = s("screen") == "library" && s("sheet") == "home"
        if (state.onMorePage() && !before.onMorePage()) {
            statsLoad?.cancel()
            loadReadingStats(keep = true)
        }
        if (state.s("r.split") == "translate" && before.i("r.page") != state.i("r.page")) {
            translateCurrentPage()
        }
        if (before.s("r.search.status") == "busy" &&
            (!state.b("r.menu") || state.s("r.panel") != "toc" || state.s("r.toc") != "find" ||
                state.s("r.find") != before.s("r.find"))) {
            searchJob?.cancel()
            state = state.update("r.search.status" to "")
        }
        if (before.b("r.tts") && !state.b("r.tts")) stopSpeech()
        if (before.s("r.split").isNotEmpty() && state.s("r.split").isEmpty()) {
            state = state.update("r.pen.on" to false)
            flushNotebook()
        }
        if (before.s("r.pdf.layout") != state.s("r.pdf.layout") || before.b("r.pdf.splitRtl") != state.b("r.pdf.splitRtl")) {
            state = state.update("r.pdf.column" to 0, "r.pdf.panX" to 0, "r.pdf.panY" to 0)
            if (state.s("r.pdf.layout") == "reflow" && state.b("r.pen.on")) {
                state = state.update("r.pen.on" to false, "r.pen.sub" to null)
            }
        }
        if (document is PdfDocument) {
            if (state.s("r.pdf.layout") == "reflow" && state.i("r.pdf.grid") <= 1) {
                if (before.s("r.pdf.layout") != "reflow" || before.i("r.page") != state.i("r.page") || before.i("r.pdf.grid") != state.i("r.pdf.grid")) {
                    loadPdfReflow()
                }
            } else if (pdfReflow != null) {
                closePdfReflow()
            }
        }
        if (before.s("screen") != state.s("screen") && state.s("screen") in listOf("library", "search") && readingBook != null) {
            closeDocument()
            write { repository.load() }
        }
        updateCatalogNotes(before)
        if (before.s(TEXT_ENCODING_KEY, "UTF-8") != state.s(TEXT_ENCODING_KEY, "UTF-8")) {
            val chosen = state.s(TEXT_ENCODING_KEY, "UTF-8")
            val textBook = readingBook?.takeIf { it.format == BookFormat.TXT }
            preferences.edit { putString(textBook?.let(::typographyPrefix).orEmpty() + TEXT_ENCODING_KEY, chosen) }
            reloadTxtEncoding(chosen)
        }
        val flowBook = readingBook?.takeIf {
            it.format.isReflowable
        }
        if (flowBook != null) {
            if (before.s("r.flow") != state.s("r.flow")) turnEpubFlow(flowBook)
            if (before.s("r.scope") != state.s("r.scope")) loadTypography(flowBook.takeIf { state.s("r.scope") == "book" })
            else if (action.startsWith("theme:")) saveTypography(flowBook, epubAppearanceDefaults.keys)
            else {
                val changes = epubAppearanceDefaults.keys.filter { before.value(it) != state.value(it) }.toMutableList()
                if (changes.any { it in EPUB_PRESET_KEYS } && state.s("r.theme").isNotEmpty()) {
                    state = state.update("r.theme" to "")
                    changes += "r.theme"
                }
                if (changes.isNotEmpty()) saveTypography(flowBook, changes)
            }
        } else {
            val globalChanges = epubAppearanceDefaults.keys.filter { before.value(it) != state.value(it) }
            if (globalChanges.isNotEmpty()) preferences.edit {
                for (key in globalChanges) putString(key, state.value(key).toString())
                putLong(SETTINGS_CHANGED_AT, System.currentTimeMillis())
            }
        }
        if (action.startsWith("themeSave:") || action.startsWith("themeRename:") || action.startsWith("themeReset:") || action.startsWith("theme:custom:")) {
            persistCustomThemes()
        }
        if (before.b("opt.autoScan") != state.b("opt.autoScan")) {
            repository.savePreferences(repository.preferences().copy(autoScanFolders = state.b("opt.autoScan")))
        }
        readingBook?.takeIf {
            it.format.isFixedLayout
        }?.let { pdfAppearance.remember(it.id, before, state) }
        if (before.s("r.pdf.turn") != state.s("r.pdf.turn")) state = state.update("r.rtl" to rightToLeft(document))
        val stored = listOf("hand", "zp", "zones", "ownZones", "profile.name", "profile.bio", "profile.genres", "profile.current", "profile.accent", "profile.photo", "profile.photoRev", "profile.updatedAt", "profile.photoRemoved", "opt.volKeys", "opt.invKeys", "opt.exitConfirm", "opt.sentence", "opt.exp", "opt.expFolder", "opt.expChapter", "opt.expTime", "opt.expPage", "opt.awake", "opt.sleep", "opt.reduceMotion", "opt.eink", "r.turnAnim",
            "labels", "color", "r.status", "r.statusClock", "r.night", "r.bg", "r.bgBeforeNight", "lib.view", "lib.sort", "lib.asc", "lib.elsewhereHidden", "notes.sort", "notes.opened", "notes.day", "opt.dayHighlight", "r.hlc",
            "r.rf.mode", "r.rf.every", "r.adv", "r.quick", "r.qb", "r.qbStyle", "r.qbSize", "r.fab.x", "r.fab.y", io.github.zaryob.fumiha.reader.FLOW_SCREEN_DIRECTION,
            "r.splitRatio", "r.splitSwap", "r.splitStyle", io.github.zaryob.fumiha.state.SPLIT_FORM, "r.pen.dock", "r.pen.palm", "r.pen.scribbleErase", "r.pen.circleHighlight", "r.pen.w", "r.pen.color", "r.pen.slot", "r.pen.slotCount", "r.pen.shape", "r.pen.dash", "r.speed") + readerPenPresetKeys
        val changed = stored.filter { before.value(it) != state.value(it) && (it != "notes.opened" || leader == null) }
        if (changed.isNotEmpty()) preferences.edit().apply {
            for (key in changed) when (val value = state.value(key)) {
                null -> remove(key)
                is String -> putString(key, value)
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                // A wall clock time does not fit a Float: its last digits are what a merge compares.
                is Long -> putLong(key, value)
                is Number -> putFloat(key, value.toFloat())
                is List<*> -> putString(key, JSONArray(value).toString())
            }
        }.apply()
    }

    /** The hosting window's narrow side, once a platform root has measured it. */
    private var windowSmallestWidthDp: Int? = null

    /** Whether the window currently leaves room for the reader's three panels between its folds. */
    private var windowShowsThreePanels: Boolean = false

    /** Called from the composition when the window size changes; the fallback covers first load. */
    fun noteWindowLayout(widthDp: Int, heightDp: Int, threePanels: Boolean = false) {
        windowSmallestWidthDp = minOf(widthDp, heightDp)
        windowShowsThreePanels = threePanels
        beside?.noteWindowLayout(widthDp, heightDp)
    }

    /**
     * Whether the notebook already stands in the third panel beside an open comparison. The
     * window folds in three, so the reader shows the book, the second book and the notebook at
     * once; asking for the notebook then has nothing to open and must leave the comparison where
     * it is. On a flat or one-hinge window this is false and today's behaviour stands.
     */
    private val notebookBesideComparison: Boolean
        get() = notebookStaysBesideComparison(state.s("r.split"), windowShowsThreePanels)

    private fun isPhoneScreen(): Boolean =
        (windowSmallestWidthDp ?: getApplication<Application>().resources.configuration.smallestScreenWidthDp) < 600

    private fun loadTypography(book: Book?) {
        val prefix = book?.let(::typographyPrefix)
        val defaults = epubAppearanceDefaults(isPhoneScreen())
        state = state.update(*defaults.map { (key, default) ->
            val global = preferences.getString(key, null)
            val raw = prefix?.let { preferences.getString(it + key, global) } ?: global
            key to when (default) {
                is Double -> raw?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: default
                is Boolean -> raw?.toBooleanStrictOrNull() ?: default
                else -> raw ?: default
            }
        }.toTypedArray())
    }

    private fun saveTypography(book: Book, keys: Collection<String>) {
        val prefix = if (state.s("r.scope") == "book") typographyPrefix(book) else ""
        preferences.edit {
            for (key in keys) putString(prefix + key, state.value(key).toString())
            if (prefix.isEmpty()) putLong(SETTINGS_CHANGED_AT, System.currentTimeMillis())
        }
    }

    // A book sent to, or taken from, a nearby device on the same Wi-Fi; see NearbyShare.
    private var nearbySender: NearbyShare.Sender? = null

    fun startNearbySend(book: Book, uri: Uri, allowHotspot: Boolean = false) {
        stopNearbySend()
        val app = getApplication<Application>()
        val header = org.json.JSONObject()
            .put("v", 1)
            .put("name", book.filename)
            .put("format", book.format.name)
            .put("size", book.size)
            .put("title", book.title)
            .put("author", book.author)
        val sender = NearbyShare.Sender(app, header, open = {
            app.contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot read the book")
        }, onSent = {
            viewModelScope.launch { state = state.update("share.sent" to state.i("share.sent") + 1) }
        })
        // Known as the sender before it has started, so that another sending begun meanwhile stops it.
        nearbySender = sender
        viewModelScope.launch {
            val link = withContext(Dispatchers.IO) { runCatching { sender.start(allowHotspot) }.getOrNull() }
            if (nearbySender !== sender) {
                withContext(Dispatchers.IO) { sender.stop() }
                return@launch
            }
            if (link == null) {
                nearbySender = null
                report(app.getString(R.string.nearby_no_wifi))
                return@launch
            }
            state = state.update(
                "share.link" to link, "share.title" to book.title, "share.sent" to 0, "sheet" to "",
                "share.hotspot" to link.contains("&w="),
            )
        }
    }

    fun stopNearbySend() {
        nearbySender?.let { sender -> viewModelScope.launch(Dispatchers.IO) { sender.stop() } }
        nearbySender = null
        state = state.update("share.link" to "", "share.title" to "", "share.sent" to 0)
    }

    private var nearbyOffer: NearbyShare.Link? = null

    /**
     * A link that offers a book. Any page or app can open one, so nothing is fetched yet: a link
     * that points away from this network is turned down, and for the rest the reader asks first.
     */
    fun receiveNearby(uri: Uri) {
        val link = NearbyShare.parse(uri) ?: return
        if (!isNearbyAddress(link.host)) {
            report(getApplication<Application>().getString(R.string.nearby_not_nearby))
            return
        }
        nearbyOffer = link
        state = state.update("receive.host" to link.host, "receive.device" to link.device)
    }

    private fun refuseNearby() {
        nearbyOffer = null
        state = state.update("receive.host" to "", "receive.device" to "")
    }

    private fun takeNearby() {
        val link = nearbyOffer ?: return refuseNearby()
        refuseNearby()
        fileWork?.cancel()
        fileWork = viewModelScope.launch {
            val app = getApplication<Application>()
            report(app.getString(R.string.nearby_receiving))
            try {
                val book = NearbyShare.Receiver(app, link).use { receiver ->
                    val header = withContext(Dispatchers.IO) { receiver.open() }
                    repository.importNearbyBook(header) { out -> receiver.copyTo(out, header.optLong("size", -1L)) }
                }
                updateCatalog(repository.library.value, loading = false)
                report(null)
                // The book has come either way; it is opened when the library already shows it.
                uiIds[book.id]?.let { id -> open(book, id) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.nearby_receive_failed))
            }
        }
    }

    // Drive sync: the reading settings, places, marks and notebooks; see DriveSync.
    private val drive by lazy { DriveSync(getApplication()) }

    /** Whether the sync question is put in this run; see [io.github.zaryob.fumiha.library.SyncOfferGate]. */
    val syncOfferGate = io.github.zaryob.fumiha.library.SyncOfferGate()

    init {
        // Known before the first frame, so the question comes with the library or waits for the next launch.
        syncOfferGate.canOffer(
            drive = drive.available && !drive.connected && !preferences.getBoolean(SYNC_OFFERED, false),
            icloud = false,
        )
    }

    private var driveWork: Job? = null

    val driveConnected: Boolean get() = drive.connected

    fun driveSignInUri(): Uri = drive.signInUri()

    fun isDriveAnswer(uri: Uri?): Boolean = drive.isSignInAnswer(uri)

    fun finishDriveSignIn(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val signedIn = withContext(Dispatchers.IO) { runCatching { drive.finishSignIn(uri) }.getOrDefault(false) }
            if (!signedIn) report(app.getString(R.string.sync_drive_failed), failed = true)
            showDriveState()
            if (signedIn) syncDrive(quiet = false)
        }
    }

    /** Syncs now; [quiet] for the automatic syncs on opening and leaving, which say nothing unless asked. */
    fun syncDrive(quiet: Boolean, leaving: Boolean = false) {
        if (!drive.connected || driveWork?.isActive == true) return
        val gap = if (leaving) DRIVE_LEAVING_GAP_MS else DRIVE_QUIET_GAP_MS
        if (quiet && System.currentTimeMillis() - drive.lastSync < gap) return
        flushReaderEdits()
        val app = getApplication<Application>()
        driveWork = viewModelScope.launch {
            if (!quiet) report(app.getString(R.string.sync_drive_working))
            try {
                lastWrite?.join()
                scrapbook.awaitWrites()
                notebookBeside?.scrapbook?.awaitWrites()
                val settings = epubAppearanceDefaults.keys.mapNotNull { key -> preferences.getString(key, null)?.let { key to it } }.toMap()
                val settingsAt = preferences.getLong(SETTINGS_CHANGED_AT, 0L)
                val profile = withContext(Dispatchers.IO) { localSyncProfile() }
                val result = repository.syncDrive(drive, settings, settingsAt, profile)
                val merged = result.merged
                // The profile saved later on another device takes this one's place, photo and all.
                merged.profile?.takeIf { it != profile }?.let(::applySyncedProfile)
                if (merged.settingsAt > settingsAt) {
                    preferences.edit {
                        for ((key, value) in merged.settings) if (key in epubAppearanceDefaults) putString(key, value)
                        putLong(SETTINGS_CHANGED_AT, merged.settingsAt)
                    }
                    loadTypography(readingBook?.takeIf { state.s("r.scope") == "book" })
                }
                // Only what the sync changed is read again, after this device's own pending edits are in.
                if (readingBook?.id in result.touchedBooks) {
                    flushReaderEdits()
                    lastWrite?.join()
                    inkHistories.clear()
                    refreshOpenBookAttachments()
                }
                if (result.touchedNotebooks) refreshStudyNotebooks(reload = true)
                // The time read on the other devices has come with it.
                if (state.s("screen") == "stats" || state.s("screen") == "profile") loadReadingStats()
                if (!quiet) report(app.getString(R.string.sync_drive_done))
                // A sync that has just worked has nothing left to say in the settings.
                if (state.s("sync.lastError").isNotEmpty()) state = state.update("sync.lastError" to "")
            } catch (error: CancellationException) {
                throw error
            } catch (_: SyncUnreadableException) {
                // Said even on the quiet syncs: this one cannot sync until it is updated.
                val message = app.getString(R.string.sync_drive_unreadable)
                state = state.update("sync.lastError" to message)
                report(message, failed = true)
            } catch (_: Exception) {
                // A quiet sync says nothing on the page, but what it ran into waits in the settings.
                val message = app.getString(R.string.sync_drive_failed)
                state = state.update("sync.lastError" to message)
                if (!quiet) report(message, failed = true)
            }
            showDriveState()
        }
    }

    fun forgetDrive() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            driveWork?.cancelAndJoin()
            withContext(Dispatchers.IO) { drive.disconnectAndDelete() }
            report(app.getString(R.string.sync_drive_forgotten))
            showDriveState()
        }
    }

    /**
     * What Back closes now, with what only this model knows: whether the notebook beside the book
     * has its pen out, and whether the sync question is showing over the library.
     */
    /** Whether Back would leave the open book and nothing else. */
    fun backLeavesBook(): Boolean = pdfOcr == null && pdfText == null && bookMap == null && state.backLeavesBook(backLayer())

    fun backLayer(): BackLayer = state.backLayer(
        notebookPen = state.s("r.split") == "text" && (scrapbook.mode == "pen" || scrapbook.penBarOpen),
        syncOffer = syncOfferGate.showing != null,
    )

    /** The question about syncing is asked once; answering it either way settles it. */
    fun settleSyncOffer() {
        preferences.edit().putBoolean(SYNC_OFFERED, true).apply()
        syncOfferGate.settle()
        showDriveState()
    }

    private fun showDriveState() {
        val last = drive.lastSync
        state = state.update(
            "sync.available" to drive.available,
            "sync.connected" to drive.connected,
            "sync.last" to if (last > 0L) java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(last)) else "",
        )
    }

    private fun saveDefaultAppearance() {
        val book = readingBook?.takeIf {
            it.format.isReflowable
        } ?: return
        preferences.edit {
            for (key in epubAppearanceDefaults.keys) putString(key, state.value(key).toString())
        }
        report(getApplication<Application>().getString(R.string.tools_appearance_default_saved))
    }

    private fun resetBookAppearance() {
        val book = readingBook?.takeIf {
            it.format.isReflowable
        } ?: return
        val prefix = typographyPrefix(book)
        preferences.edit { epubAppearanceDefaults.keys.forEach { remove(prefix + it) } }
        state = state.update("r.scope" to "all")
        loadTypography(null)
    }

    private fun reloadTxtEncoding(encoding: String) {
        val active = document as? PagedTextDocument ?: return
        if (active.format != BookFormat.TXT || active.initialEncoding == encoding) return
        viewModelScope.launch {
            val reloaded = withContext(Dispatchers.IO) { active.reloadEncoding(encoding) } ?: return@launch
            if (document !== active) return@launch
            val oldPage = state.i("r.page", 1)
            val oldOffset = pagedVisualPages?.getOrNull(oldPage - 1)?.first ?: 0
            pendingPagedCharOffset = oldOffset.coerceAtMost((reloaded.fullText.length - 1).coerceAtLeast(0))
            pagedVisualPages = null
            document = reloaded
            state = state.withDocument(reloaded.timeline).update("r.search.results" to emptyList<ReaderResult>(), "r.search.status" to "")
        }
    }

    private fun resetPdfAppearance() {
        if (document !is FixedPageDocument) return
        val book = readingBook ?: return
        pdfAppearance.reset(book.id)
        val isPdf = book.format == BookFormat.PDF
        val phone = isPhoneScreen()
        val hasFolder = pdfAppearance.hasFolder(pdfFolder)
        state = pdfAppearance.restore(state, folder = pdfFolder, defaultLayout = defaultPdfLayout(isPdf, phone))
            .update(
                "r.pdf.zoom" to defaultPdfZoom(isPdf, phone, hasFolder),
                "r.pdf.column" to 0, "r.pdf.panX" to 0, "r.pdf.panY" to 0, "r.pdf.confirmReset" to null,
            )
        state = state.update("r.rtl" to rightToLeft(document))
        savePdfPosition(PdfReadingPosition.atPageStart(state.pdfViewport(1, 1)))
    }

    private fun savePdfFolderAppearance() {
        val folder = pdfFolder ?: return
        if (document !is FixedPageDocument) return
        pdfAppearance.saveFolder(folder, state)
        state = state.update("r.pdf.folderProfile" to true)
    }

    private fun resetPdfFolderAppearance() {
        val folder = pdfFolder ?: return
        if (document !is FixedPageDocument) return
        val book = readingBook ?: return
        val layout = state.s("r.pdf.layout")
        pdfAppearance.resetFolder(folder)
        state = pdfAppearance.restore(state, book.id).update("r.pdf.folderProfile" to false, "r.pdf.confirmReset" to null)
        state = state.update("r.rtl" to rightToLeft(document))
        if (state.s("r.pdf.layout") == layout) return
        state = state.update("r.pdf.column" to 0, "r.pdf.panX" to 0, "r.pdf.panY" to 0)
        savePdfPosition(PdfReadingPosition.atPageStart(state.pdfViewport(1, 1)))
    }

    private fun typographyPrefix(book: Book) = "${book.id.digest()}:"

    /** Whether the next page of [open] lies to the left: the reader's own choice for it, or else what the book says. */
    private fun rightToLeft(open: ReadingDocument?) = when (open) {
        is EpubDocument -> open.rightToLeft
        is FixedPageDocument -> when (state.s("r.pdf.turn")) {
            "rtl" -> true
            "ltr" -> false
            else -> open.rightToLeft
        }
        else -> false
    }

    /** Lays the open book in vertical lines or in rows as the reader just chose, and remembers it. */
    private fun turnEpubFlow(book: Book) {
        val flow = state.s("r.flow", "auto")
        preferences.edit { putString(typographyPrefix(book) + EPUB_FLOW_KEY, flow) }
        val epub = document as? EpubDocument ?: return
        val place = epub.current
        // Set before the page is drawn again: its layout is read from the document.
        epub.flow = flow
        state = state.update("r.rtl" to epub.rightToLeft)
        verticalReveal?.cancel()
        val navigator = epubNavigator
        if (navigator == null || place == null) return
        // The EPUB engine loads the chapters afresh for the new layout, and only then can the place be found.
        verticalReveal = viewModelScope.launch {
            delay(EPUB_FLOW_SETTLE_MS)
            settleEpubPlace(navigator, epub, place)
        }
    }

    private fun persistCustomThemes() {
        preferences.edit {
            for (slot in 0 until io.github.zaryob.fumiha.state.CUSTOM_THEME_COUNT) {
                val theme = state.customTheme(slot)
                val obj = JSONObject().apply {
                    put("name", theme.name)
                    put("saved", theme.saved)
                    val vals = JSONObject()
                    theme.values.forEach { (k, v) -> if (v != null) vals.put(k, v) }
                    put("values", vals)
                }
                putString("r.customThemes.$slot", obj.toString())
            }
        }
    }

    private fun restoreCustomThemes(): Array<Pair<String, Any?>> = buildList {
        for (slot in 0 until io.github.zaryob.fumiha.state.CUSTOM_THEME_COUNT) {
            val raw = preferences.getString("r.customThemes.$slot", null) ?: continue
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: continue
            val name = obj.optString("name").ifBlank { if (slot == 0) "Özel 1" else "Özel 2" }
            val saved = obj.optBoolean("saved", false)
            val valsObj = obj.optJSONObject("values")
            val vals = buildMap<String, Any?> {
                if (valsObj != null) {
                    valsObj.keys().forEach { k -> put(k, valsObj.opt(k)) }
                }
            }
            add("r.customThemes.$slot.name" to name)
            add("r.customThemes.$slot.saved" to saved)
            add("r.customThemes.$slot.values" to vals)
        }
    }.toTypedArray()

    private fun restoreSettings(): io.github.zaryob.fumiha.state.UiState {
        val defaults = initialCatalogState()
        val hand = preferences.getString("hand", "right")
        val preset = preferences.getString("zp", "classic")
        fun savedZones(key: String) = preferences.getString(key, null)?.let { raw ->
            runCatching { JSONArray(raw).let { array -> List(array.length()) { array.getString(it) } } }.getOrNull()
        }
        val tools = preferences.getString("r.qb", null)?.let { raw ->
            runCatching { JSONArray(raw).let { array -> List(array.length()) { array.optString(it) } } }.getOrNull()
        }
        val profileGenres = preferences.getString("profile.genres", null)?.let { raw ->
            runCatching { JSONArray(raw).let { array -> List(array.length()) { array.optString(it) } } }.getOrNull()
        }
        val phone = isPhoneScreen()
        val globalTypography = epubAppearanceDefaults(phone).map { (key, default) ->
            val raw = preferences.getString(key, null)
            key to when (default) {
                is Double -> raw?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: default
                is Boolean -> raw?.toBooleanStrictOrNull() ?: default
                else -> raw ?: default
            }
        }.toTypedArray()
        val colorOverride = if (preferences.contains("color")) arrayOf("color" to preferences.getBoolean("color", false)) else emptyArray()
        return restorePinnedFilters(pdfAppearance.restore(defaults).update(
            *globalTypography,
            *colorOverride,
            "dev.mono" to BooxDisplay.monochrome(),
            *readerPenPresetKeys.map { key -> key to preferences.all[key] }.toTypedArray(),
            "r.pen.slotCount" to preferences.getInt("r.pen.slotCount", io.github.zaryob.fumiha.state.PEN_SLOT_DEFAULT)
                .coerceIn(io.github.zaryob.fumiha.state.PEN_SLOT_MIN, io.github.zaryob.fumiha.state.PEN_SLOT_MAX),
            "r.pen.slot" to preferences.getInt("r.pen.slot", 0)
                .coerceIn(0, preferences.getInt("r.pen.slotCount", io.github.zaryob.fumiha.state.PEN_SLOT_DEFAULT)
                    .coerceIn(io.github.zaryob.fumiha.state.PEN_SLOT_MIN, io.github.zaryob.fumiha.state.PEN_SLOT_MAX) - 1),
            "hand" to hand, "zp" to preset, "zones" to (savedZones("zones") ?: defaults.strings("zones")),
            "ownZones" to savedZones("ownZones").orEmpty(),
            "profile.name" to (preferences.getString("profile.name", "") ?: ""),
            "profile.bio" to (preferences.getString("profile.bio", "") ?: ""),
            "profile.genres" to (profileGenres ?: emptyList<String>()),
            "profile.current" to (preferences.getString("profile.current", "") ?: ""),
            "profile.accent" to (preferences.getString("profile.accent", PROFILE_ACCENT_DEFAULT) ?: PROFILE_ACCENT_DEFAULT),
            "profile.photo" to (preferences.getString("profile.photo", "") ?: ""),
            "profile.photoRev" to preferences.getInt("profile.photoRev", 0),
            "profile.updatedAt" to preferences.getLong("profile.updatedAt", 0L),
            "profile.photoRemoved" to preferences.getBoolean("profile.photoRemoved", false),
            "opt.autoScan" to repository.preferences().autoScanFolders,
            // The volume keys turn pages unless the reader switched it off, as on the device's own reader.
            "opt.volKeys" to preferences.getBoolean("opt.volKeys", true),
            "opt.invKeys" to preferences.getBoolean("opt.invKeys", false),
            "opt.exitConfirm" to preferences.getBoolean("opt.exitConfirm", false),
            // The screen stays on while reading; untouched for this many minutes it may sleep (0: never).
            "opt.awake" to preferences.getBoolean("opt.awake", true),
            "opt.reduceMotion" to preferences.getBoolean("opt.reduceMotion", false),
            "opt.eink" to preferences.getBoolean("opt.eink", false),
            "r.turnAnim" to (preferences.getString("r.turnAnim", "none") ?: "none"),
            "opt.sleep" to preferences.getInt("opt.sleep", DEFAULT_SLEEP_MINUTES),
            "opt.goal" to preferences.getInt("opt.goal", io.github.zaryob.fumiha.state.DAILY_GOAL_DEFAULT)
                .coerceIn(io.github.zaryob.fumiha.state.DAILY_GOAL_MIN, io.github.zaryob.fumiha.state.DAILY_GOAL_MAX),
            "opt.sentence" to preferences.getBoolean("opt.sentence", true),
            "opt.exp" to (preferences.getString("opt.exp", "pdf") ?: "pdf"),
            "opt.expFolder" to (preferences.getString("opt.expFolder", "ask") ?: "ask"),
            "opt.expChapter" to preferences.getBoolean("opt.expChapter", true),
            "opt.expTime" to preferences.getBoolean("opt.expTime", true),
            "opt.expPage" to preferences.getBoolean("opt.expPage", true),
            "labels" to (preferences.getString("labels", "auto") ?: "auto"),
            TEXT_ENCODING_KEY to textEncoding(null, preferences.getString(TEXT_ENCODING_KEY, null)),
            "r.status" to preferences.getBoolean("r.status", true),
            "r.statusClock" to preferences.getBoolean("r.statusClock", false),
            "r.night" to (preferences.getBoolean("r.night", false) || preferences.getString("r.bg", "doc") == "night"),
            "r.bg" to if (preferences.getBoolean("r.night", false)) "night" else (preferences.getString("r.bg", "device") ?: "device"),
            "r.bgBeforeNight" to (preferences.getString("r.bgBeforeNight", "doc") ?: "doc"),
            // The highlight colour last picked stays the one the next highlight is made in.
            "r.hlc" to preferences.getInt("r.hlc", 0),
            "r.translate.src" to (preferences.getString("r.translate.src", "en") ?: "en"),
            "r.translate.dst" to (preferences.getString("r.translate.dst", "tr") ?: "tr"),
            *restoreCustomThemes(),
            "r.menuHint" to !preferences.getBoolean("readerMenuSeen", false),
            "r.adv" to preferences.getBoolean("r.adv", false),
            "r.quick" to preferences.getBoolean("r.quick", !phone),
            "r.qb" to (tools ?: defaults.strings("r.qb")).filter { it in liveReaderQuickTools }.distinct().take(QUICK_TOOL_LIMIT),
            "r.fab.x" to preferences.getFloat("r.fab.x", Float.NaN).takeIf { it.isFinite() }?.toDouble(),
            "r.fab.y" to preferences.getFloat("r.fab.y", Float.NaN).takeIf { it.isFinite() }?.toDouble(),
            "r.qbStyle" to preferences.getString("r.qbStyle", "v"),
            "r.qbSize" to preferences.getInt("r.qbSize", 100),
            io.github.zaryob.fumiha.reader.FLOW_SCREEN_DIRECTION to (preferences.getString(io.github.zaryob.fumiha.reader.FLOW_SCREEN_DIRECTION, null) ?: "system"),
            "r.pen.dock" to preferences.getString("r.pen.dock", null),
            // Older builds saved an Int here; `all` reads either type back as the stop's text.
            "r.splitRatio" to (preferences.all["r.splitRatio"]?.toString() ?: "50"),
            "r.splitSwap" to preferences.getBoolean("r.splitSwap", false),
            // On a phone two panes beside each other are each too narrow to read; one above the other is not.
            "r.splitStyle" to (preferences.getString("r.splitStyle", null)?.takeIf { it == "h" || it == "v" }
                ?: if (phone) "v" else "h"),
            io.github.zaryob.fumiha.state.SPLIT_FORM to preferences.getString(io.github.zaryob.fumiha.state.SPLIT_FORM, null),
            "r.pen.palm" to preferences.getBoolean("r.pen.palm", false),
            // On was the first build's default and was saved without being chosen, so it is dropped once.
            "r.pen.scribbleErase" to run {
                if (!preferences.getBoolean("r.pen.scribbleErase.chosen", false)) {
                    preferences.edit { remove("r.pen.scribbleErase").putBoolean("r.pen.scribbleErase.chosen", true) }
                }
                preferences.getBoolean("r.pen.scribbleErase", false)
            },
            "r.pen.circleHighlight" to preferences.getBoolean("r.pen.circleHighlight", true),
            "r.pen.w" to preferences.getInt("r.pen.w", 3),
            "r.pen.color" to (preferences.getString("r.pen.color", "#1E1D1B") ?: "#1E1D1B"),
            "r.pen.shape" to (preferences.getString("r.pen.shape", "line") ?: "line"),
            "r.pen.dash" to (preferences.getString("r.pen.dash", "solid") ?: "solid"),
            "r.rf.mode" to (preferences.getString("r.rf.mode", "regal") ?: "regal"),
            "r.rf.every" to preferences.getInt("r.rf.every", 0),
            "r.speed" to ((preferences.getFloat("r.speed", 1.0f) * 10).roundToInt() / 10.0).coerceIn(0.5, 3.0),
            "r.tool.voice" to speechVoice(),
            "r.f.customPath" to preferences.getString("custom.fontPath", "").orEmpty(),
            "r.f.customName" to preferences.getString("custom.fontName", "").orEmpty(),
            "r.f.customFaces" to preferences.getString("custom.fontFaces", "").orEmpty(),
            "lib.view" to preferences.getString("lib.view", "cover"),
            "lib.sort" to preferences.getString("lib.sort", "recent"),
            "notes.sort" to preferences.getString("notes.sort", "recent"),
            "notes.opened" to preferences.getString("notes.opened", ""),
            "notes.day" to preferences.getString("notes.day", ""),
            // Left unset until it is chosen: what it is then depends on the screen.
            "opt.dayHighlight" to if (preferences.contains("opt.dayHighlight")) preferences.getBoolean("opt.dayHighlight", false) else null,
            "lib.asc" to preferences.getBoolean("lib.asc", false),
            "lib.elsewhereHidden" to preferences.getBoolean("lib.elsewhereHidden", false),
        ))
    }

    private fun filterScope(view: UiState): String {
        val source = view.s("lib.source", "all")
        val scope = when (source) {
            "folders" -> view.s("lib.dir")
            "shelves" -> view.shelves.getOrNull(view.i("lib.shelf", -1))?.catalogId?.toString().orEmpty()
            else -> ""
        }
        return "filters:$source:$scope"
    }

    private fun restorePinnedFilters(view: UiState): UiState {
        val saved = preferences.getString(filterScope(view), null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        return view.update("lib.pinned" to (saved != null), *LIBRARY_FILTER_GROUPS.map { group ->
            val values = saved?.optJSONArray(group)
            "lib.f.$group" to (values?.let { list -> List(list.length()) { list.optString(it) } } ?: emptyList<String>())
        }.toTypedArray())
    }

    private fun updatePinnedFilters(before: UiState) {
        val key = filterScope(state)
        val pinned = state.b("lib.pinned")
        if (filterScope(before) != key) {
            state = restorePinnedFilters(state)
        } else if (pinned != before.b("lib.pinned") || (pinned && before.value("lib.f") != state.value("lib.f"))) {
            preferences.edit {
                if (!pinned) remove(key)
                else putString(key, JSONObject().apply {
                    for (group in LIBRARY_FILTER_GROUPS) put(group, JSONArray(state.strings("lib.f.$group")))
                }.toString())
            }
        }
    }

    private fun catalogAction(action: String) {
        val chosen = if (state.b("lib.select")) state.ints("lib.sel") else listOf(state.i("lib.book"))
        val selected = chosen.mapNotNull(::book).mapTo(mutableSetOf(), Book::id)
        when (action.substringBefore(':')) {
            "refresh" -> scan { refreshFolders() }
            "removeSource" -> {
                val sourceUri = action.substringAfter(':')
                val target = repository.library.value.sources.firstOrNull { it.uri == sourceUri }
                if (target != null) write { repository.removeFolder(target) }
            }
            "restore" -> write { repository.restoreHidden() }
            "hide" -> write { repository.hide(selected); closeSheet() }
            "remove" -> removeBooks(chosen, selected)
            // Every book of the library, asked for on the settings' page. "quiet" is for a screen that shows no passing offer.
            "removeAll" -> {
                val all = state.books.map { it.id }
                val books = all.mapNotNull(::book).mapTo(mutableSetOf(), Book::id)
                if (action.endsWith(":quiet")) write { repository.hide(books) } else removeBooks(all, books)
            }
            "putBack" -> putBooksBack()
            // The list of shelves stays open: a book can stand on several.
            "onShelf", "offShelf" -> {
                val tick = shelfTickOf(action) ?: return
                val books = tick.books.mapNotNull(::book).mapTo(mutableSetOf(), Book::id)
                state = state.ticked(tick)
                if (tick.on) state = state.update("lib.shelfUndo" to null) else {
                    offerShelfUndo(tick)
                    // Taken off from a book's own menu, the menu gives the page back so the offer can be seen.
                    if (state.s("sheet") == "book") closeSheet()
                }
                write { repository.setOnShelf(books, tick.shelf, tick.on) }
            }
            // The books a shelf let go of a moment ago are put back on it, each where it stood.
            "shelfUndo" -> {
                val undo = state.shelfUndo() ?: return
                shelfUndoTimer?.cancel()
                val books = undo.books.mapNotNull(::book).mapTo(mutableSetOf(), Book::id)
                state = state.ticked(ShelfTick(undo.shelf, undo.books, on = true)).update("lib.shelfUndo" to null)
                write { repository.setOnShelf(books, undo.shelf, on = true) }
            }
            "newShelf", "newShelfWith" -> {
                val name = action.substringAfter(':').trim()
                val duplicate = repository.library.value.shelves.any { it.name.equals(name, ignoreCase = true) }
                if (duplicate) report(getApplication<Application>().getString(R.string.tools_shelf_exists))
                else write {
                    repository.saveShelf(null, name)
                    if (action.startsWith("newShelfWith:")) {
                        repository.library.value.shelves.firstOrNull { it.name == name }?.let { repository.setOnShelf(selected, it.id, on = true) }
                        // Back to the list it was made from, with the new shelf ticked.
                        if (state.s("sheet") == "newShelfWith") state = state.update("sheet" to "shelfpick")
                    } else closeSheet()
                }
            }
            "renameShelf" -> {
                val rest = action.substringAfter(':')
                val id = rest.substringBefore(':').toLongOrNull() ?: return
                val name = rest.substringAfter(':').trim()
                val duplicate = repository.library.value.shelves.any { it.id != id && it.name.equals(name, ignoreCase = true) }
                if (duplicate) report(getApplication<Application>().getString(R.string.tools_shelf_exists))
                else write {
                    repository.saveShelf(id, name)
                    closeSheet()
                    report(getApplication<Application>().getString(R.string.tools_shelf_renamed))
                }
            }
            "deleteShelf" -> {
                val id = action.substringAfter(':').toLongOrNull() ?: return
                write {
                    repository.deleteShelf(id)
                    state = state.update("lib.shelf" to null, "lib.page" to 0)
                    closeSheet()
                    report(getApplication<Application>().getString(R.string.tools_shelf_deleted))
                }
            }
            "favorite" -> action.substringAfter(':').toIntOrNull()?.let(::book)?.let { write { repository.favorite(it) } }
        }
    }

    private var removedBookIds: Set<String> = emptySet()
    private var removedBooksTimer: Job? = null
    private var shelfUndoTimer: Job? = null

    /** Offers for a while to put the books a shelf just let go of back on it; they are not deleted. */
    private fun offerShelfUndo(tick: ShelfTick) {
        val name = state.shelves.firstOrNull { it.catalogId == tick.shelf }?.n.orEmpty()
        shelfUndoTimer?.cancel()
        state = state.update("lib.shelfUndo" to ShelfUndo(tick.shelf, name, tick.books))
        shelfUndoTimer = viewModelScope.launch {
            delay(REMOVED_BOOKS_MS)
            state = state.update("lib.shelfUndo" to null)
        }
    }

    /** Takes [books] out of the library without a question, and offers for a while to put them back. */
    private fun removeBooks(chosen: List<Int>, books: Set<String>) {
        val removed = state.removing(chosen)
        closeSheet()
        if (books.isEmpty()) return
        removedBooksTimer?.cancel()
        state = state.update("lib.removed" to null)
        write {
            repository.hide(books)
            removedBookIds = books
            state = state.update("lib.removed" to removed, "msg" to null)
            removedBooksTimer?.cancel()
            removedBooksTimer = viewModelScope.launch {
                delay(REMOVED_BOOKS_MS)
                state = state.update("lib.removed" to null)
            }
        }
    }

    private fun putBooksBack() {
        val removed = state.removedBooks() ?: return
        val books = removedBookIds
        removedBooksTimer?.cancel()
        state = state.puttingBack(removed)
        write { repository.unhide(books) }
    }

    private var removedNotebookTimer: Job? = null

    /** When the notebook deleted last had been changed, and when it was deleted. */
    private var removedNotebookTimes: Pair<Long, Long>? = null

    /** Offers for a while to put back the notebook [id], deleted in the state [before]. */
    private fun offerNotebookBack(id: String, before: UiState) {
        removedNotebookTimer?.cancel()
        state = state.offeringNotebook(id, before)
        removedNotebookTimer = viewModelScope.launch {
            delay(REMOVED_NOTEBOOK_MS)
            state = state.update("notes.removed" to null)
        }
    }

    private fun putNotebookBack() {
        val removed = state.removedNotebook() ?: return
        removedNotebookTimer?.cancel()
        // What was written meanwhile on the page in sight is kept, as when the list is opened from it.
        scrapbook.finishEditing()
        scrapbook.flush()
        state = state.puttingNotebookBack(removed)
        write {
            val now = System.currentTimeMillis()
            val (changedAt, deletedAt) = removedNotebookTimes ?: (now to now)
            repository.putStudyNotebookBack(removed.id, notebookBackTime(changedAt, deletedAt, drive.lastSync, driveWork?.isActive == true, now))
            loadNotebookBin()
            refreshStudyNotebooks(state.s("notes.active").ifEmpty { null })
            loadNotebookPreviews()
        }
    }

    private fun closeSheet() {
        if (state.b("lib.select")) state = state.reduce("select")
        state = state.update("sheet" to null)
    }

    private fun updateCatalogNotes(before: UiState) {
        val prevTab = before.s("q.tab")
        val nextTab = state.s("q.tab")
        val onSearch = state.s("screen") == "search"
        val notesActive = onSearch && nextTab in NOTE_SEARCH_TABS
        val notebooksActive = onSearch && nextTab in NOTEBOOK_SEARCH_TABS
        val wasNotes = before.s("screen") == "search" && prevTab in NOTE_SEARCH_TABS
        val wasNotebooks = before.s("screen") == "search" && prevTab in NOTEBOOK_SEARCH_TABS
        if (!notesActive && wasNotes) clearCatalogNotes()
        if ((notesActive && (!wasNotes || before.s("q.text") != state.s("q.text"))) ||
            (notebooksActive && (!wasNotebooks || before.s("q.text") != state.s("q.text")))
        ) {
            val query = state.s("q.text").trim().take(240)
            val terms = query.split(Regex("\\s+")).filter(String::isNotEmpty)
            catalogNotesJob?.cancel()
            catalogNotebooksJob?.cancel()
            if (notesActive) {
                catalogNotes = emptyMap()
                state = state.update("q.notes" to emptyList<CatalogNoteResult>(), "q.notesStatus" to "busy")
                catalogNotesJob = viewModelScope.launch {
                    try {
                        if (wasNotes) delay(250)
                        lastWrite?.join()
                        val matches = repository.findNoteAttachments(120) { book, kind, slot, raw ->
                            val mark = if (kind == "annotation") ReaderAnnotation.decode(slot, raw) ?: return@findNoteAttachments null else null
                            val quote = mark?.target?.text.orEmpty()
                            val note = mark?.note ?: raw
                            if ((quote.isBlank() && note.isBlank()) || terms.any { !quote.contains(it, ignoreCase = true) && !note.contains(it, ignoreCase = true) }) {
                                return@findNoteAttachments null
                            }
                            CatalogNoteMatch("$book/$kind/$slot", book, kind, mark, note)
                        }
                        catalogNotes = matches.associateBy(CatalogNoteMatch::id)
                        val results = matches.mapNotNull { match ->
                            val id = uiIds[match.bookId] ?: return@mapNotNull null
                            val mark = match.mark
                            val kind = when {
                                mark == null -> CatalogNoteKind.NOTEBOOK
                                mark.underline -> CatalogNoteKind.UNDERLINE
                                else -> CatalogNoteKind.HIGHLIGHT
                            }
                            CatalogNoteResult(match.id, id, mark?.target?.page?.takeIf { it > 0 }, mark?.target?.text.orEmpty(), match.text, kind)
                        }
                        state = state.update("q.notes" to results, "q.notesStatus" to "ready")
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        state = state.update("q.notesStatus" to "error")
                    }
                }
            }
            if (notebooksActive) {
                catalogNotebooksJob = viewModelScope.launch {
                    if (wasNotebooks) delay(200)
                    lastWrite?.join()
                    val notebooks = state.studyNotebooks()
                    val nbTitles = notebooks.associateBy { it.id }
                    val pagesByNote = repository.allStudyPages().groupBy({ it.first }, { it.second to it.third })
                    val hits = buildList<Map<String, Any>> {
                        notebooks.forEach { nb ->
                            if (terms.isEmpty() || terms.all { nb.title.contains(it, ignoreCase = true) }) {
                                add(mapOf("noteId" to nb.id, "title" to nb.title, "scrapPage" to 0, "itemId" to "", "snippet" to nb.title, "bookTitle" to ""))
                            }
                        }
                        pagesByNote.forEach { (noteId, notePages) ->
                            val nbTitle = nbTitles[noteId]?.title.orEmpty()
                            notePages.forEach { (pageIdx, payload) ->
                                decodeScrapPage(payload).items.forEach { item ->
                                    val hay = "$nbTitle ${item.text} ${item.bookTitle}"
                                    if (item.text.isNotBlank() && terms.all { hay.contains(it, ignoreCase = true) }) {
                                        add(
                                            mapOf(
                                                "noteId" to noteId,
                                                "title" to nbTitle,
                                                "scrapPage" to pageIdx,
                                                "itemId" to item.id,
                                                "snippet" to item.text,
                                                "bookTitle" to item.bookTitle,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }.take(120)
                    state = state.update("q.notebooks" to hits)
                }
            }
        }
    }

    private fun clearCatalogNotes() {
        val job = catalogNotesJob ?: return
        job.cancel()
        catalogNotesJob = null
        catalogNotes = emptyMap()
        state = state.update("q.notes" to null, "q.notesStatus" to null)
    }

    private fun loadBookmarks(saved: Map<String, String>) {
        bookmarks.clear()
        epubBookmarkSpots.clear()
        val epub = document as? EpubDocument
        saved.forEach { (slot, position) ->
            val number = slot.toIntOrNull() ?: return@forEach
            val here = epub?.foreignPosition(position) ?: number
            bookmarks[here] = position
            // One put on an iPhone in a book each cuts its own way is numbered as this book numbers it.
            if (here != number) readingBook?.let { book ->
                write {
                    repository.saveReaderAttachment(book, "bookmark", slot, null)
                    repository.saveReaderAttachment(book, "bookmark", here.toString(), position)
                }
            }
        }
        state = state.update(*bookmarksKept(), *epubBookmarksShown())
    }

    /** The bookmarks as the state keeps them: their numbers, and the first words of the pages of those that have them. */
    private fun bookmarksKept(): Array<Pair<String, Any?>> = arrayOf(
        "r.bms" to bookmarks.keys.sorted(),
        BOOKMARK_WORDS to bookmarks.entries.mapNotNull { (number, place) ->
            wordsOfBookmark(place).takeIf(String::isNotEmpty)?.let { number.toString() to it }
        }.toMap(),
    )

    /** Bookmarks whose page was asked for its words and has none, as a scanned page: they are not asked about again while the book is open. */
    private val wordlessBookmarks = HashSet<Int>()
    private var bookmarkWordsSearch: Job? = null

    /**
     * Keeps the first words of the page in view with a bookmark on it that has none: one just put
     * [now], or one from before the words were kept, once its page has stood a moment. A page
     * without a bookmark costs nothing.
     */
    private fun findBookmarkWords(now: Boolean = false) {
        bookmarkWordsSearch?.cancel()
        val book = readingBook ?: return
        val active = document ?: return
        fun lacking(): List<Int> {
            val page = state.i("r.page")
            val shown = if (active is FixedPageDocument) state.bookmarksHere else listOf(page)
            return shown.filter { number ->
                val place = bookmarks[number]
                place != null && number !in wordlessBookmarks && wordsOfBookmark(place).isEmpty() &&
                    // One a device put in its own cut of the book is known here by how it was written.
                    (active as? EpubDocument)?.foreignPosition(place) == null
            }
        }
        if (lacking().isEmpty()) return
        bookmarkWordsSearch = viewModelScope.launch {
            if (!now) delay(BOOKMARK_WORDS_WAIT_MS)
            val page = state.i("r.page")
            for (number in lacking()) {
                val words = firstWords(bookmarkPageText(book, active, number))
                if (document !== active || readingBook?.id != book.id || state.i("r.page") != page) return@launch
                val place = bookmarks[number] ?: continue
                if (words.isEmpty()) {
                    wordlessBookmarks += number
                    continue
                }
                val kept = bookmarkWithWords(place, words)
                if (kept == place) continue
                bookmarks[number] = kept
                write { repository.saveReaderAttachment(book, "bookmark", number.toString(), kept) }
                state = state.update(*bookmarksKept())
            }
        }
    }

    /** What stands on a bookmark's page. A scanned page is not read letter by letter for it. */
    private suspend fun bookmarkPageText(book: Book, active: ReadingDocument, page: Int): String = when (active) {
        is PdfDocument -> try {
            pdfTextReader.readEmbeddedOrCached(book, active, page)?.text.orEmpty()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ""
        }
        is DjvuDocument -> withContext(Dispatchers.IO) { active.pageText(page) }
        is PagedTextDocument -> if (pagedVisualPages?.getOrNull(page - 1) == null) "" else extractCurrentPageText(book, active, page)
        else -> extractCurrentPageText(book, active, page)
    }

    private fun toggleBookmark() {
        val book = readingBook ?: return
        val page = state.i("r.page")
        // Two pages standing across have one button: where the other one is marked, a tap takes
        // the bookmarks of both off. With none on either, the mark goes to the place the screen begins at.
        val here = state.bookmarksHere
        if (here.any { it != page }) {
            here.forEach { marked ->
                bookmarks.remove(marked)
                write { repository.saveReaderAttachment(book, "bookmark", marked.toString(), null) }
            }
            state = state.update(*bookmarksKept(), *epubBookmarksShown())
            return
        }
        val location = when (document) {
            is FixedPageDocument -> page.toString()
            is PagedTextDocument -> {
                val offset = pagedVisualPages?.getOrNull(page - 1)?.first ?: 0
                encodePagedLocation(offset, page)
            }
            is EpubDocument -> currentLocation ?: return
            null -> return
            else -> return
        }
        val saved = if (bookmarks.remove(page) == null) location.also { bookmarks[page] = it } else null
        write { repository.saveReaderAttachment(book, "bookmark", page.toString(), saved) }
        state = state.update(*bookmarksKept(), *epubBookmarksShown())
        wordlessBookmarks -= page
        if (saved != null) findBookmarkWords(now = true)
    }

    /** A tap on the page folds the open pen bars and panels into the pen button, and does nothing else. */
    private fun closeFloatingBar(): Boolean {
        if (state.b("r.menu") || !state.penToolsOpen()) return false
        reduce("penFold")
        return true
    }

    private fun deleteBookmark(page: Int) {
        val book = readingBook ?: return
        val location = bookmarks.remove(page) ?: return
        rememberRemoved(bookmarks = mapOf(page to location))
        write { repository.saveReaderAttachment(book, "bookmark", page.toString(), null) }
        state = state.update(*bookmarksKept(), *epubBookmarksShown())
    }

    private fun scan(queueAfterActive: Boolean = false, action: suspend () -> Unit) {
        val active = folderWork
        if (active?.isActive == true && !queueAfterActive) return
        folderWork = viewModelScope.launch {
            if (queueAfterActive) active?.join()
            updateCatalog(repository.library.value, loading = true)
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(getApplication<Application>().getString(R.string.catalog_access_error))
            } finally {
                updateCatalog(repository.library.value, loading = false)
            }
        }
    }

    private suspend fun refreshFolders() {
        if (repository.refresh().isNotEmpty()) {
            report(getApplication<Application>().getString(R.string.catalog_access_error))
        }
    }

    private fun tabIds(key: String) = (state.value(key) as? List<*>).orEmpty().filterIsInstance<Number>().map(Number::toInt)

    private fun storedTabs(key: String): List<Int> = preferences.getString(key, null)?.let { raw ->
        runCatching { JSONArray(raw).let { array -> List(array.length()) { array.optString(it) } } }.getOrNull()
    }.orEmpty().mapNotNull(uiIds::get)

    /** Brings back the tabs of the last run once the catalog is known, and drops tabs whose book is gone. */
    private fun syncTabs() {
        // An empty catalog is usually one that has not been read yet; it says nothing about the tabs.
        if (books.isEmpty()) return
        val first = !tabsRestored
        tabsRestored = true
        val (tabs, used) = restoreReaderTabs(
            saved = if (first) storedTabs("r.tabs") else emptyList(),
            savedUsed = if (first) storedTabs("r.tabsUsed") else emptyList(),
            current = state.readerTabs(), currentUsed = tabIds("r.tabsUsed"), known = books.keys,
        )
        if (tabs != state.readerTabs() || used != tabIds("r.tabsUsed")) {
            state = state.update("r.tabs" to tabs, "r.tabsUsed" to used)
        }
        if (first) persistedTabs = tabs to used
        persistTabs()
    }

    /** Tabs are stored by the books' lasting ids; the numbers the screen uses change between runs. */
    private fun persistTabs() {
        if (!tabsRestored) return
        val now = state.readerTabs() to tabIds("r.tabsUsed")
        if (now == persistedTabs) return
        persistedTabs = now
        fun encode(ids: List<Int>) = JSONArray(ids.mapNotNull { books[it]?.id }).toString()
        preferences.edit {
            putString("r.tabs", encode(now.first))
            putString("r.tabsUsed", encode(now.second))
        }
    }

    private fun updateCatalog(snapshot: LibrarySnapshot) = updateCatalog(snapshot, state.catalog?.loading == true)

    private var continueLeftKey: String? = null

    /**
     * How long the book on the library's continue-reading row still takes, at the pace kept in it.
     * Worked out again only when that book or its progress changes.
     */
    /** How long a whole book takes this reader, and whether that is still mostly a guess; null when nothing can be said. */
    private fun bookPace(readMillis: Long, visited: java.util.BitSet, slots: Int, units: Int?, usual: Long?): Pair<Long, Boolean>? =
        io.github.zaryob.fumiha.state.bookPace(readMillis, visited.stream().toArray(), slots, units, usual)?.let { it.millis to it.guess }

    private fun updateContinueTimeLeft(recent: DemoBook?) {
        val book = recent?.let { books[it.id] }
        val key = book?.let { "${it.id}:${it.progress}" }
        if (key == continueLeftKey) return
        continueLeftKey = key
        if (book == null || recent == null) {
            state = state.update("lib.leftBook" to null, "lib.leftMin" to null)
            return
        }
        viewModelScope.launch {
            val pace = paceOf(book)
            if (continueLeftKey == key) state = state.update("lib.leftBook" to recent.id,
                "lib.leftMin" to pace?.let { minutesLeftAt(it.first, book.progress ?: 0) }, "lib.leftGuess" to (pace?.second == true))
        }
    }

    private suspend fun paceOf(book: Book): Pair<Long, Boolean>? = try {
        val reflowed = book.format in listOf(BookFormat.EPUB, BookFormat.MOBI, BookFormat.FB2)
        val slots = if (reflowed) EPUB_COVERAGE_SLOTS else book.pages ?: 0
        val units = if (reflowed) preferences.getInt(BOOK_LENGTH + book.id, 0) else book.pages
        bookPace(repository.readingMillis(book.id), repository.readingCoverage(book), slots, units,
            if (reflowed) POSITION_READING_MILLIS else PAGE_READING_MILLIS.takeUnless { book.format == BookFormat.CBZ || book.format == BookFormat.CBR })
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    private var openLeftKey: List<String> = emptyList()

    /** How long each of the open books still takes, for the lists they stand in. Worked out again only when one of them or its progress changes. */
    private fun updateOpenTimeLeft() {
        val open = state.readerTabs().mapNotNull { id -> books[id]?.let { id to it } }
        val key = open.map { (_, book) -> "${book.id}:${book.progress}" }.sorted()
        if (key == openLeftKey) return
        openLeftKey = key
        viewModelScope.launch {
            val left = open.mapNotNull { (id, book) -> paceOf(book)?.let { BookLeft(id, minutesLeftAt(it.first, book.progress ?: 0), it.second) } }
            if (openLeftKey == key) state = state.update("lib.openLeft" to left)
        }
    }

    private fun updateCatalog(snapshot: LibrarySnapshot, loading: Boolean) {
        val existing = state.catalog
        if (snapshot === lastSnapshot && existing != null) {
            if (existing.loading != loading) state = state.withCatalog(state.books, existing.copy(loading = loading))
            return
        }
        lastSnapshot = snapshot
        val app = getApplication<Application>()
        val current = System.currentTimeMillis()
        books = snapshot.books.associateBy { uiIds.getOrPut(it.id) { uiIds.size + 1 } }
        val directFolderBooks = mutableMapOf<String, MutableSet<String>>()
        val sourceBookCounts = mutableMapOf<String, MutableSet<String>>()
        val views = books.map { (id, book) ->
            val folders = book.locations.mapTo(mutableSetOf()) { folderKey(it.source, it.folder) }
            for (folder in folders) directFolderBooks.getOrPut(folder) { mutableSetOf() }.add(book.id)
            for (loc in book.locations) sourceBookCounts.getOrPut(loc.source) { mutableSetOf() }.add(book.id)
            val resolvedTitle = resolveBookTitle(book.title, book.filename)
            val pagesCount = book.pages ?: 0
            val progress = book.progress
            val posLabel = when {
                pagesCount > 0 && progress != null && book.format.isFixedLayout ->
                    app.getString(R.string.catalog_page_of, checkNotNull(book.pageReadTo()), pagesCount)
                progress != null && progress > 0 -> percentText(progress, app.resources.configuration.locales[0])
                else -> ""
            }
            DemoBook(
                id = id,
                t = resolvedTitle,
                a = book.author,
                f = book.format.label,
                p = book.progress ?: 0,
                series = book.series,
                sn = book.seriesIndex,
                tags = book.tags,
                mb = book.size / 1048576.0,
                dir = "",
                last = book.opened?.let {
                    TimeUnit.MILLISECONDS.toDays((current - it).coerceAtLeast(0)).coerceAtMost(998).toInt()
                } ?: 999,
                added = 0,
                pages = book.pages ?: 0,
                fixed = book.format.isFixedLayout,
                filename = book.filename,
                favorite = book.favorite,
                folderIds = folders,
                openedAt = book.opened ?: 0,
                addedAt = book.added,
                positionLabel = posLabel,
            )
        }
        val parentByKey = snapshot.folders.associate { f ->
            folderKey(f.source, f.id) to f.parent?.let { p -> folderKey(f.source, p) }
        }
        val cumulativeFolderBooks = mutableMapOf<String, MutableSet<String>>()
        for ((folderId, bookSet) in directFolderBooks) {
            var cursor: String? = folderId
            val seen = mutableSetOf<String>()
            while (cursor != null && seen.add(cursor)) {
                cumulativeFolderBooks.getOrPut(cursor) { mutableSetOf() }.addAll(bookSet)
                cursor = parentByKey[cursor]
            }
        }
        val shelfBooks = books.entries.flatMap { (id, book) -> book.shelfIds.map { it to id } }.groupBy({ it.first }, { it.second })
        // The sample book is of no folder the reader added.
        val sources = snapshot.sources.filter { it.uri != SAMPLE_BOOK_ID }
        val catalog = CatalogView(
            folders = snapshot.folders.filter { it.source != SAMPLE_BOOK_ID }.map {
                val id = folderKey(it.source, it.id)
                CatalogFolder(id, it.name, parentByKey[id], cumulativeFolderBooks[id]?.size ?: 0)
            },
            shelves = snapshot.shelves.map { DemoShelf(it.name, shelfBooks[it.id].orEmpty(), it.id) },
            recent = views.filter { it.openedAt > 0 && it.p < 100 }.sortedByDescending { it.openedAt }.take(12),
            sources = sources.map { src ->
                CatalogSource(src.uri, src.name, sourceBookCounts[src.uri]?.size ?: 0)
            },
            loading = loading, hasSources = sources.isNotEmpty(), appVersion = BuildConfig.VERSION_NAME,
            elsewhere = snapshot.elsewhere.map { elsewhereView(it, current) },
            finishedElsewhere = snapshot.finishedElsewhere,
        )
        state = state.withCatalog(views, catalog)
        if (knownNotebooks.isNotEmpty()) {
            val (list, byBook) = notebookListFields(knownNotebooks)
            state = state.update("notes.list" to list, "notes.byBook" to byBook)
        }
        updateContinueTimeLeft(catalog.recent.firstOrNull())
        // The open books' tabs are kept by the first reader alone.
        if (leader == null) syncTabs()
        updateOpenTimeLeft()
        pendingDeepLink?.let { (bookId, page) -> openDeepLink(bookId, page) }
        pendingListen?.let(::listenDeepLink)
        publishShortcuts()
    }

    /** Holds what a long press on the app's icon offers in step with the library; see [AppShortcuts]. */
    private fun publishShortcuts() {
        val lastRead = shortcutBook(repository.library.value.books)
        val notebookId = state.s("notes.active").ifEmpty { preferences.getString("notes.lastNotebook", null).orEmpty() }
            .takeIf { id -> knownNotebooks.any { it.id == id } }
        AppShortcuts.publish(getApplication(), lastRead?.id, notebookId)
    }

    /** A book of another device as the library shows it. It is not among [books], so nothing here can open it. */
    private fun elsewhereView(book: Book, now: Long) = DemoBook(
        id = uiIds.getOrPut(book.id) { uiIds.size + 1 },
        t = resolveBookTitle(book.title, book.filename), a = book.author, f = book.format.label, p = book.progress ?: 0,
        series = "", sn = 0, tags = emptyList(), mb = book.size / 1048576.0, dir = "",
        last = book.opened?.let { TimeUnit.MILLISECONDS.toDays((now - it).coerceAtLeast(0)).coerceAtMost(998).toInt() } ?: 999,
        added = 0, pages = 0, fixed = book.format.isFixedLayout, filename = book.filename,
        openedAt = book.opened ?: 0, elsewhere = true,
    )

    private fun savePdfPosition(position: PdfReadingPosition, lastPage: Int = position.page) {
        val pages = state.document.pages
        val progress = (lastPage * 100.0 / pages).roundToInt().coerceIn(1, if (lastPage == pages) 100 else 99)
        savePosition(position.encode(), progress)
    }

    private fun savePosition(location: String, progress: Int) {
        currentLocation = location
        // A visible position never completes a book: going on from its last page does, or the catalog's own action.
        val position = ReadingPosition(location, progress.coerceIn(1, 99))
        if (position == pendingPosition || (pendingPosition == null && position == queuedPosition)) return
        pendingPosition = position.takeUnless { it == queuedPosition }
        if (pendingPosition == null) {
            positionTimer?.cancel()
            positionTimer = null
            return
        }
        if (positionTimer != null) return
        // Keep the latest position in each interval even during continuous page turns.
        val wait = POSITION_WRITE_INTERVAL_MS - (SystemClock.elapsedRealtime() - lastPositionWriteAt)
        if (wait <= 0) flushPosition()
        else positionTimer = viewModelScope.launch {
            delay(wait)
            flushPosition()
        }
    }

    private fun flushPosition() {
        positionTimer?.cancel()
        positionTimer = null
        val position = pendingPosition ?: return
        val book = checkNotNull(readingBook)
        pendingPosition = null
        queuedPosition = position
        lastPositionWriteAt = SystemClock.elapsedRealtime()
        write { repository.saveReadingPosition(book, position.location, position.progress) }
    }

    /**
     * Saves one thing after the ones before it. Saving outlives the screen: what was written just
     * before the reader was closed is still waiting in line when the screen goes, and a scope that
     * ends with the screen would drop it unsaved.
     */
    private fun write(action: suspend () -> Unit) {
        val previous = lastWrite
        lastWrite = savingScope.launch {
            previous?.join()
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(getApplication<Application>().getString(R.string.catalog_write_error))
            }
        }
    }

    /**
     * What stands beside the book is chosen on the menu's own page for it; the menu stays open
     * there, so the direction or the order of the pages can be set next.
     */
    private fun sidePageMenuStays(): Boolean = state.b("r.menu") && state.s("r.panel") == "split"

    private fun showSameDocument() {
        val active = document as? FixedPageDocument ?: return
        val book = readingBook ?: return
        // Asked for on the last page, the last two pages are shown, never the last one twice.
        val pages = active.timeline.pages
        if (pages > 1 && state.i("r.page") >= pages) navigate("jump:${pages - 1}")
        val page = state.i("r.page").coerceIn(1, pages)
        val menu = sidePageMenuStays()
        closeComparison()
        setComparison(active, book.title, (page + 1).coerceAtMost(active.timeline.pages), state.i("r.book"), menu, linked = true)
        // The two pages open in the order they are read in, and stay so if they are later turned apart.
        if (state.b("r.splitSwap")) state = state.update("r.splitSwap" to false)
    }

    private fun openComparison(id: Int) {
        val book = book(id) ?: return
        if (book.id == readingBook?.id) {
            showSameDocument()
            return
        }
        // Any book stands beside any other as a reader of its own.
        openBeside(id)
    }

    private fun setComparison(
        secondary: FixedPageDocument, title: String, page: Int, uiId: Int, menu: Boolean = false, linked: Boolean = false,
    ) {
        comparisonDocument = secondary
        state = state.update(
            "r.split" to "doc", "r.menu" to menu, "r.pen.on" to false,
            "r.compare" to mapOf(
                "title" to title, "page" to page, "total" to secondary.timeline.pages,
                // Which book the page beside is from, and its chapters for the menu opened on it.
                "book" to uiId, "linked" to linked,
                "chapters" to secondary.timeline.chapters.map { mapOf("title" to it.title, "page" to it.page) },
            ),
        )
    }

    private fun changeComparisonPage(requested: Int) {
        val secondary = comparisonDocument ?: return
        val current = state.i("r.compare.page")
        val next = requested.coerceIn(1, secondary.timeline.pages)
        if (next != current) state = state.update("r.compare.page" to next, "r.compare.previous" to current)
    }

    private fun closeComparison() {
        comparisonOpening?.cancel()
        comparisonOpening = null
        val old = comparisonDocument
        comparisonDocument = null
        comparisonBook = null
        if (old != null && old !== document) old.close()
        beside?.let { second ->
            second.release()
            // Its notebook saves in a line of its own: whoever reads next waits for that one too.
            write { second.scrapbook.awaitWrites() }
        }
        beside = null
        val secondRead = besideTouched
        besideTouched = false
        if (secondRead) updateReadingSession()
        lastWritten = null
        // The notebook may be leaving the third panel with the comparison: typed text still saved.
        flushNotebook()
        if (state.s("r.split") in COMPARISON_SPLITS) {
            state = state.update("r.split" to null, "r.compare" to null)
        }
    }

    private fun closeDocument() {
        keepOpenDrafts()
        anchorWaitingInk()
        if (state.s("r.split") == "text") rememberBookNotebook()
        removedMarks = emptyList()
        removedBookmarks = emptyMap()
        removedQuotes = null
        epubLayout = null
        epubColumns = null
        epubBookmarkSpots.clear()
        epubScreen = null
        epubScreenAsk?.cancel()
        epubScreenSeen.clear()
        epubChapterScreens.clear()
        epubLoneColumns = emptyMap()
        bookScreens = null
        endEpubInkAhead()
        columnsBeforeSpread = null
        // The sentence shown above the one being read is the one before it in this book.
        resetSpokenSentence()
        state = state.update("r.inkHistory" to null, "r.pen.surface" to null, "r.scrapToast" to null, "r.removed" to null)
        closeComparison()
        finishReadingSession()
        finishedBook = null
        stopSpeech()
        keepOpenNote()
        flushReaderEdits()
        coverage = ReadingCoverage()
        displayedCoverage = null
        trail.clear()
        pendingPdfReveal = null
        pdfSelectionJob?.cancel()
        bookMap = null
        closePdfText()
        closePdfReflow()
        closePdfOcr()
        searchJob?.cancel()
        searchHits = emptyList()
        voiceLookup?.cancel()
        annotations = emptyList()
        textFocus = null
        draftSelection = null
        state = state.update("r.tool.mode" to null, "r.annotations" to emptyList<ReaderResult>(), "r.pdf.select" to false,
            "r.scrap.full" to false, "r.scrap.highlights" to false)
        opening?.cancel()
        opening = null
        val old = document
        document = null
        pdfFolder = null
        epubNavigator = null
        forgetCarriedInk()
        readingBook = null
        currentLocation = null
        epubLeftAt = null
        queuedPosition = null
        lastPositionWriteAt = 0L
        shownPdf = null
        pendingPagedCharOffset = null
        pagedVisualPages = null
        state = state.withDocument(null).update("r.pdf.folderAvailable" to false, "r.pdf.folderProfile" to false)
        if (old != null) viewModelScope.launch(Dispatchers.IO) { old.close() }
    }

    override fun onCleared() {
        // What is still to be saved is handed to the scope that outlives this screen.
        flushReaderEdits()
        // The reader of a second notebook goes with this one.
        notebookPairFollow?.cancel()
        notebookBeside?.let { second ->
            notebookBeside = null
            second.release()
        }
        nearbySender?.stop()
        stopSpeech()
        stopSampling()
        pageTranslationJob?.cancel()
        selectionTranslationJob?.cancel()
        offlineTranslator.close()
        closeComparison()
        finishReadingSession()
        document?.close()
    }

    /**
     * The notebooks as the screens list them, each with the book it belongs with, and the notebook
     * to open from each book. Books are named by the numbers the library shows them under, so this
     * is worked out again whenever the catalogue is.
     */
    private fun notebookListFields(notebooks: List<StudyNotebook>): Pair<List<Map<String, Any?>>, Map<String, String>> {
        val owners = notebooks.associate { it.id to it.bookId }
        val lastUsed = preferences.all.mapNotNull { (key, value) ->
            if (key.startsWith(NOTEBOOK_OF_BOOK) && value is String) key.removePrefix(NOTEBOOK_OF_BOOK) to value else null
        }.toMap()
        val bookOf = notebookBooks(owners, lastUsed)
        val titles = state.books.associate { it.id to it.t }
        val list = notebooks.map { nb ->
            val book = bookOf[nb.id]?.let { uiIds[it] } ?: 0
            mapOf(
                "id" to nb.id,
                "title" to nb.title,
                "template" to nb.template.id,
                "count" to nb.entryCount,
                "pages" to nb.pageCount,
                "book" to book,
                "bookTitle" to titles[book].orEmpty(),
                "updated" to nb.updatedAt,
                "cover" to nb.cover,
            )
        }
        val byBook = bookNotebooks(owners, lastUsed, notebooks.associate { it.id to it.updatedAt })
            .mapNotNull { (book, notebook) -> uiIds[book]?.let { it.toString() to notebook } }.toMap()
        return list to byBook
    }

    /** The notebooks as the reader of the page beside has just read them from the store. */
    private fun takeNotebookList(list: List<Map<String, Any?>>, byBook: Map<String, String>) {
        if (state.value("notes.list") != list || state.value("notes.byBook") != byBook) {
            state = state.update("notes.list" to list, "notes.byBook" to byBook)
        }
    }

    private fun refreshStudyNotebooks(preferredId: String? = null, reload: Boolean = false) {
        notebookRefresh?.cancel()
        notebookRefresh = viewModelScope.launch {
            val existing = repository.studyNotebooks()
            val notebooks = if (existing.isNotEmpty()) existing
            else listOf(repository.ensureDefaultStudyNotebook(getApplication<Application>().getString(R.string.notebook_default_name)))
            val activeId = preferredId?.takeIf { id -> notebooks.any { it.id == id } }
                ?: state.s("notes.active").takeIf { id -> notebooks.any { it.id == id } }
                ?: preferences.getString("notes.lastNotebook", null)?.takeIf { id -> notebooks.any { it.id == id } }
                ?: notebooks.first().id
            val entries = repository.studyEntries(activeId)
            val activeNotebook = notebooks.firstOrNull { it.id == activeId }
            knownNotebooks = notebooks
            val (notebookMaps, byBook) = notebookListFields(notebooks)
            val entryMaps = entries.map { entry ->
                val inkList = entry.inkPayload?.let { raw ->
                    runCatching {
                        JSONArray(raw).let { arr ->
                            List(arr.length()) { idx ->
                                val obj = arr.getJSONObject(idx)
                                mapOf(
                                    "w" to obj.optDouble("w", 3.0),
                                    "c" to obj.optString("c", "#1E1D1B"),
                                    "pts" to obj.optString("pts"),
                                    "paperAspect" to obj.optDouble("paperAspect", 0.0),
                                )
                            }
                        }
                    }.getOrNull()
                } ?: emptyList<Any>()
                mapOf(
                    "id" to entry.id,
                    "noteId" to entry.notebookId,
                    "kind" to entry.kind,
                    "body" to entry.body,
                    "quote" to entry.quote,
                    "bookId" to entry.bookId?.let { uiIds[it] },
                    "bookKey" to entry.bookId,
                    "bookTitle" to entry.bookTitle,
                    "page" to (entry.page ?: 0),
                    "citation" to (entry.page?.let { "S. $it" } ?: ""),
                    "ink" to inkList,
                    "location" to entry.location.orEmpty(),
                )
            }
            state = state.update(
                "notes.list" to notebookMaps,
                "notes.byBook" to byBook,
                "notes.active" to activeId,
                "notes.template" to (activeNotebook?.template?.id ?: "dot"),
                "notes.entries" to entryMaps,
            )
            // The notebook the app opens next time is the first page's, not the one beside it.
            val pairLeader = leader?.takeIf { it.notebookBeside === this@ReadingModel }
            if (pairLeader == null) preferences.edit().putString("notes.lastNotebook", activeId).apply()
            publishShortcuts()
            activeNotebook?.template?.id?.takeIf(::isCustomTemplateId)?.let(::warmCustomTemplateBitmap)
            // One notebook is never open on both pages, so two readers never write the same pages:
            // asked of the first reader, the page beside gives way; asked of the second, it closes.
            notebookBeside?.takeIf { io.github.zaryob.fumiha.reader.heldByOtherReader(activeId, it.scrapbook.notebookId) }
                ?.let { closeNotebookBeside() }
            if (pairLeader != null && io.github.zaryob.fumiha.reader.heldByOtherReader(activeId, pairLeader.scrapbook.notebookId)) {
                pairLeader.closeNotebookBeside()
                return@launch
            }
            // The other page lists the same notebooks: a new one, a new name.
            (pairLeader ?: notebookBeside)?.takeNotebookList(notebookMaps, byBook)
            // A notebook that just left the page beside is read only once what was written there
            // is stored: opened sooner, its old pages would be read here and saved over the new.
            closedNotebook?.let { closed ->
                closedNotebook = null
                try {
                    closed.awaitWrites()
                } catch (_: IllegalStateException) {
                    // The write failure is already reported; the pages are read as storage has them.
                }
            }
            scrapbook.open(activeId, reload)
            // Pages brought in from outside, by a sync or a restored copy, are read again on the page beside too.
            if (reload) notebookBeside?.let { second -> second.refreshStudyNotebooks(second.scrapbook.notebookId.ifEmpty { null }, reload = true) }
        }
    }

    private fun captureLassoRegion(payload: String) {
        val coords = payload.split(':').mapNotNull { it.toFloatOrNull() }
        val pdf = document as? PdfDocument
        val book = readingBook
        val shown = currentPdf(includePan = false)?.frame
        val page = state.i("r.page").coerceAtLeast(1)
        if (coords.size < 4 || pdf == null || book == null || shown == null) {
            openLiveFromSelection("ink", "Kement bölgesi · S. $page")
            return
        }
        val from = Point(
            ((coords[0] / READER_INK_WIDTH) * shown.pageWidth).coerceIn(0f, shown.pageWidth.toFloat()).roundToInt(),
            ((coords[1] / READER_INK_HEIGHT) * shown.pageHeight).coerceIn(0f, shown.pageHeight.toFloat()).roundToInt(),
        )
        val to = Point(
            ((coords[2] / READER_INK_WIDTH) * shown.pageWidth).coerceIn(0f, shown.pageWidth.toFloat()).roundToInt(),
            ((coords[3] / READER_INK_HEIGHT) * shown.pageHeight).coerceIn(0f, shown.pageHeight.toFloat()).roundToInt(),
        )
        pdfSelectionJob?.cancel()
        pdfSelectionJob = viewModelScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                // Only the words inside the loop: reading from its top-left corner to its bottom-right
                // would take the tail of the line above and the head of the line below as well.
                val native = runCatching { pdf.selectWithin(page, from, to) }.getOrNull()
                native ?: pdfTextReader.cachedPage(book, pdf, page)?.selectInside(page, from, to)
            }
            if (document !== pdf || state.i("r.page") != page) return@launch
            val quote = extracted?.text?.trim().orEmpty()
            openLiveFromSelection(
                mode = if (quote.isNotEmpty()) "text" else "ink",
                explicitQuote = quote.ifEmpty { "Kement bölgesi · S. $page" },
                explicitTarget = extracted,
            )
        }
    }

    private fun openLiveFromSelection(mode: String, explicitQuote: String = "", explicitTarget: TextTarget? = null) {
        val target = explicitTarget ?: draftSelection?.takeIf {
            explicitQuote.trim().isEmpty() || it.text.trim() == explicitQuote.trim()
        }
        val quote = explicitQuote.trim().ifEmpty { target?.text.orEmpty().trim() }
        val page = target?.page?.takeIf { it > 0 } ?: draftSelection?.page?.takeIf { it > 0 } ?: state.i("r.page").coerceAtLeast(1)
        val book = readingBook
        val epubLocator = (document as? EpubDocument)?.current?.encoded()
        val citationLocation = target?.encodeCitation()
            ?: epubLocator?.let { TextTarget(page, quote, it).encodeCitation() }
            ?: currentLocation.orEmpty()
        dismissTool()
        val uiBookId = state.i("r.book")
        val bookTitle = book?.title.orEmpty()
        state = state.update(
            "r.sel" to null,
            "r.live" to mapOf(
                "open" to true,
                "mode" to mode,
                "quote" to quote,
                "text" to "",
                "page" to page,
                "location" to citationLocation,
                "bookId" to uiBookId,
                "bookTitle" to bookTitle,
                "ink" to emptyList<Any>(),
            ),
        )
        if (state.studyNotebooks().isEmpty()) {
            refreshStudyNotebooks()
        }
    }

    private fun persistLiveNote(openSplitAfter: Boolean) {
        val targetId = state.s("notes.active").ifEmpty { "nb-default" }
        val quote = state.s("r.live.quote").trim()
        val body = state.s("r.live.text").trim()
        val ink = state.list("r.live.ink")
        val page = state.i("r.live.page").takeIf { it > 0 } ?: state.i("r.page").coerceAtLeast(1)
        val capturedLocation = state.s("r.live.location").ifEmpty { currentLocation.orEmpty() }.takeIf { it.isNotEmpty() }
        val book = readingBook
        // The notebook already stands in the third panel beside a comparison: the quote goes into
        // it where it is, so neither the split nor the comparison changes.
        val beside = notebookBesideComparison
        val stageOnly = openSplitAfter && !beside && state.s("r.split") != "text" && quote.isNotEmpty() && body.isEmpty() && ink.isEmpty()
        val entry = if (!stageOnly && (quote.isNotEmpty() || body.isNotEmpty() || ink.isNotEmpty())) {
            StudyNoteEntry(
                id = "entry-${System.currentTimeMillis()}",
                notebookId = targetId,
                kind = when {
                    ink.isNotEmpty() -> "sketch"
                    quote.isNotEmpty() -> "quote"
                    else -> "text"
                },
                body = body,
                quote = quote,
                bookId = book?.id,
                bookTitle = book?.title.orEmpty().ifEmpty { state.s("r.live.bookTitle") },
                page = page,
                location = capturedLocation,
                inkPayload = ink.takeIf { it.isNotEmpty() }?.let { JSONArray(io.github.zaryob.fumiha.state.wholeNoteInk(it)).toString() },
                createdAt = System.currentTimeMillis(),
            )
        } else null
        reduce(if (openSplitAfter && !beside) "liveToSplit" else "liveSave")
        if (openSplitAfter && !beside && state.s("r.split") in COMPARISON_SPLITS) closeComparison()
        if (stageOnly && book != null) {
            scrapQuote(book, TextTarget(page, quote, capturedLocation.orEmpty()), scrapbook.newId("q"))?.let(::stageScrapQuote)
            return
        }
        if (entry != null) {
            val placedInOpen = targetId == scrapbook.notebookId && scrapbook.loaded
            if (placedInOpen) {
                scrapbook.addEntry(entry)
                scrapbook.flush()
            }
            write {
                repository.ensureDefaultStudyNotebook(getApplication<Application>().getString(R.string.notebook_default_name))
                if (placedInOpen) {
                    scrapbook.awaitWrites()
                } else {
                    val existing = decodeScrapPages(repository.studyPages(targetId))
                    val base = existing.ifEmpty { pagesFromEntries(repository.studyEntries(targetId)) }
                    val (updated, _) = appendEntryToPages(base, entry)
                    val snapshot = updated.encodeNonEmptyPages()
                    if (snapshot.isNotEmpty()) repository.saveStudyPages(targetId, snapshot)
                }
                refreshStudyNotebooks(targetId)
            }
        }
    }

    private fun openCitationSource(payload: String) {
        if (state.catalog == null) {
            reduce("noteCiteJump:$payload")
            return
        }
        // The book key itself can contain colons. Its two trailing fields have fixed positions.
        val noteId = payload.substringBefore(':')
        val entryId = payload.substringAfterLast(':', "")
        val reference = payload.substringAfter(':', "").substringBeforeLast(':', "")
        val bookRef = reference.substringBeforeLast(':', "")
        val page = reference.substringAfterLast(':').toIntOrNull()?.coerceAtLeast(1) ?: 1
        val studyEntry = state.studyEntries().firstOrNull {
            if (entryId.isNotEmpty()) it.id == entryId
            else it.noteId == noteId && (it.bookKey == bookRef || it.bookId?.toString() == bookRef) && it.page == page
        }
        val citationTarget = decodeCitation(studyEntry?.location, page)
        val targetEntry = books.entries.firstOrNull { (uiId, b) ->
            uiId.toString() == bookRef || b.id == bookRef
        }
        val relinkRequest = PendingRelink(
            noteId = noteId,
            oldBookId = studyEntry?.bookKey ?: bookRef,
            oldBookTitle = studyEntry?.bookTitle.orEmpty(),
            page = citationTarget?.page ?: page,
            entryId = entryId,
            target = citationTarget,
        )
        if (targetEntry == null) {
            showRelinkDialog(relinkRequest)
            return
        }
        val (uiId, book) = targetEntry
        val noteTitle = state.studyNotebooks().firstOrNull { it.id == noteId }?.title.orEmpty()
        state = state.update(
            "r.returnNote" to mapOf("noteId" to noteId, "noteTitle" to noteTitle, "page" to page,
                "entryId" to studyEntry?.id.orEmpty()),
        )
        open(book, uiId, citationPage = page, citationTarget = citationTarget, relinkOnFailure = relinkRequest)
    }

    /**
     * Takes the selected passage, or the saved mark being looked at, to the notebook as a quote
     * waiting for a place. Beside the book in landscape; over the reader in portrait, so the book
     * is not squeezed.
     */
    private fun addSelectionToNotebook(placement: String) {
        val book = readingBook ?: return
        val target = draftSelection ?: return
        val quote = scrapQuote(book, target, scrapbook.newId("q")) ?: return
        // With the notebook already standing in the third panel beside a comparison, the quote is
        // staged in that notebook and the comparison stays; everywhere else the notebook opens.
        val beside = notebookBesideComparison
        if (!beside && state.s("r.split") in COMPARISON_SPLITS) closeComparison()
        dismissTool()
        stageScrapQuote(quote)
        rememberBookNotebook()
        scrapbook.mode = "select"
        state = if (beside) {
            state.update("r.scrap.highlights" to false, "r.menu" to false, "r.panel" to null)
        } else if (placement == "split") {
            val style = state.s("r.splitStyle").ifEmpty { "h" }
            state.update("r.split" to "text", "r.splitStyle" to style, "r.scrap.highlights" to false,
                "r.pen.on" to false, "r.menu" to false, "r.panel" to null)
        } else {
            state.update("r.scrap.full" to true, "r.pen.on" to false, "r.menu" to false, "r.panel" to null)
        }
    }

    /**
     * Puts the selected passage, or the saved mark being looked at, at the end of the book's notebook
     * and says so on the page, which is not left. The words are let go at once, so a second touch
     * finds nothing to add; the line comes once the quote is stored.
     */
    private fun addQuoteHere() {
        val book = readingBook ?: return
        val target = draftSelection ?: return
        // The first of two readers side by side has the one open copy of a notebook.
        val pages = (leader ?: this).scrapbook
        val quote = scrapQuote(book, target, pages.newId("q")) ?: return
        dismissTool()
        state = state.update("r.scrapToast" to null)
        write { addQuote(book, quote, pages) }
    }

    /** Puts [quote] at the end of the notebook [book]'s quotes go to, and says so once it is stored. */
    private suspend fun addQuote(book: Book, quote: ScrapItem, pages: ScrapbookController, withNote: Boolean = false) {
        val chosen = preferences.getString(NOTEBOOK_OF_QUOTES + book.id, null)
        val notebook = notebookForQuotes(chosen, repository.studyNotebooks().map { it.id }) ?: bookNotebook(book).id
        sayQuoteAdded(book, notebook, quote.id, pages.storeQuote(notebook, quote), withNote)
    }

    /**
     * Puts the words of the note just kept on [mark] into the notebook, where its page was asked to.
     * The note is on its way to storage already and the quote waits in line behind it, so one that
     * finds no place leaves the note kept, and the page says which of the two there is. The wish is
     * taken back at once: a second touch finds nothing to add.
     */
    private fun quoteOfNote(mark: String) {
        if (!state.b(QUOTE_TOO)) return
        state = state.update(QUOTE_TOO to false)
        val book = readingBook ?: return
        val kept = (if (mark == NEW_NOTE) annotations.maxByOrNull { it.createdAt } else annotations.firstOrNull { it.id == mark }) ?: return
        val pages = (leader ?: this).scrapbook
        val quote = scrapQuote(book, kept.target, pages.newId("q")) ?: return
        val noted = kept.note.isNotBlank() || kept.ink.isNotEmpty()
        state = state.update(NOTE_KEPT to "", "r.scrapToast" to null)
        write {
            try {
                addQuote(book, quote, pages, withNote = noted)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (!noted) throw error
                withContext(Dispatchers.Main.immediate) {
                    if (readingBook?.id == book.id) state = state.update(NOTE_KEPT to kept.id, NOTE_KEPT_ALONE to true)
                }
            }
        }
    }

    /**
     * Puts the saved mark being looked at into the notebook whole: its words, the note written to
     * it and the hand's own lines. The mark keeps its note on the page, and no empty working note
     * opens for it.
     */
    private fun markToNotebook() {
        val book = readingBook ?: return
        val mark = annotations.firstOrNull { it.id == state.s("r.tool.id") } ?: return
        // What stands in the card goes in, as it stands there; the mark itself keeps its note.
        val note = state.noteDraft().trim()
        val ink = noteCardInk(state.list("r.tool.ink"))
        if (note.isBlank() && ink.isEmpty()) return
        val entry = StudyNoteEntry(
            id = "entry-${System.currentTimeMillis()}",
            notebookId = "",
            kind = if (ink.isNotEmpty()) "sketch" else "quote",
            body = note,
            quote = mark.target.text.trim(),
            bookId = book.id,
            bookTitle = book.title.ifBlank { book.filename },
            page = mark.target.page.coerceAtLeast(1),
            location = mark.target.encodeCitation(),
            inkPayload = ink.takeIf { it.isNotEmpty() }?.let { JSONArray(wholeNoteInk(it)).toString() },
            createdAt = System.currentTimeMillis(),
        )
        val pages = (leader ?: this).scrapbook
        dismissTool()
        write {
            val notebooks = repository.studyNotebooks().map { it.id }
            val chosen = preferences.getString(NOTEBOOK_OF_QUOTES + book.id, null)
            val notebook = notebookForQuotes(chosen, notebooks) ?: bookNotebook(book).id
            val stored = entry.copy(notebookId = notebook)
            val place = pages.storeEntry(notebook, stored)
            sayQuoteAdded(book, notebook, "q-${stored.id}", place, withNote = true)
        }
    }

    /** Tells which notebook the open book's quotes go to, or with [chosen] makes it that one. None is made for the asking. */
    private fun tellQuoteNotebook(chosen: String) {
        val book = readingBook ?: return
        if (chosen.isNotEmpty()) preferences.edit { putString(NOTEBOOK_OF_QUOTES + book.id, chosen) }
        viewModelScope.launch {
            val notebooks = repository.studyNotebooks()
            val id = notebookForQuotes(preferences.getString(NOTEBOOK_OF_QUOTES + book.id, null), notebooks.map { it.id })
            val notebook = notebooks.firstOrNull { it.id == id } ?: notebookOf(book, notebooks)
            if (readingBook?.id != book.id) return@launch
            // One that is still to be made takes the book's name.
            state = state.update(QUOTE_INTO to mapOf("id" to notebook?.id.orEmpty(), "title" to (notebook?.title ?: book.title.ifBlank { book.filename })))
            if (state.studyNotebooks().isEmpty() && notebooks.isNotEmpty()) refreshStudyNotebooks()
        }
    }

    private suspend fun sayQuoteAdded(book: Book, notebook: String, quoteId: String, place: QuotePlace, withNote: Boolean = false) {
        val title = repository.studyNotebooks().firstOrNull { it.id == notebook }?.title.orEmpty()
        withContext(Dispatchers.Main.immediate) {
            // The first notebook of all has just been made with its first quote.
            if (state.studyNotebooks().none { it.id == notebook }) refreshStudyNotebooks()
            if (readingBook?.id != book.id) return@withContext
            state = state.update("r.scrapToast" to quoteAddedFields(notebook, title, place.page, quoteId, place.madePage, withNote))
            refreshBookScrapQuotes()
        }
    }

    /** The quote just added belongs in another notebook, which is the one for this book's quotes from now on. */
    private fun moveAddedQuote(asked: String) {
        val book = readingBook ?: return
        if (!state.quoteJustAdded() || asked.isEmpty()) return
        val target = if (asked == QUOTE_NOTEBOOK_NEW) "nb-$lastCreatedNotebookMs" else asked
        val pages = (leader ?: this).scrapbook
        reduce("$CHOOSE_QUOTE_NOTEBOOK:false")
        preferences.edit { putString(NOTEBOOK_OF_QUOTES + book.id, target) }
        write {
            // Read here, after whatever was asked before this has been done.
            val from = state.s("r.scrapToast.noteId")
            val quoteId = state.s("r.scrapToast.itemId")
            if (!state.quoteJustAdded() || from == target) return@write
            val place = pages.moveQuote(from, target, quoteId, state.b("r.scrapToast.madePage"))
            if (place != null) sayQuoteAdded(book, target, quoteId, place)
        }
    }

    /** The notebook the quote went to, beside the book, with the quote picked so it can be moved. */
    private fun openAddedQuote() {
        val notebook = state.s("r.scrapToast.noteId").ifEmpty { return }
        val page = state.i("r.scrapToast.page")
        val quoteId = state.s("r.scrapToast.itemId")
        if (state.s("r.split") in COMPARISON_SPLITS) closeComparison()
        dismissTool()
        scrapbook.requestSelection(notebook, page, quoteId)
        state = state.update("r.scrapToast" to null, "r.split" to "text", "r.scrap.highlights" to false, "r.pen.on" to false,
            "r.menu" to false, "r.panel" to null, "r.pen.surface" to null)
        reduce(splitTabAction(notebook = true))
        noteOpened(notebook)
        refreshStudyNotebooks(notebook)
    }

    private fun scrapQuote(book: Book, target: TextTarget, id: String): ScrapItem? {
        val text = target.text.trim().take(1_200).takeIf(String::isNotEmpty) ?: return null
        val page = target.page.coerceAtLeast(1)
        val width = if (text.length > 330) 880f else 460f
        val title = resolveBookTitle(book.title, book.filename)
        val label = if (book.format == BookFormat.EPUB || (book.id == readingBook?.id && document is EpubDocument)) {
            getApplication<Application>().getString(io.github.zaryob.fumiha.reader.R.string.reader_epub_position) + " $page"
        } else {
            getApplication<Application>().getString(ReaderR.string.scrap_page_short, page)
        }
        return ScrapItem(
            id, "quote", 0f, 0f, width, text, bookKey = book.id, bookTitle = title,
            page = page, location = target.copy(page = page).encodeCitation(), pageLabel = label,
        )
    }

    /** The list of a book's quotes is read from storage: read any sooner it lacked the one just placed. */
    private fun readQuotesOnceSaved() {
        viewModelScope.launch {
            try {
                scrapbook.awaitWrites()
            } catch (_: IllegalStateException) {
                // The write failure is already reported; the list is read as storage has it.
            }
            refreshBookScrapQuotes()
        }
    }

    private fun refreshBookScrapQuotes(targetBookId: String? = readingBook?.id) {
        val bookId = targetBookId ?: return
        viewModelScope.launch {
            val notebooks = state.studyNotebooks().associateBy { it.id }
            val pagesByNote = repository.allStudyPages().groupBy({ it.first }, { it.second to it.third })
            val items = buildList<Map<String, Any>> {
                pagesByNote.forEach { (noteId, notePages) ->
                    val title = notebooks[noteId]?.title.orEmpty()
                    notePages.forEach { (pageIdx, payload) ->
                        decodeScrapPage(payload).items
                            .filter { it.isQuote && it.bookKey == bookId }
                            .forEach { quote ->
                                add(
                                    mapOf(
                                        "noteId" to noteId,
                                        "noteTitle" to title,
                                        "scrapPage" to pageIdx,
                                        "itemId" to quote.id,
                                        "text" to quote.text,
                                        "page" to quote.page.coerceAtLeast(1),
                                    ),
                                )
                            }
                    }
                }
            }
            if (readingBook?.id == bookId) {
                state = state.update("r.bookScrapQuotes" to items)
            }
        }
    }

    fun stageScrapQuote(item: ScrapItem) {
        scrapbook.finishEditing()
        scrapbook.pending = item
        if (scrapbook.notebookId.isEmpty()) refreshStudyNotebooks()
    }

    fun currentScrapHighlights(): List<ScrapItem> {
        val book = readingBook ?: return emptyList()
        return annotations.mapNotNull { scrapQuote(book, it.target, it.id) }.sortedBy { it.page }
    }

    fun activeScrapDragQuote(): ScrapItem? {
        // The notebook stands beside the comparison in the third panel too, so a selection can be
        // dragged into it from either book without the comparison having to change.
        val notebookInView = state.s("r.split") == "text" || notebookBesideComparison
        if (state.s("r.tool.mode") !in listOf("selection", "annotation") || !notebookInView || state.b("r.scrap.full")) return null
        val book = readingBook ?: return null
        return draftSelection?.let { scrapQuote(book, it, state.s("r.tool.id").ifEmpty { "selection" }) }
    }

    suspend fun libraryScrapHighlights(): List<ScrapItem> {
        val catalog = books.values.associateBy { it.id }
        lastWrite?.join()
        return repository.findNoteAttachments(Int.MAX_VALUE) { key, kind, id, raw ->
            val book = catalog[key] ?: return@findNoteAttachments null
            if (kind != "annotation") return@findNoteAttachments null
            ReaderAnnotation.decode(id, raw)?.let { scrapQuote(book, it.target, it.id) }
        }.sortedWith(compareBy<ScrapItem> { it.bookTitle }.thenBy { it.page })
    }

    /**
     * The notebook a book writes in: the one made for it, the one last used with it, else the one
     * in use. A book with none gets one of its own, as opening the notebook beside it does.
     */
    private suspend fun bookNotebook(book: Book): StudyNotebook = notebookChoice.withLock {
        notebookOf(book, repository.studyNotebooks())?.let { return@withLock it }
        repository.createStudyNotebook(
            id = "nb-${System.currentTimeMillis()}",
            title = book.title.ifBlank { book.filename },
            template = NotePaperTemplate(state.noteTemplate()),
            bookId = book.id,
        )
    }

    /** The one of [notebooks] that [book] writes in, if there is one yet. */
    private fun notebookOf(book: Book, notebooks: List<StudyNotebook>): StudyNotebook? =
        notebooks.firstOrNull { it.bookId == book.id }
            ?: preferences.getString(NOTEBOOK_OF_BOOK + book.id, null)?.let { id -> notebooks.firstOrNull { it.id == id } }
            ?: notebooks.firstOrNull { it.id == state.s("notes.active") }

    /** Opens the book's notebook beside it, the one the drawing split used to stand for. */
    private fun openBookNotebookBeside() {
        val book = readingBook ?: return
        viewModelScope.launch {
            if (notebookRefresh?.isActive == true) notebookRefresh?.join()
            val id = bookNotebook(book).id
            preferences.edit { putString(NOTEBOOK_OF_BOOK + book.id, id) }
            noteOpened(id)
            refreshStudyNotebooks(id)
        }
    }

    /**
     * Copies what the removed drawing split kept on this book into the book's notebook: its strokes
     * on a page of their own, and its typed note on another, once. The pad itself is left as it is,
     * so older versions and the export that prints it see the same record. What was copied is kept
     * in this device's settings only, never with the book: a backup or sync file holding a slot the
     * released versions do not read could not be read at all. Another device finds the copy by the
     * stroke ids on the notebook's synced pages.
     */
    private fun migrateSplitPad(book: Book, inkBySlot: Map<String, String>, padText: String) {
        val pad = inkBySlot[SPLIT_PAD_SLOT].orEmpty()
        if (pad.isBlank() && padText.isBlank()) return
        write {
            val notebook = bookNotebook(book)
            if (scrapbook.notebookId == notebook.id) {
                scrapbook.flush()
                scrapbook.awaitWrites()
            }
            val existing = repository.studyPages(notebook.id)
            val marker = preferences.getString(splitPadCopiedKey(book.id), null).orEmpty()
            val firstCopy = marker.isEmpty()
            val plan = planSplitPadCopy(
                existing = existing.map { (page, payload) -> SplitPadPage(page, payload) },
                template = notebook.template.id,
                padStrokesJson = pad,
                padText = padText,
                marker = marker,
                unitsPerDp = padUnitsPerDp(),
            )
            if (plan.pages.isNotEmpty()) {
                repository.saveStudyPages(notebook.id, plan.pages.map { it.page to it.payload })
            }
            if (plan.marker.isNotEmpty() && plan.marker != marker) {
                preferences.edit { putString(splitPadCopiedKey(book.id), plan.marker) }
            }
            // Later strokes from a syncing device still need the open notebook to read them again,
            // but the person is told only the first time this device moves the pad into the notebook.
            if (plan.pages.isEmpty()) return@write
            if (scrapbook.notebookId == notebook.id) scrapbook.open(notebook.id, reload = true)
            refreshStudyNotebooks(notebook.id, reload = true)
            if (firstCopy && readingBook?.id == book.id) report("El yazısı deftere taşındı")
        }
    }

    /** The pad's pen widths are screen dp; its sheet was about the reading area, here half a window. */
    private fun padUnitsPerDp(): Float {
        val metrics = getApplication<Application>().resources.displayMetrics
        val widthDp = (metrics.widthPixels / metrics.density).takeIf { it > 1f } ?: 360f
        return (SCRAP_WIDTH / (widthDp / 2f)).coerceIn(1f, 12f)
    }

    /**
     * Opens the book's notebook over the book in one step, with the way back to the page on top:
     * the notebook made for this book, else the one last used with it, else the one in use.
     * [asItIs] keeps the one that stood beside the book until now.
     */
    private fun openBookNotebook(asItIs: Boolean = false) {
        val book = readingBook ?: return
        // Full screen over the comparison keeps the second book open underneath: when the notebook
        // closes again the three panels return as they were. Elsewhere the comparison makes way.
        if (!notebookBesideComparison && state.s("r.split") in COMPARISON_SPLITS) closeComparison()
        dismissTool()
        state = state.update("r.scrap.full" to true, "r.scrap.highlights" to false, "r.pen.on" to false,
            "r.menu" to false, "r.panel" to null, "r.split" to state.s("r.split").takeIf { it.isNotEmpty() && it != "text" })
        if (asItIs) return
        viewModelScope.launch {
            val notebooks = repository.studyNotebooks()
            val id = notebooks.firstOrNull { it.bookId == book.id }?.id
                ?: preferences.getString(NOTEBOOK_OF_BOOK + book.id, null)?.takeIf { remembered -> notebooks.any { it.id == remembered } }
                ?: state.s("notes.active").ifEmpty { null }
            if (id != null && id != state.s("notes.active")) reduce("noteSelect:$id")
            if (id != null) noteOpened(id)
            refreshStudyNotebooks(id)
        }
    }

    /**
     * Opens a book with the notebook that is on screen beside it: the book in the reader, and in
     * the side page's place this notebook, not the one the book would open by itself. Asked for
     * the book the notebook already lies over, the notebook only moves from over the page to beside it.
     */
    private fun openBookBesideNotebook(id: Int) {
        val book = books[id] ?: return
        val notebookId = scrapbook.notebookId.ifEmpty { state.s("notes.active") }
        if (notebookId.isEmpty()) return
        scrapbook.pending = null
        scrapbook.cancelDrag()
        scrapbook.finishEditing()
        scrapbook.flush()
        state = state.update("r.scrap.full" to false, "r.scrap.highlights" to false)
        open(book, id, onOpened = {
            if (state.s("r.split") in COMPARISON_SPLITS) closeComparison()
            state = state.update("r.split" to "text", "r.scrap.highlights" to false, "r.pen.on" to false,
                "r.menu" to false, "r.panel" to null, "r.pen.surface" to null)
            refreshStudyNotebooks(notebookId)
        })
    }

    /** The notebook opens beside the book if it is not there already, with a blank page to write on. */
    private fun addNotebookPage() {
        // In the reader the page is written beside the book; in the notebook it is the notebook's own.
        if (state.s("screen") == "reader") {
            if (readingBook == null) return
            // The notebook already stands in the third panel beside a comparison: the page is
            // added there, and asking for the split would take the second book's place away.
            if (state.s("r.split") != "text" && !notebookBesideComparison) dispatch("split:text")
        }
        if (scrapbook.loaded) {
            scrapbook.addPage()
            return
        }
        // The notebook is still being read from the store; the page lands once it has arrived.
        viewModelScope.launch {
            notebookRefresh?.join()
            scrapbook.addPage()
        }
    }

    /** The notebook last used with the open book, opened again from that book. */
    private fun rememberBookNotebook() {
        val book = readingBook ?: return
        val id = scrapbook.notebookId.takeIf { it.isNotEmpty() } ?: return
        preferences.edit { putString(NOTEBOOK_OF_BOOK + book.id, id) }
    }

    private fun closeScrapbookOverlay() {
        rememberBookNotebook()
        scrapbook.pending = null
        scrapbook.cancelDrag()
        scrapbook.finishEditing()
        scrapbook.flush()
        state = state.update("r.scrap.full" to false)
    }

    /** Opens the passage a quote card came from; the reader then offers the way back to the page. */
    private fun openScrapSource(itemId: String) {
        val item = scrapbook.page.items.firstOrNull { it.id == itemId && it.isQuote } ?: return
        val target = decodeCitation(item.location, item.page.coerceAtLeast(1)) ?: TextTarget(item.page.coerceAtLeast(1), item.text)
        val onReader = state.s("screen") == "reader"
        val overlay = onReader && state.b("r.scrap.full")
        // Beside a comparison the notebook is the third panel, and its quotes still turn the book
        // in the first panel: the second book and the notebook stay where they are.
        val notebookInline = state.s("r.split") == "text" || notebookBesideComparison
        val inline = onReader && !overlay && notebookInline && readingBook?.id == item.bookKey && document != null
        val request = PendingRelink(scrapbook.notebookId, item.bookKey, item.bookTitle, target.page, item.id, target,
            scrapPage = scrapbook.pageIndex, returnToOverlay = overlay)
        scrapbook.finishEditing()
        scrapbook.flush()
        state = state.update("r.scrap.full" to false, "r.scrap.highlights" to false)
        val entry = books.entries.firstOrNull { (_, candidate) -> candidate.id == item.bookKey }
        if (inline) {
            state = state.update("r.returnNote" to null)
            // The book was asked for: its own tab comes to the front, not the notebook's.
            reduce(splitTabAction(notebook = false))
            openTarget(target)
        } else if (entry == null) {
            showRelinkDialog(request)
        } else {
            setNotebookReturn(request)
            open(entry.value, entry.key, citationPage = target.page, citationTarget = target, relinkOnFailure = request)
            // The book was asked for: its own tab comes to the front, not the notebook's.
            reduce(splitTabAction(notebook = false))
        }
    }

    /** Opens the book a mark listed outside it belongs to, at the mark. */
    fun openHighlight(item: ScrapItem) {
        val (id, book) = books.entries.firstOrNull { (_, candidate) -> candidate.id == item.bookKey } ?: return
        val target = decodeCitation(item.location, item.page.coerceAtLeast(1)) ?: TextTarget(item.page.coerceAtLeast(1), item.text)
        open(book, id, citationPage = target.page, citationTarget = target)
    }

    private fun setNotebookReturn(request: PendingRelink) {
        val title = state.studyNotebooks().firstOrNull { it.id == request.noteId }?.title.orEmpty()
        state = state.update("r.returnNote" to mapOf("noteId" to request.noteId, "noteTitle" to title,
            "page" to request.page, "entryId" to request.entryId, "scrapPage" to request.scrapPage,
            "overlay" to request.returnToOverlay))
    }

    private fun returnToNotebook() {
        val id = state.s("r.returnNote.noteId").ifEmpty { state.s("notes.active") }
        val page = state.value("r.returnNote.scrapPage") as? Int
        val item = state.s("r.returnNote.entryId")
        val overlay = state.b("r.returnNote.overlay") && document != null
        if (page != null) {
            preferences.edit().putInt("notes.page.$id", page).apply()
            scrapbook.requestSelection(id, page, item)
        }
        if (overlay) {
            state = state.update("r.returnNote" to null, "r.scrap.full" to true, "r.menu" to false)
        } else {
            closeDocument()
            reduce("noteReturn")
            refreshStudyNotebooks(id.ifEmpty { null })
        }
    }

    private fun showRelinkDialog(request: PendingRelink, stayInReader: Boolean = false) {
        pendingRelink = request
        val needle = request.oldBookTitle.trim()
        val candidateMatches = books.values
            .filter { candidate ->
                candidate.id != request.oldBookId &&
                    (needle.isEmpty() || candidate.title.contains(needle, ignoreCase = true) || needle.contains(candidate.title, ignoreCase = true))
            }
            .ifEmpty { books.values.filter { it.id != request.oldBookId } }
            .take(12)
            .map { it.id to it.title }
        state = state.update(
            "r.loading" to false,
            "r.err" to stayInReader,
            "screen" to if (!stayInReader && state.s("screen") == "reader") "notes" else state.s("screen"),
            "r.returnNote" to null,
            "r.tool.mode" to "relink",
            "r.tool.id" to request.noteId,
            "r.tool.text" to needle,
            "r.tool.relinkMatches" to candidateMatches,
        )
    }

    private fun relinkToBook(newBookId: String) {
        val request = pendingRelink ?: return
        val match = books.entries.firstOrNull { (_, book) -> book.id == newBookId } ?: return
        val (uiId, chosenBook) = match
        finishRelink(request, chosenBook, uiId)
    }

    fun relinkFile(uri: Uri) {
        val request = pendingRelink ?: return
        val app = getApplication<Application>()
        fileWork?.cancel()
        fileWork = viewModelScope.launch {
            report(app.getString(R.string.tools_open_file_loading))
            try {
                val chosenBook = repository.openFile(uri, null)
                updateCatalog(repository.library.value, loading = false)
                val uiId = checkNotNull(uiIds[chosenBook.id])
                finishRelink(request, chosenBook, uiId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(app.getString(R.string.tools_open_file_error))
            }
        }
    }

    private fun finishRelink(request: PendingRelink, chosenBook: Book, uiId: Int) {
        pendingRelink = null
        dismissTool()
        val app = getApplication<Application>()
        val scrapPage = request.scrapPage
        val resolvedTitle = resolveBookTitle(chosenBook.title, chosenBook.filename)
        if (scrapPage != null) {
            setNotebookReturn(request.copy(returnToOverlay = false))
            write {
                val pages = repository.studyPages(request.noteId)
                val updatedPages = pages.mapNotNull { (idx, payload) ->
                    val decoded = decodeScrapPage(payload)
                    var changed = false
                    val newItems = decoded.items.map { item ->
                        val matches = item.id == request.entryId ||
                            (request.oldBookId.isNotEmpty() && item.bookKey == request.oldBookId)
                        if (matches) {
                            changed = true
                            item.copy(bookKey = chosenBook.id, bookTitle = resolvedTitle)
                        } else item
                    }
                    if (changed) idx to decoded.copy(items = newItems).encode() else null
                }
                if (updatedPages.isNotEmpty()) repository.saveStudyPages(request.noteId, updatedPages)
            }
            open(chosenBook, uiId, citationPage = request.page, citationTarget = request.target, relinkOnFailure = request) {
                if (scrapbook.notebookId == request.noteId) {
                    scrapbook.goTo(scrapPage)
                    scrapbook.edit { page ->
                        page.copy(items = page.items.map { item ->
                            val matches = item.id == request.entryId ||
                                (request.oldBookId.isNotEmpty() && item.bookKey == request.oldBookId)
                            if (matches) item.copy(bookKey = chosenBook.id, bookTitle = resolvedTitle) else item
                        })
                    }
                    scrapbook.flush()
                }
                report(app.getString(R.string.tools_relink_success))
            }
            return
        }
        val noteTitle = state.studyNotebooks().firstOrNull { it.id == request.noteId }?.title.orEmpty()
        // A book chosen again from the library has no note to carry over; nothing else is relinked.
        if (request.noteId.isNotEmpty() || request.entryId.isNotEmpty()) {
            write {
                repository.relinkStudyBook(
                    oldBookId = request.oldBookId.ifBlank { null },
                    newBookId = chosenBook.id,
                    newBookTitle = chosenBook.title,
                    oldBookTitle = request.oldBookTitle,
                    entryId = request.entryId.ifBlank { null },
                )
                refreshStudyNotebooks(request.noteId.ifEmpty { null })
            }
        }
        report(app.getString(R.string.tools_relink_success))
        state = state.update(
            "r.returnNote" to mapOf("noteId" to request.noteId, "noteTitle" to noteTitle, "page" to request.page,
                "entryId" to request.entryId),
        )
        open(chosenBook, uiId, citationPage = request.page, citationTarget = request.target)
    }

    private data class PendingRelink(
        val noteId: String,
        val oldBookId: String,
        val oldBookTitle: String,
        val page: Int,
        val entryId: String,
        val target: TextTarget?,
        val scrapPage: Int? = null,
        val returnToOverlay: Boolean = false,
    )

    private data class ReadingPosition(val location: String, val progress: Int)
    private data class ReadingSession(
        val book: String,
        val started: Long,
        val elapsedStarted: Long,
        val lastActive: Long = elapsedStarted,
    )
    private data class CatalogNoteMatch(val id: String, val bookId: String, val kind: String, val mark: ReaderAnnotation?, val text: String)
    private data class ShownPdf(val viewport: PdfViewport, val frame: PdfFrame)
}

/** The search tabs that look through notes, and those that look through notebooks; "all" is a phone's one list. */
private val NOTE_SEARCH_TABS = setOf("notes", "all")
private val NOTEBOOK_SEARCH_TABS = setOf("notebooks", "all")

/** How long a page rests before its first letter is asked for, and how long it is given to answer. */
/** The longest the line under the sentence read aloud waits for a page that turns. */
private const val SPEECH_TURN_MS = 900L
private const val EPUB_LETTER_REST_MS = 300L
private const val INK_HOLD_MOST_MS = 6_000L
private const val EPUB_LETTER_WAIT_MS = 1_500L
/** How long a page takes at least to begin its new shape, how often it is then asked, and how long between. */
private const val EPUB_LETTER_SHAPE_MS = 180L
private const val EPUB_LETTER_ASKS = 8
private const val EPUB_LETTER_AGAIN_MS = 120L

/** What the pen does to a page: after one of these, undoing belongs to the page it was done on. */
/** How long the pen rests before the strokes just written are told their text, and the longest a writing hand is waited on. */
private const val INK_ANCHOR_REST_MS = 300L
private const val INK_ANCHOR_LONGEST_MS = 2_000L
/** How long a page is given to say which text a note stands by. */
private const val INK_ANCHOR_WAIT_MS = 3_000L
/** How long before a page that gave no answer about a note is asked about it again. */
private const val INK_ANCHOR_AGAIN_MS = 700L
/**
 * How long a page laid out anew is left before it is asked where its text is, how long before it is
 * asked again to be sure, and how long before one that cannot answer yet is; and how many times in all.
 */
private const val INK_PLACES_LAID_MS = 400L
private const val INK_PLACES_SURE_MS = 200L
private const val INK_PLACES_SOON_MS = 10L
private const val INK_PLACES_AGAIN_MS = 60L
private const val INK_PLACES_ASKS = 60
/** How far the shape of the page's view may be from the shape of the ink's and still be the same view. */
private const val INK_VIEW_SHAPE_SLACK = 0.02f
private const val INK_ID_COUNTS = 36 * 36

/** How long a chosen word stays as it is before its meaning is looked for. */
private const val MEANING_REST_MS = 150L

private val INK_WRITES = setOf("ink", "inkFill", "inkTextCommit", "eraseink", "eraseInkAt", "eraseInkBatch", "eraseInkCarried", "inkCopy", "clearink")

/** One going to the words at [target]: a new one each time, so the same words light up again. */
class LitPlace(val target: TextTarget) {
    private val at = android.os.SystemClock.uptimeMillis()

    /** Whether they are still to be lit. Left before they were, they are not lit at a later visit. */
    val fresh: Boolean get() = android.os.SystemClock.uptimeMillis() - at < 6_000
}

/** The line of things waiting to be saved; two readers side by side share one. */
private class WriteQueue {
    var last: Job? = null
}

/** The most letters made ahead at once: about two hours of speech. */
private const val PREPARED_LETTERS = 110_000
/** How many letters of a book its language is judged by. */
private const val LANGUAGE_SAMPLE = 1_600
private const val NOTICE_MS = 9_000L

/** Some ten minutes of speech. */
private const val AHEAD_LETTERS = 9_000

/** Some minute of speech. */
private const val SOON_LETTERS = 1_000
private const val SPOKEN_NAMES = "speech.names"
private const val SYNC_OFFERED = "sync.offered"

/** How long the reading speed must stand still before the sentence is spoken again at it. */
private const val SPEED_SETTLE_MS = 500L

/** How many paragraphs from the top of the page a chosen passage is looked for in. */
private const val PASSAGE_SEARCH_LIMIT = 80

private const val POSITION_WRITE_INTERVAL_MS = 500L
private const val INK_PDF_EXPORT_BOOK = "inkPdfExportBook"
private const val NOTES_EXPORT_BOOK = "notesExportBook"
private const val STUDY_EXPORT_NOTEBOOK = "studyExportNotebook"
private val EPUB_PRESET_KEYS = setOf("r.f.size", "r.f.line", "r.f.margin", "r.f.marginTop", "r.f.marginBottom", "r.f.weight")
private val LIBRARY_FILTER_GROUPS = listOf("status", "fmt", "tag", "series", "author")

private fun folderKey(source: String, folder: String): String = "$source\n$folder"

private const val INK_MARK_PREVIEW_LENGTH = 90

/** Minutes without a touch before a reader left open goes to sleep, until the reader picks another. */
internal const val DEFAULT_SLEEP_MINUTES = 30

/** How long a book may lie open and untouched before the time stops counting as reading. */
internal const val READING_IDLE_MILLIS = 5 * 60_000L

/** How far from a pen mark on an EPUB page, in view pixels, a finger may tap and still open it. */
private const val EPUB_MARK_SLOP_PX = 18f
private const val EPUB_FLOW_KEY = "r.flow"

/** How long a page stands before it is asked for the words of a bookmark on it. */
private const val BOOKMARK_WORDS_WAIT_MS = 700L

/** How a text file's letters are read: for one book under its prefix, for the others under this name alone. */
private const val TEXT_ENCODING_KEY = "r.a.enc"
/** Before a book's id: whether the offer to read that PDF as text has been answered. */
private const val PDF_TEXT_OFFER_KEY = "pdf-text-offer:"
private const val EPUB_FLOW_SETTLE_MS = 600L

/**
 * Extracts only the text currently visible inside the paginated EPUB WebView viewport
 * (`0..window.innerWidth` × `0..window.innerHeight`), grouped by block element so paragraph breaks
 * are preserved and turning pages translates the new page rather than the start of the chapter.
 */
private const val EPUB_VISIBLE_PAGE_TEXT_SCRIPT = """(function () {
  if (!document.body) return '';
  var vw = window.innerWidth || 0, vh = window.innerHeight || 0;
  if (vw <= 0 || vh <= 0) return (document.body.innerText || '').slice(0, 4000);
  var blockTags = { P:1, DIV:1, LI:1, BLOCKQUOTE:1, H1:1, H2:1, H3:1, H4:1, H5:1, H6:1, SECTION:1, ARTICLE:1, PRE:1, TR:1, TD:1, TH:1, DT:1, DD:1, CAPTION:1, FIGCAPTION:1 };
  function blockOf(node) {
    var el = node.parentElement;
    while (el && el !== document.body && !blockTags[(el.tagName || '').toUpperCase()]) el = el.parentElement;
    return el || document.body;
  }
  var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  var range = document.createRange();
  // Japanese and Chinese are written without spaces: there each letter is on the page or off it.
  var wide = /[\u3000-\u30ff\u3400-\u9fff\uf900-\ufaff\uff00-\uffef]/;
  var tokenRe = /[\u3000-\u30ff\u3400-\u9fff\uf900-\ufaff\uff00-\uffef]|[^\s\u3000-\u30ff\u3400-\u9fff\uf900-\ufaff\uff00-\uffef]+/g;
  // A page of vertical lines covers the lines its edges cut; those are not on it.
  var pages = window.__fumihaPages;
  function shown(r) {
    if (r.width <= 0 || r.height <= 0 || r.bottom <= 2 || r.top >= vh - 2) return false;
    return pages ? pages.side(r) === 0 : r.right > 2 && r.left < vw - 2;
  }
  var blocks = [];
  var lastBlock = null;
  var currentText = '';
  var gapAfter = false;
  var node;
  while ((node = walker.nextNode())) {
    var parent = node.parentElement;
    var tag = parent ? (parent.tagName || '').toUpperCase() : '';
    if (parent && (tag === 'SCRIPT' || tag === 'STYLE' || parent.closest('rt,rp'))) continue;
    var val = node.nodeValue;
    if (!val) continue;
    if (!/\S/.test(val)) {
      if (currentText) gapAfter = true;
      continue;
    }
    range.selectNodeContents(node);
    var nb = range.getBoundingClientRect();
    if (!nb || nb.width <= 0 || nb.height <= 0) continue;
    if (nb.right <= 2 || nb.left >= vw - 2 || nb.bottom <= 2 || nb.top >= vh - 2) continue;
    var blk = blockOf(node);
    var before = node.previousSibling;
    var joined = !!before && before.nodeType === 1 && before.className === 'fh-h';
    tokenRe.lastIndex = 0;
    var prevEnd = 0;
    var m;
    while ((m = tokenRe.exec(val)) !== null) {
      var hasSpace = gapAfter || /\s/.test(val.slice(prevEnd, m.index));
      gapAfter = false;
      prevEnd = m.index + m[0].length;
      range.setStart(node, m.index);
      range.setEnd(node, prevEnd);
      var list = range.getClientRects();
      var visible = false;
      for (var k = 0; k < list.length; k++) {
        if (shown(list[k])) {
          visible = true;
          break;
        }
      }
      if (visible) {
        if (blk !== lastBlock && currentText) {
          blocks.push(currentText);
          currentText = '';
          hasSpace = false;
        }
        lastBlock = blk;
        // A word the page has marked for breaking is in pieces; they are one word.
        if (currentText && hasSpace && !(joined && m.index === 0) &&
            !(wide.test(currentText.charAt(currentText.length - 1)) && wide.test(m[0].charAt(0)))) {
          currentText += ' ';
        }
        currentText += m[0];
      }
    }
    if (prevEnd < val.length && /\s/.test(val.slice(prevEnd)) && currentText) gapAfter = true;
  }
  if (currentText) blocks.push(currentText);
  return blocks.join('\n\n').slice(0, 6000);
})()"""

/**
 * Reads the words under marked lines of an EPUB page. Each line is [left, right, y] in the page
 * view's pixels; the text between the two ends is taken, widened to whole words, and the lines are
 * joined in order.
 */
private const val EPUB_MARK_TEXT_SCRIPT = """(function (lines) {
  var ratio = window.devicePixelRatio || 1;
  function word(ch) { return !!ch && /[\p{L}\p{N}'’-]/u.test(ch); }
  function at(x, y) {
    if (document.caretRangeFromPoint) return document.caretRangeFromPoint(x, y);
    var p = document.caretPositionFromPoint && document.caretPositionFromPoint(x, y);
    if (!p) return null;
    var r = document.createRange(); r.setStart(p.offsetNode, p.offset); return r;
  }
  var out = [];
  lines.forEach(function (line) {
    var y = line[2] / ratio;
    var a = at(line[0] / ratio + 1, y), b = at(line[1] / ratio - 1, y);
    if (!a || !b) return;
    var range = document.createRange();
    try {
      range.setStart(a.startContainer, a.startOffset);
      range.setEnd(b.startContainer, b.startOffset);
      if (range.collapsed) { range.setStart(b.startContainer, b.startOffset); range.setEnd(a.startContainer, a.startOffset); }
    } catch (e) { return; }
    var s = range.startContainer, e = range.endContainer;
    if (s.nodeType === 3) { var i = range.startOffset; while (i > 0 && word(s.data[i - 1])) i--; range.setStart(s, i); }
    if (e.nodeType === 3) { var j = range.endOffset; while (j < e.data.length && word(e.data[j])) j++; range.setEnd(e, j); }
    var text = range.toString().replace(/\s+/g, ' ').trim();
    if (text) out.push(text);
  });
  return out.join(' ');
})(/*LINES*/)"""

/**
 * Finds the visible word rectangles enclosed by a drawn loop (in EPUB view pixels) and merges
 * neighbouring words on each visual line into [left, top, right, bottom] view-pixel boxes.
 */
private const val EPUB_CIRCLE_BOXES_SCRIPT = """(function (loop) {
  if (!loop || loop.length < 3 || !document.body) return '[]';
  var ratio = window.devicePixelRatio || 1;
  var poly = loop.map(function (p) { return [p[0] / ratio, p[1] / ratio]; });
  var minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
  for (var i = 0; i < poly.length; i++) {
    if (poly[i][0] < minX) minX = poly[i][0];
    if (poly[i][0] > maxX) maxX = poly[i][0];
    if (poly[i][1] < minY) minY = poly[i][1];
    if (poly[i][1] > maxY) maxY = poly[i][1];
  }
  function inPoly(x, y) {
    var inside = false;
    for (var i = 0, j = poly.length - 1; i < poly.length; j = i++) {
      var xi = poly[i][0], yi = poly[i][1], xj = poly[j][0], yj = poly[j][1];
      if ((yi > y) !== (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside;
    }
    return inside;
  }
  var vw = window.innerWidth || 0, vh = window.innerHeight || 0;
  var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  var range = document.createRange();
  var wordRe = /[\p{L}\p{N}'’-]+/gu;
  var rects = [];
  var node;
  while ((node = walker.nextNode())) {
    var val = node.nodeValue;
    if (!val || !/\S/.test(val)) continue;
    range.selectNodeContents(node);
    var nb = range.getBoundingClientRect();
    if (!nb || nb.width <= 0 || nb.height <= 0) continue;
    if (nb.right < minX || nb.left > maxX || nb.bottom < minY || nb.top > maxY) continue;
    if (nb.right < 0 || nb.left > vw || nb.bottom < 0 || nb.top > vh) continue;
    wordRe.lastIndex = 0;
    var m;
    while ((m = wordRe.exec(val)) !== null) {
      range.setStart(node, m.index);
      range.setEnd(node, m.index + m[0].length);
      var list = range.getClientRects();
      for (var k = 0; k < list.length; k++) {
        var r = list[k];
        if (r.width <= 0 || r.height <= 0) continue;
        var cy = (r.top + r.bottom) * 0.5;
        var lx = r.left + r.width * 0.2, rx = r.right - r.width * 0.2;
        if (lx >= minX && rx <= maxX && cy >= minY && cy <= maxY && inPoly(lx, cy) && inPoly(rx, cy)) {
          rects.push({ l: r.left, t: r.top, r: r.right, b: r.bottom });
        }
      }
    }
  }
  if (!rects.length) return '[]';
  rects.sort(function (a, b) { return a.t - b.t || a.l - b.l; });
  var lines = [];
  for (var idx = 0; idx < rects.length; idx++) {
    var rc = rects[idx];
    var cy = (rc.t + rc.b) * 0.5;
    var h = rc.b - rc.t;
    var merged = false;
    for (var li = 0; li < lines.length; li++) {
      var ln = lines[li];
      var lcy = (ln.t + ln.b) * 0.5;
      var lh = ln.b - ln.t;
      if (Math.abs(cy - lcy) <= Math.min(h, lh) * 0.6) {
        if (rc.l < ln.l) ln.l = rc.l;
        if (rc.t < ln.t) ln.t = rc.t;
        if (rc.r > ln.r) ln.r = rc.r;
        if (rc.b > ln.b) ln.b = rc.b;
        merged = true;
        break;
      }
    }
    if (!merged) lines.push({ l: rc.l, t: rc.t, r: rc.r, b: rc.b });
  }
  lines.sort(function (a, b) { return a.t - b.t; });
  return JSON.stringify(lines.map(function (ln) {
    return [ln.l * ratio, ln.t * ratio, ln.r * ratio, ln.b * ratio];
  }));
})(/*LOOP*/)"""

/** Before a book's id: the preference that keeps how many positions a reflowed book has. */
/** How long a finished book waits for what reading it took before its cover closes. */
private const val FINISHED_READ_WAIT_MS = 300L
private const val BOOK_LENGTH = "book.length."

/** What was being written over a book's page when the app was left, by the book's id. */
private const val OPEN_DRAFTS = "reader.drafts."

/** Before a book's id: the preference that keeps the notebook last used from that book. */
private const val NOTEBOOK_OF_BOOK = "notes.book."
/** The notebook last chosen for the quotes of a book, which may be another than the one made for it. */
private const val NOTEBOOK_OF_QUOTES = "notes.quotes."

/** Moves of the progress rail closer together than this are one drag, and one step back. */
private const val SEEK_SETTLE_MS = 4_000L

/** How often, and how long apart, a loaded chapter that shows no page is asked again and redrawn. */
private const val EPUB_BLANK_ATTEMPTS = 6
private const val EPUB_BLANK_WAIT_MS = 500L

/** How long a page paper is spared after it is made, while its notebook may not be stored yet. */
private const val PAGE_PAPER_GRACE_MS = 60 * 60 * 1000L

/** The faster voice was asked for once on a connection paid for by the megabyte. */
private const val FASTER_VOICE_OFFERED = "speech.fasterAsked"
private const val SETTINGS_CHANGED_AT = "sync.settingsAt"
/** Saving goes on after the screen that asked for it has gone; see ReadingModel.write. */
private val SAVING = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** The automatic syncs on opening and leaving the app come no closer together than this. */
private const val DRIVE_QUIET_GAP_MS = 2 * 60_000L
/** The sleep timer's choice that stops the reading where the chapter ends. */
internal const val SLEEP_CHAPTER = -1
private const val SLEEP_FADE_MS = 20_000L
private const val SLEEP_CHAPTER_FADE_MS = 1_500L
private const val SLEEP_FADE_STEPS = 10
private const val DRIVE_LEAVING_GAP_MS = 15_000L

/**
 * The pen after the split changes. Opening the drawing split leaves the pen in the person's hand
 * as it was; it never puts it there for a finger that only wanted to turn the book's page.
 */
internal fun penAfterSplitChange(next: String?, penWasOn: Boolean): Boolean =
    if (next == "ink") penWasOn else false

/**
 * The page a text-flow note is on now, from the offset its locator keeps and the pages laid out
 * now. The stored page is only a fallback: it was true when the note was written, not after the
 * type changed.
 */
internal fun pagedNotePage(fallbackPage: Int, locator: String?, pages: List<IntRange>?): Int {
    val offset = decodePagedOffset(locator)?.first ?: return fallbackPage
    if (pages.isNullOrEmpty()) return fallbackPage
    return (pages.indexOfFirst { offset <= it.last }.takeIf { it >= 0 } ?: pages.lastIndex) + 1
}
