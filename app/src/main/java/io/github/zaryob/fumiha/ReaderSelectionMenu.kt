package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.SpokenNames

import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.appearSoftly
import io.github.zaryob.fumiha.core.ui.comesUpFromFoot
import io.github.zaryob.fumiha.reader.R as ReaderR
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.reader.SharedSelectionMenu
import io.github.zaryob.fumiha.reader.listeningBarRoom
import kotlin.math.roundToInt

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
    val sheet = io.github.zaryob.fumiha.reader.selectionMenuLies()
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (geometry != null && !existing && geometry.grips) {
            SelectionGrip("start", geometry.start - origin, geometry.startLine, geometry.surface, dispatch)
            SelectionGrip("end", geometry.end - origin, geometry.endLine, geometry.surface, dispatch)
        }
        // A phone's sheet lies along the foot, or along the head where the words would be under it, and comes in from there.
        var atHead by remember { mutableStateOf(false) }
        Box(Modifier.padding(bottom = listeningBarRoom(state)).then(if (sheet) Modifier else Modifier.appearSoftly(rise = 6.dp)).layout { measurable, constraints ->
            val margin = 12.dp.roundToPx()
            // On a phone on its side the menu is taller than the room over or under the words, and lay
            // on them. It takes the larger of the two there, and scrolls in it.
            val room = geometry?.bounds?.translate(-origin)?.let { words ->
                val wide = minOf(460.dp.roundToPx(), constraints.maxWidth - margin * 2) + margin * 2
                if (words.left >= wide || constraints.maxWidth - words.right >= wide) return@let null
                val over = words.top - margin * 2
                val under = constraints.maxHeight - words.bottom - (if (existing) 12.dp else 52.dp).toPx() - margin
                maxOf(over, under, 110.dp.toPx()).roundToInt().coerceAtMost(constraints.maxHeight)
            } ?: constraints.maxHeight
            val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = room))
            val maxX = (constraints.maxWidth - menu.width - margin).coerceAtLeast(margin)
            val maxY = (constraints.maxHeight - menu.height - margin).coerceAtLeast(margin)
            // A phone's menu is a sheet across the foot of the screen, or across its head where the
            // chosen words would lie under it.
            if (sheet) {
                val words = geometry?.bounds?.translate(-origin)
                val atFoot = constraints.maxHeight - menu.height
                val covered = words != null && words.bottom + 28.dp.toPx() > atFoot && words.top - 28.dp.toPx() > menu.height
                atHead = covered
                return@layout layout(constraints.maxWidth, constraints.maxHeight) { menu.place(0, if (covered) 0 else atFoot) }
            }
            val (x, y) = if (geometry == null) {
                (constraints.maxWidth - menu.width) / 2 to maxY
            } else {
                val bounds = geometry.bounds.translate(-origin)
                // Above the selection, so the lines that follow stay in sight; below it, clear of its
                // grips, when the page runs out; else beside it, as beside a column of vertical text.
                val below = (bounds.bottom + (if (existing) 12.dp else 52.dp).toPx()).roundToInt()
                val above = (bounds.top - margin - menu.height).roundToInt()
                val centredX = (bounds.center.x - menu.width / 2).roundToInt().coerceIn(margin, maxX)
                val besideY = (bounds.center.y - menu.height / 2).roundToInt().coerceIn(margin, maxY)
                val right = (bounds.right + margin).roundToInt()
                val left = (bounds.left - margin - menu.width).roundToInt()
                when {
                    above >= margin -> centredX to above
                    below <= maxY -> centredX to below
                    right <= maxX -> right to besideY
                    left >= margin -> left to besideY
                    // With no room clear of it, where the most of the page is free.
                    bounds.top > constraints.maxHeight - bounds.bottom -> centredX to margin
                    else -> centredX to maxY
                }
            }
            layout(constraints.maxWidth, constraints.maxHeight) { menu.place(x, y) }
        }) {
            val config = LocalConfiguration.current
            val window = LocalWindowLayout.current
            val widthDp = if (window.isSpecified) window.widthDp else config.screenWidthDp
            val heightDp = if (window.isSpecified) window.heightDp else config.screenHeightDp
            SharedSelectionMenu(
                state = state,
                existing = existing,
                landscape = widthDp > heightDp,
                dispatch = { action ->
                    // A quote sent to the notebook rises from the words it is made of.
                    io.github.zaryob.fumiha.reader.quoteLeavesWith(action, geometry?.bounds)
                    dispatch(action)
                },
                modifier = if (sheet) Modifier.fillMaxWidth().comesUpFromFoot(fromHead = { atHead }) else Modifier.width((widthDp.dp - 24.dp).coerceIn(300.dp, 460.dp)),
                dragHandle = dragHandle,
                spokenNameLabel = if (state.b("r.ttsHere") && SpokenNames.named(state.s("r.tool.text")).isNotEmpty()) {
                    stringResource(ReaderR.string.tools_name_fix)
                } else null,
            )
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
