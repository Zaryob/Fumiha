package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SameFileTest {
    private val shelf = listOf(
        Book("a", "Sisli Liman.epub", BookFormat.EPUB, "Sisli Liman", size = 54_000),
        Book("b", "Gelgit.pdf", BookFormat.PDF, "Gelgit", size = 90_000),
    )

    @Test
    fun aBookAlreadyHereIsFoundByItsNameKindAndLength() {
        assertEquals("a", shelf.sameFile("sisli liman.epub", BookFormat.EPUB, 54_000)?.id)
    }

    @Test
    fun anotherLengthKindOrNameIsAnotherBook() {
        assertNull(shelf.sameFile("Sisli Liman.epub", BookFormat.EPUB, 54_001))
        assertNull(shelf.sameFile("Gelgit.pdf", BookFormat.EPUB, 90_000))
        assertNull(shelf.sameFile("Gelgit 2.pdf", BookFormat.PDF, 90_000))
        assertNull(shelf.sameFile("Gelgit.pdf", BookFormat.PDF, 0))
    }
}
