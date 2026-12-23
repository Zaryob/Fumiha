package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import kotlin.math.abs

/**
 * The places the reader's divider stops at when it is dragged, from the smallest book to the
 * largest. [bookShare] is the book's share of the window; the page beside it takes the rest.
 */
enum class SplitStop(val bookShare: Float, val storedValue: String) {
    BookThirty(0.30f, "70"),
    BookForty(0.40f, "60"),
    Even(0.50f, "50"),
    BookSixty(0.60f, "40"),
    BookSeventy(0.70f, "30"),
}

/**
 * The stop nearest to a dragged [bookShare]. A tie keeps the smaller book share, so a divider
 * left exactly between two stops falls back rather than jumping past one.
 */
fun nearestSplitStop(bookShare: Float): SplitStop =
    SplitStop.entries.minBy { abs(it.bookShare - bookShare) }

/**
 * The stop named by the stored `r.splitRatio`, which has always held the notebook's percentage
 * ("70" to "30"), as the reader's own layout menu shows it. A value that is no longer a stop,
 * such as the old "55", restores to the nearest one.
 */
fun splitStopOf(stored: String?): SplitStop {
    val notebookPercent = stored?.toFloatOrNull()?.takeIf { it.isFinite() } ?: 50f
    return nearestSplitStop(1f - notebookPercent / 100f)
}

/**
 * Where the two side-by-side panes and their divider fall across the window.
 * [book] and [notebook] are the pane widths, [hinge] is the empty strip an occluding hinge takes,
 * and [divider] is the divider's centre measured from the window's left edge. [pinned] is true
 * when a separating vertical fold fixes the divider, so a drag must not move it.
 */
@Immutable
data class SplitGeometry(
    val book: Dp,
    val notebook: Dp,
    val hinge: Dp,
    val divider: Dp,
    val pinned: Boolean,
)

/**
 * Lays out a side-by-side split. A vertical fold that separates the window puts the divider
 * exactly on the fold, so the two panes are the two sides of the hinge; an occluding hinge keeps
 * its whole width empty. Without such a fold the divider follows [bookShare], which a drag rounds
 * to the nearest [SplitStop].
 */
fun splitGeometry(
    windowWidth: Dp,
    fold: FoldLine?,
    bookShare: Float,
    bookFirst: Boolean = true,
): SplitGeometry {
    val width = windowWidth.coerceAtLeast(0.dp)
    val separatingFold = fold?.takeIf {
        it.separatesWindow && it.orientation == FoldOrientation.Vertical
    }
    if (separatingFold != null) {
        val start = separatingFold.start.coerceIn(0.dp, width)
        val end = separatingFold.end.coerceIn(0.dp, width)
        val divider = separatingFold.position.coerceIn(0.dp, width)
        val left = if (separatingFold.occludes) start else divider
        val right = width - if (separatingFold.occludes) end else divider
        return SplitGeometry(
            book = if (bookFirst) left else right,
            notebook = if (bookFirst) right else left,
            hinge = if (separatingFold.occludes) (end - start).coerceAtLeast(0.dp) else 0.dp,
            divider = divider,
            pinned = true,
        )
    }
    val share = bookShare.coerceIn(0f, 1f)
    val book = width * share
    val notebook = width - book
    return SplitGeometry(
        book = book,
        notebook = notebook,
        hinge = 0.dp,
        divider = if (bookFirst) book else notebook,
        pinned = false,
    )
}

/**
 * Where the three panels of a phone that folds in three sit. [left], [book] and [right] are the
 * panel widths, and each [ThreePanelGeometry.leftStart]/[bookStart]/[rightStart] is its distance
 * from the window's left edge. Every panel is measured clear of the hinge strip it touches, so no
 * text or control is ever laid on a hinge. The two dividers are the folds themselves, at
 * [firstDivider] and [secondDivider], and are not draggable.
 *
 * Null when the window does not report exactly two vertical folds, or when any of the three parts
 * has no width: the caller then keeps its existing layout.
 */
@Immutable
data class ThreePanelGeometry(
    val left: Dp,
    val book: Dp,
    val right: Dp,
    val leftStart: Dp,
    val bookStart: Dp,
    val rightStart: Dp,
    val firstDivider: Dp,
    val secondDivider: Dp,
)

/** The three panels between two vertical folds, or null when they do not fit. */
fun threePanelGeometry(windowWidth: Dp, folds: List<FoldLine>): ThreePanelGeometry? {
    val width = windowWidth.coerceAtLeast(0.dp)
    if (folds.any { it.orientation != FoldOrientation.Vertical }) return null
    val vertical = folds.sortedBy { it.position.value }
    if (vertical.size != 2) return null
    val first = vertical[0]
    val second = vertical[1]
    if (first.position >= second.position) return null
    val leftStart = 0.dp
    val left = first.start.coerceIn(0.dp, width)
    val bookStart = first.end.coerceIn(0.dp, width)
    val bookEnd = second.start.coerceIn(0.dp, width)
    val rightStart = second.end.coerceIn(0.dp, width)
    if (bookEnd < bookStart || rightStart > width) return null
    val book = bookEnd - bookStart
    val right = width - rightStart
    if (left <= 0.dp || book <= 0.dp || right <= 0.dp) return null
    return ThreePanelGeometry(
        left = left,
        book = book,
        right = right,
        leftStart = leftStart,
        bookStart = bookStart,
        rightStart = rightStart,
        firstDivider = first.position.coerceIn(0.dp, width),
        secondDivider = second.position.coerceIn(0.dp, width),
    )
}
