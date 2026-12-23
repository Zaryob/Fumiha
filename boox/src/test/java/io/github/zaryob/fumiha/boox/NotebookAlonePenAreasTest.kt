package io.github.zaryob.fumiha.boox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.InkProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the pen engine leaves to the app while a notebook is alone on screen, in the frame a book
 * has: the round pen button, the bar it opens and the bar's panel lie over the sheet and stay
 * touchable; the status line stands under the sheet; and nothing the reader registered for the
 * book's page under the notebook keeps the pen from the sheet. Each test fails if the rule it
 * names is taken away.
 */
class NotebookAlonePenAreasTest {
    private val sheet = BooxRect(0, 0, 1404, 1776)
    private val penButton = BooxRect(1300, 1500, 1404, 1604)
    private val penBar = BooxRect(1316, 700, 1396, 1510)
    private val penPanel = BooxRect(900, 700, 1308, 1400)
    private val bookPage = BooxRect(0, 0, 1404, 1800)
    private val menu = BooxRect(0, 1500, 1404, 1872)
    private val topBar = BooxRect(0, 0, 1404, 112)

    private val notebookPage = OnyxPenTarget(
        book = -1, page = 2, projection = InkProjection(0f, 0f, 1404f, 1776f), bounds = sheet, tool = "pen", shape = "line",
        color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 7f, palmLock = false,
    )

    @Test
    fun theRoundPenButtonIsKeptFromThePenSoItCanBeTouched() {
        val excluded = notebookAloneExcludedAreas(mapOf("penButton" to penButton))
        assertEquals(listOf(penButton), excluded)
    }

    @Test
    fun theOpenBarAndItsPanelAreKeptFromThePenAsTheyAlwaysWere() {
        val excluded = notebookAloneExcludedAreas(mapOf("penButton" to penButton, "notePenBar" to penBar, "penPanel" to penPanel))
        assertEquals(setOf(penButton, penBar, penPanel), excluded.toSet())
    }

    @Test
    fun whatTheReaderRegisteredUnderTheNotebookDoesNotKeepThePenFromTheSheet() {
        // A notebook opened over a book leaves the book's page, and the pane a page once stood in, registered.
        val excluded = notebookAloneExcludedAreas(
            mapOf(BOOK_PAGE_AREA to bookPage, SIDE_PANE_AREA to bookPage, SIDE_PAGE_AREA to bookPage, "penButton" to penButton),
        )
        assertFalse(bookPage in excluded)
        assertEquals(listOf(penButton), excluded)
    }

    @Test
    fun theMenuAndItsTopBarAreNeverWrittenThrough() {
        val excluded = notebookAloneExcludedAreas(mapOf("notebookMenu" to menu, "notebookTopBar" to topBar))
        assertEquals(setOf(menu, topBar), excluded.toSet())
    }

    @Test
    fun theSheetIsTheEnginesOneAreaWithTheButtonAndBarCutOut() {
        val excluded = notebookAloneExcludedAreas(mapOf("penButton" to penButton, "notePenBar" to penBar))
        val rig = Rig()
        rig.configure(listOf(notebookPage), excluded)
        assertTrue(rig.fake.ops.any { it.startsWith("setLimitRect($sheet, ") && penButton.toString() in it && penBar.toString() in it })
        assertTrue(rig.fake.ops.none { it.startsWith("setLimitRects") })
    }

    @Test
    fun aStrokeOnTheSheetIsSavedToTheNotebooksOpenPage() {
        val rig = Rig()
        rig.configure(listOf(notebookPage), notebookAloneExcludedAreas(mapOf("penButton" to penButton)))
        rig.controller.beginStrokeFor(notebookPage, InkSample(100f, 100f), allowLivePreview = true)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(200f, 200f)), isErasing = false)
        assertEquals(listOf(-1 to 2), rig.delivered.map { it.first.book to it.first.page })
    }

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
