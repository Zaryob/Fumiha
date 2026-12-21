package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageLayoutTest {
    @Test fun pdfToneMatrixPreservesWhiteWhileEnhancingDarkAndBleachingLight() {
        assertNull(buildPdfToneMatrix(0, 0, 0))
        val enh = buildPdfToneMatrix(0, 80, 0)!!
        fun apply(m: FloatArray, x: Float) = (x * m[0] + m[4]).coerceIn(0f, 255f)
        assertEquals(255f, apply(enh, 255f), 0.5f)
        assertTrue(apply(enh, 150f) < 150f)

        val bleach = buildPdfToneMatrix(0, 0, 80)!!
        assertTrue(apply(bleach, 200f) >= 254f)
        assertTrue(apply(bleach, 20f) < 30f)
    }

    @Test fun readsBothColumnsBetweenSpanningTitleAndFootnote() {
        val layout = PdfTextLayout(600, 800, listOf(
            line("Title across the page", 95f, 80f, 500f),
            line("Left column starts here", 35f, 140f, 260f),
            line("Right column starts here", 320f, 140f, 560f),
            line("and continues on the left.", 35f, 155f, 265f),
            line("and continues on the right.", 320f, 155f, 565f),
            line("Footnote across the page.", 35f, 725f, 560f),
        ))
        assertEquals(listOf(
            "Title across the page",
            "Left column starts here and continues on the left.",
            "Right column starts here and continues on the right.",
            "Footnote across the page.",
        ), orderPdfText(layout).map { it.text })
    }

    @Test fun detectColumnRegionsIdentifiesSpanningTitleAndDualColumns() {
        val layout = PdfTextLayout(600, 800, listOf(
            line("Title across the page", 95f, 80f, 500f),
            line("Left col 1", 35f, 140f, 260f),
            line("Right col 1", 320f, 140f, 560f),
            line("Left col 2", 35f, 160f, 265f),
            line("Right col 2", 320f, 160f, 565f),
        ))
        val regions = detectColumnRegions(600f, 800f, layout)
        assertEquals(3, regions.size)
        // First region spans the title across both columns
        assertTrue(regions[0].right - regions[0].left > 350f)
        // Next regions split left then right columns
        assertTrue(regions[1].right < 350f)
        assertTrue(regions[2].left > 250f)
    }

    @Test fun detectColumnRegionsFallsBackToSingleRegionWithoutGutter() {
        val layout = PdfTextLayout(600, 800, listOf(
            line("Normal paragraph line 1 spanning full column.", 60f, 100f, 540f),
            line("Normal paragraph line 2 spanning full column.", 60f, 120f, 540f),
        ))
        val regions = detectColumnRegions(600f, 800f, layout)
        assertEquals(listOf(PageBox(0f, 0f, 600f, 800f)), regions)
    }

    private fun line(text: String, left: Float, top: Float, right: Float) =
        PdfTextLine(text, PageBox(left, top, right, top + 12f))
}
