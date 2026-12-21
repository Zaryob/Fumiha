package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.PdfInkMark
import io.github.zaryob.fumiha.pdf.PdfTextLayout
import io.github.zaryob.fumiha.pdf.PdfTextLine
import io.github.zaryob.fumiha.pdf.PdfTextWord
import io.github.zaryob.fumiha.pdf.snapMarkToPdfTextLines
import io.github.zaryob.fumiha.pdf.subdivideParagraphBox
import io.github.zaryob.fumiha.state.PageBox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.applyEraseInkAtPayload
import io.github.zaryob.fumiha.state.inkFields
import io.github.zaryob.fumiha.state.parseInkFieldsList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkPenFixesTest {
    @Test
    fun underlineAndStrikeSnapToMatchedTextWordsAndHandleMultiLineDrags() {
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
        val projectionHeight = READER_INK_HEIGHT.toFloat()

        // Wobbly underline right below line 1 ("hello world").
        val underlineSamples = listOf(
            InkSample(180f, 255f), // x=108 in 600px space, y=153 in 800px space (below bottom=150)
            InkSample(350f, 265f),
            InkSample(530f, 248f), // x=318 in 600px space (overlaps "world")
        )
        val snappedUnderlines = snapMarkToPdfTextLines(
            samples = underlineSamples,
            tool = "underline",
            projectionHeightInk = projectionHeight,
            layout = layout,
        )
        assertEquals(1, snappedUnderlines.size)
        val line1 = snappedUnderlines.single()
        assertEquals(2, line1.size)
        assertEquals(line1[0].y, line1[1].y, 0.01f)
        // Snapped to full spanned words: left=100 -> 166.7, right=340 -> 566.7, below baseline bottom=150 (> 250 in inkY).
        assertEquals(100f / 600f * READER_INK_WIDTH, line1[0].x, 1f)
        assertEquals(340f / 600f * READER_INK_WIDTH, line1[1].x, 1f)
        assertTrue(line1[0].y > 150f / 800f * projectionHeight)

        // PdfInkMark must recognize the snapped underline as covering "hello" and "world" (not "today").
        val mark = PdfInkMark(
            DemoStroke(2f, "#000", io.github.zaryob.fumiha.engine.encodeInkSamples(line1), "underline", 4f),
            600f,
            800f,
        )
        val coveredWords = layout.lines[0].words.filter { mark.covers(it.bounds) }.map { it.text }
        assertEquals(listOf("hello", "world"), coveredWords)

        // Continuous strike drag across both line 1 and line 2 produces 2 straight horizontal segments.
        val multiStrikeSamples = listOf(
            InkSample(200f, 225f), // inside line 1 y ~ 135
            InkSample(520f, 230f),
            InkSample(250f, 325f), // inside line 2 y ~ 195
            InkSample(580f, 330f),
        )
        val snappedStrikes = snapMarkToPdfTextLines(
            samples = multiStrikeSamples,
            tool = "strike",
            projectionHeightInk = projectionHeight,
            layout = layout,
        )
        assertEquals(2, snappedStrikes.size)
        assertEquals(snappedStrikes[0][0].y, snappedStrikes[0][1].y, 0.01f)
        assertEquals(snappedStrikes[1][0].y, snappedStrikes[1][1].y, 0.01f)
        assertTrue(snappedStrikes[0][0].y < 250f && snappedStrikes[1][0].y > 300f)
    }

    @Test
    fun splitEmbeddedParagraphBoxesSubdivideCleanlySoMarksDoNotSnapToWholeParagraph() {
        val bands = subdivideParagraphBox(
            paragraphText = listOf("First line of text", "Second line of text", "Third line of text"),
            paragraphBox = PageBox(100f, 100f, 500f, 280f), // height = 180 across 3 lines (60 each)
        )
        assertEquals(3, bands.size)
        assertEquals(100f, bands[0].bounds!!.top, 0.1f)
        assertEquals(160f, bands[0].bounds!!.bottom, 0.1f)
        assertEquals(160f, bands[1].bounds!!.top, 0.1f)
        assertEquals(220f, bands[1].bounds!!.bottom, 0.1f)
        assertEquals(220f, bands[2].bounds!!.top, 0.1f)
        assertEquals(280f, bands[2].bounds!!.bottom, 0.1f)

        // Even if an oversized multi-line line box appears alongside normal lines, snapping rejects the giant box
        // instead of drawing an underline below the entire paragraph.
        val mixedLayout = PdfTextLayout(
            width = 600,
            height = 800,
            lines = listOf(
                PdfTextLine("normal line one", PageBox(100f, 100f, 500f, 125f)),
                PdfTextLine("giant paragraph box", PageBox(100f, 140f, 500f, 540f)),
                PdfTextLine("normal line two", PageBox(100f, 560f, 500f, 585f)),
            ),
        )
        val snapped = snapMarkToPdfTextLines(
            samples = listOf(InkSample(200f, 350f), InkSample(450f, 355f)),
            tool = "underline",
            projectionHeightInk = READER_INK_HEIGHT.toFloat(),
            layout = mixedLayout,
        )
        assertEquals(1, snapped.size)
        // Must stay near y~352 via horizontal straightening, NOT jump down to y=540 (~900 inkY)!
        assertTrue("Expected y near 352, not paragraph bottom: ${snapped.single()[0].y}", snapped.single()[0].y < 420f)
    }

    @Test
    fun aMarkDrawnBetweenTwoLinesLandsOnTheNearestLineOnly() {
        // Tight leading: each line's tolerance band reaches into its neighbours.
        val lines = (0..2).map { row ->
            PdfTextLine("line $row", PageBox(100f, 100f + row * 32f, 500f, 128f + row * 32f))
        }
        val layout = PdfTextLayout(600, 800, lines)
        val height = READER_INK_HEIGHT.toFloat()
        fun ink(x: Float, y: Float) = InkSample(x / 600f * READER_INK_WIDTH, y / 800f * height)

        // Just under the first line, inside the top band of the second.
        val underline = snapMarkToPdfTextLines(listOf(ink(150f, 130f), ink(300f, 131f)), "underline", height, layout)
        assertEquals(1, underline.size)
        assertEquals(128f / 800f * height, underline.single().first().y, height * 0.01f)

        val strike = snapMarkToPdfTextLines(listOf(ink(150f, 150f), ink(300f, 149f)), "strike", height, layout)
        assertEquals(1, strike.size)
        assertEquals(146f / 800f * height, strike.single().first().y, height * 0.01f)
    }

    @Test
    fun readingModelEraseInkAtPreservesMetadataAndSupportsAreaMode() {
        val before = listOf(
            DemoStroke(6f, "#2E5E8E", "100,200 400,200", kind = "pen", pageWidth = 12f, paperAspect = 1.4f),
            DemoStroke(24f, "#E4C680", "100,500 400,500", kind = "marker", pageWidth = 48f, paperAspect = 1.4f),
        ).map(DemoStroke::inkFields)

        val (afterArea, changedArea) = applyEraseInkAtPayload(before, "page:area:20:250,160 250,240", "stroke")
        assertTrue(changedArea)
        val parsed = parseInkFieldsList(afterArea)
        assertEquals(3, parsed.size)
        assertEquals(listOf("pen", "pen", "marker"), parsed.map { it.kind })
        assertEquals(listOf(12f, 12f, 48f), parsed.map { it.pageWidth })
        assertEquals(listOf(1.4f, 1.4f, 1.4f), parsed.map { it.paperAspect })

        // Missing everything reports changed = false so no GC flash/repaint runs.
        val (afterMiss, changedMiss) = applyEraseInkAtPayload(before, "page:stroke:18:900,900 920,920", "stroke")
        assertFalse(changedMiss)
        assertEquals(before, afterMiss)
    }
}
