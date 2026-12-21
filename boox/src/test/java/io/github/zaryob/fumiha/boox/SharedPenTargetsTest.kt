package io.github.zaryob.fumiha.boox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.InkProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The book's page and the notebook's sheet in view together, written on through one raw input.
 * A stroke belongs to the surface its first point fell on, is clipped to it, and is saved there
 * and nowhere else. Each test fails if the rule it names is taken away.
 */
class SharedPenTargetsTest {
    private val surface = BooxRect(0, 0, 1404, 1872)
    private val bookPage = target(
        book = 7, page = 3, bounds = BooxRect(60, 80, 700, 980),
        projection = InkProjection(60f, 80f, 640f, 900f),
    )
    private val notebookPage = target(
        book = -1, page = 5, bounds = BooxRect(760, 100, 1320, 980),
        projection = InkProjection(760f, 100f, 560f, 880f),
    )
    private val bookBar = BooxRect(100, 100, 300, 160)
    private val notebookBar = BooxRect(800, 200, 1000, 260)

    @Test
    fun theEngineIsGivenEverySurfaceAndTheBarsOfBothAreLeftFree() {
        val outside = BooxRect(0, 0, 40, 40)
        val (limits, excludes) = computeStylusLimitsAndExcludes(
            surface, listOf(bookBar, notebookBar, outside), listOf(bookPage.bounds, notebookPage.bounds),
        )
        assertEquals(listOf(bookPage.bounds, notebookPage.bounds), limits)
        assertEquals(listOf(bookBar, notebookBar), excludes)

        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage), listOf(bookBar, notebookBar))
        assertEquals(
            "setLimitRects([${bookPage.bounds}, ${notebookPage.bounds}], [$bookBar, $notebookBar])",
            rig.fake.ops.first { it.startsWith("setLimitRects") },
        )
        // The two areas are one call to the SDK, not two: the engine has one raw input.
        assertEquals(1, rig.fake.ops.count { it.startsWith("setLimitRects") })
    }

    @Test
    fun oneSurfaceStillTakesEveryStrokeExactlyAsItDidAlone() {
        // With one target the engine is given the single rectangle it always was, not a list.
        val rig = Rig()
        rig.configure(listOf(bookPage))
        assertEquals(
            "setLimitRect(${bookPage.bounds}, [])",
            rig.fake.ops.first { it.startsWith("setLimitRect") },
        )
        assertTrue(rig.fake.ops.none { it.startsWith("setLimitRects") })
        // The notebook alone asks for no touch lock of its own, exactly as before.
        val notebookAlone = Rig()
        notebookAlone.configure(listOf(notebookPage))
        assertTrue(notebookAlone.fake.ops.none { it.startsWith("applyPalmLock") })
        // A point outside that one page still belongs to it, as before the second surface existed.
        assertEquals(bookPage, targetForFirstPoint(listOf(bookPage), 1200f, 1500f))
    }

    @Test
    fun aStrokeBelongsToTheSurfaceItsFirstPointFallsOn() {
        val pages = listOf(bookPage, notebookPage)
        assertEquals(bookPage, targetForFirstPoint(pages, 200f, 300f))
        assertEquals(notebookPage, targetForFirstPoint(pages, 900f, 400f))
        // The gap between the two belongs to neither.
        assertNull(targetForFirstPoint(pages, 730f, 400f))

        val rig = Rig()
        rig.configure(pages)
        deliver(rig, bookPage, listOf(200f to 300f, 300f to 400f))
        assertEquals(bookPage, rig.delivered.single().first)
        deliver(rig, notebookPage, listOf(900f to 400f, 1000f to 500f))
        assertEquals(notebookPage, rig.delivered.last().first)
    }

    @Test
    fun aStrokeIsClippedToItsSurfaceAndNeverReachesIntoTheOther() {
        val pages = listOf(bookPage, notebookPage)
        val raw = listOf(200f to 300f, 600f to 900f, 900f to 500f, 800f to 700f)
        val page = targetForFirstPoint(pages, raw[0].first, raw[0].second)!!
        val clipped = raw.filter { page.takesRawPoint(it.first, it.second, clip = true) }
        // The first two lie on the page; the last two are on the notebook beside it.
        assertEquals(listOf(200f to 300f, 600f to 900f), clipped)
        // Alone, the same page takes every point, as it always did.
        assertTrue(page.takesRawPoint(900f, 500f, clip = false))

        val rig = Rig()
        rig.configure(pages)
        rig.controller.beginStrokeFor(page, InkSample(200f, 300f), allowLivePreview = true)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            clipped.map { (x, y) -> projectOnyxSample(x, y, null, page.projection) }, isErasing = false,
        )
        rig.controller.callbacks.onEndRawDrawing(false)
        val saved = rig.delivered.single()
        assertEquals(page, saved.first)
        assertEquals(2, saved.second.size)
        assertTrue(saved.second.all { it.x in 0f..io.github.zaryob.fumiha.state.READER_INK_WIDTH.toFloat() })
    }

    @Test
    fun theEngineHoldsOneWidthAndEachSavedStrokeKeepsItsOwnScale() {
        // The sheet and the page are of different sizes, so the one pen is a different number of
        // pixels on each. The engine holds one brush, the first surface's, as the engine can only
        // be given another by turning raw drawing off under the pen; the stroke is still saved
        // through the surface it began on, at that surface's own width.
        val sheet = notebookPage.copy(widthPx = 4.5f)
        val page = bookPage.copy(widthPx = 7.2f)
        val rig = Rig()
        rig.configure(listOf(sheet, page))
        assertEquals("setStrokeWidth(4.5)", rig.fake.ops.first { it.startsWith("setStrokeWidth") })
        assertTrue("${rig.fake.ops}", rig.fake.ops.none { it == "setStrokeWidth(7.2)" })

        rig.fake.ops.clear()
        deliver(rig, page, listOf(200f to 300f, 300f to 400f))
        // Not a stroke's business to restyle the engine: the brush stays the one it was given.
        assertTrue("${rig.fake.ops}", rig.fake.ops.none { it == "setStrokeWidth(7.2)" })
        assertEquals(page, rig.delivered.single().first)
        assertEquals(7.2f, rig.delivered.single().first.widthPx)
    }

    @Test
    fun theEraserAndTheSideButtonEraseOnTheSurfaceTheyBeginOn() {
        val eraser = notebookPage.copy(
            tool = "eraser", shape = "stroke", color = "#000000",
            colorArgb = 0xFF000000.toInt(), widthPx = 58f,
        )
        val rig = Rig()
        rig.configure(listOf(bookPage, eraser))
        // The pen's side button comes through the erasing callbacks, not the drawing ones.
        rig.controller.beginStrokeFor(eraser, InkSample(900f, 400f), allowLivePreview = false)
        rig.controller.callbacks.onRawErasingTouchPointListReceived(
            listOf(InkSample(900f, 400f), InkSample(950f, 450f)),
        )
        val erased = rig.delivered.single()
        assertEquals(eraser, erased.first)
        assertTrue(erased.third)

        // A pen whose tool is the eraser erases even through a drawing list.
        rig.controller.beginStrokeFor(eraser, InkSample(900f, 400f), allowLivePreview = true)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(900f, 400f), InkSample(950f, 450f)), isErasing = false,
        )
        assertTrue(rig.delivered.last().third)
        assertEquals(eraser, rig.delivered.last().first)
    }

    @Test
    fun turningTheBookPageRefreshesAndTheOldPagesStrokeIsNotSaved() {
        val rig = Rig(onPenDown = {})
        rig.configure(listOf(bookPage, notebookPage))
        rig.controller.beginStrokeFor(bookPage, InkSample(200f, 300f), allowLivePreview = true)
        rig.fake.ops.clear()
        rig.fake.strokeLog.clear()

        // The page turns while the pen is down: the change is held until the pen lifts.
        rig.controller.configure(listOf(bookPage.copy(page = 4), notebookPage), emptyList(), "pen", 0)
        assertTrue(rig.fake.ops.isEmpty())

        // The stroke then arrives, but the page it began on is gone: it is not written on the new one.
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(200f, 300f), InkSample(300f, 400f)), isErasing = false,
        )
        assertTrue(rig.delivered.isEmpty())
        assertTrue(rig.fake.strokeLog.single(), rig.fake.strokeLog.single().contains("saved=false (target gone)"))

        // Lifting lets the held change through: a refresh over the old ink, then both areas again.
        rig.controller.callbacks.onEndRawDrawing(false)
        rig.fake.advanceBy(OnyxPenController.INK_REPAINT_DELAY_MS + 1L)
        assertTrue(rig.fake.ops.contains("refreshPanel"))
        rig.fake.advanceBy(OnyxPenController.INK_REPAINT_SETTLE_MS + 1L)
        assertTrue(rig.fake.ops.any { it.startsWith("setLimitRects") })
        assertEquals("setRawDrawingEnabled(true)", rig.fake.ops.last { it.startsWith("setRawDrawingEnabled") })
    }

    @Test
    fun scrollingAndMovingTheDividerMoveBothAreasWithThem() {
        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage))
        val scrolled = bookPage.copy(
            bounds = BooxRect(60, 120, 700, 1020), projection = InkProjection(60f, 120f, 640f, 900f),
        )
        val moved = notebookPage.copy(
            bounds = BooxRect(740, 100, 1300, 980), projection = InkProjection(740f, 100f, 560f, 880f),
        )
        rig.fake.ops.clear()
        rig.controller.configure(listOf(scrolled, moved), emptyList(), "pen", 0)
        rig.fake.advanceBy(OnyxPenController.UI_SETTLE_MS + 1L)
        assertEquals(
            "setLimitRects([${scrolled.bounds}, ${moved.bounds}], [])",
            rig.fake.ops.last { it.startsWith("setLimitRects") },
        )
    }

    @Test
    fun rotationClipsBothAreasToTheSurfaceAndLeavesNoStaleOne() {
        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage))
        rig.fake.ops.clear()
        rig.fake.surface = 900 to 1404
        rig.controller.sync()
        rig.fake.advanceBy(OnyxPenController.UI_SETTLE_MS + 1L)
        val book = BooxRect(60, 80, 700, 980)
        val notebook = BooxRect(760, 100, 900, 980)
        assertEquals("setLimitRects([$book, $notebook], [])", rig.fake.ops.last { it.startsWith("setLimitRects") })
    }

    @Test
    fun aMenuOrTheKeyboardOpeningLeavesTheBarsFreeOnBothSurfaces() {
        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage))
        rig.fake.ops.clear()
        rig.controller.configure(listOf(bookPage, notebookPage), listOf(bookBar, notebookBar), "menu", 0)
        assertTrue("${rig.fake.ops}", rig.fake.ops.contains("setRawDrawingEnabled(false)"))
        assertTrue("${rig.fake.ops}", rig.fake.ops.contains("enableUiPost"))
        rig.fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS + 1L)
        assertEquals(
            "setLimitRects([${bookPage.bounds}, ${notebookPage.bounds}], [$bookBar, $notebookBar])",
            rig.fake.ops.last { it.startsWith("setLimitRects") },
        )
    }

    @Test
    fun theNotebookInSelectOrTextModeLeavesOneSurfaceThatStillWrites() {
        val rig = Rig()
        rig.configure(listOf(notebookPage, bookPage))
        rig.fake.ops.clear()
        rig.configure(listOf(bookPage))
        // One surface in view is given as one rectangle, the call the book makes alone.
        assertTrue("${rig.fake.ops}", rig.fake.ops.any { it.startsWith("setLimitRect") })
        assertTrue("${rig.fake.ops}", rig.fake.ops.none { it.startsWith("setLimitRects") })
        // The area the notebook used to have is refreshed away, so no stale ink is left there.
        assertTrue("${rig.fake.ops}", rig.fake.ops.contains("refreshPanel"))
        // And the only surface left takes the stroke even where a second one used to be.
        deliver(rig, bookPage, listOf(1000f to 500f, 1050f to 550f))
        assertEquals(bookPage, rig.delivered.last().first)
    }

    @Test
    fun turningTheNotebookPageRefreshesAndDropsTheOldSheetsStroke() {
        val rig = Rig(onPenDown = {})
        rig.configure(listOf(notebookPage, bookPage))
        rig.controller.beginStrokeFor(notebookPage, InkSample(900f, 400f), allowLivePreview = true)
        rig.fake.ops.clear()
        rig.fake.strokeLog.clear()
        rig.controller.configure(listOf(notebookPage.copy(page = 6), bookPage), emptyList(), "pen", 0)
        assertTrue(rig.fake.ops.isEmpty())
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(900f, 400f), InkSample(950f, 450f)), isErasing = false,
        )
        assertTrue(rig.delivered.isEmpty())
        assertTrue(rig.fake.strokeLog.single(), rig.fake.strokeLog.single().contains("target gone"))
        rig.controller.callbacks.onEndRawDrawing(false)
        rig.fake.advanceBy(OnyxPenController.INK_REPAINT_DELAY_MS + 1L)
        assertTrue(rig.fake.ops.contains("refreshPanel"))
        rig.fake.advanceBy(OnyxPenController.INK_REPAINT_SETTLE_MS + 1L)
        assertEquals("setRawDrawingEnabled(true)", rig.fake.ops.last { it.startsWith("setRawDrawingEnabled") })
    }

    @Test
    fun closingTheNotebookClosesTheInputAndLeavesNoAreaBehind() {
        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage))
        rig.fake.ops.clear()
        rig.configure(emptyList())
        assertTrue("${rig.fake.ops}", rig.fake.ops.contains("setRawDrawingEnabled(false)"))
        assertTrue("${rig.fake.ops}", rig.fake.ops.contains("closeRawDrawing"))
        assertTrue("${rig.fake.ops}", rig.fake.ops.none { it.startsWith("setLimitRect") })
        // A stroke that arrives now is no one's and is not saved.
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(200f, 300f)), isErasing = false,
        )
        assertTrue(rig.delivered.isEmpty())
    }

    @Test
    fun goingToTheBackgroundAndBackRestoresBothAreas() {
        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage))
        rig.fake.ops.clear()
        rig.controller.setForeground(false)
        assertTrue(rig.fake.ops.contains("setRawDrawingEnabled(false)"))
        rig.fake.ops.clear()
        rig.controller.setForeground(true)
        assertEquals(
            "setLimitRects([${bookPage.bounds}, ${notebookPage.bounds}], [])",
            rig.fake.ops.last { it.startsWith("setLimitRects") },
        )
        assertEquals("setRawDrawingEnabled(true)", rig.fake.ops.last { it.startsWith("setRawDrawingEnabled") })
    }

    @Test
    fun threePanelsKeepEachSurfaceInItsOwnArea() {
        // A window folding in three: the book's page, the notebook's sheet and the index beside them.
        val leftBook = target(book = 7, page = 3, bounds = BooxRect(0, 0, 500, 1300), projection = InkProjection(0f, 0f, 500f, 1300f))
        val middleNotebook = target(book = -1, page = 5, bounds = BooxRect(510, 0, 990, 1300), projection = InkProjection(510f, 0f, 480f, 1300f))
        assertEquals(leftBook, targetForFirstPoint(listOf(leftBook, middleNotebook), 200f, 400f))
        assertEquals(middleNotebook, targetForFirstPoint(listOf(leftBook, middleNotebook), 700f, 400f))
        assertNull(targetForFirstPoint(listOf(leftBook, middleNotebook), 1000f, 400f))
        val (limits, excludes) = computeStylusLimitsAndExcludes(
            surface, listOf(BooxRect(0, 1400, 1404, 1450)), listOf(leftBook.bounds, middleNotebook.bounds),
        )
        assertEquals(listOf(leftBook.bounds, middleNotebook.bounds), limits)
        assertEquals(emptyList<BooxRect>(), excludes)
    }

    @Test
    fun everyStrokeIsLoggedWithItsSurfaceFirstPointAndWhetherItWasSaved() {
        val rig = Rig()
        rig.configure(listOf(bookPage, notebookPage))
        rig.fake.strokeLog.clear()
        rig.controller.beginStrokeFor(bookPage, InkSample(200f, 300f), allowLivePreview = true, rawPoint = 210f to 310f)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(200f, 300f), InkSample(300f, 400f)), isErasing = false,
        )
        assertEquals(
            "stroke target=book=7 page=3 first=(210,310) points=2 saved=true",
            rig.fake.strokeLog.single(),
        )

        rig.fake.strokeLog.clear()
        rig.controller.beginStrokeFor(null, null, allowLivePreview = true, rawPoint = 730f to 400f)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(emptyList(), isErasing = false)
        assertEquals(
            "stroke target=none first=(730,400) points=0 saved=false (no target)",
            rig.fake.strokeLog.single(),
        )
    }

    @Test
    fun aFingerOnTheBookStillTurnsItsPagesAndUndoCrossesBoth() {
        // The shared pen is the stylus's alone, so the book keeps its finger taps and zone turns.
        assertTrue(io.github.zaryob.fumiha.reader.pageZonesActive(zoneEnabled = true, bookPen = false, fingerPage = false))
        val link = io.github.zaryob.fumiha.reader.NotebookPenLink()
        link.wrote("notebook")
        link.wrote("book")
        assertEquals("book", link.undoSurface(book = true, notebook = true))
        link.undid("book")
        assertEquals("notebook", link.undoSurface(book = true, notebook = true))
    }

    private fun deliver(rig: Rig, page: OnyxPenTarget, raw: List<Pair<Float, Float>>) {
        rig.controller.beginStrokeFor(page, projectOnyxSample(raw[0].first, raw[0].second, null, page.projection), true)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            raw.map { (x, y) -> projectOnyxSample(x, y, null, page.projection) }, isErasing = false,
        )
        rig.controller.callbacks.onEndRawDrawing(false)
        rig.fake.advanceBy(OnyxPenController.PEN_FLUSH_IDLE_MS + OnyxPenController.PANEL_FLUSH_REARM_MS + 2L)
    }

    private fun target(
        book: Int,
        page: Int,
        bounds: BooxRect,
        projection: InkProjection,
        tool: String = "pen",
        shape: String = "line",
        widthPx: Float = 7f,
    ) = OnyxPenTarget(
        book = book, page = page, projection = projection, bounds = bounds, tool = tool, shape = shape,
        color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = widthPx, palmLock = false,
    )

    private class Rig(onPenDown: (() -> Unit)? = null) {
        val fake = RecordingPenOps()
        val delivered = mutableListOf<Triple<OnyxPenTarget, List<InkSample>, Boolean>>()
        val controller = OnyxPenController(
            ops = fake,
            onStroke = { target, points, erasing -> delivered += Triple(target, points, erasing) },
            onAvailabilityChanged = {},
            onLivePreview = {},
            onPenDown = onPenDown,
        )

        init {
            controller.attach()
            controller.setForeground(true)
        }

        fun configure(pages: List<OnyxPenTarget>, overlays: List<BooxRect> = emptyList(), ui: Any? = "pen") {
            fake.ops.clear()
            controller.configure(pages, overlays, ui, 0)
            fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS + 1L)
        }
    }
}
