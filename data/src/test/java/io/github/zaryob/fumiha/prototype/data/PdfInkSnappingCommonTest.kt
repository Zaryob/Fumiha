package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.InkSample
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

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
}
