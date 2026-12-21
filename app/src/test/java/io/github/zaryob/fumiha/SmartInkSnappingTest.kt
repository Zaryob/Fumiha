package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.PageBox
import io.github.zaryob.fumiha.pdf.PdfInkMark
import io.github.zaryob.fumiha.pdf.PdfTextLayout
import io.github.zaryob.fumiha.pdf.PdfTextLine
import io.github.zaryob.fumiha.pdf.PdfTextWord
import io.github.zaryob.fumiha.pdf.parseEpubCircleHighlightStrokes
import io.github.zaryob.fumiha.pdf.snapCircleToPdfTextLines

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.detectCircleHighlightLoop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SmartInkSnappingTest {

    private fun inkEllipse(cx: Float, cy: Float, rx: Float, ry: Float, count: Int = 28): List<Pair<Float, Float>> =
        List(count) { i ->
            val a = 2.0 * Math.PI * i / (count - 1)
            (cx + rx * cos(a).toFloat()) to (cy + ry * sin(a).toFloat())
        }

    @Test
    fun circleAroundPdfWordsSnapsToCoveredWordHighlightSegments() {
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

        // Circle around "world" (layout x=220..340 -> ink x=367..567; layout y=120..150 -> ink y=200..250).
        val wordLoop = detectCircleHighlightLoop(inkEllipse(467f, 225f, 115f, 42f))
        assertNotNull(wordLoop)
        val singleSegments = snapCircleToPdfTextLines(wordLoop!!, heightInk, layout)
        assertEquals(1, singleSegments.size)
        val seg = singleSegments.single()
        val mark = PdfInkMark(
            DemoStroke(12f, "#D4A017", encodeInkSamples(seg.samples), "marker", seg.pageWidth),
            600f,
            800f,
        )
        val covered = layout.lines[0].words.filter { mark.covers(it.bounds) }.map { it.text }
        assertEquals(listOf("world"), covered)

        // Circle around "world" and "line" across two lines.
        val multiLoop = detectCircleHighlightLoop(inkEllipse(480f, 275f, 140f, 95f))
        assertNotNull(multiLoop)
        val multiSegments = snapCircleToPdfTextLines(multiLoop!!, heightInk, layout)
        assertEquals(2, multiSegments.size)
        assertTrue(multiSegments[0].samples.first().y < multiSegments[1].samples.first().y)

        // Circle in blank margin returns empty so ordinary circle ink is preserved.
        val marginLoop = detectCircleHighlightLoop(inkEllipse(500f, 1000f, 120f, 80f))
        assertNotNull(marginLoop)
        assertTrue(snapCircleToPdfTextLines(marginLoop!!, heightInk, layout).isEmpty())
    }

    @Test
    fun parseEpubCircleHighlightStrokesConvertsViewPixelBoxesToMarkerInk() {
        val projection = InkProjection(0f, 0f, 1000f, 1333f)
        val rawJs = "\"[[100,200,340,232],[100,250,280,282]]\""
        val strokes = parseEpubCircleHighlightStrokes(rawJs, projection, "#D4A017", density = 2f)
        assertEquals(2, strokes.size)
        assertEquals("marker", strokes[0].kind)
        assertEquals("#D4A017", strokes[0].c)
        assertEquals(32f, strokes[0].pageWidth, 0.5f)
        assertEquals(16f, strokes[0].w, 0.5f)
        assertTrue(parseEpubCircleHighlightStrokes("\"[]\"", projection, "#D4A017", 2f).isEmpty())
        assertTrue(parseEpubCircleHighlightStrokes("null", projection, "#D4A017", 2f).isEmpty())
    }

    @Test
    fun scrapPageScribbleErasedRemovesHitStrokesOnly() {
        val strokeA = penStroke("s1", 4f, "#1E1D1B", "pen", listOf(InkSample(120f, 200f), InkSample(280f, 200f)))
        val strokeB = penStroke("s2", 4f, "#1E1D1B", "pen", listOf(InkSample(600f, 600f), InkSample(780f, 600f)))
        val page = ScrapPage(strokes = listOf(strokeA, strokeB))

        val scribble = listOf(
            110f to 192f, 270f to 196f, 115f to 204f, 265f to 208f, 120f to 214f, 260f to 218f,
        )
        val after = page.scribbleErased(scribble)
        assertEquals(listOf("s2"), after.strokes.map { it.id })

        val miss = listOf(
            400f to 100f, 560f to 104f, 405f to 112f, 555f to 118f, 410f to 124f, 550f to 128f,
        )
        assertEquals(page, page.scribbleErased(miss))
    }

    @Test
    fun requestQuickFlushSpeedsUpTransformedPenStrokeFlushWithoutAffectingNormalStrokes() {
        val fake = FakeQuickFlushOps()
        lateinit var controller: OnyxPenController
        var transformNext = false
        controller = OnyxPenController(
            ops = fake,
            onStroke = { _, _, _ -> if (transformNext) controller.requestQuickFlush() },
            onAvailabilityChanged = {},
        )
        val target = OnyxPenTarget(
            book = 1, page = 1, projection = InkProjection(0f, 0f, 1000f, 1333f),
            bounds = BooxRect(0, 0, 1000, 1333), tool = "pen", shape = "line",
            color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 6f,
            palmLock = false,
        )
        controller.attach()
        controller.setForeground(true)
        controller.configure(target, emptyList())
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)

        // Normal stroke does NOT flush at ERASER_FLUSH_DELAY_MS; it waits PEN_FLUSH_IDLE_MS.
        fake.ops.clear()
        transformNext = false
        controller.callbacks.onBeginRawDrawing(false, InkSample(100f, 100f))
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(200f, 100f)), false)
        controller.callbacks.onEndRawDrawing(false)
        fake.advanceBy(OnyxPenController.ERASER_FLUSH_DELAY_MS + 10L)
        assertFalse("Normal pen stroke should wait for PEN_FLUSH_IDLE_MS", fake.ops.contains("invalidatePanel"))
        fake.advanceBy(OnyxPenController.PEN_FLUSH_IDLE_MS)
        assertTrue(fake.ops.contains("invalidatePanel"))
        fake.advanceBy(OnyxPenController.PANEL_FLUSH_REARM_MS + 10L)

        // Transformed stroke (scribble-erase or circle-highlight) flushes at ERASER_FLUSH_DELAY_MS.
        fake.ops.clear()
        transformNext = true
        controller.callbacks.onBeginRawDrawing(false, InkSample(100f, 100f))
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(200f, 100f)), false)
        controller.callbacks.onEndRawDrawing(false)
        fake.advanceBy(OnyxPenController.ERASER_FLUSH_DELAY_MS + 10L)
        assertTrue("Transformed stroke should flush promptly: ${fake.ops}", fake.ops.contains("invalidatePanel"))
    }
}

private class FakeQuickFlushOps : PenSessionOps {
    val ops = mutableListOf<String>()
    private var now = 0L
    private var rawCreated = false
    private var rawInputEnabled = false
    private val tasks = linkedMapOf<Any, Pair<Long, () -> Unit>>()

    fun advanceBy(ms: Long) {
        now += ms
        while (true) {
            val due = tasks.entries.filter { it.value.first <= now }.minByOrNull { it.value.first } ?: break
            tasks.remove(due.key)
            due.value.second()
        }
    }

    override fun uptimeMillis() = now
    override fun isSurfaceReady() = true
    override fun surfaceSize() = 1000 to 1333
    override fun surfaceScreenOrigin() = 0 to 0
    override fun isRawDrawingCreated() = rawCreated
    override fun isRawDrawingInputEnabled() = rawInputEnabled
    override fun openRawDrawing() { rawCreated = true; ops += "openRawDrawing" }
    override fun closeRawDrawing() { rawCreated = false; rawInputEnabled = false; ops += "closeRawDrawing" }
    override fun setLimitRect(limit: BooxRect, excludes: List<BooxRect>) { ops += "setLimitRect" }
    override fun setRawDrawingEnabled(enabled: Boolean) { rawInputEnabled = enabled; ops += "setRawDrawingEnabled($enabled)" }
    override fun setRawDrawingRenderEnabled(enabled: Boolean) { ops += "setRawDrawingRenderEnabled($enabled)" }
    override fun enableFingerTouch(enabled: Boolean) { ops += "enableFingerTouch($enabled)" }
    override fun setPenUpRefreshEnabled(enabled: Boolean) { ops += "setPenUpRefreshEnabled($enabled)" }
    override fun enableSideBtnErase(enabled: Boolean) { ops += "enableSideBtnErase($enabled)" }
    override fun setStrokeStyle(style: Int) { ops += "setStrokeStyle($style)" }
    override fun setStrokeWidth(widthPx: Float) { ops += "setStrokeWidth($widthPx)" }
    override fun setStrokeColor(colorArgb: Int) { ops += "setStrokeColor($colorArgb)" }
    override fun enableUiPost() { ops += "enableUiPost" }
    override fun disableUiPost() { ops += "disableUiPost" }
    override fun invalidatePanel() { ops += "invalidatePanel" }
    override fun refreshPanel() { ops += "refreshPanel" }
    override fun applyPalmLock(canvasScreenBounds: BooxRect, excludes: List<BooxRect>) = true
    override fun releasePalmLock() {}
    override fun postDelayed(token: Any, delayMs: Long, block: () -> Unit) { tasks[token] = (now + delayMs) to block }
    override fun cancelPosted(token: Any) { tasks.remove(token) }
    override fun logInfo(message: String) {}
}
