package io.github.zaryob.fumiha.prototype.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.penEraseMode
import io.github.zaryob.fumiha.prototype.data.PEN_WIDTH_MAX
import io.github.zaryob.fumiha.prototype.data.PEN_WIDTH_MIN
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.inkMultipliesOntoPage
import io.github.zaryob.fumiha.prototype.data.inkStrokeOpacity
import io.github.zaryob.fumiha.prototype.data.penToolWidth
import io.github.zaryob.fumiha.prototype.data.penWidthAtFraction
import io.github.zaryob.fumiha.prototype.data.penWidthFraction
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.DisabledInk
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import io.github.zaryob.fumiha.prototype.ui.tr
import kotlin.math.roundToInt

private val BarShape = RoundedCornerShape(18.dp)
private val PanelShape = RoundedCornerShape(14.dp)
private val BarThickness = 64.dp
private val BarEdge = 8.dp
private val NeutralInk = listOf("#000", "#1E1D1B", "#777", "#8C867C")

/**
 * Floating pen tools: a collapsed pen button, or the bar with its settings panel on the side that
 * faces the page. The bar and the panel register separate overlay bounds, so on BOOX each is
 * excluded from raw pen input on its own and both stay usable with a finger under touch lock.
 */
@Composable
internal fun PenBar(state: UiState, modifier: Modifier, maxWidth: Dp, maxHeight: Dp, dockOverride: String? = null) {
    val live = state.catalog != null
    val book = state.i("r.book")
    val isSplit = live && state.s("r.split") == "ink" && state.s("r.pen.surface") != "page"
    val area = if (isSplit) "split" else "page"
    val inkPath = if (isSplit) "r.splitInk.$book" else "r.ink.$book:${state.i("r.page")}"
    val hasInk = state.ink(split = isSplit).isNotEmpty()
    val hasUndo = if (live) state.b("r.inkHistory.$inkPath.undo") else hasInk
    val hasRedo = if (live) state.b("r.inkHistory.$inkPath.redo") else state.redoInk(split = isSplit).isNotEmpty()
    val tool = state.s("r.pen.tool")
    val expanded = state.b("r.pen.on") && state.penExpanded()
    val dock = dockOverride ?: state.penDock()
    val tag = if (tool == "eraser") "reader-eraser" else "reader-pen"

    if (!expanded) {
        var dragOffset by remember(dock) { mutableStateOf(Offset.Zero) }
        val sphereLabel = stringResource(R.string.reader_pen_sphere)
        Box(
            modifier
                .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
                .registerOverlayBounds("penBar")
                .testTag(tag)
                .padding(14.dp)
                .pointerInput(dock) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        dragOffset += dragAmount
                    }
                }
                .shadow(3.dp, CircleShape, clip = false)
                .size(48.dp)
                .clip(CircleShape)
                .background(PaperLift)
                .border(if (state.b("r.pen.on")) 1.5.dp else 0.75.dp, if (state.b("r.pen.on")) Ink else HairlineStrong, CircleShape)
                .semantics { contentDescription = sphereLabel }
                .action("penSphere"),
            contentAlignment = Alignment.Center,
        ) {
            // With the pen on, the button shows the tool in hand; a tap opens the bar to change it.
            val penOn = state.b("r.pen.on")
            when {
                penOn && tool == "shapes" -> PenShapeGlyph(state.penShape(), Ink, Modifier.size(26.dp))
                penOn -> Icon(penToolIcon(tool), Modifier.size(28.dp), Ink)
                else -> Icon("pen", Modifier.size(28.dp), InkSecondary)
            }
        }
        return
    }

    val panel = state.penPanel()
    val vertical = dock == "left" || dock == "right"
    val root = modifier.padding(BarEdge).testTag(tag)
    val strip: @Composable (Dp) -> Unit = { length ->
        PenStrip(
            state = state,
            vertical = vertical,
            dock = dock,
            maxLength = length,
            undoAction = if (live) "undo:$area" else "undo",
            redoAction = if (live) "redo:$area" else "redo",
            hasUndo = hasUndo,
            hasRedo = hasRedo,
        )
    }
    val settings: @Composable (Dp, Dp) -> Unit = { width, height ->
        if (panel != null) {
            PenPanel(
                state = state,
                kind = panel,
                width = width,
                maxHeight = height,
                hasInk = hasInk,
                clearAction = if (live) "clearink:$area" else "clearink",
            )
        }
    }
    if (vertical) {
        val length = (maxHeight - BarEdge * 2).coerceAtLeast(120.dp)
        val panelWidth = (maxWidth - BarThickness - BarEdge * 3).coerceAtMost(304.dp).coerceAtLeast(160.dp)
        Row(root, horizontalArrangement = Arrangement.spacedBy(BarEdge), verticalAlignment = Alignment.CenterVertically) {
            if (dock == "right") settings(panelWidth, length)
            strip(length)
            if (dock == "left") settings(panelWidth, length)
        }
    } else {
        val length = (maxWidth - BarEdge * 2).coerceAtLeast(160.dp)
        val panelWidth = length.coerceAtMost(328.dp)
        val panelHeight = (maxHeight - BarThickness - BarEdge * 3).coerceAtLeast(120.dp)
        Column(root, verticalArrangement = Arrangement.spacedBy(BarEdge), horizontalAlignment = Alignment.CenterHorizontally) {
            if (dock == "bottom") settings(panelWidth, panelHeight)
            strip(length)
            if (dock != "bottom") settings(panelWidth, panelHeight)
        }
    }
}

@Composable
private fun PenStrip(
    state: UiState,
    vertical: Boolean,
    dock: String,
    maxLength: Dp,
    undoAction: String,
    redoAction: String,
    hasUndo: Boolean,
    hasRedo: Boolean,
) {
    val tool = state.s("r.pen.tool")
    val sub = state.penSub()
    val container = Modifier
        .registerOverlayBounds("penBar")
        .shadow(4.dp, BarShape, clip = false)
        .clip(BarShape)
        .background(PaperLift)
        .border(0.75.dp, HairlineStrong, BarShape)
        .consumeBackgroundTaps()
    val items: @Composable () -> Unit = {
        val collapseIcon = when (dock) {
            "right" -> "left"
            "left" -> "right"
            else -> "fold"
        }
        PenBarButton(collapseIcon, stringResource(R.string.reader_pen_collapse), "penSphere")
        for (index in 0..2) PenSlotButton(state, index)
        PenBarDivider(vertical)
        PenBarButton("eraser", tr("Silgi"), "penTool:eraser", selected = tool == "eraser")
        PenBarButton("shapes", stringResource(R.string.reader_pen_shapes), "penTool:shapes", selected = tool == "shapes") {
            PenShapeGlyph(state.penShape(), Ink, Modifier.size(26.dp))
        }
        PenBarButton("lasso", stringResource(R.string.reader_pen_lasso), "penTool:lasso", selected = tool == "lasso")
        PenBarDivider(vertical)
        PenBarButton("undo", tr("Geri al"), undoAction, disabled = !hasUndo)
        PenBarButton("redo", stringResource(R.string.reader_pen_redo), redoAction, disabled = !hasRedo)
        PenBarButton(
            "more", stringResource(R.string.reader_pen_more), "penSub:more",
            selected = sub == "more" || sub == "dock" || tool == "underline" || tool == "strike",
            badge = "lock".takeIf { state.penPalmLock() },
        )
        PenBarDivider(vertical)
        PenBarButton("close", stringResource(R.string.reader_pen_done), "pendone")
    }
    if (vertical) {
        Column(
            container.width(BarThickness).heightIn(max = maxLength).verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) { items() }
    } else {
        Row(
            container.height(BarThickness).widthIn(max = maxLength).horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { items() }
    }
}

@Composable
private fun PenBarDivider(vertical: Boolean) {
    if (vertical) Box(Modifier.padding(vertical = 3.dp).width(28.dp).height(1.dp).background(HairlineStrong))
    else Box(Modifier.padding(horizontal = 3.dp).width(1.dp).height(28.dp).background(HairlineStrong))
}

/** Selection is a frame plus tint, so it reads on a greyscale panel without relying on colour. */
private fun Modifier.penSelection(selected: Boolean, shape: RoundedCornerShape = ControlShape): Modifier = this
    .clip(shape)
    .background(if (selected) PaperTint else Color.Transparent)
    .border(if (selected) 1.5.dp else 0.dp, if (selected) Ink else Color.Transparent, shape)

@Composable
private fun PenBarButton(
    icon: String,
    label: String,
    action: String,
    selected: Boolean = false,
    disabled: Boolean = false,
    badge: String? = null,
    glyph: (@Composable () -> Unit)? = null,
) {
    val fg = if (disabled) DisabledInk else Ink
    Box(
        Modifier
            .size(48.dp)
            .penSelection(selected && !disabled)
            .semantics {
                contentDescription = label
                if (selected) this.selected = true
            }
            .action(action, enabled = !disabled, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph != null) glyph() else Icon(icon, Modifier.size(26.dp), fg)
        if (badge != null) Icon(badge, Modifier.align(Alignment.TopEnd).padding(3.dp).size(14.dp), fg)
    }
}

private fun UiState.displayInk(hex: String): Color = if (color || hex in NeutralInk) swatch(hex) else Ink

@Composable
private fun penTipLabel(tip: String): String = when (tip) {
    "brush" -> tr("Fırça")
    "ballpoint" -> stringResource(R.string.reader_pen_ballpoint)
    "pencil" -> stringResource(R.string.reader_pen_pencil)
    "marker" -> stringResource(R.string.reader_marker_pen)
    "charcoal" -> stringResource(R.string.reader_charcoal_pen)
    else -> stringResource(R.string.reader_pen_fountain)
}

private fun penToolIcon(tool: String): String = when (tool) {
    "eraser" -> "eraser"
    "lasso" -> "lasso"
    "underline", "strike" -> "highlighter"
    else -> penTipIcon(tool)
}

private fun penTipIcon(tip: String): String = when (tip) {
    "brush" -> "brush"
    "ballpoint" -> "ballpoint"
    "pencil" -> "pencil"
    "marker" -> "highlighter"
    "charcoal" -> "charcoal"
    else -> "pen"
}

@Composable
private fun PenSlotButton(state: UiState, index: Int) {
    val preset = state.penPreset(index)
    val selected = index == state.i("r.pen.slot") && state.s("r.pen.tool") == preset.tool
    val label = stringResource(R.string.reader_pen_preset, index + 1)
    val detail = stringResource(R.string.reader_pen_slot_state, penTipLabel(preset.tool), preset.width)
    val lineColor = state.displayInk(preset.color)
    Column(
        Modifier
            .width(56.dp)
            .heightIn(min = 48.dp)
            .penSelection(selected)
            .semantics {
                contentDescription = label
                stateDescription = detail
                if (selected) this.selected = true
            }
            .action("penPreset:$index", role = Role.Button)
            .padding(vertical = 3.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(penTipIcon(preset.tool), Modifier.size(22.dp), Ink)
        // A short sample stroke carries the slot's colour and thickness onto the bar.
        Canvas(Modifier.padding(top = 2.dp).size(width = 28.dp, height = 8.dp)) {
            val stroke = penToolWidth(preset.tool, preset.width.toFloat()).dp.toPx().coerceIn(1.5.dp.toPx(), size.height)
            val inset = stroke / 2f
            drawLine(lineColor, Offset(inset, size.height / 2f), Offset(size.width - inset, size.height / 2f),
                strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun PenPanel(
    state: UiState,
    kind: String,
    width: Dp,
    maxHeight: Dp,
    hasInk: Boolean,
    clearAction: String,
) {
    Column(
        Modifier
            .registerOverlayBounds("penPanel")
            .width(width)
            .heightIn(max = maxHeight)
            .shadow(4.dp, PanelShape, clip = false)
            .clip(PanelShape)
            .background(PaperLift)
            .border(0.75.dp, HairlineStrong, PanelShape)
            .consumeBackgroundTaps()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
            .testTag("reader-pen-panel-$kind"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (kind) {
            "style" -> PenStylePanel(state)
            "eraser" -> PenEraserPanel(state, hasInk, clearAction)
            "shapes" -> PenShapesPanel(state)
            "lasso" -> {
                PanelTitle(stringResource(R.string.reader_pen_lasso))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(R.string.reader_pen_lasso_capture), "lassoNote", selected = true, horizontalPadding = 10.dp)
                    T("İptal", "lassoCancel", horizontalPadding = 10.dp)
                }
            }
            "dock" -> PenDockPanel(state)
            else -> PenMorePanel(state)
        }
    }
}

@Composable
private fun PanelTitle(text: String) {
    Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun PanelLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun PanelRule() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
}

@Composable
private fun PenStylePanel(state: UiState) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val slot = state.i("r.pen.slot")
    val tool = state.s("r.pen.tool")
    val committed = state.i("r.pen.w", 3).coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
    // The dragged value lives here until the gesture ends; only the panel redraws while it moves.
    var draft by remember(slot) { mutableStateOf<Int?>(null) }
    val shown = draft ?: committed

    PanelTitle(stringResource(R.string.reader_pen_settings))
    PanelRule()
    PanelLabel(stringResource(R.string.reader_pen_tip))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("pen", "brush", "ballpoint", "pencil", "marker", "charcoal").chunked(3).forEach { rowTips ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowTips.forEach { tip ->
                    val label = penTipLabel(tip)
                    val active = tool == tip
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .penSelection(active)
                            .semantics {
                                contentDescription = label
                                if (active) selected = true
                            }
                            .action("penPresetTip:$tip", role = Role.Button)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Icon(penTipIcon(tip), Modifier.size(22.dp), Ink)
                        Text(label, color = Ink, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PanelLabel(tr("Kalınlık"), Modifier.weight(1f))
        Text("$shown", color = InkSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    Column {
        PenWidthSlider(
            committed = committed,
            shown = shown,
            onPreview = { draft = it },
            onCommit = { dispatch("set:r.pen.w:$it") },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.reader_pen_thin), color = InkSecondary, fontSize = 13.sp)
            Text(stringResource(R.string.reader_pen_thick), color = InkSecondary, fontSize = 13.sp)
        }
    }
    PanelRule()
    PanelLabel(stringResource(R.string.reader_pen_color))
    PenColorRow(state)
    PanelRule()
    PenSampleStroke(tool, shown, state.displayInk(state.s("r.pen.color", "#1E1D1B")))
}

/**
 * One tapered rail with a round thumb. The whole 48 dp tall rail is the target: a tap jumps to
 * that point, and a drag stays with the slider until the pointer lifts, even outside the rail.
 * [onPreview] follows the finger or pen, [onCommit] fires once on release, and a cancelled
 * gesture drops the preview so the last saved value shows again.
 */
@Composable
private fun PenWidthSlider(committed: Int, shown: Int, onPreview: (Int?) -> Unit, onCommit: (Int) -> Unit) {
    val label = tr("Kalınlık")
    val valueText = stringResource(R.string.reader_pen_width_value, shown)
    val saved by rememberUpdatedState(committed)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    var focused by remember { mutableStateOf(false) }
    val thumbRadius = 11.dp
    fun step(delta: Int): Boolean {
        val next = (saved + delta).coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
        if (next != saved) commit(next)
        return true
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("reader-pen-width")
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(
                    shown.toFloat(), PEN_WIDTH_MIN.toFloat()..PEN_WIDTH_MAX.toFloat(), PEN_WIDTH_MAX - PEN_WIDTH_MIN - 1,
                )
                setProgress { target ->
                    val next = target.roundToInt().coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
                    if (next != saved) commit(next)
                    true
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight, Key.DirectionUp, Key.Plus, Key.Equals -> step(1)
                    Key.DirectionLeft, Key.DirectionDown, Key.Minus -> step(-1)
                    Key.MoveHome -> step(PEN_WIDTH_MIN - saved)
                    Key.MoveEnd -> step(PEN_WIDTH_MAX - saved)
                    else -> false
                }
            }
            .focusable()
            .pointerInput(Unit) {
                val inset = thumbRadius.toPx()
                fun valueAt(x: Float) = penWidthAtFraction((x - inset) / (size.width - inset * 2f))
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var value = valueAt(down.position.x)
                    var finished = false
                    try {
                        preview(value)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // A cancelled gesture arrives as an already-consumed lift.
                                finished = !change.isConsumed
                                break
                            }
                            value = valueAt(change.position.x)
                            preview(value)
                            change.consume()
                        }
                        if (finished && value != saved) commit(value)
                    } finally {
                        preview(null)
                    }
                }
            },
    ) {
        val radius = thumbRadius.toPx()
        val centerY = size.height / 2f
        val start = radius
        val end = size.width - radius
        val thin = 1.dp.toPx()
        val thick = 7.dp.toPx()
        val rail = Path().apply {
            moveTo(start, centerY - thin)
            lineTo(end, centerY - thick)
            arcTo(Rect(end - thick, centerY - thick, end + thick, centerY + thick), -90f, 180f, false)
            lineTo(start, centerY + thin)
            close()
        }
        drawPath(rail, Ink)
        val thumb = Offset(start + penWidthFraction(shown) * (end - start), centerY)
        drawCircle(PaperLift, radius, thumb)
        drawCircle(Ink, radius, thumb, style = Stroke(1.5.dp.toPx()))
        if (focused) drawCircle(Ink, radius + 4.dp.toPx(), thumb, style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun PenColorRow(state: UiState) {
    val colors = if (state.color) listOf(
        "#1E1D1B" to "Siyah", "#2E5E8E" to "Mavi", "#D4A017" to "Sarı", "#B84336" to "Kırmızı", "#3D7051" to "Yeşil",
    ) else listOf("#1E1D1B" to "Siyah", "#8C867C" to "Gri")
    val active = state.s("r.pen.color")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        colors.forEach { (hex, name) ->
            val selected = active == hex || (hex == "#1E1D1B" && active == "#000") || (hex == "#8C867C" && active == "#777")
            val label = tr(name)
            val fill = swatch(hex)
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(ControlShape)
                    .semantics {
                        contentDescription = label
                        if (selected) this.selected = true
                    }
                    .action("set:r.pen.color:$hex", role = Role.Button),
                contentAlignment = Alignment.Center,
            ) {
                // The ring and check mark the choice without relying on hue.
                if (selected) Box(Modifier.size(42.dp).border(2.dp, Ink, CircleShape))
                Box(Modifier.size(32.dp).clip(CircleShape).background(fill).border(1.dp, HairlineStrong, CircleShape))
                if (selected) Icon("done", Modifier.size(18.dp), if (fill.luminance() > 0.45f) Ink else Paper)
            }
        }
    }
}

@Composable
private fun PenSampleStroke(tool: String, width: Int, color: Color) {
    val label = stringResource(R.string.reader_pen_sample)
    val marker = inkMultipliesOntoPage(tool)
    Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = if (marker) Alignment.Center else Alignment.TopCenter) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = penToolWidth(tool, width.toFloat()).dp.toPx().coerceAtMost(size.height * 0.6f)
            val y = if (marker) size.height / 2f else size.height - stroke / 2f - 4.dp.toPx()
            val bend = if (marker) 2.dp.toPx() else 5.dp.toPx()
            val edge = 12.dp.toPx() + stroke / 2f
            val line = Path().apply {
                moveTo(edge, y)
                cubicTo(size.width * 0.35f, y - bend, size.width * 0.65f, y + bend, size.width - edge, y)
            }
            drawPath(
                line,
                color.copy(alpha = inkStrokeOpacity(tool, width.toFloat())),
                style = Stroke(stroke, cap = StrokeCap.Round),
                blendMode = if (marker) BlendMode.Multiply else BlendMode.SrcOver,
            )
        }
        Text(label, color = Ink, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = 18.sp)
    }
}

@Composable
private fun PenRow(
    icon: String,
    label: String,
    modifier: Modifier = Modifier,
    framed: Boolean = false,
    selected: Boolean = false,
    disabled: Boolean = false,
    state: String? = null,
    trailing: String? = null,
) {
    val fg = if (disabled) DisabledInk else Ink
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(ControlShape)
            .background(if (selected) PaperTint else Color.Transparent)
            .border(
                if (framed && selected) 1.5.dp else if (framed) 0.75.dp else 0.dp,
                if (framed && selected) Ink else if (framed) HairlineStrong else Color.Transparent,
                ControlShape,
            )
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, Modifier.size(24.dp), fg)
        Text(label, Modifier.weight(1f), color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        if (state != null) Text(state, color = InkSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (trailing != null) Icon(trailing, Modifier.size(20.dp), fg)
    }
}

private fun Modifier.choice(selected: Boolean): Modifier = semantics { if (selected) this.selected = true }

@Composable
private fun PenEraserPanel(state: UiState, hasInk: Boolean, clearAction: String) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val mode = penEraseMode(state.s("r.pen.erase"))
    var confirming by remember { mutableStateOf(false) }
    PanelTitle(tr("Silgi"))
    PenRow("eraser", tr("Çizgiyi sil"), Modifier.choice(mode == "stroke").action("set:r.pen.erase:stroke"),
        framed = true, selected = mode == "stroke", trailing = "done".takeIf { mode == "stroke" })
    PenRow("eraser", tr("Değdiği yeri sil"), Modifier.choice(mode == "partial").action("set:r.pen.erase:partial"),
        framed = true, selected = mode == "partial", trailing = "done".takeIf { mode == "partial" })
    PenRow("lasso", tr("Alanı sil"), Modifier.choice(mode == "area").action("set:r.pen.erase:area"),
        framed = true, selected = mode == "area", trailing = "done".takeIf { mode == "area" })
    PanelRule()
    if (confirming && hasInk) {
        Text(stringResource(R.string.reader_pen_clear_question), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (state.catalog != null) {
            Text(stringResource(R.string.reader_pen_clear_undo_hint), color = InkSecondary, fontSize = 13.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton(tr("Vazgeç"), filled = false, tag = "reader-pen-clear-cancel") { confirming = false }
            PanelButton(stringResource(R.string.reader_pen_clear_confirm), filled = true, tag = "reader-pen-clear-confirm") {
                confirming = false
                dispatch(clearAction)
            }
        }
    } else {
        PenRow(
            "trash", stringResource(R.string.reader_pen_clear),
            Modifier.testTag("reader-pen-clear").clickable(enabled = hasInk, role = Role.Button) { confirming = true },
            disabled = !hasInk,
        )
    }
}

@Composable
private fun PanelButton(label: String, filled: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(ControlShape)
            .background(if (filled) Ink else Color.Transparent)
            .border(1.dp, if (filled) Ink else HairlineStrong, ControlShape)
            .testTag(tag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (filled) Paper else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The shape as it is drawn: the same picture in the list and, once picked, on the bar. */
@Composable
private fun PenShapeGlyph(shape: String, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        val pad = 3.dp.toPx()
        when (shape) {
            "rect" -> drawRect(color, Offset(pad, pad), Size(size.width - pad * 2, size.height - pad * 2), style = stroke)
            "circle" -> drawCircle(color, size.minDimension / 2f - pad, style = stroke)
            else -> drawLine(color, Offset(pad, size.height - pad), Offset(size.width - pad, pad),
                strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun PenShapesPanel(state: UiState) {
    val activeShape = state.penShape()
    val lineColor = state.displayInk(state.s("r.pen.color", "#1E1D1B"))
    PanelTitle(stringResource(R.string.reader_pen_shapes))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "line" to stringResource(R.string.reader_pen_shape_line),
            "rect" to stringResource(R.string.reader_pen_shape_rect),
            "circle" to stringResource(R.string.reader_pen_shape_circle),
        ).forEach { (key, label) ->
            val active = activeShape == key
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 76.dp)
                    .clip(ControlShape)
                    .background(if (active) PaperTint else Color.Transparent)
                    .border(if (active) 1.5.dp else 0.75.dp, if (active) Ink else HairlineStrong, ControlShape)
                    .choice(active)
                    .action("penShape:$key", role = Role.Button)
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                PenShapeGlyph(key, lineColor, Modifier.size(30.dp))
                Text(label, color = Ink, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
    PanelRule()
    PanelLabel(stringResource(R.string.reader_pen_color))
    PenColorRow(state)
}

@Composable
private fun PenMorePanel(state: UiState) {
    val locked = state.penPalmLock()
    PanelTitle(stringResource(R.string.reader_pen_more))
    val lockState = stringResource(if (locked) R.string.reader_pen_on else R.string.reader_pen_off)
    PenRow("lock", stringResource(R.string.reader_pen_palm_lock),
        Modifier.semantics { stateDescription = lockState; if (locked) selected = true }.action("penPalm"),
        selected = locked, state = lockState)
    PanelRule()
    PenRow("drag", stringResource(R.string.reader_pen_dock), Modifier.action("penSub:dock"), trailing = "right")
}

@Composable
private fun PenDockPanel(state: UiState) {
    val dock = state.penDock()
    PanelTitle(stringResource(R.string.reader_pen_dock))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "left" to stringResource(R.string.reader_pen_dock_left_short),
            "top" to stringResource(R.string.reader_pen_dock_top_short),
            "bottom" to stringResource(R.string.reader_pen_dock_bottom_short),
            "right" to stringResource(R.string.reader_pen_dock_right_short),
        ).forEach { (key, label) ->
            val active = dock == key
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(ControlShape)
                    .background(if (active) PaperTint else Color.Transparent)
                    .border(if (active) 1.5.dp else 0.75.dp, if (active) Ink else HairlineStrong, ControlShape)
                    .semantics {
                        contentDescription = label
                        if (active) selected = true
                    }
                    .action("penDock:$key", role = Role.Button),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = Ink, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
