package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.prototype.reader.drawNotebookInk
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Strokes on a notebook sheet, drawn where they were written. */
@RunWith(AndroidJUnit4::class)
class NotebookInkTest {
    @Test fun aStrokeOnAPageOnItsSideIsDrawnWhereItWasWritten() {
        // Sheet units of a page on its side: 1333 across, 1000 down. A stroke near the right edge.
        val near = listOf(InkSample(1300f, 500f), InkSample(1320f, 500f))
        val pixels = page(width = 1333, height = 1000) {
            drawNotebookInk("ballpoint", "#1E1D1B", 6f, near, false, null, sheetWidth = 1333f, sheetHeight = 1000f)
        }
        val row = 500 * 1333
        assertTrue((1295..1325).any { pixels[row + it] != Color.WHITE })
        assertTrue((0..1200).none { pixels[row + it] != Color.WHITE })
    }

    private fun page(width: Int, height: Int, block: DrawScope.() -> Unit): IntArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(android.graphics.Canvas(bmp)), Size(width.toFloat(), height.toFloat()), block)
        return IntArray(width * height).also { bmp.getPixels(it, 0, width, 0, 0, width, height) }
    }
}
