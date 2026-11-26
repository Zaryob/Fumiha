package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookFormat
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.SortOrder
import io.github.zaryob.fumiha.data.matching
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryModelsTest {
    private val alpha = Book("a", "new-version.pdf", BookFormat.PDF, "Alpha", "Nora Vale", added = 50L)
    private val beta = Book("b", "Beta.epub", BookFormat.EPUB, "Beta Atlas", "Iris Calder", added = 1L, opened = 10L)
    private val gamma = Book("c", "gamma-files.pdf", BookFormat.PDF, "Gamma", added = 3L, opened = 20L)
    private val library = listOf(gamma, alpha, beta)

    @Test fun filesAreDetectedByExtensionOrExactMime() {
        assertEquals(BookFormat.PDF, BookFormat.detect("long Name.PdF", "application/octet-stream"))
        assertEquals(BookFormat.PDF, BookFormat.detect("untitled", "application/x-pdf"))
        assertEquals(BookFormat.PDF, BookFormat.detect("untitled", "application/pdf; charset=binary"))
        assertEquals(BookFormat.EPUB, BookFormat.detect("unknown", BookFormat.EPUB.mime))
        assertNull(BookFormat.detect("pdf", "text/plain"))
        assertNull(BookFormat.detect("book.zip", "application/zip"))
    }

    @Test fun queryMatchesAcrossTitleAuthorAndFilename() {
        assertEquals(listOf(alpha), library.matching("  noRA \t version ", BookFormat.PDF, SortOrder.TITLE))
        assertEquals(listOf(beta), library.matching("atl Iris", null, SortOrder.TITLE))
        assertEquals(emptyList<Book>(), library.matching("Nora", BookFormat.EPUB, SortOrder.TITLE))
    }

    @Test fun sortsKeepUnknownAuthorsAndOpenTimesAtTheEnd() {
        assertEquals(listOf(alpha, beta, gamma), library.matching("", null, SortOrder.TITLE))
        assertEquals(listOf(beta, alpha, gamma), library.matching("", null, SortOrder.AUTHOR))
        assertEquals(listOf(alpha, gamma, beta), library.matching("", null, SortOrder.ADDED))
        assertEquals(listOf(gamma, beta, alpha), library.matching("", null, SortOrder.OPENED))
        assertEquals(listOf(gamma, beta, alpha), library.matching("", null, SortOrder.TITLE_DESC))
        assertEquals(listOf(alpha, beta, gamma), library.matching("", null, SortOrder.AUTHOR_DESC))
        assertEquals(listOf(beta, gamma, alpha), library.matching("", null, SortOrder.ADDED_ASC))
        assertEquals(listOf(beta, gamma, alpha), library.matching("", null, SortOrder.OPENED_ASC))
        val large = alpha.copy(size = 900L)
        val small = beta.copy(size = 200L)
        val sizes = listOf(large, gamma, small)
        assertEquals(listOf(small, large, gamma), sizes.matching("", null, SortOrder.SIZE))
        assertEquals(listOf(large, small, gamma), sizes.matching("", null, SortOrder.SIZE_DESC))
    }

    @Test fun prefersLocationFromTheActiveTreeAndFolder() {
        val first = BookLocation("treeA", "root", "content://a")
        val second = BookLocation("treeB", "nested", "content://b")
        val book = alpha.copy(locations = listOf(first, second))
        assertEquals(second, book.location("treeB", "nested"))
        assertEquals(first, book.location("missing"))
        assertNull(alpha.location())
    }
}
