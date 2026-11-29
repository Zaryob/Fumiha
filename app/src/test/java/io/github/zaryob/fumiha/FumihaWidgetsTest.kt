package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class FumihaWidgetsTest {
    private fun book(id: String, opened: Long?) = Book(id, "$id.pdf", BookFormat.PDF, id, opened = opened)

    @Test
    fun libraryCardShowsTheThreeBooksOpenedLastNewestFirst() {
        val books = listOf(book("never", null), book("old", 10L), book("newest", 40L), book("mid", 20L),
            book("recent", 30L), book("zero", 0L))
        assertEquals(listOf("newest", "recent", "mid"), FumihaWidgets.recentBooks(books).map { it.id })
    }

    @Test
    fun libraryCardIsEmptyWhenNoBookWasOpened() {
        assertEquals(emptyList<Book>(), FumihaWidgets.recentBooks(listOf(book("never", null))))
    }
}
