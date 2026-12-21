package io.github.zaryob.fumiha.notebook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The old drawing split's pad, copied into the book's notebook once and left where it was. */
class SplitPadMigrationTest {
    private val oneStroke = """[{"w":3.0,"c":"#1E1D1B","pts":"10,20 30,40","kind":"pen"}]"""
    private val twoStrokes = """[
        {"w":3.0,"c":"#1E1D1B","pts":"10,20 30,40","kind":"pen"},
        {"w":4.0,"c":"#2E5E8E","pts":"100,120 140,160","kind":"pencil"}
    ]"""
    private val threeStrokes = """[
        {"w":3.0,"c":"#1E1D1B","pts":"10,20 30,40","kind":"pen"},
        {"w":4.0,"c":"#2E5E8E","pts":"100,120 140,160","kind":"pencil"},
        {"w":5.0,"c":"#8E2E2E","pts":"300,320 340,360","kind":"marker"}
    ]"""

    @Test
    fun thePadIsCopiedOnceAtTheSamePlaceOnItsOwnPage() {
        val plan = planSplitPadCopy(emptyList(), "dot", oneStroke, "", "", 3f)
        assertEquals(1, plan.pages.size)
        assertEquals(1, plan.copiedStrokes)
        assertEquals(0, plan.pages.single().page)
        assertFalse(plan.copiedText)

        val page = decodeScrapPage(plan.pages.single().payload)
        assertEquals("dot", page.template)
        assertEquals(1, page.strokes.size)
        assertEquals(listOf(10f to 20f, 30f to 40f), page.strokes.single().points)
        assertEquals(9f, page.strokes.single().width)
        assertTrue(plan.marker.startsWith("v1|"))

        // Opening the book again, syncing it or restoring it finds the same page and adds none.
        val again = planSplitPadCopy(plan.pages, "dot", oneStroke, "", plan.marker, 3f)
        assertTrue(again.pages.isEmpty())
        assertEquals(plan.marker, again.marker)
    }

    @Test
    fun aCrashBetweenThePageAndTheMarkDoesNotAddASecondPage() {
        val first = planSplitPadCopy(emptyList(), "dot", oneStroke, "", "", 3f)
        // The page reached the store, the mark did not.
        val recovered = planSplitPadCopy(first.pages, "dot", oneStroke, "", "", 3f)
        assertTrue(recovered.pages.isEmpty())
        assertEquals(first.marker, recovered.marker)
    }

    @Test
    fun aPadWithNothingMakesNoPageAndLeavesTheMarkEmpty() {
        val plan = planSplitPadCopy(emptyList(), "dot", "", "  ", "", 3f)
        assertTrue(plan.pages.isEmpty())
        assertEquals("", plan.marker)
    }

    @Test
    fun strokesThatArriveLaterBySyncGetTheirOwnPageOnce() {
        val first = planSplitPadCopy(emptyList(), "dot", twoStrokes, "", "", 3f)
        val second = planSplitPadCopy(first.pages, "dot", threeStrokes, "", first.marker, 3f)
        assertEquals(1, second.pages.size)
        assertEquals(1, second.copiedStrokes)
        val page = decodeScrapPage(second.pages.single().payload)
        assertEquals(1, page.strokes.size)
        assertEquals(listOf(300f to 320f, 340f to 360f), page.strokes.single().points)

        val third = planSplitPadCopy(first.pages + second.pages, "dot", threeStrokes, "", second.marker, 3f)
        assertTrue(third.pages.isEmpty())
    }

    @Test
    fun theOldRecordsAreNeverWrittenTo() {
        val pad = oneStroke
        val plan = planSplitPadCopy(emptyList(), "dot", pad, "", "", 3f)
        // The plan only reads the pad: the caller saves the page and the mark beside it, not into it.
        assertEquals(pad, oneStroke)
        assertFalse(plan.marker.contains("10,20"))
    }

    @Test
    fun theTypedPadNoteBecomesAPageOfItsOwnOnce() {
        val plan = planSplitPadCopy(emptyList(), "dot", "", "  A note kept only as a draft.  ", "", 3f)
        assertEquals(1, plan.pages.size)
        assertTrue(plan.copiedText)
        val page = decodeScrapPage(plan.pages.single().payload)
        assertEquals("A note kept only as a draft.", page.items.single().text)

        val again = planSplitPadCopy(plan.pages, "dot", "", "A note kept only as a draft.", plan.marker, 3f)
        assertTrue(again.pages.isEmpty())
        assertFalse(again.copiedText)
    }

    @Test
    fun aNoteAlreadyAddedToTheNotebookIsMarkedButNotAddedAgain() {
        val page = ScrapPage(items = listOf(ScrapItem("t-1", "text", 60f, 60f, 880f, "Added by hand")))
        val plan = planSplitPadCopy(
            listOf(SplitPadPage(0, page.encode())), "dot", "", "Added by hand", "", 3f,
        )
        assertTrue(plan.pages.isEmpty())
        assertFalse(plan.copiedText)
        assertTrue(plan.marker.isNotEmpty())
    }

    @Test
    fun pagesGoAfterTheLastPageEvenWhenTheNotebookHasGaps() {
        val pages = listOf(
            SplitPadPage(0, ScrapPage(template = "dot").encode()),
            SplitPadPage(2, ScrapPage(template = "dot").encode()),
        )
        val plan = planSplitPadCopy(pages, "dot", oneStroke, "", "", 3f)
        assertEquals(3, plan.pages.single().page)

        val first = planSplitPadCopy(emptyList(), "dot", oneStroke, "", "", 3f)
        assertEquals(0, first.pages.single().page)
    }

    @Test
    fun aCoverIsNotCopiedOntoTheNewPage() {
        val plan = planSplitPadCopy(emptyList(), "cover-band", oneStroke, "", "", 3f)
        val page = decodeScrapPage(plan.pages.single().payload)
        assertEquals(null, page.template)
    }

    @Test
    fun aTextBoxArrivesAsTextWhereItWasWritten() {
        val pad = """[{"w":16.0,"c":"#1E1D1B","pts":"220,330","kind":"textbox","text":"margin note"}]"""
        val plan = planSplitPadCopy(emptyList(), "dot", pad, "", "", 3f)
        val page = decodeScrapPage(plan.pages.single().payload)
        assertEquals(0, page.strokes.size)
        val item = page.items.single()
        assertEquals("text", item.kind)
        assertEquals("margin note", item.text)
        assertEquals(220f, item.x)
        assertEquals(330f, item.y)
    }

    /**
     * Pinned so that Android and iOS, which print a Float differently, give a stroke the same copy
     * id: a device that never saw the copy made finds it by this id on the synced page.
     */
    @Test
    fun theCopyIdIsTheSameOnEveryPlatform() {
        assertEquals("e510bdaa5d6b7a2c", padStrokeHash(3f, "#1E1D1B", "10,20 30,40", "pen", 0f, "", ""))
        val plan = planSplitPadCopy(emptyList(), "dot", oneStroke, "", "", 3f)
        assertEquals("inkpad-e510bdaa5d6b7a2c-0", decodeScrapPage(plan.pages.single().payload).strokes.single().id)
        // The same stroke written with other number spellings is still the same stroke.
        val spelled = """[{"w":3,"c":"#1E1D1B","pts":"10,20 30,40","kind":"pen"}]"""
        assertEquals(plan.marker, planSplitPadCopy(emptyList(), "dot", spelled, "", "", 3f).marker)
        assertEquals("ddf33996e98d2b5c", hashOf("A note kept only as a draft."))
    }

    @Test
    fun anotherDeviceWithoutTheMarkFindsTheCopyOnTheSyncedPage() {
        val first = planSplitPadCopy(emptyList(), "dot", twoStrokes, "Typed note", "", 3f)
        // The second device has the synced pages but none of the first device's local mark.
        val other = planSplitPadCopy(first.pages, "dot", twoStrokes, "Typed note", "", 3f)
        assertTrue(other.pages.isEmpty())
        assertFalse(other.copiedText)
        assertEquals(first.marker, other.marker)
    }

    @Test
    fun everyStrokeGetsAStableCopyIdAndTheMarkKeepsItsHashes() {
        val plan = planSplitPadCopy(emptyList(), "dot", twoStrokes, "", "", 3f)
        val page = decodeScrapPage(plan.pages.single().payload)
        assertEquals(2, page.strokes.map(ScrapStroke::id).distinct().size)
        assertTrue(page.strokes.all { it.id.startsWith("inkpad-") })
        assertTrue(plan.marker.split('|')[1].split(',').size == 2)
    }
}
