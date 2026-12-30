package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * The weave of the cloth: rows of waves, each lying over the one above it, [strength] of the colour of
 * [thread]. It goes on into the strips of the screen it touches, as the cloth under it does.
 */
fun Modifier.clothWaves(thread: Color, strength: Float = 0.16f): Modifier = drawIntoEdges { reach ->
    val wide = 36.dp.toPx()
    val step = 9.dp.toPx()
    val line = Stroke(1.dp.toPx())
    val faint = thread.copy(alpha = strength)
    val half = wide / 2
    // Counted from the same corner with and without strips, so the waves do not shift.
    var row = -ceil(reach.top / step).toInt()
    while (row * step < size.height + reach.bottom + half) {
        val y = row * step + half
        var x = (if (row % 2 == 0) 0f else half) - ceil(reach.left / wide) * wide
        while (x < size.width + reach.right + half) {
            // Only the part of each wave that the two below it leave bare is drawn: an arc over its middle.
            for (ring in 0..2) {
                val r = half * (1f - ring * 0.27f)
                val open = waveOpening(r, half, step)
                drawArc(faint, 270f - open, open * 2, useCenter = false, topLeft = Offset(x - r, y - r), size = Size(r * 2, r * 2), style = line)
            }
            x += wide
        }
        row++
    }
}

/**
 * How far to each side of its top, in degrees, a ring of radius [r] shows before the wave of radius
 * [reach] under it, half a wave along and one [step] down, covers it.
 */
private fun waveOpening(r: Float, reach: Float, step: Float): Float {
    var degrees = 0f
    while (degrees < 90f) {
        val turn = degrees * PI.toFloat() / 180f
        val dx = r * sin(turn) - reach
        val dy = -r * cos(turn) - step
        if (dx * dx + dy * dy < reach * reach) break
        degrees += 3f
    }
    return degrees
}
