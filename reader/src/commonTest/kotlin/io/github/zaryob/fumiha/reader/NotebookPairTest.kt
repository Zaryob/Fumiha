package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Two notebooks side by side: which reader answers what, and that one notebook is never in both. */
class NotebookPairTest {
    private val first = "nb-1"
    private val second = "nb-2"

    private fun route(action: String, onSecond: Boolean) = notebookPairRoute(action, onSecond, first, second)

    @Test fun theNotebookOnScreenIsNeverOpenedBesideItself() {
        val known = listOf(first, second, "nb-3")
        assertFalse(notebookPairAllowed(first, first, known))
        assertTrue(notebookPairAllowed(second, first, known))
        assertFalse(notebookPairAllowed("nb-gone", first, known))
        assertFalse(notebookPairAllowed("", first, known))
    }

    @Test fun aNotebooksOwnPagesAreChangedByItsOwnReaderOnly() {
        for (action in listOf("scrapUndo", "scrapRedo", "scrapClearInk", "noteNewPage", "noteRename:nb-2:Ad", "noteTemplate:grid", "exportStudyNote")) {
            assertEquals(NotebookPairRoute.Own, route(action, onSecond = true), action)
            assertEquals(NotebookPairRoute.Own, route(action, onSecond = false), action)
        }
    }

    @Test fun thePenInHandTheSettingsAndTheLayoutAreTheFirstReaders() {
        for (action in listOf("penTool:marker", "set:r.splitStyle:v", "tog:r.splitSwap", "set:r.splitRatio:even", "set:opt.refresh:5", "back", "lib")) {
            assertEquals(NotebookPairRoute.First, route(action, onSecond = true), action)
            assertEquals(NotebookPairRoute.First, route(action, onSecond = false), action)
        }
    }

    @Test fun askedForTheNotebookBesideItThePairEndsSoItIsNeverOpenInBoth() {
        assertEquals(NotebookPairRoute.EndThenFirst, route("noteSelect:$first", onSecond = true))
        assertEquals(NotebookPairRoute.EndThenFirst, route("noteOpen:$second", onSecond = false))
        // Any other notebook opens in the place it was asked for.
        assertEquals(NotebookPairRoute.Own, route("noteSelect:nb-3", onSecond = true))
        assertEquals(NotebookPairRoute.Own, route("noteSelect:nb-3", onSecond = false))
    }

    @Test fun aDeletedNotebookLeavesBothPages() {
        assertEquals(NotebookPairRoute.EndThenFirst, route("noteDelete:$second", onSecond = false))
        assertEquals(NotebookPairRoute.EndThenFirst, route("noteDelete:$first", onSecond = true))
        assertEquals(NotebookPairRoute.First, route("noteDelete:nb-3", onSecond = true))
    }

    @Test fun closingKeepsTheNotebookTheMenuIsOpenOnAndLeavingClosesIt() {
        assertEquals(NotebookPairRoute.CloseOther, route(NOTEBOOK_PAIR_CLOSE, onSecond = true))
        assertEquals(NotebookPairRoute.CloseOther, route(NOTEBOOK_PAIR_CLOSE, onSecond = false))
        assertEquals(NotebookPairRoute.Close, route(NOTEBOOK_PAIR_LEAVE, onSecond = true))
        assertEquals(NotebookPairRoute.Close, route(NOTEBOOK_PAIR_LEAVE, onSecond = false))
    }

    @Test fun anotherNotebookOrABookTakesTheOtherPagesPlace() {
        // Chosen on the second notebook, that one stays and becomes the first.
        assertEquals(NotebookPairRoute.KeepThenFirst, route("$NOTEBOOK_PAIR_OPEN:nb-3", onSecond = true))
        assertEquals(NotebookPairRoute.First, route("$NOTEBOOK_PAIR_OPEN:nb-3", onSecond = false))
        assertEquals(NotebookPairRoute.KeepThenFirst, route("noteBeside:4", onSecond = true))
        assertEquals(NotebookPairRoute.First, route("noteBeside:4", onSecond = false))
        // Choosing one of the two that are open already changes nothing.
        assertEquals(NotebookPairRoute.First, route("$NOTEBOOK_PAIR_OPEN:$first", onSecond = true))
    }

    @Test fun aStepBackStartsOnTheSheetWrittenLastAndGoesOnToTheOther() {
        assertEquals(1, notebookPairStepTarget(written = 1, front = 0, can = listOf(true, true)))
        assertEquals(0, notebookPairStepTarget(written = 1, front = 0, can = listOf(true, false)))
        assertEquals(0, notebookPairStepTarget(written = 0, front = 1, can = listOf(true, true)))
        // Nothing written yet: the notebook touched last.
        assertEquals(1, notebookPairStepTarget(written = -1, front = 1, can = listOf(true, true)))
        assertNull(notebookPairStepTarget(written = 1, front = 0, can = listOf(false, false)))
    }

    @Test fun theSecondPageIsDrawnFromItsOwnNotebookOnTheFirstReadersScreen() {
        val list = listOf(mapOf("id" to first, "title" to "Bir"), mapOf("id" to second, "title" to "İki"))
        val firstState = initialCatalogState().update(
            "notes.active" to first, "notes.list" to list, "notes.pair" to second, "notes.pairs" to true,
            "r.pen.color" to "#B84336", "r.splitStyle" to "h",
        )
        val secondState = initialCatalogState().update("notes.active" to second, "notes.list" to list, "notes.template" to "grid",
            "r.pen.color" to "#1E1D1B", "r.splitStyle" to "v")
        val view = notebookPairView(secondState, firstState, beside = first)
        assertEquals(second, view.s("notes.active"))
        assertEquals("grid", view.noteTemplate())
        // Each side knows the notebook beside it, so it is never offered to stand beside itself.
        assertEquals(first, view.s("notes.pair"))
        assertTrue(view.b("notes.pairs"))
        // One pen and one layout for both.
        assertEquals("#B84336", view.s("r.pen.color"))
        assertEquals("h", view.s("r.splitStyle"))
        assertEquals(listOf(first), notebookPairCandidates(view, open = second, query = "").map { it.id })
        assertEquals(emptyList(), notebookPairCandidates(view, open = second, query = "yok").map { it.id })
    }
}
