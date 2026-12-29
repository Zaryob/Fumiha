package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import androidx.compose.runtime.SideEffect
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.paperLook
import io.github.zaryob.fumiha.core.ui.Look
import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import io.github.zaryob.fumiha.core.ui.pageTurn
import io.github.zaryob.fumiha.reader.resources.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.BiasAlignment
import io.github.zaryob.fumiha.core.ui.FootLevel
import io.github.zaryob.fumiha.core.ui.FootPanel
import io.github.zaryob.fumiha.core.ui.LocalFootPanel
import io.github.zaryob.fumiha.core.ui.Leaving
import io.github.zaryob.fumiha.core.ui.rememberFootPanel
import io.github.zaryob.fumiha.core.ui.ridesOnPanel
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.notebookShapeTools
import io.github.zaryob.fumiha.state.penToolWidth
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.NotebookCovers
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.signColour
import io.github.zaryob.fumiha.core.ui.eInkPress
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The notebook as a free page: quotes, typed text and handwriting sit wherever they were put.
 * It stands in the frame a book stands in: the sheet, a thin status line under it and the round pen
 * button; a touch on the sheet opens its menu, with the way back and its name on top and four
 * pages at the foot. [placement] is "full" as its own screen, "split" beside the book, "overlay"
 * over the reader, "tab" behind a tab beside the book's on an upright phone, or "window" for a notebook that has a window of its own: there it has no way
 * out and no other notebook to switch to, because the window's owner holds this one notebook until
 * it is released. Beside a book the reader draws what lies across both pages, and asks for each
 * part by name: "pen" for the one pen, "menu" and "menuTop" for the notebook's menu, "source" for
 * the book's highlights, "menuPen" for the round pen button while a menu is open, and "penCell" for
 * the pen's place in the bar of a phone on its side. "pair" is one of two notebooks side by side: its sheet and its line only,
 * with the menu kept in [pairFrame], since [NotebookPair] draws the menu and the one pen across
 * both. [canOpenWindow] adds "Open in a New Window" to the menu where the system makes windows.
 */
@Composable
fun ScrapbookPane(
    host: NotebookHost,
    state: UiState,
    placement: String,
    modifier: Modifier,
    dispatch: (String) -> Unit,
    canOpenWindow: Boolean = false,
    pairFrame: NotebookFrameState? = null,
    /** Of two notebooks side by side, a menu is open for either: neither sheet is written on meanwhile. */
    pairMenu: Boolean = false,
    /** Of two notebooks side by side, this one stands where the menu's bar opens (see [sheetBand]). */
    pairOnTop: Boolean = true,
) {
    // Beside a book everything is marked in the book's colour, and on the shelf in the colour the library has there.
    val own = placement == "pair" || placement == "overlay" || placement == "window" || placement == NOTEBOOK_TAB || placement == "full" && !state.b("notes.browse")
    CompositionLocalProvider(LocalCloth provides notebookPageCloth(host, state, own)) {
        // A window of its own has no pen to share, so it keeps its menu itself.
        val ownFrame = remember { NotebookFrameState() }
        val frame = pairFrame ?: LocalNotebookPen.current?.frame ?: ownFrame
        val alone = (placement == "full" || placement == NOTEBOOK_TAB) && own && !state.b("notes.elsewhere")
        val pane: @Composable (Modifier) -> Unit = { place ->
            if (alone) NotebookSheetStage(frame, place) {
                NotebookPane(host, state, placement, Modifier.fillMaxSize(), dispatch, canOpenWindow, frame, pairMenu, pairOnTop)
            } else NotebookPane(host, state, placement, place, dispatch, canOpenWindow, frame, pairMenu, pairOnTop)
        }
        if (!offersNotebookBack(placement, pairOnTop)) pane(modifier)
        else Box(modifier) {
            pane(Modifier.fillMaxSize())
            if (notebookOfferInSight(state, placement, frame.menu || pairMenu)) {
                RemovedNotebookNotice(state, placement, Modifier.align(Alignment.BottomCenter), dispatch)
            }
        }
    }
}

/** What [ScrapbookPane] shows, in the colour that was settled there. */
@Composable
private fun NotebookPane(
    host: NotebookHost, state: UiState, placement: String, modifier: Modifier, dispatch: (String) -> Unit,
    canOpenWindow: Boolean, frame: NotebookFrameState, pairMenu: Boolean, pairOnTop: Boolean,
) {
    if (placement == QUOTE_NOTEBOOKS) {
        PhoneQuoteNotebooks(host, state, modifier, dispatch)
        return
    }
    if (placement == "source") {
        ScrapbookSourcePane(host, state, modifier, dispatch)
        return
    }
    if (placement == "pen") {
        // The round button lies above both pages; it would stand on the sheet or the page a phone has opened over this one.
        if (phoneReader() && LocalNotebookPen.current?.frame?.asked?.isNotEmpty() == true) return
        // The reader keeps the bar's motion, as its menu may stand in the bar's place.
        NotebookPagePen(host, state, modifier, dispatch, beside = true, motion = LocalPenBarMotion.current ?: rememberPenBarMotion())
        return
    }
    val penLink = LocalNotebookPen.current
    val paired = placement == "pair"
    if (placement == "menu" || placement == "menuTop") {
        if (frame.menu && !state.b("notes.elsewhere")) {
            NotebookMenu(host, state, frame, "split", top = placement == "menuTop", modifier, dispatch, canOpenWindow)
        }
        return
    }
    if (placement == "penCell") {
        NotebookPenCell(host, state, modifier)
        return
    }
    if (placement == "menuPen") {
        if (!frame.phoneAlone()) NotebookMenuPen(host, state, modifier) {
            frame.close()
            if (state.b("r.menu")) dispatch("zact:menu")
        }
        return
    }
    if (placement == "full" && state.b("notes.browse")) {
        NotebookShelf(host, state, modifier, dispatch)
        return
    }
    // The notebook itself is owned by another window: the page here would be a second writer of
    // the same pages, so it is not shown at all. This window keeps its own copy until it is brought
    // back, and the button asks the owner to flush, release and hand it over.
    if (placement != "window" && state.b("notes.elsewhere")) {
        NotebookElsewherePane(state, placement, modifier, dispatch)
        return
    }
    val book = host.scrapbook
    // The cover this notebook opens from stays shut until its page can be seen.
    LaunchedEffect(book.notebookId, book.loaded) { if (book.loaded) NotebookCovers.pagesReady += book.notebookId }
    val notebooks = state.studyNotebooks()
    val active = notebooks.firstOrNull { it.id == book.notebookId } ?: notebooks.firstOrNull { it.id == state.s("notes.active") }
    var choosing by remember { mutableStateOf(false) }
    // While the notebook list is open no touch on the page places a waiting quote, nor just after.
    LaunchedEffect(choosing) {
        book.placementHoldUntil = if (choosing) Long.MAX_VALUE
        else currentUptimeMillis() + ScrapbookController.PLACEMENT_HOLD_MS
    }
    DisposableEffect(book) { onDispose { book.finishEditing(); book.flush() } }
    // The menu opens from a touch and does not outlive the page. The pen bar is not closed here: this
    // page is also built again when the window turns or folds, and the bar stays through that. It is
    // closed when the notebook leaves its place on screen (see [NotebookPenBarLasts]).
    DisposableEffect(book, frame) {
        onDispose {
            frame.close()
            frame.asked = ""
            frame.highlights = false
        }
    }
    val besideBook = placement == "split"
    // A menu open over the pages, this notebook's or the one beside it, holds the pen off both.
    val held = frame.menu || pairMenu || (besideBook && state.b("r.menu"))
    // Beside a book the notebook's bar is the one pen menu: it tells the page when its pen is
    // picked, and remembers the order the two were written in so undo goes back through both.
    LaunchedEffect(penLink, besideBook, book.loaded, book.mode, held) {
        if (penLink == null) return@LaunchedEffect
        penLink.penPicked = besideBook && book.loaded && book.mode == "pen" && !held
    }
    LaunchedEffect(penLink, besideBook, book.penBarOpen) { if (besideBook) penLink?.barOpen = book.penBarOpen }
    DisposableEffect(penLink, besideBook) {
        onDispose {
            if (besideBook) {
                penLink?.barOpen = true
                penLink?.penPicked = false
                penLink?.panelOpen = false
            }
        }
    }
    // A phone's menu has the pen as one of its words, and beside a book it is this notebook's pen.
    DisposableEffect(penLink, besideBook, book, book.loaded) {
        if (besideBook && book.loaded) penLink?.takePen = { book.takePen() }
        onDispose { if (besideBook) penLink?.takePen = null }
    }
    // A quote waiting for its place is the one thing on the page until it has one.
    LaunchedEffect(book.pending != null) { if (book.pending != null) frame.close() }
    // Another notebook has neither the paper being chosen nor the page the menu was open on.
    LaunchedEffect(book.notebookId) {
        if (frame.asked == "template") frame.asked = ""
    }
    val openMenu: (String) -> Unit = { page ->
        book.finishEditing()
        choosing = false
        // One menu at a time: the book's makes way for the notebook's.
        if (besideBook && state.b("r.menu")) dispatch("set:r.menu:false")
        frame.open(page)
    }
    val fingerWrites = fingerWritesWithPen(
        penOut = book.mode == "pen", nativeStylus = book.nativePen, penOnly = LocalPenOnlyDrawing.current,
        touchLock = state.penPalmLock(), besidePen = LocalFingerBesidePen.current, barOpen = book.penBarOpen,
    )
    // A touch on the page, or beside it, is the menu's only while no tool is in hand: with the pen
    // bar open it belongs to the pen, to Select or to Text, and the menu waits on the status line.
    // Beside a book on a phone that menu is the sheet the notebook's own page opens there.
    val bareSheet = besideBook && phoneSplit()
    val pageTouch: () -> Unit = {
        if (frame.menu) frame.close() else if (book.touchOpensMenu(fingerWrites)) openMenu(if (bareSheet) "more" else "")
    }
    val touchPage by rememberUpdatedState(pageTouch)
    val notebookTemplate = active?.template ?: state.noteTemplate()
    // The choosers take the page's place, so the pen engine lets go of the sheet underneath.
    if (frame.asked == "new" || frame.asked == "template") {
        val paneModifier = if (besideBook) modifier.registerOverlayBounds("splitPane") else modifier
        val requestImport: ((String) -> Unit) -> Unit = { onImported -> host.requestCustomTemplateImport(onImported) }
        if (frame.asked == "new") {
            NewNotebookCreatorPane(host, state, requestImport, onCancel = { frame.asked = "" },
                onCreated = { frame.asked = "" }, modifier = paneModifier)
        } else {
            NotebookTemplatePickerPane(host, book.page.template, notebookTemplate, requestImport,
                onClose = { frame.asked = "" }, modifier = paneModifier)
        }
        return
    }
    val phone = phoneReader()
    val corner = roundCornerRoom()
    // Beside a book or another notebook the menu is drawn across both, by the frame around them.
    val menuStands = !besideBook && !paired && frame.menu
    val rise = rememberFootPanel(if (menuStands) FootLevel.MENU else FootLevel.NONE)
    // Alone on a phone the page has a frame of its own; the pane below is every other notebook's.
    if (phone && !besideBook && !paired) return PhoneNotebookPage(host, state, placement, frame, active, notebookTemplate,
        fingerWrites, choosing, { choosing = it }, openMenu, modifier, dispatch, canOpenWindow)
    // Beside a book on a phone that is opened out each half has the room of a phone, and the notebook its own page there.
    if (besideBook && phoneOpened()) {
        DisposableEffect(penLink) { onDispose { penLink?.besidePane = null } }
        val afterBook = LocalWindowLayout.current.threePanels || !state.b("r.splitSwap")
        val stacked = state.s("r.splitStyle") != "h" || pagesStackOnly()
        return PhoneNotebookPage(host, state, placement, frame, active, notebookTemplate, fingerWrites, choosing, { choosing = it }, openMenu,
            modifier.registerOverlayBounds("splitPane").onGloballyPositioned { penLink?.besidePane = it.boundsInRoot() },
            dispatch, canOpenWindow, spine = afterBook || stacked)
    }
    var topBarHeight by remember { mutableStateOf(0) }
    var menuHeight by remember(frame.menu) { mutableStateOf(0) }
    val band = sheetBand(
        smallScreen = LocalWindowLayout.current.isSmallScreen,
        underTopBar = when {
            paired -> pairOnTop
            besideBook -> LocalWindowLayout.current.threePanels || paneReachesTop(
                stacked = state.s("r.splitStyle") != "h" || pagesStackOnly(),
                bookFirst = !state.b("r.splitSwap"), inBookPlace = false,
            )
            else -> true
        },
    )
    // No keyboard padding here: it would shrink and move the whole sheet each time the keyboard
    // opens. The sheet lifts the box being typed in clear of the keyboard instead.
    // Beside a book the pen bar along a small screen's foot is this page's: the pen is told where the page lies.
    DisposableEffect(penLink, besideBook) {
        onDispose { if (besideBook) penLink?.besidePane = null }
    }
    BoxWithConstraints(
        (if (besideBook) modifier.registerOverlayBounds("splitPane").onGloballyPositioned { penLink?.besidePane = it.boundsInRoot() }
        else modifier)
            .background(Paper).consumeBackgroundTaps().clipToBounds().testTag("scrapbook"),
    ) {
        // The book's highlights, to be placed on the page: beside the sheet where there is room,
        // in its place where there is none. Beside a book they open over the book instead.
        val highlights = !besideBook && frame.highlights
        if (highlights && maxWidth < 560.dp) {
            ScrapbookHighlights(host, state, Modifier.fillMaxSize(), allowDrag = false, onClose = { frame.highlights = false },
                onPick = { frame.highlights = false })
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxSize()) {
            if (highlights) {
                ScrapbookHighlights(host, state, Modifier.weight(.42f).fillMaxHeight(), allowDrag = true,
                    onClose = { frame.highlights = false }, onPick = {})
                Box(Modifier.width(1.dp).fillMaxHeight().background(ruleColour()))
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                // Drawn narrow, the page keeps the notebook's name in sight by giving the page arrows less room.
                var paneWidth by remember { mutableStateOf(0) }
                val narrow = with(LocalDensity.current) { paneWidth.toDp() } < 340.dp
                val step = if (narrow) Modifier.width(36.dp) else Modifier
                val above = with(LocalDensity.current) { NotebookStatusHeight.roundToPx() }
                Column(Modifier.fillMaxSize().keptAsSheet().onSizeChanged { paneWidth = it.width }) {
                    val pending = book.pending
                    // A quote waiting to be placed says so over the sheet's head: nothing else is done until it has a place.
                    if (pending != null) {
                        // Where the sheet leaves ground above itself the line stands on that ground.
                        val answers: @Composable () -> Unit = {
                            // The quote stays waiting while another notebook is chosen; it goes where it is placed.
                            if (notebooks.size > 1 && !besideBook && placement != "window") {
                                BarButton(null, stringResource(Res.string.scrap_other_notebook), text = true,
                                    modifier = Modifier.testTag("scrapbook-placing-switch")) { choosing = true }
                            }
                            BarButton(null, stringResource(Res.string.scrap_place_here), text = true, emphasized = true, enabled = book.loaded,
                                modifier = Modifier.testTag("scrapbook-place-here")) { book.placeAuto() }
                            BarButton(null, stringResource(Res.string.scrap_cancel), text = true) { book.pending = null }
                        }
                        val strip = Modifier.fillMaxWidth().heightIn(min = MenuTopBarHeight).bottomRule(1.dp, ruleColour())
                            .padding(horizontal = 14.dp).testTag("scrapbook-placing")
                        // Beside its buttons a phone left the line a few letters' width, and it ran down half the page.
                        if (with(LocalDensity.current) { paneWidth.toDp() } < 560.dp) {
                            Column(strip) {
                                Text(stringResource(Res.string.scrap_place_hint), Modifier.padding(top = 10.dp), color = Ink, fontSize = 14.sp, lineHeight = 18.sp)
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) { answers() }
                            }
                        } else {
                            Row(strip, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(stringResource(Res.string.scrap_place_hint), Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 14.sp, lineHeight = 18.sp)
                                answers()
                            }
                        }
                    }
                    // A pen bar lying along the foot of this page stands on ground the sheet leaves free
                    // for it: the sheet is drawn above the bar, whole, so the pen reaches all of it.
                    var sheetPlace by remember { mutableStateOf<Rect?>(null) }
                    val barRoom = with(LocalDensity.current) {
                        sheetPlace?.let { pageFootRoom(it, penLink?.footBar) }?.takeIf { it > 0f }?.let { it.toDp() + PenBarGap } ?: 0.dp
                    }
                    // The bar is out of sight while the menu is open and comes back after it; the
                    // sheet waits for it as it was instead of growing and shrinking again.
                    val keptRoom = remember { arrayOf(0.dp) }
                    if (!held && (penLink?.footBar != null || !book.penBarOpen)) keptRoom[0] = barRoom
                    val footRoom = keptRoom[0]
                    Box(
                        // Beside the sheet, where the page is narrower than its place, a touch is a touch on the page.
                        Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { sheetPlace = it.boundsInRoot() }
                            .clipToBounds().pointerInput(Unit) {
                            // A touch that stays where it fell; a drag here is nothing, never a touch.
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = true)
                                if (waitForLift(down.id) != null) touchPage()
                            }
                        }.padding(top = if (pending == null) band else 0.dp, bottom = maxOf(footRoom, band)),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (book.loaded) {
                            ScrapSheet(
                                book, book.page.template ?: notebookTemplate, dispatch, state, frame = false,
                                held = held, onGround = band > 0.dp, fingerWrites = fingerWrites,
                                onMenu = pageTouch,
                            )
                        } else Text(stringResource(Res.string.scrap_loading), Modifier.padding(24.dp), color = InkSecondary)
                    }
                    // The notebook's line under its page: its name, which opens the other notebooks, and its pages.
                    // Beside a book on a phone the sheet stands bare: the menu has the notebooks and the pages.
                    val marked = frame.menu
                    if (!bareSheet) Row(
                        Modifier.fillMaxWidth().height(NotebookStatusHeight + corner)
                            .paneStatusHead(marked, Ink)
                            .padding(start = 6.dp, end = 6.dp, bottom = corner)
                            .semantics { if (marked) selected = true }
                            .testTag("scrapbook-status"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (narrow) 2.dp else 10.dp),
                    ) {
                        val menuLabel = stringResource(Res.string.scrap_menu)
                        // On a tablet the line starts with the way out, and the menu's sign follows the name.
                        val exit = if (tabletLayout()) notebookExit(state, placement) else null
                        val inWords = exit != null && (paneWidth == 0 || notebookSignsInWords(exit, with(LocalDensity.current) { paneWidth.toDp() }))
                        val signs = signColour(notebookPageCloth(host, state, own = true), Paper, Ink)
                        val cells = LocalEInk.current
                        Box(
                            // The line itself is a way into the menu, as a book's is.
                            Modifier.weight(1f).fillMaxHeight().testTag("scrapbook-status-menu")
                                .semantics { contentDescription = menuLabel }
                                .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) {
                                    if (frame.menu) frame.close() else openMenu("")
                                },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (inWords && !cells) 10.dp else 0.dp),
                            ) {
                                if (exit != null) NotebookExitButton(exit, inWords, signs) {
                                    book.finishEditing()
                                    choosing = false
                                    frame.close()
                                    dispatch(notebookExitAction(exit, state, placement))
                                }
                                Row(
                                    Modifier.weight(1f, fill = false).heightIn(min = NotebookStatusHeight).testTag("scrapbook-title")
                                        .then(if (exit != null) Modifier.eInkCell(paper = null) else Modifier)
                                        .then(
                                            if (placement == "window") Modifier
                                            else Modifier.clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) {
                                                frame.close()
                                                choosing = !choosing
                                            },
                                        )
                                        .padding(start = if (exit == NotebookExit.Beside && !cells) 6.dp else 10.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        active?.title ?: stringResource(Res.string.scrap_notebook),
                                        Modifier.weight(1f, fill = false),
                                        color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Normal,
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    )
                                    if (placement != "window") Text(if (choosing) "⌃" else "⌄", color = Ink, fontSize = 13.sp)
                                }
                                if (exit != null) NotebookMenuButton(inWords, signs) { if (frame.menu) frame.close() else openMenu("") }
                            }
                            // The notebook list opens over the page instead of replacing it, so the page keeps its place.
                            if (choosing && !phone) {
                                NotebookPopup(
                                    alignment = Alignment.BottomStart,
                                    offset = IntOffset(0, -above),
                                    onDismissRequest = { choosing = false },
                                ) {
                                    Box(
                                        Modifier.widthIn(max = 420.dp).heightIn(max = 560.dp).raisedWindow(1.5.dp)
                                            .testTag("scrapbook-name-menu"),
                                    ) {
                                        NotebookChooser(state, book.notebookId, dispatch, onNew = {
                                            book.finishEditing()
                                            choosing = false
                                            frame.asked = "new"
                                        }) { choosing = false }
                                    }
                                }
                            }
                        }
                        BarButton("left", stringResource(Res.string.scrap_previous_page), enabled = book.pageIndex > 0, modifier = step) {
                            book.finishEditing(); book.goTo(book.pageIndex - 1)
                        }
                        // The page number opens the notebook's pages: all of them, and what can be done with this one.
                        val actionsLabel = stringResource(Res.string.scrap_page_actions)
                        Text("${book.pageIndex + 1} / ${book.pages.size.coerceAtLeast(1)}",
                            Modifier.heightIn(min = NotebookStatusHeight).widthIn(min = if (narrow) 36.dp else 44.dp).testTag("scrapbook-page")
                                .semantics { contentDescription = actionsLabel }
                                .clickable(enabled = book.loaded, role = Role.Button, interactionSource = null, indication = eInkPress()) {
                                    if (frame.menu && frame.panel == "pages") frame.close() else openMenu("pages")
                                }
                                .wrapContentHeight(Alignment.CenterVertically),
                            color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Normal,
                            maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                        BarButton("right", stringResource(Res.string.scrap_next_page), enabled = book.pageIndex < book.pages.lastIndex, modifier = step) {
                            book.finishEditing(); book.goTo(book.pageIndex + 1)
                        }
                        BarButton("plus", stringResource(Res.string.scrap_add_page), modifier = step.testTag("scrapbook-add-page")) {
                            book.finishEditing(); book.addPage()
                        }
                    }
                }
                if (bareSheet && selectionMenuIsSheet() && book.pending == null && !choosing && !held) {
                    PhoneSplitClose(Modifier.align(Alignment.TopEnd)) { dispatch(sideCloseAction(state)) }
                }
                // Alone on screen the notebook draws its own pen; beside a book the reader places the one pen,
                // and beside another notebook the two share the one drawn across both.
                val penBar = rememberPenBarMotion()
                penBar.Leaving()
                val penShown = !besideBook && !paired && !frame.menu && book.pending == null
                if (!penShown) penBar.Stands(false)
                if (penShown) {
                    NotebookPagePen(host, state, Modifier.fillMaxSize().padding(bottom = NotebookStatusHeight + corner), dispatch, beside = false,
                        menu = rise.takeIf { !phone }, motion = penBar)
                }
            }
        }
        // Alone on screen the notebook draws its own menu over its page.
        FootSheet(choosing && phone) { PhoneNotebookChooser(host, state, frame, book.notebookId, dispatch, onNew = {
            book.finishEditing()
            choosing = false
            frame.asked = "new"
        }) { choosing = false } }
        if (menuStands) CompositionLocalProvider(LocalFootPanel provides rise) {
            NotebookMenu(host, state, frame, placement, top = true,
                Modifier.align(Alignment.TopCenter).onSizeChanged { topBarHeight = it.height }, dispatch, canOpenWindow)
            NotebookMenu(host, state, frame, placement, top = false,
                Modifier.align(Alignment.BottomCenter).onSizeChanged { menuHeight = it.height }.risesFromFoot(), dispatch, canOpenWindow)
            if (!frame.phoneAlone()) PenButtonOverMenu(state, { topBarHeight }, { menuHeight }, NotebookStatusHeight + corner, rise) { place ->
                NotebookMenuPen(host, state, place) { frame.close() }
            }
        }
        rise.Leaving(under = false)
    }
}

/** One of two notebooks side by side: its reader, the state its page is drawn from, and where what is asked on it goes. */
class NotebookSide(val host: NotebookHost, val state: UiState, val dispatch: (String) -> Unit)

/**
 * Two notebooks side by side, as two books are: each on its own page with its own line under it,
 * one thin divider between them, and across both the menu of the notebook touched last and the one
 * pen, which writes on whichever sheet it touches. [secondFront] says the second was touched last;
 * [onTouched] tells which one is touched. How the pages are laid is read from the first one's state.
 */
@Composable
fun NotebookPair(
    first: NotebookSide,
    second: NotebookSide,
    secondFront: Boolean,
    onTouched: (second: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sides = listOf(first, second)
    val frames = remember(first.host, second.host) { listOf(NotebookFrameState(), NotebookFrameState()) }
    val front = if (secondFront) 1 else 0
    val frontSide = sides[front]
    val frontFrame = frames[front]
    val inHand = frontSide.host.scrapbook
    val other = sides[1 - front].host.scrapbook
    val touched by rememberUpdatedState(onTouched)
    // One menu on screen: the notebook left behind closes its own, and lets go of what was picked on it.
    LaunchedEffect(front) {
        frames[1 - front].close()
        if (other.selection.isNotEmpty()) other.selection = emptySet()
    }
    frames.forEachIndexed { index, frame ->
        LaunchedEffect(frame, frame.menu) { if (frame.menu) touched(index == 1) }
    }
    // One pen for both sheets: the tool taken on one is in hand on the other, and the bar is open for both.
    LaunchedEffect(inHand, other, inHand.mode, inHand.penBarOpen) {
        if (other.mode != inHand.mode) {
            other.finishEditing()
            other.selection = emptySet()
            other.mode = inHand.mode
        }
        if (other.penBarOpen != inHand.penBarOpen) other.penBarOpen = inHand.penBarOpen
    }
    // The sheet the pen wrote on last, where taking a step back starts. The pen engine of an e-ink
    // device writes without a touch the page could see, so the sheets' own count is watched too.
    var written by remember(first.host, second.host) { mutableStateOf(-1) }
    sides.forEachIndexed { index, side ->
        val touches = side.host.scrapbook.penTouches
        val seen = remember(side.host) { intArrayOf(touches) }
        LaunchedEffect(touches) {
            if (touches != seen[0]) {
                seen[0] = touches
                written = index
                touched(index == 1)
            }
        }
    }
    val state = first.state
    val sideBySide = state.s("r.splitStyle") == "h" && !pagesStackOnly()
    val stop = splitStopOf(state.s("r.splitRatio"))
    var dragShare by remember { mutableStateOf<Float?>(null) }
    var topBarHeight by remember { mutableStateOf(0) }
    val menuUp = frames.any { it.menu }
    val menuUpNow by rememberUpdatedState(menuUp)
    var menuHeight by remember(menuUp, front) { mutableStateOf(0) }
    val menu = frontFrame.menu && !frontSide.state.b("notes.elsewhere")
    val corner = roundCornerRoom()
    // The menu and the pen are across both, in the colour of the notebook they belong to now.
    CompositionLocalProvider(LocalCloth provides notebookPageCloth(frontSide.host, frontSide.state, own = true)) {
    Box(modifier.background(Paper).clipToBounds().testTag("notebook-pair")) {
        SplitPanes(
            bookFirst = !state.b("r.splitSwap"),
            bookShare = stop.bookShare,
            draggedShare = dragShare,
            onDragShare = { dragShare = it },
            onStop = { next ->
                dragShare = null
                first.dispatch("set:r.splitRatio:${next.storedValue}")
            },
            stacked = !sideBySide,
            onClose = { closed ->
                dragShare = null
                // Asked on the notebook that stays: the one dragged over closes.
                (if (closed == SplitPage.Book) second else first).dispatch(NOTEBOOK_PAIR_CLOSE)
            },
        ) { _, firstSurface, secondSurface ->
            sides.forEachIndexed { index, side ->
                androidx.compose.runtime.key(index) {
                    ScrapbookPane(
                        side.host, side.state, "pair",
                        (if (index == 0) firstSurface else secondSurface)
                            .shutsMenu(menuUp) { frames.forEach { it.close() } }
                            // Whatever is touched on a page makes its notebook the one the menu and the bar belong to.
                            .pointerInput(index) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (!menuUpNow && event.changes.any { it.pressed && !it.previousPressed }) touched(index == 1)
                                    }
                                }
                            }
                            .testTag(if (index == 0) "notebook-pair-first" else "notebook-pair-second"),
                        side.dispatch, pairFrame = frames[index], pairMenu = menuUp,
                        pairOnTop = paneReachesTop(!sideBySide, bookFirst = !state.b("r.splitSwap"), inBookPlace = index == 0),
                    )
                }
            }
        }
        val rise = rememberFootPanel(if (menu) FootLevel.MENU else FootLevel.NONE)
        val penBar = rememberPenBarMotion()
        penBar.Leaving()
        val penShown = !menu && inHand.pending == null && other.pending == null && frames.none { it.asked.isNotEmpty() }
        if (!penShown) penBar.Stands(false)
        if (menu) CompositionLocalProvider(LocalFootPanel provides rise) {
            NotebookMenu(frontSide.host, frontSide.state, frontFrame, "pair", top = true,
                Modifier.align(Alignment.TopCenter).onSizeChanged { topBarHeight = it.height }, frontSide.dispatch, canOpenWindow = false)
            NotebookMenu(frontSide.host, frontSide.state, frontFrame, "pair", top = false,
                Modifier.align(Alignment.BottomCenter).onSizeChanged { menuHeight = it.height }.risesFromFoot(), frontSide.dispatch, canOpenWindow = false)
            PenButtonOverMenu(state, { topBarHeight }, { menuHeight }, NotebookStatusHeight + corner, rise) { place ->
                NotebookMenuPen(frontSide.host, frontSide.state, place) { frames.forEach { it.close() } }
            }
        } else if (penShown) {
            val books = sides.map { it.host.scrapbook }
            val undoOn = notebookPairStepTarget(written, front, books.map { it.canUndo })
            val redoOn = notebookPairStepTarget(written, front, books.map { it.canRedo })
            // A step back goes to the sheet written on last, and on to the other when that one has none left.
            val inOrder: (String) -> Unit = { action ->
                when (action) {
                    "scrapUndo" -> undoOn?.let { sides[it].dispatch(action) }
                    "scrapRedo" -> redoOn?.let { sides[it].dispatch(action) }
                    else -> frontSide.dispatch(action)
                }
            }
            NotebookPagePen(
                frontSide.host, frontSide.state, Modifier.fillMaxSize().padding(bottom = NotebookStatusHeight + corner), inOrder,
                beside = false, pairUndo = undoOn != null, pairRedo = redoOn != null, menu = rise, motion = penBar,
            )
        }
        rise.Leaving(under = false)
    }
    }
}

/** The gap a sheet keeps from a pen bar that lies along its page's foot. */
private val PenBarGap = 8.dp

/** The line under a notebook's page; as high as the one under a book's. */
internal val NotebookStatusHeight = PaneStatusHeight

/**
 * The book's highlights over the book's page, to be carried across the divider into the notebook.
 * They open from the notebook's name and close with their own way back.
 */
@Composable
private fun ScrapbookSourcePane(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    if (!state.b("r.scrap.highlights")) return
    Box(modifier) {
        ScrapbookHighlights(host, state, Modifier.fillMaxSize(), allowDrag = true,
            onClose = { dispatch("scrapHighlights") }, onPick = { })
    }
}

/** The round pen button while a menu is open: one touch puts the menu away ([shut]) and opens the pen bar. */
@Composable
private fun NotebookMenuPen(host: NotebookHost, state: UiState, modifier: Modifier, shut: () -> Unit) {
    val book = host.scrapbook
    if (!book.loaded || state.b("notes.elsewhere")) return
    PenRoundButton(stringResource(Res.string.reader_pen_sphere), modifier, active = book.penBarOpen || book.mode == "pen") {
        shut()
        book.takePen()
    }
}

/** The pen in the bar of a phone on its side while a notebook stands beside the book: the notebook's, which writes on both. */
@Composable
private fun NotebookPenCell(host: NotebookHost, state: UiState, modifier: Modifier) {
    val book = host.scrapbook
    if (!book.loaded || state.b("notes.elsewhere")) return
    val dispatch = LocalDispatch.current
    PhoneSidePenCell(modifier, active = book.penBarOpen || book.mode == "pen") {
        if (state.b("r.menu")) dispatch("zact:menu")
        if (book.penBarOpen) book.foldPenBar() else book.takePen()
    }
}

/**
 * The notebook's pen: the round button in the corner a book's pen button has, and the bar it opens.
 * Select and Text stand at the bar's head with their names, so typing is never out of reach; the
 * pens after them write on the notebook and, where a book stands [beside] it, on the book alike.
 */
@Composable
internal fun NotebookPagePen(
    host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit, beside: Boolean,
    /** Beside another notebook the steps back and again reach both: whether either has one. */
    pairUndo: Boolean? = null,
    pairRedo: Boolean? = null,
    /** The menu the button stood over, which it comes down with. */
    menu: FootPanel? = null,
    /** The motion of the bar, kept by whatever the bar stands on. */
    motion: PenBarMotion,
) {
    val book = host.scrapbook
    val here = book.loaded && !state.b("notes.elsewhere")
    motion.Stands(here && book.penBarOpen)
    if (!here) return
    val ground = LocalNotebookPen.current
    // Alone, the notebook has no page under it to undo on.
    val penLink = ground.takeIf { beside }
    val right = state.fabSide() == "right"
    val phone = LocalWindowLayout.current.isSmallScreen
    val density = LocalDensity.current
    fun take(mode: String) {
        book.finishEditing()
        if (mode != "select") book.selection = emptySet()
        book.mode = mode
    }
    var layer by remember { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(modifier.onGloballyPositioned { layer = it.boundsInRoot() }) {
        // The button keeps the place the reader's own pen button has; its bar opens above it, or
        // below it when the button stands in the upper half.
        val buttonHeight = PenButtonHeight
        val buttonWidth = PenButtonWidth
        val buttonTop = (maxHeight - buttonHeight).coerceAtLeast(0.dp) * state.fabY().toFloat()
        val upper = state.fabY() < .5
        // The button is dragged along the page as the reader's own is, and settles on the nearer side
        // edge: that is how the bar is moved off what is being written on.
        val travelX = with(density) { (maxWidth - buttonWidth).coerceAtLeast(1.dp).toPx() }
        val travelY = with(density) { (maxHeight - buttonHeight).coerceAtLeast(1.dp).toPx() }
        val restX = if (right) travelX else 0f
        val restY = with(density) { buttonTop.toPx() }
        var drag by remember(right, state.fabY()) { mutableStateOf<Offset?>(null) }
        // On a phone the bar lies along the foot of the screen and takes the button's place. Beside a
        // book the sheet stands bare there, and the pen is taken from the menu or from the bar of a
        // phone on its side; an upright one keeps the button for a pen in hand whose bar is folded.
        // On an opened phone the notebook's own foot has the pen.
        val opened = phoneOpened()
        val bare = beside && (phoneSplit() || opened)
        if (!(phone && book.penBarOpen) && !(bare && (book.mode != "pen" || opened || phoneOnSide()))) {
            PenRoundButton(
                stringResource(Res.string.reader_pen_sphere),
                Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart).offset(y = buttonTop)
                    .offset { drag?.let { IntOffset((it.x - restX).roundToInt(), (it.y - restY).roundToInt()) } ?: IntOffset.Zero }
                    .ridesOnPanel(menu)
                    .penBarButton(motion, menu)
                    .pointerInput(right, state.fabY(), travelX, travelY) {
                        detectDragGestures(
                            onDragStart = { drag = Offset(restX, restY) },
                            onDragEnd = {
                                val at = drag
                                drag = null
                                if (at != null) dispatch("fab:${(at.x / travelX).coerceIn(0f, 1f)}:${(at.y / travelY).coerceIn(0f, 1f)}")
                            },
                            onDragCancel = { drag = null },
                        ) { change, amount ->
                            change.consume()
                            val at = (drag ?: Offset(restX, restY)) + amount
                            drag = Offset(at.x.coerceIn(0f, travelX), at.y.coerceIn(0f, travelY))
                        }
                    },
                active = book.penBarOpen || book.mode == "pen", settled = drag == null,
            ) {
                if (book.penBarOpen) {
                    book.selection = emptySet()
                    book.penBarOpen = false
                } else book.takePen()
            }
        }
        if (!book.penBarOpen) return@BoxWithConstraints
        // Undo and redo go through the strokes in the order they were made, whichever page they are on.
        val pageInkPath = io.github.zaryob.fumiha.state.inkPath(state.i("r.book"), state.inkSheet())
        val pageCanUndo = if (state.catalog != null) state.b("r.inkHistory.$pageInkPath.undo") else state.canUndoInk() || state.ink().isNotEmpty()
        val pageCanRedo = if (state.catalog != null) state.b("r.inkHistory.$pageInkPath.redo") else state.canRedoInk()
        val undoOn = penLink?.undoSurface(pageCanUndo, book.canUndo)
        val redoOn = penLink?.redoSurface(pageCanRedo, book.canRedo)
        val inOrder: (String) -> Unit = { action ->
            if (action == "scrapUndo" || action == "scrapRedo") book.finishEditing()
            if (undoOn != null && action == sharedUndoAction(undoOn)) penLink.undid(undoOn)
            if (redoOn != null && action == sharedRedoAction(redoOn)) penLink.redid(redoOn)
            dispatch(action)
        }
        // Beside a book the bar along the foot is the notebook page's own, above that page's line
        // wherever the page stands: the notebook can leave it ground, a book's page cannot.
        val lift = with(density) {
            val page = ground?.besidePane.takeIf { phone && beside }
            val here = layer
            if (page != null && here != null) (here.bottom - (page.bottom - (if (bare) 0f else NotebookStatusHeight.toPx()))).coerceAtLeast(0f).toDp() else 0.dp
        }
        val barPlace = when {
            phone -> Modifier.align(Alignment.BottomCenter).padding(bottom = lift)
            upper -> Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart)
                .padding(top = buttonTop + buttonHeight - 14.dp)
            else -> Modifier.align(if (right) Alignment.BottomEnd else Alignment.BottomStart)
                .padding(bottom = maxHeight - buttonTop - 14.dp)
        }
        // The page under a bar along the foot is told where the bar lies, and keeps clear of it.
        DisposableEffect(ground, phone) {
            onDispose { ground?.footBar = null }
        }
        val barModifier = if (phone && ground != null) Modifier.onGloballyPositioned { ground.footBar = it.boundsInRoot() } else Modifier
        CompositionLocalProvider(LocalDispatch provides inOrder, LocalPenBarMotion provides motion) {
            NotePenBar(
                state, vertical = !phone,
                canUndo = pairUndo ?: if (penLink != null) undoOn != null else book.canUndo,
                undoAction = sharedUndoAction(undoOn),
                canRedo = pairRedo ?: if (penLink != null) redoOn != null else book.canRedo,
                redoAction = sharedRedoAction(redoOn),
                hasInk = book.page.strokes.isNotEmpty(), clearAction = "scrapClearInk", shapes = true,
                modifier = barPlace.padding(horizontal = 8.dp, vertical = if (phone) 8.dp else 0.dp),
                rise = !upper || phone,
                // A pen touch on the notebook's page folds the panel, and so does a tap on the book beside it.
                foldOn = book.penTouches + (penLink?.folds ?: 0),
                onPanelChanged = {
                    book.penPanel = it
                    penLink?.panelOpen = it != null
                },
                head = {
                    PenBarWordButton("select", stringResource(Res.string.scrap_select), book.mode == "select", "scrapbook-mode-select") { take("select") }
                    PenBarWordButton("keyboard", stringResource(Res.string.scrap_text), book.mode == "text", "scrapbook-mode-text") { take("text") }
                    if (book.selection.isNotEmpty()) {
                        PenBarWordButton("trash", stringResource(Res.string.scrap_delete), false, "scrapbook-delete-selection") { book.deleteSelection() }
                    }
                },
                onClose = {
                    penAfterNotebook(state)?.let(dispatch)
                    take("select")
                    // What was picked was picked for the bar's tools: it is let go with the bar.
                    book.selection = emptySet()
                    book.penBarOpen = false
                },
                penInHand = book.mode == "pen",
                onTakePen = { if (book.mode != "pen") take("pen") },
                panelFirst = !phone && right,
                barModifier = barModifier,
            )
        }
    }
}

@Composable
internal fun ScrapbookHighlights(
    host: NotebookHost, state: UiState, modifier: Modifier, allowDrag: Boolean, onClose: () -> Unit, onPick: () -> Unit,
) {
    val book = host.scrapbook
    val inReader = state.s("screen") == "reader"
    var allBooks by remember { mutableStateOf(!inReader) }
    var catalog by remember { mutableStateOf<List<ScrapItem>?>(null) }
    val current = host.currentScrapHighlights()
    LaunchedEffect(allBooks, current) {
        if (allBooks) catalog = host.libraryScrapHighlights()
    }
    val items = if (allBooks) catalog else current
    if (phoneReader()) return PhoneNotebookHighlights(
        items, inReader, allBooks, { allBooks = it }, modifier, grip = if (!allowDrag) null else ({ item -> ScrapbookDragHandle(book, item, onClick = { host.stageScrapQuote(item.copy(id = book.newId("q"))); onPick() }) }),
        onPick = { host.stageScrapQuote(it.copy(id = book.newId("q"))); onPick() }, close = onClose,
    )
    Column(modifier.background(Paper).consumeBackgroundTaps().pointerInput(Unit) {
        detectDragGestures { change, _ -> change.consume() }
    }) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BarButton("back", stringResource(Res.string.scrap_back), onClick = onClose)
            Text(stringResource(Res.string.scrap_highlights), Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
            if (inReader) {
                BarButton(null, stringResource(if (allBooks) Res.string.scrap_all_books else Res.string.scrap_this_book)) { allBooks = !allBooks }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(ruleColour()))
        if (items.isNullOrEmpty()) {
            Text(stringResource(if (items == null) Res.string.scrap_loading else Res.string.scrap_no_highlights),
                Modifier.padding(16.dp), color = InkSecondary)
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(items, key = { "${it.bookKey}/${it.id}" }) { item ->
                val pick = { host.stageScrapQuote(item.copy(id = book.newId("q"))); onPick() }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).heightIn(min = 52.dp).clickable(onClick = pick).padding(vertical = 8.dp)) {
                        Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = 17.sp,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(item.bookTitle, color = InkSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(Res.string.scrap_page_short, item.page), color = InkSecondary, fontSize = 13.sp)
                    }
                    if (allowDrag) ScrapbookDragHandle(book, item, onClick = pick)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(ruleColour()))
            }
        }
    }
}

/** The grip owns the pointer from start to finish, even after it crosses the divider. */
@Composable
fun ScrapbookDragHandle(book: ScrapbookController, item: ScrapItem, onClick: () -> Unit, onDrop: () -> Unit = {}) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val clicked by rememberUpdatedState(onClick)
    val dropped by rememberUpdatedState(onDrop)
    val label = stringResource(Res.string.scrap_drag_quote)
    Box(
        Modifier.size(48.dp).testTag("scrapbook-drag-grip")
            .semantics { contentDescription = label }.onGloballyPositioned { coords = it }
            .pointerInput(book, item) {
                var position = Offset.Unspecified
                var quote = item
                detectDragGestures(
                    onDragStart = { at ->
                        book.finishEditing()
                        quote = item.copy(id = book.newId("q"))
                        position = coords?.takeIf { it.isAttached }?.localToRoot(at) ?: Offset.Unspecified
                        book.previewDrop(quote, position)
                    },
                    onDragEnd = { if (book.drop(quote, position)) dropped() },
                    onDragCancel = book::cancelDrag,
                ) { change, _ ->
                    change.consume()
                    position = coords?.takeIf { it.isAttached }?.localToRoot(change.position) ?: Offset.Unspecified
                    book.previewDrop(quote, position)
                }
            }
            .clickable(role = Role.Button) { clicked() },
        contentAlignment = Alignment.Center,
    ) { Icon("drag", Modifier.size(20.dp), Ink) }
}

/** A stroke on a sheet shown at [scale] pixels to the unit. */
internal fun DrawScope.drawScrapStroke(
    stroke: ScrapStroke,
    scale: Float,
    colorScreen: Boolean,
    sheet: ScrapPage,
    /** The page is a dark one, for which [drawNativeStroke] was made as well. */
    dark: Boolean = false,
    drawNativeStroke: DrawScope.(String, String, Float, List<InkSample>, Boolean, Float, Float, String) -> Unit,
    /** For a file, where every ink has the colour it is kept in. */
    asKept: Boolean = false,
) {
    if (stroke.kind.isNotEmpty()) {
        // The page's drawing gives each tip its own strength, so the stored see-through part is left out.
        val color = if (stroke.color.length == 9) "#" + stroke.color.takeLast(6) else stroke.color
        drawNativeStroke(stroke.kind, color, stroke.width, stroke.samples(), colorScreen, sheet.width, sheet.height, stroke.dash)
        return
    }
    // Saved before notebooks kept the pen: a plain line, as it has always looked.
    val color = notebookInkShown(stroke.color, colorScreen, dark, asKept = asKept)
    val width = (stroke.width * scale).coerceAtLeast(1f)
    if (stroke.points.size == 1) {
        val (x, y) = stroke.points.first()
        drawCircle(color, width / 2f, Offset(x * scale, y * scale))
        return
    }
    val path = Path()
    stroke.points.forEachIndexed { index, (x, y) -> if (index == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale) }
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A page in miniature: ink as drawn, quotes and text as their outlines with the first words. */
@Composable
fun PagePreview(page: ScrapPage, notebookTemplate: String, colorScreen: Boolean, modifier: Modifier) {
    val look = paperLook(page.template ?: notebookTemplate)
    BoxWithConstraints(modifier.border(1.dp, frameColour())) {
        val density = LocalDensity.current
        val scale = with(density) { maxWidth.toPx() / page.width }
        val height = with(density) { (page.height * scale).toDp() }
        val drawStroke = rememberNotebookStrokeDrawer(look.dark)
        PaperTemplateSurface(page.template ?: notebookTemplate, Modifier.fillMaxWidth().height(height).clipToBounds(), tileUnitPx = scale) {
            Canvas(Modifier.fillMaxSize()) {
                page.strokes.forEach { drawScrapStroke(it, scale, colorScreen, page, look.dark, drawStroke) }
            }
            page.items.forEach { item ->
                val shape = RoundedCornerShape(2.dp)
                Text(
                    item.text,
                    Modifier
                        .offset { IntOffset((item.x * scale).roundToInt(), (item.y * scale).roundToInt()) }
                        .width(with(density) { (item.w * scale).toDp() })
                        .heightIn(max = with(density) { (max(item.h, 60f) * scale).toDp() })
                        .then(if (item.isQuote) Modifier.border(0.75.dp, Ink, shape).background(Paper, shape) else Modifier)
                        .padding(with(density) { (10f * scale).toDp() }),
                    color = if (item.isQuote) Ink else look.ink,
                    fontSize = with(density) { (30f * scale).toSp() },
                    lineHeight = with(density) { (42f * scale).toSp() },
                    fontFamily = if (item.isQuote) FontFamily.Serif else FontFamily.Default,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun NotebookChooser(state: UiState, activeId: String, dispatch: (String) -> Unit, onNew: () -> Unit, close: () -> Unit) {
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingId by remember { mutableStateOf<String?>(null) }
    val notebooks = state.studyNotebooks()
    val tablet = tabletLayout()
    val rule = ruleColour()
    val mark = if (tablet) Accent else Ink
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        notebooks.forEach { notebook ->
            val current = notebook.id == activeId
            when {
                renamingId == notebook.id -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FlatShape)
                        .then(if (tablet) Modifier.background(PaperTint) else Modifier.border(1.5.dp, Ink, FlatShape)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicTextField(
                        renameText,
                        { renameText = it.take(60) },
                        Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = Ink, fontSize = 16.sp),
                        cursorBrush = SolidColor(Ink),
                    )
                    BarButton("done", stringResource(Res.string.scrap_rename), emphasized = true) {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) dispatch("noteRename:${notebook.id}:$trimmed")
                        renamingId = null
                    }
                    BarButton("close", stringResource(Res.string.scrap_cancel)) { renamingId = null }
                }
                deletingId == notebook.id -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FlatShape).plane()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(Res.string.scrap_delete_named, notebook.title), Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    // Cancel first, as in every other delete question, so the same spot never both cancels and deletes.
                    BarButton(null, stringResource(Res.string.scrap_cancel), text = true) { deletingId = null }
                    BarButton(null, stringResource(Res.string.scrap_delete), text = true, emphasized = true) {
                        dispatch("noteDelete:${notebook.id}")
                        deletingId = null
                    }
                }
                else -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        // One line under each row; the open notebook is bold with a bar at its head.
                        .drawBehind {
                            val line = 1.dp.toPx()
                            drawRect(rule, Offset(0f, size.height - line), Size(size.width, line))
                            if (current) drawRect(mark, Offset.Zero, Size(3.dp.toPx(), size.height - line))
                        }
                        .semantics { selected = current }
                        .clickable(role = Role.Button) { dispatch("noteSelect:${notebook.id}"); close() }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
                    NotebookCoverArt("", cover.pattern, cover.color, Modifier.width(33.dp).height(44.dp))
                    Text(notebook.title, Modifier.weight(1f), color = Ink, fontSize = 17.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    BarButton("edit", stringResource(Res.string.scrap_rename)) {
                        deletingId = null
                        renamingId = notebook.id
                        renameText = notebook.title
                    }
                    if (notebooks.size > 1) {
                        BarButton("trash", stringResource(Res.string.scrap_delete)) {
                            renamingId = null
                            deletingId = notebook.id
                        }
                    }
                }
            }
        }
        NewNotebookButton("scrapbook-new-notebook", onNew)
    }
}

@Composable
private fun NewNotebookButton(tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .testTag(tag).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon("plus", Modifier.size(20.dp), InkSecondary)
        Text(stringResource(Res.string.scrap_new_notebook), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun BarButton(
    icon: String?,
    label: String,
    text: Boolean = false,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    /** What a screen reader says, where the label is only a sign. */
    spoken: String = label,
    /** A row of a menu: icon and words from the left edge, in the size list rows are written in. */
    row: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (enabled) Ink else InkTertiary
    Row(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(FlatShape)
            .then(if (emphasized) Modifier.strongWord() else Modifier)
            .semantics { contentDescription = spoken }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (row) Arrangement.spacedBy(12.dp) else Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), tint)
        if (text || icon == null) Text(label, color = tint, fontSize = if (row) 15.sp else 14.sp, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** The sheet itself, scaled to fit; everything on it is positioned in sheet units. */
@Composable
internal fun ScrapSheet(
    book: ScrapbookController, template: String, dispatch: (String) -> Unit, state: UiState,
    /** The line around the sheet; beside a book the sheet is the page itself and has none. */
    frame: Boolean = true,
    /** The menu is open over the page: nothing is written or moved, and a touch shuts the menu. */
    held: Boolean = false,
    /** The sheet stands on ground of its own above and below, and is marked off from it. */
    onGround: Boolean = false,
    /** A finger writes with the pen in hand, as the stylus does. */
    fingerWrites: Boolean = false,
    /** A touch on the page that neither writes nor picks anything opens the menu, or shuts it. */
    onMenu: () -> Unit = {},
    /** The sheet is one of a phone's pages lying one under the other: its place is given to it, and the pages move, not the sheet. */
    stacked: Boolean = false,
) {
    // Read once here: the stroke callback below is not composable, and undo in the bar has to know
    // that the pen has just written in the notebook.
    val penLink = LocalNotebookPen.current
    var boxTop by remember { mutableStateOf(0f) }
    var boxBottom by remember { mutableStateOf(0f) }
    // The sheet lies in its place as a book's page does: fitted, and in the middle of what is left over.
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned { boxTop = it.boundsInWindow().top; boxBottom = it.boundsInWindow().bottom },
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val sheetUnitsWide = book.page.width
        val sheetUnitsHigh = book.page.height
        val widthScale = with(density) { maxWidth.toPx() / sheetUnitsWide }
        val heightScale = with(density) { maxHeight.toPx() / sheetUnitsHigh }
        // A short, wide pane (the notebook under a book) would shrink the page to a stamp; there the
        // page takes the width and scrolls instead.
        val scale = if (heightScale < widthScale * SHEET_SCROLL_RATIO) widthScale else min(widthScale, heightScale)
        if (scale <= 0f) return@BoxWithConstraints
        val tall = with(density) { sheetUnitsHigh * scale > maxHeight.toPx() + 1f }
        val sheetWidth = with(density) { (sheetUnitsWide * scale).toDp() }
        val sheetHeight = with(density) { (sheetUnitsHigh * scale).toDp() }
        val latest by rememberUpdatedState(book)
        val heldNow by rememberUpdatedState(held)
        val fingerNow by rememberUpdatedState(fingerWrites)
        val menuNow by rememberUpdatedState(onMenu)
        var band by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
        var movePreview by remember { mutableStateOf<ScrapPage?>(null) }
        val page = movePreview ?: book.page
        val look = paperLook(template)
        SideEffect { book.sheetDark = look.dark }
        DisposableEffect(book) { onDispose { book.sheetBounds = null; book.penSheet = null; book.cancelDrag() } }
        // Leaving pen mode, a quote waiting for its place or typing all hand the sheet back to touch.
        val writable = book.mode == "pen" && book.pending == null && book.editing == null && !held
        LaunchedEffect(writable) { if (!writable) book.penSheet = null else book.penSheet = book.sheetBounds }
        fun unit(value: Float) = with(density) { (value * scale).toDp() }
        fun font(value: Float) = with(density) { (value * scale).toSp() }
        // While a box is being typed in, the sheet moves up just enough to keep it above the keyboard.
        val keyboard = WindowInsets.ime.getBottom(density)
        val windowHeight = windowHeightPx()
        val editingItem = book.editing?.let { id -> page.items.firstOrNull { it.id == id } }
        val sheetTop = if (tall) 0f else with(density) { (maxHeight.toPx() - sheetUnitsHigh * scale) / 2f }
        val lift = if (!stacked && keyboard > 0 && editingItem != null && windowHeight > 0) {
            val itemBottom = boxTop + sheetTop + (editingItem.y + editingItem.h) * scale + with(density) { 24.dp.toPx() }
            // What is left of the sheet's own place ends above the keyboard, and where the page
            // has a line or another page under it, above that: the box is kept clear of both.
            val floor = minOf((windowHeight - keyboard).toFloat(), if (boxBottom > 0f) boxBottom else Float.MAX_VALUE)
            (itemBottom - floor).coerceAtLeast(0f)
        } else 0f
        val drawStroke = rememberNotebookStrokeDrawer(look.dark)
        Box(
            if (tall) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier,
            contentAlignment = Alignment.TopCenter,
        ) {
            PaperTemplateSurface(
                template,
                tileUnitPx = scale,
                modifier = Modifier.graphicsLayer { translationY = -lift }.size(sheetWidth, sheetHeight)
                    .then(if (frame) Modifier.border(1.dp, Ink) else Modifier).clipToBounds()
                    .testTag("scrapbook-sheet").onGloballyPositioned {
                        // What is dropped on a page half out of sight is measured from the whole page.
                        book.sheetBounds = if (stacked) it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false) else it.boundsInRoot()
                        val canWrite = book.mode == "pen" && book.pending == null && book.editing == null && !heldNow
                        val bounds = if (canWrite) it.boundsInRoot() else null
                        if (book.penSheet != bounds) book.penSheet = bounds
                    }
                    // A page turned, or a new one added, slides in; measured before it, so the pen's
                    // place on the sheet is never thrown off by the motion.
                    .then(if (stacked) Modifier else Modifier.pageTurn(book.pageIndex, "slide", rightToLeft = false))
                    .pointerInput(scale) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            // The touch is the sheet's: the page's place around it does not take it for its own.
                            down.consume()
                            val controller = latest
                            val start = down.position / scale
                            val current = controller.page
                            if (heldNow) {
                                if (waitForLift(down.id) != null) menuNow()
                                return@awaitEachGesture
                            }
                            if (controller.pending != null) {
                                // A deliberate tap on the sheet is where the waiting quote goes. A drag, or a
                                // touch right after another notebook opened, places nothing.
                                val up = waitForLift(down.id) ?: return@awaitEachGesture
                                if (controller.acceptsPlacementTap(down.uptimeMillis)) controller.place(up.x / scale, up.y / scale)
                                return@awaitEachGesture
                            }
                            when (controller.mode) {
                                "pen" -> {
                                    // Only a stylus writes here now: the finger's tap is the menu's, and its flick
                                    // turns the page. Where the device's own pen writes a hand rests on the page
                                    // meanwhile, and must not turn it.
                                    if (fingerNow || down.type != PointerType.Touch || (controller.penBarOpen && !controller.nativePen)) return@awaitEachGesture
                                    var total = Offset.Zero
                                    var endedAt = down.uptimeMillis
                                    val finished = trackDrag(down.id, onDelta = { delta ->
                                        total += delta
                                        endedAt = currentEvent.changes.firstOrNull { it.id == down.id }?.uptimeMillis ?: endedAt
                                    })
                                    if (!finished) return@awaitEachGesture
                                    if (total.getDistance() <= viewConfiguration.touchSlop) menuNow()
                                    else if (!controller.nativePen && isPageFlick(total, endedAt - down.uptimeMillis, 64.dp.toPx())) {
                                        controller.goTo(controller.pageIndex + if (total.x < 0f) 1 else -1)
                                    }
                                }
                                "text" -> {
                                    val up = waitForLift(down.id) ?: return@awaitEachGesture
                                    val at = up / scale
                                    controller.finishEditing()
                                    val hit = controller.page.itemAt(at.x, at.y)
                                    if (hit != null && !hit.isQuote) {
                                        controller.checkpoint()
                                        controller.editing = hit.id
                                    } else if (hit == null) controller.addText(at.x, at.y)
                                }
                                else -> {
                                    controller.finishEditing()
                                    val hitId = current.itemAt(start.x, start.y)?.id ?: current.strokeAt(start.x, start.y)?.id
                                    var moved = false
                                    var total = Offset.Zero
                                    val slop = viewConfiguration.touchSlop
                                    val startedAt = down.uptimeMillis
                                    var endedAt = startedAt
                                    val finished = trackDrag(down.id, onDelta = { delta ->
                                        total += delta
                                        endedAt = currentEvent.changes.firstOrNull { it.id == down.id }?.uptimeMillis ?: endedAt
                                        if (!moved && total.getDistance() > slop) {
                                            moved = true
                                            if (hitId != null) {
                                                if (hitId !in controller.selection) controller.selection = setOf(hitId)
                                            }
                                        }
                                        if (moved) {
                                            if (hitId != null) {
                                                val ids = controller.selection
                                                movePreview = current.moved(ids, total.x / scale, total.y / scale)
                                            } else band = down.position to down.position + total
                                        }
                                    })
                                    val rubber = band
                                    val movedPage = movePreview
                                    band = null
                                    movePreview = null
                                    if (!finished) return@awaitEachGesture
                                    if (!moved && hitId == null && controller.selection.isEmpty()) {
                                        // With nothing picked, a touch on an empty spot is the menu's.
                                        menuNow()
                                    } else if (!moved) {
                                        // A tap picks one thing; tapping another adds it, so a quote and its note move together.
                                        controller.selection = when {
                                            hitId == null -> emptySet()
                                            hitId in controller.selection -> controller.selection - hitId
                                            else -> controller.selection + hitId
                                        }
                                    } else if (movedPage != null) {
                                        controller.edit { movedPage }
                                    } else if (hitId == null && isPageFlick(total, endedAt - startedAt, 64.dp.toPx())) {
                                        // A quick sideways flick on an empty spot turns the page; a slower drag
                                        // draws the selection band as before.
                                        controller.goTo(controller.pageIndex + if (total.x < 0f) 1 else -1)
                                    } else if (hitId == null && rubber != null) {
                                        val (a, b) = rubber
                                        controller.selection = controller.page.idsInside(
                                            min(a.x, b.x) / scale, min(a.y, b.y) / scale,
                                            maxOf(a.x, b.x) / scale, maxOf(a.y, b.y) / scale,
                                        )
                                    }
                                }
                            }
                        }
                    },
            ) {
                // The written ink has its own layer, so the device's engine does not redraw it all while
                // something is being dragged over it.
                Canvas(Modifier.fillMaxSize()) {
                    page.strokes.forEach { drawScrapStroke(it, scale, state.color, page, look.dark, drawStroke) }
                }
                Canvas(Modifier.fillMaxSize()) {
                    page.strokes.forEach { stroke ->
                        if (stroke.id in book.selection) {
                            drawRect(look.ink, Offset(stroke.left * scale - 6f, stroke.top * scale - 6f),
                                Size((stroke.right - stroke.left) * scale + 12f, (stroke.bottom - stroke.top) * scale + 12f),
                                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                        }
                    }
                    band?.let { (a, b) ->
                        drawRect(look.ink, Offset(min(a.x, b.x), min(a.y, b.y)), Size(abs(b.x - a.x), abs(b.y - a.y)),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                    }
                }
                if (writable && (!book.nativePen || fingerWrites)) androidx.compose.runtime.key(book.notebookId, book.pageIndex) {
                    val tool = state.notebookTool()
                    val width = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
                    val color = state.s("r.pen.color", "#1E1D1B")
                    if (tool in notebookShapeTools) NotebookShapeSurface(
                        state, book, scale, with(density) { width.dp.toPx() } / scale, color, fingerWrites, drawStroke,
                        onStart = {
                            penLink?.wrote(PEN_ON_NOTEBOOK)
                            book.penTouches++
                        },
                    ) else NotebookInkSurface(
                        tool, notebookLiveInk(tool, color, state.color, look.dark, highlightsInGrey), width,
                        fingerOnly = book.nativePen,
                        passFingers = !fingerWrites && !book.penBarOpen,
                        onStart = {
                            penLink?.wrote(PEN_ON_NOTEBOOK)
                            book.penTouches++
                        },
                    ) { samples, erasing ->
                        book.commitPenStroke(
                            samples, tool, with(density) { width.dp.toPx() } / scale, color,
                            eraseMode = if (erasing) state.eraseModeFor(tool) else null,
                            scribbleErase = state.penScribbleErase(),
                        )
                    }
                }
                val lit = book.lit
                val litNow = io.github.zaryob.fumiha.core.ui.litStrength(lit) { if (book.lit === lit) book.lit = null }
                page.items.forEach { item ->
                    androidx.compose.runtime.key(item.id) {
                        val selected = item.id in book.selection
                        Box(
                            Modifier
                                .offset { IntOffset((item.x * scale).roundToInt(), (item.y * scale).roundToInt()) }
                                .width(unit(item.w))
                                .onSizeChanged { size ->
                                    val height = size.height / scale
                                    if (movePreview == null && abs(height - item.h) > 2f) {
                                        book.edit(remember = false) { current ->
                                            current.copy(items = current.items.map {
                                                if (it.id == item.id) it.copy(h = height).at(it.x, it.y, current.width, current.height) else it
                                            })
                                        }
                                    }
                                }
                                .then(if (item.id == lit?.id) Modifier.drawWithContent {
                                    drawContent()
                                    drawRoundRect(Color.Gray.copy(alpha = .4f * litNow), cornerRadius = CornerRadius(unit(14f).toPx()))
                                } else Modifier)
                                .testTag("scrapbook-item-${item.kind}"),
                        ) {
                            if (item.isQuote) QuoteCard(item, selected, ::unit, ::font, phone = stacked) { dispatch("scrapSource:${item.id}") }
                            else TextBox(item, selected, book, ::unit, ::font, look, phone = stacked)
                        }
                    }
                }
                book.dragPreview?.let { item ->
                    val radius = unit(14f)
                    val shape = RoundedCornerShape(radius)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    Column(
                        Modifier.offset { IntOffset((item.x * scale).roundToInt(), (item.y * scale).roundToInt()) }
                            .width(unit(item.w)).background(PaperTint, shape)
                            .drawBehind {
                                val corner = radius.toPx()
                                drawRoundRect(
                                    color = Ink,
                                    cornerRadius = CornerRadius(corner, corner),
                                    style = Stroke(width = 2.dp.toPx(), pathEffect = dash),
                                )
                            }
                            .testTag("scrapbook-drop-preview").padding(unit(20f)),
                    ) {
                        Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = font(30f),
                            lineHeight = font(42f), maxLines = 6, overflow = TextOverflow.Ellipsis)
                        val meta = listOfNotNull(
                            item.bookTitle.takeIf { it.isNotBlank() },
                            item.page.takeIf { it > 0 }?.let { stringResource(Res.string.scrap_page_short, it) },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(meta, color = InkSecondary, fontSize = font(22f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        // Where the page's place is taller than the page, a line marks the sheet's head and its
        // foot; what lies beyond them is the plain ground the sheet rests on, not paper to write on.
        if (!stacked && !frame && !tall && (onGround || maxHeight - sheetHeight > 8.dp)) {
            val edge = Ink.copy(alpha = 0.35f)
            // On ground of its own the sheet can be narrower than its place: its sides are marked too.
            val sides = onGround && maxWidth - sheetWidth > 8.dp
            Box(
                Modifier.graphicsLayer { translationY = -lift }.size(sheetWidth, sheetHeight).drawBehind {
                    drawLine(edge, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(edge, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    if (sides) {
                        drawLine(edge, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx())
                        drawLine(edge, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
                    }
                }.testTag("scrapbook-sheet-foot"),
            )
        }
    }
}

@Composable
internal fun QuoteCard(
    item: ScrapItem,
    selected: Boolean,
    unit: (Float) -> Dp,
    font: (Float) -> TextUnit,
    /** On a phone what is picked stands in a square frame of the notebook's colour. */
    phone: Boolean = false,
    openSource: () -> Unit,
) {
    val shape = if (phone && selected) RectangleShape else RoundedCornerShape(unit(ScrapMeasures.CARD_CORNER))
    val mark = if (phone) Accent else Ink
    Row(
        Modifier.fillMaxWidth().clip(shape).background(PaperLift)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) mark else HairlineStrong, shape)
            .padding(unit(ScrapMeasures.CARD_PADDING)),
        horizontalArrangement = Arrangement.spacedBy(unit(ScrapMeasures.CARD_COLUMN_GAP)),
    ) {
        Icon("drag", Modifier.padding(top = unit(ScrapMeasures.GRIP_TOP)).size(unit(ScrapMeasures.GRIP)), InkSecondary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(unit(ScrapMeasures.CARD_ROW_GAP))) {
            Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = font(ScrapMeasures.TEXT), lineHeight = font(ScrapMeasures.TEXT_LINE))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Row(
                Modifier.fillMaxWidth().clip(ControlShape).testTag("scrapbook-source")
                    // Picked on a phone, the whole card is held to be moved; the bar below opens its book.
                    .then(if (phone && selected) Modifier else Modifier.clickable(role = Role.Button, onClick = openSource)).padding(vertical = unit(ScrapMeasures.SOURCE_PADDING)),
                horizontalArrangement = Arrangement.spacedBy(unit(ScrapMeasures.SOURCE_GAP)),
            ) {
                Text(item.bookTitle.ifBlank { stringResource(Res.string.scrap_source) }, Modifier.weight(1f),
                    color = InkSecondary, fontSize = font(ScrapMeasures.SOURCE), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val pageBadge = item.pageLabel.ifBlank { if (item.page > 0) stringResource(Res.string.scrap_page_short, item.page) else "" }
                if (pageBadge.isNotEmpty()) {
                    Text(pageBadge, color = InkSecondary, fontSize = font(ScrapMeasures.SOURCE), maxLines = 1, softWrap = false)
                }
                Text("↗", color = InkSecondary, fontSize = font(ScrapMeasures.SOURCE), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
internal fun TextBox(
    item: ScrapItem,
    selected: Boolean,
    book: ScrapbookController,
    unit: (Float) -> Dp,
    font: (Float) -> TextUnit,
    /** The look of the page the box lies on. */
    look: Look,
    /** On a phone a picked box has a frame of the notebook's colour, and typing is done over the page, in letters of a size to read. */
    phone: Boolean = false,
) {
    val editing = book.editing == item.id
    val style = TextStyle(color = if (editing && tabletLayout()) Ink else look.ink, fontSize = font(ScrapMeasures.TEXT), lineHeight = font(ScrapMeasures.TEXT_LINE))
    val frame = when {
        phone -> if (selected && !editing) Modifier.background(look.paper).border(2.5.dp, Accent) else Modifier
        editing -> if (tabletLayout()) Modifier.raisedBox(shape = ControlShape) else Modifier.border(1.5.dp, look.ink, ControlShape)
        selected -> Modifier.border(2.5.dp, look.ink, ControlShape)
        else -> Modifier
    }
    Box(Modifier.fillMaxWidth().then(frame).padding(unit(ScrapMeasures.BOX_PADDING))) {
        if (editing && !phone) {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            var focused by remember { mutableStateOf(false) }
            LaunchedEffect(item.id) { focus.requestFocus(); keyboard?.show() }
            BasicTextField(
                item.text,
                { value ->
                    book.edit(remember = false) { current ->
                        current.copy(items = current.items.map { if (it.id == item.id) it.copy(text = value.take(2_000)) else it })
                    }
                },
                Modifier.fillMaxWidth().focusRequester(focus).testTag("scrapbook-text-field").onFocusChanged { change ->
                    if (change.isFocused) focused = true else if (focused && book.editing == item.id) book.finishEditing()
                },
                textStyle = style,
                cursorBrush = SolidColor(style.color),
            )
        } else {
            Text(item.text, style = style)
        }
    }
}

/** Follows one pointer until it lifts; false if the gesture was taken away. */
private suspend fun AwaitPointerEventScope.trackDrag(
    id: PointerId,
    onDelta: (Offset) -> Unit = {},
    onMove: (Offset) -> Unit = {},
): Boolean {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        val change = event.changes.firstOrNull { it.id == id } ?: return false
        if (change.isConsumed) return false
        if (!change.pressed) return !change.isConsumed
        val delta = change.positionChange()
        if (delta != Offset.Zero) {
            onDelta(delta)
            onMove(change.position)
            change.consume()
        }
    }
}

/** Waits for the pointer to lift without having wandered; null if it moved away or was cancelled. */
private suspend fun AwaitPointerEventScope.waitForLift(
    id: PointerId,
): Offset? {
    var travelled = 0f
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        val change = event.changes.firstOrNull { it.id == id } ?: return null
        travelled += change.positionChange().getDistance()
        if (!change.pressed) return change.position.takeIf { !change.isConsumed && travelled <= viewConfiguration.touchSlop * 3 }
    }
}

/** The notebook's bars are flat, as the library's and the reader's are: square corners and full-ink lines. */
private val FlatShape = RectangleShape

// Below this height-to-width share of the fitted size the page stops shrinking and scrolls.
private const val SHEET_SCROLL_RATIO = 0.6f

/** A quick, mostly sideways move: a page turn rather than the start of a selection band. */
fun isPageFlick(total: Offset, durationMs: Long, minDistance: Float): Boolean =
    durationMs in 0..PAGE_FLICK_MS && abs(total.x) >= minDistance && abs(total.x) > abs(total.y) * 2f

private const val PAGE_FLICK_MS = 300L

/**
 * What a window of its own shows before it knows which notebook it has, and what a restored window
 * shows when its notebook was deleted. Only notebooks that still exist are offered.
 */
@Composable
fun NotebookWindowChooser(state: UiState, modifier: Modifier, onPick: (String) -> Unit) {
    val notebooks = state.studyNotebooks().sortedByDescending { it.updatedAt }
    Column(
        modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp).testTag("notebook-window-chooser"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(Res.string.scrap_window_choose),
            color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
            modifier = Modifier.testTag("notebook-window-choose-title"),
        )
        if (notebooks.isEmpty()) {
            Text(stringResource(Res.string.scrap_window_none), color = Ink, fontSize = 15.sp)
            return@Column
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
            notebooks.forEach { notebook ->
                Column(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { onPick(notebook.id) }
                        .border(1.dp, frameColour())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        notebook.title.ifEmpty { stringResource(Res.string.scrap_notebook) },
                        color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (notebook.count > 0) Text("${notebook.count}", color = InkSecondary, fontSize = 13.sp)
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/**
 * What the main window shows in the notebook's place when the person asks for a notebook another
 * window holds. A second writer here would lose strokes, so this one writes nothing; it says where
 * the notebook is and offers the way to it, the way back, and the way to take it back.
 */
@Composable
private fun NotebookElsewherePane(state: UiState, placement: String, modifier: Modifier, dispatch: (String) -> Unit) {
    val title = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }?.title
        ?: stringResource(Res.string.scrap_notebook)
    Column(modifier.fillMaxSize().background(Paper).testTag("scrapbook-elsewhere")) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (placement) {
                "overlay" -> BarButton("back", stringResource(Res.string.scrap_back_to_book)) { dispatch("scrapClose") }
                else -> BarButton("back", stringResource(Res.string.scrap_back)) { dispatch("back") }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 440.dp).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(Res.string.scrap_open_elsewhere), color = InkSecondary, fontSize = 15.sp,
                    textAlign = TextAlign.Center)
                BarButton(null, stringResource(Res.string.scrap_show_window), text = true,
                    modifier = Modifier.testTag("scrapbook-show-window")) { dispatch("notebookShowWindow") }
                BarButton(null, stringResource(Res.string.scrap_bring_back), text = true, emphasized = true,
                    modifier = Modifier.testTag("scrapbook-bring-back")) { dispatch("notebookBringBack") }
            }
        }
    }
}
