package io.github.zaryob.fumiha

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import androidx.compose.ui.platform.LocalConfiguration
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import kotlin.math.roundToInt

private val HIGHLIGHT_SWATCHES = listOf(Color(0xFFD4A017), Color(0xFF2E5E8E), Color(0xFF3D7051))
private const val GRIP_DRAG_INTERVAL_MS = 120L

/**
 * The selection's own layer: a grip under each end and the menu beside it. It sits above the page
 * and its gesture surface, and only its grips and menu take touches; the rest falls through.
 * [existing] is a saved mark being looked at, which has no grips and can be restyled or removed.
 */
@Composable
internal fun SelectionLayer(
    state: UiState, geometry: SelectionGeometry?, existing: Boolean, dragHandle: @Composable (() -> Unit)?, dispatch: (String) -> Unit,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (geometry != null && !existing) {
            SelectionGrip("start", geometry.start - origin, geometry.startLine, geometry.surface, dispatch)
            SelectionGrip("end", geometry.end - origin, geometry.endLine, geometry.surface, dispatch)
        }
        Box(Modifier.layout { measurable, constraints ->
            val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val margin = 12.dp.roundToPx()
            val maxX = (constraints.maxWidth - menu.width - margin).coerceAtLeast(margin)
            val maxY = (constraints.maxHeight - menu.height - margin).coerceAtLeast(margin)
            val (x, y) = if (geometry == null) {
                (constraints.maxWidth - menu.width) / 2 to maxY
            } else {
                val bounds = geometry.bounds.translate(-origin)
                // Below the selection, clear of its grips; above it when the page runs out.
                val below = (bounds.bottom + (if (existing) 12.dp else 52.dp).toPx()).roundToInt()
                val above = (bounds.top - margin - menu.height).roundToInt()
                (bounds.center.x - menu.width / 2).roundToInt().coerceIn(margin, maxX) to when {
                    below <= maxY -> below
                    above >= margin -> above
                    else -> maxY
                }
            }
            layout(constraints.maxWidth, constraints.maxHeight) { menu.place(x, y) }
        }) {
            SelectionMenu(state, existing, dragHandle, dispatch)
        }
    }
}

/**
 * Dragging a grip moves that end of the selection. The point it picks is on the text line above
 * the finger, so the finger does not hide the word being chosen.
 */
@Composable
private fun SelectionGrip(which: String, corner: Offset, lineHeight: Float, surface: Offset, dispatch: (String) -> Unit) {
    val gripPx = with(LocalDensity.current) { 44.dp.toPx() }
    val line by rememberUpdatedState(lineHeight)
    val page by rememberUpdatedState(surface)
    val send by rememberUpdatedState(dispatch)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Canvas(
        Modifier
            .offset { IntOffset((corner.x - gripPx / 2).roundToInt(), corner.y.roundToInt()) }
            .size(44.dp)
            .testTag("selection-grip-$which")
            .onGloballyPositioned { coordinates = it }
            .pointerInput(which) {
                var sentAt = 0L
                var latest: Offset? = null
                fun report() = latest?.let { send("reader:selectHandle:$which:${it.x}:${it.y}") }
                detectDragGestures(onDragEnd = { report() }) { change, _ ->
                    change.consume()
                    val root = coordinates?.takeIf { it.isAttached }?.localToRoot(change.position) ?: return@detectDragGestures
                    latest = Offset(root.x - page.x, root.y - page.y - gripPx / 2 - line / 2)
                    if (change.uptimeMillis - sentAt >= GRIP_DRAG_INTERVAL_MS) {
                        sentAt = change.uptimeMillis
                        report()
                    }
                }
            },
    ) {
        val x = size.width / 2
        val knob = 8.dp.toPx()
        drawLine(Color.Black, Offset(x, 0f), Offset(x, knob), 2.dp.toPx())
        drawCircle(Color.Black, knob, Offset(x, knob * 2))
    }
}

/**
 * Beside the passage: highlight it, or take it to the notebook. Everything else — the other
 * marks, the dictionary, copying, sharing — is one step further, behind the last button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionMenu(state: UiState, existing: Boolean, dragHandle: @Composable (() -> Unit)?, dispatch: (String) -> Unit) {
    val swatch = if (state.color) HIGHLIGHT_SWATCHES[state.i("r.hlc").coerceIn(0, 2)].copy(alpha = .45f) else Color.Black.copy(alpha = .2f)
    var more by remember(existing) { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val maxMenuWidth = (LocalConfiguration.current.screenWidthDp.dp - 24.dp).coerceAtLeast(320.dp)
    val baseMenuWidth = when {
        more -> 428.dp
        !existing && dragHandle != null -> 432.dp
        else -> 380.dp
    }
    Column(
        Modifier
            .width(minOf(baseMenuWidth, maxMenuWidth))
            .shadow(6.dp, CardShape)
            .clip(CardShape)
            .background(PaperLift)
            .border(1.dp, Ink, CardShape)
            .consumeBackgroundTaps()
            .testTag("selection-menu")
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!existing) {
                StripAction(null, stringResource(R.string.tools_highlight), "selection-style-highlight", Modifier.weight(1f)) {
                    dispatch("markSelection:highlight")
                }
                Box(Modifier.width(1.dp).height(28.dp).background(HairlineStrong))
            }
            StripAction("bookmark", stringResource(R.string.scrap_add_to_notebook), "selection-add-notebook", Modifier.weight(1.5f)) {
                dispatch(if (landscape) "scrapAdd:split" else "scrapAdd:full")
            }
            dragHandle?.invoke()
            Box(Modifier.width(1.dp).height(28.dp).background(HairlineStrong))
            StripAction("more", stringResource(R.string.scrap_more), "selection-more", Modifier.width(64.dp), iconOnly = true, active = more) {
                more = !more
            }
        }
        if (more) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(0.75.dp).background(HairlineStrong))
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StyleButton("underline", stringResource(R.string.tools_underline), swatch, dispatch)
                if (existing) StyleButton("highlight", stringResource(R.string.tools_highlight), swatch, dispatch)
                StyleButton("strike", stringResource(R.string.tools_sel_strike), swatch, dispatch)
                StyleButton("wavy", stringResource(R.string.tools_sel_wavy), swatch, dispatch)
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.color) {
                    val colorLabels = listOf(
                        R.string.tools_sel_yellow,
                        R.string.tools_sel_blue,
                        R.string.tools_sel_green,
                    )
                    HIGHLIGHT_SWATCHES.forEachIndexed { index, color ->
                        val active = state.i("r.hlc") == index
                        val label = stringResource(colorLabels.getOrElse(index) { R.string.tools_sel_color })
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .semantics { contentDescription = label; if (active) selected = true }
                                .clickable(role = Role.Button) { dispatch("set:r.hlc:$index") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(26.dp).clip(CircleShape).background(color)
                                    .border(if (active) 2.5.dp else 1.dp, if (active) Ink else HairlineStrong, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) Icon("done", Modifier.size(14.dp), Ink)
                            }
                        }
                    }
                }
                if (existing) {
                    Box(Modifier.weight(1f))
                    val label = stringResource(R.string.tools_sel_remove)
                    Box(
                        Modifier.size(48.dp).clip(ControlShape).testTag("selection-remove")
                            .semantics { contentDescription = label }
                            .clickable(role = Role.Button) { dispatch("annotationDelete:${state.s("r.tool.id")}") },
                        contentAlignment = Alignment.Center,
                    ) { Icon("eraser", Modifier.size(22.dp), Ink) }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), maxItemsInEachRow = 5) {
                MenuAction("copy", stringResource(R.string.tools_copy_selection), "copySelection", dispatch)
                MenuAction("note", stringResource(R.string.tools_sel_note), "noteTool", dispatch)
                MenuAction("dict", stringResource(R.string.tools_dictionary), "dictionary", dispatch)
                MenuAction("share", stringResource(R.string.tools_share_selection), "shareSelection", dispatch)
                if (state.b("r.searchSupported")) {
                    MenuAction("search", stringResource(R.string.tools_search_selection), "findSelection", dispatch)
                }
            }
        }
    }
}

@Composable
private fun StripAction(
    icon: String?,
    label: String,
    tag: String,
    modifier: Modifier,
    iconOnly: Boolean = false,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier.height(48.dp).clip(ControlShape).background(if (active) PaperTint else Color.Transparent).testTag(tag)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), Ink)
        if (!iconOnly) Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Style preset button combining a visual preview stroke with its plain-language label. */
@Composable
private fun StyleButton(style: String, label: String, swatch: Color, dispatch: (String) -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(ControlShape).border(0.75.dp, HairlineStrong, ControlShape)
            .testTag("selection-style-$style")
            .semantics { contentDescription = label }
            .clickable(role = Role.Button) { dispatch("markSelection:$style") }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(22.dp, 18.dp).drawBehind { drawStyleSample(style, swatch) },
        )
        Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

private fun DrawScope.drawStyleSample(style: String, swatch: Color) {
    val stroke = 2.dp.toPx()
    when (style) {
        "highlight" -> drawRoundRect(swatch, cornerRadius = CornerRadius(3.dp.toPx()))
        "underline" -> drawLine(Ink, Offset(2f, size.height), Offset(size.width - 2f, size.height), stroke)
        "strike" -> drawLine(Ink, Offset(0f, size.height * .54f), Offset(size.width, size.height * .54f), stroke)
        "wavy" -> {
            val wave = 3.dp.toPx()
            val path = Path().apply {
                moveTo(0f, size.height)
                var x = 0f
                var up = true
                while (x < size.width) {
                    val next = minOf(x + wave * 2, size.width)
                    quadraticTo((x + next) / 2, size.height + if (up) -wave else wave, next, size.height)
                    x = next
                    up = !up
                }
            }
            drawPath(path, Ink, style = Stroke(stroke * .75f))
        }
    }
}

@Composable
private fun MenuAction(icon: String, label: String, action: String, dispatch: (String) -> Unit) {
    Column(
        Modifier.width(72.dp).clip(ControlShape).testTag("selection-action-$action")
            .clickable(role = Role.Button) { dispatch(action) }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, Modifier.size(22.dp), Ink)
        Text(label, color = InkSecondary, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}
