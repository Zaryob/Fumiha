package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Which way the book goes when the page is pulled [dx] sideways: 1 to the next page, -1 to the one
 * before, 0 for no pull at all. The page goes with the finger, so the next one is pulled in to the
 * left, and to the right in a book that runs from right to left.
 */
fun curlDelta(dx: Float, rightToLeft: Boolean): Int = when {
    dx == 0f -> 0
    (dx < 0f) != rightToLeft -> 1
    else -> -1
}

/**
 * How much of its way, from 0 to 1, a page has gone under a finger that took it at [from] and is at
 * [to], on a page [width] wide, pulled [toLeft] or to the right. The way is as long as the finger has
 * room for, so a page taken in its middle can still be turned all the way.
 */
fun curlGone(from: Float, to: Float, width: Float, toLeft: Boolean): Float {
    if (width <= 0f) return 0f
    val room = max(if (toLeft) from else width - from, width * .45f)
    return ((if (toLeft) from - to else to - from) / room).coerceIn(0f, 1f)
}

/**
 * Whether a page let go of after [gone] of its way goes on over; otherwise it falls back. [speed] is
 * the finger's in the direction of the turn, in dp a millisecond: a flick turns the page however
 * short it was.
 */
fun curlFinishes(gone: Float, speed: Float): Boolean = gone > .5f || speed > CURL_FLICK

/** How long a page let go of takes from [gone] to where it comes to rest: at most 300 ms. */
fun curlSettleMs(gone: Float, finishes: Boolean): Int =
    120 + (180 * abs((if (finishes) 1f else 0f) - gone.coerceIn(0f, 1f))).roundToInt()

private const val CURL_FLICK = .45f

/**
 * Where a sheet [width] by [height], bound at its left edge, is folded when it is turned as far as
 * [turned], from 0, flat, to 1, all of it over. The fold runs midway between the corner that was
 * lifted and where that corner is now, as it does in paper; what lies past it is seen mirrored in it,
 * with its back up. [tilt] is how far the finger has strayed up or down, and [fromTop] says that the
 * sheet is lifted at its upper corner and not at the lower one.
 */
internal class PageFold(
    val width: Float, val height: Float, val turned: Float, tilt: Float = 0f, fromTop: Boolean = false, lift: Float = 18f,
) {
    /** How high the sheet stands: nothing where it lies flat, 1 halfway over. */
    val bow = sin(PI.toFloat() * turned.coerceIn(0f, 1f))
    /** The lifted corner where it was. */
    val corner = Offset(width, if (fromTop) 0f else height)
    /** The lifted corner where it is now. */
    val lifted = Offset(width - 2 * width * turned, corner.y + (if (fromTop) 1f else -1f) * (lift + abs(tilt)) * bow)
    /** Across the fold, towards the part that is lifted. */
    val across: Offset = (corner - lifted).let { way ->
        val length = hypot(way.x, way.y)
        if (length < .01f) Offset(1f, 0f) else way / length
    }
    /** A point on the fold. */
    val middle = (corner + lifted) / 2f

    /** How far [point] lies past the fold; less than nothing on the part that still lies flat. */
    fun past(point: Offset): Float = (point.x - middle.x) * across.x + (point.y - middle.y) * across.y

    /** Where the sheet's [point] past the fold is seen. */
    fun seen(point: Offset): Offset = point - across * (2 * past(point))

    /** The part that still lies flat, and the part that is lifted, which uncovers the page below. */
    val flat: List<Offset> get() = cut(-1f)
    val gone: List<Offset> get() = cut(1f)

    private fun cut(side: Float): List<Offset> {
        val sheet = listOf(Offset.Zero, Offset(width, 0f), Offset(width, height), Offset(0f, height))
        return buildList {
            sheet.forEachIndexed { i, a ->
                val b = sheet[(i + 1) % sheet.size]
                val x = past(a) * side
                val y = past(b) * side
                if (x >= 0f) add(a)
                if ((x >= 0f) != (y >= 0f)) add(a + (b - a) * (x / (x - y)))
            }
        }
    }
}

/** The picture of a page: the page itself and what lies on it, each as large as the page, lowest first. */
internal class PagePicture(val layers: List<ImageBitmap>, val paper: Color) {
    val size: Size = layers.firstOrNull()?.let { Size(it.width.toFloat(), it.height.toFloat()) } ?: Size.Zero
}

internal fun DrawScope.drawPicture(picture: PagePicture, alpha: Float = 1f) {
    // A page being rendered already has paper, so its fold can move from the first frame.
    if (picture.layers.isEmpty()) drawRect(picture.paper, alpha = alpha)
    for (layer in picture.layers) drawImage(layer, alpha = alpha)
}

/**
 * Draws [picture], a page as large as this area, turned as far as [turned] over what is already
 * drawn. A page bound at its [boundLeft] edge is lifted at its right one. The back of the sheet is the
 * paper with the print showing faintly through.
 */
internal fun DrawScope.drawFoldedPage(picture: PagePicture, turned: Float, boundLeft: Boolean, tilt: Float, fromTop: Boolean) {
    if (turned >= 1f || size.width <= 0f || size.height <= 0f) return
    if (turned <= .001f) return drawPicture(picture)
    val centre = Offset(size.width / 2f, size.height / 2f)
    // Drawn as a page bound at the left; one bound at the right is that seen in a mirror, its print mirrored back.
    fun DrawScope.print(alpha: Float) = withTransform({ if (!boundLeft) scale(-1f, 1f, centre) }) { drawPicture(picture, alpha) }
    val dark = picture.paper.luminance() < .3f
    fun shade(alpha: Float) = if (dark) Color.Black.copy(alpha = min(.8f, alpha * 2.2f)) else ShadeInk.copy(alpha = alpha)

    clipRect { withTransform({ if (!boundLeft) scale(-1f, 1f, centre) }) {
        val fold = PageFold(size.width, size.height, turned, tilt, fromTop, lift = 18.dp.toPx())
        val across = fold.across
        val flat = fold.flat.path()
        val gone = fold.gone.path()
        val roll = min(130.dp.toPx(), size.width * .2f) * min(1f, 1.6f * fold.bow + .12f)

        // The shade the lifted sheet throws on the page it uncovers.
        clipPath(gone) {
            drawRect(Brush.linearGradient(0f to shade(.36f), .364f to shade(.12f), 1f to shade(0f),
                start = fold.middle, end = fold.middle + across * (roll * 1.1f)))
        }
        clipPath(flat) { print(1f) }

        // The shade of the sheet's free edge on what still lies flat, dying away past its corner too.
        val edge = Offset(1f - 2 * across.x * across.x, -2 * across.x * across.y)
        val foot = Offset(across.x * across.y * -2f, 1f - 2 * across.y * across.y) * (if (fromTop) -1f else 1f)
        val reach = roll * .95f
        val depth = .1f + .14f * fold.bow
        val corner = fold.seen(fold.corner)
        fun falling(from: Offset, way: Offset, colour: (Float) -> Color) = Brush.linearGradient(
            *ShadeFall.map { (alpha, at) -> at to colour(alpha) }.toTypedArray(), start = from, end = from + way * reach,
        )
        clipPath(flat) {
            drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
            drawRect(falling(corner, edge) { shade(depth * it) })
            drawRect(falling(corner, foot) { Color.Black.copy(alpha = it) }, blendMode = BlendMode.DstIn)
            drawContext.canvas.restore()
        }

        // The lifted part, mirrored in the fold: its back, the print through it and the bend's light and shade.
        withTransform({ transform(mirroredIn(fold)) }) {
            clipPath(gone) {
                drawRect(if (dark) DarkBack.compositeOn(picture.paper) else picture.paper)
                print(.09f)
                drawRect(Brush.linearGradient(
                    *Bend.map { (alpha, at) -> at / BEND_END to shade(alpha) }.toTypedArray(),
                    start = fold.middle, end = fold.middle + across * (roll * BEND_END),
                ))
            }
        }
    } }
}

/** Mirrors what is drawn in the fold's line. */
private fun mirroredIn(fold: PageFold): Matrix {
    val d = fold.across
    val c = fold.middle.x * d.x + fold.middle.y * d.y
    return Matrix().apply {
        this[0, 0] = 1f - 2 * d.x * d.x
        this[0, 1] = -2 * d.x * d.y
        this[1, 0] = -2 * d.x * d.y
        this[1, 1] = 1f - 2 * d.y * d.y
        this[3, 0] = 2 * c * d.x
        this[3, 1] = 2 * c * d.y
    }
}

private fun List<Offset>.path() = Path().apply {
    if (this@path.size < 3) return@apply
    this@path.forEachIndexed { i, point -> if (i == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) }
    close()
}

private val ShadeInk = Color(0xFF15171C)
/** The back of a dark page is a little lighter than its face, or the sheet could not be told from the page under it. */
private val DarkBack = Color.White.copy(alpha = .07f)
private fun Color.compositeOn(ground: Color) = Color(
    red = red * alpha + ground.red * (1 - alpha), green = green * alpha + ground.green * (1 - alpha), blue = blue * alpha + ground.blue * (1 - alpha),
)
/** How strong the free edge's shade is, and how far out. */
private val ShadeFall = listOf(1f to 0f, .86f to .06f, .66f to .17f, .46f to .31f, .28f to .47f, .13f to .66f, .04f to .84f, 0f to 1f)
/** The shade on the back of the bent sheet, by how far from the fold it is, in rolls. */
private val Bend = listOf(.3f to 0f, .15f to .09f, .085f to .2f, .06f to .36f, .08f to .6f, .1f to .9f, .075f to 1.6f, .05f to 4f)
private const val BEND_END = 4f

/** The colour of the paper in a picture of a page: the first of a few points down its middle that is painted at all. */
internal fun paperOf(image: ImageBitmap): Color {
    for (y in listOf(2, image.height / 40, image.height / 16)) try {
        val at = image.toPixelMap(startX = image.width / 2, startY = y.coerceIn(0, image.height - 1), width = 1, height = 1, buffer = IntArray(1))[0, 0]
        if (at.alpha > .9f) return at.copy(alpha = 1f)
    } catch (_: Exception) {
        return Color.White
    }
    return Color.White
}
