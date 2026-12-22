package io.github.zaryob.fumiha.reader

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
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
import androidx.compose.ui.text.style.TextDecoration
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
import io.github.zaryob.fumiha.state.notebookInkColor
import io.github.zaryob.fumiha.state.penToolWidth
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The notebook as a free page: quotes, typed text and handwriting sit wherever they were put.
 * [placement] is "full" as its own screen, "split" beside the book, "overlay" over the reader, or
 * "window" for a notebook that has a window of its own: there it has no way out and no other
 * notebook to switch to, because the window's owner holds this one notebook until it is released.
 * [canOpenWindow] adds "Open in a New Window" to the More menu where the system makes windows.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScrapbookPane(
    host: NotebookHost,
    state: UiState,
    placement: String,
    modifier: Modifier,
    dispatch: (String) -> Unit,
    canOpenWindow: Boolean = false,
) {
    if (placement == "source") {
        ScrapbookSourcePane(host, state, modifier, dispatch)
        return
    }
    if (placement == "pen") {
        NotebookSharedPen(host, state, modifier, dispatch)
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
    val notebooks = state.studyNotebooks()
    val active = notebooks.firstOrNull { it.id == book.notebookId } ?: notebooks.firstOrNull { it.id == state.s("notes.active") }
    var choosing by remember { mutableStateOf(false) }
    var highlights by remember { mutableStateOf(false) }
    var layoutMenu by remember { mutableStateOf(false) }
    var moreMenu by remember(book.notebookId) { mutableStateOf(false) }
    var creatingNotebook by remember { mutableStateOf(false) }
    var pickingTemplate by remember(book.notebookId) { mutableStateOf(false) }
    var pageMenu by remember(book.notebookId) { mutableStateOf(false) }
    var pagesOverview by remember(book.notebookId) { mutableStateOf(false) }
    // While the notebook list is open no touch on the page places a waiting quote, nor just after.
    LaunchedEffect(choosing) {
        book.placementHoldUntil = if (choosing) Long.MAX_VALUE
        else currentUptimeMillis() + ScrapbookController.PLACEMENT_HOLD_MS
    }
    DisposableEffect(book) { onDispose { book.finishEditing(); book.flush() } }
    // Beside a book the notebook's bar is the one pen menu: it tells the page when its pen is
    // picked, and remembers the order the two were written in so undo goes back through both.
    val penLink = LocalNotebookPen.current
    val besideBook = placement == "split"
    LaunchedEffect(penLink, besideBook, book.loaded, book.mode, pagesOverview) {
        if (penLink == null) return@LaunchedEffect
        penLink.penPicked = besideBook && book.loaded && book.mode == "pen" && !pagesOverview
    }
    DisposableEffect(penLink, besideBook) {
        onDispose { if (besideBook) penLink?.penPicked = false }
    }
    val notebookTemplate = active?.template ?: state.noteTemplate()
    // The choosers take the page's place, so the pen engine lets go of the sheet underneath.
    if (creatingNotebook || pickingTemplate) {
        val paneModifier = if (placement == "split") modifier.registerOverlayBounds("splitPane") else modifier
        val requestImport: ((String) -> Unit) -> Unit = { onImported -> host.requestCustomTemplateImport(onImported) }
        if (creatingNotebook) {
            NewNotebookCreatorPane(host, state, requestImport, onCancel = { creatingNotebook = false },
                onCreated = { creatingNotebook = false }, modifier = paneModifier)
        } else {
            NotebookTemplatePickerPane(host, book.page.template, notebookTemplate, requestImport,
                onClose = { pickingTemplate = false }, modifier = paneModifier)
        }
        return
    }
    // Beside a book the notebook's page is the book page's twin: no heading, no row of tools and no
    // frame, only the sheet and, under it, the notebook's half of the status line. The pen, Select
    // and Text are on the one pen bar; what else the old heading held opens from the notebook's name.
    if (placement == "split") {
        DisposableEffect(book) { onDispose { book.penBarOpen = false } }
        val above = with(LocalDensity.current) { PaneStatusHeight.roundToPx() }
        // Drawn narrow, the pane keeps the notebook's name in sight by giving the page arrows less room.
        var paneWidth by remember { mutableStateOf(0) }
        val narrow = with(LocalDensity.current) { paneWidth.toDp() } < 340.dp
        val step = if (narrow) Modifier.width(36.dp) else Modifier
        Column(
            modifier.registerOverlayBounds("splitPane").background(PaperLift).consumeBackgroundTaps().clipToBounds()
                .onSizeChanged { paneWidth = it.width }.testTag("scrapbook"),
        ) {
            val pending = book.pending
            // A quote waiting to be placed says so over the sheet's head: nothing else is done until it has a place.
            if (pending != null) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp).testTag("scrapbook-placing"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(Res.string.scrap_place_hint), Modifier.weight(1f), color = Ink, fontSize = 14.sp, maxLines = 2)
                    BarButton(null, stringResource(Res.string.scrap_place_here), text = true, emphasized = true, enabled = book.loaded,
                        modifier = Modifier.testTag("scrapbook-place-here")) { book.placeAuto() }
                    BarButton(null, stringResource(Res.string.scrap_cancel), text = true) { book.pending = null }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when {
                    // Takes the sheet's place, so the pen engine lets go of it while the pages are shown.
                    book.loaded && pagesOverview -> PagesOverview(host, book, notebookTemplate, state.color) { index ->
                        pagesOverview = false
                        book.goTo(index)
                    }
                    book.loaded -> ScrapSheet(book, book.page.template ?: notebookTemplate, dispatch, state, hang = true, frame = false, fillWidth = true)
                    else -> Text(stringResource(Res.string.scrap_loading), Modifier.padding(24.dp), color = InkSecondary)
                }
            }
            PaneStatus(state, Modifier.testTag("scrapbook-status"), corner = roundCornerRoom(), sidePadding = 6.dp, ground = PaperLift) {
                Box(Modifier.weight(1f)) {
                    Row(
                        Modifier.heightIn(min = PaneStatusHeight).testTag("scrapbook-title")
                            .clickable(role = Role.Button, interactionSource = null, indication = null) {
                                pageMenu = false
                                choosing = !choosing
                            }
                            .padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            active?.title ?: stringResource(Res.string.scrap_notebook),
                            Modifier.weight(1f, fill = false),
                            color = state.pageInkColor(), fontSize = 13.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        )
                        Text(if (choosing) "⌃" else "⌄", color = state.pageInkColor(), fontSize = 13.sp)
                    }
                    if (choosing) {
                        NotebookPopup(
                            alignment = Alignment.BottomStart,
                            offset = IntOffset(0, -above),
                            onDismissRequest = { choosing = false },
                        ) {
                            Column(
                                Modifier.width(360.dp).heightIn(max = 620.dp).background(Paper).border(1.5.dp, Ink)
                                    .testTag("scrapbook-name-menu"),
                            ) {
                                Box(Modifier.weight(1f, fill = false)) {
                                    NotebookChooser(state, book.notebookId, dispatch, onNew = {
                                        book.finishEditing()
                                        choosing = false
                                        creatingNotebook = true
                                    }) { choosing = false }
                                }
                                Box(Modifier.fillMaxWidth().height(1.5.dp).background(Ink))
                                Column(Modifier.padding(horizontal = 16.dp)) {
                                    SheetRow(stringResource(Res.string.scrap_paper_template), tag = "scrapbook-template-button") {
                                        if (book.loaded) { choosing = false; pickingTemplate = true }
                                    }
                                    SheetRow(stringResource(Res.string.scrap_highlights), chosen = state.b("r.scrap.highlights")) {
                                        choosing = false
                                        dispatch("scrapHighlights")
                                    }
                                    if (canOpenWindow) {
                                        SheetRow(stringResource(Res.string.scrap_open_window), tag = "scrapbook-open-window") {
                                            choosing = false
                                            dispatch("notebookOpenWindow")
                                        }
                                    }
                                    SheetRow(stringResource(Res.string.scrap_export), last = true) { choosing = false; dispatch("exportStudyNote") }
                                }
                            }
                        }
                    }
                }
                BarButton("left", stringResource(Res.string.scrap_previous_page), enabled = book.pageIndex > 0, modifier = step) {
                    book.finishEditing(); book.goTo(book.pageIndex - 1)
                }
                // The page number opens what can be done with the page: copy, move, delete, or see them all.
                val actionsLabel = stringResource(Res.string.scrap_page_actions)
                Box {
                    Text("${book.pageIndex + 1} / ${book.pages.size.coerceAtLeast(1)}",
                        Modifier.heightIn(min = PaneStatusHeight).widthIn(min = if (narrow) 36.dp else 44.dp).testTag("scrapbook-page")
                            .semantics { contentDescription = actionsLabel }
                            .clickable(enabled = book.loaded, role = Role.Button, interactionSource = null, indication = null) {
                                book.finishEditing()
                                choosing = false
                                pageMenu = !pageMenu
                            }
                            .wrapContentHeight(Alignment.CenterVertically),
                        color = state.pageInkColor(), fontSize = 13.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                    if (pageMenu) {
                        NotebookPopup(
                            alignment = Alignment.BottomCenter,
                            offset = IntOffset(0, -above),
                            onDismissRequest = { pageMenu = false },
                        ) {
                            PageMenu(book, overviewOpen = pagesOverview, onOverview = {
                                pageMenu = false
                                pagesOverview = !pagesOverview
                            }) { pageMenu = false }
                        }
                    }
                }
                BarButton("right", stringResource(Res.string.scrap_next_page), enabled = book.pageIndex < book.pages.lastIndex, modifier = step) {
                    book.finishEditing(); book.goTo(book.pageIndex + 1)
                }
                BarButton("plus", stringResource(Res.string.scrap_add_page), modifier = step.testTag("scrapbook-add-page")) {
                    book.finishEditing(); book.addPage(); pagesOverview = false
                }
            }
        }
        return
    }
    // No keyboard padding here: it would shrink and move the whole sheet each time the keyboard
    // opens. The sheet lifts the box being typed in clear of the keyboard instead.
    BoxWithConstraints(modifier.background(Paper).consumeBackgroundTaps().testTag("scrapbook")) {
        val sideBySide = maxWidth >= 560.dp
        // One bar where title and tools fit side by side, which leaves the sheet more room; two where
        // the notebook shares the screen with a book.
        // On a phone's side the second bar took a third of the sheet, so there the title gives way sooner.
        val oneBar = maxWidth >= (if (highlights) 1160.dp else if (maxHeight < 480.dp) 560.dp else 680.dp)
        if (highlights && !sideBySide) {
            ScrapbookHighlights(host, state, Modifier.fillMaxSize(), allowDrag = false, onClose = { highlights = false },
                onPick = { highlights = false })
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxSize()) {
            if (highlights) {
                ScrapbookHighlights(host, state, Modifier.weight(.42f).fillMaxHeight(), allowDrag = true,
                    onClose = { highlights = false }, onPick = {})
                Box(Modifier.width(1.dp).fillMaxHeight().background(Ink))
            }
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (placement == "split") Modifier.registerOverlayBounds("splitPane").border(1.dp, Ink) else Modifier),
            ) {
                val tools: @Composable () -> Unit = {
                    ModeButton("select", stringResource(Res.string.scrap_select), "select", book)
                    ModeButton("pen", stringResource(Res.string.scrap_pen), "pen", book)
                    ModeButton("keyboard", stringResource(Res.string.scrap_text), "text", book)
                }
                val steps: @Composable () -> Unit = {
                    if (book.selection.isNotEmpty()) BarButton(null, stringResource(Res.string.scrap_delete), emphasized = true) { book.deleteSelection() }
                    // With the pen in hand the pen bar beside the page has undo and redo; a second pair here was one too many.
                    else if (book.mode != "pen" || pagesOverview) {
                        BarButton("undo", stringResource(Res.string.scrap_undo), enabled = book.canUndo) { book.finishEditing(); book.undo() }
                        BarButton("redo", stringResource(Res.string.scrap_redo), enabled = book.canRedo,
                            modifier = Modifier.testTag("scrapbook-redo")) { book.finishEditing(); book.redo() }
                    }
                }
                val pending = book.pending
                // Where you are, a way to another notebook, and out; what is used now and then waits behind ···.
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (placement) {
                        "overlay" -> BarButton("back", stringResource(Res.string.scrap_back_to_book)) { dispatch("scrapClose") }
                        "full" -> BarButton("back", stringResource(Res.string.scrap_back)) { dispatch("back") }
                        // A window of its own closes with the system's window control, not with a
                        // button of ours; there is no other notebook to go to in it either.
                        "window" -> Unit
                    }
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).testTag("scrapbook-title")
                            .then(
                                if (placement == "window") Modifier
                                else Modifier.clickable(role = Role.Button) { layoutMenu = false; moreMenu = false; choosing = !choosing }
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            active?.title ?: stringResource(Res.string.scrap_notebook),
                            color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (placement != "window") Text(if (choosing) "⌃" else "⌄", color = Ink, fontSize = 18.sp)
                    }
                    if (oneBar && pending == null) {
                        tools()
                        // The same room whether undo and redo show here or not, so the tools stay where they are.
                        Row(Modifier.width(112.dp), horizontalArrangement = Arrangement.End) { steps() }
                    }
                    BarButton(null, "···", spoken = stringResource(Res.string.scrap_more), emphasized = moreMenu, modifier = Modifier.testTag("scrapbook-more")) {
                        book.finishEditing()
                        choosing = false
                        layoutMenu = false
                        moreMenu = !moreMenu
                    }
                    if (placement == "split") BarButton("close", stringResource(Res.string.scrap_close)) { dispatch("split:text") }
                }
                if (moreMenu) {
                    val below = with(LocalDensity.current) { NOTEBOOK_HEADER_HEIGHT.roundToPx() }
                    NotebookPopup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, below),
                        onDismissRequest = { moreMenu = false },
                    ) {
                        Column(Modifier.width(300.dp).background(Paper).border(1.5.dp, Ink).padding(horizontal = 16.dp, vertical = 4.dp).testTag("scrapbook-more-menu")) {
                            if (placement != "split") SheetRow(stringResource(Res.string.scrap_highlights), chosen = highlights) { moreMenu = false; highlights = !highlights }
                            SheetRow(stringResource(Res.string.scrap_paper_template), tag = "scrapbook-template-button") {
                                if (book.loaded) { moreMenu = false; pickingTemplate = true }
                            }
                            if (placement == "split") {
                                SheetRow(stringResource(Res.string.scrap_layout)) { moreMenu = false; layoutMenu = true }
                                SheetRow(stringResource(Res.string.scrap_full_screen)) { moreMenu = false; dispatch("notebookOpen") }
                            }
                            // Only where the system makes windows and the notebook already has a
                            // page to show: a window on its own is not offered from inside one.
                            if (canOpenWindow && placement != "window") {
                                SheetRow(stringResource(Res.string.scrap_open_window), tag = "scrapbook-open-window") {
                                    moreMenu = false
                                    dispatch("notebookOpenWindow")
                                }
                            }
                            SheetRow(stringResource(Res.string.scrap_export), last = true) { moreMenu = false; dispatch("exportStudyNote") }
                        }
                    }
                }
                if (placement == "split" && layoutMenu && !choosing) {
                    val style = state.s("r.splitStyle", "h")
                    val ratio = splitStopOf(state.s("r.splitRatio", "50"))
                    val swapped = state.b("r.splitSwap")
                    // Opens over the page, as the notebook list does, so the page keeps its size and place.
                    val below = with(LocalDensity.current) { NOTEBOOK_HEADER_HEIGHT.roundToPx() }
                    NotebookPopup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, below),
                        onDismissRequest = { layoutMenu = false },
                    ) {
                        FlowRow(
                            Modifier.widthIn(max = 340.dp).background(Paper).border(1.5.dp, Ink).padding(10.dp).testTag("scrapbook-layout-menu"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BarButton(null, stringResource(Res.string.scrap_side_by_side), text = true, emphasized = style == "h") {
                                dispatch("set:r.splitStyle:h")
                            }
                            BarButton(null, stringResource(Res.string.scrap_stacked), text = true, emphasized = style == "v") {
                                dispatch("set:r.splitStyle:v")
                            }
                            SplitStop.entries.forEach { stop ->
                                val label = when (stop) {
                                    SplitStop.Even -> "50/50"
                                    SplitStop.BookSixty -> "60/40"
                                    SplitStop.BookSeventy -> "70/30"
                                }
                                BarButton(null, label, text = true, emphasized = ratio == stop) {
                                    dispatch("set:r.splitRatio:${stop.storedValue}")
                                }
                            }
                            BarButton("swap", stringResource(Res.string.scrap_swap_sides), text = true, emphasized = swapped) {
                                dispatch("tog:r.splitSwap")
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
                // The notebook list opens over the page instead of replacing it, so the page keeps its place.
                if (choosing) {
                    val below = with(LocalDensity.current) { NOTEBOOK_HEADER_HEIGHT.roundToPx() }
                    NotebookPopup(
                        offset = IntOffset(0, below),
                        onDismissRequest = { choosing = false },
                    ) {
                        Box(
                            Modifier
                                .padding(start = 12.dp, top = 4.dp)
                                .widthIn(max = 560.dp)
                                .heightIn(max = 560.dp)
                                .background(Paper)
                                .border(1.5.dp, Ink),
                        ) {
                            NotebookChooser(state, book.notebookId, dispatch, onNew = {
                                book.finishEditing()
                                choosing = false
                                creatingNotebook = true
                            }) { choosing = false }
                        }
                    }
                }
                // A quote waiting to be placed takes the tools' row: nothing else is done until it has a place.
                if (pending != null) {
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 14.dp).testTag("scrapbook-placing"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(stringResource(Res.string.scrap_place_hint), Modifier.weight(1f), color = Ink, fontSize = 14.sp, maxLines = 2)
                        // The quote stays waiting while another notebook is chosen; it goes where it is placed.
                        if (notebooks.size > 1 && placement != "split") {
                            BarButton(null, stringResource(Res.string.scrap_other_notebook), text = true,
                                modifier = Modifier.testTag("scrapbook-placing-switch")) {
                                layoutMenu = false
                                choosing = true
                            }
                        }
                        BarButton(null, stringResource(Res.string.scrap_place_here), text = true, emphasized = true, enabled = book.loaded,
                            modifier = Modifier.testTag("scrapbook-place-here")) { book.placeAuto() }
                        BarButton(null, stringResource(Res.string.scrap_cancel), text = true) { book.pending = null }
                    }
                } else if (!oneBar) {
                    Row(
                        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tools()
                        Spacer(Modifier.weight(1f))
                        steps()
                    }
                }
                if (pending != null || !oneBar) Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
                // Beside a book the sheet hangs from the bar, its top level with the book's, not adrift in the middle.
                // On its own screen the sheet leaves the pen bar its place at the left, whether the pen is out or not:
                // a sheet that moved aside for it would be drawn again each time the pen is picked up.
                val penRoom = if (placement != "split" && oneBar) 64.dp else 0.dp
                Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = if (placement == "split") Alignment.TopCenter else Alignment.Center) {
                    if (book.loaded && pagesOverview) {
                        // Takes the sheet's place, so the pen engine lets go of it while the pages are shown.
                        PagesOverview(host, book, notebookTemplate, state.color) { index ->
                            pagesOverview = false
                            book.goTo(index)
                        }
                    } else if (book.loaded) Box(Modifier.padding(start = penRoom)) {
                        ScrapSheet(book, book.page.template ?: notebookTemplate, dispatch, state, hang = placement == "split")
                    } else {
                        Text(stringResource(Res.string.scrap_loading), color = InkSecondary)
                    }
                    // In pen mode the reader's pen bar stands at the left: the same three pens and eraser.
                    if (book.loaded && book.mode == "pen" && !pagesOverview) {
                        // Beside a book, undo and redo go through the strokes in the order they were
                        // made, whichever of the two they are on.
                        val shared = penLink?.takeIf { placement == "split" }
                        val pageInkPath = "r.ink.${state.i("r.book")}:${state.inkSheet()}"
                        val pageCanUndo = if (state.catalog != null) {
                            state.b("r.inkHistory.$pageInkPath.undo")
                        } else {
                            state.canUndoInk() || state.ink().isNotEmpty()
                        }
                        val pageCanRedo = if (state.catalog != null) {
                            state.b("r.inkHistory.$pageInkPath.redo")
                        } else {
                            state.canRedoInk()
                        }
                        val undoOn = shared?.undoSurface(pageCanUndo, book.canUndo)
                        val redoOn = shared?.redoSurface(pageCanRedo, book.canRedo)
                        val inOrder: (String) -> Unit = { action ->
                            if (undoOn != null && action == sharedUndoAction(undoOn)) shared.undid(undoOn)
                            if (redoOn != null && action == sharedRedoAction(redoOn)) shared.redid(redoOn)
                            dispatch(action)
                        }
                        CompositionLocalProvider(LocalDispatch provides inOrder) {
                            NotePenBar(
                                state, vertical = true,
                                canUndo = if (shared != null) undoOn != null else book.canUndo,
                                undoAction = sharedUndoAction(undoOn),
                                canRedo = if (shared != null) redoOn != null else book.canRedo,
                                redoAction = sharedRedoAction(redoOn),
                                hasInk = book.page.strokes.isNotEmpty(), clearAction = "scrapClearInk",
                                // Beside a book the sheet fills the pane's width, so the bar stands low, off the lines written first.
                                modifier = Modifier.align(if (placement == "split") Alignment.BottomStart else Alignment.TopStart), rise = placement == "split",
                                foldOn = book.penTouches,
                                onPanelChanged = { book.penPanel = it },
                            )
                        }
                    }
                }
                // Pages.
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
                Row(
                    Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        BarButton("left", stringResource(Res.string.scrap_previous_page), enabled = book.pageIndex > 0) { book.finishEditing(); book.goTo(book.pageIndex - 1) }
                        // The page number opens what can be done with the page: copy, move, delete, or see them all.
                        val actionsLabel = stringResource(Res.string.scrap_page_actions)
                        Box {
                            Text("${book.pageIndex + 1} / ${book.pages.size.coerceAtLeast(1)}",
                                Modifier.heightIn(min = 48.dp).widthIn(min = 64.dp).testTag("scrapbook-page")
                                    .semantics { contentDescription = actionsLabel }
                                    .clickable(enabled = book.loaded, role = Role.Button) {
                                        book.finishEditing()
                                        choosing = false
                                        layoutMenu = false
                                        pageMenu = !pageMenu
                                    }
                                    .wrapContentHeight(Alignment.CenterVertically),
                                color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline,
                                textAlign = TextAlign.Center)
                            if (pageMenu) {
                                val above = with(LocalDensity.current) { 56.dp.roundToPx() }
                                NotebookPopup(
                                    alignment = Alignment.BottomCenter,
                                    offset = IntOffset(0, -above),
                                    onDismissRequest = { pageMenu = false },
                                ) {
                                    PageMenu(book, overviewOpen = pagesOverview, onOverview = {
                                        pageMenu = false
                                        pagesOverview = !pagesOverview
                                    }) { pageMenu = false }
                                }
                            }
                        }
                        BarButton("right", stringResource(Res.string.scrap_next_page), enabled = book.pageIndex < book.pages.lastIndex) { book.finishEditing(); book.goTo(book.pageIndex + 1) }
                    }
                    BarButton("plus", stringResource(Res.string.scrap_add_page), text = true) { book.finishEditing(); book.addPage(); pagesOverview = false }
                }
            }
        }
    }
}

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

/**
 * The one pen for a book and the notebook beside it: the round button in its usual corner, and the
 * bar it opens. Select and Text stand at the bar's head with their names, so typing is never out
 * of reach; the pens after them write on the notebook and on the book alike.
 */
@Composable
private fun NotebookSharedPen(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val book = host.scrapbook
    if (!book.loaded || state.b("notes.elsewhere")) return
    val penLink = LocalNotebookPen.current
    val right = state.fabSide() == "right"
    val phone = LocalWindowLayout.current.isSmallScreen
    fun take(mode: String) {
        book.finishEditing()
        if (mode != "select") book.selection = emptySet()
        book.mode = mode
    }
    BoxWithConstraints(modifier) {
        // The button keeps the place the reader's own pen button has; its bar opens above it, or
        // below it when the button stands in the upper half.
        val buttonHeight = PenButtonHeight
        val buttonTop = (maxHeight - buttonHeight).coerceAtLeast(0.dp) * state.fabY().toFloat()
        val upper = state.fabY() < .5
        val side = if (right) Alignment.End else Alignment.Start
        // On a phone the bar lies along the foot of the screen and takes the button's place.
        if (!(phone && book.penBarOpen)) {
            PenRoundButton(
                stringResource(Res.string.reader_pen_sphere),
                Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart).offset(y = buttonTop),
                active = book.penBarOpen || book.mode == "pen",
            ) {
                if (book.penBarOpen) book.penBarOpen = false
                else {
                    take("pen")
                    book.penBarOpen = true
                }
            }
        }
        if (!book.penBarOpen) return@BoxWithConstraints
        // Undo and redo go through the strokes in the order they were made, whichever page they are on.
        val pageInkPath = "r.ink.${state.i("r.book")}:${state.inkSheet()}"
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
        val place = when {
            phone -> Modifier.align(Alignment.BottomCenter)
            upper -> Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart)
                .padding(top = buttonTop + buttonHeight - 14.dp)
            else -> Modifier.align(if (right) Alignment.BottomEnd else Alignment.BottomStart)
                .padding(bottom = maxHeight - buttonTop - 14.dp)
        }
        CompositionLocalProvider(LocalDispatch provides inOrder) {
            NotePenBar(
                state, vertical = !phone,
                canUndo = if (penLink != null) undoOn != null else book.canUndo,
                undoAction = sharedUndoAction(undoOn),
                canRedo = if (penLink != null) redoOn != null else book.canRedo,
                redoAction = sharedRedoAction(redoOn),
                hasInk = book.page.strokes.isNotEmpty(), clearAction = "scrapClearInk",
                modifier = place.padding(horizontal = 8.dp, vertical = if (phone) 8.dp else 0.dp),
                rise = !upper || phone,
                foldOn = book.penTouches,
                onPanelChanged = { book.penPanel = it },
                head = {
                    PenBarWordButton("select", stringResource(Res.string.scrap_select), book.mode == "select", "scrapbook-mode-select") { take("select") }
                    PenBarWordButton("keyboard", stringResource(Res.string.scrap_text), book.mode == "text", "scrapbook-mode-text") { take("text") }
                    if (book.selection.isNotEmpty()) {
                        PenBarWordButton("trash", stringResource(Res.string.scrap_delete), false, "scrapbook-delete-selection") { book.deleteSelection() }
                    }
                },
                onClose = {
                    take("select")
                    book.penBarOpen = false
                },
                penInHand = book.mode == "pen",
                onTakePen = { if (book.mode != "pen") take("pen") },
                panelFirst = !phone && right,
            )
        }
    }
}

@Composable
private fun ScrapbookHighlights(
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
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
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
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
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
private fun DrawScope.drawScrapStroke(
    stroke: ScrapStroke,
    scale: Float,
    colorScreen: Boolean,
    sheet: ScrapPage,
    drawNativeStroke: DrawScope.(String, String, Float, List<InkSample>, Boolean, Float, Float) -> Unit,
) {
    if (stroke.kind.isNotEmpty()) {
        // The page's drawing gives each tip its own strength, so the stored see-through part is left out.
        val color = if (stroke.color.length == 9) "#" + stroke.color.takeLast(6) else stroke.color
        drawNativeStroke(stroke.kind, color, stroke.width, stroke.samples(), colorScreen, sheet.width, sheet.height)
        return
    }
    // Saved before notebooks kept the pen: a plain line, as it has always looked.
    val color = parsePaperInkColor(stroke.color)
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
    BoxWithConstraints(modifier.border(1.dp, Ink)) {
        val density = LocalDensity.current
        val scale = with(density) { maxWidth.toPx() / page.width }
        val height = with(density) { (page.height * scale).toDp() }
        val drawStroke = rememberNotebookStrokeDrawer()
        PaperTemplateSurface(page.template ?: notebookTemplate, Modifier.fillMaxWidth().height(height).clipToBounds(), tileUnitPx = scale) {
            Canvas(Modifier.fillMaxSize()) {
                page.strokes.forEach { drawScrapStroke(it, scale, colorScreen, page, drawStroke) }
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
                    color = Ink,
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
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        notebooks.forEach { notebook ->
            val current = notebook.id == activeId
            when {
                renamingId == notebook.id -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FlatShape)
                        .border(1.5.dp, Ink, FlatShape).padding(horizontal = 12.dp),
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
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FlatShape).background(Paper)
                        .border(1.dp, Ink, FlatShape).padding(horizontal = 14.dp),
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
                            drawRect(Ink, Offset(0f, size.height - line), Size(size.width, line))
                            if (current) drawRect(Ink, Offset.Zero, Size(3.dp.toPx(), size.height - line))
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
private fun ModeButton(icon: String, label: String, mode: String, book: ScrapbookController) =
    WordTab(label, book.mode == mode, Modifier.testTag("scrapbook-mode-$mode"), icon) {
        book.finishEditing()
        book.mode = mode
        if (mode != "select") book.selection = emptySet()
    }

/** One of a few words to choose between; the one in force is bold and underlined, as in the library's bar. */
@Composable
private fun WordTab(label: String, active: Boolean, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
            .semantics { selected = active; contentDescription = label }
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), Ink)
        Text(label, Modifier.then(if (active) Modifier.drawBehind {
            drawRect(Ink, Offset(0f, size.height + 4.dp.toPx()), Size(size.width, 2.5.dp.toPx()))
        } else Modifier), color = Ink, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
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
            .then(if (emphasized) Modifier.border(1.5.dp, Ink, FlatShape) else Modifier)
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
private fun ScrapSheet(
    book: ScrapbookController, template: String, dispatch: (String) -> Unit, state: UiState, hang: Boolean = false,
    /** The line around the sheet; beside a book the sheet is the page itself and has none. */
    frame: Boolean = true,
    /** The sheet takes the pane's whole width, as a page does, and scrolls when it is taller than the pane. */
    fillWidth: Boolean = false,
) {
    // Read once here: the stroke callback below is not composable, and undo in the bar has to know
    // that the pen has just written in the notebook.
    val penLink = LocalNotebookPen.current
    var boxTop by remember { mutableStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { boxTop = it.boundsInWindow().top }, contentAlignment = if (hang) Alignment.TopCenter else Alignment.Center) {
        val density = LocalDensity.current
        val sheetUnitsWide = book.page.width
        val sheetUnitsHigh = book.page.height
        val widthScale = with(density) { maxWidth.toPx() / sheetUnitsWide }
        val heightScale = with(density) { maxHeight.toPx() / sheetUnitsHigh }
        // A short, wide pane (the notebook under a book) would shrink the page to a stamp; there the
        // page takes the width and scrolls instead.
        val scale = if (fillWidth || heightScale < widthScale * SHEET_SCROLL_RATIO) widthScale else min(widthScale, heightScale)
        if (scale <= 0f) return@BoxWithConstraints
        val tall = with(density) { sheetUnitsHigh * scale > maxHeight.toPx() + 1f }
        val sheetWidth = with(density) { (sheetUnitsWide * scale).toDp() }
        val sheetHeight = with(density) { (sheetUnitsHigh * scale).toDp() }
        val latest by rememberUpdatedState(book)
        var band by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
        var movePreview by remember { mutableStateOf<ScrapPage?>(null) }
        val page = movePreview ?: book.page
        DisposableEffect(book) { onDispose { book.sheetBounds = null; book.penSheet = null; book.cancelDrag() } }
        // Leaving pen mode, a quote waiting for its place or typing all hand the sheet back to touch.
        val writable = book.mode == "pen" && book.pending == null && book.editing == null
        LaunchedEffect(writable) { if (!writable) book.penSheet = null else book.penSheet = book.sheetBounds }
        fun unit(value: Float) = with(density) { (value * scale).toDp() }
        fun font(value: Float) = with(density) { (value * scale).toSp() }
        // While a box is being typed in, the sheet moves up just enough to keep it above the keyboard.
        val keyboard = WindowInsets.ime.getBottom(density)
        val windowHeight = windowHeightPx()
        val editingItem = book.editing?.let { id -> page.items.firstOrNull { it.id == id } }
        val sheetTop = if (tall || hang) 0f else with(density) { (maxHeight.toPx() - sheetUnitsHigh * scale) / 2f }
        val lift = if (keyboard > 0 && editingItem != null && windowHeight > 0) {
            val itemBottom = boxTop + sheetTop + (editingItem.y + editingItem.h) * scale + with(density) { 24.dp.toPx() }
            (itemBottom - (windowHeight - keyboard)).coerceAtLeast(0f)
        } else 0f
        val drawStroke = rememberNotebookStrokeDrawer()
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
                        book.sheetBounds = it.boundsInRoot()
                        val canWrite = book.mode == "pen" && book.pending == null && book.editing == null
                        val bounds = if (canWrite) it.boundsInRoot() else null
                        if (book.penSheet != bounds) book.penSheet = bounds
                    }
                    // A page turned, or a new one added, slides in; measured before it, so the pen's
                    // place on the sheet is never thrown off by the motion.
                    .pageTurn(book.pageIndex, "slide", rightToLeft = false)
                    .pointerInput(scale) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val controller = latest
                            val start = down.position / scale
                            val current = controller.page
                            if (controller.pending != null) {
                                // A deliberate tap on the sheet is where the waiting quote goes. A drag, or a
                                // touch right after another notebook opened, places nothing.
                                val up = waitForLift(down.id) ?: return@awaitEachGesture
                                if (controller.acceptsPlacementTap(down.uptimeMillis)) controller.place(up.x / scale, up.y / scale)
                                return@awaitEachGesture
                            }
                            when (controller.mode) {
                                "pen" -> return@awaitEachGesture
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
                                    if (!moved) {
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
                    page.strokes.forEach { drawScrapStroke(it, scale, state.color, page, drawStroke) }
                }
                Canvas(Modifier.fillMaxSize()) {
                    page.strokes.forEach { stroke ->
                        if (stroke.id in book.selection) {
                            drawRect(Ink, Offset(stroke.left * scale - 6f, stroke.top * scale - 6f),
                                Size((stroke.right - stroke.left) * scale + 12f, (stroke.bottom - stroke.top) * scale + 12f),
                                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                        }
                    }
                    band?.let { (a, b) ->
                        drawRect(Ink, Offset(min(a.x, b.x), min(a.y, b.y)), Size(abs(b.x - a.x), abs(b.y - a.y)),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                    }
                }
                if (writable && !book.nativePen) androidx.compose.runtime.key(book.notebookId, book.pageIndex) {
                    val tool = state.notePenTool()
                    val width = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
                    val color = state.s("r.pen.color", "#1E1D1B")
                    NotebookInkSurface(
                        tool, parsePaperInkColor(notebookInkColor(tool, color)), width,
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
                                .testTag("scrapbook-item-${item.kind}"),
                        ) {
                            if (item.isQuote) QuoteCard(item, selected, ::unit, ::font) { dispatch("scrapSource:${item.id}") }
                            else TextBox(item, selected, book, ::unit, ::font)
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
    }
}

@Composable
private fun QuoteCard(
    item: ScrapItem,
    selected: Boolean,
    unit: (Float) -> Dp,
    font: (Float) -> TextUnit,
    openSource: () -> Unit,
) {
    val shape = RoundedCornerShape(unit(14f))
    Row(
        Modifier.fillMaxWidth().clip(shape).background(PaperLift)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Ink else HairlineStrong, shape)
            .padding(unit(18f)),
        horizontalArrangement = Arrangement.spacedBy(unit(12f)),
    ) {
        Icon("drag", Modifier.padding(top = unit(6f)).size(unit(26f)), InkSecondary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(unit(10f))) {
            Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = font(30f), lineHeight = font(42f))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Row(
                Modifier.fillMaxWidth().clip(ControlShape).testTag("scrapbook-source")
                    .clickable(role = Role.Button, onClick = openSource).padding(vertical = unit(6f)),
                horizontalArrangement = Arrangement.spacedBy(unit(8f)),
            ) {
                Text(item.bookTitle.ifBlank { stringResource(Res.string.scrap_source) }, Modifier.weight(1f),
                    color = InkSecondary, fontSize = font(22f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val pageBadge = item.pageLabel.ifBlank { if (item.page > 0) stringResource(Res.string.scrap_page_short, item.page) else "" }
                if (pageBadge.isNotEmpty()) {
                    Text(pageBadge, color = InkSecondary, fontSize = font(22f), maxLines = 1, softWrap = false)
                }
                Text("↗", color = InkSecondary, fontSize = font(22f), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun TextBox(
    item: ScrapItem,
    selected: Boolean,
    book: ScrapbookController,
    unit: (Float) -> Dp,
    font: (Float) -> TextUnit,
) {
    val editing = book.editing == item.id
    val style = TextStyle(color = Ink, fontSize = font(30f), lineHeight = font(42f))
    val frame = when {
        editing -> Modifier.border(1.5.dp, Ink, ControlShape)
        selected -> Modifier.border(2.5.dp, Ink, ControlShape)
        else -> Modifier
    }
    Box(Modifier.fillMaxWidth().then(frame).padding(unit(8f))) {
        if (editing) {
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
                cursorBrush = SolidColor(Ink),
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

// The notebook name row; the notebook list opens right under it.
/** The notebook's bars are flat, as the library's and the reader's are: square corners and full-ink lines. */
private val FlatShape = RectangleShape

private val NOTEBOOK_HEADER_HEIGHT = 60.dp

// Below this height-to-width share of the fitted size the page stops shrinking and scrolls.
private const val SHEET_SCROLL_RATIO = 0.6f

/** A quick, mostly sideways move: a page turn rather than the start of a selection band. */
fun isPageFlick(total: Offset, durationMs: Long, minDistance: Float): Boolean =
    durationMs in 0..PAGE_FLICK_MS && abs(total.x) >= minDistance && abs(total.x) > abs(total.y) * 2f

private const val PAGE_FLICK_MS = 300L

/** What can be done with the open page; a page with something on it asks before it is deleted. */
@Composable
private fun PageMenu(book: ScrapbookController, overviewOpen: Boolean, onOverview: () -> Unit, close: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    Column(
        Modifier.widthIn(min = 220.dp, max = 320.dp).background(Paper).border(1.5.dp, Ink).padding(6.dp)
            .testTag("scrapbook-page-menu"),
    ) {
        if (confirming) {
            Text(stringResource(Res.string.scrap_delete_page_confirm), Modifier.padding(10.dp), color = Ink, fontSize = 15.sp,
                fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                BarButton(null, stringResource(Res.string.scrap_cancel), text = true) { confirming = false }
                BarButton(null, stringResource(Res.string.scrap_delete), text = true, emphasized = true,
                    modifier = Modifier.testTag("scrapbook-page-delete-confirm")) {
                    book.deletePage()
                    close()
                }
            }
            return@Column
        }
        val last = book.pages.lastIndex
        BarButton("grid", stringResource(Res.string.scrap_all_pages), text = true, row = true, emphasized = overviewOpen,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-overview"), onClick = onOverview)
        BarButton("copy", stringResource(Res.string.scrap_duplicate_page), text = true, row = true,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-duplicate")) { book.duplicatePage(); close() }
        BarButton("left", stringResource(Res.string.scrap_move_page_earlier), text = true, row = true, enabled = book.pageIndex > 0,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-earlier")) { book.movePage(book.pageIndex, book.pageIndex - 1) }
        BarButton("right", stringResource(Res.string.scrap_move_page_later), text = true, row = true, enabled = book.pageIndex < last,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-later")) { book.movePage(book.pageIndex, book.pageIndex + 1) }
        BarButton("trash", stringResource(Res.string.scrap_delete_page), text = true, row = true, enabled = last > 0,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-delete")) {
            if (book.page.isEmpty) {
                book.deletePage()
                close()
            } else confirming = true
        }
    }
}

/** Every page of the open notebook in miniature; tapping one opens it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PagesOverview(
    host: NotebookHost, book: ScrapbookController, notebookTemplate: String, colorScreen: Boolean, onPick: (Int) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState()).testTag("scrapbook-pages-overview"),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 14.dp
            val columns = ((maxWidth + gap) / (PAGE_THUMB_MIN + gap)).toInt().coerceAtLeast(2)
            val cardWidth = (maxWidth - gap * (columns - 1)) / columns
            FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
                book.pages.forEachIndexed { index, page ->
                    val current = index == book.pageIndex
                    Column(
                        Modifier.width(cardWidth).clip(FlatShape)
                            .border(if (current) 2.dp else 0.dp, if (current) Ink else Color.Transparent, FlatShape)
                            .semantics { selected = current }
                            .clickable(role = Role.Button) { onPick(index) }.padding(4.dp)
                            .testTag("scrapbook-page-thumb"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ThumbnailTemplates(host) {
                            PagePreview(page, notebookTemplate, colorScreen, Modifier.fillMaxWidth())
                        }
                        Text(stringResource(Res.string.scrap_page_number, index + 1), color = if (current) Ink else InkSecondary,
                            fontSize = 13.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

private val PAGE_THUMB_MIN = 120.dp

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
            color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
            modifier = Modifier.testTag("notebook-window-choose-title"),
        )
        if (notebooks.isEmpty()) {
            Text(stringResource(Res.string.scrap_notebook), color = InkSecondary, fontSize = 15.sp)
            return@Column
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
            notebooks.forEach { notebook ->
                Column(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button) { onPick(notebook.id) }
                        .border(1.dp, Ink)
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
                Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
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
