package io.github.zaryob.fumiha.boox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.InkProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the one pen may write on in each side-by-side case: the book alone, two pages of the same
 * book, two different books, the book and its notebook, and the book and its translation. Each
 * writable page is a target of the one raw input, the pane it lies in is never kept from the pen,
 * and every stroke is saved through the page its first point fell on. Each test fails if the rule
 * it names is taken away.
 */
class SidePagePenTargetsTest {
    private val surface = BooxRect(0, 0, 1404, 1872)
    private val bookArea = BooxRect(0, 0, 700, 1800)
    private val sidePane = BooxRect(704, 0, 1404, 1872)
    private val sideArea = BooxRect(704, 0, 1404, 1800)
    private val penBar = BooxRect(1300, 600, 1380, 1400)
    private val statusLine = BooxRect(0, 1800, 700, 1872)

    private val registered = mapOf(
        BOOK_PAGE_AREA to bookArea,
        SIDE_PANE_AREA to sidePane,
        SIDE_PAGE_AREA to sideArea,
        "penBar" to penBar,
        "statusLine" to statusLine,
    )

    private val bookPage = target(book = 7, page = 3, bounds = BooxRect(40, 60, 660, 1700), projection = InkProjection(40f, 60f, 620f, 1640f))
    private val samePageBeside = target(
        book = 7, page = 9, bounds = BooxRect(744, 60, 1364, 1700), projection = InkProjection(744f, 60f, 620f, 1640f), side = true,
    )
    private val otherBookBeside = samePageBeside.copy(book = 12, page = 37)

    @Test
    fun aBookAloneKeepsEveryOverlayFromThePenExactlyAsBefore() {
        val alone = registered - SIDE_PANE_AREA - SIDE_PAGE_AREA
        // What the reader's own page always left out: everything registered but the page itself.
        assertEquals(alone.filterKeys { it != BOOK_PAGE_AREA }.values.toList(), penExcludedAreas(alone))
        val rig = Rig()
        rig.configure(listOf(bookPage), penExcludedAreas(alone))
        // One page is still given to the engine as the single rectangle it always was.
        assertTrue(rig.fake.ops.any { it.startsWith("setLimitRect(${bookPage.bounds}") })
        assertTrue(rig.fake.ops.none { it.startsWith("setLimitRects") })
    }

    @Test
    fun theRoundPenButtonIsKeptFromThePenBesideItsOpenBarWhateverIsOnScreen() {
        val button = BooxRect(1250, 1500, 1404, 1654)
        val alone = mapOf(BOOK_PAGE_AREA to bookArea, "penBar" to penBar, "penButton" to button)
        val split = registered + ("penButton" to button)
        val notebook = mapOf(BOOK_PAGE_AREA to bookArea, SIDE_PANE_AREA to sidePane, "notePenBar" to penBar, "penButton" to button)
        for (excluded in listOf(
            penExcludedAreas(alone),
            penExcludedAreas(split, sidePageWritable = true),
            penExcludedAreas(notebook, notebookWritable = true),
            notebookAloneExcludedAreas(notebook),
        )) {
            assertTrue("$excluded", button in excluded)
            assertTrue("$excluded", penBar in excluded)
        }
    }

    @Test
    fun aButtonDraggedElsewhereIsGivenToTheEngineWhileItIsOff() {
        val rig = Rig()
        val before = BooxRect(1250, 1500, 1404, 1654)
        val after = BooxRect(100, 300, 254, 454)
        rig.configure(listOf(bookPage), listOf(before))
        rig.configure(listOf(bookPage), listOf(after))
        val taken = rig.fake.ops.indexOfFirst { it.startsWith("setLimitRect(") && after.toString() in it }
        val off = rig.fake.ops.indexOfFirst { it == "setRawDrawingEnabled(false)" }
        val on = rig.fake.ops.indexOfLast { it == "setRawDrawingEnabled(true)" }
        assertTrue("${rig.fake.ops}", off in 0 until taken && taken < on)
    }

    @Test
    fun twoPagesOfTheSameBookAreBothWrittenOnAndEachKeepsItsOwnPageNumber() {
        val excluded = penExcludedAreas(registered, sidePageWritable = true)
        // The pane of the second page and the page's own area are where the pen writes, so neither
        // is kept from it; the bar and the status line still are.
        assertFalse(sidePane in excluded)
        assertFalse(sideArea in excluded)
        assertEquals(listOf(penBar, statusLine), excluded)

        val pages = listOf(bookPage, samePageBeside)
        val (limits, _) = computeStylusLimitsAndExcludes(surface, excluded, pages.map { it.bounds })
        assertEquals(listOf(bookPage.bounds, samePageBeside.bounds), limits)

        val rig = Rig()
        rig.configure(pages, excluded)
        deliver(rig, samePageBeside, listOf(800f to 300f, 900f to 400f))
        val saved = rig.delivered.single().first
        assertTrue(saved.side)
        assertEquals(7, saved.book)
        assertEquals(9, saved.page)
        deliver(rig, bookPage, listOf(100f to 300f, 200f to 400f))
        val onBook = rig.delivered.last().first
        assertFalse(onBook.side)
        assertEquals(3, onBook.page)
    }

    @Test
    fun theSamePageOnBothSidesIsStillTwoSurfacesToldApartByWhereThePenCameDown() {
        // Another page of the book can be turned to the very page being read: one key, two places.
        val twin = samePageBeside.copy(page = bookPage.page)
        val pages = listOf(bookPage, twin)
        assertEquals(bookPage, targetForFirstPoint(pages, 100f, 300f))
        assertEquals(twin, targetForFirstPoint(pages, 800f, 300f))
        assertTrue(targetForFirstPoint(pages, 800f, 300f)!!.side)
        // The divider between the two belongs to neither.
        assertNull(targetForFirstPoint(pages, 702f, 300f))
    }

    @Test
    fun twoDifferentBooksEachTakeTheirOwnInkUnderTheirOwnKey() {
        val pages = listOf(bookPage, otherBookBeside)
        val rig = Rig()
        rig.configure(pages, penExcludedAreas(registered, sidePageWritable = true))
        deliver(rig, otherBookBeside, listOf(800f to 300f, 900f to 400f))
        deliver(rig, bookPage, listOf(100f to 300f, 200f to 400f))
        assertEquals(listOf(12 to 37, 7 to 3), rig.delivered.map { it.first.book to it.first.page })
        assertEquals(listOf(true, false), rig.delivered.map { it.first.side })
        // A stroke begun on one book never reaches into the other.
        val raw = listOf(100f to 300f, 600f to 900f, 800f to 500f)
        val kept = raw.filter { bookPage.takesRawPoint(it.first, it.second, clip = true) }
        assertEquals(listOf(100f to 300f, 600f to 900f), kept)
    }

    @Test
    fun aFlowingBookBesideABookOfFixedPagesIsWrittenOnItsOwnSheet() {
        // A book laid out for the page is written over its whole view, on the sheet of its layout,
        // its position and its screen; the book of fixed pages beside it keeps its page number.
        val flowing = target(
            book = 12, page = 140000004, bounds = sideArea, side = true,
            projection = InkProjection(sideArea.left.toFloat(), sideArea.top.toFloat(), 700f, 1800f),
        )
        val pages = listOf(bookPage, flowing)
        val excluded = penExcludedAreas(registered, sidePageWritable = true)
        val (limits, _) = computeStylusLimitsAndExcludes(surface, excluded, pages.map { it.bounds })
        assertEquals(listOf(bookPage.bounds, sideArea), limits)
        val rig = Rig()
        rig.configure(pages, excluded)
        deliver(rig, flowing, listOf(720f to 20f, 1390f to 1790f))
        deliver(rig, bookPage, listOf(100f to 300f, 200f to 400f))
        assertEquals(listOf(12 to 140000004, 7 to 3), rig.delivered.map { it.first.book to it.first.page })
        // The corner of the view is the corner of the sheet: nothing of the page is out of the pen's reach.
        val corner = rig.delivered.first().second.first()
        assertEquals(16f / 700f * 1000f, corner.x, 0.5f)
    }

    @Test
    fun theSecondBookAloneTakesThePenWhenTheFirstCannotBeWrittenOn() {
        // A book of plain text takes no ink; the book beside it still does, and is the engine's one area.
        val onlySide = listOf(otherBookBeside)
        val excluded = penExcludedAreas(registered, sidePageWritable = true)
        val rig = Rig()
        rig.configure(onlySide, excluded)
        assertTrue(rig.fake.ops.any { it.startsWith("setLimitRect(${otherBookBeside.bounds}") })
        assertTrue(rig.fake.ops.none { it.startsWith("setLimitRects") })
        assertEquals(otherBookBeside, targetForFirstPoint(onlySide, 800f, 300f))
        deliver(rig, otherBookBeside, listOf(800f to 300f, 900f to 400f))
        assertEquals(12 to 37, rig.delivered.single().first.let { it.book to it.page })
    }

    @Test
    fun theSecondBooksStrokeIsMeasuredOnItsOwnPaper() {
        // The same touch lands at a different place on each page's paper, so each is projected by its own.
        val onSide = projectOnyxSample(1054f, 880f, null, otherBookBeside.projection)
        val onBook = projectOnyxSample(350f, 880f, null, bookPage.projection)
        assertEquals(onBook.x, onSide.x, 0.001f)
        assertEquals(onBook.y, onSide.y, 0.001f)
        assertEquals(500f, onSide.x, 0.001f)
    }

    @Test
    fun theNotebookBesideTheBookKeepsItsPaneOpenToThePenAsItDid() {
        val beside = registered - SIDE_PAGE_AREA
        // As the notebook's session has always asked: everything but the page and the notebook's pane.
        assertEquals(
            beside.filterKeys { it != BOOK_PAGE_AREA && it != SIDE_PANE_AREA }.values.toList(),
            penExcludedAreas(beside, notebookWritable = true),
        )
    }

    @Test
    fun theTranslationBesideTheBookIsNeverWrittenOn() {
        val beside = registered - SIDE_PAGE_AREA
        val excluded = penExcludedAreas(beside)
        // Its pane stays with the app, and the book's page is the engine's one area.
        assertTrue(sidePane in excluded)
        val rig = Rig()
        rig.configure(listOf(bookPage), excluded)
        assertTrue(rig.fake.ops.any { it.startsWith("setLimitRect(${bookPage.bounds}") })
        assertTrue(rig.fake.ops.none { it.startsWith("setLimitRects") })
    }

    @Test
    fun aPagesPaperIsGivenInTheScreensMeasuresWhereverThePageStands() {
        val paper = InkProjection(40f, 60f, 620f, 1640f)
        // At the screen's corner the page's own measures are the screen's: nothing moves.
        assertEquals(paper, paperOnScreen(paper, bookArea))
        assertEquals(BooxRect(40, 60, 660, 1700), paperBounds(paperOnScreen(paper, bookArea), bookArea))
        // Swapped to the right, or set under the other page, the paper moves with its area.
        assertEquals(InkProjection(744f, 60f, 620f, 1640f), paperOnScreen(paper, sideArea))
        assertEquals(samePageBeside.bounds, paperBounds(paperOnScreen(paper, sideArea), sideArea))
        val lower = BooxRect(0, 936, 1404, 1800)
        assertEquals(InkProjection(40f, 996f, 620f, 1640f), paperOnScreen(paper, lower))
        // Paper that runs past its area is written on only where it shows.
        assertEquals(BooxRect(40, 996, 660, 1800), paperBounds(paperOnScreen(paper, lower), lower))
        // Paper that does not show at all gives the pen nothing to write on.
        assertNull(paperBounds(paper, BooxRect(800, 0, 1404, 1800)))
    }

    @Test
    fun turningTheSidePageDropsAStrokeMeantForThePageThatLeft() {
        val rig = Rig()
        rig.configure(listOf(bookPage, samePageBeside))
        rig.controller.beginStrokeFor(samePageBeside, InkSample(100f, 100f), allowLivePreview = true)
        // The page beside the book is turned while the pen is down: the engine is given the new page.
        val turned = samePageBeside.copy(page = 10)
        rig.configure(listOf(bookPage, turned))
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(100f, 100f), InkSample(200f, 200f)), isErasing = false,
        )
        assertTrue(rig.delivered.none { it.first.page == 10 })
    }

    @Test
    fun everySideStrokeIsLoggedAsTheSidePagesOwn() {
        val rig = Rig()
        rig.configure(listOf(bookPage, otherBookBeside))
        rig.fake.strokeLog.clear()
        rig.controller.beginStrokeFor(otherBookBeside, InkSample(200f, 300f), allowLivePreview = true, rawPoint = 810f to 310f)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            listOf(InkSample(200f, 300f), InkSample(300f, 400f)), isErasing = false,
        )
        assertEquals(
            "stroke target=side book=12 page=37 first=(810,310) points=2 saved=true",
            rig.fake.strokeLog.single(),
        )
    }

    private fun deliver(rig: Rig, page: OnyxPenTarget, raw: List<Pair<Float, Float>>) {
        rig.controller.beginStrokeFor(page, projectOnyxSample(raw[0].first, raw[0].second, null, page.projection), true)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(
            raw.map { (x, y) -> projectOnyxSample(x, y, null, page.projection) }, isErasing = false,
        )
        rig.controller.callbacks.onEndRawDrawing(false)
        rig.fake.advanceBy(OnyxPenController.PEN_FLUSH_IDLE_MS + OnyxPenController.PANEL_FLUSH_REARM_MS + 2L)
    }

    private fun target(book: Int, page: Int, bounds: BooxRect, projection: InkProjection, side: Boolean = false) = OnyxPenTarget(
        book = book, page = page, projection = projection, bounds = bounds, tool = "pen", shape = "line",
        color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 7f, palmLock = false, side = side,
    )

    private class Rig {
        val fake = RecordingPenOps()
        val delivered = mutableListOf<Triple<OnyxPenTarget, List<InkSample>, Boolean>>()
        val controller = OnyxPenController(
            ops = fake,
            onStroke = { target, points, erasing -> delivered += Triple(target, points, erasing) },
            onAvailabilityChanged = {},
            onLivePreview = {},
            onPenDown = null,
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
