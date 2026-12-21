package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfAutoCropTest {
    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun fillRect(pixels: IntArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        for (y in y0 until y1) for (x in x0 until x1) pixels[y * w + x] = color
    }

    @Test fun trimsWideWhiteMargins() {
        val w = 136
        val h = 192
        val pixels = IntArray(w * h) { argb(255, 255, 255) }
        fillRect(pixels, w, 30, 35, 106, 155, argb(25, 25, 25))

        val box = PdfAutoCrop.detectContentBounds(pixels, w, h, 595f, 842f)
        assertTrue("Expected left margin trimmed (left=${box.left})", box.left in 100f..135f)
        assertTrue("Expected right margin trimmed (right=${box.right})", box.right in 460f..500f)
        assertTrue("Expected top margin trimmed (top=${box.top})", box.top in 120f..160f)
        assertTrue("Expected bottom margin trimmed (bottom=${box.bottom})", box.bottom in 670f..720f)
    }

    @Test fun trimsYellowedScannedPaperMargins() {
        val w = 136
        val h = 192
        val paper = argb(212, 206, 192)
        val ink = argb(40, 38, 34)
        val pixels = IntArray(w * h) { paper }
        fillRect(pixels, w, 28, 32, 108, 160, ink)

        val box = PdfAutoCrop.detectContentBounds(pixels, w, h, 600f, 800f)
        assertTrue("Yellowed paper margins should trim cleanly, left=${box.left}", box.left in 95f..135f)
        assertTrue("Yellowed paper margins should trim cleanly, right=${box.right}", box.right in 465f..505f)
        assertTrue("Yellowed paper margins should trim cleanly, top=${box.top}", box.top in 105f..145f)
        assertTrue("Yellowed paper margins should trim cleanly, bottom=${box.bottom}", box.bottom in 660f..700f)
    }

    @Test fun ignoresThinDarkScannerBorderLine() {
        val w = 136
        val h = 192
        val paper = argb(245, 243, 238)
        val ink = argb(30, 30, 30)
        val pixels = IntArray(w * h) { paper }
        // Dark scanner line along left border x=0..1, separated from text starting at x=28.
        fillRect(pixels, w, 0, 0, 2, h, argb(20, 20, 20))
        fillRect(pixels, w, 28, 36, 108, 156, ink)

        val box = PdfAutoCrop.detectContentBounds(pixels, w, h, 595f, 842f)
        assertTrue("Expected left scanner line ignored, left=${box.left}", box.left >= 95f)
        assertTrue("Expected right margin trimmed, right=${box.right}", box.right <= 500f)
    }

    @Test fun clampsSparseTwoLinePageToMinimumBoxSize() {
        val w = 136
        val h = 192
        val pixels = IntArray(w * h) { argb(255, 255, 255) }
        // Tiny 2-line ending near top-left
        fillRect(pixels, w, 30, 30, 50, 38, argb(20, 20, 20))

        val box = PdfAutoCrop.detectContentBounds(pixels, w, h, 600f, 800f)
        assertEquals(600f * 0.35f, box.width, 0.5f)
        assertEquals(800f * 0.25f, box.height, 0.5f)
    }

    @Test fun blankPageReturnsFullPageBounds() {
        val w = 136
        val h = 192
        val pixels = IntArray(w * h) { argb(248, 246, 240) }
        val box = PdfAutoCrop.detectContentBounds(pixels, w, h, 595f, 842f)
        assertEquals(PageBox(0f, 0f, 595f, 842f), box)
    }
}
