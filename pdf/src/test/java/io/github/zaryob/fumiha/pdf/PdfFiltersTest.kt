package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfFiltersTest {

    @Test
    fun pdfToneMatrixHandlesWatermarkFadeInvertAndSepia() {
        assertNull(buildPdfToneMatrix(0, 0, 0, watermarkFade = 0, invert = false, sepia = false))

        val wm = buildPdfToneMatrix(0, 0, 0, watermarkFade = 60)
        assertNotNull(wm)
        val blackOut = wm!![0] * 0f + wm[4]
        val faintOut = wm[0] * 220f + wm[4]
        assertEquals(0f, blackOut, 0.5f)
        assertTrue("Expected faint watermark grey to bleach to white, got $faintOut", faintOut >= 255f)

        val inv = buildPdfToneMatrix(0, 0, 0, invert = true)
        assertNotNull(inv)
        assertEquals(255f, inv!![0] * 0f + inv[4], 0.5f)
        assertEquals(0f, inv[0] * 255f + inv[4], 0.5f)

        val sep = buildPdfToneMatrix(0, 0, 0, sepia = true)
        assertNotNull(sep)
        val rWhite = sep!![0] * 255f + sep[4]
        val gWhite = sep[6] * 255f + sep[9]
        val bWhite = sep[12] * 255f + sep[14]
        assertTrue("Expected warm sepia tint R>G>B, got $rWhite,$gWhite,$bWhite", rWhite > gWhite && gWhite > bWhite)
    }

    @Test
    fun sharpenArgbPixelsEnhancesEdgeContrast() {
        val bg = 0xFF646464.toInt()
        val center = 0xFFB4B4B4.toInt()
        val pixels = IntArray(9) { bg }.also { it[4] = center }

        val unchanged = sharpenArgbPixels(pixels, 3, 3, 0)
        assertEquals(center, unchanged[4])

        val sharp = sharpenArgbPixels(pixels, 3, 3, 100)
        val sharpenedCenterR = (sharp[4] shr 16) and 0xFF
        assertTrue("Expected sharpened center > 180, got $sharpenedCenterR", sharpenedCenterR > 180)
    }
}
