package io.github.zaryob.fumiha.reader

import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import io.github.zaryob.fumiha.reader.resources.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.Choice
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.encodeFormText
import io.github.zaryob.fumiha.state.minutesLeftInBook
import io.github.zaryob.fumiha.state.minutesLeftInChapter
import io.github.zaryob.fumiha.state.readerTabs
import io.github.zaryob.fumiha.state.touchZoneIndex
import io.github.zaryob.fumiha.state.pdfSpread
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.CitationPill
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.pageTurn
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.motionSpec
import androidx.compose.animation.togetherWith
import io.github.zaryob.fumiha.core.ui.appearSoftly
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.formatOneDecimal
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.tr
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// E Ink repaints slowly, so a dragged selection is re-read a few times a second, not every frame.
private val STATUS_ROW_HEIGHT = 48.dp
/**
 * The one bar's width in a wide, low window: a 48 dp target with room for its rule against the
 * page. `WindowLayout.usesSideBar` decides when it is drawn.
 */
internal val SideBarWidth = 56.dp
/** The status line stays under the page, thin enough to leave nearly the whole height to it. */
internal val SideStatusHeight = 24.dp
private const val SELECTION_DRAG_INTERVAL_MS = 120L
private const val FILL_HINT_DURATION_MS = 3000L

@Composable
fun PrototypeReader(
    state: UiState,
    modifier: Modifier = Modifier,
    comparisonContent: (@Composable (Modifier) -> Unit)? = null,
    pageContent: (@Composable (Modifier) -> Unit)? = null,
) {
    when (state.s("screen")) {
        "zones" -> ZonesScreen(state, modifier)
        "qbset" -> QuickSettings(state, modifier)
        else -> when {
            state.b("r.err") -> ReaderError(state, modifier)
            state.b("r.loading") -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.reader_opening))
            }
            else -> ReadingScreen(state, modifier, pageContent, comparisonContent)
        }
    }
}

@Composable
private fun ReadingScreen(
    state: UiState,
    modifier: Modifier,
    pageContent: (@Composable (Modifier) -> Unit)?,
    comparisonContent: (@Composable (Modifier) -> Unit)?,
) {
    val book = state.books.firstOrNull { it.id == state.i("r.book") } ?: return
    val window = LocalWindowLayout.current
    // A wrong guess is one tap away from the page: the cover keeps a way out, and opening the phone
    // puts the cover back when the window next closes.
    var openBookOnCover by remember { mutableStateOf(false) }
    LaunchedEffect(window.isCoverWindow) {
        if (!window.isCoverWindow) openBookOnCover = false
    }
    // A flip phone's cover screen is the reader's one small, upright surface: the player while a
    // book is read aloud, or where the reader left off. Every other window keeps its layout, and a
    // window that shares the screen with another app is never a cover (see `isCoverWindow`).
    if (window.isCoverWindow && !openBookOnCover) {
        CoverScreen(state, book, modifier, onOpenBook = { openBookOnCover = true })
        return
    }
    val live = state.catalog != null
    val page = state.i("r.page")
    val flow = state.flow(book)
    val menu = state.b("r.menu")
    val contents = menu && live && state.s("r.panel") == "toc"
    val status = state.b("r.status") && (!live || state.i("r.pdf.grid") <= 1)
    val pen = state.b("r.pen.on")
    val selection = state.s("r.sel")
    val tts = state.b("r.tts")
    // A state saved before the drawing split was removed names the notebook.
    val split = state.s("r.split").let { if (it == "ink") "text" else it }
    val notebook = LocalNotebookPane.current
    val fullNotebook = live && state.b("r.scrap.full")
    val splitNotebook = live && notebook != null && split == "text" && !fullNotebook
    val splitHorizontal = state.s("r.splitStyle") == "h"
    val splitSwap = state.b("r.splitSwap")
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val density = LocalDensity.current
    val noteImeVisible = split == "text" && WindowInsets.ime.getBottom(density) > 0
    // A half-opened book is fifty-fifty on its fold; a flat window keeps the stop it was left on.
    val splitStop = if (window.posture == WindowPosture.Book) SplitStop.Even else splitStopOf(state.s("r.splitRatio"))
    val splitBookShare = splitStop.bookShare
    // The keyboard takes most of a stacked split, leaving the book a quarter.
    val stackedBookShare = if (noteImeVisible) 0.25f else splitBookShare
    var dragShare by remember { mutableStateOf<Float?>(null) }
    var marks by remember(book.id, page, flow) { mutableStateOf<MarkBounds?>(null) }
    var topLeft by remember { mutableStateOf(Offset.Zero) }
    val savedPan = Offset(state.n("r.pdf.panX").toFloat(), state.n("r.pdf.panY").toFloat())
    var livePan by remember(savedPan, page) { mutableStateOf(savedPan) }
    var drawBoxStart by remember { mutableStateOf<Offset?>(null) }
    var drawBoxEnd by remember { mutableStateOf<Offset?>(null) }
    val canPan = !flow && state.zoom() > 1f && state.b("r.gest") && state.b("r.touch")
    val zoneEnabled = flow || state.i("r.pdf.grid") <= 1
    val reflowPdf = live && book.fixed && state.s("r.pdf.layout") == "reflow" && state.i("r.pdf.grid") <= 1
    // An EPUB page takes ink too, kept with the layout it was written in.
    val penSupported = (book.fixed && !reflowPdf) || (live && state.b("r.epub"))
    // Nothing floats on top of the reading page; tapping the bottom row or center zone opens the menu.
    // Round corners lift the row, and the page with it, so the bars that take its place cover no line either.
    // Wide and low, the window gives the reader one bar down its right edge; the page keeps the
    // whole height but for a thin status line. E-ink screens keep the bars they have.
    val sideBar = window.usesSideBar && !LocalEInk.current
    // A side bar already takes the status line out of the page's height, so the page reserves
    // nothing for it; everywhere else the status row keeps its full height.
    val statusHeight = if (status && !sideBar) STATUS_ROW_HEIGHT + roundCornerRoom() else 0.dp
    val footerHeight = statusHeight
    val toolOpen = state.s("r.tool.mode").isNotEmpty()
    val spread = state.pdfSpread() && page < state.document.pages
    val touch by rememberUpdatedState(state.readerTouchEnabled())
    val selectingPdf by rememberUpdatedState(state.b("r.pdf.select"))
    val onTap: (Offset, Int) -> Unit = { at, zone ->
        val footnoteCenter = marks?.footnote?.center
        val isFootnote = flow && !menu && footnoteCenter != null &&
            (at + topLeft - footnoteCenter).getDistance() <= with(density) { 24.dp.toPx() }
        if (touch) when {
            live && !menu && book.fixed && !spread && !selectingPdf -> dispatch("reader:tap:${at.x}:${at.y}:$zone")
            isFootnote && selection.isEmpty() -> dispatch("foot")
            else -> dispatch("zone:$zone")
        }
    }
    val currentTap by rememberUpdatedState(onTap)
    val barTabs = state.readerTabs().mapNotNull { id -> state.books.firstOrNull { it.id == id } }
        .ifEmpty { listOf(book) }
    // The status line the side bar leaves under the page: thin, and still the way into the menu.
    val sideStatus: (@Composable () -> Unit)? = if (status && !toolOpen) {
        { ReadingStatus(state, Modifier, thin = true) }
    } else null

    ReaderSideBarFrame(
        sideBar = sideBar,
        bar = { ReaderSideBar(barTabs, book.id) },
        statusLine = sideStatus,
    ) { frame ->
        ReaderPageLayout(
            state,
            showSelection = !menu && !state.liveNoteOpen() && (selection == "bar" || selection == "style"),
            modifier = modifier.then(frame),
            header = {
                if (!sideBar && menu && !contents && !fullNotebook) {
                    ReaderTopBar(
                        tabs = barTabs,
                        active = book.id,
                        detail = chapterLabel(state, page),
                        message = tr(state.s("msg")),
                    )
                }
            },
        ) {
        val noteImePadding = if (split == "text" || fullNotebook) Modifier.imePadding() else Modifier
        val narrowTab = state.s("r.narrowPane", "notebook").ifEmpty { "notebook" }
        val surfaceBg = when (state.readingBackground()) {
            "night" -> Color(0xFF121212)
            "sepia" -> Color(0xFFF6EFE2)
            else -> Paper
        }
        BoxWithConstraints(Modifier.fillMaxSize().then(noteImePadding).background(surfaceBg).clipToBounds().testTag("reader")
            .onGloballyPositioned { topLeft = it.positionInRoot() }) {
            val viewportHeight = maxHeight
            val viewportWidth = maxWidth
            // A device lying half-folded on a table reads aloud in two halves: the page above the
            // hinge, the speech controls below it. A menu, a notebook split or the notebook itself
            // takes the window back to its usual layout.
            val tabletopActive = tabletopSplit(
                posture = window.posture,
                fold = window.fold,
                readAloud = tts || state.b("r.ttsSingle"),
                windowHeight = viewportHeight,
            ) != null && split.isEmpty() && !fullNotebook && !menu
            val narrowSplitTabs = splitNotebook && splitHorizontal && !window.isWideWidth
            val narrowHeader = if (narrowSplitTabs && !menu) 48.dp else 0.dp
            val sourceControlsHeight = if (splitNotebook) 52.dp else 0.dp
            val sideBySideSplit = split.isNotEmpty() && !fullNotebook && splitHorizontal && !narrowSplitTabs
            // A phone that folds in three shows its panels between the two hinges: the index, the
            // book and the notebook for a notebook split; the book, the comparison and the
            // notebook for a comparison. Nothing opens on its own, and no split keeps today's page.
            // The menu, the contents sheet and the tool panels open over these panels rather than
            // replacing them: the three keep their place and size, so the book is never laid out
            // again just because something opened above it.
            val threePanel = window.threePanels && !fullNotebook && when (split) {
                "text", "doc", "other" -> notebook != null
                else -> false
            }
            val indexInPanel = threePanel && split == "text"
            // A notebook beside the book shares the one pen. Its bar is the only pen menu while it
            // is in view, and its pen writes on either surface; the book's own pen then keeps out
            // of the way, even if it was already out before the notebook opened.
            val notebookInView = live && notebook != null && !fullNotebook && notebookBesideBook(split, threePanel)
            val bookPen = pen && !notebookInView
            val sharedPen = notebookInView && LocalNotebookPen.current?.penPicked == true
            // On a phone the pen waits in the status row, off the text, until it is taken. The
            // side bar's status line is too thin to hold it, so the pen keeps its own button.
            // The status row keeps its mark only while the book has its own pen button; beside a
            // notebook the notebook's bar is the one pen control.
            val penInStatus = !notebookInView && !sideBar && status && window.isSmallScreen &&
                (penSupported || (!live && pen)) && !pen && !state.b("r.quick")
            // On a tabletop split the pen bar stays along the window's bottom, off the hinge.
            val effectivePenDock = if (tabletopActive) "bottom" else state.penDock()
            // Everything that rides on the reading page, wherever the page is placed.
            val renderPage: @Composable (Modifier) -> Unit = { pageSurface ->
            // The pen bar floats over the page: opening it must not resize or shift what is being read.
            val documentSurface = if (live) {
                pageSurface.padding(bottom = footerHeight + sourceControlsHeight)
            } else pageSurface
            if (pageContent != null) pageContent(
                documentSurface.registerOverlayBounds("inkViewport")
                    // Where a chapter is one page of the book, "r.turns" counts the turns made inside it.
                    .pageTurn(state.i("r.page") + state.i("r.turns"), state.s("r.turnAnim", "none"), state.b("r.rtl")),
            )
            else if (flow) FlowPage(state, pageSurface, onMarks = { marks = it })
            else FixedPage(state, book, livePan, pageSurface)
            // With the device's own pen engine a finger never draws, so the page keeps its taps, long
            // presses and swipes while the pen is out; only the pen's own touches are set aside.
            val fingerPage = pen && LocalNativeStylusInput.current
            if (pageZonesActive(zoneEnabled, bookPen, fingerPage) && !state.liveNoteOpen() && (!live || (!state.b("r.epub") && !reflowPdf) || menu)) {
                val onLongPress: () -> Unit = { if (flow && !menu && touch) dispatch("sel:bar") }
                val penTouches = if (fingerPage) Modifier.pointerInput(Unit) {
                    // Seen before the page's gestures, so a pen touching down while its engine is
                    // briefly paused does not turn the page or select text.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) {
                            down.consume()
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                } else Modifier
                val zones = (if (live) documentSurface else Modifier.fillMaxSize()).then(penTouches).pointerInput(flow, menu, touch, spread) {
                    detectTapGestures(
                        onTap = { at -> currentTap(at, touchZoneIndex(at.x / size.width, at.y / size.height)) },
                        onLongPress = if (!menu && live && !state.b("r.epub") && !book.fixed) {
                            { at -> dispatch("reader:selectText:${at.x}:${at.y}") }
                        } else if (!live && flow && !menu) ({ onLongPress() }) else null,
                    )
                }.then(if (canPan && !live) Modifier.pointerInput(savedPan, page, state.zoom()) {
                    val dx = viewportWidth.value * (state.zoom() - 1f)
                    val dy = viewportHeight.value * (state.zoom() - 1f)
                    detectDragGestures(onDragEnd = { dispatch("pan:${livePan.x}:${livePan.y}") },
                        onDragCancel = { livePan = savedPan }) { change, delta ->
                        change.consume()
                        val next = livePan + delta / density.density
                        livePan = Offset(next.x.coerceIn(-dx, 0f), next.y.coerceIn(-dy, 0f))
                    }
                } else if (live && !menu && book.fixed) Modifier.pointerInput(
                    page,
                    state.s("r.pdf.zoom"),
                    state.s("r.pdf.layout"),
                    state.b("r.pdf.select"),
                    state.b("r.pdf.cropSelect"),
                    state.b("r.pdf.regionSelect"),
                ) {
                    var delta = Offset.Zero
                    var start = Offset.Zero
                    var end = Offset.Zero
                    val drawingBox = state.b("r.pdf.cropSelect") || state.b("r.pdf.regionSelect")
                    detectDragGestures(
                        onDragStart = {
                            delta = Offset.Zero
                            start = it
                            end = it
                            if (drawingBox) {
                                drawBoxStart = it
                                drawBoxEnd = it
                            }
                        },
                        onDragEnd = {
                            drawBoxStart = null
                            drawBoxEnd = null
                            when {
                                drawingBox -> {
                                    val w = size.width.coerceAtLeast(1).toFloat()
                                    val h = size.height.coerceAtLeast(1).toFloat()
                                    val l = (minOf(start.x, end.x) / w).coerceIn(0f, 1f)
                                    val t = (minOf(start.y, end.y) / h).coerceIn(0f, 1f)
                                    val r = (maxOf(start.x, end.x) / w).coerceIn(0f, 1f)
                                    val b = (maxOf(start.y, end.y) / h).coerceIn(0f, 1f)
                                    val cmd = if (state.b("r.pdf.cropSelect")) "cropRect" else "customRegion"
                                    dispatch("reader:$cmd:$l:$t:$r:$b")
                                }
                                state.b("r.pdf.select") -> dispatch("reader:select:${start.x}:${start.y}:${end.x}:${end.y}")
                                state.zoom() > 1f || state.s("r.pdf.zoom") == "width" || state.s("r.pdf.layout") in listOf("columns", "comic", "custom", "split") ->
                                    dispatch("reader:pan:${delta.x}:${delta.y}")
                                kotlin.math.abs(delta.x) > size.width * .12f -> {
                                    val swipeDir = if (state.s("r.pdf.layout") == "comic") {
                                        if (delta.x < 0) -1 else 1
                                    } else {
                                        if (delta.x < 0) 1 else -1
                                    }
                                    dispatch("turn:${if (state.rightToLeft) -swipeDir else swipeDir}")
                                }
                            }
                        },
                        onDragCancel = {
                            drawBoxStart = null
                            drawBoxEnd = null
                        },
                    ) { change, amount ->
                        change.consume()
                        delta += amount
                        end = change.position
                        if (drawingBox) drawBoxEnd = change.position
                    }
                } else Modifier).then(if (live && !menu && book.fixed && !spread) Modifier.pointerInput(page) {
                    // Hold on a word to select it, then keep dragging to extend the selection.
                    var start = Offset.Zero
                    var sent = Offset.Zero
                    var sentAt = 0L
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at ->
                            start = at
                            sent = at
                            dispatch("reader:select:${at.x}:${at.y}")
                        },
                    ) { change, _ ->
                        change.consume()
                        val at = change.position
                        val moved = (at - sent).getDistance() >= 12.dp.toPx()
                        if (moved && change.uptimeMillis - sentAt >= SELECTION_DRAG_INTERVAL_MS) {
                            sent = at
                            sentAt = change.uptimeMillis
                            dispatch("reader:select:${start.x}:${start.y}:${at.x}:${at.y}")
                        }
                    }
                } else Modifier)
                ZoneSemantics(state, zones)
            }
            val activeBoxStart = drawBoxStart
            val activeBoxEnd = drawBoxEnd
            if (activeBoxStart != null && activeBoxEnd != null) {
                androidx.compose.foundation.Canvas(if (live) documentSurface else Modifier.fillMaxSize()) {
                    val left = minOf(activeBoxStart.x, activeBoxEnd.x)
                    val top = minOf(activeBoxStart.y, activeBoxEnd.y)
                    val w = kotlin.math.abs(activeBoxEnd.x - activeBoxStart.x)
                    val h = kotlin.math.abs(activeBoxEnd.y - activeBoxStart.y)
                    drawRect(
                        color = Ink.copy(alpha = 0.08f),
                        topLeft = Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(w, h),
                    )
                    drawRect(
                        color = Ink,
                        topLeft = Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(w, h),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            if (!spread && (bookPen || sharedPen || state.ink().isNotEmpty()) && (!live || !book.fixed || (state.i("r.inkPage") == page && state.i("r.pdf.grid") <= 1))) {
                InkLayer(
                    state,
                    if (live) documentSurface.clipToBounds() else Modifier.fillMaxSize(),
                    onFingerTap = onTap,
                    sharedPen = sharedPen,
                    bookPen = bookPen,
                )
            }
            }
            if (indexInPanel) {
                // The index on the left turns the book; the notebook (typed or drawn on) keeps the
                // right, and the book keeps the middle. The source strip stays at the book's foot
                // for a typed notebook, as it does beside it today.
                ThreePanelPanes(
                    modifier = Modifier.fillMaxSize(),
                    left = { contentsPane -> ContentsSheet(state, book, contentsPane, embedded = true) },
                    book = { bookPane ->
                        Box(bookPane) {
                            renderPage(Modifier.fillMaxSize())
                            if (splitNotebook) {
                                notebook?.invoke(Modifier.fillMaxSize().padding(bottom = footerHeight), "source")
                            }
                            if (status && !toolOpen && !sideBar) {
                                ReadingStatus(
                                    state,
                                    Modifier.align(Alignment.BottomCenter).testTag("three-panel-status"),
                                    penMark = penInStatus,
                                )
                            }
                        }
                    },
                    right = { notePane ->
                        if (split == "text") notebook?.invoke(notePane, "split")
                        else SplitPane(state, book, notePane, horizontal = true, comparisonContent = comparisonContent)
                    },
                )
            } else if (threePanel) {
                // The comparison takes the middle: the book on the left, the second book between
                // the folds and the notebook on the right.
                ThreePanelPanes(
                    modifier = Modifier.fillMaxSize(),
                    left = { bookPane ->
                        Box(bookPane) {
                            renderPage(Modifier.fillMaxSize())
                            if (status && !toolOpen && !sideBar) {
                                ReadingStatus(state, Modifier.align(Alignment.BottomCenter), penMark = penInStatus)
                            }
                        }
                    },
                    book = { comparePane ->
                        SplitPane(state, book, comparePane, horizontal = true, comparisonContent = comparisonContent)
                    },
                    right = { notePane -> notebook?.invoke(notePane, "split") },
                )
            } else if (tabletopActive) {
                // The page keeps the status row at the foot of its own half, as it does on a flat window.
                TabletopReader(state, Modifier.fillMaxSize()) { bounds ->
                    Box(bounds) {
                        renderPage(Modifier.fillMaxSize())
                        if (status && !toolOpen) ReadingStatus(state, Modifier.align(Alignment.BottomCenter))
                    }
                }
            } else if (sideBySideSplit) {
                SplitPanes(
                    bookFirst = !splitSwap,
                    bookShare = splitBookShare,
                    draggedShare = dragShare,
                    onDragShare = { dragShare = it },
                    onStop = { stop ->
                        dragShare = null
                        dispatch("set:r.splitRatio:${stop.storedValue}")
                    },
                ) { geometry, bookSurface, notebookSurface ->
                    renderPage(bookSurface)
                    if (splitNotebook) notebook(bookSurface.padding(bottom = footerHeight), "source")
                    val notebookBounds = notebookSurface.padding(bottom = statusHeight)
                    if (live && notebook != null && split == "text") notebook(notebookBounds, "split")
                    else SplitPane(state, book, notebookBounds, splitHorizontal, comparisonContent)
                    if (status && !toolOpen && !sideBar) {
                        // An occluding hinge stays empty, so the status row stays inside the book pane.
                        val statusBounds = if (geometry.hinge > 0.dp) {
                            Modifier.align(if (splitSwap) Alignment.BottomEnd else Alignment.BottomStart).width(geometry.book)
                        } else Modifier.align(Alignment.BottomCenter)
                        ReadingStatus(state, statusBounds, penMark = penInStatus)
                    }
                }
            } else {
                val pageSurface = when {
                    narrowSplitTabs -> Modifier.fillMaxSize().padding(top = narrowHeader)
                    split.isEmpty() -> Modifier.fillMaxSize()
                    splitHorizontal && splitSwap -> Modifier.align(Alignment.TopEnd).fillMaxWidth(1f - splitBookShare).fillMaxHeight()
                    splitHorizontal -> Modifier.align(Alignment.TopStart).fillMaxWidth(1f - splitBookShare).fillMaxHeight()
                    splitSwap -> Modifier.align(Alignment.BottomCenter).fillMaxHeight(stackedBookShare).fillMaxWidth()
                    else -> Modifier.align(Alignment.TopCenter).fillMaxHeight(stackedBookShare).fillMaxWidth()
                }
                renderPage(pageSurface)
                if (status && !toolOpen && !sideBar) ReadingStatus(state, Modifier.align(Alignment.BottomCenter), penMark = penInStatus)
                if (splitNotebook && (!narrowSplitTabs || narrowTab == "book")) {
                    notebook(pageSurface.padding(bottom = footerHeight), "source")
                }
                if (split.isNotEmpty() && !fullNotebook && (!narrowSplitTabs || narrowTab == "notebook")) {
                    val panelBounds = when {
                        narrowSplitTabs -> Modifier.fillMaxSize().padding(top = narrowHeader, bottom = statusHeight)
                        splitHorizontal && splitSwap -> Modifier.align(Alignment.CenterStart).fillMaxWidth(splitBookShare).fillMaxHeight().padding(bottom = statusHeight)
                        splitHorizontal -> Modifier.align(Alignment.CenterEnd).fillMaxWidth(splitBookShare).fillMaxHeight().padding(bottom = statusHeight)
                        splitSwap -> Modifier.align(Alignment.TopCenter).fillMaxHeight(1f - stackedBookShare).fillMaxWidth()
                        else -> Modifier.align(Alignment.BottomCenter).fillMaxHeight(1f - stackedBookShare).fillMaxWidth().padding(bottom = statusHeight)
                    }
                    if (live && notebook != null && split == "text") notebook(panelBounds, "split")
                    else SplitPane(state, book, panelBounds, splitHorizontal, comparisonContent)
                }
            }
            if (narrowSplitTabs && !menu) {
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(48.dp).background(PaperLift)
                        .bottomRule(1.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    T(tr("Kitap"), "set:r.narrowPane:book", Modifier.weight(1f), selected = narrowTab == "book")
                    T(stringResource(Res.string.reader_menu_notebook), "set:r.narrowPane:notebook", Modifier.weight(1f),
                        selected = narrowTab != "book")
                }
            }
            val expanded = pen && state.penExpanded()
            val filling = pen && state.s("r.pen.tool") == "fill"
            var showFillHint by remember(filling) { mutableStateOf(filling) }
            LaunchedEffect(filling) {
                if (filling) {
                    delay(FILL_HINT_DURATION_MS)
                    showFillHint = false
                }
            }
            if (fullNotebook) {
                notebook?.invoke(Modifier.fillMaxSize(), "overlay")
                return@BoxWithConstraints
            }
            // In a wide, low window the menu and the contents sheet open beside the bar, from the
            // page's right edge — which is the window's right edge less the bar, whatever the
            // book's direction. Elsewhere they keep their usual places.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val sheetSide = if (sideBar) (if (rtl) Alignment.TopStart else Alignment.TopEnd) else Alignment.TopStart
            val menuPlace = if (sideBar) {
                // Wide enough for the six strip words beside the bar, with the page still showing.
                Modifier.align(if (rtl) Alignment.CenterStart else Alignment.CenterEnd).widthIn(max = 520.dp)
            } else Modifier.align(Alignment.BottomCenter)
            if (contents) {
                // Beside a notebook the three-panel layout already stands the index in its left panel,
                // so the menu never draws a second list over the page. Beside a comparison that
                // panel holds the book, and the index opens over it as it always has.
                if (!indexInPanel) ContentsSheet(state, book, Modifier.align(sheetSide))
            } else if (menu) {
                ReadingPanel(state, book, flow, viewportHeight, menuPlace)
            } else {
                val returnNoteId = state.s("r.returnNote.noteId")
                if (returnNoteId.isNotEmpty() && !state.liveNoteOpen()) {
                    val noteTitle = state.s("r.returnNote.noteTitle")
                    val label = if (noteTitle.isNotEmpty()) {
                        stringResource(Res.string.reader_return_to_note, noteTitle)
                    } else {
                        stringResource(Res.string.reader_return_to_study_note)
                    }
                    CitationPill(
                        label = "← $label",
                        action = "noteReturn",
                        modifier = Modifier
                            .align(if (state.leftHand) Alignment.TopEnd else Alignment.TopStart)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .registerOverlayBounds("returnPill"),
                        emphasized = true,
                    )
                }
                if (state.liveNoteOpen()) {
                    LiveNoteCard(state, Modifier.align(Alignment.BottomCenter))
                } else if (selection in listOf("dict", "note", "foot")) {
                    SelectionCard(state, Modifier.align(Alignment.BottomCenter).registerOverlayBounds("selectionCard"))
                }
                // As tall as the bar turns out: it is taller where its labels take two lines.
                var speechBarHeight by remember { mutableStateOf(0) }
                // On a tabletop both of these live in the frame that already split the window.
                if (tts && !(live && menu) && state.b("r.ttsSingle") && !tabletopActive) {
                    // Over the page, which stays where the sentence is, down to the bar and no less:
                    // a strip of the page left showing between the two looked like a fault.
                    val bar = with(LocalDensity.current) { speechBarHeight.toDp() } + if (live) 0.dp else statusHeight
                    SingleSentenceView(state, Modifier.fillMaxSize().padding(bottom = bar))
                }
                if (tts && !(live && menu) && !tabletopActive) {
                    // In the place of the status row, so it hides no line of the page being read.
                    TtsBar(
                        state,
                        Modifier.align(Alignment.BottomCenter).then(if (live) Modifier else Modifier.offset(y = -statusHeight))
                            .onSizeChanged { speechBarHeight = it.height },
                    )
                }
                if (live && state.b("r.goto") && !state.liveNoteOpen()) {
                    GotoPageBar(state, Modifier.align(Alignment.BottomCenter).imePadding())
                }
                val penAllowed = penSupported || (!live && pen)
                val compactScreen = window.isSmallScreen
                val hideCollapsedSphere = !expanded && split in listOf("text", "doc", "other")
                // The pen button stays on the page whenever it can be used; on phones, unless the pen
                // is active or quick tools are turned on, only a small mark of it, to keep it off the text.
                // A touch on the mark grows it into the button for a while; a second touch takes the pen.
                var penGrown by remember { mutableStateOf(false) }
                LaunchedEffect(penGrown) {
                    if (penGrown) {
                        kotlinx.coroutines.delay(PEN_GROWN_MS)
                        penGrown = false
                    }
                }
                val miniPen = compactScreen && !pen && !state.b("r.quick") && !penGrown
                val showFloating = !toolOpen && !penInStatus && !notebookInView &&
                    (penAllowed || state.b("r.quick")) &&
                    !hideCollapsedSphere &&
                    (pen || (!menu && !tts && !state.liveNoteOpen() && selection.isEmpty()))
                val sideDock = effectivePenDock == "left" || effectivePenDock == "right"
                if (showFloating && expanded && penAllowed && !sideDock) {
                    val bottomPad = if (effectivePenDock == "bottom") footerHeight + 12.dp else 0.dp
                    val penAlignment = when (effectivePenDock) {
                        "top" -> Alignment.TopCenter
                        "left" -> Alignment.CenterStart
                        "right" -> Alignment.CenterEnd
                        else -> Alignment.BottomCenter
                    }
                    val penOffsetMod = Modifier.align(penAlignment).padding(bottom = bottomPad)
                    // A centred side bar keeps clear of the status footer on both ends.
                    val penRoom = if (effectivePenDock != "bottom") footerHeight * 2 else bottomPad
                    PenBar(state, penOffsetMod, maxWidth = viewportWidth, maxHeight = viewportHeight - penRoom, dockOverride = effectivePenDock)
                } else if (showFloating) {
                    FloatingTools(state, penAllowed = penAllowed, penSupported = penSupported, bottomInset = footerHeight,
                        viewportWidth = viewportWidth, viewportHeight = viewportHeight, mini = miniPen, onMiniTap = { penGrown = true })
                }
                val toastNoteId = state.s("r.scrapToast.noteId")
                if (toastNoteId.isNotEmpty() && !fullNotebook) {
                    val toastTitle = state.s("r.scrapToast.noteTitle").ifEmpty { stringResource(Res.string.reader_menu_notebook) }
                    val toastPage = state.i("r.scrapToast.page") + 1
                    MirroredRow(
                        Modifier.align(Alignment.TopCenter)
                            .padding(top = if (returnNoteId.isNotEmpty()) 68.dp else 14.dp, start = 16.dp, end = 16.dp)
                            .widthIn(max = 560.dp)
                            .background(Paper).border(1.5.dp, Ink)
                            .consumeBackgroundTaps()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "$toastTitle · ${stringResource(Res.string.reader_page_short, toastPage)}",
                            Modifier.weight(1f, fill = false),
                            color = Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        T("Aç", "scrapToastOpen", horizontalPadding = 10.dp, fontSize = 13)
                        T("Geri al", "scrapToastUndo", horizontalPadding = 10.dp, fontSize = 13)
                        B("close", "Kapat", "scrapToastDismiss", Modifier.size(48.dp), io = true)
                    }
                }
                // A mark deleted on the page itself, with the menu closed, offers its way back here; in the
                // notes and bookmarks lists the offer is a row of the list.
                val removedText = removedSummary(state)
                if (removedText != null && !state.b("r.menu") && toastNoteId.isEmpty() && !fullNotebook) {
                    // Over the page the offer does not wait for ever: it goes after a while, as a notice does.
                    val dismiss = LocalDispatch.current
                    LaunchedEffect(removedText) {
                        kotlinx.coroutines.delay(REMOVED_NOTICE_MS)
                        dismiss("removedDismiss")
                    }
                    RemovedRow(
                        removedText,
                        Modifier.align(Alignment.TopCenter)
                            .padding(top = if (returnNoteId.isNotEmpty()) 68.dp else 14.dp, start = 16.dp, end = 16.dp)
                            .widthIn(max = 560.dp)
                            .background(Paper).border(1.5.dp, Ink)
                            .consumeBackgroundTaps()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                val message = tr(state.s("msg")).ifEmpty {
                    if (showFillHint) stringResource(Res.string.reader_pen_fill_hint) else ""
                }
                if (message.isNotEmpty()) {
                    val atBottom = filling && effectivePenDock == "top" && toastNoteId.isEmpty()
                    val position = if (atBottom) {
                        Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 12.dp)
                    } else {
                        Modifier.align(Alignment.TopCenter).padding(top = if (toastNoteId.isNotEmpty()) 124.dp else 12.dp)
                    }
                    Box(position.padding(horizontal = 16.dp)
                        .heightIn(min = 48.dp)
                        .background(Paper).border(1.5.dp, Ink).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center) {
                        Text(message, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
                if (state.b("r.pen.textDraft.open")) {
                    InkTextBoxDialog(state, Modifier.align(Alignment.Center))
                }
                if (state.b("r.exitConfirm")) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .consumeBackgroundTaps()
                            .registerOverlayBounds("exitConfirm"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            Modifier
                                .widthIn(max = 420.dp)
                                .fillMaxWidth(0.86f)
                                .background(Paper, CardShape)
                                .border(1.5.dp, Ink, CardShape)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                stringResource(Res.string.reader_exit_confirm_title),
                                color = Ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                stringResource(Res.string.reader_exit_confirm_body),
                                color = InkSecondary,
                                fontSize = 14.sp,
                            )
                            MirroredRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            ) {
                                T(stringResource(Res.string.reader_exit_confirm_cancel), "exitDocumentCancel")
                                T(stringResource(Res.string.reader_exit_confirm_leave), "exitDocumentConfirm", selected = true)
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * The reading window: the page, and — when the window is wide and low — one bar down its right
 * edge with a thin status line under the page. Any other window gets the page alone, exactly as
 * it was before.
 */
@Composable
internal fun ReaderSideBarFrame(
    sideBar: Boolean,
    bar: @Composable () -> Unit,
    statusLine: (@Composable () -> Unit)?,
    page: @Composable (Modifier) -> Unit,
) {
    if (!sideBar) {
        page(Modifier)
        return
    }
    // The bar is a system-like bar: it stays on the physical right edge even when the book reads
    // right to left, so the page and its status line make room on that side by direction.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.fillMaxSize().testTag("reader-side-layout")) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = if (rtl) SideBarWidth else 0.dp, end = if (rtl) 0.dp else SideBarWidth),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().testTag("reader-page-region")) {
                page(Modifier.fillMaxSize())
            }
            if (statusLine != null) {
                Box(Modifier.fillMaxWidth().height(SideStatusHeight).testTag("reader-side-status")) {
                    statusLine()
                }
            }
        }
        Box(
            Modifier
                .fillMaxHeight()
                .width(SideBarWidth)
                .align(if (rtl) Alignment.CenterStart else Alignment.CenterEnd)
                .testTag("reader-side-bar"),
        ) { bar() }
    }
}

/**
 * The reader's one bar in a wide, low window: the top bar's actions and the open book's tabs,
 * stacked with their words kept for reading out rather than shown. A rule on its left keeps it
 * apart from the page.
 */
@Composable
private fun ReaderSideBar(tabs: List<DemoBook>, active: Int) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(SideBarWidth)
            .registerOverlayBounds("readerSideBar")
            .background(Paper)
            .consumeBackgroundTaps()
            .drawBehind {
                val line = 1.5.dp.toPx()
                drawRect(Ink, Offset(0f, 0f), Size(line, size.height))
            }
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ReaderTopAction("back", "Kitaplık", "lib")
        tabs.forEach { tab -> ReaderSideTab(tab, selected = tab.id == active) }
        tabs.firstOrNull { it.id == active }?.let { tab ->
            ReaderTopAction("close", "Kapat", "tabclose:${tab.id}")
        }
    }
}

@Composable
private fun ReaderSideTab(book: DemoBook, selected: Boolean) {
    Column(
        Modifier
            .width(SideBarWidth)
            .height(48.dp)
            .semantics { contentDescription = book.t; this.selected = selected }
            .action("open:${book.id}", role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon("open", Modifier.size(20.dp), Ink)
        Box(
            Modifier
                .padding(top = 3.dp)
                .width(20.dp)
                .height(2.dp)
                .background(if (selected) Ink else Color.Transparent),
        )
    }
}

@Composable
private fun InkTextBoxDialog(state: UiState, modifier: Modifier = Modifier) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val surface = if (state.b("r.pen.textDraft.split")) "split" else "page"
    val x = state.n("r.pen.textDraft.x", 500.0).roundToInt()
    val y = state.n("r.pen.textDraft.y", 500.0).roundToInt()
    val editIndex = state.i("r.pen.textDraft.editIndex", -1)
    val initialText = state.s("r.pen.textDraft.text")
    val initialSize = state.i("r.pen.textDraft.size", 16).coerceIn(10, 40)
    val color = state.s("r.pen.textDraft.color").ifBlank { state.s("r.pen.color", "#1E1D1B") }
    var draftText by remember(surface, x, y, editIndex, initialText) { mutableStateOf(initialText) }
    var draftSize by remember(surface, x, y, editIndex, initialSize) { mutableStateOf(initialSize) }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            .consumeBackgroundTaps()
            .registerOverlayBounds("inkTextBox")
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.88f)
                .background(Paper, CardShape)
                .border(1.5.dp, Ink, CardShape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(Res.string.reader_pen_textbox),
                color = Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            ReaderField(
                value = draftText,
                onChange = { draftText = it },
                label = stringResource(Res.string.reader_pen_textbox_hint),
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                singleLine = false,
            )
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(Res.string.reader_pen_textbox_size), color = InkSecondary, fontSize = 13.sp)
                listOf(12, 16, 22, 28).forEach { sz ->
                    Box(
                        Modifier
                            .border(if (draftSize == sz) 1.5.dp else 1.dp, if (draftSize == sz) Ink else HairlineStrong, ControlShape)
                            .background(if (draftSize == sz) PaperTint else Paper, ControlShape)
                            .clickable(role = Role.Button) { draftSize = sz }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("${sz}pt", color = Ink, fontSize = 13.sp, fontWeight = if (draftSize == sz) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                T(stringResource(Res.string.reader_exit_confirm_cancel), "inkTextClose")
                val encoded = remember(draftText) { encodeFormText(draftText.trim()) }
                T(
                    tr("Kaydet"),
                    "inkTextCommit:$surface:$x:$y:$draftSize:$color:$editIndex:$encoded",
                    selected = true,
                    disabled = draftText.isBlank(),
                )
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    tabs: List<DemoBook>,
    active: Int,
    detail: String,
    message: String,
) {
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .registerOverlayBounds("readerTopBar")
            .background(Paper)
            .consumeBackgroundTaps()
            .bottomRule(1.5.dp, Ink)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ReaderTopAction("back", "Kitaplık", "lib")
        // Open books sit side by side; the one being read is marked by a rule under its title.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { tab ->
                // The book being read gets the room its title needs; only it can be closed here, which
                // leaves the others the width of their own crosses.
                ReaderTab(tab, tab.id == active, detail, Modifier.weight(tabShare(tab, tab.id == active, tabs.size)), closable = tab.id == active)
            }
        }
        if (message.isNotEmpty()) {
            Box(
                Modifier
                    .background(Paper)
                    .border(1.dp, Ink)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(message, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/**
 * How much of the bar a tab takes: as much as its title asks for, within bounds, so a short title
 * leaves its room to a long one. The book being read has its chapter and its cross besides.
 */
private fun tabShare(tab: DemoBook, selected: Boolean, count: Int): Float =
    tab.t.length.coerceIn(6, 28).toFloat() + if (selected) (if (count > 2) 14f else 8f) else 0f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderTab(book: DemoBook, selected: Boolean, detail: String, modifier: Modifier = Modifier, closable: Boolean = true) {
    val close = "${tr("Kapat")}: ${book.t}"
    val dispatch = LocalDispatch.current
    // A title cut short is shown whole while the tab is held.
    var whole by remember { mutableStateOf(false) }
    Row(modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .semantics { contentDescription = book.t; role = Role.Tab }
                .combinedClickable(
                    interactionSource = null, indication = null,
                    onLongClick = { whole = true },
                ) { dispatch("open:${book.id}") }
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            if (whole) Popup(alignment = Alignment.TopStart, offset = IntOffset(0, 0), onDismissRequest = { whole = false }) {
                Text(
                    book.t,
                    Modifier.widthIn(max = 320.dp).background(Paper).border(1.5.dp, Ink).padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Ink,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                )
            }
            Text(
                book.t,
                (if (selected) Modifier.bottomRule(2.dp) else Modifier).padding(bottom = 3.dp),
                color = Ink,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                fontSize = if (selected) 17.sp else 14.sp,
                lineHeight = if (selected) 21.sp else 17.sp,
                maxLines = if (selected) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected && detail.isNotEmpty()) {
                Text(
                    detail,
                    color = Ink,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (closable) Box(
            Modifier
                .size(48.dp)
                .semantics { contentDescription = close }
                .action("tabclose:${book.id}", role = Role.Button),
            contentAlignment = Alignment.Center,
        ) {
            Icon("close", Modifier.size(16.dp), Ink)
        }
    }
}

@Composable
private fun ReaderTopAction(
    icon: String,
    label: String,
    action: String,
) {
    val display = tr(label)
    Box(
        Modifier
            .size(48.dp)
            .semantics { contentDescription = display }
            .action(action, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, Modifier.size(20.dp), Ink)
    }
}

@Composable
private fun ReaderPageLayout(
    state: UiState,
    showSelection: Boolean,
    modifier: Modifier,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    // The menu's top bar lies over the page: a bar that pushed the page down would lay the book
    // out again and redraw the whole panel each time the menu opens or closes.
    Box(modifier.fillMaxSize()) {
        Layout(
            content = {
                content()
                if (showSelection) SelectionBar(state, Modifier.padding(horizontal = 16.dp))
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val page = measurables[0].measure(constraints)
            val selection = measurables.getOrNull(1)?.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val selectionY = if (selection == null) 0 else {
                val anchorBottom = page[SelectionBottom]
                val gap = 8.dp.roundToPx()
                when {
                    anchorBottom == AlignmentLine.Unspecified -> (page.height * .3f).roundToInt()
                    anchorBottom + gap + selection.height <= page.height * .9f -> anchorBottom + gap
                    else -> (page[SelectionTop] - gap - selection.height).coerceAtLeast(0)
                }
            }
            layout(page.width, page.height) {
                page.place(0, 0)
                selection?.place(0, selectionY)
            }
        }
        header()
    }
}

/** A reading time as the status row and the progress panel show it: minutes, or hours and minutes. */@Composable
internal fun readingTimeText(minutes: Int, guess: Boolean = false): String {
    // A guess is rounded as a person would say it: "about 4 h 30 min", not "4 h 37 min".
    val shown = if (!guess) minutes else if (minutes < 10) minutes else if (minutes < 60) (minutes + 2) / 5 * 5 else (minutes + 15) / 30 * 30
    val time = if (shown < 60) stringResource(Res.string.reader_time_minutes, shown.coerceAtLeast(1))
    else if (shown % 60 == 0) stringResource(Res.string.reader_time_whole_hours, shown / 60)
    else stringResource(Res.string.reader_time_hours, shown / 60, shown % 60)
    return if (guess) stringResource(Res.string.reader_time_about, time) else time
}

/**
 * Which screen of the chapter the status row counts, and how many there are. A flowing book is
 * counted by the screens the person turns; until the engine says how many the chapter is laid out
 * in, null means no count is shown, because the book's own positions do not match the turns.
 */
internal fun chapterScreensOf(
    parts: Int, part: Int, page: Int, chapterStart: Int, chapterEnd: Int, flowing: Boolean,
): Pair<Int, Int>? = when {
    parts > 0 -> part.coerceIn(1, parts) to parts
    flowing -> null
    else -> (page - chapterStart + 1).coerceAtLeast(1) to (chapterEnd - chapterStart + 1).coerceAtLeast(1)
}

@Composable
private fun ReadingStatus(state: UiState, modifier: Modifier, penMark: Boolean = false, thin: Boolean = false) {
    val page = state.i("r.page")
    val count = state.document.pages
    val last = if (state.pdfSpread()) minOf(page + 1, count) else page
    val displayed = if (page == last) "$page" else "$page–$last"
    val chapters = state.document.chapters
    // Where the reader is inside the chapter, as the device's own reader shows it.
    val guess = state.b("r.paceGuess")
    val chapterProgress = if (chapters.isEmpty()) {
        // A book without contents still says how long it has to go.
        state.minutesLeftInBook()?.let { stringResource(Res.string.reader_book_time_left, readingTimeText(it, guess)) }.orEmpty()
    } else {
        val index = chapters.indexOfLast { it.page <= page }.coerceAtLeast(0)
        val start = chapters[index].page
        val end = (chapters.getOrNull(index + 1)?.page ?: (count + 1)) - 1
        // Where a chapter is one page of the book, the platform says which of its own pages is shown.
        val parts = state.i("r.parts")
        val screens = chapterScreensOf(parts, state.i("r.part", 1), page, start, end, state.b("r.epub"))
        // Once the reader's pace in this book is known, how long the chapter still takes.
        val left = state.minutesLeftInChapter()?.let { readingTimeText(it, guess) }
        when {
            // A flowing book that has not said its screens shows no count at all: the book's own
            // positions move by more than one screen, and a count that does not match is a lie.
            screens == null -> ""
            left == null -> stringResource(Res.string.reader_status_chapter, screens.first, screens.second)
            else -> stringResource(Res.string.reader_status_chapter_left, screens.first, screens.second, left)
        }
    }
    val statusBg = when (state.readingBackground()) {
        "night" -> Color(0xFF121212)
        "sepia" -> Color(0xFFF6EFE2)
        else -> Paper
    }
    val statusInk = when (state.readingBackground()) {
        "night" -> Color(0xFFC2C0BA)
        "sepia" -> Color(0xFF5D5344)
        // Full ink on paper: grey type this small is dithered on E Ink and hard to read.
        else -> Ink
    }
    // Under a side bar the row is one thin line: where the reader is and nothing it has to say twice.
    if (thin) {
        MirroredRow(
            modifier
                .fillMaxWidth()
                .height(SideStatusHeight)
                .background(statusBg)
                .action("zact:menu")
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(chapterProgress, Modifier.weight(1f), color = statusInk, fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "$displayed / $count",
                Modifier.testTag("reader-page-indicator"),
                color = statusInk,
                fontSize = 11.sp,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
        return
    }
    val corner = roundCornerRoom()
    MirroredRow(
        modifier
            .fillMaxWidth()
            .height(STATUS_ROW_HEIGHT + corner)
            .background(statusBg)
            .action("zact:menu")
            .padding(start = 22.dp, end = 22.dp, bottom = corner),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // On a phone the middle takes what the two ends leave, on two lines: cut short, it lost the time left.
        val phone = !LocalWindowLayout.current.isWideWidth
        val end = if (phone) Modifier else Modifier.weight(1f)
        Text(deviceStatusText(), end, color = statusInk, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Text(chapterProgress, Modifier.weight(1f), color = statusInk, fontSize = 13.sp, lineHeight = 16.sp, maxLines = if (phone) 2 else 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(
            "$displayed / $count",
            end.testTag("reader-page-indicator"),
            color = statusInk,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            textAlign = TextAlign.End,
        )
        if (penMark) {
            val penLabel = stringResource(Res.string.reader_pen_sphere)
            Box(
                Modifier.size(40.dp).semantics { contentDescription = penLabel }.testTag("reader-pen-status").action("fabTap"),
                contentAlignment = Alignment.Center,
            ) {
                Icon("pen", Modifier.size(20.dp), statusInk)
            }
        }
    }
}

@Composable
private fun GotoPageBar(state: UiState, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    val count = state.document.pages.coerceAtLeast(1)
    val epub = state.b("r.epub")
    var text by remember(state.i("r.book")) { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    fun submit() {
        val target = text.trim().toIntOrNull()
        if (target == null || target !in 1..count) {
            invalid = true
        } else {
            invalid = false
            dispatch("gotoClose")
            if (epub) {
                val pct = ((target - 1) * 100.0 / count.coerceAtLeast(1)).roundToInt().coerceIn(0, 100)
                dispatch("epubSeek:$pct")
            } else {
                dispatch("jump:$target")
            }
        }
    }
    Column(
        modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .background(Paper)
            .topRule(1.5.dp)
            .consumeBackgroundTaps()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("reader-goto-bar"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it.filter(Char::isDigit).take(6)
                    invalid = false
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .focusRequester(focusRequester)
                    .background(Paper)
                    .border(if (invalid) 2.dp else 1.5.dp, Ink)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("reader-goto-input"),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                textStyle = TextStyle(color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(Ink),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text("1..$count", color = InkSecondary, fontSize = 16.sp)
                        inner()
                    }
                },
            )
            androidx.compose.runtime.CompositionLocalProvider(LocalDispatch provides { submit() }) {
                T(stringResource(Res.string.reader_goto_go), "submit", selected = true, horizontalPadding = 14.dp, fontSize = 15)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (invalid) {
                Text(stringResource(Res.string.reader_goto_range_error, count), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(
                    if (epub) "${stringResource(Res.string.reader_go_to_epub_position)} (1–$count)"
                    else "Sayfaya git (1–$count)",
                    color = InkSecondary, fontSize = 13.sp,
                )
            }
            B("close", "Kapat", "gotoClose", Modifier.size(48.dp), io = true)
        }
    }
}

@Composable
private fun StatusText(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    Text(text, modifier, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        textAlign = align, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun ZoneSemantics(state: UiState, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val zones = state.readerZones()
    val uniqueActions = zones.mapIndexedNotNull { index, key ->
        val label = tr(zoneActions[key].orEmpty())
        if (label.isEmpty()) null else label to index
    }.distinctBy { it.first }
    Column(
        modifier.semantics {
            if (state.readerTouchEnabled()) {
                customActions = uniqueActions.map { (label, index) ->
                    CustomAccessibilityAction(label) {
                        dispatch("zone:$index")
                        true
                    }
                }
            }
        },
    ) {
        repeat(3) { row ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                repeat(3) { col ->
                    val index = row * 3 + col
                    Box(Modifier.weight(1f).fillMaxHeight().testTag("reader-zone-$index").clearAndSetSemantics {})
                }
            }
        }
    }
}


@Composable
private fun ReaderError(state: UiState, modifier: Modifier) {
    val live = state.catalog != null
    Column(modifier.fillMaxSize().background(Paper).testTag("reader-error")) {
        ReaderHeading(if (live) state.s("r.filename") else "bozuk-dosya.epub")
        Column(Modifier.fillMaxSize().padding(40.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("Bu dosya açılamadı."), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(state.s("msg").ifEmpty { stringResource(Res.string.reader_broken_message) }, fontSize = 17.sp, textAlign = TextAlign.Center)
            MirroredRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T("Kitaplığa dön", "back")
                T("Birlikte aç", if (live) "catalog:external:${state.i("r.book")}" else "stub:Yüklü okuyucular listelenir")
            }
        }
    }
}

@Composable
internal fun TtsBar(state: UiState, modifier: Modifier, large: Boolean = false) {
    if (state.catalog != null) {
        val paused = state.b("r.ttsPaused")
        val options = state.b("r.ttsOptions")
        // A lit bar under a night page is all the eye sees; it is dark with the page until its settings open.
        val night = state.readingBackground() == "night" && !options
        val ground = if (night) Color(0xFF121212) else Paper
        val ink = if (night) Color(0xFFC2C0BA) else Ink
        val corner = roundCornerRoom()
        // On a tabletop's lower half the bar fills more of it: the same buttons, a taller row and a
        // larger Play/Pause, so the hand finds them from across the hinge.
        val rowHeight = when {
            large -> 104.dp
            LocalDensity.current.fontScale > 1.3f -> 84.dp
            else -> 60.dp
        }
        // The sentence itself is underlined on the page, so it is not repeated here.
        Column(
            modifier.fillMaxWidth().registerOverlayBounds("ttsBar").background(ground).consumeBackgroundTaps()
                .drawBehind { drawRect(ink, size = Size(size.width, 1.5.dp.toPx())) }.testTag("tts-bar")
                .padding(bottom = corner),
        ) {
            if (options) SpeechOptions(state)
            MirroredRow(Modifier.fillMaxWidth().padding(horizontal = corner / 2).height(rowHeight)) {
                val cell = Modifier.weight(1f)
                SpeechButton("stop", stringResource(Res.string.tools_speech_finish), "tts", cell, ink = ink, large = large)
                SpeechButton("prevch", stringResource(Res.string.tools_speech_previous), "ttsSkip:-1", cell, short = stringResource(Res.string.tools_speech_back), ink = ink, large = large)
                SpeechButton(if (paused) "play" else "pause",
                    stringResource(if (paused) Res.string.tools_speech_resume else if (state.b("r.ttsWaiting")) Res.string.tools_speech_making else Res.string.tools_speech_pause),
                    "ttsPause", cell.testTag("tts-play-pause"), main = true, ink = ink, large = large)
                SpeechButton("nextch", stringResource(Res.string.tools_speech_next), "ttsSkip:1", cell, short = stringResource(Res.string.tools_speech_ahead), ink = ink, large = large)
                // One sentence alone on the screen, or back to the page with it underlined.
                val single = state.b("r.ttsSingle")
                SpeechButton(if (single) "page" else "aa",
                    stringResource(if (single) Res.string.tools_speech_page else Res.string.tools_speech_single),
                    "tog:r.ttsSingle", cell, ink = ink, large = large)
                SpeechButton(null, stringResource(Res.string.tools_speech_options), "tog:r.ttsOptions", cell,
                    sign = speedText(state.n("r.speed", 1.0)), active = options, short = stringResource(Res.string.tools_speech_speed), ink = ink, large = large)
            }
        }
        return
    }
    MirroredRow(
        modifier.fillMaxWidth().height(74.dp).registerOverlayBounds("ttsBar").background(PaperLift).topRule()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        B("minus", "Yavaşlat", "step:r.speed:-0.1:0.5:3", Modifier.weight(1f), io = true)
        Text("${formatOneDecimal(state.n("r.speed"))}×",
            Modifier.widthIn(min = 56.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
        B("plus", "Hızlandır", "step:r.speed:0.1:0.5:3", Modifier.weight(1f), io = true)
        B("stop", "Durdur", "tts", Modifier.weight(1f), io = true)
        B("sleep", "Uyku", "stub:Uyku zamanlayıcısı: 15 dk", Modifier.weight(1f), io = true, sub = tr("15 dk"))
        B("speak", "Ses", "stub:Android TTS ses listesi açılır", Modifier.weight(1f), io = true, sub = tr("Türkçe"))
    }
}

private fun speedText(speed: Double) = "${formatOneDecimal(speed)}×"

/** One of the buttons under a book being read: a sign over its name, like the reader's menu. */
@Composable
internal fun SpeechButton(
    icon: String?, label: String, action: String, modifier: Modifier,
    main: Boolean = false, sign: String = "", active: Boolean = false,
    /** What stands under the sign on a phone, where the whole name is cut short. */
    short: String = label,
    ink: Color = Ink,
    /** On a tabletop's lower half: a taller button and a larger sign, still the same button. */
    large: Boolean = false,
) {
    val shown = if (LocalWindowLayout.current.isPhoneWidth) short else label
    Column(
        modifier.fillMaxHeight()
            .semantics { selected = active; contentDescription = if (sign.isEmpty()) label else "$label, $sign" }
            .action(action)
            .then(if (active) Modifier.drawBehind {
                drawRect(ink, Offset(size.width * .12f, 0f), Size(size.width * .76f, 4.dp.toPx()))
            } else Modifier)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.height(if (large) 40.dp else 28.dp), contentAlignment = Alignment.Center) {
            // Play and pause turn into each other: the old sign shrinks away as the new one grows.
            val moving = io.github.zaryob.fumiha.core.ui.LocalMotion.current
            androidx.compose.animation.AnimatedContent(
                icon,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(motionSpec(moving, Motion.QUICK, Motion.Enter)) +
                        androidx.compose.animation.scaleIn(motionSpec(moving, Motion.SHORT, Motion.Enter), initialScale = 0.6f)) togetherWith
                        (androidx.compose.animation.fadeOut(motionSpec(moving, Motion.QUICK, Motion.Exit)) +
                            androidx.compose.animation.scaleOut(motionSpec(moving, Motion.QUICK, Motion.Exit), targetScale = 0.6f))
                },
                contentAlignment = Alignment.Center,
            ) { shown ->
                if (shown != null) Icon(shown, Modifier.size(if (large) 34.dp else if (main) 28.dp else 24.dp), ink)
                else Text(sign, color = ink, fontSize = if (large) 19.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Text(shown, color = ink, fontSize = if (large) 14.sp else 13.sp, lineHeight = if (large) 17.sp else 15.sp,
            maxLines = 2, textAlign = TextAlign.Center,
            fontWeight = if (main || active) FontWeight.Bold else FontWeight.Medium, overflow = TextOverflow.Ellipsis)
    }
}

/** How the book is read: how fast, for how long and in whose voice. */
@Composable
private fun SpeechOptions(state: UiState) {
    val speed = state.n("r.speed", 1.0)
    val phone = LocalWindowLayout.current.isPhoneWidth
    val minutes = state.i("r.sleep")
    Column(
        Modifier.fillMaxWidth().bottomRule(1.dp, Ink).padding(horizontal = 22.dp, vertical = 12.dp).testTag("tts-options"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LabeledChoices(stringResource(Res.string.tools_speech_speed)) { modifier ->
            MirroredRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                B("minus", stringResource(Res.string.tools_speech_slower), "ttsSpeed:${speed - .1}", io = true, disabled = speed <= .5)
                Segment(listOf(0.8, 1.0, 1.2, 1.5, 2.0).map { Choice(if (phone) speedText(it).dropLast(1) else speedText(it), "ttsSpeed:$it", speedText(it) == speedText(speed)) }, Modifier.weight(1f))
                B("plus", stringResource(Res.string.tools_speech_faster), "ttsSpeed:${speed + .1}", io = true, disabled = speed >= 3.0)
            }
        }
        LabeledChoices(stringResource(Res.string.tools_speech_sleep)) { modifier ->
            // Where the chapter ends, when the book has chapters to end.
            val choices = listOf(0, 15, 30, 60) + if (state.document.chapters.isNotEmpty()) listOf(-1) else emptyList()
            Segment(choices.map {
                val label = when (it) {
                    0 -> tr("Kapalı")
                    -1 -> stringResource(Res.string.tools_sleep_chapter)
                    else -> stringResource(Res.string.tools_sleep_minutes, it)
                }
                Choice(label, "ttsSleep:$it", it == minutes)
            }, modifier)
        }
        // The device voice is stored as a marker; naming it here keeps it in the app's current language.
        val stored = state.s("r.voice.name")
        val voice = when {
            stored == "device" -> tr("Cihaz sesi")
            stored.isEmpty() -> tr("Otomatik")
            else -> stored
        }
        MenuListRow(label = stringResource(Res.string.tools_speech_voices), action = "ttsVoices", trailing = "$voice ›", lastRow = true)
    }
}

private const val REMOVED_NOTICE_MS = 10_000L

/** How long the pen mark, grown into the button at a touch, waits for the pen to be taken. */
private const val PEN_GROWN_MS = 4_000L
