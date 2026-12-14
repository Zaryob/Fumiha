package io.github.zaryob.fumiha.prototype.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NotebookLinksTest {
    private val owners = mapOf("nb-own" to "book-a", "nb-free" to null, "nb-shared" to null, "nb-old" to "book-a", "nb-blank" to "")

    @Test fun aNotebookBelongsWithItsOwnBookOrTheOnlyBookThatUsesIt() {
        val lastUsed = mapOf("book-b" to "nb-free", "book-c" to "nb-shared", "book-d" to "nb-shared", "book-e" to "nb-own")
        assertEquals(
            // Made for book-a, so book-e using it does not take it over; two books share nb-shared, so it is nobody's.
            mapOf("nb-own" to "book-a", "nb-free" to "book-b", "nb-old" to "book-a"),
            notebookBooks(owners, lastUsed),
        )
    }

    @Test fun aBookOpensTheNotebookLastUsedFromItElseItsNewestOwn() {
        val updated = mapOf("nb-own" to 5L, "nb-old" to 9L)
        assertEquals(mapOf("book-a" to "nb-old"), bookNotebooks(owners, emptyMap(), updated))
        assertEquals(
            // A notebook that no longer exists is not offered; the book falls back to its own.
            mapOf("book-a" to "nb-old", "book-b" to "nb-free"),
            bookNotebooks(owners, mapOf("book-a" to "nb-gone", "book-b" to "nb-free"), updated),
        )
        assertEquals(mapOf("book-a" to "nb-own"), bookNotebooks(owners, mapOf("book-a" to "nb-own"), updated))
    }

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

    @Test fun notebooksSortByLastWrittenNameOrBook() {
        fun notebook(id: String, title: String, book: String, updated: Long) =
            StudyNotebookView(id, title, "dot", 0, bookTitle = book, updatedAt = updated)
        val all = listOf(
            notebook("a", "Çalışma", "", 30), notebook("b", "Alıntılar", "Zaman", 10),
            notebook("c", "Dersler", "Anna Karenina", 50), notebook("d", "Zihin", "", 20),
        )
        val turkish = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("tr"))
        fun ids(sort: String) = all.sortedAs(sort, turkish).map { it.id }

        assertEquals(listOf("c", "a", "d", "b"), ids("recent"))
        // Ç comes after C in the Turkish alphabet, not at the end with the other accented letters.
        assertEquals(listOf("b", "a", "c", "d"), ids("title"))
        assertEquals(listOf("c", "b", "a", "d"), ids("book"))
        assertEquals(ids("recent"), ids("something else"))
    }
}
