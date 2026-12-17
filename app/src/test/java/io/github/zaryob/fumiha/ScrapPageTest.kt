package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.notebookInkColor
import io.github.zaryob.fumiha.data.StudyNoteEntry
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.InkSample
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrapPageTest {
    private fun quote(id: String, x: Float, y: Float, w: Float = 400f, h: Float = 200f) =
        ScrapItem(id, "quote", x, y, w, "Yağmur, her şeyi ağır ve sakin kılıyordu.", h = h)

    private fun stroke(id: String, vararg points: Pair<Float, Float>) = ScrapStroke(id, 3f, "#1E1D1B", points.toList())

    @Test
    fun aDroppedQuoteStaysInsideTheSheet() {
        val page = ScrapPage().placed(quote("q", 0f, 0f), SCRAP_WIDTH + 300f, -50f)

        val placed = page.items.single()
        assertEquals(SCRAP_WIDTH - 400f, placed.x, 0.01f)
        assertEquals(0f, placed.y, 0.01f)
    }

    @Test
    fun aQuoteAndItsNoteMoveTogetherAndEverythingElseStays() {
        val page = ScrapPage(
            items = listOf(quote("q", 100f, 100f), quote("other", 100f, 700f)),
            strokes = listOf(stroke("note", 520f to 120f, 640f to 180f), stroke("far", 700f to 900f, 760f to 940f)),
        )

        val moved = page.moved(setOf("q", "note"), 50f, 200f)

        assertEquals(150f to 300f, moved.items.first { it.id == "q" }.let { it.x to it.y })
        assertEquals(listOf(570f to 320f, 690f to 380f), moved.strokes.first { it.id == "note" }.points)
        assertEquals(page.items.first { it.id == "other" }, moved.items.first { it.id == "other" })
        assertEquals(page.strokes.first { it.id == "far" }, moved.strokes.first { it.id == "far" })
    }

    @Test
    fun aGroupStopsAtTheSheetEdgeWithoutLosingItsShape() {
        val page = ScrapPage(items = listOf(quote("left", 20f, 100f), quote("right", 500f, 100f)))

        val moved = page.moved(setOf("left", "right"), -300f, 0f)

        // The group can only travel as far as its leftmost member allows; the gap between them holds.
        assertEquals(0f, moved.items.first { it.id == "left" }.x, 0.01f)
        assertEquals(480f, moved.items.first { it.id == "right" }.x, 0.01f)
    }

    @Test
    fun aRubberBandPicksOnlyWhatLiesWhollyInside() {
        val page = ScrapPage(
            items = listOf(quote("inside", 100f, 100f), quote("crossing", 450f, 250f)),
            strokes = listOf(stroke("ink", 150f to 350f, 300f to 420f)),
        )

        assertEquals(setOf("inside", "ink"), page.idsInside(50f, 50f, 600f, 440f))
    }

    @Test
    fun deletingASelectionTakesItemsAndInkOffThePage() {
        val page = ScrapPage(items = listOf(quote("q", 100f, 100f)), strokes = listOf(stroke("s", 10f to 10f, 20f to 20f)))

        assertTrue(page.without(setOf("q", "s")).isEmpty)
        assertEquals(page, page.without(setOf("missing")))
    }

    @Test
    fun placeHereUsesTheFirstFreeSpotBelowWhatIsAlreadyThere() {
        val empty = ScrapPage()
        val (x, y) = checkNotNull(empty.firstFreeSpot(400f, 200f))
        val taken = empty.placed(quote("first", 0f, 0f), x, y)

        val (nextX, nextY) = checkNotNull(taken.firstFreeSpot(400f, 200f))

        assertEquals(x, nextX, 0.01f)
        assertTrue("the second quote must start below the first", nextY >= taken.items.single().bottom)
    }

    @Test
    fun placeHereReportsAFullPage() {
        val full = ScrapPage(items = listOf(quote("tall", 0f, 0f, w = SCRAP_WIDTH, h = SCRAP_HEIGHT)))

        assertNull(full.firstFreeSpot(400f, 200f))
    }

    @Test
    fun aNotebookIsShownByItsLastPageWithSomethingOnIt() {
        val written = ScrapPage(items = listOf(quote("q", 100f, 100f)))

        val preview = notebookPreview(listOf(ScrapPage(), written, ScrapPage()))

        assertEquals(written, preview.page)
        assertEquals(2, preview.pageNumber)
        assertEquals(3, preview.pageCount)
    }

    @Test
    fun anEmptyNotebookIsShownByItsFirstPage() {
        assertEquals(NotebookPreview(ScrapPage(), 1, 1), notebookPreview(emptyList()))
        assertEquals(NotebookPreview(ScrapPage(), 1, 2), notebookPreview(listOf(ScrapPage(), ScrapPage())))
    }

    @Test
    fun aTapFindsTheTopmostItemAndInkNearIt() {
        val page = ScrapPage(
            items = listOf(quote("under", 100f, 100f), quote("over", 150f, 150f)),
            strokes = listOf(stroke("ink", 700f to 700f, 760f to 760f)),
        )

        assertEquals("over", page.itemAt(200f, 200f)?.id)
        assertEquals("under", page.itemAt(110f, 110f)?.id)
        assertNull(page.itemAt(900f, 1200f))
        assertEquals("ink", page.strokeAt(705f, 708f)?.id)
        assertNull(page.strokeAt(300f, 300f))
    }

    @Test
    fun theNotebookEraserFollowsTheReadersModes() {
        val crossed = ScrapStroke("long", 3f, "#1E1D1B", listOf(100f to 300f, 500f to 300f))
        val far = ScrapStroke("far", 3f, "#1E1D1B", listOf(100f to 900f, 500f to 900f))
        val page = ScrapPage(strokes = listOf(crossed, far))
        val sweep = listOf(300f to 250f, 300f to 350f)
        var next = 0
        val newId = { "n${next++}" }

        // The stroke eraser takes the whole stroke it touches.
        assertEquals(listOf("far"), page.erased("stroke", 18f, sweep, newId).strokes.map { it.id })
        // The partial eraser cuts it where it passed and leaves both ends.
        val rubbed = page.erased("partial", 18f, sweep, newId).strokes
        assertEquals(3, rubbed.size)
        assertTrue(rubbed.any { it.id == "far" })
        assertTrue(rubbed.filter { it.id != "far" }.all { piece -> piece.points.none { (x, _) -> x in 285f..315f } })
        // Nothing swept, nothing changed.
        assertEquals(page, page.erased("partial", 18f, listOf(800f to 600f), newId))
    }

    @Test
    fun aMarkerStrokeIsSeeThroughInTheNotebook() {
        assertEquals("#662E5E8E", notebookInkColor("marker", "#2E5E8E"))
        assertEquals("#1E1D1B", notebookInkColor("pen", "#1E1D1B"))
        assertEquals("#AABBCC", notebookInkColor("pen", "#ABC"))
    }

    @Test
    fun templatedBlankPageIsNotEmptyAndResetRestoresEmpty() {
        val page = ScrapPage(template = "cornell")
        assertFalse(page.isEmpty)
        assertTrue(page.copy(template = null).isEmpty)
    }

    @Test
    fun coverOnFirstPageWinsNotebookPreviewWhileNonCoverUsesLastWrittenPage() {
        val cover = ScrapPage(template = "cover-band")
        val written = ScrapPage(items = listOf(quote("q", 100f, 100f)))
        val withCover = notebookPreview(listOf(cover, written, ScrapPage()))
        assertEquals(cover, withCover.page)
        assertEquals(1, withCover.pageNumber)
        assertEquals(3, withCover.pageCount)

        val cornellFirst = ScrapPage(template = "cornell")
        val ruledBlank = ScrapPage(template = "ruled")
        val withoutCover = notebookPreview(listOf(cornellFirst, written, ruledBlank))
        assertEquals(written, withoutCover.page)
        assertEquals(2, withoutCover.pageNumber)

        val templatedOnly = notebookPreview(listOf(cornellFirst, ruledBlank))
        assertEquals(ruledBlank, templatedOnly.page)
        assertEquals(2, templatedOnly.pageNumber)
    }

    @Test
    fun aNoteSavedIntoACoveredNotebookStartsOnTheSecondPageAndLeavesTheCoverClean() {
        val cover = ScrapPage(template = "cover-band")
        val entry = StudyNoteEntry(id = "e", notebookId = "n", kind = "quote", quote = "Venedik", createdAt = 0L)

        val (pages, target) = appendEntryToPages(listOf(cover), entry)

        assertEquals(cover, pages[0])
        assertEquals(1, target)
        assertEquals(2, pages.size)
        assertNull(pages[1].template)
        assertFalse(pages[1].items.isEmpty())
    }

    @Test
    fun aNewPageTakesThePaperOfThePageBeforeItButNeverItsCover() {
        assertEquals("cornell", listOf(ScrapPage(), ScrapPage(template = "cornell")).followingPage().template)
        assertNull(listOf(ScrapPage(template = "cornell"), ScrapPage()).followingPage().template)
        assertNull(listOf(ScrapPage(template = "cover-band")).followingPage().template)
        assertNull(emptyList<ScrapPage>().followingPage().template)
    }

    @Test
    fun aPageOnItsSideIsWiderThanTallKeepsItsShapeAndPassesItOn() {
        val sideways = ScrapPage(landscape = true)
        assertEquals(SCRAP_HEIGHT, sideways.width)
        assertEquals(SCRAP_WIDTH, sideways.height)
        // Turned, an empty page is still something to keep.
        assertFalse(sideways.isEmpty)
        assertTrue(listOf(ScrapPage(template = "grid", landscape = true)).followingPage().landscape)
        assertTrue(listOf(ScrapPage(template = "day@2026-12-17", landscape = true)).followingPage().landscape)

        // Things go as far right as the wider sheet, and no further down than its shorter side.
        val item = ScrapItem("t-1", "text", 0f, 0f, 400f, "x", h = 100f)
        val placed = sideways.placed(item, 5_000f, 5_000f).items.single()
        assertEquals(SCRAP_HEIGHT - 400f, placed.x)
        assertEquals(SCRAP_WIDTH - 100f, placed.y)
    }

    @Test
    fun aPlannerGoesOnToTheNextDayOrWeek() {
        assertEquals("day@2027-01-01", listOf(ScrapPage(template = "day@2026-12-31")).followingPage().template)
        assertEquals("week@2026-12-21", listOf(ScrapPage(template = "week@2026-12-14")).followingPage().template)
    }

    @Test
    fun aWeeklyPlannerStartsOnTheFirstDayOfTheWeekWhereItIsUsed() {
        val thursday = LocalDate.of(2026, 12, 17)
        val turkish = plannerPages(DatedPlanner.WEEK, thursday, Locale.forLanguageTag("tr-TR"))
        assertEquals(52, turkish.size)
        assertEquals("week@2026-12-14", turkish.first())
        assertEquals("week@2026-12-13", plannerPages(DatedPlanner.WEEK, thursday, Locale.US).first())
        val daily = plannerPages(DatedPlanner.DAY, thursday, Locale.US)
        assertEquals(31, daily.size)
        assertEquals("day@2027-01-16", daily.last())
    }

    private val penSamples = listOf(
        InkSample(100f, 200f, 0.2f), InkSample(300f, 200f, 0.9f, 12, -7), InkSample(500f, 200f, 0.4f),
    )

    @Test
    fun aPenStrokeKeepsItsNibPressureAndTilt() {
        val written = penStroke("s", 6f, "#1E1D1B", "charcoal", penSamples)

        assertEquals("charcoal", written.kind)
        assertEquals(penSamples, written.samples())
        val moved = ScrapPage(strokes = listOf(written)).moved(setOf("s"), 10f, 20f).strokes.single()
        assertEquals(penSamples.map { it.copy(x = it.x + 10f, y = it.y + 20f) }, moved.samples())
    }

    @Test
    fun cuttingAStrokeWithTheEraserLeavesPiecesWrittenWithTheSamePen() {
        val line = List(41) { InkSample(100f + it * 10f, 200f, 0.5f) }
        val page = ScrapPage(strokes = listOf(penStroke("s", 6f, "#1E1D1B", "brush", line)))
        var next = 0

        val left = page.erased("area", 20f, listOf(300f to 150f, 300f to 250f)) { "p${next++}" }.strokes

        assertTrue("expected the stroke to be cut, got ${left.size} piece(s)", left.size >= 2)
        left.forEach { piece ->
            assertEquals("brush", piece.kind)
            assertTrue(piece.samples().all { it.pressure == 0.5f })
        }
    }

    private fun numbered(vararg names: String) = names.map { ScrapPage(items = listOf(quote(it, 60f, 60f))) }
    private fun List<ScrapPage>.names() = map { it.items.single().id }

    @Test
    fun deletingAPageClosesTheGap() {
        assertEquals(listOf("a", "c"), numbered("a", "b", "c").withoutPage(1).names())
    }

    @Test
    fun aMovedPageLandsWhereItWasPut() {
        assertEquals(listOf("b", "c", "a"), numbered("a", "b", "c").movingPage(0, 2).names())
        assertEquals(listOf("c", "a", "b"), numbered("a", "b", "c").movingPage(2, 0).names())
    }

    @Test
    fun aCopiedPageFollowsItsOriginalWithItsOwnIds() {
        val source = listOf(
            ScrapPage(items = listOf(quote("q-1", 60f, 60f)), strokes = listOf(stroke("s-1", 1f to 1f, 9f to 9f)), template = "ruled"),
            ScrapPage(),
        )
        var next = 0
        val copied = source.withDuplicate(0) { prefix -> "$prefix-new${next++}" }

        assertEquals(3, copied.size)
        assertEquals(source[0], copied[0])
        assertEquals(source[1], copied[2])
        val copy = copied[1]
        assertEquals("ruled", copy.template)
        assertEquals(listOf("q-new0"), copy.items.map { it.id })
        assertEquals(listOf("s-new1"), copy.strokes.map { it.id })
        assertEquals(source[0].items.single().copy(id = "q-new0"), copy.items.single())
        assertEquals(source[0].strokes.single().points, copy.strokes.single().points)
    }

    @Test
    fun onlyAQuickSidewaysMoveTurnsThePage() {
        assertTrue(isPageFlick(androidx.compose.ui.geometry.Offset(-200f, 20f), 180L, 100f))
        assertFalse(isPageFlick(androidx.compose.ui.geometry.Offset(-200f, 20f), 900L, 100f))
        assertFalse(isPageFlick(androidx.compose.ui.geometry.Offset(-200f, 150f), 180L, 100f))
        assertFalse(isPageFlick(androidx.compose.ui.geometry.Offset(-60f, 0f), 180L, 100f))
    }

    @Test
    fun pureKotlinJsonCodecPreservesQuotesEscapesFeelLandscapeAndTemplates() {
        val page = ScrapPage(
            items = listOf(
                ScrapItem(
                    id = "q-1",
                    kind = "quote",
                    x = 64f,
                    y = 92f,
                    w = 460f,
                    h = 180f,
                    text = "İstanbul \"ışığı\"\nve yeni satır",
                    bookKey = "book-1",
                    bookTitle = "Huzur",
                    page = 42,
                    location = "p42",
                    pageLabel = "s. 42",
                ),
            ),
            strokes = listOf(
                penStroke("s-1", 4.5f, "#1E1D1B", "fountain", penSamples),
            ),
            template = "day@2026-12-17",
            landscape = true,
        )

        val decoded = decodeScrapPage(page.encode())

        assertEquals("day@2026-12-17", decoded.template)
        assertTrue(decoded.landscape)
        assertEquals(1, decoded.items.size)
        assertEquals("İstanbul \"ışığı\"\nve yeni satır", decoded.items.single().text)
        assertEquals("s. 42", decoded.items.single().pageLabel)
        assertEquals(1, decoded.strokes.size)
        assertEquals("fountain", decoded.strokes.single().kind)
        assertEquals(penSamples, decoded.strokes.single().samples())

        val invalid = decodeScrapPage("""{"template":"bogus-tpl","items":[{"id":"t-1","text":"ok"}],"strokes":[]}""")
        assertNull(invalid.template)
        assertEquals("ok", invalid.items.single().text)
        assertTrue(decodeScrapPage("not-json").isEmpty)
    }
}
