package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.prototype.reader.NATIVE_SAMPLE_STRIDE
import io.github.zaryob.fumiha.prototype.reader.NativeStrokeRenderer
import io.github.zaryob.fumiha.prototype.reader.SoftwareInk
import io.github.zaryob.fumiha.prototype.reader.drawNotebookInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The pens as the app draws them on an Android without the BOOX pen engine. */
@RunWith(AndroidJUnit4::class)
class SoftwareInkTest {
    private val red = 0xFFD32F2F.toInt()
    private val ink = 0xFF1E1D1B.toInt()

    private fun packed(vararg points: Pair<Float, Float>, pressure: Float = -1f): FloatArray =
        FloatArray(points.size * NATIVE_SAMPLE_STRIDE).also { out ->
            points.forEachIndexed { i, (x, y) ->
                out[i * NATIVE_SAMPLE_STRIDE] = x
                out[i * NATIVE_SAMPLE_STRIDE + 1] = y
                out[i * NATIVE_SAMPLE_STRIDE + 2] = pressure
                out[i * NATIVE_SAMPLE_STRIDE + 3] = Float.NaN
                out[i * NATIVE_SAMPLE_STRIDE + 4] = Float.NaN
            }
        }

    /** A line of points from one end to the other, as a pen would report them. */
    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 40) =
        Array(steps + 1) { i -> (x0 + (x1 - x0) * i / steps) to (y0 + (y1 - y0) * i / steps) }

    private fun draw(kind: String, samples: FloatArray, width: Float, argb: Int, size: Int = 400): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
            bmp.eraseColor(Color.WHITE)
            assertTrue(SoftwareInk.draw(android.graphics.Canvas(bmp), kind, samples, width, argb))
        }

    private fun inked(bmp: Bitmap, x: Int, y: Int) = bmp.getPixel(x, y) != Color.WHITE

    /** How many inked pixels a line across the bitmap at right angles to the stroke meets. */
    private fun thicknessAcross(bmp: Bitmap, x0: Int, y0: Int, dx: Int, dy: Int, reach: Int): Int =
        (-reach..reach).count { k -> val x = x0 + k * dx; val y = y0 + k * dy; x in 0 until bmp.width && y in 0 until bmp.height && inked(bmp, x, y) }

    @Test fun theMarkerLetsThePageShowThrough() {
        val bmp = draw("marker", packed(*line(40f, 200f, 360f, 200f)), 30f, red)
        val middle = bmp.getPixel(200, 200)
        // Red multiplied into white at half strength: the green and blue of the page still show.
        assertTrue("marker is opaque: ${Integer.toHexString(middle)}", Color.green(middle) > 100 && Color.blue(middle) > 100)
        assertTrue(Color.red(middle) > Color.green(middle))
        // Crossing itself, one stroke does not grow darker.
        val crossing = draw("marker", packed(*line(40f, 200f, 360f, 200f), *line(360f, 200f, 40f, 200f)), 30f, red)
        assertEquals(middle, crossing.getPixel(200, 200))
    }

    @Test fun theCalligraphyNibIsBroadAcrossItsEdgeAndAHairlineAlongIt() {
        // The right hand's nib rises to the right, "/": a stroke down to the right crosses it.
        val across = draw("calligraphy", packed(*line(100f, 100f, 300f, 300f)), 30f, ink)
        val along = draw("calligraphy", packed(*line(100f, 300f, 300f, 100f)), 30f, ink)
        val broad = thicknessAcross(across, 200, 200, 1, -1, 80)
        val thin = thicknessAcross(along, 200, 200, 1, 1, 80)
        assertTrue("broad $broad, thin $thin", broad > thin * 3)
        // The left hand's nib is the mirror: the same stroke is now the thin one.
        val left = draw("calligraphyLeft", packed(*line(100f, 100f, 300f, 300f)), 30f, ink)
        assertTrue(thicknessAcross(left, 200, 200, 1, -1, 80) < broad / 3)
    }

    @Test fun thePencilAndTheCharcoalHaveGrain() {
        for (kind in listOf("pencil", "charcoal")) {
            val bmp = draw(kind, packed(*line(40f, 200f, 360f, 200f)), 24f, ink)
            var ink = 0
            var paper = 0
            for (x in 100 until 300) for (y in 196..204) if (inked(bmp, x, y)) ink++ else paper++
            assertTrue("$kind has no ink", ink > 400)
            assertTrue("$kind has no grain: $paper gaps", paper > 60)
        }
    }

    @Test fun withoutPressureTheBrushComesToAPointAndTheFountainPenThins() {
        val brush = draw("brush", packed(*line(20f, 200f, 380f, 200f, steps = 90)), 30f, ink)
        val middle = thicknessAcross(brush, 200, 200, 0, 1, 40)
        val end = thicknessAcross(brush, 24, 200, 0, 1, 40)
        assertTrue("brush middle $middle, end $end", end * 3 < middle)
        val pen = draw("pen", packed(*line(20f, 200f, 380f, 200f, steps = 90)), 20f, ink)
        assertTrue(thicknessAcross(pen, 24, 200, 0, 1, 40) < thicknessAcross(pen, 200, 200, 0, 1, 40))
    }

    @Test fun aBooxKeepsItsOwnEngineAndOtherDevicesDrawTheTipsThemselves() {
        var asked = 0
        val engine = NativeStrokeRenderer { _, _, _, _, _ -> asked++; true }
        val withEngine = page { drawNotebookInk("calligraphy", "#1E1D1B", 12f, diagonal(), false, engine) }
        assertEquals(1, asked)
        // The engine drew (nothing, here); the app did not draw over it.
        assertTrue(withEngine.none { it != Color.WHITE })
        val without = page { drawNotebookInk("calligraphy", "#1E1D1B", 12f, diagonal(), false, null) }
        assertTrue(without.any { it != Color.WHITE })
    }

    private fun diagonal() = (0..20).map { InkSample(300f + it * 20f, 300f + it * 20f) }

    private fun page(width: Int = 1000, height: Int = 1333, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): IntArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(android.graphics.Canvas(bmp)), Size(width.toFloat(), height.toFloat()), block)
        return IntArray(width * height).also { bmp.getPixels(it, 0, width, 0, 0, width, height) }
    }
}
