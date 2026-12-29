package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the way out under a notebook's page leads, and when it is written out. */
class TabletFootTest {
    private fun alone(vararg stack: String, shelf: Boolean = false) =
        notebookExit(initialCatalogState().update("notes.fromShelf" to shelf, "stack" to stack.toList()), "full")

    @Test fun onItsOwnScreenItLeadsToWhatTheNotebookWasOpenedFrom() {
        assertEquals(NotebookExit.Notebooks, alone("library", shelf = true))
        assertEquals(NotebookExit.Library, alone("library"))
        assertEquals(NotebookExit.Library, alone())
        assertEquals(NotebookExit.Book, alone("library", "reader"))
        assertEquals(NotebookExit.Before, alone("library", "search"))
    }

    @Test fun overABookItGoesBackToTheBook() {
        val state = initialCatalogState()
        assertEquals(NotebookExit.Book, notebookExit(state, "overlay"))
        assertEquals("scrapClose", notebookExitAction(NotebookExit.Book, state, "overlay"))
    }

    @Test fun besideABookItShutsTheNotebookAndLeavesTheBook() {
        val state = initialCatalogState().update("r.split" to "text")
        assertEquals(NotebookExit.Beside, notebookExit(state, "split"))
        assertEquals("split:text", notebookExitAction(NotebookExit.Beside, state, "split"))
    }

    @Test fun aWindowAndAPairOfNotebooksHaveNoWayOut() {
        for (placement in listOf("window", "pair")) assertNull(notebookExit(initialCatalogState(), placement))
    }

    @Test fun theSignsAreWrittenOutWhereThePageHasRoomForThem() {
        assertTrue(notebookSignsInWords(NotebookExit.Notebooks, 800.dp))
        assertFalse(notebookSignsInWords(NotebookExit.Notebooks, 360.dp))
        assertFalse(notebookSignsInWords(NotebookExit.Beside, 800.dp))
    }
}
