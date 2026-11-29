package io.github.zaryob.fumiha

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.NoteTemplateChoices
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
    DisposableEffect(book) { onDispose { book.finishEditing(); book.flush() } }
    BoxWithConstraints(modifier.background(PaperLift).consumeBackgroundTaps().imePadding().testTag("scrapbook")) {
    val sideBySide = maxWidth >= 560.dp
    if (highlights && !sideBySide) {
        ScrapbookHighlights(model, state, Modifier.fillMaxSize(), allowDrag = false, onClose = { highlights = false },
            onPick = { highlights = false })
        return@BoxWithConstraints
    }
    val splitHorizontal = state.s("r.splitStyle", "h") != "v"
    Row(Modifier.fillMaxSize()) {
    if (highlights) {
        ScrapbookHighlights(model, state, Modifier.weight(.42f).fillMaxHeight(), allowDrag = true,
            onClose = { highlights = false }, onPick = {})
        Box(Modifier.width(1.dp).fillMaxHeight().background(Ink))
    }
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .then(
                if (placement == "split") {
                    Modifier.registerOverlayBounds("splitPane").drawBehind {
                        val s = 1.5.dp.toPx()
                        if (splitHorizontal) drawLine(Ink, Offset(s / 2f, 0f), Offset(s / 2f, size.height), s)
                        else drawLine(Ink, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                    }
                } else Modifier
            ),
    ) {
        // Single calm header row: title selector on left, plain text tools and undo on right.
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Paper)
                .drawBehind {
                    val s = 1.5.dp.toPx()
                    drawLine(Ink, Offset(0f, size.height - s / 2f), Offset(size.width, size.height - s / 2f), s)
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (placement) {
                "overlay" -> ScrapTopChevron(stringResource(R.string.scrap_back_to_book)) { dispatch("scrapClose") }
                "full" -> ScrapTopChevron(stringResource(R.string.scrap_all_notebooks)) { dispatch("notesIndex") }
            }
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("scrapbook-title")
                    .clickable(role = Role.Button) { choosing = !choosing }
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    active?.title ?: stringResource(R.string.scrap_notebook),
                    color = Ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(if (choosing) "⌃" else "⌄", color = InkSecondary, fontSize = 15.sp)
            }
            ModeButton(stringResource(R.string.scrap_select), "select", book)
            ModeButton(stringResource(R.string.scrap_pen), "pen", book)
            ModeButton(stringResource(R.string.scrap_text), "text", book)
            if (book.selection.isNotEmpty()) {
                ScrapTopWord(stringResource(R.string.scrap_delete)) { book.deleteSelection() }
            }
            ScrapTopWord(stringResource(R.string.scrap_undo), enabled = book.canUndo) {
                book.finishEditing()
                book.undo()
            }
        }
        if (choosing) {
            NotebookChooser(
                state = state,
                activeId = book.notebookId,
                placement = placement,
                onOpenHighlights = {
                    book.finishEditing()
                    choosing = false
                    highlights = !highlights
                },
                dispatch = dispatch,
                close = { choosing = false },
            )
            return@Column
        }
        val pending = book.pending
        if (pending != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Paper)
                    .drawBehind {
                        val s = 1.dp.toPx()
                        drawLine(Ink, Offset(0f, size.height - s / 2f), Offset(size.width, size.height - s / 2f), s)
                    }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("scrapbook-placing"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.scrap_place_hint), Modifier.weight(1f), color = Ink, fontSize = 14.sp, maxLines = 2)
                BarButton(null, stringResource(R.string.scrap_place_here), text = true, emphasized = true, enabled = book.loaded) { book.placeAuto() }
                BarButton(null, stringResource(R.string.scrap_cancel), text = true) { book.pending = null }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (book.loaded) ScrapSheet(book, state.noteTemplate(), dispatch)
            else Text(stringResource(R.string.scrap_loading), color = InkSecondary)
        }
        // Calm bottom page row directly on the sheet backdrop: ‹  2 / 6  ›  + Sayfa
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        ) {
            val prevEnabled = book.pageIndex > 0
            val nextEnabled = book.pageIndex < book.pages.lastIndex
            val prevPageLabel = stringResource(R.string.scrap_previous_page)
            val nextPageLabel = stringResource(R.string.scrap_next_page)
            val addPageLabel = stringResource(R.string.scrap_add_page)
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = prevPageLabel }
                    .clickable(enabled = prevEnabled, role = Role.Button) {
                        book.finishEditing()
                        book.goTo(book.pageIndex - 1)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("‹", color = if (prevEnabled) Ink else InkTertiary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "${book.pageIndex + 1} / ${book.pages.size.coerceAtLeast(1)}",
                Modifier.testTag("scrapbook-page"),
                color = InkSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = nextPageLabel }
                    .clickable(enabled = nextEnabled, role = Role.Button) {
                        book.finishEditing()
                        book.goTo(book.pageIndex + 1)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("›", color = if (nextEnabled) Ink else InkTertiary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = addPageLabel }
                    .clickable(role = Role.Button) {
                        book.finishEditing()
                        book.addPage()
                    }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.scrap_add_page_short), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BarButton("back", stringResource(R.string.scrap_back), onClick = onClose)
            Text(stringResource(R.string.scrap_highlights), Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold, maxLines = 1)
            if (inReader) {
                BarButton(null, stringResource(if (allBooks) R.string.scrap_all_books else R.string.scrap_this_book)) { allBooks = !allBooks }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.5.dp).background(Ink))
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
 * Every notebook as a small picture of its latest page. Tapping one goes straight to that page; a
 * new notebook opens on its first, empty page, ready to write on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookIndex(model: ReadingModel, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    val previews = model.notebookPreviews
    Column(
        modifier.background(Paper).consumeBackgroundTaps().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp).testTag("notebook-index"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).border(1.5.dp, Ink).background(Paper).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon("plus", Modifier.size(20.dp), Ink)
            Box(Modifier.weight(1f)) {
                if (title.isEmpty()) Text(stringResource(R.string.scrap_new_notebook), color = InkTertiary, fontSize = 17.sp)
                BasicTextField(title, { title = it.take(60) }, Modifier.fillMaxWidth().testTag("notebook-index-title"), singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 17.sp), cursorBrush = SolidColor(Ink))
            }
            BarButton(null, stringResource(R.string.scrap_create), text = true, emphasized = true) {
                dispatch("noteCreate:${title.trim()}")
                title = ""
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            state.studyNotebooks().forEach { notebook ->
                val preview = previews[notebook.id]
                Column(
                    Modifier.width(184.dp).testTag("notebook-index-item")
                        .clickable(role = Role.Button) { dispatch("noteOpen:${notebook.id}") }.padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PagePreview(preview?.page ?: ScrapPage(), Modifier.fillMaxWidth())
                    Text(notebook.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (preview != null) {
                        Text(stringResource(R.string.scrap_page_of, preview.pageNumber, preview.pageCount), color = InkSecondary, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** A page in miniature: ink as drawn, quotes and text as their outlines with the first words. */
@Composable
private fun PagePreview(page: ScrapPage, modifier: Modifier) {
    BoxWithConstraints(modifier.border(1.5.dp, Ink).background(PaperLift)) {
        val density = LocalDensity.current
        val scale = with(density) { maxWidth.toPx() / SCRAP_WIDTH }
        val height = with(density) { (SCRAP_HEIGHT * scale).toDp() }
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            Canvas(Modifier.fillMaxSize()) {
                page.strokes.forEach { stroke ->
                    val path = Path()
                    stroke.points.forEachIndexed { index, (x, y) -> if (index == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale) }
                    drawPath(path, Ink, style = Stroke((stroke.width * scale).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            page.items.forEach { item ->
                Text(
                    item.text,
                    Modifier
                        .offset { IntOffset((item.x * scale).roundToInt(), (item.y * scale).roundToInt()) }
                        .width(with(density) { (item.w * scale).toDp() })
                        .heightIn(max = with(density) { (max(item.h, 60f) * scale).toDp() })
                        .then(if (item.isQuote) Modifier.border(1.dp, Ink).background(PaperLift) else Modifier)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookChooser(
    state: UiState,
    activeId: String,
    placement: String,
    onOpenHighlights: () -> Unit,
    dispatch: (String) -> Unit,
    close: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingId by remember { mutableStateOf<String?>(null) }
    val notebooks = state.studyNotebooks()
    Column(
        Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        notebooks.forEach { notebook ->
            val current = notebook.id == activeId
            when {
                renamingId == notebook.id -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).border(1.5.dp, Ink).padding(horizontal = 12.dp),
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
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).border(1.5.dp, Ink).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.scrap_delete_confirm), Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    BarButton(null, stringResource(R.string.scrap_delete), text = true, emphasized = true) {
                        dispatch("noteDelete:${notebook.id}")
                        deletingId = null
                    }
                    BarButton(null, stringResource(R.string.scrap_cancel), text = true) { deletingId = null }
                }
                else -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .border(if (current) 2.dp else 1.dp, Ink)
                        .semantics { selected = current }
                        .clickable(role = Role.Button) { dispatch("noteSelect:${notebook.id}"); close() }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(notebook.title, Modifier.weight(1f), color = Ink, fontSize = 16.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    BarButton(null, stringResource(R.string.scrap_rename), text = true) {
                        deletingId = null
                        renamingId = notebook.id
                        renameText = notebook.title
                    }
                    if (notebooks.size > 1) {
                        BarButton(null, stringResource(R.string.scrap_delete), text = true) {
                            renamingId = null
                            deletingId = notebook.id
                        }
                    }
                }
            }
        }
        val activeTemplate = state.noteTemplate()
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NoteTemplateChoices.forEach { (id, label) ->
                val current = id == activeTemplate
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .background(Paper)
                        .border(if (current) 2.dp else 1.dp, Ink)
                        .testTag("scrapbook-template-$id")
                        .semantics { selected = current }
                        .clickable(role = Role.Button) { dispatch("noteTemplate:$id") }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = Ink, fontSize = 14.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).border(1.dp, Ink).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f)) {
                if (title.isEmpty()) Text(stringResource(R.string.scrap_new_notebook), color = InkTertiary, fontSize = 16.sp)
                BasicTextField(title, { title = it.take(60) }, Modifier.fillMaxWidth().testTag("scrapbook-new-title"), singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 16.sp), cursorBrush = SolidColor(Ink))
            }
            BarButton(null, stringResource(R.string.scrap_create), text = true, emphasized = true) {
                dispatch("noteCreate:${title.trim()}")
                title = ""
                close()
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
        ChooserActionRow(stringResource(R.string.scrap_highlights)) { onOpenHighlights() }
        ChooserActionRow(stringResource(R.string.scrap_export), lastRow = placement != "split") {
            close()
            dispatch("exportStudyNote")
        }
        if (placement == "split") {
            val style = state.s("r.splitStyle", "h")
            val ratio = state.s("r.splitRatio", "55").ifEmpty { "55" }
            val swapped = state.b("r.splitSwap")
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
                BarButton(null, stringResource(R.string.scrap_swap_sides), text = true, emphasized = swapped) {
                    dispatch("tog:r.splitSwap")
                }
            }
            ChooserActionRow(stringResource(R.string.scrap_full_screen)) {
                close()
                dispatch("go:notes")
            }
            ChooserActionRow(stringResource(R.string.scrap_close), lastRow = true) {
                close()
                dispatch("split:text")
            }
        }
    }
}

@Composable
private fun ChooserActionRow(label: String, lastRow: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .let {
                if (lastRow) it else it.drawBehind {
                    val s = 1.dp.toPx()
                    drawLine(Ink, Offset(0f, size.height - s / 2f), Offset(size.width, size.height - s / 2f), s)
                }
            }
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Normal, maxLines = 1)
        Text("›", color = InkSecondary, fontSize = 14.sp)
    }
}

@Composable
private fun ScrapTopChevron(accessibilityLabel: String, onClick: () -> Unit) {
    Box(
        Modifier
            .widthIn(min = 36.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = accessibilityLabel }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text("‹", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ScrapTopWord(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) Ink else InkTertiary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ModeButton(label: String, mode: String, book: ScrapbookController) {
    val active = book.mode == mode
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics { selected = active; contentDescription = label }
            .testTag("scrapbook-mode-$mode")
            .clickable(role = Role.Button) {
                book.finishEditing()
                book.mode = mode
                if (mode != "select") book.selection = emptySet()
            }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            modifier = if (active) Modifier.drawBehind {
                val h = 2.dp.toPx()
                drawRect(Ink, Offset(0f, size.height + 3.dp.toPx()), Size(size.width, h))
            } else Modifier,
            color = Ink,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun BarButton(
    icon: String?,
    label: String,
    text: Boolean = false,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tint = if (enabled) Ink else InkTertiary
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .then(if (emphasized) Modifier.border(1.5.dp, Ink) else Modifier)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(18.dp), tint)
        if (text || icon == null) Text(label, color = tint, fontSize = 14.sp, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** The sheet itself, scaled to fit; everything on it is positioned in sheet units. */
@Composable
private fun ScrapSheet(book: ScrapbookController, template: String, dispatch: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val scale = with(density) { min(maxWidth.toPx() / SCRAP_WIDTH, maxHeight.toPx() / SCRAP_HEIGHT) }
        if (scale <= 0f) return@BoxWithConstraints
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
        PaperTemplateSurface(
            template,
            Modifier.size(sheetWidth, sheetHeight).clipToBounds()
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
                            // The next touch on the sheet is where the waiting quote goes.
                            val up = waitForLift(down.id) ?: return@awaitEachGesture
                            controller.place(up.x / scale, up.y / scale)
                            return@awaitEachGesture
                        }
                        when (controller.mode) {
                            "pen" -> {
                                // The device's pen engine already has the stylus; taking it here too would write the stroke twice.
                                if (controller.nativePen && down.type == PointerType.Stylus) return@awaitEachGesture
                                controller.finishEditing()
                                val points = mutableListOf(down.position)
                                liveStroke = points.toList()
                                val finished = trackDrag(down.id) { position ->
                                    points += position
                                    liveStroke = points.toList()
                                }
                                liveStroke = emptyList()
                                if (finished) {
                                    val stroke = ScrapStroke(controller.newId("s"), 3f, "#1E1D1B", points.map {
                                        (it.x / scale).coerceIn(0f, SCRAP_WIDTH) to (it.y / scale).coerceIn(0f, SCRAP_HEIGHT)
                                    })
                                    controller.edit { it.copy(strokes = it.strokes + stroke) }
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
                                val finished = trackDrag(down.id, onDelta = { delta ->
                                    total += delta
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
            Canvas(Modifier.fillMaxSize()) {
                fun draw(points: List<Offset>, width: Float, color: Color) {
                    if (points.size == 1) drawCircle(color, width / 2, points.first())
                    else drawPath(Path().apply {
                        points.forEachIndexed { index, point -> if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
                    }, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                page.strokes.forEach { stroke ->
                    val points = stroke.points.map { (x, y) -> Offset(x * scale, y * scale) }
                    draw(points, (stroke.width * scale).coerceAtLeast(1.5f), parsePaperInkColor(stroke.color))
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
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                Column(
                    Modifier
                        .offset { IntOffset((item.x * scale).roundToInt(), (item.y * scale).roundToInt()) }
                        .width(unit(item.w))
                        .background(PaperLift)
                        .drawBehind {
                            drawRect(
                                color = Ink,
                                style = Stroke(width = 1.5.dp.toPx(), pathEffect = dash),
                            )
                        }
                        .testTag("scrapbook-drop-preview")
                        .padding(horizontal = unit(20f), vertical = unit(18f)),
                    verticalArrangement = Arrangement.spacedBy(unit(12f)),
                ) {
                    Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = font(30f),
                        lineHeight = font(42f), maxLines = 6, overflow = TextOverflow.Ellipsis)
                    val meta = listOfNotNull(
                        item.bookTitle.takeIf { it.isNotBlank() },
                        item.page.takeIf { it > 0 }?.let { "s. $it" },
                    ).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
                        Text("$meta ↗", color = Ink, fontSize = font(22f), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    Column(
        Modifier
            .fillMaxWidth()
            .background(PaperLift)
            .border(if (selected) 2.5.dp else 1.5.dp, Ink)
            .padding(horizontal = unit(20f), vertical = unit(18f)),
        verticalArrangement = Arrangement.spacedBy(unit(12f)),
    ) {
        Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = font(30f), lineHeight = font(42f))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink))
        Row(
            Modifier
                .fillMaxWidth()
                .testTag("scrapbook-source")
                .clickable(role = Role.Button, onClick = openSource)
                .padding(top = unit(2f)),
            horizontalArrangement = Arrangement.spacedBy(unit(8f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val pageBadge = item.pageLabel.ifBlank { if (item.page > 0) stringResource(R.string.scrap_page_short, item.page) else "" }
            val sourceText = buildString {
                append(item.bookTitle.ifBlank { stringResource(R.string.scrap_source) })
                if (pageBadge.isNotEmpty()) append(" · $pageBadge")
            }
            Text(sourceText, Modifier.weight(1f, fill = false), color = Ink, fontSize = font(22f), fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("↗", color = Ink, fontSize = font(22f), fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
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
        editing -> Modifier.border(1.5.dp, Ink)
        selected -> Modifier.border(2.5.dp, Ink)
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
