package io.github.zaryob.fumiha.ink

import io.github.zaryob.fumiha.ink.InkSample
import io.github.zaryob.fumiha.ink.encodeInkSamples
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class InkBoundsTest {
    private fun line(vararg at: Pair<Float, Float>) = at.map { (x, y) -> InkSample(x, y) }

    @Test fun aLineTheFingerDrewIsToldFromAHandThatRested() {
        val drawn = line(100f to 200f, 160f to 210f, 260f to 230f)
        assertTrue(isDrawnLine(drawn, 600f, 800f, contactDp = 9f))
        // Some screens do not report how wide a touch is.
        assertTrue(isDrawnLine(drawn, 600f, 800f, contactDp = 0f))
        // The side of a hand slides as well, but it is wide.
        assertFalse(isDrawnLine(drawn, 600f, 800f, contactDp = 48f))
        // A knuckle that rests stirs a little and goes nowhere.
        assertFalse(isDrawnLine(line(100f to 200f, 108f to 204f, 112f to 206f), 600f, 800f, contactDp = 12f))
        assertFalse(isDrawnLine(line(100f to 200f), 600f, 800f, contactDp = 9f))
        assertFalse(isDrawnLine(emptyList(), 600f, 800f, contactDp = 0f))
    }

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

    private fun pen(vararg points: Pair<Float, Float>, kind: String = "pen") =
        DemoStroke(3f, "#1E1D1B", encodeInkSamples(points.map { InkSample(it.first, it.second) }), kind)

    @Test
    fun aSnippetIsTheFirstWordWrittenOnThePage() {
        val word = listOf(pen(100f to 200f, 140f to 260f), pen(150f to 200f, 200f to 260f))
        val farAway = pen(700f to 1000f, 760f to 1040f)
        val snippet = inkSnippet(word + farAway + pen(210f to 200f, 250f to 260f))!!

        // The stroke across the page ends the piece, and so does everything drawn after it.
        assertEquals(2, snippet.lines.size)
        assertEquals(100f, snippet.width)
        assertEquals(60f, snippet.height)
        assertEquals(0f to 0f, snippet.lines[0].first())
        assertEquals(1f to 1f, snippet.lines[1].last())
    }

    @Test
    fun marksOverTheTextAndOversizedStrokesAreNotHandwriting() {
        assertEquals(null, inkSnippet(listOf(mark(200f), mark(231f, kind = "underline"))))
        assertEquals(null, inkSnippet(emptyList()))
        // A frame drawn first is skipped; the word inside it is the snippet.
        val frame = pen(50f to 50f, 950f to 50f, 950f to 900f, 50f to 900f)
        val snippet = inkSnippet(listOf(mark(100f), frame, pen(300f to 300f, 360f to 340f)))!!
        assertEquals(1, snippet.lines.size)
        // A single dot gets a box large enough to draw in, and sits in its middle.
        val dot = inkSnippet(listOf(pen(400f to 400f)))!!
        assertEquals(12f, dot.width)
        assertEquals(0.5f to 0.5f, dot.lines.single().single())
    }

    @Test
    fun aLongStrokeIsThinnedButKeepsItsEnds() {
        val long = pen(*Array(500) { 100f + it * 0.5f to 300f + (it % 7) })
        val line = inkSnippet(listOf(long))!!.lines.single()
        assertTrue(line.size <= 50)
        assertEquals(0f, line.first().first)
        assertEquals(1f, line.last().first)
    }
}
