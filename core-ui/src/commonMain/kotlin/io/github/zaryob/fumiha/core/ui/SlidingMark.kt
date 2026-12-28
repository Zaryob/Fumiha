package io.github.zaryob.fumiha.core.ui

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.min

/**
 * What shows which one of a row is chosen, sliding to its new place when another is. At rest the
 * chosen cell draws the mark itself; only while the mark is between two places does the row draw it,
 * under the words of all its cells. The choice itself waits for nothing.
 */
@Stable
class SlidingMark internal constructor(chosen: Any?, private var of: Any? = null) {
    internal var chosen: Any? = chosen
        private set

    /** Whether the mark is between two places, and so drawn by the row. Read only while drawing. */
    internal var moving by mutableStateOf(false)
        private set
    internal var progress by mutableFloatStateOf(1f)
        private set
    private var from = Rect.Zero

    internal var row: LayoutCoordinates? = null
    internal val cells = mutableMapOf<Any, MarkCell>()

    /**
     * Another one is chosen. The mark sets out from [at], where it is seen now; without a place to set
     * out from, with nothing chosen, where nothing may move, or when the row now asks something else,
     * which [about] tells, it is at its new place at once.
     */
    internal fun choose(next: Any?, allowed: Boolean, at: Rect?, about: Any? = of) {
        val sameQuestion = about == of
        of = about
        if (next == chosen && (sameQuestion || !moving)) return
        chosen = next
        moving = allowed && sameQuestion && at != null && next != null
        progress = if (moving) 0f else 1f
        if (at != null) from = at
    }

    /** Where the mark is seen now on its way to [target]. */
    internal fun placeTo(target: Rect): Rect = if (moving) lerp(from, target, progress) else target

    internal fun place(): Rect? = chosen?.let(::boundsOf)?.let(::placeTo)

    internal fun boundsOf(key: Any): Rect? {
        val row = row?.takeIf { it.isAttached } ?: return null
        val cell = cells[key]?.at?.takeIf { it.isAttached } ?: return null
        return row.localBoundingBoxOf(cell, clipBounds = false)
    }

    /** The mark is [part] of its way, from 0 to 1, where it rests. */
    internal fun comeTo(part: Float) {
        progress = part
        if (part >= 1f) moving = false
    }

    /** Whether the row draws the mark, and the grounds, in place of the cell [key], whose place it knows. */
    internal fun drawnByRow(key: Any): Boolean = moving && boundsOf(key) != null

    internal suspend fun run() {
        if (!moving) return
        animate(0f, 1f, animationSpec = motionSpec(allowed = true, Motion.SHORT, Motion.Standard)) { value, _ -> progress = value }
        comeTo(1f)
    }
}

/** One cell of the row: where it lies, the ground it has whether chosen or not, and the mark as it is drawn on it. */
internal class MarkCell {
    var at: LayoutCoordinates? = null
    var ground: Color = Color.Unspecified
    var mark: DrawScope.() -> Unit = {}
}

/**
 * The mark of a row in which [chosen] is the key of the chosen cell, null when none is. When the row
 * comes to ask something else, which [of] tells, the mark does not slide from the old answer.
 */
@Composable
fun rememberSlidingMark(chosen: Any?, of: Any? = null): SlidingMark {
    val mark = remember { SlidingMark(chosen, of) }
    val allowed = LocalMotion.current
    // Before anything is laid out anew, so the mark sets out from where it was seen last.
    Snapshot.withoutReadObservation { mark.choose(chosen, allowed, mark.place(), of) }
    LaunchedEffect(mark, chosen) { mark.run() }
    return mark
}

/** The row whose cells share [mark]. It goes after the row's ground; [over] is for a frame, which lies on top of what the cells show. */
fun Modifier.slidingMarkRow(mark: SlidingMark, over: Boolean = false): Modifier = onPlaced { mark.row = it }.drawWithContent {
    if (over) drawContent()
    if (mark.moving) {
        mark.cells.forEach { (key, cell) ->
            if (cell.ground.isSpecified) mark.boundsOf(key)?.let { drawRect(cell.ground, it.topLeft, it.size) }
        }
        val place = mark.place()
        val draw = mark.chosen?.let { mark.cells[it] }?.mark
        if (place != null && draw != null) inset(place.left, place.top, size.width - place.right, size.height - place.bottom) { draw() }
    }
    if (!over) drawContent()
}

/**
 * The cell [key] of a row with a [slidingMarkRow]: on its [ground], if it has one, it draws [draw]
 * while it is [chosen]. The mark is as large as what this stands on.
 */
fun Modifier.slidingMark(mark: SlidingMark, key: Any, chosen: Boolean, ground: Color = Color.Unspecified, draw: DrawScope.() -> Unit): Modifier {
    val cell = mark.cells.getOrPut(key) { MarkCell() }
    cell.ground = ground
    cell.mark = draw
    return onPlaced { cell.at = it }.drawBehind {
        if (mark.drawnByRow(key)) return@drawBehind
        if (ground.isSpecified) drawRect(ground)
        if (chosen) draw()
    }
}

/** The cell [key] of a row whose mark is a frame of [line] over what the cells show. */
fun Modifier.slidingFrame(mark: SlidingMark, key: Any, chosen: Boolean, line: Color, width: Dp): Modifier {
    val cell = mark.cells.getOrPut(key) { MarkCell() }
    cell.mark = { innerFrame(line, width) }
    return onPlaced { cell.at = it }.drawWithContent {
        drawContent()
        if (chosen && !mark.drawnByRow(key)) innerFrame(line, width)
    }
}

/** The line of what is chosen along the foot of its cell, [inset] from its sides. */
fun DrawScope.footLine(line: Color, thickness: Dp, inset: Dp = 0.dp) {
    val thick = thickness.toPx()
    val side = inset.toPx()
    drawRect(line, Offset(side, size.height - thick), Size(size.width - side * 2, thick))
}

/** A frame just inside the edges, the same as a border of [width]. */
fun DrawScope.innerFrame(line: Color, width: Dp) {
    val stroke = min(ceil(width.toPx()), ceil(size.minDimension / 2))
    drawRect(line, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
}
