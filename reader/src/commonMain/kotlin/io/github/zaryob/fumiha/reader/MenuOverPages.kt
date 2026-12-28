package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FootPanel
import io.github.zaryob.fumiha.core.ui.ridesOnPanel
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.roundToInt

/** The height of the menu's bar over the page, a book's or a notebook's. */
internal val MenuTopBarHeight = 56.dp

/**
 * While a menu is [open] over two pages side by side, a touch on either of them, with a finger or a
 * pen, only shuts it, whichever of the two the menu belongs to. The touch is taken before anything
 * on the page sees it: a page answering it opened its own menu in the other's place, or turned under
 * it, and there was no touch left that shut the menu.
 */
internal fun Modifier.shutsMenu(open: Boolean, shut: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(shut)
    pointerInput(open) {
        if (!open) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            latest()
        }
    }
}

/**
 * The ground a notebook's sheet leaves free above itself, and as much below, so the menu's bar opens
 * over the ground and the sheet neither moves nor changes size. A small screen gives the sheet all
 * its room and lets the menu cover it; so does a page the bar does not reach ([underTopBar] false),
 * such as the lower of two.
 */
internal fun sheetBand(smallScreen: Boolean, underTopBar: Boolean): Dp =
    if (smallScreen || !underTopBar) 0.dp else MenuTopBarHeight

/** Whether the notebook beside a book, or one of two notebooks, stands where the menu's bar opens: not under another page. */
internal fun paneReachesTop(stacked: Boolean, bookFirst: Boolean, inBookPlace: Boolean): Boolean =
    !stacked || bookFirst == inBookPlace

/**
 * Where the round pen button stands while a menu is open: at its own place [rest], or as near to it
 * as the menu's bar above ([top]) and its panel below, which begins at [panelTop], leave free. Null
 * where there is no room for it between them.
 */
internal fun penButtonOverMenu(rest: Int, height: Int, top: Int, panelTop: Int): Int? =
    if (panelTop - height < top) null else rest.coerceIn(top, panelTop - height)

/**
 * The round pen button over an open menu. [topBar] and [panel] are the heights the menu takes at the
 * head and the foot of this place, and [foot] what the button keeps free under it with no menu open.
 * The heights are asked for as the button is placed, after the menu has been measured, so the button
 * stands in its place from the menu's first frame on. The panel's [rise] pushes it up from its own place.
 */
@Composable
internal fun BoxScope.PenButtonOverMenu(state: UiState, topBar: () -> Int, panel: () -> Int, foot: Dp, rise: FootPanel?, button: @Composable (Modifier) -> Unit) {
    val buttonHeight = PenButtonHeight
    BoxWithConstraints(Modifier.matchParentSize()) {
        val density = LocalDensity.current
        val rest = with(density) { ((maxHeight - foot - buttonHeight).coerceAtLeast(0.dp).toPx() * state.fabY().toFloat()).roundToInt() }
        val height = with(density) { buttonHeight.roundToPx() }
        val whole = constraints.maxHeight
        // A menu that takes no room at the foot has no button over it.
        fun place(): Int? = panel().takeIf { it > 0 }?.let { penButtonOverMenu(rest, height, topBar(), whole - it) }
        if (panel() > 0 && place() == null) return@BoxWithConstraints
        button(
            Modifier.align(if (state.fabSide() == "right") Alignment.TopEnd else Alignment.TopStart)
                .layout { measurable, limits ->
                    val measured = measurable.measure(limits)
                    layout(measured.width, measured.height) { place()?.let { measured.place(0, it) } }
                }
                .ridesOnPanel(rise, lifted = { place()?.let { rest - it }?.coerceAtLeast(0) ?: 0 }),
        )
    }
}
