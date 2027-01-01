package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.clipToPage
import io.github.zaryob.fumiha.core.ui.signColour
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.currentDecimalSeparator
import androidx.compose.ui.draw.alpha
import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.zaryob.fumiha.core.ui.MessageTimeout
import androidx.compose.ui.semantics.role
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.SliderLine
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.stripTextSize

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
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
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
import io.github.zaryob.fumiha.state.wereHere
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.chapterHeading
import io.github.zaryob.fumiha.state.notebookInTab
import io.github.zaryob.fumiha.state.carriedInk
import io.github.zaryob.fumiha.state.CHOOSE_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.OPEN_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.choosesQuoteNotebook
import io.github.zaryob.fumiha.state.quoteJustAdded
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.NOTE_KEPT
import io.github.zaryob.fumiha.state.pageTextSave
import io.github.zaryob.fumiha.state.pdfSpread
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.minutesLeftInBook
import io.github.zaryob.fumiha.state.minutesLeftInChapter
import io.github.zaryob.fumiha.state.readerTabs
import io.github.zaryob.fumiha.state.touchZoneIndex
import io.github.zaryob.fumiha.state.returnOfferPage
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.screenPages
import io.github.zaryob.fumiha.state.shownPages
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.CitationPill
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.touchSize
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.keptForLeaving
import io.github.zaryob.fumiha.core.ui.CurlPart
import io.github.zaryob.fumiha.core.ui.PageCurlSheet
import io.github.zaryob.fumiha.core.ui.curlDrags
import io.github.zaryob.fumiha.core.ui.curlPart
import io.github.zaryob.fumiha.core.ui.pageTurn
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.motionSpec
import androidx.compose.animation.togetherWith
import io.github.zaryob.fumiha.core.ui.appearSoftly
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.FootLevel
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.Leaving
import io.github.zaryob.fumiha.core.ui.LocalFootPanel
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.formatOneDecimal
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.rememberFootPanel
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.standsAtFoot
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.disabledAlpha
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.EInkFrameLine
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// E Ink repaints slowly, so a dragged selection is re-read a few times a second, not every frame.
private val STATUS_ROW_HEIGHT = PaneStatusHeight
/** How many letters of a chapter's name the line under the page can say before it is cut short. */
private const val CHAPTER_NAME_ROOM = 24
/**
 * The one bar's width in a wide, low window: a 48 dp target with room for its rule against the
 * page. `WindowLayout.usesSideBar` decides when it is drawn.
 */
internal val SideBarWidth = 72.dp
/** The status line stays under the page, thin enough to leave nearly the whole height to it. */
internal val SideStatusHeight = 24.dp
private const val SELECTION_DRAG_INTERVAL_MS = 120L
private const val FILL_HINT_DURATION_MS = 3000L
/** How long the way back to a note stands over the page it opened, before it makes way for the words. */
private const val RETURN_PILL_MS = 5000L

@Composable
fun PrototypeReader(
    state: UiState,
    modifier: Modifier = Modifier,
    comparisonContent: (@Composable (Modifier) -> Unit)? = null,
    pageContent: (@Composable (Modifier) -> Unit)? = null,
    /** The other of two books open side by side; [state] and [pageContent] are the one last touched. */
    companion: ReaderCompanion? = null,
) {
    // Here, above everything that is laid out one way upright and another on its side.
    CloseMenusOnTurn(state)
    DismissNoticesOnTurn(state)
    val spread = rememberPageColourSpread(state, companion?.state)
    // What is chosen in the reader is marked in the colour of the book that is open.
    CompositionLocalProvider(
        io.github.zaryob.fumiha.core.ui.LocalCloth provides io.github.zaryob.fumiha.core.ui.bookCloth(state.i("r.book")),
        LocalPageColourSpread provides spread,
        LocalDispatch provides notebookTabDispatch(state, spread.dispatching(state)),
    ) {
        when (state.s("screen")) {
            "zones" -> ZonesScreen(state, modifier)
            "qbset" -> QuickSettings(state, modifier)
            else -> when {
                state.b("r.err") -> ReaderError(state, modifier)
                state.b("r.loading") -> OpeningScreen(state, modifier)
                else -> {
                    val arrival = rememberNotebookArrival()
                    ReadingScreen(arrival.shownOf(state, moves = !notebookTakesTab(state)), modifier, pageContent, comparisonContent, companion, arrival)
                }
            }
        }
    }
}

/**
 * One book's page and all that rides on it: the page itself, the touches that turn it and the
 * handwriting over it. Two books side by side are two of these, each drawn from its own book.
 * [inkBounds] names the page's place for the pen engine.
 */
@Composable
internal fun ReaderBookPane(
    state: UiState,
    book: DemoBook,
    pageContent: (@Composable (Modifier) -> Unit)?,
    pageSurface: Modifier,
    pageFooter: Dp,
    penOut: Boolean,
    sharedPenOut: Boolean,
    viewportWidth: Dp,
    viewportHeight: Dp,
    topLeft: Offset = Offset.Zero,
    inkBounds: String = "inkViewport",
    /** Room kept at the head of the page for the divider's handle, where the page is the lower of two. */
    headRoom: Dp = 0.dp,
    /** A menu is open over the pages: the pen is put down until it shuts, and a touch only shuts it. */
    held: Boolean = false,
) {
    // The pen stays taken while a menu is open, and its bar comes back with the menu gone; it
    // only does not write meanwhile. A finger drawing on a page under an open menu was a fault.
    val bookPen = penOut && !held
    val sharedPen = sharedPenOut && !held
    val live = state.catalog != null
    if (headRoom > 0.dp && live) {
        // A page of fixed size is drawn that much shorter. A page laid out for the view moves down
        // instead and keeps its size, so nothing is laid out again and its ink stays where it was;
        // what slides past the foot is cut off here, and the pen's bounds with it.
        Box(pageSurface.padding(bottom = pageFooter).clipToBounds()) {
            ReaderBookPane(
                state, book, pageContent,
                Modifier.fillMaxSize().then(if (book.fixed) Modifier.padding(top = headRoom) else Modifier.offset(y = headRoom)),
                0.dp, penOut, sharedPenOut, viewportWidth, viewportHeight, topLeft, inkBounds, held = held,
            )
        }
        return
    }
    val page = state.i("r.page")
    val flow = state.flow(book)
    val menu = state.b("r.menu")
    val pen = state.b("r.pen.on")
    val selection = state.s("r.sel")
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val density = LocalDensity.current
    var marks by remember(book.id, page, flow) { mutableStateOf<MarkBounds?>(null) }
    val savedPan = Offset(state.n("r.pdf.panX").toFloat(), state.n("r.pdf.panY").toFloat())
    var livePan by remember(savedPan, page) { mutableStateOf(savedPan) }
    var drawBoxStart by remember { mutableStateOf<Offset?>(null) }
    var drawBoxEnd by remember { mutableStateOf<Offset?>(null) }
    val canPan = !flow && state.zoom() > 1f && state.b("r.gest") && state.b("r.touch")
    val zoneEnabled = flow || state.i("r.pdf.grid") <= 1
    val reflowPdf = live && book.fixed && state.s("r.pdf.layout") == "reflow" && state.i("r.pdf.grid") <= 1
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
    // The pen bar floats over the page: opening it must not resize or shift what is being read.
    // A page being cropped on a phone stands clear of the sheet at the foot, so all four grips can be reached.
    val cropping = live && book.fixed && state.b("r.pdf.cropSelect") && phoneReader()
    val documentSurface = if (live) {
        pageSurface.padding(bottom = pageFooter + if (cropping) CROP_SHEET_ROOM else 0.dp)
    } else pageSurface
    val nativePdf = LocalPageTurnsItself.current && book.f.equals("PDF", ignoreCase = true)
    val dragTurnsPage = !book.fixed || state.dragTurnsFixedPage(nativePdf)
    val curl = rememberReaderCurl(state, book.fixed, penOut || sharedPenOut, dragTurnsPage)
    val paper = remember { PagePaper() }
    if (pageContent != null) CompositionLocalProvider(LocalPageCurl provides curl, LocalPagePaper provides paper) {
        pageContent(
            documentSurface.registerOverlayBounds(inkBounds)
                .pageTurn(state.turnKey(), if (LocalPageTurnsItself.current) "none" else state.s("r.turnAnim", "none"), state.b("r.rtl"))
                // Inside the turn, so that a bookmarked page takes its ribbon with it.
                .pageRibbon(state, paper)
                .curlPart(curl, CurlPart.PAGE),
        )
    }
    else if (flow) FlowPage(state, pageSurface.pageRibbon(state), onMarks = { marks = it })
    else FixedPage(state, book, livePan, pageSurface.pageRibbon(state))
    val notebookPen = LocalNotebookPen.current
    val notebookPanelOpen = sharedPen && notebookPen?.panelOpen == true
    // One rule for every page a pen is out on: there a finger writes, and turns nothing.
    val barOpen = if (sharedPen) notebookPen?.barOpen != false else state.penExpanded()
    // A book read on its night ground has its menus and sheets as dark as its page.
    val nightAround = state.isNightMode()
    val nightTablet = tabletLayout()
    // The ground holds for the whole app, not for this page: the library and the notebooks stand on
    // the same paper, and a split's two pages are the same paper. Nothing is put back on leaving.
    val ground = state.readingBackground()
    androidx.compose.runtime.DisposableEffect(ground, nightTablet) {
        io.github.zaryob.fumiha.core.ui.useGround(ground, nightTablet)
        onDispose { }
    }
    val fingerWrites = fingerWritesWithPen(
        penOut = bookPen || sharedPen, nativeStylus = LocalNativeStylusInput.current,
        penOnly = LocalPenOnlyDrawing.current, touchLock = state.penPalmLock(),
        besidePen = LocalFingerBesidePen.current, barOpen = barOpen,
    )
    // With the pen bar folded a finger does not draw, so the page keeps its taps, long presses and
    // swipes while the pen is out; only the pen's own touches are set aside.
    val fingerPage = pen && !fingerWrites && (LocalNativeStylusInput.current || !barOpen)
    if (pageZonesActive(zoneEnabled, bookPen, fingerPage, fingerWrites) && !state.liveNoteOpen() && (!live || (!state.b("r.epub") && !reflowPdf) || menu)) {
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
        val curlHandlesFixedDrag = curl != null && !menu && dragTurnsPage
        val panVertically: ((Float) -> Unit)? = if (curlHandlesFixedDrag && nativePdf && state.s("r.pdf.zoom") == "width") {
            { dy -> dispatch("reader:pan:0:$dy") }
        } else null
        val zones = (if (live) documentSurface else Modifier.fillMaxSize()).then(penTouches)
            .then(if (curl != null && !menu) Modifier.curlDrags(curl, panVertically) else Modifier)
            .pointerInput(flow, menu, touch, spread) {
            var downAt = Offset.Zero
            detectTapGestures(
                onPress = { downAt = it },
                onTap = { at ->
                    if ((at - downAt).getDistance() <= viewConfiguration.touchSlop) {
                        currentTap(at, touchZoneIndex(at.x / size.width, at.y / size.height))
                    }
                },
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
        } else if (live && !menu && book.fixed && !curlHandlesFixedDrag) Modifier.pointerInput(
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
            val panLive = nativePdf && !drawingBox && !state.b("r.pdf.select") &&
                (state.s("r.pdf.zoom") == "width" || state.zoom() > 1f)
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
                        panLive -> Unit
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
                if (panLive) dispatch("reader:pan:${amount.x}:${amount.y}")
                end = change.position
                if (drawingBox) drawBoxEnd = change.position
            }
        } else Modifier).then(if (live && !menu && book.fixed && !spread) Modifier.pointerInput(Unit) {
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
    // On a phone a crop is set with a frame and its grips, not by drawing a box across the page.
    if (cropping) PhoneCropTool(state, documentSurface)
    // Handwriting comes with the words it stands by, never on a page that is still empty.
    if (!spread && !(live && state.b("r.epub") && state.b("r.inkHeld")) &&
        (bookPen || sharedPen || state.ink().isNotEmpty() || state.carriedInk().isNotEmpty()) && (!live || !book.fixed || (state.i("r.inkPage") == page && state.i("r.pdf.grid") <= 1))) {
        InkLayer(
            state,
            // The writing on a page goes with it when it turns; with the pen out it stays the pen's alone.
            if (live) documentSurface.clipToBounds().curlPart(curl.takeUnless { bookPen || sharedPen }, CurlPart.INK) else Modifier.fillMaxSize(),
            // Beside a notebook the open panel is the notebook bar's: the tap folds that one.
            onFingerTap = fingerTapWithPen(
                fingerWrites, state.penToolsOpen() || notebookPanelOpen,
                if (notebookPanelOpen) { _, _ -> notebookPen?.foldPanel(); Unit } else onTap,
            ),
            sharedPen = sharedPen,
            bookPen = bookPen,
        )
    }
    if (curl != null) PageCurlSheet(curl, documentSurface.clipToBounds())
}

@Composable
private fun ReadingScreen(
    state: UiState,
    modifier: Modifier,
    pageContent: (@Composable (Modifier) -> Unit)?,
    comparisonContent: (@Composable (Modifier) -> Unit)?,
    companion: ReaderCompanion?,
    arrival: NotebookArrival?,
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
    // On an upright phone two pages stand one above the other; there is no room for them side by side.
    // Two pages of one book lying across are always side by side, as a spread is.
    val splitHorizontal = (state.s("r.splitStyle") == "h" || (state.sideAcross() && state.b("r.landscape")) || phoneOnSide()) && !pagesStackOnly()
    // Two pages of one book that turn together stand in the order they are read in.
    val splitSwap = if (state.sideAcross()) state.rightToLeft else sidesSwapped(phoneLayout(), state.b("r.splitSwap"))
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val density = LocalDensity.current
    val noteImeVisible = split == "text" && WindowInsets.ime.getBottom(density) > 0
    // A half-opened book is fifty-fifty on its fold; a flat window keeps the stop it was left on.
    val splitStop = if (window.posture == WindowPosture.Book) SplitStop.Even else splitStopOf(state.s("r.splitRatio"))
    val splitBookShare = splitStop.bookShare
    // The keyboard takes most of a stacked split, leaving the book a quarter.
    val stackedBookShare = if (noteImeVisible) 0.25f else splitBookShare
    var dragShare by remember { mutableStateOf<Float?>(null) }
    var topLeft by remember { mutableStateOf(Offset.Zero) }
    val reflowPdf = live && book.fixed && state.s("r.pdf.layout") == "reflow" && state.i("r.pdf.grid") <= 1
    // An EPUB page takes ink too, kept with the layout it was written in.
    // Two books side by side: the pen is out for both, if either takes it.
    val readers = companion?.takeIf { live && pageContent != null && state.besideReader() }
    val penSupported = state.pageTakesInk(book) || readers?.state?.let { other ->
        other.books.firstOrNull { it.id == other.i("r.book") }?.let(other::pageTakesInk)
    } == true
    // Nothing floats on top of the reading page; tapping the bottom row or center zone opens the menu.
    // Round corners lift the row, and the page with it, so the bars that take its place cover no line either.
    // Wide and low, the window gives the reader one bar down its right edge; the page keeps the
    // whole height but for a thin status line.
    val sideBar = window.usesSideBar
    // A phone has its own menu for a real book: one panel at the foot and no bar over the page. On
    // its side a bar of the phone's own stands down the edge beside it.
    val phoneMenu = live && phoneReader()
    val sidePhone = phoneMenu && sideBar
    // A side bar already takes the status line out of the page's height, so the page reserves
    // nothing for it; everywhere else the status row keeps its full height.
    val statusHeight = if (status && !sideBar) STATUS_ROW_HEIGHT + roundCornerRoom() else 0.dp
    // On an upright phone a second book and a translation are tabs over the foot line, each on the whole page; opened out it has room for both.
    val tabs = if (fullNotebook || window.isOpenedPhone) null else phoneSplitTabs(state, live, readers)
    NotebookTabTold(state)
    // Behind its tab the notebook is a page of its own, with its own pen and menu, and nothing of it is beside the book.
    val notebookTabbed = tabs?.notebook == true
    val footerHeight = statusHeight + if (tabs != null && !tabs.choosing) PhoneSplitTabsHeight else 0.dp
    val toolOpen = state.s("r.tool.mode").isNotEmpty()
    // Where a phone that folds in three already stands the index in a panel of its own, choosing
    // the index leaves the page to it: no menu and no bar are drawn over the panels.
    val indexStandsInPanel = window.threePanels && !fullNotebook && notebook != null && split == "text"
    // Two different things side by side keep a half of the status line each, under their own
    // page, beside the reader's one bar as everywhere else: one line under both said nothing of
    // the second.
    // Folded in three, the panels keep the one line under them that they have always had.
    val threePanelsNow = window.threePanels && !fullNotebook && notebook != null && split in listOf("text", "doc", "other")
    // A phone's notebook has no line of its own, and the bar down the edge says the book's place.
    val phoneNotebook = splitNotebook && phoneMenu && !threePanelsNow
    val sideHalves = sideBar && split.isNotEmpty() && !fullNotebook && !state.sideAcross() && !threePanelsNow && !phoneNotebook
    // The status line the side bar leaves under the page: thin, and still the way into the menu.
    // The line gives way to a mark's tools but keeps its room: a page laid out again as they open
    // would move the words from under the finger that is picking them.
    // A phone says the page's number in its bar and draws how far the book is read over the page's foot.
    val sideStatus: (@Composable () -> Unit)? = if (status && !sideHalves && (!sidePhone || fullNotebook)) {
        { if (!toolOpen) ReadingStatus(state, Modifier, thin = true) }
    } else null

    // The bar over the page takes this much of it; the page moves down by as much while the bar is
    // there, so no line shows cut in half under it. The page keeps its size: nothing is laid out again.
    var topBarHeight by remember { mutableStateOf(0) }
    // Where the reader's own pen bar is drawn while it is open down an edge: a half of the status
    // line that really lies under it keeps its words clear of it.
    var penBarBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // The notebook beside the book has a menu of its own, opened by a touch on its page. It is
    // drawn here, across both pages, in the place of the book's; only one of the two is ever open.
    val notebookFrame = LocalNotebookPen.current?.frame
    val notebookMenu = live && notebook != null && !fullNotebook && notebookFrame?.menu == true &&
        notebookBesideBook(split, window.threePanels) && !notebookTabbed
    LaunchedEffect(menu) { if (menu) notebookFrame?.close() }
    // The contents take the whole screen of a phone on its side, the bar's part of it too.
    val sideContents = sidePhone && contents && !state.menuOnSide() && !fullNotebook && !indexStandsInPanel
    // On a phone the pen's bar is one of its own: down the edge of a phone on its side, in the bar's place.
    val phonePen = phoneMenu && pen && state.penExpanded() && penSupported && state.i("r.pdf.grid") <= 1 && !toolOpen && !fullNotebook
    val sidePen = sidePhone && phonePen && !menu && !state.liveNoteOpen() && !(notebook != null && notebookBesideBook(split, window.threePanels))
    val topBarShown = !sideBar && ((menu && !phoneMenu) || (notebookMenu && !phoneNotebook)) && !fullNotebook && !(contents && indexStandsInPanel)
    val pageShift = if (topBarShown) topBarHeight else 0
    // A touch on either of two pages shuts the menu, whichever page or notebook it was opened for.
    val menuUp = menu || notebookMenu
    var menuHeight by remember(menu, notebookMenu) { mutableStateOf(0) }
    val shutMenus: () -> Unit = {
        notebookFrame?.close()
        if (menu) dispatch("zact:menu")
    }
    ReaderSideBarFrame(
        sideBar = sideBar,
        bar = {
            if (!sidePhone || fullNotebook) ReaderSideBar(state)
            // With the pen out its own strip stands in the bar's place, and Done brings the bar back.
            else if (sidePen) PhonePenStrip(bookPhonePen(state), upright = true, Modifier.registerOverlayBounds("penBar").sideEdge(LocalLayoutDirection.current == LayoutDirection.Rtl).fillMaxHeight())
            else PhoneSideBar(
                state, menu = menu, speaking = tts && !menu,
                // Beside a notebook the pen is the notebook's own button.
                penShown = penSupported && state.i("r.pdf.grid") <= 1 && !(notebook != null && notebookBesideBook(split, window.threePanels)),
                place = if (status && !sideHalves) "${readingPlace(state)} / ${state.screenPages}" else "",
                notebookPen = if (phoneNotebook) ({ place -> notebook?.invoke(place, "penCell") }) else null,
            )
        },
        statusLine = sideStatus,
        barWidth = if (sidePhone && !fullNotebook) PhoneSideBarWidth else SideBarWidth,
        over = {
            FootSheet(sideContents) { PhoneSideContents(state, book) }
            // The question whether to leave lies across the bar too: nothing else is answered before it.
            FootSheet(sidePhone && !sideContents && state.b("r.exitConfirm") && !fullNotebook) { PhoneLeaveSheet() }
        },
    ) { frame ->
        ReaderPageLayout(
            state,
            showSelection = !menu && !state.liveNoteOpen() && (selection == "bar" || selection == "style"),
            modifier = modifier.then(frame),
            header = {
                if (topBarShown && notebookMenu) {
                    notebook?.invoke(Modifier.onSizeChanged { topBarHeight = it.height }, "menuTop")
                } else if (topBarShown) {
                    ReaderTopBar(
                        state,
                        title = if (state.menuOnSide()) state.s("r.compare.title") else book.t,
                        detail = chapterLabel(state, page),
                        modifier = Modifier.onSizeChanged { topBarHeight = it.height },
                    )
                }
            },
        ) {
        val noteImePadding = if ((split == "text" && !notebookTabbed) || fullNotebook) Modifier.imePadding() else Modifier
        val surfaceBg = state.pagePaper()
        val underTopBar = Modifier.offset { androidx.compose.ui.unit.IntOffset(0, pageShift) }
        BoxWithConstraints(Modifier.fillMaxSize().then(noteImePadding).background(surfaceBg).clipToPage().testTag("reader")
            .colourSpreadsFromTouch(LocalPageColourSpread.current)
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
            val besidePages = split.isNotEmpty() && !fullNotebook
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
            val notebookInView = live && notebook != null && !fullNotebook && !notebookTabbed && notebookBesideBook(split, threePanel)
            // An upright phone's quick bar is on the page while it is read, in a book that takes ink too:
            // the pen is a word of the foot line or the menu there, so nothing else has the place.
            val phoneQuick = phoneMenu && !sidePhone && state.b("r.quick") && !pen && !menu && !tts && !toolOpen && !notebookInView && !fullNotebook &&
                state.i("r.pdf.grid") <= 1 && !state.liveNoteOpen() && selection.isEmpty() && !state.b("r.goto") && tabs?.penAway != true &&
                !state.b("r.pdf.cropSelect") && !state.b("r.pdf.regionSelect") && !state.b("r.pdf.select") &&
                state.quickToolsShown(penSupported).isNotEmpty()
            val quickAtSide = phoneQuickAtSide(state.s("r.qbStyle"))
            val quickFoot = if (phoneQuick && !quickAtSide) phoneQuickHeight(state.i("r.qbSize", 100)) else 0.dp
            // Center cropped pages in the visible reading area. Keep that area stable when the
            // menu, a selection or the pen temporarily replaces the quick bar.
            val aboveQuickBar = !book.fixed || (state.s("r.pdf.layout") == "crop" && state.i("r.pdf.grid") <= 1)
            val quickRoom = if (phoneMenu && !sidePhone && aboveQuickBar && !quickAtSide && state.b("r.quick") && state.quickToolsShown(penSupported).isNotEmpty())
                phoneQuickHeight(state.i("r.qbSize", 100)) else 0.dp
            val bookPen = pen && !notebookInView
            val sharedPen = notebookInView && LocalNotebookPen.current?.penPicked == true
            // On a tabletop split the pen bar stays along the window's bottom, off the hinge. A wide,
            // low window has no height for a bar down its side: only its two ends were left in sight.
            val effectivePenDock = if (tabletopActive || (sideBar && state.penDock() in listOf("left", "right"))) "bottom" else state.penDock()
            // Everything that rides on the reading page, wherever the page is placed.
            // One above the other, the divider's handle reaches into the head of the lower page: that
            // page keeps clear of it (see [ReaderBookPane]).
            val lowerPlace = (if (splitSwap) 0 else 1).takeIf { besidePages && !splitHorizontal && !threePanel && tabs == null }
            val renderPage: @Composable (Modifier, Dp) -> Unit = { pageSurface, pageFooter ->
                ReaderBookPane(state, book, pageContent, pageSurface, pageFooter, bookPen, sharedPen, viewportWidth, viewportHeight, topLeft,
                    headRoom = if (lowerPlace == 0) StackedHeadRoom else 0.dp, held = menuUp)
            }
            val ownDispatch = LocalDispatch.current
            // Of two books side by side the first reader keeps the book's place on screen and the
            // second the side page's, whichever of them was touched last.
            val own = if (readers != null) remember(state, ownDispatch, pageContent) {
                ReaderCompanion(state, ownDispatch, checkNotNull(pageContent))
            } else null
            val inBookPlace = if (state.readsBeside()) readers else own
            val inSidePlace = if (state.readsBeside()) own else readers
            // One of the two books in its place: its page and what rides on it, drawn from its own
            // reader, and under it its half of the status line.
            val readerPane: @Composable (ReaderCompanion, Modifier, Int, Dp, Boolean) -> Unit = { reader, surface, place, paneCorner, paneRoom ->
                val paneRows = paneRoom && !toolOpen
                val paneBook = reader.state.books.firstOrNull { it.id == reader.state.i("r.book") }
                val paneFooter = if (paneRoom) PaneStatusHeight + paneCorner else 0.dp
                CompositionLocalProvider(
                    LocalDispatch provides reader.dispatch,
                    LocalMarkSnapper provides (reader.snapMark ?: LocalMarkSnapper.current),
                ) {
                    Box(
                        (if (place == 0) surface else surface.registerOverlayBounds("splitPane"))
                            .background(reader.state.pagePaper()).clipToBounds()
                            .testTag(if (place == 0) "reader-pane-book" else "reader-pane-side"),
                    ) {
                        if (paneBook != null && !reader.state.b("r.loading") && !reader.state.b("r.err")) {
                            ReaderBookPane(
                                reader.state, paneBook, reader.pageContent, Modifier.fillMaxSize(), paneFooter,
                                penOut = reader.state.b("r.pen.on"), sharedPenOut = false,
                                viewportWidth = viewportWidth, viewportHeight = viewportHeight,
                                inkBounds = if (place == 0) "inkViewport" else "sideInkViewport",
                                headRoom = if (place == lowerPlace) StackedHeadRoom else 0.dp,
                                held = menuUp,
                            )
                            if (paneRows) {
                                ReadingStatus(reader.state, Modifier.align(Alignment.BottomCenter), half = paneBook.t,
                                    marked = menu && reader === own, corner = paneCorner, clearOf = penBarBounds)
                            }
                        } else {
                            Text(
                                stringResource(if (reader.state.b("r.err")) Res.string.reader_compare_error else Res.string.reader_opening),
                                Modifier.align(Alignment.Center).padding(28.dp), color = reader.state.pageInkColor(),
                                fontSize = 15.sp, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            // On an upright phone the pen waits in the foot line, where one line runs under the whole page.
            val penPlace = penButtonPlace(
                footLine = phoneMenu && !sidePhone && status && !threePanel && !notebookInView &&
                    (!besidePages || tabletopActive || tabs != null || state.sideAcross()),
                takesInk = penSupported, penUsed = state.penUsedInBook(),
            )
            val footPen = penPlace == PenButtonPlace.FOOT && !(pen && state.penExpanded()) && tabs?.penAway != true &&
                !tts && !state.liveNoteOpen() && selection.isEmpty()
            // The pages with their paper and their status lines, and nothing that opens over them.
            val pagesArrive = if (arrival == null) Modifier
                else arrival.pages(Modifier.settlesForPen(pen || LocalNotebookPen.current?.penPicked == true, arrival::settle))
            Box(Modifier.fillMaxSize().keptForLeaving(state.pagePaper()).then(pagesArrive).colourSpreadsHere(LocalPageColourSpread.current).background(surfaceBg)) {
            if (indexInPanel) {
                // The index on the left turns the book; the notebook (typed or drawn on) keeps the
                // right, and the book keeps the middle.
                ThreePanelPanes(
                    modifier = Modifier.fillMaxSize(),
                    left = { contentsPane -> if (phoneMenu) PhoneFoldIndex(state, book, contentsPane) else ContentsSheet(state, book, contentsPane, embedded = true) },
                    book = { bookPane ->
                        Box(bookPane.shutsMenu(menuUp, shutMenus)) {
                            renderPage(Modifier.fillMaxSize(), footerHeight)
                            if (splitNotebook) {
                                notebook?.invoke(Modifier.fillMaxSize().padding(bottom = footerHeight), "source")
                            }
                            if (status && !toolOpen && !sideBar) {
                                ReadingStatus(
                                    state,
                                    Modifier.align(Alignment.BottomCenter).testTag("three-panel-status"),
                                    // A panel is as narrow as a phone: the way into the menu and the page are all it has room for.
                                    middle = if (phoneMenu) "" else null,
                                )
                            }
                        }
                    },
                    right = { notePane ->
                        if (split == "text") notebook?.invoke(notePane.shutsMenu(menuUp, shutMenus), "split")
                        else SidePage(state, book, notePane, ownStatus = true, corner = 0.dp, comparisonContent = comparisonContent)
                    },
                )
            } else if (threePanel) {
                // The comparison takes the middle: the book on the left, the second book between
                // the folds and the notebook on the right.
                ThreePanelPanes(
                    modifier = Modifier.fillMaxSize(),
                    left = { pane ->
                        val bookPane = pane.shutsMenu(menuUp, shutMenus)
                        if (inBookPlace != null) {
                            readerPane(inBookPlace, bookPane, 0, 0.dp, status && !sideBar)
                        } else Box(bookPane) {
                            renderPage(Modifier.fillMaxSize(), footerHeight)
                            if (status && !toolOpen && !sideBar) {
                                ReadingStatus(state, Modifier.align(Alignment.BottomCenter))
                            }
                        }
                    },
                    book = { pane ->
                        val comparePane = if (split == "doc") pane.shutsMenu(menuUp, shutMenus) else pane
                        if (inSidePlace != null) {
                            readerPane(inSidePlace, comparePane, 1, 0.dp, status && !sideBar)
                        } else {
                            SidePage(state, book, comparePane, ownStatus = true, corner = 0.dp, comparisonContent = comparisonContent)
                        }
                    },
                    right = { notePane -> notebook?.invoke(notePane.shutsMenu(menuUp, shutMenus), "split") },
                )
            } else if (tabletopActive) {
                // The page keeps the status row at the foot of its own half, as it does on a flat window.
                TabletopReader(state, Modifier.fillMaxSize()) { bounds ->
                    Box(bounds) {
                        renderPage(Modifier.fillMaxSize(), footerHeight)
                        if (status && !toolOpen) ReadingStatus(state, Modifier.align(Alignment.BottomCenter), penButton = footPen)
                    }
                }
            } else if (tabs != null && notebookTabbed) {
                PhoneTabbedPages(
                    tabs, tr("Kitap") to stringResource(Res.string.reader_menu_notebook), foot = if (status) statusHeight else roundCornerRoom(),
                    onClose = { dispatch(sideCloseAction(state)) },
                    first = { place ->
                        Box(place.shutsMenu(menuUp, shutMenus)) {
                            renderPage(Modifier.fillMaxSize(), if (status) footerHeight else PhoneSplitTabsHeight + roundCornerRoom())
                            if (status && !toolOpen) ReadingStatus(state, Modifier.align(Alignment.BottomCenter), middle = "")
                        }
                    },
                    second = { place -> notebook?.invoke(place, NOTEBOOK_TAB) },
                    sideCloth = notebookTabCloth(state),
                )
            } else if (tabs != null) {
                PhoneTabbedPages(
                    tabs, if (inBookPlace != null) bookName(inBookPlace) to inSidePlace?.let { bookName(it) }.orEmpty()
                        else tr("Kitap") to stringResource(Res.string.reader_side_translation),
                    foot = if (status) statusHeight else roundCornerRoom(),
                    onClose = { (inBookPlace?.dispatch ?: dispatch)(sideCloseAction(state)) },
                    first = { place ->
                        val surface = place.shutsMenu(menuUp, shutMenus)
                        if (inBookPlace != null) readerPane(inBookPlace, surface, 0, 0.dp, false) else Box(surface) { renderPage(Modifier.fillMaxSize(), 0.dp) }
                    },
                    second = { place ->
                        if (inSidePlace != null) readerPane(inSidePlace, place.shutsMenu(menuUp, shutMenus), 1, 0.dp, false)
                        else SidePage(state, book, place, ownStatus = false, corner = 0.dp, comparisonContent = comparisonContent)
                    },
                )
                if (status && !toolOpen) ReadingStatus(state, Modifier.align(Alignment.BottomCenter), middle = "", penButton = footPen)
            } else if (besidePages) {
                // The book and the page beside it are twins: the same paper, one thin divider with
                // its handle between them, and under each its own half of the status line. Two
                // pages of one book are one thing on screen, so one line runs under both.
                // Under a phone's book and notebook it runs too: the sheet has no line of its own.
                // An opened phone has room for a line of the book's own, under its page alone.
                val ownLine = phoneNotebook && window.isOpenedPhone
                val across = state.sideAcross() || (phoneNotebook && !sidePhone && !ownLine)
                // The rows give way to a mark's tools, and their room stays: the pages keep their lines.
                val room = status && (!sideBar || sideHalves)
                val rows = room && !toolOpen
                val corner = roundCornerRoom()
                // Stacked, only the lower page reaches the screen's rounded corners.
                val bookCorner = if (splitHorizontal || splitSwap) corner else 0.dp
                val sideCorner = if (splitHorizontal || !splitSwap) corner else 0.dp
                val bookFooter = if (room && !across) (if (ownLine) STATUS_ROW_HEIGHT else PaneStatusHeight) + bookCorner else 0.dp
                val closeSide = sideCloseAction(state)
                // Beside a notebook only the book's page moves down for the menu's bar, and only
                // where it stands under it: the notebook's sheet keeps its place and its size.
                val notebookSplit = notebook != null && split == "text"
                val pagesMove = if (notebookSplit) Modifier else underTopBar
                val bookMoves = if (notebookSplit && (splitHorizontal || !splitSwap)) underTopBar else Modifier
                SplitPanes(
                    bookFirst = !splitSwap,
                    bookShare = if (splitHorizontal) splitBookShare else stackedBookShare,
                    draggedShare = dragShare,
                    onDragShare = { dragShare = it },
                    onStop = { stop ->
                        dragShare = null
                        dispatch("set:r.splitRatio:${stop.storedValue}")
                    },
                    modifier = pagesMove.padding(bottom = if (room && across) statusHeight else 0.dp),
                    stacked = !splitHorizontal,
                    onClose = { closed ->
                        dragShare = null
                        // The page dragged over goes and the other one stays, whichever was touched last.
                        when {
                            // Asked on the reader that stays: closing is done to the other one.
                            inBookPlace != null && inSidePlace != null ->
                                (if (closed == SplitPage.Book) inSidePlace else inBookPlace).dispatch(closeSide)
                            closed == SplitPage.Side -> dispatch(closeSide)
                            notebookSplit -> {
                                dispatch(closeSide)
                                dispatch(NOTEBOOK_STAYS)
                            }
                            // Of two pages of one book the second stays.
                            split == "doc" -> {
                                val page = state.i("r.compare.page", 1)
                                dispatch(closeSide)
                                dispatch("jump:$page")
                            }
                            // The list and the translation are nothing without the book: it keeps its smallest place.
                            else -> dispatch("set:r.splitRatio:${nearestSplitStop(0f).storedValue}")
                        }
                    },
                    lineColor = state.pageInkColor(),
                    // On an opened phone the notebook's pages come with their own binding.
                    sideBinds = notebookSplit && phoneOpened(),
                    cloth = splitCloth(state, notebookSplit),
                    strip = splitStrip(state, notebookSplit, sideFirst = splitSwap && inBookPlace != null).takeIf {
                        // Each of two books has margins of its own; the page beside a book is not laid out by them.
                        if (inBookPlace != null && inSidePlace != null) listOf(inBookPlace, inSidePlace).all { it.state.marginHoldsStrip(it.state.i("r.book")) }
                        else state.marginHoldsStrip(state.i("r.book"))
                    },
                    ring = splitCloth(state, besideNotebook = false),
                    arrival = arrival.takeIf { notebookSplit },
                ) { _, bookPane, sidePane ->
                    val bookSurface = bookPane.shutsMenu(menuUp, shutMenus)
                    // A list or a translation has rows and buttons that work beside an open menu;
                    // it shuts the menu from its own ground.
                    val sideSurface = if (split == "other" || split == "translate") sidePane else sidePane.shutsMenu(menuUp, shutMenus)
                    if (inBookPlace != null && inSidePlace != null) {
                        // Each reader is drawn from its own book, always in the same place of this
                        // list, so neither page is made again when the other is touched.
                        listOf(inBookPlace, inSidePlace).forEachIndexed { place, reader ->
                            readerPane(reader, if (place == 0) bookSurface else sideSurface, place,
                                if (place == 0) bookCorner else sideCorner, room)
                        }
                    } else {
                    Box(bookSurface.clipToBounds().then(bookMoves)) {
                        renderPage(Modifier.fillMaxSize(), bookFooter)
                        if (splitNotebook) notebook(Modifier.fillMaxSize().padding(bottom = bookFooter), "source")
                        if (rows && ownLine) ReadingStatus(state, Modifier.align(Alignment.BottomCenter), middle = "")
                        else if (rows && !across) {
                            ReadingStatus(state, Modifier.align(Alignment.BottomCenter), half = book.t,
                                marked = menu && !state.menuOnSide(), corner = bookCorner, clearOf = penBarBounds)
                        }
                    }
                    if (notebookSplit) arrival?.Under(surfaceBg)
                    if (notebook != null && split == "text") notebook(sideSurface, "split")
                    else SidePage(
                        state, book, sideSurface,
                        // What the page's own row holds besides its place is always wanted.
                        ownStatus = !across && (room || split != "doc"),
                        statusShown = rows || split != "doc",
                        corner = sideCorner,
                        comparisonContent = comparisonContent,
                        headRoom = if (lowerPlace == 1) StackedHeadRoom else 0.dp,
                        clearOf = penBarBounds,
                    )
                    }
                }
                if (rows && across) ReadingStatus(state, Modifier.align(Alignment.BottomCenter),
                    middle = if (phoneNotebook) stringResource(Res.string.reader_split_book_and_notebook) else null, penButton = footPen)
            } else {
                // A page of a fixed book goes down to the edge: a strip under it would show in another colour.
                renderPage(Modifier.fillMaxSize().then(underTopBar), if (sidePhone && status && !book.fixed) PhoneSideFoot else footerHeight + quickRoom)
                if (status && !toolOpen && !sideBar) ReadingStatus(state, Modifier.align(Alignment.BottomCenter), penButton = footPen)
            }
            if (sidePhone && status && !sideHalves && !tts && !fullNotebook && !phoneNotebook) PhoneSideProgress(state, Modifier.align(Alignment.BottomStart))
            if (split.isEmpty()) arrival?.Over(surfaceBg)
            }
            // What is said and offered below is the book's: it waits until the book is in view again.
            if (notebookTabbed && tabs?.sideFront == true) return@BoxWithConstraints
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
                // The book's page is not drawn under a whole notebook, so its quote flies over this one.
                QuoteFlightLayer()
                return@BoxWithConstraints
            }
            // In a wide, low window the menu's pages are in the bar down the side: the position is
            // one line along the foot of the page, and an open page a column beside the bar, on the
            // window's right whatever the book's direction. A box over a corner of the page left the
            // beginnings of its lines standing beside it.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val menuPlace = when {
                !sideBar || notebookMenu || sidePhone -> Modifier.align(Alignment.BottomCenter)
                state.s("r.panel").isEmpty() -> Modifier.align(Alignment.BottomCenter)
                else -> Modifier.align(if (rtl) Alignment.TopStart else Alignment.TopEnd)
                    .width(minOf(viewportWidth * .62f, 440.dp)).fillMaxHeight()
            }
            // On a phone the question whether to leave takes the menu's place at the foot.
            val asksToLeave = phoneMenu && state.b("r.exitConfirm") && !(contents && indexInPanel)
            val menuStands = menuUp && !sideContents && !(contents && indexInPanel) && !asksToLeave
            // What stands along the page's foot comes up from it and goes down again. A menu that covers it for a while
            // finds it standing. In another book, or on a screen that was turned, nothing is left of what stood there.
            val noteStands = state.liveNoteOpen()
            val footCovered = sideContents || (contents && indexInPanel) || menuStands
            val (cardRise, speechRise, gotoRise) = androidx.compose.runtime.key(state.i("r.book"), sidePhone, tabletopActive, viewportWidth) {
                Triple(
                    // The live note comes up over the card it is called from.
                    rememberFootPanel(
                        if (noteStands) FootLevel.SHEET else if (selection in listOf("dict", "note", "foot")) FootLevel.MENU else FootLevel.NONE,
                        covered = footCovered, yields = true,
                    ),
                    rememberFootPanel(
                        if (tts && !sidePhone && !tabletopActive) FootLevel.SHEET else FootLevel.NONE,
                        covered = footCovered || (live && menu), yields = true,
                    ),
                    rememberFootPanel(if (live && state.b("r.goto") && !noteStands) FootLevel.SHEET else FootLevel.NONE, covered = footCovered, yields = true),
                )
            }
            val menuRise = rememberFootPanel(
                if (!menuStands) FootLevel.NONE else if (phoneMenu && !notebookMenu) phoneMenuLevel(state) else FootLevel.MENU,
                // A page of the menu in a column down the side does not come from the foot.
                moves = !sideBar || notebookMenu || sidePhone || !menuStands || state.s("r.panel").isEmpty(),
            )
            // The page number asked for from the menu comes up over the menu that goes down.
            val gotoOverMenu = live && state.b("r.goto") && !noteStands && !footCovered
            // One pen bar for the page, the book's or the one of the notebook beside it. A menu, or the contents, stands in its place.
            val penBar = rememberPenBarMotion()
            penBar.Leaving()
            if (sideContents || (contents && indexInPanel) || menuStands) penBar.Stands(false)
            menuRise.Leaving(under = true)
            if (sideContents) {
                // Drawn over the page and the bar together, by the frame around them.
            } else if (contents && indexInPanel) {
                // Beside a notebook the three-panel layout already stands the index in its left panel,
                // so the menu never draws a second list over the page.
            } else if (menuStands) {
                // A page of the menu held by its head comes down with the finger; the sheet reads the pull.
                val sheetPull = remember { SheetPull() }
                // The pull is laid outside the panel's own picture: what leaves is drawn as it stood,
                // with nothing of the finger left in it.
                val measured = menuPlace.followsPull().onSizeChanged { menuHeight = it.height }.risesFromFoot(menuRise)
                // The pen is a touch away here too. Over the list a second book is chosen from it would hide a row.
                val penNear = live && split != "other" && !sideBar && !toolOpen && !tts && !state.liveNoteOpen() && selection.isEmpty() &&
                    state.i("r.pdf.grid") <= 1 && (notebookInView || penSupported)
                // A phone's menu has the pen as one of its words; beside a notebook it takes the notebook's, which writes on both.
                val notebookPen = LocalNotebookPen.current?.takePen
                val penWord = penNear && phoneMenu && (!notebookInView || notebookPen != null)
                CompositionLocalProvider(LocalFootPanel provides menuRise, LocalSheetPull provides sheetPull) { if (notebookMenu) notebook?.invoke(measured, "menu")
                else if (phoneMenu) {
                    val asked = LocalDispatch.current
                    val ask: (String) -> Unit = if (notebookInView && notebookPen != null) remember(asked, notebookPen) {
                        { action ->
                            if (action == "penStart") {
                                asked("zact:menu")
                                notebookPen()
                            } else asked(action)
                        }
                    } else asked
                    CompositionLocalProvider(LocalDispatch provides ask) {
                        PhoneReaderMenu(state, book, flow, viewportHeight, measured, penShown = penWord)
                    }
                }
                else ReadingPanel(state, book, flow, viewportHeight, measured) }
                // Elsewhere its button stands clear of the menu, puts it away and opens the pen bar.
                if (penNear && !phoneMenu) {
                    PenButtonOverMenu(state, { if (topBarShown) topBarHeight else 0 }, { menuHeight }, footerHeight, menuRise) { place ->
                        if (notebookInView) notebook?.invoke(place, "menuPen")
                        else PenRoundButton(stringResource(Res.string.reader_pen_sphere), place, active = pen) { dispatch("penStart") }
                    }
                }
            } else {
                // What stands along the page's foot, which a tablet's notices keep above.
                val footTaken = rememberFootTaken()
                // With the notebook's tab under the page, that tab is the way back: no button over the words,
                // and no room kept above them for one.
                val returnNoteId = state.s("r.returnNote.noteId").takeIf { !state.notebookInTab() }.orEmpty()
                if (returnNoteId.isNotEmpty() && !state.liveNoteOpen()) {
                    // The way back is a hint for the moment the quote's book opens: it goes by
                    // itself after a few seconds, and a turn or leaving the book puts it away sooner.
                    LaunchedEffect(returnNoteId) {
                        delay(RETURN_PILL_MS)
                        dispatch("set:r.returnNote:null")
                    }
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
                // The live note takes the place of the page's number being asked for, and of the card it is called from.
                if (noteStands) {
                    gotoRise.Leaving(under = false)
                    SheetUnderNote.Leaving()
                }
                cardRise.Leaving(under = true)
                if (state.liveNoteOpen()) {
                    LiveNoteCard(state, Modifier.align(Alignment.BottomCenter).takesFoot(footTaken, "note").standsAtFoot(cardRise, written = true))
                } else if (selection in listOf("dict", "note", "foot")) {
                    SelectionCard(state, Modifier.align(Alignment.BottomCenter).takesFoot(footTaken, "card").registerOverlayBounds("selectionCard").standsAtFoot(cardRise))
                }
                cardRise.Leaving(under = false)
                // As tall as the bar turns out: it is taller where its labels take two lines.
                var speechBarHeight by remember { mutableStateOf(0) }
                // The book's and the notebook's tabs stand over the status row: the bar goes above them.
                val tabsRoom = if (tabs != null && !tabs.choosing) PhoneSplitTabsHeight else 0.dp
                // On a tabletop both of these live in the frame that already split the window.
                if (tts && !(live && menu) && state.b("r.ttsSingle") && !tabletopActive) {
                    // Over the page, which stays where the sentence is, down to the bar and no less:
                    // a strip of the page left showing between the two looked like a fault.
                    val bar = if (sidePhone) 0.dp else with(LocalDensity.current) { speechBarHeight.toDp() } + tabsRoom + if (live) 0.dp else statusHeight
                    SingleSentenceView(state, Modifier.fillMaxSize().padding(bottom = bar))
                }
                if (tts && sidePhone) {
                    // The speech's buttons are in the bar down the edge; only their settings open over the page.
                    FootSheet(!menu && state.b("r.ttsOptions")) { Column(
                        Modifier.align(Alignment.BottomCenter).risesFromFoot().fillMaxWidth().registerOverlayBounds("ttsBar").risenEdge(1.dp)
                            .background(Paper).consumeBackgroundTaps().padding(bottom = roundCornerRoom()).testTag("tts-bar"),
                    ) { PhoneSpeechOptions(state) } }
                } else if (tts && !(live && menu) && !tabletopActive) {
                    // In the place of the status row, so it hides no line of the page being read.
                    TtsBar(
                        state,
                        Modifier.align(Alignment.BottomCenter).takesFoot(footTaken, "speech").offset(y = -(tabsRoom + if (live) 0.dp else statusHeight))
                            .onSizeChanged { speechBarHeight = it.height }.standsAtFoot(speechRise),
                    )
                }
                speechRise.Leaving(under = false)
                if (gotoOverMenu) menuRise.Leaving(under = false)
                if (live && state.b("r.goto") && !state.liveNoteOpen()) {
                    GotoPageBar(state, Modifier.align(Alignment.BottomCenter).takesFoot(footTaken, "goto").imePadding().standsAtFoot(gotoRise))
                }
                if (!noteStands) gotoRise.Leaving(under = false)
                // A PDF whose type is small on a phone offers to be read as text, over the foot of its page.
                if (live && state.b("r.pdf.textOffer") && phoneReader() && !pen && !tts && !toolOpen && !state.liveNoteOpen() &&
                    selection.isEmpty() && !state.b("r.goto") && state.i("r.pdf.grid") <= 1 &&
                    // Where a page cannot be read as text the one way on is to cut its margins, while it still has them.
                    (pdfReflows || state.s("r.pdf.layout") == "page")) {
                    PdfTextOffer(Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + quickFoot), cropToo = state.s("r.pdf.layout") == "page")
                }
                val penAllowed = penSupported || (!live && pen)
                // The round pen button stands on the page whenever the page can be written on, and one
                // touch opens the pen bar. A phone has the pen in its foot line or its menu instead.
                // Beside a notebook the notebook's bar is the one pen control.
                // A book's pages laid out small to choose from are not written on: no pen button there.
                val choosingPage = live && state.i("r.pdf.grid") > 1
                // On a phone on its side the pen is a button of the bar, so no round one lies over the words.
                val penInBar = sidePhone && (penAllowed || !state.b("r.quick"))
                val showFloating = !penInBar && tabs?.penAway != true && !toolOpen && !notebookInView && !choosingPage &&
                    // On an upright phone the shortcuts are a bar of their own, and the button is only the pen's.
                    (penAllowed || (state.b("r.quick") && !(phoneMenu && !sidePhone))) &&
                    (pen || (!menu && !tts && !state.liveNoteOpen() && selection.isEmpty()))
                val sideDock = effectivePenDock == "left" || effectivePenDock == "right"
                // With a notebook on screen the one round button and its bar are the notebook's to
                // draw: the same button in the same corner, with Select and Text at the bar's head.
                if (notebookInView && !toolOpen && !tts && !state.liveNoteOpen() && selection.isEmpty()) {
                    // On an opened phone each page has a line of its own at the foot, and the bar lies over both.
                    CompositionLocalProvider(LocalPenBarMotion provides penBar) {
                        notebook?.invoke(Modifier.fillMaxSize().padding(bottom = if (phoneOpened()) 0.dp else footerHeight), "pen")
                    }
                } else penBar.Stands(sidePen || (showFloating && (phonePen || (expanded && penAllowed))))
                val phoneDock = if (tabletopActive) "bottom" else phonePenDock(state.s("r.pen.dock"), state.fabSide())
                if (sidePen) {
                    // The strip itself is in the reader's bar; here is what opens beside it.
                    Box(Modifier.fillMaxSize(), contentAlignment = if (rtl) Alignment.BottomStart else Alignment.BottomEnd) {
                        CompositionLocalProvider(LocalPenBarMotion provides penBar) {
                            PhonePenBeside(bookPhonePen(state), minOf(viewportHeight, PhoneSideSheetHeight), null, Modifier.fillMaxHeight(), alone = true)
                        }
                    }
                } else if (showFloating && phonePen) {
                    val bar = bookPhonePen(state)
                    CompositionLocalProvider(LocalPenBarMotion provides penBar) { when (phoneDock) {
                        "top", "bottom" -> PhonePenBar(bar, phoneDock, viewportHeight, Modifier.align(if (phoneDock == "top") Alignment.TopCenter else Alignment.BottomCenter))
                        else -> PhonePenUpright(bar, phoneDock, viewportHeight, Modifier.align(Alignment.Center))
                    } }
                } else if (showFloating && expanded && penAllowed && !sideDock) {
                    val bottomPad = if (effectivePenDock == "bottom") footerHeight + 12.dp else 0.dp
                    val penAlignment = when (effectivePenDock) {
                        "top" -> Alignment.TopCenter
                        "left" -> Alignment.CenterStart
                        "right" -> Alignment.CenterEnd
                        else -> Alignment.BottomCenter
                    }
                    val penOffsetMod = Modifier.align(penAlignment)
                        .then(if (effectivePenDock == "bottom") Modifier.takesFoot(footTaken, "pen") else Modifier).padding(bottom = bottomPad)
                    // A centred side bar keeps clear of the status footer on both ends.
                    val penRoom = if (effectivePenDock != "bottom") footerHeight * 2 else bottomPad
                    CompositionLocalProvider(LocalPenBarMotion provides penBar) {
                        PenBar(state, penOffsetMod, maxWidth = viewportWidth, maxHeight = viewportHeight - penRoom, dockOverride = effectivePenDock)
                    }
                } else if (showFloating && besidePages && split in listOf("other", "translate") && !threePanel && tabs == null) {
                    // The list a second book is chosen from and the page's translation are not
                    // written on: the pen button keeps to the book's own page and off their words.
                    val share = if (splitHorizontal) splitBookShare else stackedBookShare
                    val bookFirst = !splitSwap
                    val area = if (splitHorizontal) {
                        val side = viewportWidth * (1f - share)
                        Modifier.padding(start = if (bookFirst) 0.dp else side, end = if (bookFirst) side else 0.dp)
                    } else {
                        val side = viewportHeight * (1f - share)
                        Modifier.padding(top = if (bookFirst) 0.dp else side, bottom = if (bookFirst) side else 0.dp)
                    }
                    // Above the list the book's own half of the status line is the foot the button keeps off.
                    val ownRow = if (status && !toolOpen && (!sideBar || sideHalves)) PaneStatusHeight else 0.dp
                    Box(Modifier.matchParentSize().then(area)) {
                        FloatingTools(state, penAllowed = penAllowed, penSupported = penSupported,
                            bottomInset = if (!splitHorizontal && bookFirst) ownRow else footerHeight,
                            onBar = { penBarBounds = it },
                            viewportWidth = if (splitHorizontal) viewportWidth * share else viewportWidth,
                            viewportHeight = if (splitHorizontal) viewportHeight else viewportHeight * share, motion = penBar)
                    }
                } else if (showFloating && penPlace == PenButtonPlace.ROUND) {
                    FloatingTools(state, penAllowed = penAllowed, penSupported = penSupported, bottomInset = footerHeight + quickFoot,
                        viewportWidth = viewportWidth, viewportHeight = viewportHeight, onBar = { penBarBounds = it },
                        menu = menuRise.takeIf { !phoneMenu }, motion = penBar)
                }
                if (phoneQuick) PhoneQuickBar(
                    state, penSupported, quickAtSide, tallest = viewportHeight - footerHeight - 96.dp,
                    modifier = if (!quickAtSide) Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight)
                    else Modifier.align(if ((state.fabSide() == "right") != rtl) Alignment.CenterEnd else Alignment.CenterStart).padding(bottom = footerHeight),
                )
                val toastNoteId = state.s("r.scrapToast.noteId")
                val tabletNotices = tabletLayout()
                // Beside a bar down the side two things keep a line each under their own page, inside this frame.
                val noticeLine = if (sideHalves && status) PaneStatusHeight + roundCornerRoom() else footerHeight
                val noticeFoot = tabletNoticeFoot(noticeLine, with(LocalDensity.current) { footTaken.tallest.toDp() }, viewportHeight,
                    saved = state.s("exportedFileUri").isNotEmpty())
                val phoneNotices = live && phoneReader()
                // Only a phone says so; elsewhere the word is taken away, not to come up later on a folded screen.
                if (live && !phoneNotices && state.s(NOTE_KEPT).isNotEmpty()) LaunchedEffect(Unit) { dispatch("set:$NOTE_KEPT:") }
                if (phoneNotices && state.s(NOTE_KEPT).isNotEmpty() && !toolOpen && !state.b("r.menu") && toastNoteId.isEmpty() && !fullNotebook) {
                    PhoneNoteKept(state, Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + quickFoot + 8.dp))
                }
                if (toastNoteId.isNotEmpty() && !fullNotebook) {
                    val toastTitle = state.s("r.scrapToast.noteTitle").ifEmpty { stringResource(Res.string.reader_menu_notebook) }
                    val toastPage = state.i("r.scrapToast.page") + 1
                    // At the foot of a tablet's page it lies where one writes, so it goes by itself as the others do.
                    if (tabletNotices) {
                        val dismiss = LocalDispatch.current
                        LaunchedEffect(toastNoteId, state.s("r.scrapToast.itemId")) {
                            kotlinx.coroutines.delay(noticeLifetimeMs(undoOrChange = true))
                            dismiss("scrapToastDismiss")
                        }
                    }
                    if (phoneNotices) {
                        val dispatch = LocalDispatch.current
                        val choosing = state.choosesQuoteNotebook()
                        LaunchedEffect(toastNoteId, state.s("r.scrapToast.itemId"), choosing) {
                            // It stays while it is being asked where the quote belongs.
                            if (choosing) return@LaunchedEffect
                            kotlinx.coroutines.delay(noticeLifetimeMs(undoOrChange = true))
                            dispatch("scrapToastDismiss")
                        }
                        if (state.quoteJustAdded()) PhoneNotice(
                            stringResource(if (state.b("r.scrapToast.withNote")) Res.string.reader_note_kept_added else Res.string.reader_quote_added, toastTitle),
                            Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 8.dp),
                            tr("Değiştir") to { dispatch(CHOOSE_QUOTE_NOTEBOOK) }, tr("Aç") to { dispatch(OPEN_QUOTE_NOTEBOOK) },
                        ) else PhoneNotice(
                            stringResource(Res.string.reader_added_to, toastTitle, toastPage),
                            Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 8.dp),
                            tr("Geri al") to { dispatch("scrapToastUndo") }, tr("Aç") to { dispatch("scrapToastOpen") },
                        )
                    } else MirroredRow(
                        if (tabletNotices) Modifier.align(Alignment.BottomCenter).tabletNotice(noticeFoot, "quoteNotice")
                        else Modifier.align(Alignment.TopCenter)
                            .padding(top = if (returnNoteId.isNotEmpty()) 68.dp else 14.dp, start = 16.dp, end = 16.dp)
                            .widthIn(max = 560.dp)
                            .plane(1.5.dp).eInkFrame(1.5.dp)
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
                        kotlinx.coroutines.delay(noticeLifetimeMs(undoOrChange = true))
                        dismiss("removedDismiss")
                    }
                    if (phoneNotices) PhoneNotice(
                        if (state.i("r.removed.marks") == 1 && state.i("r.removed.quotes") == 0) stringResource(Res.string.reader_removed_mark) else removedText,
                        Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 8.dp),
                        tr("Geri al") to { dismiss("removedRestore") },
                    ) else RemovedRow(
                        removedText,
                        if (tabletNotices) Modifier.align(Alignment.BottomCenter).tabletNotice(noticeFoot, "removedNotice")
                        else Modifier.align(Alignment.TopCenter)
                            .padding(top = if (returnNoteId.isNotEmpty()) 68.dp else 14.dp, start = 16.dp, end = 16.dp)
                            .widthIn(max = 560.dp)
                            .plane(1.5.dp).eInkFrame(1.5.dp)
                            .consumeBackgroundTaps()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                // While a chapter's voice is being made, the page says so for a while each time the menu is
                // left; after that the menu keeps the count, and the words under the strip are free again.
                val making = state.b("r.prep.running") && phoneNotices && !state.b("r.menu")
                var makingSaid by remember(making) { mutableStateOf(false) }
                val makingTurn = state.turnKey()
                var makingTurnSeen by remember(making) { mutableStateOf(makingTurn) }
                if (making) LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(noticeLifetimeMs(undoOrChange = false))
                    makingSaid = true
                }
                // A page turned says no more of the voice being made: the notice was of the page left behind.
                if (making) LaunchedEffect(makingTurn) {
                    if (makingTurn != makingTurnSeen) makingSaid = true
                }
                if (making && !makingSaid && !toolOpen && !tts && removedText == null && toastNoteId.isEmpty() && !fullNotebook) {
                    val dispatch = LocalDispatch.current
                    PhoneNotice(
                        stringResource(Res.string.reader_voice_making, percent(state.i("r.prep.percent"))),
                        Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 8.dp),
                        stringResource(Res.string.reader_scan_stop) to { dispatch("ttsPrepare") },
                    )
                }
                PackNotices(state, phoneNotices, free = !state.b("r.menu") && !toolOpen && !tts && !making && removedText == null &&
                    toastNoteId.isEmpty() && state.s(NOTE_KEPT).isEmpty() && !fullNotebook,
                    Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 8.dp))
                if (state.b("r.pen.textDraft.open")) {
                    // A phone has no room for a window over its keyboard: there the box is a sheet at the foot.
                    if (phoneMenu) PhoneTextBoxSheet(state) else InkTextBoxDialog(state, Modifier.align(Alignment.Center))
                }
                if (state.b("r.exitConfirm")) {
                    // On a phone on its side the frame around the page asks, across the bar as well.
                    if (!phoneMenu) Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .consumeBackgroundTaps()
                            .registerOverlayBounds("exitConfirm"),
                        contentAlignment = Alignment.Center,
                    ) {
                        ReaderQuestionCard(
                            stringResource(Res.string.reader_exit_confirm_title), stringResource(Res.string.reader_exit_confirm_body),
                        ) {
                            T(stringResource(Res.string.reader_exit_confirm_cancel), "exitDocumentCancel")
                            T(stringResource(Res.string.reader_exit_confirm_leave), "exitDocumentConfirm", primary = true)
                        }
                    }
                }
            }
            if (!gotoOverMenu) menuRise.Leaving(under = false)
            // Under the menu's bar while that is open: in the bar beside the title it was cut to a word.
            MessageTimeout(state.s("msg"), held = state.b("r.pdf.cropSelect") || state.b("r.pdf.regionSelect") || state.b("r.pdf.select"))
            FootSheet(asksToLeave && !sidePhone) { PhoneLeaveSheet() }
            FootSheet(phoneMenu && notebook != null && state.choosesQuoteNotebook()) { notebook?.invoke(Modifier.fillMaxSize(), QUOTE_NOTEBOOKS) }
            // On a phone the crop's own sheet stands in for the hint and lies over the page's foot.
            val cropSheet = state.b("r.pdf.cropSelect") && phoneReader()
            FootSheet(cropSheet) { PhoneCropSheet(state, Modifier.align(Alignment.BottomCenter).risesFromFoot()) }
            val penFoot = if (phonePen && !sidePhone && !menuUp && phonePenDock(state.s("r.pen.dock"), state.fabSide()) == "bottom") phonePenRoom() + roundCornerRoom() else 0.dp
            val message = (if (cropSheet) "" else tr(state.s("msg"))).ifEmpty {
                if (showFillHint && !menuUp && !phonePen && state.penPanel() == null) stringResource(Res.string.reader_pen_fill_hint) else ""
            }
            if (message.isNotEmpty()) {
                val toast = !menuUp && state.s("r.scrapToast.noteId").isNotEmpty()
                // A tablet's notices stand at the foot: the message keeps the top, and only under a pen bar there goes lower.
                val tablet = tabletLayout()
                val noticed = toast || (tablet && !menuUp && removedSummary(state) != null)
                val underPenBar = !menuUp && filling && effectivePenDock == "top"
                val atBottom = underPenBar && !noticed
                val position = if (atBottom) {
                    Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight + 12.dp)
                } else {
                    Modifier.align(Alignment.TopCenter).then(underTopBar).padding(top = if (if (tablet) underPenBar else toast) 124.dp else 12.dp)
                }
                // On a phone what has just happened is said over the foot of the page, as the offers to take it back are.
                val hint = state.b("r.pdf.cropSelect") || state.b("r.pdf.regionSelect") || state.b("r.pdf.select")
                if (live && phoneReader() && !hint) PhoneNotice(message, (if (menuUp) Modifier.align(Alignment.TopCenter).then(underTopBar).padding(top = 12.dp)
                    else Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(footerHeight + quickFoot, penFoot) + if (toast) 72.dp else 8.dp)).testTag("reader-message"))
                else Box(position.padding(horizontal = 16.dp)
                    .widthIn(max = 560.dp)
                    .heightIn(min = 48.dp)
                    .plane(1.5.dp).eInkFrame(1.5.dp).padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("reader-message"),
                    contentAlignment = Alignment.Center) {
                    Text(message, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            // A quote on its way to the notebook crosses the book's page and the notebook's alike.
            QuoteFlightLayer()
        }
    }
    }
}

/**
 * Puts the reader's menu, and the one over a selection or a highlight, away once the screen is turned:
 * both were laid out for the page as it stood, and covered other words on the new one.
 */
@Composable
private fun CloseMenusOnTurn(state: UiState) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val size = LocalWindowInfo.current.containerSize
    val wide = size.width > size.height
    // Saved, as the turn starts the screen anew on Android.
    var shown by rememberSaveable { mutableStateOf(wide) }
    LaunchedEffect(wide) {
        if (shown == wide) return@LaunchedEffect
        shown = wide
        if (state.s("r.tool.mode") in setOf("selection", "annotation")) dispatch("dismissTool")
        if (state.b("r.menu")) dispatch("set:r.menu:false")
    }
}

/**
 * A page turned takes the notices that spoke of the page left behind with it: what was just added,
 * taken back or kept, and the word of a language pack that has come. A word that only says how a
 * long job goes is dealt with where it is drawn.
 */
@Composable
private fun DismissNoticesOnTurn(state: UiState) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val turn = state.turnKey()
    var seen by remember { mutableStateOf(turn) }
    LaunchedEffect(turn) {
        if (seen == turn) return@LaunchedEffect
        seen = turn
        if (state.s("r.scrapToast.noteId").isNotEmpty()) dispatch("scrapToastDismiss")
        if (state.value("r.removed") != null) dispatch("removedDismiss")
        if (state.s(NOTE_KEPT).isNotEmpty()) dispatch("set:$NOTE_KEPT:")
        if (state.s("r.translate.arrived").isNotEmpty()) dispatch("set:r.translate.arrived:")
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
    barWidth: Dp = SideBarWidth,
    /** What lies over the page and the bar alike, while something does. */
    over: (@Composable () -> Unit)? = null,
    page: @Composable (Modifier) -> Unit,
) {
    // The page goes from one frame to the other as it is when the window is turned: the book's
    // view and the chapter laid out in it are kept, not made again on an empty sheet.
    val latest by rememberUpdatedState(page)
    val kept = remember { movableContentOf { frame: Modifier -> latest(frame) } }
    if (!sideBar) {
        kept(Modifier)
        return
    }
    // The bar is a system-like bar: it stays on the physical right edge even when the book reads
    // right to left, so the page and its status line make room on that side by direction.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.fillMaxSize().testTag("reader-side-layout")) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = if (rtl) barWidth else 0.dp, end = if (rtl) 0.dp else barWidth),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().testTag("reader-page-region")) {
                kept(Modifier.fillMaxSize())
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
                .width(barWidth)
                .align(if (rtl) Alignment.CenterStart else Alignment.CenterEnd)
                .testTag("reader-side-bar"),
        ) { bar() }
        over?.invoke()
    }
}

/**
 * The bar beside a notebook that fills a wide, low window: the top bar's actions, stacked. A book's
 * own page has [PhoneSideBar] in its place.
 * A rule on its left keeps it apart from the page.
 */
@Composable
private fun ReaderSideBar(state: UiState) {
    val rule = ruleColour()
    Column(
        Modifier
            .fillMaxHeight()
            .width(SideBarWidth)
            .registerOverlayBounds("readerSideBar")
            .background(Paper)
            .consumeBackgroundTaps()
            .drawBehind {
                val line = 1.5.dp.toPx()
                drawRect(rule, Offset(0f, 0f), Size(line, size.height))
            }
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ReaderTopAction("back", "Kitaplık", "lib")
        ReaderBookActions(state, labelled = true, tight = true)
    }
}

/** A question in the middle of a wide screen: what is asked, what it means, and the [answers] at its end. */
@Composable
internal fun ReaderQuestionCard(title: String, body: String, modifier: Modifier = Modifier, answers: @Composable RowScope.() -> Unit) {
    Column(
        modifier.widthIn(max = 420.dp).fillMaxWidth(0.86f).raisedBox(1.5.dp, CardShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(body, color = InkSecondary, fontSize = 14.sp)
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), content = answers)
    }
}

@Composable
private fun InkTextBoxDialog(state: UiState, modifier: Modifier = Modifier) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val draftText = state.s("r.pen.textDraft.text")
    val draftSize = state.i("r.pen.textDraft.size", 16)
    // On a colour tablet the window is raised by a shadow, its field is white in a thin grey frame,
    // and the chosen size lies on pale cloth over a line. An e-ink tablet frames it square in ink as
    // the app draws a button that stands alone, and parts the sizes as cells.
    val raised = penPanelsRaised()
    val cells = penPanelsCells()
    Box(
        modifier
            .fillMaxSize()
            // A grey veil over an e-ink page is a full redraw and ghosts: the window's own frame sets it apart there.
            .then(if (LocalEInk.current) Modifier else Modifier.background(Color.Black.copy(alpha = 0.25f)))
            .consumeBackgroundTaps()
            .registerOverlayBounds("inkTextBox")
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.88f)
                .then(
                    when {
                        raised -> Modifier.raisedBox(1.5.dp, CardShape)
                        cells -> Modifier.eInkAlone()
                        else -> Modifier.background(Paper, CardShape).border(1.5.dp, Ink, CardShape)
                    }
                )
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
                onChange = { dispatch("inkTextDraft:$it") },
                label = stringResource(Res.string.reader_pen_textbox_hint),
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                singleLine = false,
                ground = if (raised) Modifier.background(Paper).border(1.dp, SliderLine) else null,
            )
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(Res.string.reader_pen_textbox_size), color = InkSecondary, fontSize = 13.sp)
                MirroredRow(
                    Modifier.then(if (cells) Modifier.eInkCells() else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 6.dp),
                ) {
                    listOf(12, 16, 22, 28).forEach { sz ->
                        Box(
                            Modifier
                                .then(
                                    when {
                                        cells -> Modifier.eInkCell(chosen = draftSize == sz)
                                        raised && draftSize == sz -> Modifier.clip(ControlShape).chosenCloth(Accent)
                                        else -> Modifier
                                            .border(if (draftSize == sz) 1.5.dp else 1.dp, if (draftSize == sz) Ink else HairlineStrong, ControlShape)
                                            .background(if (draftSize == sz) PaperTint else Paper, ControlShape)
                                    }
                                )
                                .clickable(role = Role.Button) { dispatch("inkTextSize:$sz") }
                                .heightIn(min = if (cells) eInkTouchSize(0.dp) else touchSize(0.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${sz}pt", color = Ink, fontSize = 13.sp, fontWeight = if (draftSize == sz) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                T(stringResource(Res.string.reader_exit_confirm_cancel), "inkTextClose")
                T(
                    tr("Kaydet"),
                    state.pageTextSave(),
                    primary = true,
                    disabled = draftText.isBlank(),
                )
            }
        }
    }
}

/**
 * The bar over the page while the menu is open: the way back to the shelf, the book's name, and the
 * two things done with one touch, listening and the book's notebook.
 */
@Composable
private fun ReaderTopBar(state: UiState, title: String, detail: String, modifier: Modifier = Modifier) {
    val open = openBookTabs(state)
    Column(
        modifier
            .fillMaxWidth()
            .registerOverlayBounds("readerTopBar")
            .background(Paper)
            .consumeBackgroundTaps()
            .bottomRule(1.5.dp)
            .testTag("reader-top-bar"),
    ) {
        ReaderTitleRow(state, title, detail, open)
    }
}

/**
 * The open books the bar shows as tabs: none while only one is open, and none while two stand side
 * by side, where a tab could mean either place.
 */
internal fun openBookTabs(state: UiState): List<DemoBook> =
    if (state.besideReader()) emptyList()
    else state.readerTabs().mapNotNull { id -> state.books.firstOrNull { it.id == id } }.takeIf { it.size > 1 }.orEmpty()

@Composable
private fun ReaderTitleRow(state: UiState, title: String, detail: String, open: List<DemoBook>) {
    val eInk = LocalEInk.current
    MirroredRow(
        // On e-ink the bar is cells from its head to the line at its foot, which they leave in sight.
        Modifier
            .fillMaxWidth()
            .then(if (eInk) Modifier.height(MenuTopBarHeight).padding(bottom = EInkFrameLine)
            else Modifier.heightIn(min = MenuTopBarHeight).padding(horizontal = 8.dp, vertical = TopBarPadding)),
        horizontalArrangement = Arrangement.spacedBy(if (eInk) 0.dp else 4.dp),
    ) {
        ReaderTopAction("back", "Kitaplık", "lib")
        if (open.isNotEmpty()) ReaderTabs(open, state.i("r.book"), detail, if (eInk) Modifier.weight(1f).fillMaxHeight().eInkCell() else Modifier.weight(1f))
        else Text(
            title,
            if (eInk) Modifier.weight(1f).fillMaxHeight().eInkCell().wrapContentHeight().padding(horizontal = 14.dp) else Modifier.weight(1f).padding(horizontal = 4.dp),
            color = Ink,
            fontFamily = io.github.zaryob.fumiha.core.ui.TitleFont,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            lineHeight = 21.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Two titles need the room on a phone; the icons keep their place and their size without words.
        // A tablet also puts the bookmark here, so it is not looked for inside the menu; a phone's
        // own bar keeps its buttons where they are.
        ReaderBookActions(
            state,
            labelled = open.isEmpty() || !LocalWindowLayout.current.isPhoneWidth,
            bookmark = !LocalWindowLayout.current.isPhoneWidth,
        )
    }
}

/**
 * The actions a bar carries beside the book's name, in the order they stand: reading aloud, the
 * book's notebook, and, where [bookmark] is set, the bookmark and search that the top bar offers
 * so they need not be looked for inside the menu. Reading aloud and search belong to the book and
 * are left out where the menu belongs to the page beside it.
 */
internal fun readerBookActions(state: UiState, bookmark: Boolean): List<String> = buildList {
    if ((state.b("r.ttsSupported") || state.b("r.tts")) && !state.menuOnSide()) add("tts")
    if (state.catalog != null) add("notebookOpen")
    if (bookmark && state.catalog != null) add("bm")
    if (bookmark && state.catalog != null && state.b("r.searchSupported") && !state.menuOnSide()) add("find")
}

/** The bookmark's sign: solid once the page has one, so the bar says which way the button goes. */
internal fun readerBookmarkIcon(marked: Boolean): String =
    if (marked) "bookmarkFilled" else "bookmark"

/** Listening, the book's notebook, its bookmark and search: each done with one touch, from the bar. */
@Composable
private fun ReaderBookActions(state: UiState, labelled: Boolean, tight: Boolean = false, bookmark: Boolean = false) {
    val actions = readerBookActions(state, bookmark)
    // Reading aloud is the book's; on the page beside it there is nothing it could read.
    if ("tts" in actions) {
        val reading = state.b("r.tts")
        ReaderLabelledAction(
            icon = if (reading) "stop" else "speak",
            label = stringResource(if (reading) Res.string.tools_speech_finish else Res.string.tools_listen),
            action = "tts", tag = "reader-listen", labelled = labelled, tight = tight,
        )
    }
    if ("notebookOpen" in actions) {
        ReaderLabelledAction("notes", stringResource(Res.string.reader_menu_notebook), "notebookOpen", "reader-notebook", labelled, tight)
    }
    if ("bm" in actions) {
        val marked = state.bookmarksHere.isNotEmpty()
        ReaderLabelledAction(
            icon = readerBookmarkIcon(marked),
            label = tr("Yer imi"),
            action = "bm", tag = "reader-bookmark", labelled = labelled, tight = tight,
            chosen = marked,
            said = stringResource(if (marked) Res.string.reader_bookmark_remove else Res.string.reader_bookmark_add),
        )
    }
    if ("find" in actions) {
        val active = state.b("r.menu") && state.s("r.panel") == "toc" && state.s("r.toc") == "find"
        ReaderLabelledAction(
            icon = "search",
            label = tr("Ara"),
            action = "find", tag = "reader-find", labelled = labelled, tight = tight,
            chosen = active,
            said = tr("Kitapta ara"),
        )
    }
}

@Composable
private fun ReaderLabelledAction(
    icon: String, label: String, action: String, tag: String, labelled: Boolean,
    /** Down the side bar: seven of them share the height of a phone on its side. */
    tight: Boolean = false,
    /** The page already has what this button sets: the sign stands filled and the cell marked. */
    chosen: Boolean = false,
    /** What a reader hears when the word under the sign does not say the button's state. */
    said: String = label,
) {
    val cell = LocalEInk.current && !tight
    Column(
        Modifier
            .heightIn(min = if (tight) 46.dp else 48.dp)
            .then(if (tight) Modifier.fillMaxWidth() else Modifier.widthIn(min = 52.dp))
            .testTag(tag)
            // The word under the icon names the button; without it the name is kept for reading out.
            .semantics {
                if (chosen) selected = true
                if (!labelled || said != label) contentDescription = said
            }
            .then(if (cell) Modifier.fillMaxHeight().widthIn(min = 64.dp).eInkCell(chosen) else Modifier)
            .action(action, role = Role.Button)
            .padding(horizontal = if (tight) 1.dp else if (cell) 10.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(if (tight) 20.dp else 22.dp), Ink)
        if (labelled) Text(label, color = Ink, fontSize = stripTextSize(if (tight) 10 else 11), lineHeight = stripTextSize(if (tight) 12 else 13),
            fontWeight = buttonWeight(FontWeight.Medium), maxLines = 1, softWrap = false)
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
            .then(if (LocalEInk.current) Modifier.width(56.dp).fillMaxHeight().eInkCell() else Modifier.size(48.dp))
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
internal fun readingTimeText(minutes: Int, guess: Boolean = false, plain: Boolean = false): String {
    // A guess is rounded as a person would say it: "about 4 h 30 min", not "4 h 37 min".
    val shown = if (!guess) minutes else if (minutes < 10) minutes else if (minutes < 60) (minutes + 2) / 5 * 5 else (minutes + 15) / 30 * 30
    val time = if (shown < 60) stringResource(Res.string.reader_time_minutes, shown.coerceAtLeast(1))
    else if (shown % 60 == 0) stringResource(Res.string.reader_time_whole_hours, shown / 60)
    else stringResource(Res.string.reader_time_hours, shown / 60, shown % 60)
    // A list of books says the time bare, as the library does for the same book.
    return if (guess && !plain) stringResource(Res.string.reader_time_about, time) else time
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

/** The name of the book open in [reader], for its tab. */
private fun bookName(reader: ReaderCompanion): String = reader.state.books.firstOrNull { it.id == reader.state.i("r.book") }?.t.orEmpty()

/** The page shown, or the two of them, as the status line and a phone's bar name them. */
internal fun readingPlace(state: UiState): String {
    val page = state.i("r.page")
    val last = if (state.pdfSpread()) minOf(page + 1, state.document.pages) else page
    // Two pages of this book side by side are both named, the book's own first.
    val beside = state.i("r.compare.page").takeIf { state.sideAcross() && state.sideHasPages() && state.catalog != null }
    return when {
        beside != null && beside != page -> "${minOf(page, beside)}–${maxOf(page, beside)}"
        page == last -> "${state.screenPage}"
        else -> "$page–$last"
    }
}

@Composable
private fun ReadingStatus(
    state: UiState,
    modifier: Modifier,
    thin: Boolean = false,
    /** The book's name, where this row is only the book's half of the line; null for the whole line. */
    half: String? = null,
    marked: Boolean = false,
    corner: Dp = 0.dp,
    /** Where the reader's own pen bar is drawn, for the half it may lie over (see [PaneStatus]). */
    clearOf: androidx.compose.ui.geometry.Rect? = null,
    /** What stands in the middle of a phone's line in the place of the chapter; null for the chapter. */
    middle: String? = null,
    /** The pen stands at the far end of a phone's line, see [PhoneFootPen]. */
    penButton: Boolean = false,
) {
    val page = state.i("r.page")
    val count = state.document.pages
    val total = state.screenPages
    val displayed = readingPlace(state)
    if (half != null) {
        PaneStatus(state, modifier.action("zact:menu"), marked = marked, corner = corner, clearOf = clearOf) {
            // Beside a notebook the book's half says where its menu is, as the notebook's says its own.
            if (tabletLayout() && state.s("r.split").let { it == "text" || it == "ink" }) MirroredRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MenuMarkGap)) {
                MenuMark(signColour(io.github.zaryob.fumiha.core.ui.LocalCloth.current, state.pagePaper(), state.pageInkColor()), Modifier.testTag("reader-menu-mark"))
                PaneStatusText(state, half, fill = true)
            } else PaneStatusText(state, half, fill = true)
            PaneStatusText(state, "$displayed / $total", fill = false, tag = "reader-page-indicator")
        }
        return
    }
    val chapters = state.document.chapters
    // The whole line on a phone names the menu at its near end, and keeps the clock for those who ask for it.
    val phoneLine = !thin && phoneReader()
    // Where the reader is inside the chapter, as the device's own reader shows it.
    // With the clock on a phone's line, the clock, the time left and the page stand together at its far end.
    val clockLine = phoneLine && state.b("r.statusClock") && !state.b("r.menuHint")
    // The line is short: it gives the time left and leaves out that it is a guess, which the menu's own pages say.
    val guess = state.b("r.paceGuess") && !phoneLine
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
            // A phone's line is short: it says whose time this is and the time, and no count beside it.
            phoneLine -> stringResource(Res.string.reader_status_chapter_time, left)
            else -> {
                // A wide line names the chapter it is in, so that the name is seen without the menu;
                // a name longer than the room the line has is cut short, the count and the time stay.
                val name = chapterHeading(chapters, page)?.title.orEmpty().trim()
                val short = if (name.length > CHAPTER_NAME_ROOM) name.take(CHAPTER_NAME_ROOM - 1).trimEnd() + "…" else name
                if (short.isEmpty()) {
                    stringResource(Res.string.reader_status_chapter_left, screens.first, screens.second, left)
                } else {
                    stringResource(Res.string.reader_status_chapter_named_left, short, screens.first, screens.second, left)
                }
            }
        }
    }
    val statusBg = state.pagePaper()
    val statusInk = state.pageInkColor()
    // Back after a long break, the line says once that reading stopped here.
    val here = if (middle == null) state.wereHere() else null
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
            if (here != null) WereHereLine(here, statusInk, 11.sp, stacked = false, Modifier.weight(1f))
            else Text(chapterProgress, Modifier.weight(1f), color = statusInk, fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "$displayed / $total",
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
    val accent = io.github.zaryob.fumiha.core.ui.Accent
    val leftHand = io.github.zaryob.fumiha.core.ui.LocalLeftHand.current
    // Until the menu has been opened once the line's room is the hint's.
    val penHere = penButton && phoneLine && !state.b("r.menuHint")
    MirroredRow(
        modifier
            .fillMaxWidth()
            .height(STATUS_ROW_HEIGHT + corner)
            .background(statusBg)
            .action("zact:menu")
            .then(if (phoneLine && !clockLine && state.returnOfferPage == null) Modifier.drawBehind {
                // A short bar in the book's colour at the very foot: here the menu comes up from.
                drawRect(accent, Offset(if (leftHand) size.width - 30.dp.toPx() else 0f, size.height - 4.dp.toPx()), Size(30.dp.toPx(), 4.dp.toPx()))
            } else Modifier)
            .padding(start = if (phoneLine) 14.dp else 22.dp, end = if (penHere) 0.dp else if (phoneLine) 18.dp else 22.dp, bottom = corner),
        horizontalArrangement = Arrangement.spacedBy(if (clockLine) 10.dp else 12.dp),
    ) {
        // On a phone the middle takes what the two ends leave, on two lines: cut short, it lost the time left.
        val phone = phoneLine || !LocalWindowLayout.current.isWideWidth
        val end = if (phone) Modifier else Modifier.weight(1f)
        // Until the menu has been opened once, the line says where it is, in the place of the chapter.
        val hint = state.b("r.menuHint")
        if (tabletLayout()) MirroredRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MenuMarkGap)) {
            MenuMark(signColour(io.github.zaryob.fumiha.core.ui.LocalCloth.current, statusBg, statusInk), Modifier.testTag("reader-menu-mark"))
            Text(deviceStatusText(), Modifier.weight(1f), color = statusInk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else if (!phoneLine) Text(deviceStatusText(), end, color = statusInk, fontSize = 13.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        else {
            // Once the hint has gone, a small mark stays where the menu opens.
            // The two ends share the line's room alike, so what is said between them stands in its middle.
            // With the pen at the far end they take only their own width, and the middle what is left.
            if (!hint) Row((if (clockLine || penHere) Modifier else Modifier.weight(1f)).testTag("reader-menu-mark"), horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(18.dp, 14.dp)) {
                    for (y in listOf(2f, 7f, 12f)) drawLine(statusInk, Offset(1.dp.toPx(), y.dp.toPx()), Offset(17.dp.toPx(), y.dp.toPx()), 1.7.dp.toPx(),
                        androidx.compose.ui.graphics.StrokeCap.Round)
                }
                Text(tr("Menü"), color = statusInk, fontSize = stripTextSize(14), lineHeight = stripTextSize(18), fontWeight = FontWeight.Bold,
                    fontFamily = io.github.zaryob.fumiha.core.ui.UiFont, maxLines = 1, softWrap = false)
            }
            if (state.b("r.statusClock") && !(clockLine && (penHere || state.returnOfferPage == null))) Text(deviceStatusText(), color = statusInk, fontSize = 13.sp, maxLines = 1, softWrap = false)
        }
        // After a jump the middle is the way back to the page left, until three pages are turned or
        // the offer has stood long enough; the way back itself stays in the menu.
        val back = state.returnOfferPage.takeIf { phoneLine && !hint }
        val offerDispatch = LocalDispatch.current
        LaunchedEffect(back) {
            if (back == null) return@LaunchedEffect
            delay(RETURN_PILL_MS)
            offerDispatch("set:r.returnOffer:0")
        }
        if (back != null) {
            val label = if (back > 0) stringResource(Res.string.reader_trail_back_page, back) else stringResource(Res.string.reader_trail_back)
            Row(
                (if (penHere) Modifier.weight(1f) else Modifier).fillMaxHeight().testTag("reader-status-return").semantics { contentDescription = label }
                    .action("backpos", role = Role.Button),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val short = if (back > 0) stringResource(Res.string.reader_trail_back_short, back, turkishTowards(back)) else label
                Text("‹ $short", color = statusInk, fontSize = stripTextSize(15), fontWeight = FontWeight.Bold, maxLines = 1,
                    fontFamily = io.github.zaryob.fumiha.core.ui.UiFont, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    overflow = TextOverflow.Ellipsis)
            }
        } else if (here != null) {
            if (clockLine && !penHere) Text(deviceStatusText(), Modifier.weight(1f), color = statusInk, fontSize = 13.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.End)
            WereHereLine(here, statusInk, if (phoneLine) stripTextSize(13) else 13.sp, stacked = phone,
                if (phoneLine && !penHere) Modifier.widthIn(max = if (clockLine) 150.dp else 170.dp) else Modifier.weight(1f))
        } else if (clockLine) {
            Text(deviceStatusText(), Modifier.weight(1f), color = statusInk, fontSize = 13.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.End)
            // Beside the pen there is room for the clock or the chapter; the clock was asked for.
            if (!penHere) Text(middle ?: chapterProgress, Modifier.widthIn(max = 150.dp).testTag("reader-status-middle"), color = statusInk, fontSize = stripTextSize(13),
                lineHeight = stripTextSize(16), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
        } else Text(if (hint) stringResource(Res.string.tools_reader_menu_hint) else middle ?: chapterProgress,
            (if (phoneLine && !hint && !penHere) Modifier.widthIn(max = 170.dp) else Modifier.weight(1f)).testTag("reader-status-middle"),
            // A phone's two lines stand in the row's height in large type too.
            color = statusInk, fontSize = if (phoneLine) stripTextSize(13) else 13.sp, lineHeight = if (phoneLine) stripTextSize(16) else 16.sp,
            maxLines = if (phone) 2 else 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        // Between the menu and the pen the words need the page number's room too; it is back with the next page.
        // The page's number is the way to a page by its number: a touch opens the bar to type one in,
        // and the rest of the line still opens the menu.
        if (!(penHere && back == null && here != null)) Text(
            "$displayed / $total",
            (if (phoneLine && !hint && !penHere && !(clockLine && state.returnOfferPage == null)) Modifier.weight(1f) else end)
                .testTag("reader-page-indicator")
                .action("gotoOpen", role = Role.Button),
            color = statusInk,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            textAlign = TextAlign.End,
        )
        if (penHere) PhoneFootPen(statusInk)
    }
}

@Composable
private fun GotoPageBar(state: UiState, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    val count = state.shownPages.coerceAtLeast(1)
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
            dispatch(typedPageAction(target, flowing = epub))
        }
    }
    Column(
        modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .background(Paper)
            // Narrower than a tablet's page, it has a grey rule there and casts no shadow across it.
            .then(if (tabletLayout()) Modifier.topRule(1.5.dp) else Modifier.risenEdge(1.5.dp))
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
                    // A number the book does not have is still framed, on a tablet's grey field too.
                    .then(if (tabletLayout() && !invalid) Modifier.plane() else Modifier.background(Paper).border(if (invalid) 2.dp else 1.5.dp, Ink))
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
                T(stringResource(Res.string.reader_goto_go), "submit", primary = true, horizontalPadding = 14.dp, fontSize = 15)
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
    if (live && phoneReader()) {
        PhoneReaderError(state.s("r.filename"), if (state.b("r.errPlain")) "" else state.s("msg"), state.i("r.book"), modifier)
        return
    }
    Column(modifier.fillMaxSize().background(Paper).testTag("reader-error")) {
        ReaderHeading(if (live) state.s("r.filename") else "bozuk-dosya.epub")
        Column(Modifier.fillMaxSize().padding(40.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // What went wrong already says that the book did not open; the same words stood over it once more.
            val reason = state.s("msg")
            Text(reason.ifEmpty { tr("Bu dosya açılamadı.") }, fontSize = if (reason.length > 60) 18.sp else 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (reason.isEmpty()) Text(stringResource(Res.string.reader_broken_message), fontSize = 17.sp, textAlign = TextAlign.Center)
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
        // On a phone the bar lies over the page under a soft edge, with its one main button filled.
        val phoneBar = phoneLayout() && !large
        val rule = speechRule(ink, night)
        // The sentence itself is underlined on the page, so it is not repeated here.
        Column(
            modifier.fillMaxWidth().registerOverlayBounds("ttsBar")
                .then(if (phoneBar) Modifier.risenEdge(1.dp).intoEdges(ground) else Modifier).background(ground).consumeBackgroundTaps()
                .then(if (phoneBar) Modifier else Modifier.drawBehind { drawRect(rule, size = Size(size.width, 1.5.dp.toPx())) }).testTag("tts-bar")
                .padding(bottom = corner),
        ) {
            if (options) { if (phoneBar) PhoneSpeechOptions(state) else SpeechOptions(state) }
            // The filled button is taller than a sign: a phone's row has room for it and its name under it.
            MirroredRow(Modifier.fillMaxWidth().padding(horizontal = corner / 2).height(if (phoneBar && rowHeight < 72.dp) 72.dp else rowHeight)) {
                val cell = Modifier.weight(1f)
                SpeechButton("stop", stringResource(Res.string.tools_speech_finish), "tts", cell, ink = ink, large = large)
                SpeechButton("prevch", stringResource(Res.string.tools_speech_previous), "ttsSkip:-1", cell, short = stringResource(if (phoneBar) Res.string.reader_speech_back else Res.string.tools_speech_back), ink = ink, large = large)
                SpeechButton(if (paused) "play" else "pause",
                    stringResource(if (paused) Res.string.tools_speech_resume else if (state.b("r.ttsWaiting")) Res.string.tools_speech_making else Res.string.tools_speech_pause),
                    "ttsPause", cell.testTag("tts-play-pause"), main = true, ink = ink, large = large, filled = phoneBar, ground = ground)
                SpeechButton("nextch", stringResource(Res.string.tools_speech_next), "ttsSkip:1", cell, short = stringResource(if (phoneBar) Res.string.reader_speech_ahead else Res.string.tools_speech_ahead), ink = ink, large = large)
                // One sentence alone on the screen, or back to the page with it underlined.
                val single = state.b("r.ttsSingle")
                SpeechButton(if (single) "page" else "aa",
                    stringResource(if (single) Res.string.tools_speech_page else Res.string.tools_speech_single),
                    "tog:r.ttsSingle", cell, ink = ink, large = large,
                    short = stringResource(if (single) Res.string.tools_speech_page else Res.string.tools_speech_single_short))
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

internal fun speedText(speed: Double) = "${formatOneDecimal(speed)}×"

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
    /** A phone's main button: its sign stands on a filled square, in the colour of the [ground]. */
    filled: Boolean = false,
    ground: Color = Paper,
) {
    val shown = if (LocalWindowLayout.current.isPhoneWidth) short else label
    val tablet = tabletLayout()
    val accent = io.github.zaryob.fumiha.core.ui.Accent
    Column(
        modifier.fillMaxHeight()
            .semantics { selected = active; contentDescription = if (sign.isEmpty()) label else "$label, $sign" }
            .action(action)
            .then(if (active && tablet) Modifier.clothButton(accent) else if (active) Modifier.drawBehind {
                drawRect(ink, Offset(size.width * .12f, 0f), Size(size.width * .76f, 4.dp.toPx()))
            } else Modifier)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Box(if (filled) Modifier.size(width = 52.dp, height = 40.dp).background(ink) else Modifier.height(if (large) 40.dp else 28.dp), contentAlignment = Alignment.Center) {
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
                // The look's two letters are set in the menu's heavy type on a phone, as in the reader's menu.
                if (shown == "aa" && phoneLayout()) Text("Aa", color = ink, fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = io.github.zaryob.fumiha.core.ui.UiFont, maxLines = 1)
                else if (shown == "aa" && tablet) LookLetters(ink, 24.dp)
                else if (shown != null) Icon(shown, Modifier.size(if (large) 34.dp else if (main) 28.dp else 24.dp), if (filled) ground else ink)
                else Text(sign, color = ink, fontSize = if (large) 19.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        // A name longer than its sixth of a narrow phone is set smaller; broken in two it read "Sentenc / e".
        io.github.zaryob.fumiha.core.ui.WholeWords(
            shown, Modifier.fillMaxWidth(), fontSize = if (large) 14 else 13, color = ink,
            fontWeight = if (main || active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, leading = if (large) 3 else 2,
        )
    }
}

/** How the book is read: how fast, for how long and in whose voice. */
@Composable
private fun SpeechOptions(state: UiState) {
    val speed = state.n("r.speed", 1.0)
    val phone = LocalWindowLayout.current.isPhoneWidth
    val minutes = state.i("r.sleep")
    Column(
        Modifier.fillMaxWidth().bottomRule(1.dp).padding(horizontal = 22.dp, vertical = 12.dp).testTag("tts-options"),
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

/** How the book is read, on a phone: a page of the bar under its own name, with the speed as steps, when to stop, and whose voice. */
@Composable
internal fun PhoneSpeechOptions(state: UiState) {
    val speed = state.n("r.speed", 1.0)
    val minutes = state.i("r.sleep")
    val face = io.github.zaryob.fumiha.core.ui.UiFont
    val rule = io.github.zaryob.fumiha.core.ui.Hairline
    val shut = tr("Kapat")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("tts-options")) {
        MirroredRow(Modifier.fillMaxWidth().height(52.dp)) {
            Text(stringResource(Res.string.reader_speech_title), Modifier.weight(1f), color = Ink, fontSize = 20.sp, lineHeight = 25.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = face, maxLines = 1)
            Box(Modifier.size(48.dp).semantics { contentDescription = shut }.eInkAlone().action("tog:r.ttsOptions", role = Role.Button), contentAlignment = if (LocalEInk.current) Alignment.Center else Alignment.CenterEnd) {
                Icon("close", Modifier.size(20.dp), Ink)
            }
        }
        MirroredRow(Modifier.fillMaxWidth().height(52.dp).bottomRule(1.dp, rule), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Okuma hızı"), Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = face)
            val slower = stringResource(Res.string.tools_speech_slower)
            val faster = stringResource(Res.string.tools_speech_faster)
            Box(Modifier.size(48.dp).alpha(if (speed <= .5) disabledAlpha(.35f) else 1f).semantics { contentDescription = slower }
                .eInkAlone(disabled = !(speed > .5)).action("ttsSpeed:${speed - .1}", enabled = speed > .5, role = Role.Button), contentAlignment = Alignment.Center) { Icon("minus", Modifier.size(20.dp), Ink) }
            Text(speedText(speed).replace('.', currentDecimalSeparator()), Modifier.widthIn(min = 52.dp), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                fontFamily = face, textAlign = TextAlign.Center, maxLines = 1)
            Box(Modifier.size(48.dp).alpha(if (speed >= 3.0) disabledAlpha(.35f) else 1f).semantics { contentDescription = faster }
                .eInkAlone(disabled = !(speed < 3.0)).action("ttsSpeed:${speed + .1}", enabled = speed < 3.0, role = Role.Button), contentAlignment = Alignment.Center) { Icon("plus", Modifier.size(20.dp), Ink) }
        }
        Text(stringResource(Res.string.reader_speech_stop_when), Modifier.padding(top = 12.dp, bottom = 8.dp), color = Ink, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = face)
        // Where the chapter ends, when the book has chapters to end.
        val choices = listOf(0, 15, 30, 60) + if (state.document.chapters.isNotEmpty()) listOf(-1) else emptyList()
        Segment(choices.map {
            val label = when (it) {
                0 -> tr("Kapalı")
                -1 -> stringResource(Res.string.reader_speech_chapter_short)
                else -> stringResource(Res.string.tools_sleep_minutes, it)
            }
            Choice(label, "ttsSleep:$it", it == minutes)
        }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(rule))
        // The device voice is stored as a marker; naming it here keeps it in the app's current language.
        val stored = state.s("r.voice.name")
        val voice = when {
            stored == "device" -> tr("Cihaz sesi")
            stored.isEmpty() -> tr("Otomatik")
            else -> stored
        }
        MenuListRow(label = stringResource(Res.string.reader_speech_voice), action = "ttsVoices", trailing = "$voice ›", lastRow = true)
    }
}
