package io.github.zaryob.fumiha

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.notebookSorts
import io.github.zaryob.fumiha.prototype.data.sortedAs
import androidx.compose.ui.platform.LocalConfiguration
import io.github.zaryob.fumiha.prototype.reader.LocalNativeStrokeRenderer
import io.github.zaryob.fumiha.prototype.reader.NativeStrokeRenderer
import io.github.zaryob.fumiha.prototype.reader.drawNotebookInk
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.parsePaperInkColor
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The notebook as a free page: quotes, typed text and handwriting sit wherever they were put.
 * [placement] is "full" as its own screen, "split" beside the book, or "overlay" over the reader.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrapbookPane(
    model: ReadingModel,
    state: UiState,
    placement: String,
    modifier: Modifier,
    dispatch: (String) -> Unit,
) {
    if (placement == "source") {
        ScrapbookSourcePane(model, state, modifier, dispatch)
        return
    }
    if (placement == "full" && state.b("notes.browse")) {
        NotebookIndex(model, state, modifier, dispatch)
        return
    }
    val book = model.scrapbook
    val notebooks = state.studyNotebooks()
    val active = notebooks.firstOrNull { it.id == book.notebookId } ?: notebooks.firstOrNull { it.id == state.s("notes.active") }
    var choosing by remember { mutableStateOf(false) }
    var highlights by remember { mutableStateOf(false) }
    var layoutMenu by remember { mutableStateOf(false) }
    var creatingNotebook by remember { mutableStateOf(false) }
    var pickingTemplate by remember(book.notebookId) { mutableStateOf(false) }
    var pageMenu by remember(book.notebookId) { mutableStateOf(false) }
    var pagesOverview by remember(book.notebookId) { mutableStateOf(false) }
    val pickCustomFile = LocalPickCustomTemplateFile.current
    // While the notebook list is open no touch on the page places a waiting quote, nor just after.
    LaunchedEffect(choosing) {
        book.placementHoldUntil = if (choosing) Long.MAX_VALUE
        else android.os.SystemClock.uptimeMillis() + ScrapbookController.PLACEMENT_HOLD_MS
    }
    DisposableEffect(book) { onDispose { book.finishEditing(); book.flush() } }
    val notebookTemplate = active?.template ?: state.noteTemplate()
    // The choosers take the page's place, so the pen engine lets go of the sheet underneath.
    if (creatingNotebook || pickingTemplate) {
        val paneModifier = if (placement == "split") modifier.registerOverlayBounds("splitPane") else modifier
        val requestImport: ((String) -> Unit) -> Unit = { onImported -> pickCustomFile?.invoke(onImported) }
        if (creatingNotebook) {
            NewNotebookCreatorPane(model, state, requestImport, onCancel = { creatingNotebook = false },
                onCreated = { creatingNotebook = false }, modifier = paneModifier)
        } else {
            NotebookTemplatePickerPane(model, book.page.template, notebookTemplate, requestImport,
                onClose = { pickingTemplate = false }, modifier = paneModifier)
        }
        return
    }
    // No keyboard padding here: it would shrink and move the whole sheet each time the keyboard
    // opens. The sheet lifts the box being typed in clear of the keyboard instead.
    BoxWithConstraints(modifier.background(Paper).consumeBackgroundTaps().testTag("scrapbook")) {
    val sideBySide = maxWidth >= 560.dp
    // Half of the screen beside a book still has room for "Seç · Kalem · Metin" written out.
    val showToolLabels = maxWidth >= (if (highlights) 760.dp else 360.dp)
    val wideTools = maxWidth >= (if (highlights) 960.dp else 600.dp)
    if (highlights && !sideBySide) {
        ScrapbookHighlights(model, state, Modifier.fillMaxSize(), allowDrag = false, onClose = { highlights = false },
            onPick = { highlights = false })
        return@BoxWithConstraints
    }
    Row(Modifier.fillMaxSize()) {
    if (highlights) {
        ScrapbookHighlights(model, state, Modifier.weight(.42f).fillMaxHeight(), allowDrag = true,
            onClose = { highlights = false }, onPick = {})
        Box(Modifier.width(1.dp).fillMaxHeight().background(Ink))
    }
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .then(if (placement == "split") Modifier.registerOverlayBounds("splitPane").border(1.dp, Ink) else Modifier),
    ) {
        // Header: where you are, a way to another notebook, and out.
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (placement) {
                "overlay" -> BarButton("back", stringResource(R.string.scrap_back_to_book)) { dispatch("scrapClose") }
                "full" -> BarButton("back", stringResource(R.string.scrap_all_notebooks)) { dispatch("notesIndex") }
            }
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(FlatShape).testTag("scrapbook-title")
                    .clickable(role = Role.Button) { layoutMenu = false; choosing = !choosing }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    active?.title ?: stringResource(R.string.scrap_notebook),
                    color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(if (choosing) "⌃" else "⌄", color = InkSecondary, fontSize = 18.sp)
            }
            when (placement) {
                "split" -> {
                    BarButton("split", stringResource(R.string.scrap_layout), emphasized = layoutMenu) {
                        choosing = false
                        layoutMenu = !layoutMenu
                    }
                    // Full screen over the book, so the way back to the page stays one tap away.
                    BarButton("expand", stringResource(R.string.scrap_full_screen)) { dispatch("notebookOpen") }
                    BarButton("close", stringResource(R.string.scrap_close)) { dispatch("split:text") }
                }
                else -> BarButton("highlighter", stringResource(R.string.scrap_highlights)) {
                    book.finishEditing()
                    choosing = false
                    highlights = !highlights
                }
            }
            BarButton("share", stringResource(R.string.scrap_export)) { dispatch("exportStudyNote") }
        }
        if (placement == "split" && layoutMenu && !choosing) {
            val style = state.s("r.splitStyle", "h")
            val ratio = state.s("r.splitRatio", "55").ifEmpty { "55" }
            val swapped = state.b("r.splitSwap")
            // Opens over the page, as the notebook list does, so the page keeps its size and place.
            val below = with(LocalDensity.current) { NOTEBOOK_HEADER_HEIGHT.roundToPx() }
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, below),
                onDismissRequest = { layoutMenu = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                FlowRow(
                    Modifier.widthIn(max = 340.dp).background(Paper).border(1.5.dp, Ink).padding(10.dp).testTag("scrapbook-layout-menu"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BarButton(null, stringResource(R.string.scrap_side_by_side), text = true, emphasized = style == "h") {
                        dispatch("set:r.splitStyle:h")
                    }
                    BarButton(null, stringResource(R.string.scrap_stacked), text = true, emphasized = style == "v") {
                        dispatch("set:r.splitStyle:v")
                    }
                    listOf("55" to "45/55", "50" to "50/50", "40" to "60/40").forEach { (key, label) ->
                        BarButton(null, label, text = true, emphasized = ratio == key) { dispatch("set:r.splitRatio:$key") }
                    }
                    BarButton("swap", stringResource(R.string.scrap_swap_sides), text = true, emphasized = swapped) {
                        dispatch("tog:r.splitSwap")
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
        // The notebook list opens over the page instead of replacing it, so the page keeps its place.
        if (choosing) {
            val below = with(LocalDensity.current) { NOTEBOOK_HEADER_HEIGHT.roundToPx() }
            androidx.compose.ui.window.Popup(
                offset = IntOffset(0, below),
                onDismissRequest = { choosing = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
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
        // Tools. A quote waiting to be placed takes the row over: nothing else is done until it has a
        // place, and a row added for it would shrink the page just as a spot on it is being chosen.
        val pending = book.pending
        if (pending != null) {
            Row(
                Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp).testTag("scrapbook-placing"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.scrap_place_hint), Modifier.weight(1f), color = Ink, fontSize = 14.sp, maxLines = 2)
                // The quote stays waiting while another notebook is chosen; it goes where it is placed.
                if (notebooks.size > 1) {
                    BarButton("notes", stringResource(R.string.scrap_other_notebook), text = true,
                        modifier = Modifier.testTag("scrapbook-placing-switch")) {
                        layoutMenu = false
                        choosing = true
                    }
                }
                BarButton(null, stringResource(R.string.scrap_place_here), text = true, emphasized = true, enabled = book.loaded,
                    modifier = Modifier.testTag("scrapbook-place-here")) { book.placeAuto() }
                BarButton(null, stringResource(R.string.scrap_cancel), text = true) { book.pending = null }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModeButton("select", stringResource(R.string.scrap_select), "select", book, showToolLabels)
                ModeButton("pen", stringResource(R.string.scrap_pen), "pen", book, showToolLabels)
                ModeButton("keyboard", stringResource(R.string.scrap_text), "text", book, showToolLabels)
                Spacer(Modifier.weight(1f))
                if (book.selection.isNotEmpty()) BarButton("trash", stringResource(R.string.scrap_delete)) { book.deleteSelection() }
                // Beside a book the row is narrow: the template keeps to its icon there so undo and redo are never squeezed out.
                BarButton("ruled", stringResource(R.string.scrap_paper_template), text = showToolLabels && wideTools, emphasized = pickingTemplate,
                    enabled = book.loaded, modifier = Modifier.testTag("scrapbook-template-button")) {
                    book.finishEditing()
                    choosing = false
                    layoutMenu = false
                    pickingTemplate = true
                }
                // With the pen in hand the pen bar beside the page has undo and redo; a second pair here was one too many.
                if (book.mode != "pen" || pagesOverview) {
                    BarButton("undo", stringResource(R.string.scrap_undo), enabled = book.canUndo) { book.finishEditing(); book.undo() }
                    BarButton("redo", stringResource(R.string.scrap_redo), enabled = book.canRedo,
                        modifier = Modifier.testTag("scrapbook-redo")) { book.finishEditing(); book.redo() }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            if (book.loaded && pagesOverview) {
                // Takes the sheet's place, so the pen engine lets go of it while the pages are shown.
                PagesOverview(model, book, notebookTemplate, state.color) { index ->
                    pagesOverview = false
                    book.goTo(index)
                }
            } else if (book.loaded) ScrapSheet(book, book.page.template ?: notebookTemplate, dispatch, state)
            else Text(stringResource(R.string.scrap_loading), color = InkSecondary)
            // In pen mode the reader's pen bar stands at the left: the same three pens and eraser.
            if (book.loaded && book.mode == "pen" && !pagesOverview) {
                io.github.zaryob.fumiha.prototype.reader.NotePenBar(
                    state, vertical = true, canUndo = book.canUndo, undoAction = "scrapUndo", canRedo = book.canRedo, redoAction = "scrapRedo",
                    hasInk = book.page.strokes.isNotEmpty(), clearAction = "scrapClearInk",
                    modifier = Modifier.align(Alignment.TopStart), foldOn = book.penTouches,
                    onPanelChanged = { book.penPanel = it },
                )
            }
        }
        // Pages.
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            Row(
                Modifier.clip(FlatShape).border(1.dp, Ink, FlatShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarButton("left", stringResource(R.string.scrap_previous_page), enabled = book.pageIndex > 0) { book.finishEditing(); book.goTo(book.pageIndex - 1) }
                // The page number opens what can be done with the page: copy, move, delete, or see them all.
                val actionsLabel = stringResource(R.string.scrap_page_actions)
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
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    if (pageMenu) {
                        val above = with(LocalDensity.current) { 56.dp.roundToPx() }
                        androidx.compose.ui.window.Popup(
                            alignment = Alignment.BottomCenter,
                            offset = IntOffset(0, -above),
                            onDismissRequest = { pageMenu = false },
                            properties = androidx.compose.ui.window.PopupProperties(focusable = true),
                        ) {
                            PageMenu(book, overviewOpen = pagesOverview, onOverview = {
                                pageMenu = false
                                pagesOverview = !pagesOverview
                            }) { pageMenu = false }
                        }
                    }
                }
                BarButton("right", stringResource(R.string.scrap_next_page), enabled = book.pageIndex < book.pages.lastIndex) { book.finishEditing(); book.goTo(book.pageIndex + 1) }
            }
            Box(Modifier.clip(FlatShape).border(1.dp, Ink, FlatShape)) {
                BarButton("plus", stringResource(R.string.scrap_add_page)) { book.finishEditing(); book.addPage(); pagesOverview = false }
            }
        }
    }
    }
    }
}

@Composable
private fun ScrapbookSourcePane(model: ReadingModel, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val highlights = state.b("r.scrap.highlights")
    Box(modifier) {
        if (highlights) {
            ScrapbookHighlights(model, state, Modifier.fillMaxSize().padding(bottom = 52.dp), allowDrag = true,
                onClose = { dispatch("scrapHighlights") }, onPick = { })
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Paper).consumeBackgroundTaps(),
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
            Row(
                Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarButton(null, stringResource(R.string.scrap_book), emphasized = !highlights) {
                    if (highlights) dispatch("scrapHighlights")
                }
                BarButton(null, stringResource(R.string.scrap_highlights), emphasized = highlights) {
                    if (!highlights) dispatch("scrapHighlights")
                }
            }
        }
    }
}

@Composable
private fun ScrapbookHighlights(
    model: ReadingModel, state: UiState, modifier: Modifier, allowDrag: Boolean, onClose: () -> Unit, onPick: () -> Unit,
) {
    val book = model.scrapbook
    val inReader = state.s("screen") == "reader"
    var allBooks by remember { mutableStateOf(!inReader) }
    var catalog by remember { mutableStateOf<List<ScrapItem>?>(null) }
    val current = model.currentScrapHighlights()
    LaunchedEffect(allBooks, current) {
        if (allBooks) catalog = model.libraryScrapHighlights()
    }
    val items = if (allBooks) catalog else current
    Column(modifier.background(Paper).consumeBackgroundTaps().pointerInput(Unit) {
        detectDragGestures { change, _ -> change.consume() }
    }) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BarButton("back", stringResource(R.string.scrap_back), onClick = onClose)
            Text(stringResource(R.string.scrap_highlights), Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
            if (inReader) {
                BarButton(null, stringResource(if (allBooks) R.string.scrap_all_books else R.string.scrap_this_book)) { allBooks = !allBooks }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
        if (items.isNullOrEmpty()) {
            Text(stringResource(if (items == null) R.string.scrap_loading else R.string.scrap_no_highlights),
                Modifier.padding(16.dp), color = InkSecondary)
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(items, key = { "${it.bookKey}/${it.id}" }) { item ->
                val pick = { model.stageScrapQuote(item.copy(id = book.newId("q"))); onPick() }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).heightIn(min = 52.dp).clickable(onClick = pick).padding(vertical = 8.dp)) {
                        Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = 17.sp,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(item.bookTitle, color = InkSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.scrap_page_short, item.page), color = InkSecondary, fontSize = 13.sp)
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
internal fun ScrapbookDragHandle(book: ScrapbookController, item: ScrapItem, onClick: () -> Unit, onDrop: () -> Unit = {}) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val clicked by rememberUpdatedState(onClick)
    val dropped by rememberUpdatedState(onDrop)
    val label = stringResource(R.string.scrap_drag_quote)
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

/**
 * Every notebook as a small picture of its latest page, laid out as the library lays out its
 * books: a heading with the count and the one action, a grid that fits the screen and turns in
 * pages rather than scrolling, and a sheet at the bottom for what can be done with a notebook.
 * Tapping a notebook opens it at that page; its ··· or a long press brings the sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotebookIndex(model: ReadingModel, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var menuId by rememberSaveable { mutableStateOf<String?>(null) }
    var shownPage by rememberSaveable { mutableStateOf(0) }
    val pickCustomFile = LocalPickCustomTemplateFile.current
    if (creating) {
        NewNotebookCreatorPane(model, state, { onImported -> pickCustomFile?.invoke(onImported) },
            onCancel = { creating = false }, onCreated = { creating = false }, modifier = modifier)
        return
    }
    val sort = state.s("notes.sort").takeIf { it in notebookSorts } ?: notebookSorts.first()
    val locale = LocalConfiguration.current.locales[0]
    val listed = state.studyNotebooks()
    val notebooks = remember(listed, sort, locale) { listed.sortedAs(sort, java.text.Collator.getInstance(locale)) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    val sortLabels = mapOf(
        "recent" to stringResource(R.string.scrap_sort_recent),
        "title" to stringResource(R.string.scrap_sort_title),
        "book" to stringResource(R.string.scrap_sort_book),
    )
    val previews = model.notebookPreviews
    val menuFor = menuId?.let { id -> notebooks.firstOrNull { it.id == id } }
    val fontScale = LocalDensity.current.fontScale
    Box(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-index")) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = INDEX_PAD, end = INDEX_PAD, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.scrap_notebooks), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif, maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text(pluralStringResource(R.plurals.scrap_notebook_count, notebooks.size, notebooks.size),
                    color = InkSecondary, fontSize = 13.sp, maxLines = 1)
                if (notebooks.size > 1) {
                    WordAction(sortLabels.getValue(sort) + " ⌄", Modifier.testTag("notebook-index-sort")
                        .semantics { contentDescription = sortLabels.getValue(sort) }) { menuId = null; sorting = true }
                }
                WordAction(stringResource(R.string.scrap_new_notebook), Modifier.testTag("notebook-index-new")) { creating = true }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = INDEX_PAD)) {
                val columns = when {
                    maxWidth < 472.dp -> 3
                    maxWidth < 912.dp -> 4
                    else -> 5
                }
                val gap = 18.dp
                // Under each page: 7 dp, a two-line 14 sp title, 3 dp and one 13 sp line, at 1.3 line height.
                val caption = (10f + (2 * 14 * 1.3f + 13 * 1.3f) * fontScale + 2f).dp.coerceAtLeast(56.dp)
                val cell = (maxWidth - gap * (columns - 1)) / columns
                val body = maxHeight - INDEX_FOOTER - 8.dp
                // No taller than a book cover in the library, so the two screens hold things of one size.
                var sheet = (cell * (SCRAP_HEIGHT / SCRAP_WIDTH)).coerceAtMost(224.dp)
                var rows = ((body + gap) / (sheet + caption + gap)).toInt()
                // A leftover strip nearly a row tall is better spent on one more row of slightly smaller pages.
                val tighter = (body + gap) / (rows + 1) - gap - caption
                if (rows < 1 || (tighter >= sheet * 0.75f && tighter < sheet)) {
                    rows += 1
                    sheet = tighter.coerceAtLeast(96.dp)
                }
                val sheetWidth = sheet * (SCRAP_WIDTH / SCRAP_HEIGHT)
                val perPage = (rows * columns).coerceAtLeast(1)
                val pages = ((notebooks.size + perPage - 1) / perPage).coerceAtLeast(1)
                val page = shownPage.coerceIn(0, pages - 1)
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                        notebooks.drop(page * perPage).take(perPage).chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                row.forEach { notebook ->
                                    val preview = previews[notebook.id]
                                    val chosen = notebook.id == menuId
                                    Column(
                                        Modifier.weight(1f).testTag("notebook-index-item")
                                            .semantics { if (chosen) selected = true }
                                            .combinedClickable(
                                                interactionSource = null,
                                                indication = null,
                                                role = Role.Button,
                                                onLongClickLabel = stringResource(R.string.scrap_notebook_actions),
                                                onLongClick = { menuId = notebook.id },
                                            ) { dispatch("noteOpen:${notebook.id}") },
                                    ) {
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                            Box(Modifier.width(sheetWidth).then(if (chosen) Modifier.border(2.5.dp, Ink) else Modifier)) {
                                                ThumbnailTemplates(model) {
                                                    PagePreview(preview?.page ?: ScrapPage(), notebook.template, state.color, Modifier.fillMaxWidth())
                                                }
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth().height(caption), verticalAlignment = Alignment.Top) {
                                            Column(Modifier.weight(1f).padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(notebook.title, color = Ink, fontSize = 14.sp, lineHeight = (14 * 1.3f).sp,
                                                    fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                                                // The book it belongs with when it has one, else where it stands; then how long ago it was written in.
                                                val meta = listOfNotNull(
                                                    notebook.bookTitle.takeIf { it.isNotBlank() }
                                                        ?: preview?.let { stringResource(R.string.scrap_page_of, it.pageNumber, it.pageCount) },
                                                    notebook.updatedAt.takeIf { it > 0 }?.let { writtenAgo(it) },
                                                ).joinToString(" · ")
                                                if (meta.isNotEmpty()) {
                                                    Text(meta, color = InkSecondary, fontSize = 13.sp, lineHeight = (13 * 1.3f).sp, maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            val actionsLabel = stringResource(R.string.scrap_notebook_actions)
                                            Box(
                                                Modifier.size(48.dp).testTag("notebook-index-more")
                                                    .semantics { contentDescription = actionsLabel }
                                                    .clickable(interactionSource = null, indication = null, role = Role.Button) { menuId = notebook.id },
                                                // On the title's first line, at the end of the card, not floating between the lines.
                                                contentAlignment = Alignment.TopEnd,
                                            ) {
                                                Text("···", Modifier.padding(top = 7.dp), color = Ink, fontSize = 15.sp, lineHeight = (14 * 1.3f).sp,
                                                    fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(INDEX_FOOTER), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        if (pages > 1) {
                            BarButton("left", stringResource(R.string.scrap_previous_page), enabled = page > 0) { shownPage = page - 1 }
                            Text("${page + 1} / $pages", Modifier.padding(horizontal = 8.dp), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            BarButton("right", stringResource(R.string.scrap_next_page), enabled = page < pages - 1) { shownPage = page + 1 }
                        }
                    }
                }
            }
        }
        if (sorting) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { sorting = false })
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Paper).consumeBackgroundTaps()
                    .drawBehind { drawRect(Ink, Offset.Zero, Size(size.width, 1.5.dp.toPx())) }
                    .padding(horizontal = 20.dp, vertical = 16.dp).testTag("notebook-sort-sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeading(stringResource(R.string.scrap_sort)) { sorting = false }
                notebookSorts.forEachIndexed { index, key ->
                    SheetRow(sortLabels.getValue(key), last = index == notebookSorts.lastIndex, chosen = key == sort) {
                        sorting = false
                        shownPage = 0
                        dispatch("set:notes.sort:$key")
                    }
                }
            }
        }
        if (menuFor != null) {
            // A touch anywhere else puts the sheet away.
            Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { menuId = null })
            NotebookActions(menuFor, Modifier.align(Alignment.BottomCenter), dispatch) { menuId = null }
        }
    }
}

/** "3 days ago", "yesterday": how long ago, in the device's own words, down to the day. */
private fun writtenAgo(time: Long): String = android.text.format.DateUtils.getRelativeTimeSpanString(
    time, System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS,
    android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
).toString()

private val INDEX_PAD = 24.dp
private val INDEX_FOOTER = 48.dp

/** A word that is a button, as the library's bar and headings have them. */
@Composable
private fun WordAction(label: String, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .then(if (strong) Modifier.border(1.5.dp, Ink) else Modifier)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (strong) 14.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
}

/**
 * What can be done with one notebook, on a sheet along the bottom edge: open it, give it another
 * name, or delete it. Renaming and the delete question take the sheet's place rather than opening
 * a window over it.
 */
@Composable
private fun NotebookActions(notebook: io.github.zaryob.fumiha.prototype.data.StudyNotebookView, modifier: Modifier, dispatch: (String) -> Unit, close: () -> Unit) {
    var step by remember(notebook.id) { mutableStateOf("menu") }
    var name by remember(notebook.id) { mutableStateOf(notebook.title) }
    Column(
        modifier.fillMaxWidth().background(Paper).consumeBackgroundTaps().imePadding()
            .drawBehind { drawRect(Ink, Offset.Zero, Size(size.width, 1.5.dp.toPx())) }
            .padding(horizontal = 20.dp, vertical = 16.dp).testTag("notebook-actions"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeading(notebook.title, close)
        when (step) {
            "rename" -> {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                fun save() {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty() && trimmed != notebook.title) dispatch("noteRename:${notebook.id}:$trimmed")
                    close()
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).border(1.5.dp, Ink).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(
                            name,
                            { name = it.take(60) },
                            Modifier.fillMaxWidth().focusRequester(focus).testTag("notebook-rename-field"),
                            singleLine = true,
                            textStyle = TextStyle(color = Ink, fontSize = 16.sp),
                            cursorBrush = SolidColor(Ink),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                        )
                    }
                    WordAction(stringResource(R.string.scrap_cancel)) { step = "menu" }
                    WordAction(stringResource(R.string.scrap_save), strong = true) { save() }
                }
            }
            "delete" -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.scrap_delete_named, notebook.title), Modifier.weight(1f), color = Ink, fontSize = 15.sp,
                    fontWeight = FontWeight.Medium)
                WordAction(stringResource(R.string.scrap_cancel)) { step = "menu" }
                WordAction(stringResource(R.string.scrap_delete), Modifier.testTag("notebook-delete-confirm"), strong = true) {
                    dispatch("noteDelete:${notebook.id}")
                    close()
                }
            }
            else -> {
                SheetRow(stringResource(R.string.scrap_open_short)) { close(); dispatch("noteOpen:${notebook.id}") }
                SheetRow(stringResource(R.string.scrap_rename)) { step = "rename" }
                SheetRow(stringResource(R.string.scrap_delete), last = true) { step = "delete" }
            }
        }
    }
}

/** The head of a sheet as the library's sheets have it: what it is about in small capitals, and a boxed way out. */
@Composable
private fun SheetHeading(title: String, close: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title.uppercase(LocalConfiguration.current.locales[0]), Modifier.weight(1f), color = InkSecondary, fontSize = 14.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        WordAction(stringResource(R.string.scrap_close), strong = true, onClick = close)
    }
}

@Composable
internal fun SheetRow(label: String, last: Boolean = false, chosen: Boolean = false, tag: String = "", enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (last) Modifier else Modifier.drawBehind {
                val line = 1.dp.toPx()
                drawRect(Ink, Offset(0f, size.height - line), Size(size.width, line))
            })
            .then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
            .semantics { if (chosen) selected = true }
            .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = if (enabled) Ink else InkTertiary, fontSize = 15.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        // The choice in force is marked by a tick as well as by weight; the rest show that they lead somewhere.
        Text(if (chosen) "✓" else "›", color = if (chosen) Ink else InkSecondary, fontSize = 14.sp,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
    }
}

/** A stroke on a sheet shown at [scale] pixels to the unit. */
private fun DrawScope.drawScrapStroke(stroke: ScrapStroke, scale: Float, colorScreen: Boolean, renderer: NativeStrokeRenderer?) {
    if (stroke.kind.isNotEmpty()) {
        // The page's drawing gives each tip its own strength, so the stored see-through part is left out.
        val color = if (stroke.color.length == 9) "#" + stroke.color.takeLast(6) else stroke.color
        drawNotebookInk(stroke.kind, color, stroke.width, stroke.samples(), colorScreen, renderer)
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
private fun PagePreview(page: ScrapPage, notebookTemplate: String, colorScreen: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier.border(1.dp, Ink)) {
        val density = LocalDensity.current
        val scale = with(density) { maxWidth.toPx() / SCRAP_WIDTH }
        val height = with(density) { (SCRAP_HEIGHT * scale).toDp() }
        PaperTemplateSurface(page.template ?: notebookTemplate, Modifier.fillMaxWidth().height(height).clipToBounds()) {
            val renderer = LocalNativeStrokeRenderer.current
            Canvas(Modifier.fillMaxSize()) {
                page.strokes.forEach { drawScrapStroke(it, scale, colorScreen, renderer) }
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
                    BarButton("done", stringResource(R.string.scrap_rename), emphasized = true) {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotEmpty()) dispatch("noteRename:${notebook.id}:$trimmed")
                        renamingId = null
                    }
                    BarButton("close", stringResource(R.string.scrap_cancel)) { renamingId = null }
                }
                deletingId == notebook.id -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(FlatShape).background(Paper)
                        .border(1.dp, Ink, FlatShape).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.scrap_delete_named, notebook.title), Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    // Cancel first, as in every other delete question, so the same spot never both cancels and deletes.
                    BarButton(null, stringResource(R.string.scrap_cancel), text = true) { deletingId = null }
                    BarButton(null, stringResource(R.string.scrap_delete), text = true, emphasized = true) {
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
                    Icon("notes", Modifier.size(20.dp), InkSecondary)
                    Text(notebook.title, Modifier.weight(1f), color = Ink, fontSize = 17.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    BarButton("edit", stringResource(R.string.scrap_rename)) {
                        deletingId = null
                        renamingId = notebook.id
                        renameText = notebook.title
                    }
                    if (notebooks.size > 1) {
                        BarButton("trash", stringResource(R.string.scrap_delete)) {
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
        Text(stringResource(R.string.scrap_new_notebook), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ModeButton(icon: String, label: String, mode: String, book: ScrapbookController, showLabel: Boolean) {
    val active = book.mode == mode
    Row(
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
            // The tool in hand is underlined and bold, as the chosen tab is in the library's bar.
            .then(if (active) Modifier.drawBehind {
                val rule = 2.5.dp.toPx()
                drawRect(Ink, Offset(0f, size.height - rule), Size(size.width, rule))
            } else Modifier)
            .semantics { selected = active; contentDescription = label }
            .testTag("scrapbook-mode-$mode")
            .clickable(role = Role.Button) {
                book.finishEditing()
                book.mode = mode
                if (mode != "select") book.selection = emptySet()
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, Modifier.size(18.dp), Ink)
        if (showLabel) Text(label, color = Ink, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
internal fun BarButton(
    icon: String?,
    label: String,
    text: Boolean = false,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    /** A row of a menu: icon and words from the left edge, in the size list rows are written in. */
    row: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (enabled) Ink else InkTertiary
    Row(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(FlatShape)
            .then(if (emphasized) Modifier.border(1.5.dp, Ink, FlatShape) else Modifier)
            .semantics { contentDescription = label }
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
private fun ScrapSheet(book: ScrapbookController, template: String, dispatch: (String) -> Unit, state: UiState) {
    val penState by rememberUpdatedState(state)
    var boxTop by remember { mutableStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { boxTop = it.boundsInWindow().top }, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val widthScale = with(density) { maxWidth.toPx() / SCRAP_WIDTH }
        val heightScale = with(density) { maxHeight.toPx() / SCRAP_HEIGHT }
        // A short, wide pane (the notebook under a book) would shrink the page to a stamp; there the
        // page takes the width and scrolls instead.
        val scale = if (heightScale < widthScale * SHEET_SCROLL_RATIO) widthScale else min(widthScale, heightScale)
        if (scale <= 0f) return@BoxWithConstraints
        val tall = with(density) { SCRAP_HEIGHT * scale > maxHeight.toPx() + 1f }
        val sheetWidth = with(density) { (SCRAP_WIDTH * scale).toDp() }
        val sheetHeight = with(density) { (SCRAP_HEIGHT * scale).toDp() }
        val latest by rememberUpdatedState(book)
        var liveStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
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
        val keyboard = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density)
        val windowHeight = androidx.compose.ui.platform.LocalView.current.rootView.height
        val editingItem = book.editing?.let { id -> page.items.firstOrNull { it.id == id } }
        val sheetTop = if (tall) 0f else with(density) { (maxHeight.toPx() - SCRAP_HEIGHT * scale) / 2f }
        val lift = if (keyboard > 0 && editingItem != null && windowHeight > 0) {
            val itemBottom = boxTop + sheetTop + (editingItem.y + editingItem.h) * scale + with(density) { 24.dp.toPx() }
            (itemBottom - (windowHeight - keyboard)).coerceAtLeast(0f)
        } else 0f
        Box(
            if (tall) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier,
            contentAlignment = Alignment.TopCenter,
        ) {
        PaperTemplateSurface(
            template,
            Modifier.graphicsLayer { translationY = -lift }.size(sheetWidth, sheetHeight).border(1.dp, Ink).clipToBounds()
                .testTag("scrapbook-sheet").onGloballyPositioned {
                    book.sheetBounds = it.boundsInRoot()
                    val writable = book.mode == "pen" && book.pending == null && book.editing == null
                    val bounds = if (writable) it.boundsInRoot() else null
                    if (book.penSheet != bounds) book.penSheet = bounds
                }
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
                            "pen" -> {
                                // The device's pen engine already has the stylus, and with it the hand
                                // resting on the page must not write: only the pen draws there.
                                if (controller.nativePen) return@awaitEachGesture
                                controller.finishEditing()
                                controller.penTouches++
                                val points = mutableListOf(down.position)
                                liveStroke = points.toList()
                                val finished = trackDrag(down.id) { position ->
                                    points += position
                                    liveStroke = points.toList()
                                }
                                liveStroke = emptyList()
                                if (finished) {
                                    // A finger writes, or erases, with the same pen as the stylus.
                                    val pen = penState
                                    val tool = pen.s("r.pen.tool", "pen")
                                    val sheetPoints = points.map {
                                        (it.x / scale).coerceIn(0f, SCRAP_WIDTH) to (it.y / scale).coerceIn(0f, SCRAP_HEIGHT)
                                    }
                                    if (tool == "eraser") {
                                        val mode = io.github.zaryob.fumiha.prototype.data.penEraseMode(pen.s("r.pen.erase"))
                                        controller.edit { page ->
                                            page.erased(mode, io.github.zaryob.fumiha.prototype.data.penEraserRadius(mode), sheetPoints) { controller.newId("s") }
                                        }
                                    } else {
                                        val scribbleErased = if (pen.penScribbleErase() && tool in io.github.zaryob.fumiha.prototype.data.scribbleEraseTools) {
                                            controller.page.scribbleErased(sheetPoints)
                                        } else controller.page
                                        if (scribbleErased !== controller.page) {
                                            controller.edit { scribbleErased }
                                        } else {
                                            val widthPx = io.github.zaryob.fumiha.prototype.data.penToolWidth(tool, pen.i("r.pen.w", 3).toFloat()).dp.toPx()
                                            val stroke = ScrapStroke(controller.newId("s"), widthPx / scale,
                                                notebookInkColor(tool, pen.s("r.pen.color", "#1E1D1B")), sheetPoints, kind = tool)
                                            controller.edit { it.copy(strokes = it.strokes + stroke) }
                                        }
                                    }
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
            val renderer = LocalNativeStrokeRenderer.current
            Canvas(Modifier.fillMaxSize()) {
                page.strokes.forEach { drawScrapStroke(it, scale, state.color, renderer) }
            }
            Canvas(Modifier.fillMaxSize()) {
                fun draw(points: List<Offset>, width: Float, color: Color) {
                    if (points.size == 1) drawCircle(color, width / 2, points.first())
                    else drawPath(Path().apply {
                        points.forEachIndexed { index, point -> if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
                    }, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                page.strokes.forEach { stroke ->
                    if (stroke.id in book.selection) {
                        drawRect(Ink, Offset(stroke.left * scale - 6f, stroke.top * scale - 6f),
                            Size((stroke.right - stroke.left) * scale + 12f, (stroke.bottom - stroke.top) * scale + 12f),
                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                    }
                }
                if (liveStroke.isNotEmpty()) draw(liveStroke, (3f * scale).coerceAtLeast(1.5f), Ink)
                band?.let { (a, b) ->
                    drawRect(Ink, Offset(min(a.x, b.x), min(a.y, b.y)), Size(abs(b.x - a.x), abs(b.y - a.y)),
                        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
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
                                            if (it.id == item.id) it.copy(h = height).at(it.x, it.y) else it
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
                        item.page.takeIf { it > 0 }?.let { stringResource(R.string.scrap_page_short, it) },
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
    unit: (Float) -> androidx.compose.ui.unit.Dp,
    font: (Float) -> androidx.compose.ui.unit.TextUnit,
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
                Text(item.bookTitle.ifBlank { stringResource(R.string.scrap_source) }, Modifier.weight(1f),
                    color = InkSecondary, fontSize = font(22f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val pageBadge = item.pageLabel.ifBlank { if (item.page > 0) stringResource(R.string.scrap_page_short, item.page) else "" }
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
    unit: (Float) -> androidx.compose.ui.unit.Dp,
    font: (Float) -> androidx.compose.ui.unit.TextUnit,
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
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.trackDrag(
    id: androidx.compose.ui.input.pointer.PointerId,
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
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.waitForLift(
    id: androidx.compose.ui.input.pointer.PointerId,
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
private val FlatShape = androidx.compose.ui.graphics.RectangleShape

private val NOTEBOOK_HEADER_HEIGHT = 60.dp

// Below this height-to-width share of the fitted size the page stops shrinking and scrolls.
private const val SHEET_SCROLL_RATIO = 0.6f

/** A quick, mostly sideways move: a page turn rather than the start of a selection band. */
internal fun isPageFlick(total: Offset, durationMs: Long, minDistance: Float): Boolean =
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
            Text(stringResource(R.string.scrap_delete_page_confirm), Modifier.padding(10.dp), color = Ink, fontSize = 15.sp,
                fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                BarButton(null, stringResource(R.string.scrap_cancel), text = true) { confirming = false }
                BarButton(null, stringResource(R.string.scrap_delete), text = true, emphasized = true,
                    modifier = Modifier.testTag("scrapbook-page-delete-confirm")) {
                    book.deletePage()
                    close()
                }
            }
            return@Column
        }
        val last = book.pages.lastIndex
        BarButton("grid", stringResource(R.string.scrap_all_pages), text = true, row = true, emphasized = overviewOpen,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-overview"), onClick = onOverview)
        BarButton("copy", stringResource(R.string.scrap_duplicate_page), text = true, row = true,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-duplicate")) { book.duplicatePage(); close() }
        BarButton("left", stringResource(R.string.scrap_move_page_earlier), text = true, row = true, enabled = book.pageIndex > 0,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-earlier")) { book.movePage(book.pageIndex, book.pageIndex - 1) }
        BarButton("right", stringResource(R.string.scrap_move_page_later), text = true, row = true, enabled = book.pageIndex < last,
            modifier = Modifier.fillMaxWidth().testTag("scrapbook-page-later")) { book.movePage(book.pageIndex, book.pageIndex + 1) }
        BarButton("trash", stringResource(R.string.scrap_delete_page), text = true, row = true, enabled = last > 0,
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
    model: ReadingModel, book: ScrapbookController, notebookTemplate: String, colorScreen: Boolean, onPick: (Int) -> Unit,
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
                        ThumbnailTemplates(model) {
                            PagePreview(page, notebookTemplate, colorScreen, Modifier.fillMaxWidth())
                        }
                        Text(stringResource(R.string.scrap_page_number, index + 1), color = if (current) Ink else InkSecondary,
                            fontSize = 13.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

private val PAGE_THUMB_MIN = 120.dp
