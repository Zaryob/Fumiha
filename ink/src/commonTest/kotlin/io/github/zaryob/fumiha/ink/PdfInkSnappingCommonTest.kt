package io.github.zaryob.fumiha.ink

import io.github.zaryob.fumiha.ink.InkSample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PdfInkSnappingCommonTest {

    @Test
    fun underlineAndStrikeSnapToSpannedPdfWordsAndMultiLineSegments() {
        val layout = PdfTextLayout(
            width = 600,
            height = 800,
            lines = listOf(
                PdfTextLine(
                    text = "hello world today",
                    bounds = PageBox(100f, 120f, 500f, 150f),
                    words = listOf(
                        PdfTextWord("hello", PageBox(100f, 120f, 200f, 150f)),
                        PdfTextWord("world", PageBox(220f, 120f, 340f, 150f)),
                        PdfTextWord("today", PageBox(360f, 120f, 500f, 150f)),
                    ),
                ),
                PdfTextLine(
                    text = "second line here",
                    bounds = PageBox(100f, 180f, 480f, 210f),
                    words = listOf(
                        PdfTextWord("second", PageBox(100f, 180f, 240f, 210f)),
                        PdfTextWord("line", PageBox(260f, 180f, 340f, 210f)),
                        PdfTextWord("here", PageBox(360f, 180f, 480f, 210f)),
                    ),
                ),
            ),
        )
        val heightInk = READER_INK_HEIGHT.toFloat()
        // Underline across "world" and "today" on line 1 (x layout 220..500 -> ink 366..833, y layout 150 -> ink 250).
        val underlineSamples = listOf(InkSample(370f, 250f), InkSample(820f, 252f))
        val snappedUnderline = snapMarkToPdfTextLines(underlineSamples, "underline", heightInk, layout)
        assertEquals(1, snappedUnderline.size)
        val seg = snappedUnderline.single()
        assertEquals(220f / 0.6f, seg.first().x, 1.5f)
        assertEquals(500f / 0.6f, seg.last().x, 1.5f)
        assertTrue(seg.first().y == seg.last().y)
        assertTrue(seg.first().y > 250f)

        // Strike spanning both lines splits into 2 horizontal segments.
        val multiLineStrike = listOf(InkSample(380f, 225f), InkSample(550f, 325f))
        val snappedStrike = snapMarkToPdfTextLines(multiLineStrike, "strike", heightInk, layout)
        assertEquals(2, snappedStrike.size)
        assertTrue(snappedStrike[0].first().y < snappedStrike[1].first().y)
    }

    @Test
    fun aLassoBoxOnlyTakesTheWordsItsMiddleHolds() {
        val above = PdfTextWord("above", PageBox(100f, 80f, 300f, 110f))
        val circled = PdfTextWord("circled", PageBox(120f, 120f, 240f, 150f))
        val below = PdfTextWord("below", PageBox(100f, 152f, 260f, 182f))
        // A tight box round "circled": the lines above and below come near it but not inside it.
        val box = PageBox(115f, 116f, 245f, 150f)
        assertEquals(listOf(circled), listOf(above, circled, below).middleInside(box))
    }
}
