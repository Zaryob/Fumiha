package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals

class NotebookOfBookTest {
    @Test fun theLibraryFindsABooksNotebookInTheState() {
        val data = mapOf<String, Any?>("notes" to mapOf(
            "list" to listOf(mapOf("id" to "nb-1", "title" to "Okuma", "template" to "dot", "count" to 2, "book" to 7,
                "bookTitle" to "Suç ve Ceza", "updated" to 40L)),
            "byBook" to mapOf("7" to "nb-1", "8" to "nb-gone"),
        ))
        val timeline = io.github.zaryob.fumiha.engine.DocumentTimeline(1, emptyList(), emptyList())
        val state = UiState(data, Fixture(data, emptyList(), emptyList(), emptyList(), timeline), emptyList())
        val notebook = state.notebookOfBook(7)!!
        assertEquals("Okuma", notebook.title)
        assertEquals(7, notebook.book)
        assertEquals("Suç ve Ceza", notebook.bookTitle)
        assertEquals(40L, notebook.updatedAt)
        assertEquals(null, state.notebookOfBook(8))
        assertEquals(null, state.notebookOfBook(9))
    }
}
