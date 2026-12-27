package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The strips along an iPhone's edges where nothing is laid out: under the clock, beside the camera
 * and behind the home bar. What reaches one of them may carry its colour on into it. They are empty
 * on every other device, where whoever asks gets the screen it has always had.
 */
@Immutable
data class ScreenEdges(
    val left: Dp = 0.dp, val top: Dp = 0.dp, val right: Dp = 0.dp, val bottom: Dp = 0.dp,
    /** How much of the foot of the pages themselves lies behind the home bar, on a phone on its side. */
    val foot: Dp = 0.dp,
) {
    val none: Boolean get() = left == 0.dp && top == 0.dp && right == 0.dp && bottom == 0.dp
}

val LocalScreenEdges = compositionLocalOf { ScreenEdges() }

/** Keeps what is touched at the foot of a page clear of an iPhone's home bar where the page goes down behind it. */
@Composable
fun Modifier.clearOfHomeBar(): Modifier = LocalScreenEdges.current.foot.let { if (it == 0.dp) this else padding(bottom = it) }

/** How far, in pixels, something may be drawn past each of its own sides to reach the edge of the screen. */
@Immutable
data class EdgeReach(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    val none: Boolean get() = left == 0f && top == 0f && right == 0f && bottom == 0f
}

/**
 * The reach of something lying from [left], [top] to [right], [bottom] on a screen [width] by
 * [height], whose strips are [edges] wide: a side that ends where its strip begins reaches across it.
 */
fun edgeReach(left: Float, top: Float, right: Float, bottom: Float, width: Float, height: Float, edges: EdgeReach): EdgeReach = EdgeReach(
    left = if (edges.left > 0f && left <= edges.left + 1f) left.coerceAtLeast(0f) else 0f,
    top = if (edges.top > 0f && top <= edges.top + 1f) top.coerceAtLeast(0f) else 0f,
    right = if (edges.right > 0f && right >= width - edges.right - 1f) (width - right).coerceAtLeast(0f) else 0f,
    bottom = if (edges.bottom > 0f && bottom >= height - edges.bottom - 1f) (height - bottom).coerceAtLeast(0f) else 0f,
)

/** Hands [draw] how far this may be drawn past its bounds. Nothing is measured where the screen has no such strips. */
fun Modifier.drawIntoEdges(draw: androidx.compose.ui.graphics.drawscope.DrawScope.(EdgeReach) -> Unit): Modifier = composed {
    val edges = LocalScreenEdges.current
    if (edges.none) return@composed drawBehind { draw(EdgeReach()) }
    val density = LocalDensity.current
    val strips = with(density) { EdgeReach(edges.left.toPx(), edges.top.toPx(), edges.right.toPx(), edges.bottom.toPx()) }
    var reach by remember { mutableStateOf(EdgeReach()) }
    onGloballyPositioned { at ->
        val from = at.positionInRoot()
        val whole = at.findRootCoordinates().size
        reach = edgeReach(from.x, from.y, from.x + at.size.width, from.y + at.size.height, whole.width.toFloat(), whole.height.toFloat(), strips)
    }.drawBehind { draw(reach) }
}

/** Carries [color] on from this into the strips of the screen it touches, over any shadow it casts there. */
fun Modifier.intoEdges(color: Color): Modifier = drawIntoEdges { reach ->
    if (!reach.none) drawRect(
        color, Offset(-reach.left, -reach.top),
        Size(size.width + reach.left + reach.right, size.height + reach.top + reach.bottom),
    )
}

/** Cuts off what goes past a page's bounds, but for what is meant to reach an iPhone's own edges. */
@Composable
fun Modifier.clipToPage(): Modifier = if (LocalScreenEdges.current.none) clipToBounds() else this
