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
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.applyEraseInkAtPayload
import io.github.zaryob.fumiha.state.inkFields
import io.github.zaryob.fumiha.state.parseInkFieldsList
import io.github.zaryob.fumiha.reader.NativeInkPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkPenFixesTest {
    @Test
    fun onyxPenToolMapsAllReaderToolsAndDisablesRawPreviewWhereNeeded() {
        assertEquals(OnyxPenTool.FOUNTAIN, OnyxPenTool.fromToolId("pen"))
        assertEquals(OnyxPenTool.BALLPOINT, OnyxPenTool.fromToolId("ballpoint"))
        assertEquals(OnyxPenTool.UNDERLINE, OnyxPenTool.fromToolId("underline"))
        assertEquals(OnyxPenTool.STRIKE, OnyxPenTool.fromToolId("strike"))
        assertEquals(OnyxPenTool.SHAPES, OnyxPenTool.fromToolId("shapes"))
        assertEquals(OnyxPenTool.ERASER, OnyxPenTool.fromToolId("eraser"))
        assertEquals(OnyxPenTool.LASSO, OnyxPenTool.fromToolId("lasso"))

        assertEquals(com.onyx.android.sdk.pen.TouchHelper.STROKE_STYLE_FOUNTAIN, OnyxPenTool.BALLPOINT.toTouchHelperStyle())
        assertTrue(OnyxPenTool.fromToolId("pen").usesRawPreview)
        assertTrue(OnyxPenTool.fromToolId("ballpoint").usesRawPreview)
        assertTrue(OnyxPenTool.fromToolId("marker").usesRawPreview)
        assertTrue(OnyxPenTool.fromToolId("pencil").usesRawPreview)
        assertTrue(OnyxPenTool.fromToolId("brush").usesRawPreview)
        assertTrue(OnyxPenTool.fromToolId("charcoal").usesRawPreview)
        assertTrue(OnyxPenTool.LASSO.usesRawPreview)
        assertFalse(OnyxPenTool.UNDERLINE.usesRawPreview)
        assertFalse(OnyxPenTool.STRIKE.usesRawPreview)
        assertFalse(OnyxPenTool.SHAPES.usesRawPreview)
        // The firmware paints the eraser's track, as its own reader does.
        assertTrue(OnyxPenTool.ERASER.usesRawPreview)
        assertEquals(com.onyx.android.sdk.pen.TouchHelper.STROKE_STYLE_DASH, eraserTrackStyle("area"))
        assertEquals(ERASER_TRACK_STYLE, eraserTrackStyle("stroke"))
    }

    @Test
    fun markerStrokeWidthIsNotArtificiallyClampedBelowHighlightThickness() {
        // Marker level 7 -> 33.6dp; at density 2.4 this is ~80.6px, previously truncated at 36px.
        val widthPx = computeOnyxStrokeWidthPx(tool = "marker", widthDp = 33.6f, density = 2.4f)
        assertTrue("Expected marker widthPx >= 75f, got $widthPx", widthPx >= 75f)
    }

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
    fun onyxControllerSetsRenderAfterEnableRestoresUiPostAndAvoidsLockouts() {
        val fake = FakePenOps()
        val delivered = mutableListOf<Triple<OnyxPenTarget, List<InkSample>, Boolean>>()
        val availability = mutableListOf<Boolean>()
        val previews = mutableListOf<io.github.zaryob.fumiha.reader.NativeInkPreview?>()
        val controller = OnyxPenController(
            ops = fake,
            onStroke = { t, pts, erasing -> delivered += Triple(t, pts, erasing) },
            onAvailabilityChanged = { availability += it },
            onLivePreview = { previews += it },
        )
        val projection = InkProjection(0f, 0f, 1000f, 1333.333f)
        fun target(
            tool: String,
            color: Int = 0xFFE4C680.toInt(),
            widthPx: Float = 40f,
            bounds: BooxRect = BooxRect(0, 0, 1000, 1400),
            shape: String = "line",
        ) = OnyxPenTarget(
            book = 1,
            page = 2,
            projection = projection,
            bounds = bounds,
            tool = tool,
            shape = shape,
            color = "#E4C680",
            colorArgb = color,
            widthDp = 20f,
            widthPx = widthPx,
            palmLock = true,
        )

        controller.attach()
        controller.setForeground(true)

        // 1. A tool the app draws itself must disable raw render AFTER setRawDrawingEnabled(true) AND
        //    enable UI posting (enablePost=1), NEVER disableUiPost (enablePost=0) which freezes
        //    Compose updates on physical BOOX E Ink!
        fake.ops.clear()
        val eraserTarget = target("shapes", widthPx = 10f)
        controller.configure(eraserTarget, emptyList(), uiRevision = "erase", inkRevision = 0)
        val enableIdx = fake.ops.indexOf("setRawDrawingEnabled(true)")
        val renderOffIdx = fake.ops.indexOf("setRawDrawingRenderEnabled(false)")
        val uiPostIdx = fake.ops.indexOf("enableUiPost")
        assertTrue("Expected setRawDrawingEnabled(true) -> setRawDrawingRenderEnabled(false) -> enableUiPost: ${fake.ops}",
            enableIdx >= 0 && renderOffIdx > enableIdx && uiPostIdx > renderOffIdx)
        assertFalse("Non-raw tool must never lock E Ink UI posting: ${fake.ops}", fake.ops.contains("disableUiPost"))

        // 1b. Re-configuring with identical state must be a fast no-op (no duplicate setRawDrawingEnabled(true) reset).
        fake.ops.clear()
        controller.configure(eraserTarget, emptyList(), uiRevision = "erase", inkRevision = 0)
        assertTrue("Identical reconfigure should do nothing, got: ${fake.ops}", fake.ops.isEmpty())

        // 1c. The eraser's track is painted by the firmware; the ink goes when the pen lifts, and the
        //     screen is handed back a moment later so the track disappears with it.
        controller.configure(target("eraser", widthPx = 58f, shape = "stroke"), emptyList(), uiRevision = "eraser", inkRevision = 0)
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)
        assertTrue("${fake.ops}", fake.ops.contains("setStrokeStyle($ERASER_TRACK_STYLE)"))
        assertTrue("${fake.ops}", fake.ops.contains("setRawDrawingRenderEnabled(true)"))
        controller.callbacks.onBeginRawDrawing(false, InkSample(100f, 100f))
        controller.callbacks.onRawDrawingTouchPointMove(InkSample(180f, 100f))
        assertTrue("Nothing is erased while the pen is down", delivered.isEmpty())
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(180f, 100f)), isErasing = false)
        controller.callbacks.onEndRawDrawing(false)
        assertTrue("The swept path is erased on lift", delivered.single().third)
        fake.ops.clear()
        fake.advanceBy(OnyxPenController.ERASER_FLUSH_DELAY_MS + 10L)
        assertTrue("The track is cleared: ${fake.ops}", fake.ops.contains("invalidatePanel"))
        fake.advanceBy(OnyxPenController.PANEL_FLUSH_REARM_MS + 10L)
        delivered.clear()
        previews.clear()

        // 2. A tool switch changes the pen UI. With the firmware painting the ink, raw drawing is
        //    paused so the toolbar reaches the screen, then started again with the new brush. The
        //    firmware only picks a brush up when raw drawing is switched on.
        fake.ops.clear()
        controller.configure(target("marker"), emptyList(), uiRevision = "marker1", inkRevision = 0)
        assertFalse("Raw drawing must pause while the pen UI repaints", availability.last())
        val paused = fake.ops.indexOf("setRawDrawingEnabled(false)")
        assertTrue("The pause must hand the screen back to the app: ${fake.ops}",
            paused >= 0 && fake.ops.indexOf("enableUiPost") > paused)
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)
        assertTrue("The pen must be usable again after the pause", availability.last())
        val style = fake.ops.indexOfFirst { it.startsWith("setStrokeStyle") }
        val on = fake.ops.indexOf("setRawDrawingEnabled(true)")
        assertTrue("The new style must be set before raw drawing starts again: ${fake.ops}", style in (paused + 1) until on)
        assertTrue(fake.ops.contains("setRawDrawingRenderEnabled(true)"))
        assertFalse("Tool switch must not close the raw drawing session: ${fake.ops}", fake.ops.contains("closeRawDrawing"))

        fake.ops.clear()
        controller.configure(target("marker", color = 0xFF2E5E8E.toInt()), emptyList(), uiRevision = "marker2", inkRevision = 0)
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)
        assertFalse("Changing color/style must not call closeRawDrawing(): ${fake.ops}", fake.ops.contains("closeRawDrawing"))
        assertTrue(fake.ops.contains("setStrokeColor(${0xFF2E5E8E.toInt()})"))

        // 3. Expanding region bounds (e.g. closing a sheet) DOES settle, restores UI post while paused,
        //    and still never drops a stroke started before pause.
        controller.configure(target("marker", bounds = BooxRect(0, 100, 1000, 1000)), emptyList(), uiRevision = "shrunk", inkRevision = 0)
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)
        fake.ops.clear()
        controller.callbacks.onBeginRawDrawing(false, null)
        controller.configure(target("marker", bounds = BooxRect(0, 0, 1000, 1400)), emptyList(), uiRevision = "expanded", inkRevision = 0)
        assertFalse(availability.last())
        assertTrue("Pausing raw input must restore UI post so E Ink doesn't freeze: ${fake.ops}", fake.ops.contains("enableUiPost"))
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(300f, 100f)), isErasing = false)
        controller.callbacks.onEndRawDrawing(false)
        assertEquals(1, delivered.size)
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(300f, 100f)), isErasing = false)
        assertEquals(1, delivered.size)
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)
        assertTrue(availability.last())

        // 4. After raw-preview stroke completes and user pauses briefly, flush switches render OFF + enables UI post
        //    BEFORE invalidatePanel, then re-arms raw preview after PANEL_FLUSH_REARM_MS.
        fake.ops.clear()
        controller.callbacks.onBeginRawDrawing(false, null)
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(120f, 200f), InkSample(340f, 200f)), isErasing = false)
        controller.callbacks.onEndRawDrawing(false)
        fake.advanceBy(OnyxPenController.MARKER_FLUSH_IDLE_MS + 10L)
        val offIdx = fake.ops.indexOf("setRawDrawingRenderEnabled(false)")
        val uiOnIdx = fake.ops.indexOf("enableUiPost")
        val invIdx = fake.ops.indexOf("invalidatePanel")
        assertTrue("Expected renderOff -> enableUiPost -> invalidatePanel: ${fake.ops}",
            offIdx >= 0 && uiOnIdx > offIdx && invIdx > uiOnIdx)
        assertFalse("Post-stroke flush must not pause raw input reader: ${fake.ops}",
            fake.ops.contains("setRawDrawingEnabled(false)"))
        fake.advanceBy(OnyxPenController.PANEL_FLUSH_REARM_MS + 10L)
        assertTrue("Expected raw preview re-armed after flush: ${fake.ops}",
            fake.ops.contains("setRawDrawingRenderEnabled(true)"))

        // 5. Non-raw tools (shapes/underline/strike/lasso) emit live preview during move and clear on end.
        previews.clear()
        controller.configure(target("shapes", shape = "rect"), emptyList(), uiRevision = "shapes1", inkRevision = 0)
        controller.callbacks.onBeginRawDrawing(false, InkSample(100f, 100f))
        controller.callbacks.onRawDrawingTouchPointMove(InkSample(250f, 250f))
        // The preview is drawn once per frame, not on every pen report.
        fake.advanceBy(OnyxPenController.PREVIEW_SHAPE_FRAME_MS + 1L)
        val activePreview = previews.lastOrNull()
        assertTrue("Expected live shape preview while dragging, got $previews", activePreview != null && activePreview.points.size >= 2)
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(250f, 250f)), isErasing = false)
        controller.callbacks.onEndRawDrawing(false)
        assertEquals(null, previews.last())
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

    @Test
    fun softwarePreviewSwitchesFromYellowMarkerToSelectedPenAndRetainsPressure() {
        val fake = FakePenOps()
        val previews = mutableListOf<NativeInkPreview?>()
        val delivered = mutableListOf<OnyxPenTarget>()
        val controller = OnyxPenController(
            ops = fake,
            onStroke = { target, _, _ -> delivered += target },
            onAvailabilityChanged = {},
            onLivePreview = { previews += it },
            useHardwareInkPreview = false,
        )
        val marker = OnyxPenTarget(
            book = 1, page = 1, projection = InkProjection(0f, 0f, 1000f, 1333f),
            bounds = BooxRect(0, 0, 1000, 1333), tool = "marker", shape = "",
            color = "#D4A017", colorArgb = 0xFFD4A017.toInt(), widthDp = 14.4f, widthPx = 31f,
            palmLock = false,
        )
        val pen = marker.copy(
            tool = "pen", color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 6.5f,
        )
        val start = InkSample(110f, 100f, .2f)
        val middle = InkSample(120f, 150f, .8f)
        val end = InkSample(140f, 110f, .5f)

        controller.attach()
        controller.setForeground(true)
        for (target in listOf(marker, pen)) {
            controller.configure(target, emptyList())
            controller.callbacks.onBeginRawDrawing(false, start)
            assertEquals(target.color, previews.last()?.color)
            controller.callbacks.onRawDrawingTouchPointMove(middle)
            controller.callbacks.onRawDrawingTouchPointMove(end)
            fake.advanceBy(16)
            assertEquals(
                NativeInkPreview(target.tool, target.shape, target.widthDp, target.color, listOf(start, middle, end)),
                previews.last(),
            )
            controller.callbacks.onRawDrawingTouchPointMove(InkSample(170f, 170f, .6f))
            controller.callbacks.onRawDrawingTouchPointListReceived(listOf(start, middle, end), isErasing = false)
            controller.callbacks.onEndRawDrawing(false)
            fake.advanceBy(500)
            assertEquals(null, previews.last())
        }
        assertEquals(listOf(marker, pen), delivered)
        assertTrue(fake.ops.contains("setRawDrawingEnabled(true)"))
        assertFalse(fake.ops.contains("setRawDrawingRenderEnabled(true)"))
        assertFalse(fake.ops.any { it.startsWith("setStroke") })
    }

    @Test
    fun movingToAnotherPageRefreshesThePanelOverInkLeftByTheEngine() {
        val fake = FakePenOps()
        val controller = OnyxPenController(ops = fake, onStroke = { _, _, _ -> }, onAvailabilityChanged = {}, onLivePreview = {})
        fun target(page: Int) = OnyxPenTarget(
            book = 1, page = page, projection = InkProjection(0f, 0f, 1000f, 1333.333f),
            bounds = BooxRect(0, 0, 1000, 1400), tool = "pen", shape = "line", color = "#1E1D1B",
            colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 6f, palmLock = false,
        )
        controller.attach()
        controller.setForeground(true)
        controller.configure(target(2), emptyList(), uiRevision = "pen", inkRevision = 0)
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS + 10L)

        // The same page configured again changes nothing.
        fake.ops.clear()
        controller.configure(target(2), emptyList(), uiRevision = "pen", inkRevision = 0)
        assertTrue("${fake.ops}", fake.ops.isEmpty())

        // Turning the page lets the app's drawing through and refreshes the whole panel.
        controller.configure(target(3), emptyList(), uiRevision = "pen", inkRevision = 0)
        assertTrue("${fake.ops}", fake.ops.contains("setRawDrawingEnabled(false)") && fake.ops.contains("enableUiPost"))
        fake.advanceBy(OnyxPenController.INK_REPAINT_SETTLE_MS + 10L)
        assertTrue("${fake.ops}", fake.ops.contains("refreshPanel"))
        assertTrue("The pen writes again on the new page: ${fake.ops}", fake.ops.last { it.startsWith("setRawDrawingEnabled") } == "setRawDrawingEnabled(true)")
    }

    private class FakePenOps : PenSessionOps {
        val ops = mutableListOf<String>()
        private data class Scheduled(val token: Any, val runAt: Long, val block: () -> Unit)
        private val scheduled = mutableListOf<Scheduled>()
        private var now = 1000L
        private var created = false
        private var input = false

        fun advanceBy(ms: Long) {
            val targetTime = now + ms
            while (true) {
                val next = scheduled.filter { it.runAt <= targetTime }.minByOrNull { it.runAt } ?: break
                scheduled.remove(next)
                now = next.runAt
                next.block()
            }
            now = targetTime
        }

        override fun uptimeMillis(): Long = now
        override fun isSurfaceReady(): Boolean = true
        override fun surfaceSize(): Pair<Int, Int> = 1404 to 1872
        override fun surfaceScreenOrigin(): Pair<Int, Int> = 0 to 0
        override fun isRawDrawingCreated(): Boolean = created
        override fun isRawDrawingInputEnabled(): Boolean = input
        override fun openRawDrawing() {
            created = true
            ops += "openRawDrawing"
        }
        override fun closeRawDrawing() {
            created = false
            input = false
            ops += "closeRawDrawing"
        }
        override fun setLimitRect(limit: BooxRect, excludes: List<BooxRect>) { ops += "setLimitRect" }
        override fun setRawDrawingEnabled(enabled: Boolean) {
            input = enabled
            ops += "setRawDrawingEnabled($enabled)"
        }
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
        override fun applyPalmLock(canvasScreenBounds: BooxRect, excludes: List<BooxRect>): Boolean = true
        override fun releasePalmLock() { ops += "releasePalmLock" }
        override fun postDelayed(token: Any, delayMs: Long, block: () -> Unit) {
            cancelPosted(token)
            scheduled += Scheduled(token, now + delayMs.coerceAtLeast(0L), block)
        }
        override fun cancelPosted(token: Any) { scheduled.removeAll { it.token == token } }
        override fun logInfo(message: String) = Unit
    }
}
