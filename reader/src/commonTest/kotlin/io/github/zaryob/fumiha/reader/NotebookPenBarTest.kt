package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Rect
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals

/** How long the notebook's pen bar lasts, and the ground a page leaves it. */
class NotebookPenBarTest {
    @Test fun theBarLastsWhileTheNotebookKeepsItsPlace() {
        val reading = initialCatalogState().update("screen" to "reader", "r.book" to 3)
        assertEquals("", notebookPlace(reading, threePanels = false))
        val beside = reading.update("r.split" to "text")
        assertEquals("beside:3", notebookPlace(beside, threePanels = false))
        // A window turned, resized or folded builds the pages again in the same state: the place is the same.
        assertEquals(notebookPlace(beside, threePanels = false), notebookPlace(beside.update("r.landscape" to true), threePanels = false))
        // A split saved before the drawing pane was removed is the notebook's.
        assertEquals("beside:3", notebookPlace(reading.update("r.split" to "ink"), threePanels = false))
        // Beside a second book the notebook has the third panel, where a window folds in three.
        val compared = reading.update("r.split" to "doc")
        assertEquals("", notebookPlace(compared, threePanels = false))
        assertEquals("beside:3", notebookPlace(compared, threePanels = true))
        // Another book has its own notebook beside it: the bar does not carry over to it.
        assertEquals("beside:4", notebookPlace(beside.update("r.book" to 4), threePanels = false))
        // Laid over the book, or on its own screen, it stands somewhere else: the bar does not follow it there.
        assertEquals("over:3", notebookPlace(beside.update("r.scrap.full" to true), threePanels = false))
        assertEquals("notes", notebookPlace(initialCatalogState().update("screen" to "notes"), threePanels = false))
        assertEquals("", notebookPlace(initialCatalogState().update("screen" to "notes", "notes.browse" to true), threePanels = false))
        assertEquals("", notebookPlace(initialCatalogState(), threePanels = false))
        // A notebook handed to a window of its own is not written on here.
        assertEquals("", notebookPlace(beside.update("notes.elsewhere" to true), threePanels = false))
        assertEquals("", notebookPlace(initialCatalogState().update("screen" to "notes", "notes.elsewhere" to true), threePanels = false))
    }

    @Test fun aPageKeepsItsFootFreeOnlyForABarThatLiesOnIt() {
        val upper = Rect(0f, 0f, 1080f, 1000f)
        val lower = Rect(0f, 1100f, 1080f, 2200f)
        val bar = Rect(24f, 2000f, 1056f, 2170f)
        // The bar along the foot of the lower page: that page gives it the ground from the bar's top down.
        assertEquals(200f, pageFootRoom(lower, bar))
        assertEquals(0f, pageFootRoom(upper, bar))
        // No bar, or one beside the page, takes nothing.
        assertEquals(0f, pageFootRoom(lower, null))
        assertEquals(0f, pageFootRoom(Rect(1200f, 1100f, 2000f, 2200f), bar))
        // A bar at the foot of the upper page is that page's alone.
        val lifted = Rect(24f, 800f, 1056f, 970f)
        assertEquals(200f, pageFootRoom(upper, lifted))
        assertEquals(0f, pageFootRoom(lower, lifted))
    }
}
