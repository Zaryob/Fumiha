package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.reader.R as ReaderR
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import kotlin.math.roundToInt

private val HIGHLIGHT_SWATCHES = listOf(Color(0xFFD4A017), Color(0xFF2E5E8E), Color(0xFF3D7051), Color(0xFFB5527A))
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
        if (geometry != null && !existing && geometry.grips) {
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
 * Flat E Ink strip anchored right below the passage. The marks come first and each is one tap,
 * shown the way it will look on the page; the colour for them sits right below. Notebook, note,
 * copy and dictionary follow, and the rarer actions wait behind ···.
 */
@Composable
private fun SelectionMenu(state: UiState, existing: Boolean, dragHandle: @Composable (() -> Unit)?, dispatch: (String) -> Unit) {
    val swatch = if (state.color) HIGHLIGHT_SWATCHES[state.i("r.hlc").coerceIn(HIGHLIGHT_SWATCHES.indices)].copy(alpha = .45f) else Ink.copy(alpha = .18f)
    var more by remember(existing) { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val maxMenuWidth = (LocalConfiguration.current.screenWidthDp.dp - 24.dp).coerceAtLeast(300.dp)
    Column(
        Modifier
            .width(minOf(SELECTION_MENU_WIDTH, maxMenuWidth))
            .background(Paper)
            .border(1.dp, Ink)
            .consumeBackgroundTaps()
            .testTag("selection-menu"),
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                "highlight" to R.string.tools_highlight,
                "underline" to R.string.tools_underline,
                "strike" to R.string.tools_sel_strike,
                "wavy" to R.string.tools_sel_wavy,
            ).forEachIndexed { index, (style, label) ->
                if (index > 0) StripDivider()
                MarkCell(style, stringResource(label), swatch, Modifier.weight(1f)) { dispatch("markSelection:$style") }
            }
        }
        if (state.color) SelectionColorRow(state, dispatch)
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .drawBehind {
                    val s = 1.dp.toPx()
                    drawLine(HairlineStrong, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StripCell(
                text = stringResource(R.string.scrap_add_to_notebook),
                tag = "selection-add-notebook",
                modifier = Modifier.weight(1.4f),
            ) { dispatch(if (landscape) "scrapAdd:split" else "scrapAdd:full") }
            StripDivider()
            StripCell(stringResource(R.string.tools_sel_note), "selection-action-noteTool", Modifier.weight(1f)) {
                dispatch("noteTool")
            }
            StripDivider()
            StripCell(stringResource(R.string.tools_copy_selection), "selection-action-copySelection", Modifier.weight(1f)) {
                dispatch("copySelection")
            }
            if (existing) {
                StripDivider()
                StripCell(
                    text = stringResource(R.string.tools_sel_remove),
                    tag = "selection-remove",
                    modifier = Modifier.weight(1.1f),
                ) { dispatch("annotationDelete:${state.s("r.tool.id")}") }
            }
            if (!existing && dragHandle != null) {
                StripDivider()
                dragHandle()
            }
            StripDivider()
            StripCell(
                text = "···",
                tag = "selection-more",
                modifier = Modifier.width(54.dp),
                accessibilityLabel = stringResource(ReaderR.string.scrap_more),
                active = more,
            ) { more = !more }
        }
        if (!existing && state.b("r.ttsHere")) {
            val listen = stringResource(R.string.tools_listen_here)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .drawBehind {
                        val s = 1.dp.toPx()
                        drawLine(HairlineStrong, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                    }
                    .testTag("selection-listen")
                    .semantics { contentDescription = listen }
                    .clickable(interactionSource = null, indication = null, role = Role.Button) { dispatch("ttsHere") },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon("speak", Modifier.size(20.dp), Ink)
                Text(listen, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        if (more) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val s = 1.dp.toPx()
                        drawLine(HairlineStrong, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                    }
                    .padding(horizontal = 16.dp),
            ) {
                SelectionListRow(stringResource(R.string.tools_dictionary), "dictionary", dispatch)
                SelectionListRow(stringResource(R.string.tools_translate), "translateSelection", dispatch)
                if (state.b("r.searchSupported")) {
                    SelectionListRow(stringResource(R.string.tools_search_selection), "findSelection", dispatch)
                }
                if (state.b("r.ttsHere") && SpokenNames.named(state.s("r.tool.text")).isNotEmpty()) {
                    SelectionListRow(stringResource(ReaderR.string.tools_name_fix), "ttsName", dispatch)
                }
                SelectionListRow(stringResource(R.string.tools_share_selection), "shareSelection", dispatch, lastRow = true)
            }
        }
    }
}

private val SELECTION_MENU_WIDTH = 460.dp

@Composable
private fun StripDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(HairlineStrong))
}

/** One mark, written in the style it puts on the page, so it reads at a glance without an icon. */
@Composable
private fun MarkCell(style: String, label: String, swatch: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .testTag("selection-style-$style")
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            modifier = Modifier.markSample(style, swatch),
            color = Ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The highlight colours, each with its name: on a colour E Ink panel the swatches alone are pale
 * and close to one another. A colour is one tap, as the marks above it are: it highlights the
 * passage in that colour, or recolours the saved mark, and stays the colour for the next one.
 */
@Composable
private fun SelectionColorRow(state: UiState, dispatch: (String) -> Unit) {
    val colorLabels = listOf(
        R.string.tools_sel_yellow,
        R.string.tools_sel_blue,
        R.string.tools_sel_green,
        R.string.tools_sel_pink,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .drawBehind {
                val s = 1.dp.toPx()
                drawLine(HairlineStrong, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HIGHLIGHT_SWATCHES.forEachIndexed { index, color ->
            val active = state.i("r.hlc") == index
            val label = stringResource(colorLabels.getOrElse(index) { R.string.tools_sel_color })
            if (index > 0) StripDivider()
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("selection-color-$index")
                    .semantics(mergeDescendants = true) { if (active) selected = true }
                    .clickable(role = Role.Button) {
                        dispatch("set:r.hlc:$index")
                        dispatch("markSelection:highlight")
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .then(if (active) Modifier.border(2.dp, Ink).padding(3.dp) else Modifier)
                        .size(width = 22.dp, height = 14.dp)
                        .background(color)
                        .border(1.dp, Ink),
                )
                Text(
                    label,
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StripCell(
    text: String,
    tag: String,
    modifier: Modifier,
    accessibilityLabel: String = text,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(48.dp)
            .testTag(tag)
            .semantics {
                contentDescription = accessibilityLabel
                if (active) selected = true
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            modifier = if (active) Modifier.drawBehind {
                val h = 2.dp.toPx()
                drawRect(Ink, Offset(0f, size.height + 2.dp.toPx()), Size(size.width, h))
            } else Modifier,
            color = Ink,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            lineHeight = 16.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
    }
}

private fun Modifier.markSample(style: String, swatch: Color): Modifier = drawWithContent {
    val stroke = 1.5.dp.toPx()
    when (style) {
        "highlight" -> {
            drawRect(swatch, Offset(0f, size.height * 0.15f), Size(size.width, size.height * 0.78f))
            drawContent()
        }
        "underline" -> {
            drawContent()
            val y = size.height + 1.dp.toPx()
            drawLine(Ink, Offset(0f, y), Offset(size.width, y), stroke)
        }
        "strike" -> {
            drawContent()
            val y = size.height * 0.54f
            drawLine(Ink, Offset(0f, y), Offset(size.width, y), stroke)
        }
        "wavy" -> {
            drawContent()
            val y = size.height + 2.dp.toPx()
            val wave = 2.5.dp.toPx()
            val path = Path().apply {
                moveTo(0f, y)
                var x = 0f
                var up = true
                while (x < size.width) {
                    val next = minOf(x + wave * 2f, size.width)
                    quadraticTo((x + next) / 2f, y + if (up) -wave else wave, next, y)
                    x = next
                    up = !up
                }
            }
            drawPath(path, Ink, style = Stroke(1.3.dp.toPx()))
        }
        else -> drawContent()
    }
}

@Composable
private fun SelectionListRow(label: String, action: String, dispatch: (String) -> Unit, lastRow: Boolean = false) {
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
            .testTag("selection-action-$action")
            .semantics { contentDescription = label }
            .clickable(role = Role.Button) { dispatch(action) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Normal, maxLines = 1)
    }
}
