package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InkEditHistoryTest {
    @Test fun erasedStrokeReturnsToItsOriginalOrder() {
        val before = listOf("first", "middle", "last")
        val after = listOf("first", "last")
        val page = InkEditHistory<String>()
        val notebook = InkEditHistory<String>()
        page.record(before)
        assertNull(notebook.undo(listOf("note")))
        assertEquals(before, page.undo(after))
        assertEquals(after, page.redo(before))
        assertEquals(before, page.undo(after))
        page.record(before)
        assertFalse(page.canRedo)
    }

    @Test fun clearedPageComesBackWithUndoAndClearsAgainWithRedo() {
        val history = InkEditHistory<String>()
        val page = listOf("a", "b", "c")
        history.record(page)
        val cleared = emptyList<String>()
        assertTrue(history.canUndo)
        assertEquals(page, history.undo(cleared))
        assertTrue(history.canRedo)
        assertEquals(cleared, history.redo(page))
    }
}
