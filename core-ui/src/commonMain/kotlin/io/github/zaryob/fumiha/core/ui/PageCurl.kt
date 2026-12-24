package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A page lifted at its outer edge and rolled over a cylinder that travels to the other side, as a
 * sheet of paper is turned: flat up to [fold], bent round the roll of [radius], and past the top of it
 * lying on its face with its back to the reader. Everything is measured from the edge the page is
 * bound at, for a page [width] wide of which [lifted], from 0 to 1, has been turned.
 */
internal class PageRoll(val width: Float, lifted: Float) {
    val radius = width * .11f
    /** Where the page leaves the one under it. It ends a roll's breadth past the bound edge, all of it over. */
    val fold = width - (width + radius) * lifted.coerceIn(0f, 1f)

    /** How far round the roll the page's point [at] is, in radians: 0 on the flat part, PI at the top and past it. */
    fun angle(at: Float): Float = ((at - fold) / radius).coerceIn(0f, PI.toFloat())

    /** Where the page's point [at] is seen. */
    fun seen(at: Float): Float {
        val past = at - fold
        val round = (PI * radius).toFloat()
        return when {
            past <= 0f -> at
            past < round -> fold + radius * sin(past / radius)
            else -> fold - (past - round)
        }
    }
}

/**
 * Draws [image], a picture of a page as large as this area, turned as far as [lifted]. A page bound at
 * its [boundLeft] edge is lifted at its right one. The back of the sheet is [paper] with the print
 * showing faintly through.
 */
internal fun DrawScope.drawRolledPage(image: ImageBitmap, lifted: Float, boundLeft: Boolean, paper: Color) {
    if (lifted >= 1f || size.width <= 0f) return
    if (lifted <= 0f) {
        drawImage(image)
        return
    }
    withTransform({ if (!boundLeft) scale(-1f, 1f, Offset(size.width / 2f, size.height / 2f)) }) {
        val roll = PageRoll(size.width, lifted)
        val height = size.height.roundToInt()
        val dark = paper.luminance() < .3f
        val depth = if (dark) .55f else .30f

        fun strip(from: Float, to: Float, seenFrom: Float, seenTo: Float, alpha: Float = 1f) {
            // The picture was taken as it is seen; mirrored for a page bound at the right, it is mirrored back.
            val a = from.coerceIn(0f, size.width)
            val b = to.coerceIn(0f, size.width)
            if (b - a < .01f) return
            val left = if (boundLeft) a else size.width - b
            val scaleX = (seenTo - seenFrom) / (b - a)
            withTransform({
                translate(seenFrom, 0f)
                scale(scaleX, 1f, Offset.Zero)
                translate(-a, 0f)
                clipRect(a, 0f, b, size.height)
                if (!boundLeft) scale(-1f, 1f, Offset(size.width / 2f, 0f))
            }) {
                val whole = left.toInt().coerceIn(0, image.width - 1)
                val cut = ((b - a) + 2f).roundToInt().coerceIn(1, image.width - whole)
                drawImage(image, IntOffset(whole, 0), IntSize(cut, minOf(height, image.height)), IntOffset(whole, 0),
                    IntSize(cut, minOf(height, image.height)), alpha = alpha)
            }
        }

        // The page's shadow on the one under it, ahead of the roll.
        val crest = roll.fold + roll.radius
        val shadow = size.width * .09f
        if (crest < size.width) drawRect(
            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = depth), Color.Transparent), startX = crest - 1f, endX = crest + shadow),
            Offset(crest - 1f, 0f), Size(shadow + 1f, size.height),
        )
        if (roll.fold > 0f) clipRect(0f, 0f, roll.fold, size.height) { strip(0f, roll.fold, 0f, roll.fold) }
        // Round the roll, in strips narrow enough to look bent: its face as far as the crest, then its back.
        val step = max(2f, size.width / 360f)
        var at = max(0f, roll.fold)
        val end = minOf(size.width, roll.fold + (PI * roll.radius).toFloat())
        while (at < end) {
            val next = minOf(end, at + step)
            val from = roll.seen(at)
            val to = roll.seen(next)
            val angle = roll.angle((at + next) / 2f)
            val left = minOf(from, to)
            val breadth = max(1f, kotlin.math.abs(to - from) + .6f)
            if (angle < PI / 2) {
                strip(at, next, from, max(to, from + .5f))
                drawRect(Color.Black.copy(alpha = depth * (1f - cos(angle)) * .8f), Offset(left, 0f), Size(breadth, size.height))
            } else {
                drawRect(paper, Offset(left, 0f), Size(breadth, size.height))
                strip(at, next, from, to, alpha = .10f)
                drawRect(Color.Black.copy(alpha = depth * (1f + cos(angle)) * .8f), Offset(left, 0f), Size(breadth, size.height))
            }
            at = next
        }
        // What has gone over the top lies on its face.
        val over = roll.fold + (PI * roll.radius).toFloat()
        if (over < size.width) {
            val edge = roll.seen(size.width)
            val lip = size.width * .03f
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = depth * .7f)), startX = edge - lip, endX = edge),
                Offset(edge - lip, 0f), Size(lip, size.height),
            )
            drawRect(paper, Offset(edge, 0f), Size(roll.fold - edge + .6f, size.height))
            strip(over, size.width, roll.fold, edge, alpha = .10f)
        }
    }
}

/** The colour of the paper in a picture of a page: that of its upper corner, where nothing is printed. */
internal fun paperOf(image: ImageBitmap): Color = try {
    image.toPixelMap(startX = image.width / 2, startY = 2, width = 1, height = 1, buffer = IntArray(1))[0, 0].copy(alpha = 1f)
} catch (_: Exception) {
    Color.White
}
