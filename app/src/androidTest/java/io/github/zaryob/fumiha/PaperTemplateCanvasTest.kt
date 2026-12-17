package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.engine.BuiltInPaperTemplateIds
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.prototype.ui.LocalCustomTemplateBitmap
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.drawPaperTemplate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaperTemplateCanvasTest {
    @get:Rule val compose = createComposeRule()
    private val paperBg = 0xFFFAF8F4.toInt()

    private fun render(id: String, w: Int = 300, h: Int = 400, custom: Bitmap? = null): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
            drawPaperTemplate(Canvas(bmp), w.toFloat(), h.toFloat(), id, custom, paperBg)
        }

    private fun nonPaperPixels(bmp: Bitmap): Int {
        var count = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            if (bmp.getPixel(x, y) != paperBg) count++
        }
        return count
    }

    @Test fun blankIsPurePaperWhileEveryOtherBuiltInDrawsVisibleGuides() {
        assertEquals(0, nonPaperPixels(render("blank")))
        for (id in BuiltInPaperTemplateIds - "blank") {
            val marked = nonPaperPixels(render(id))
            assertTrue("Expected visible guides for $id, got $marked pixels", marked > 100)
        }
    }

    @Test fun dotTemplateHasEInkReadableContrastAtThumbnailScale() {
        val thumb = render("dot", w = 150, h = 200)
        var darkestLuma = 255
        for (y in 0 until thumb.height) for (x in 0 until thumb.width) {
            val px = thumb.getPixel(x, y)
            val luma = (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
            if (luma < darkestLuma) darkestLuma = luma
        }
        // #FAF8F4 has luma ~248; ~40% ink over paper must drop luma well below 205 on e-ink.
        assertTrue("Dots too faint on e-ink: darkest luma=$darkestLuma", darkestLuma < 205)
    }

    @Test fun customBitmapFitsAspectAndMissingCustomBitmapFallsBackToDotGrid() {
        val custom = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val rendered = render("custom:test-1", w = 300, h = 400, custom = custom)
        assertEquals(Color.BLACK, rendered.getPixel(150, 200))
        assertEquals(paperBg, rendered.getPixel(150, 10)) // letterboxed top bar keeps paper color

        val fallback = render("custom:missing-id", w = 300, h = 400, custom = null)
        assertTrue("Missing custom bitmap should fall back to dot grid", nonPaperPixels(fallback) > 100)
    }

    @Test fun allBuiltInThumbnailsAreDistinctAndUnknownIdNormalizesToDot() {
        val signatures = HashMap<Int, MutableList<Pair<String, IntArray>>>()
        val totalPixels = 150 * 200
        for (id in BuiltInPaperTemplateIds) {
            val bmp = render(id, w = 150, h = 200)
            val pixels = IntArray(totalPixels)
            bmp.getPixels(pixels, 0, 150, 0, 0, 150, 200)
            val marked = pixels.count { it != paperBg }
            if (id == "blank") {
                assertEquals(0, marked)
            } else {
                assertTrue("Thumbnail $id has too few guide pixels: $marked", marked > 50)
                assertTrue("Thumbnail $id is oversaturated: $marked/$totalPixels", marked < (totalPixels * 85) / 100)
            }
            val hash = pixels.contentHashCode()
            val bucket = signatures.getOrPut(hash) { mutableListOf() }
            for ((otherId, otherPixels) in bucket) {
                assertTrue("Templates $id and $otherId rendered identically at thumbnail scale", !pixels.contentEquals(otherPixels))
            }
            bucket.add(id to pixels)
        }

        val dotPixels = IntArray(totalPixels).also { render("dot", 150, 200).getPixels(it, 0, 150, 0, 0, 150, 200) }
        val unknownPixels = IntArray(totalPixels).also { render("not-a-valid-template", 150, 200).getPixels(it, 0, 150, 0, 0, 150, 200) }
        val coverNonePixels = IntArray(totalPixels).also { render(COVER_NONE_ID, 150, 200).getPixels(it, 0, 150, 0, 0, 150, 200) }
        assertArrayEquals(dotPixels, unknownPixels)
        assertArrayEquals(dotPixels, coverNonePixels)
    }

    @Test fun paperTemplateSurfaceRendersCustomBitmapViaCompositionLocal() {
        val custom = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        var requestedId: String? = null
        compose.setContent {
            CompositionLocalProvider(
                LocalCustomTemplateBitmap provides { id ->
                    requestedId = id
                    if (id == "custom:test-surface") custom else null
                },
            ) {
                PaperTemplateSurface(
                    template = "custom:test-surface",
                    modifier = Modifier.size(120.dp, 160.dp).testTag("tpl-surface"),
                ) {}
            }
        }
        compose.waitForIdle()
        assertEquals("custom:test-surface", requestedId)
        val captured = compose.onNodeWithTag("tpl-surface").captureToImage().asAndroidBitmap()
            .copy(Bitmap.Config.ARGB_8888, false)
        assertEquals(Color.BLACK, captured.getPixel(captured.width / 2, captured.height / 2))
    }

    /** The reader's note pad and ink strips are wide and short; the paper must not be squashed into them. */
    @Test fun dotsKeepTheirShapeOnASurfaceThatIsNotPageShaped() {
        val wide = render("dot", w = 1600, h = 320)
        fun inked(x: Int, y: Int) = wide.getPixel(x, y) != paperBg
        // How far apart the dot columns and the dot rows are, from the runs of marked pixels along each axis.
        fun spacing(length: Int, markedAt: (Int) -> Boolean): Float {
            val starts = (1 until length).filter { markedAt(it) && !markedAt(it - 1) }
            assertTrue("Expected a row of dots, found ${starts.size}", starts.size >= 3)
            return (starts.last() - starts.first()).toFloat() / (starts.size - 1)
        }
        val columns = spacing(wide.width) { x -> (0 until wide.height).any { inked(x, it) } }
        val rows = spacing(wide.height) { y -> (0 until wide.width).any { inked(it, y) } }
        assertEquals("columns=$columns rows=$rows", columns, rows, 2f)
        // And they cover the pad from top to bottom rather than keeping a page's margins.
        assertTrue((wide.height * 3 / 4 until wide.height).any { y -> (0 until wide.width).any { inked(it, y) } })
    }

    @Test fun repeatingPaperUsesTheProvidedPageScaleInBothAxes() {
        fun grid(unit: Float?): Bitmap = Bitmap.createBitmap(1000, 200, Bitmap.Config.ARGB_8888).also {
            drawPaperTemplate(Canvas(it), 1000f, 200f, "dot", null, paperBg, tileUnitPx = unit)
        }
        // Dot spacing is 48 page units, with the first dot half a step from each edge.
        val full = grid(null)
        val half = grid(.5f)
        assertTrue(full.getPixel(24, 24) != paperBg)
        assertTrue(full.getPixel(72, 72) != paperBg)
        assertEquals(paperBg, full.getPixel(12, 12))
        assertTrue(half.getPixel(12, 12) != paperBg)
        assertTrue(half.getPixel(36, 36) != paperBg)
        assertEquals(paperBg, half.getPixel(24, 24))
    }

    @Test fun aLayoutOnASurfaceThatIsNotPageShapedIsFittedAndCentred() {
        val wide = render("cornell", w = 1600, h = 400)
        // A 400px tall page is 300px wide, so nothing may be drawn outside the middle 300px.
        for (y in 0 until wide.height) for (x in 0 until wide.width) {
            if (x < 645 || x > 955) assertEquals("pixel $x,$y", paperBg, wide.getPixel(x, y))
        }
        assertTrue(nonPaperPixels(wide) > 100)
    }
}
