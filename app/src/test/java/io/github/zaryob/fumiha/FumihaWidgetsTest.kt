package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class FumihaWidgetsTest {
    private fun book(id: String, opened: Long?, added: Long = 0L) =
        Book(id, "$id.pdf", BookFormat.PDF, id, opened = opened, added = added)

    @Test
    fun libraryCardShowsTheBooksOpenedLastNewestFirst() {
        val books = listOf(book("never", null), book("old", 10L), book("newest", 40L), book("mid", 20L),
            book("recent", 30L), book("zero", 0L))
        assertEquals(listOf("newest", "recent", "mid"), FumihaWidgets.recentBooks(books, 3).map { it.id })
    }

    @Test
    fun booksAddedLastFillThePlacesLeftAfterTheOpenedOnes() {
        val books = listOf(book("first", null, added = 1L), book("read", 5L), book("latest", null, added = 9L))
        assertEquals(listOf("read", "latest", "first"), FumihaWidgets.recentBooks(books, 6).map { it.id })
    }
}
