package io.github.zaryob.fumiha.ios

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
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.engine.TurkishWordAutomaton
import io.github.zaryob.fumiha.engine.loadTurkishWordAutomaton
import io.github.zaryob.fumiha.engine.looksLikeTurkishOcrPage
import io.github.zaryob.fumiha.engine.restoreTurkishOcrText
import io.github.zaryob.fumiha.prototype.data.CUSTOM_THEME_COUNT
import io.github.zaryob.fumiha.prototype.data.CatalogNoteKind
import io.github.zaryob.fumiha.prototype.data.CatalogNoteResult
import io.github.zaryob.fumiha.prototype.data.CatalogReadingStats
import io.github.zaryob.fumiha.prototype.data.CatalogView
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.DemoShelf
import io.github.zaryob.fumiha.prototype.data.DictionarySource
import io.github.zaryob.fumiha.prototype.data.InkProjection
import io.github.zaryob.fumiha.prototype.data.ReaderResult
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.decodeStudyInk
import io.github.zaryob.fumiha.prototype.data.encodeStudyInk
import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import io.github.zaryob.fumiha.prototype.data.inkFields
import io.github.zaryob.fumiha.prototype.data.readerPenPresetKeys
import io.github.zaryob.fumiha.prototype.library.CalibreDialogState
import io.github.zaryob.fumiha.prototype.library.CatalogCovers
import io.github.zaryob.fumiha.prototype.library.LocalCatalogCovers
import io.github.zaryob.fumiha.prototype.library.PrototypeLibrary
import io.github.zaryob.fumiha.prototype.library.SharedCalibreCatalogDialog
import io.github.zaryob.fumiha.prototype.reader.DeviceVoice
import io.github.zaryob.fumiha.prototype.reader.DeviceVoicesPage
import io.github.zaryob.fumiha.prototype.reader.PdfOcrRun
import io.github.zaryob.fumiha.prototype.reader.PdfOcrSnapshot
import io.github.zaryob.fumiha.prototype.reader.PdfOcrView
import io.github.zaryob.fumiha.prototype.reader.PdfTextDialog
import io.github.zaryob.fumiha.prototype.reader.PrototypeReader
import io.github.zaryob.fumiha.prototype.reader.SharedBookMap
import io.github.zaryob.fumiha.prototype.reader.SharedBookMapEntry
import io.github.zaryob.fumiha.prototype.reader.SharedBookMapSnapshot
import io.github.zaryob.fumiha.prototype.reader.SharedExportedFileBanner
import io.github.zaryob.fumiha.prototype.reader.SharedReaderToolDialog
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PrototypeTheme
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.posix.memcpy

interface FumihaIosPlatform {
    fun handleAction(action: String, state: UiState): Boolean
    fun createReaderPageView(bookId: Int, page: Int): UIView
    fun updateReaderPageView(view: UIView, state: UiState)
    fun createComparisonPageView(): UIView
    fun updateComparisonPageView(view: UIView, bookId: Int, page: Int, background: String)
    fun loadCoverBytes(bookId: Int): ByteArray?
    fun loadPageThumbnailBytes(bookId: Int, page: Int): ByteArray?
}

class FumihaIosController(private val platform: FumihaIosPlatform) {
    var state: UiState by mutableStateOf(initialIosState())
    var coverRevision: Long by mutableLongStateOf(0L)

    internal var handles by mutableStateOf<PdfHandles?>(null)

    fun projectSelection(x1: Float, top: Float, height1: Float, x2: Float, bottom: Float, height2: Float) {
        handles = if (height1 > 0 && height2 > 0) {
            PdfHandles(Offset(x1, top), height1, Offset(x2, bottom), height2)
        } else null
    }

    fun currentState(): UiState = state

    fun replaceState(next: UiState) {
        state = next
    }

    fun reduceAction(action: String) {
        state = state.reduce(action)
    }

    fun dispatch(action: String) {
        if (voices != null && (action == "dismissTool" || action == "back")) {
            voices = null
            return
        }
        if (action == "closeBookMap" || action.startsWith("pdfPreview:")) {
            bookMap = null
        }
        if (action.startsWith("pdfTextSize:")) {
            textSize = (textSize + action.substringAfter(':').toInt()).coerceIn(14, 32)
            return
        }
        if (action == "closePdfText") pageText = null
        if (!platform.handleAction(action, state)) {
            state = state.reduce(action)
        }
    }

    fun updateOrientation(landscape: Boolean) {
        if (state.b("r.landscape") != landscape) state = state.update("r.landscape" to landscape)
    }

    fun bumpCovers() {
        coverRevision++
    }

    fun projectPage(book: Int, page: Int, left: Float, top: Float, width: Float, height: Float) {
        if (book != state.i("r.book") || page != state.i("r.page") || width <= 0f || height <= 0f) return
        val projection = InkProjection(left, top, width, height)
        if (state.i("r.inkPage") != page || state.value("r.inkProjection") != projection) {
            state = state.update("r.inkPage" to page, "r.inkProjection" to projection)
        }
    }

    fun restoreInk(slot: String, strokes: List<Map<String, Any>>) {
        val book = state.i("r.book")
        val path = when {
            slot == "notebook" -> "r.splitInk.$book"
            slot.toIntOrNull() in 1..state.document.pages -> "r.ink.$book:$slot"
            else -> return
        }
        state = state.update(path to strokes)
    }

    /** Both erasing several lines and undoing that erase write a single attachment. */
    fun editInk(action: String): String? {
        val previous = state
        state = state.reduce(action)
        val book = state.i("r.book")
        val page = state.inkSheet()
        val pagePath = "r.ink.$book:$page"
        val splitPath = "r.splitInk.$book"
        val split = when {
            previous.value(pagePath) != state.value(pagePath) -> false
            previous.value(splitPath) != state.value(splitPath) -> true
            else -> return null
        }
        val path = if (split) splitPath else pagePath
        state = state.update(
            "r.inkHistory.$path.undo" to state.canUndoInk(split),
            "r.inkHistory.$path.redo" to state.canRedoInk(split),
        )
        return if (split) "notebook" else page.toString()
    }

    internal var voices by mutableStateOf<List<DeviceVoice>?>(null)

    fun showVoices(options: List<DeviceVoice>) { voices = options }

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
        val results = pages.zip(excerpts) { page, text -> ReaderResult(page.toString(), text, page) }
        state = state.update("r.search.query" to query, "r.search.results" to results,
            "r.search.status" to status, "r.tocPage" to 0)
    }

    fun makeViewController(): UIViewController = ComposeUIViewController {
        FumihaIosAppRoot(controller = this, platform = platform)
    }
}

internal data class PageText(val page: Int, val text: String?, val recognized: Boolean, val failed: Boolean)

@Composable
private fun FumihaIosAppRoot(
    controller: FumihaIosController,
    platform: FumihaIosPlatform,
) {
    val state = controller.state
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var pageOrigin by remember { mutableStateOf(Offset.Zero) }
    val covers = remember(controller.coverRevision, platform) {
        CatalogCovers(controller.coverRevision) { id ->
            withContext(Dispatchers.Default) {
                platform.loadCoverBytes(id)?.let(::decodeCoverBitmap)
            }
        }
    }
    PrototypeTheme(
        labels = state.b("labels"),
        leftHand = state.leftHand,
        dispatch = controller::dispatch,
    ) {
        CompositionLocalProvider(LocalCatalogCovers provides covers) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Paper)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .onGloballyPositioned { rootOrigin = it.positionInRoot() }
                    .onSizeChanged { controller.updateOrientation(it.width > it.height) },
            ) {
                when (state.s("screen")) {
                    "reader", "zones", "qbset" -> PrototypeReader(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        comparisonContent = { mod ->
                            val compareBook = state.i("r.compare.book")
                            val comparePage = state.i("r.compare.page", 1)
                            val bg = state.readingBackground()
                            UIKitView(
                                factory = { platform.createComparisonPageView() },
                                update = { view -> platform.updateComparisonPageView(view, compareBook, comparePage, bg) },
                                modifier = mod,
                            )
                        },
                        pageContent = { mod ->
                            if (state.i("r.pdf.grid", 1) > 1) {
                                PdfThumbnailGrid(state, platform, controller::dispatch, mod)
                            } else {
                                val bookId = state.i("r.book")
                                val page = state.i("r.page", 1)
                                UIKitView(
                                    factory = { platform.createReaderPageView(bookId, page) },
                                    update = { view -> platform.updateReaderPageView(view, state) },
                                    modifier = mod.onGloballyPositioned { pageOrigin = it.positionInRoot() },
                                )
                            }
                        },
                    )
                    else -> PrototypeLibrary(state = state, modifier = Modifier.fillMaxSize(), supportedFormats = "PDF · EPUB · CBZ · CBR · TXT · FB2 · MOBI · DJVU")
                }
                controller.voices?.let { DeviceVoicesPage(it, state.s("r.tool.voice"), controller::dispatch) }
                controller.bookMap?.let { SharedBookMap(it, controller::dispatch) }
                controller.ocr?.let { PdfOcrView(it, controller::dispatch) }
                controller.pageText?.let {
                    PdfTextDialog(it.page, state.document.pages, controller.textSize, it.text,
                        it.recognized, it.failed, controller::dispatch)
                }
                if (state.s("r.tool.mode").isNotEmpty()) {
                    val handles = controller.handles?.takeIf { state.s("r.tool.mode") == "selection" }
                    val origin = pageOrigin - rootOrigin
                    SharedReaderToolDialog(state = state, dispatch = controller::dispatch,
                        selectionBottomPx = handles?.let { origin.y + it.end.y })
                    if (handles != null) {
                        PdfHandle(controller, origin, handles.start, handles.firstHeight, start = true)
                        PdfHandle(controller, origin, handles.end, handles.lastHeight, start = false)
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
                    SharedExportedFileBanner(
                        fileName = exportedName,
                        onOpen = { controller.dispatch("openExportedFile") },
                        onDismiss = { controller.dispatch("set:exportedFileUri:") },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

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
                onDragStart = { point = anchor },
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
    .withCatalog(emptyList(), CatalogView(loading = false, appVersion = "1.0"))
    .update("screen" to "library", "lib.view" to "cover", "r.quick" to false)

fun applyCatalogSnapshot(
    state: UiState,
    books: List<DemoBook>,
    shelves: List<DemoShelf>,
    recent: List<DemoBook>,
    loading: Boolean,
    appVersion: String,
): UiState = state.withCatalog(
    books = books,
    catalog = CatalogView(
        shelves = shelves,
        recent = recent,
        loading = loading,
        appVersion = appVersion,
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
): UiState {
    val safePages = totalPages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, safePages)
    val progress = ((safePage * 100f) / safePages).toInt().coerceIn(0, 100)
    return state
        .reduce("open:$bookId")
        .withDocument(DocumentTimeline(pages = safePages, chapters = chapters, passages = emptyList()))
        .update(
            "screen" to "reader",
            "r.book" to bookId,
            "r.page" to safePage,
            "r.prev" to safePage,
            "r.bms" to bookmarks,
            "r.progress" to progress,
            "r.ink" to null, "r.splitInk" to null, "r.inkHistory" to null,
            "r.undoInk" to null, "r.redoInk" to null, "r.undoSplitInk" to null, "r.redoSplitInk" to null,
            "r.split" to null, "r.pen.on" to false, "r.inkPage" to 0, "r.inkProjection" to null,
            "r.loading" to false,
            "r.err" to false,
            "r.menu" to false,
            "r.panel" to null,
            "r.tool.mode" to "", "r.tool.id" to "", "r.tool.text" to "", "r.tool.note" to "",
            "r.tool.ink" to null, "r.tool.undo" to null, "r.pdf.select" to false,
            "r.epub" to isReflowable,
            "r.searchSupported" to true,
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
): UiState {
    val total = state.document.pages.coerceAtLeast(1)
    val safePage = page.coerceIn(1, total)
    val progress = ((safePage * 100f) / total).toInt().coerceIn(0, 100)
    val base = state.update(
        "r.page" to safePage,
        "r.progress" to progress,
    )
    return if (bookmarks != null) base.update("r.bms" to bookmarks) else base
}

fun setMessageInState(state: UiState, message: String): UiState = state.update("msg" to message)

fun applyReadingStats(
    state: UiState,
    todayMillis: Long,
    daysMillis: List<Long>,
    totalMillis: Long,
    booksMillis: Map<Int, Long>,
): UiState = state.update("readingStats" to CatalogReadingStats(todayMillis, daysMillis, totalMillis, booksMillis))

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
)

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

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier.fillMaxSize().background(PaperTint),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(totalPages, key = { it + 1 }) { index ->
            val pageNumber = index + 1
            val isCurrent = pageNumber == currentPage
            val bitmap by produceState<ImageBitmap?>(initialValue = null, bookId, pageNumber) {
                value = withContext(Dispatchers.Default) {
                    platform.loadPageThumbnailBytes(bookId, pageNumber)?.let(::decodeCoverBitmap)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaperLift)
                    .border(if (isCurrent) 2.dp else 1.dp, if (isCurrent) Ink else InkSecondary.copy(alpha = 0.25f))
                    .clickable { dispatch("previewJump:$pageNumber") }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).background(Paper),
                    contentAlignment = Alignment.Center,
                ) {
                    val img = bitmap
                    if (img != null) {
                        Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    } else {
                        Text("$pageNumber", color = InkSecondary, fontSize = 13.sp)
                    }
                }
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
): UiState {
    val safePages = pages.coerceAtLeast(1)
    val safePage = state.i("r.page", 1).coerceIn(1, safePages)
    val progress = ((safePage * 100f) / safePages).toInt().coerceIn(0, 100)
    return state
        .withDocument(DocumentTimeline(pages = safePages, chapters = chapters, passages = emptyList()))
        .update("r.page" to safePage, "r.progress" to progress, "r.search.results" to emptyList<ReaderResult>(), "r.search.status" to "")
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
