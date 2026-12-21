package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/**
 * The two edges of a hinge area across the fold, in dp and in the window's coordinates: the left
 * and right edges of a vertical fold, the top and bottom edges of a horizontal one. A fold with no
 * physical thickness has the same value twice.
 */
@Immutable
data class FoldBounds(val startDp: Float, val endDp: Float)

/**
 * The posture a fold implies: a horizontal half-opened fold stands the device like a tabletop, a
 * vertical one opens it like a book, and a flat fold (or no fold at all) is just flat.
 */
fun foldPosture(halfOpened: Boolean, orientation: FoldOrientation): WindowPosture = when {
    !halfOpened -> WindowPosture.Flat
    orientation == FoldOrientation.Horizontal -> WindowPosture.Tabletop
    else -> WindowPosture.Book
}

/**
 * Places a platform fold in the window. The fold's [FoldLine.position] is the middle of the hinge
 * area, so a zero-width fold sits exactly on its line and a thick one is centred on it.
 */
fun foldLineOf(
    orientation: FoldOrientation,
    bounds: FoldBounds,
    separatesWindow: Boolean,
    occludes: Boolean,
): FoldLine = FoldLine(
    position = ((bounds.startDp + bounds.endDp) / 2f).dp,
    orientation = orientation,
    separatesWindow = separatesWindow,
    start = bounds.startDp.dp,
    end = bounds.endDp.dp,
    occludes = occludes,
)
