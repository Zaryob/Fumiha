package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookSwitchRefreshTest {
    private val book = notebookView("reader", fullNotebook = false, split = "")
    private val overBook = notebookView("reader", fullNotebook = true, split = "")
    private val beside = notebookView("reader", fullNotebook = false, split = "text")
    private val notes = notebookView("notes", fullNotebook = false, split = "")
    private val library = notebookView("library", fullNotebook = false, split = "")

    @Test
    fun goingBetweenTheBookAndTheNotebookCleansThePanel() {
        listOf(overBook, beside, notes).forEach { notebook ->
            assertTrue("book -> $notebook", leavesGhostsBehind(book, notebook))
            assertTrue("$notebook -> book", leavesGhostsBehind(notebook, book))
        }
        assertTrue(leavesGhostsBehind(beside, overBook))
        assertTrue(leavesGhostsBehind(notes, library))
    }

    @Test
    fun staysQuietWhereNoNotebookComesOrGoes() {
        assertFalse(leavesGhostsBehind(book, book))
        assertFalse(leavesGhostsBehind(notes, notes))
        assertFalse(leavesGhostsBehind(library, book))
        assertFalse(leavesGhostsBehind(book, notebookView("zones", fullNotebook = false, split = "")))
        assertFalse(leavesGhostsBehind(book, notebookView("reader", fullNotebook = false, split = "ink")))
    }
}
