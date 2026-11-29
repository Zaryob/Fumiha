package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookSwitchRefreshTest {
    private fun reader(book: Int = 1, full: Boolean = false, split: String = "") = panelView("reader", book, false, full, split)!!
    private val book = reader()
    private val overBook = reader(full = true)
    private val beside = reader(split = "text")
    private val notes = panelView("notes", 1, false, false, "")!!
    private val library = panelView("library", 1, false, false, "")!!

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
    fun anotherBookOrTheLibraryCleansThePanel() {
        assertTrue(leavesGhostsBehind(book, reader(book = 2)))
        assertTrue(leavesGhostsBehind(book, library))
        assertTrue(leavesGhostsBehind(library, book))
        assertTrue(leavesGhostsBehind(book, panelView("search", 1, false, false, "")!!))
    }

    @Test
    fun staysQuietWhereTheScreenStaysTheSame() {
        assertFalse(leavesGhostsBehind(book, reader()))
        assertFalse(leavesGhostsBehind(notes, notes))
        assertFalse(leavesGhostsBehind(library, panelView("search", 1, false, false, "")!!))
        assertFalse(leavesGhostsBehind(book, panelView("zones", 1, false, false, "")!!))
        assertFalse(leavesGhostsBehind(book, reader(split = "ink")))
        // A book still opening is judged once it is shown.
        assertNull(panelView("reader", 2, true, false, ""))
    }
}
