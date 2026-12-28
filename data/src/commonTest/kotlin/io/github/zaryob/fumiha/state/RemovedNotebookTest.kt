package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A notebook deleted a moment ago, and what putting it back brings with it. */
class RemovedNotebookTest {
    private fun notebook(id: String) = mapOf("id" to id, "title" to "Notebook $id", "template" to "dot", "count" to 0)

    private val shelf = initialCatalogState().update("notes.list" to listOf(notebook("a"), notebook("b"), notebook("c")), "notes.active" to "a")
        .reduce("noteOpen:a").reduce("noteOpen:b").reduce("notesIndex")

    private fun UiState.deleting(id: String) = reduce("noteDelete:$id").offeringNotebook(id, before = this)

    private fun UiState.undone() = puttingNotebookBack(checkNotNull(removedNotebook()))

    @Test
    fun nothingIsOfferedUntilANotebookIsDeleted() {
        assertNull(shelf.removedNotebook())
        assertNull(shelf.offeringNotebook("unknown", shelf).removedNotebook())
    }

    @Test
    fun onlyTheLastDeletedOneIsOffered() {
        val after = shelf.deleting("a").deleting("c")
        assertEquals("c", after.removedNotebook()?.id)
        assertEquals("Notebook c", after.removedNotebook()?.title)
    }

    @Test
    fun theOneOpenedLastIsThatAgain() {
        val back = shelf.deleting("b").undone().update("notes.list" to shelf.value("notes.list"))
        assertNull(back.removedNotebook())
        assertEquals("b", back.s("notes.active"))
        assertEquals("b", back.lastOpenedNotebook()?.id)
        assertTrue(back.b("notes.browse"))
    }

    @Test
    fun afterTheLastNotebookTheListComesBackFromTheNewOne() {
        val one = shelf.update("notes.list" to listOf(notebook("b")))
        val fresh = one.reduce("noteDelete:b").reduce("noteOpen:new").offeringNotebook("b", before = one)
        val back = fresh.undone()
        assertTrue(back.b("notes.browse"))
        assertEquals("b", back.s("notes.active"))
        assertEquals(one.s("notes.opened"), back.s("notes.opened"))
    }

    @Test
    fun whoeverOpenedAnotherNotebookStaysInIt() {
        val back = shelf.deleting("b").reduce("noteOpen:c").undone()
        assertNull(back.removedNotebook())
        assertEquals("c", back.s("notes.active"))
        assertEquals(false, back.b("notes.browse"))
        assertEquals("c", back.openedNotebooks().first())
    }

    @Test
    fun theOfferGoesWithWhatIsDoneAmongTheDeletedOnes() {
        val after = shelf.deleting("b")
        assertEquals("b", after.withoutNotebookOffer("a").removedNotebook()?.id)
        assertNull(after.withoutNotebookOffer("b").removedNotebook())
    }

    @Test
    fun itsOwnTimeComesBackUnlessASyncMayHaveCarriedTheDeletion() {
        assertEquals(100L, notebookBackTime(before = 100, deletedAt = 500, lastSync = 400, syncing = false, now = 900))
        assertEquals(900L, notebookBackTime(before = 100, deletedAt = 500, lastSync = 600, syncing = false, now = 900))
        assertEquals(900L, notebookBackTime(before = 100, deletedAt = 500, lastSync = 400, syncing = true, now = 900))
    }
}
