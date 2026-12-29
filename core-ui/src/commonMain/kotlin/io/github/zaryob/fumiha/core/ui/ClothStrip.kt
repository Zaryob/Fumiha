package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/** How thick a band of cloth is that shows its cover's print: one wave fits across it. */
val ClothStripWidth = 12.dp

/** Where along the band its stitches lie, as shares of its length: where a cover has them down its spine. */
internal val StripStitches = listOf(0.12f, 0.38f, 0.62f, 0.88f)

/**
 * A narrow band of a cover's cloth, as it binds two pages: [cloth] printed with [pattern] in
 * [print], [edge] down both sides, and stitches of [stitch] where the cover is sewn.
 */
data class ClothStrip(val pattern: String, val cloth: Color, val print: Color, val edge: Color, val stitch: Color?)

/** The band of a cover in [cloth] with [pattern]. [night] keeps it seen on a dark ground, and its thread from glaring. */
fun clothStrip(cloth: Cloth, pattern: String, sewn: Boolean, night: Boolean): ClothStrip {
    val ground = if (night) mix(cloth.color, Color.White, 0.12f) else cloth.color
    val thread = if (night && cloth.words == Color.White) Color(0xFFE3E5EA) else cloth.words
    return ClothStrip(
        pattern = pattern,
        cloth = ground,
        print = mix(ground, cloth.words, if (night) 0.45f else 0.52f),
        edge = if (night) mix(cloth.deep, Color.White, 0.04f) else cloth.deep,
        stitch = thread.takeIf { sewn },
    )
}

/** [over] laid on [under] with the given [share], as a layer of that strength is. */
private fun mix(under: Color, over: Color, share: Float) = Color(
    under.red + (over.red - under.red) * share,
    under.green + (over.green - under.green) * share,
    under.blue + (over.blue - under.blue) * share,
)

/** This band as a picture [length] px long, lying across the page when [across] and standing down it otherwise. */
fun ClothStrip.picture(length: Int, across: Boolean, density: Density): ImageBitmap {
    val thick = with(density) { ClothStripWidth.roundToPx() }.coerceAtLeast(1)
    val long = length.coerceAtLeast(1)
    val image = if (across) ImageBitmap(long, thick) else ImageBitmap(thick, long)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) {
        clothStrip(this@picture, across)
    }
    return image
}

private fun DrawScope.clothStrip(strip: ClothStrip, across: Boolean) {
    drawRect(strip.cloth)
    stripPrint(strip)
    val length = if (across) size.width else size.height
    val thick = if (across) size.height else size.width
    // Along the band and across it, whichever way it lies.
    fun part(color: Color, along: Float, over: Float, long: Float, wide: Float) =
        if (across) drawRect(color, Offset(along, over), Size(long, wide)) else drawRect(color, Offset(over, along), Size(wide, long))
    val edge = 1.3.dp.toPx()
    part(strip.edge, 0f, 0f, length, edge)
    part(strip.edge, 0f, thick - edge, length, edge)
    val stitch = strip.stitch ?: return
    val thread = 1.7.dp.toPx()
    val wide = thick * 0.64f
    for (at in StripStitches) {
        val middle = length * at
        part(strip.edge, middle - thick / 2f, 0f, thick, thick)
        for (turn in -1..1) part(stitch, middle + turn * thread * 2f - thread / 2f, (thick - wide) / 2f, thread, wide)
    }
}

/** The print of a cover, small enough for a band and with its middle on the band's middle. The cloth is not turned with the band. */
private fun DrawScope.stripPrint(strip: ClothStrip) {
    val line = 0.75.dp.toPx()
    val middle = size.width / 2f
    // The first place at or before the left edge that is a whole number of [step] from [from].
    fun first(from: Float, step: Float): Float = from - kotlin.math.ceil(from / step) * step
    when (strip.pattern) {
        "waves" -> {
            val reach = 6.4.dp.toPx()
            val rings = listOf(reach, reach - 2.17.dp.toPx(), reach - 4.35.dp.toPx())
            var row = 0
            while (row * reach / 2f < size.height + reach) {
                var x = first(if (row % 2 == 0) middle - reach else middle, reach * 2f)
                while (x < size.width + reach) {
                    val center = Offset(x, row * reach / 2f)
                    drawCircle(strip.cloth, reach, center)
                    for (ring in rings) drawCircle(strip.print, ring, center, style = Stroke(line))
                    x += reach * 2f
                }
                row++
            }
        }
        "leaf" -> {
            val side = 12.dp.toPx()
            val height = side * sqrt(3f) / 2f
            var row = 0
            while (row * height < size.height) {
                var x = first(if (row % 2 == 0) middle - side / 2f else middle, side) - side
                while (x < size.width) {
                    val a = Offset(x, row * height)
                    val b = Offset(a.x + side, a.y)
                    val down = Offset(a.x + side / 2f, a.y + height)
                    leafTriangle(a, b, down, strip.print, line)
                    leafTriangle(b, down, Offset(down.x + side, down.y), strip.print, line)
                    x += side
                }
                row++
            }
        }
        "stripes" -> {
            val step = 6.dp.toPx()
            for (from in listOf(1.9.dp.toPx(), 4.1.dp.toPx())) {
                var x = first(middle - step + from, step)
                while (x < size.width) {
                    drawLine(strip.print, Offset(x, 0f), Offset(x, size.height), line)
                    x += step
                }
            }
        }
        "dots" -> {
            val step = 6.dp.toPx()
            var row = 0
            while (row * step / 2f < size.height) {
                val y = step / 4f + row * step / 2f
                var x = first(middle - step + step * if (row % 2 == 0) 0.25f else 0.75f, step)
                while (x < size.width + step) {
                    drawCircle(strip.print, 0.95.dp.toPx(), Offset(x, y))
                    x += step
                }
                row++
            }
        }
    }
}
