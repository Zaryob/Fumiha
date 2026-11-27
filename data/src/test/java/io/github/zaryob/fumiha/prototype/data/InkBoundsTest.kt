package io.github.zaryob.fumiha.prototype.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkBoundsTest {
    @Test fun usesTheFirstEdgeInsteadOfClampingTheEndpoint() {
        assertEquals(0f to 200f, inkPaperExit(100f, 100f, -100f, 300f))
        assertEquals(950f to 0f, inkPaperExit(900f, 100f, 1100f, -300f))
        assertEquals(500f to READER_INK_HEIGHT.toFloat(), inkPaperExit(500f, 1100f, 500f, 1700f))
        assertTrue(isOnInkPaper(0f, 200f))
        assertFalse(isOnInkPaper(-1f, 200f))
    }
}
