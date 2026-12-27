package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A phone that folds, opened out: the window has a fold in it, and is too wide for an upright phone
 * and too narrow for a large tablet. It wears the phone's look, laid over the two sides of its fold.
 * A tablet reports no fold and a phone that does not fold is narrower, so neither is ever this.
 */
val WindowLayout.isOpenedPhone: Boolean
    get() = isSpecified && (fold != null || folds.isNotEmpty()) && !isNarrowScreen && !isLargeScreen

/** The first upright fold of the window, where the two halves of an opened phone meet. */
private val WindowLayout.uprightFold: FoldLine?
    get() = (folds.ifEmpty { listOfNotNull(fold) }).filter { it.orientation == FoldOrientation.Vertical }.minByOrNull { it.position.value }

/**
 * How wide the part before the fold is and how much the hinge itself hides, for a row that starts
 * at the left edge of the window, or at its right edge where [rtl]. Without an upright fold, as on
 * a phone turned over, the window is halved.
 */
fun WindowLayout.foldHalves(rtl: Boolean = false): Pair<Dp, Dp> {
    val line = uprightFold ?: return (widthDp / 2f).dp to 0.dp
    val hidden = if (line.occludes) line.thickness else 0.dp
    val near = if (line.occludes) line.start else line.position
    return if (rtl) widthDp.dp - near - hidden to hidden else near to hidden
}

/** Two things side by side on an opened phone, one on each side of the fold, with nothing on the hinge. */
@Composable
fun FoldHalves(modifier: Modifier = Modifier, align: Alignment.Vertical = Alignment.Top, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    val (near, hidden) = LocalWindowLayout.current.foldHalves(LocalLayoutDirection.current == LayoutDirection.Rtl)
    Row(modifier.fillMaxWidth(), verticalAlignment = align) {
        Box(Modifier.width(near)) { first() }
        if (hidden > 0.dp) Spacer(Modifier.width(hidden))
        Box(Modifier.weight(1f)) { second() }
    }
}

/** The ground of a book's own colour with waves woven into it: rows of round scales, each lying over the one above it. */
fun Modifier.wavedCloth(cloth: Color, thread: Color): Modifier = clipToBounds().drawBehind {
    drawRect(cloth)
    val wide = 44.dp.toPx()
    val step = 11.dp.toPx()
    val line = Stroke(1.32.dp.toPx())
    // Thin and faint on the cloth: the words stand on it.
    val faint = thread.copy(alpha = 0.13f)
    var row = 0
    while (row * step - wide / 2 <= size.height) {
        var x = if (row % 2 == 0) 0f else wide / 2
        while (x - wide / 2 <= size.width) {
            val centre = Offset(x, row * step)
            drawCircle(cloth, wide / 2, centre)
            for (reach in listOf(22f, 14.96f, 7.92f)) drawCircle(faint, reach.dp.toPx(), centre, style = line)
            x += wide
        }
        row++
    }
}
