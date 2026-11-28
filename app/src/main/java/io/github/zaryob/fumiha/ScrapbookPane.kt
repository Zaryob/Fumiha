package io.github.zaryob.fumiha

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The notebook as a free page: quotes, typed text and handwriting sit wherever they were put.
 * [placement] is "full" as its own screen, "split" beside the book, or "overlay" over the reader.
 */
@Composable
internal fun ScrapbookPane(
    model: ReadingModel,
    state: UiState,
    placement: String,
    modifier: Modifier,
    dispatch: (String) -> Unit,
) {
    val book = model.scrapbook
    val notebooks = state.studyNotebooks()
    val active = notebooks.firstOrNull { it.id == book.notebookId } ?: notebooks.firstOrNull { it.id == state.s("notes.active") }
    var choosing by remember { mutableStateOf(false) }
    DisposableEffect(book) { onDispose { book.finishEditing(); book.flush() } }
    Column(
        modifier
            .background(Paper)
            .then(if (placement == "split") Modifier.registerOverlayBounds("splitPane").border(1.dp, HairlineStrong) else Modifier)
            .consumeBackgroundTaps()
            .imePadding()
            .testTag("scrapbook"),
    ) {
        // Header: where you are, a way to another notebook, and out.
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (placement) {
                "overlay" -> BarButton("back", stringResource(R.string.scrap_back_to_book), text = true) { dispatch("scrapClose") }
                "full" -> if (state.s("r.returnNote.noteId").isEmpty() && state.list("stack").isNotEmpty()) {
                    BarButton("back", stringResource(R.string.scrap_back)) { dispatch("back") }
                }
            }
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(ControlShape).testTag("scrapbook-title")
                    .clickable(role = Role.Button) { choosing = !choosing }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(active?.title ?: stringResource(R.string.scrap_notebook), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(if (choosing) "⌃" else "⌄", color = InkSecondary, fontSize = 18.sp)
            }
            when (placement) {
                "split" -> {
                    BarButton("expand", stringResource(R.string.scrap_full_screen)) { dispatch("go:notes") }
                    BarButton("close", stringResource(R.string.scrap_close)) { dispatch("split:text") }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        if (choosing) {
            NotebookChooser(state, book.notebookId, dispatch) { choosing = false }
            return@Column
        }
        // Tools.
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ModeButton("select", stringResource(R.string.scrap_select), "select", book)
            ModeButton("pen", stringResource(R.string.scrap_pen), "pen", book)
            ModeButton("keyboard", stringResource(R.string.scrap_text), "text", book)
            Spacer(Modifier.weight(1f))
            if (book.selection.isNotEmpty()) BarButton("trash", stringResource(R.string.scrap_delete)) { book.deleteSelection() }
            BarButton("undo", stringResource(R.string.scrap_undo), enabled = book.canUndo) { book.finishEditing(); book.undo() }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        val pending = book.pending
        if (pending != null) {
            Row(
                Modifier.fillMaxWidth().background(PaperTint).padding(horizontal = 14.dp, vertical = 6.dp).testTag("scrapbook-placing"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.scrap_place_hint), Modifier.weight(1f), color = Ink, fontSize = 14.sp, maxLines = 2)
                BarButton(null, stringResource(R.string.scrap_place_here), text = true, emphasized = true) { book.placeAuto() }
                BarButton(null, stringResource(R.string.scrap_cancel), text = true) { book.pending = null }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
            if (book.loaded) ScrapSheet(book, state.noteTemplate(), dispatch)
        }
        // Pages.
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            Row(
                Modifier.clip(ControlShape).border(1.dp, HairlineStrong, ControlShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarButton("left", stringResource(R.string.scrap_previous_page), enabled = book.pageIndex > 0) { book.finishEditing(); book.goTo(book.pageIndex - 1) }
                Text("${book.pageIndex + 1} / ${book.pages.size.coerceAtLeast(1)}", Modifier.widthIn(min = 64.dp).testTag("scrapbook-page"),
                    color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                BarButton("right", stringResource(R.string.scrap_next_page), enabled = book.pageIndex < book.pages.lastIndex) { book.finishEditing(); book.goTo(book.pageIndex + 1) }
            }
            Box(Modifier.clip(ControlShape).border(1.dp, HairlineStrong, ControlShape)) {
                BarButton("plus", stringResource(R.string.scrap_add_page)) { book.finishEditing(); book.addPage() }
            }
        }
    }
}

@Composable
private fun NotebookChooser(state: UiState, activeId: String, dispatch: (String) -> Unit, close: () -> Unit) {
    var title by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.studyNotebooks().forEach { notebook ->
            val current = notebook.id == activeId
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ControlShape)
                    .border(if (current) 2.dp else 1.dp, if (current) Ink else HairlineStrong, ControlShape)
                    .semantics { selected = current }
                    .clickable(role = Role.Button) { dispatch("noteSelect:${notebook.id}"); close() }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon("notes", Modifier.size(20.dp), InkSecondary)
                Text(notebook.title, Modifier.weight(1f), color = Ink, fontSize = 17.sp,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (current) Icon("done", Modifier.size(18.dp), Ink)
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ControlShape).border(1.dp, HairlineStrong, ControlShape).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon("plus", Modifier.size(20.dp), InkSecondary)
            Box(Modifier.weight(1f)) {
                if (title.isEmpty()) Text(stringResource(R.string.scrap_new_notebook), color = InkTertiary, fontSize = 17.sp)
                BasicTextField(title, { title = it.take(60) }, Modifier.fillMaxWidth().testTag("scrapbook-new-title"), singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 17.sp), cursorBrush = SolidColor(Ink))
            }
            BarButton(null, stringResource(R.string.scrap_create), text = true, emphasized = true) {
                dispatch("noteCreate:${title.trim()}")
                title = ""
                close()
            }
        }
    }
}

@Composable
private fun ModeButton(icon: String, label: String, mode: String, book: ScrapbookController) {
    val active = book.mode == mode
    Row(
        Modifier.heightIn(min = 48.dp).clip(ControlShape)
            .background(if (active) PaperTint else Color.Transparent)
            .border(if (active) 2.dp else 1.dp, if (active) Ink else HairlineStrong, ControlShape)
            .semantics { selected = active }
            .testTag("scrapbook-mode-$mode")
            .clickable(role = Role.Button) {
                book.finishEditing()
                book.mode = mode
                if (mode != "select") book.selection = emptySet()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, Modifier.size(18.dp), Ink)
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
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
        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(ControlShape)
            .then(if (emphasized) Modifier.border(1.5.dp, Ink, ControlShape) else Modifier)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), tint)
        if (text || icon == null) Text(label, color = tint, fontSize = 14.sp, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** The sheet itself, scaled to fit; everything on it is positioned in sheet units. */
@Composable
private fun ScrapSheet(book: ScrapbookController, template: String, dispatch: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val scale = with(density) { min(maxWidth.toPx() / SCRAP_WIDTH, maxHeight.toPx() / SCRAP_HEIGHT) }
        val sheetWidth = with(density) { (SCRAP_WIDTH * scale).toDp() }
        val sheetHeight = with(density) { (SCRAP_HEIGHT * scale).toDp() }
        val page = book.page
        val latest by rememberUpdatedState(book)
        var liveStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
        var band by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
        fun unit(value: Float) = with(density) { (value * scale).toDp() }
        fun font(value: Float) = with(density) { (value * scale).toSp() }
        PaperTemplateSurface(
            template,
            Modifier.size(sheetWidth, sheetHeight).shadow(1.dp).border(1.dp, HairlineStrong).testTag("scrapbook-sheet")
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
                                controller.finishEditing()
                                val points = mutableListOf(down.position)
                                liveStroke = points.toList()
                                val finished = trackDrag(down.id) { position ->
                                    points += position
                                    liveStroke = points.toList()
                                }
                                liveStroke = emptyList()
                                if (finished) {
                                    val stroke = ScrapStroke(controller.newId("s"), 3f, "#1E1D1B", points.map { it.x / scale to it.y / scale })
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
                                            controller.checkpoint()
                                        }
                                    }
                                    if (moved) {
                                        if (hitId != null) {
                                            val ids = controller.selection
                                            controller.edit(remember = false) { it.moved(ids, delta.x / scale, delta.y / scale) }
                                        } else band = down.position to down.position + total
                                    }
                                })
                                val rubber = band
                                band = null
                                if (!finished) return@awaitEachGesture
                                if (!moved) {
                                    // A tap picks one thing; tapping another adds it, so a quote and its note move together.
                                    controller.selection = when {
                                        hitId == null -> emptySet()
                                        hitId in controller.selection -> controller.selection - hitId
                                        else -> controller.selection + hitId
                                    }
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
                    draw(points, (stroke.width * scale).coerceAtLeast(1.5f), Ink)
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
                                if (abs(height - item.h) > 2f) {
                                    book.edit(remember = false) { current ->
                                        current.copy(items = current.items.map { if (it.id == item.id) it.copy(h = height) else it })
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
            val source = buildString {
                append(item.bookTitle.ifBlank { stringResource(R.string.scrap_source) })
                if (item.page > 0) append(" · ").append(stringResource(R.string.scrap_page_short, item.page))
                append(" ↗")
            }
            // The way back to the passage; the saved text stays readable even if the book is gone.
            Text(source, Modifier.clip(ControlShape).testTag("scrapbook-source").clickable(role = Role.Button, onClick = openSource)
                .padding(vertical = unit(6f)), color = InkSecondary, fontSize = font(22f), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            var focused by remember { mutableStateOf(false) }
            LaunchedEffect(item.id) { focus.requestFocus() }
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
