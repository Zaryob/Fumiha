package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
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

    private fun mark(y: Float, kind: String = "marker", color: String = "#D4A017") =
        DemoStroke(8f, color, encodeInkSamples(listOf(InkSample(100f, y), InkSample(700f, y))), kind, 19f)

    @Test
    fun marksOnNeighbouringLinesAreOnePassage() {
        val strokes = listOf(mark(200f), mark(231f), mark(262f))

        assertEquals(listOf(listOf(0, 1, 2)), inkMarkGroups(strokes))
    }

    @Test
    fun aSkippedLineAnotherColourOrAnotherKindStartsANewPassage() {
        val pen = DemoStroke(3f, "#1E1D1B", encodeInkSamples(listOf(InkSample(0f, 0f), InkSample(9f, 9f))), "pen")
        val strokes = listOf(mark(200f), pen, mark(231f), mark(293f), mark(324f, color = "#2E5E8E"), mark(355f, kind = "underline", color = "#2E5E8E"))

        // Ordinary ink between two marks does not split them; a gap of a whole line does.
        assertEquals(listOf(listOf(0, 2), listOf(3), listOf(4), listOf(5)), inkMarkGroups(strokes))
    }
}
