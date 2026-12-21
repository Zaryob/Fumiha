package io.github.zaryob.fumiha.notebook

import kotlin.test.assertEquals
import kotlin.test.Test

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

}
