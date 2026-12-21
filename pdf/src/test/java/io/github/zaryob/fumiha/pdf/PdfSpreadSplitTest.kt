package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfSpreadSplitTest {
    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun fillRect(pixels: IntArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        for (y in y0 until y1) for (x in x0 until x1) pixels[y * w + x] = color
    }

    @Test fun spreadDetectionRequiresLandscapeAspect() {
        assertTrue(PdfSpreadSplit.isSpreadPage(1190f, 842f))
        assertFalse(PdfSpreadSplit.isSpreadPage(595f, 842f))
        assertFalse(PdfSpreadSplit.isSpreadPage(800f, 800f))
    }

    @Test fun splitsLandscapeSpreadWithOffCenterDarkSpineAndCropsEachHalf() {
        val w = 192
        val h = 136
        val paper = argb(245, 242, 236)
        val ink = argb(25, 25, 25)
        val spine = argb(95, 92, 88)
        val pixels = IntArray(w * h) { paper }
        // Spine shadow slightly right of center around x=102..105 (~53-55% of width)
        fillRect(pixels, w, 102, 0, 106, h, spine)
        // Left page text block (x=20..88)
        fillRect(pixels, w, 20, 20, 88, 116, ink)
        // Right page text block (x=118..178)
        fillRect(pixels, w, 118, 20, 178, 116, ink)

        val pageW = 1200f
        val pageH = 850f
        val gutter = PdfSpreadSplit.findSpineGutter(pixels, w, h)
        assertTrue("Expected gutter near spine (~0.54), got $gutter", gutter in 0.51f..0.57f)

        val leftHalf = PdfSpreadSplit.splitHalfBounds(pixels, w, h, pageW, pageH, halfIndex = 0, rtl = false)
        val rightHalf = PdfSpreadSplit.splitHalfBounds(pixels, w, h, pageW, pageH, halfIndex = 1, rtl = false)

        assertTrue("Left half must stay left of spine, right=${leftHalf.right}", leftHalf.right <= gutter * pageW + 2f)
        assertTrue("Left half should trim outer margin, left=${leftHalf.left}", leftHalf.left >= 80f)
        assertTrue("Right half must stay right of spine, left=${rightHalf.left}", rightHalf.left >= gutter * pageW - 2f)
        assertTrue("Right half should trim outer margin, right=${rightHalf.right}", rightHalf.right <= 1150f)

        // RTL reverses the order of halves
        val rtlFirst = PdfSpreadSplit.splitHalfBounds(pixels, w, h, pageW, pageH, halfIndex = 0, rtl = true)
        val rtlSecond = PdfSpreadSplit.splitHalfBounds(pixels, w, h, pageW, pageH, halfIndex = 1, rtl = true)
        assertEquals(rightHalf, rtlFirst)
        assertEquals(leftHalf, rtlSecond)
    }

    @Test fun portraitPageFallsBackToWholePageAutoCrop() {
        val w = 136
        val h = 192
        val pixels = IntArray(w * h) { argb(255, 255, 255) }
        fillRect(pixels, w, 30, 30, 106, 160, argb(20, 20, 20))

        val half0 = PdfSpreadSplit.splitHalfBounds(pixels, w, h, 595f, 842f, halfIndex = 0, rtl = false)
        val whole = PdfAutoCrop.detectContentBounds(pixels, w, h, 595f, 842f)
        assertEquals(whole, half0)
    }

    @Test fun positionCodecPreservesSplitLayout() {
        val encoded = PdfReadingPosition(4, "split", "width", 100, 1, 0, 120).encode()
        val decoded = PdfReadingPosition.decode(encoded)
        assertEquals(4, decoded?.page)
        assertEquals("split", decoded?.layout)
        assertEquals(1, decoded?.column)
        assertEquals(120, decoded?.panY)
    }
}
