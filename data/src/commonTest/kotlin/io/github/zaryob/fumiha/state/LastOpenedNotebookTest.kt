package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which notebook colours the screens of the notebooks. */
class LastOpenedNotebookTest {
    private fun notebook(id: String, cover: String) = mapOf("id" to id, "title" to id, "template" to "dot", "count" to 0, "cover" to cover)

    private val shelf = initialCatalogState().update(
        "notes.list" to listOf(notebook("a", "plain:#9C4434"), notebook("b", "dots:#3D7051"), notebook("c", NOTEBOOK_COVER_PAGE)),
        "notes.active" to "a",
    )

    @Test fun noneUntilANotebookHasBeenOpened() {
        assertNull(shelf.lastOpenedNotebook())
        assertNull(shelf.notebookAreaColour())
        assertNull(shelf.reduce("notesIndex").notebookAreaColour())
    }

    @Test fun theNotebookOpenedLastGivesItsColour() {
        val opened = shelf.reduce("noteOpen:a").reduce("notesIndex").reduce("noteOpen:b")
        assertEquals("#3D7051", opened.notebookAreaColour())
        assertEquals("#3D7051", opened.reduce("notesIndex").notebookAreaColour())
        assertEquals("#9C4434", opened.reduce("noteSelect:a").notebookAreaColour())
        assertEquals("#9C4434", opened.reduce("noteOpened:a").notebookAreaColour())
    }

    @Test fun aNewCoverGivesTheNewColour() {
        val opened = shelf.reduce("noteOpen:a")
        assertEquals("#5F4A82", opened.update("notes.list" to listOf(notebook("a", "plain:#5F4A82"))).notebookAreaColour())
    }

    @Test fun aNewNameOpensNothing() {
        assertEquals("b", shelf.reduce("noteOpen:b").reduce("noteRename:a:New name").lastOpenedNotebook()?.id)
    }

    @Test fun aDeletedNotebookLeavesItToTheOneOpenedBefore() {
        val opened = shelf.reduce("noteOpen:a").reduce("noteOpen:b")
        assertEquals("a", opened.reduce("noteDelete:b").lastOpenedNotebook()?.id)
        assertNull(opened.reduce("noteDelete:b").reduce("noteDelete:a").notebookAreaColour())
    }

    @Test fun aNotebookThatShowsItsPageHasNoColour() {
        val opened = shelf.reduce("noteOpen:a").reduce("noteOpen:c")
        assertEquals("c", opened.lastOpenedNotebook()?.id)
        assertNull(opened.notebookAreaColour())
    }

    @Test fun eachIsKeptOnceAndTheOldestAreForgotten() {
        assertEquals(listOf("a", "b"), shelf.reduce("noteOpen:a").reduce("noteOpen:b").reduce("noteOpen:a").openedNotebooks())
        val many = (1..50).fold(shelf) { state, n -> state.reduce("noteOpened:nb-$n") }
        assertEquals(20, many.openedNotebooks().size)
        assertEquals("nb-50", many.openedNotebooks().first())
    }
}
