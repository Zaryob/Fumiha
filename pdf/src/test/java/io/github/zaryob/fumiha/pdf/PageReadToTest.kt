package io.github.zaryob.fumiha.pdf

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageReadToTest {
    private val dune = Book("dune", "dune.pdf", BookFormat.PDF, "Dune", pages = 1059, progress = 1)

    @Test fun theKeptPageIsShownNotOneGuessedFromThePercent() {
        // Page 4 of 1059 is kept as 1%, which alone would read as page 11.
        assertEquals(4, dune.copy(position = "pdf2:4:page:fit:100:0:0:0").pageReadTo())
        assertEquals(11, dune.pageReadTo())
    }

    @Test fun aPositionThatCannotBeReadFallsBackToTheGuess() {
        assertEquals(11, dune.copy(position = "not a position").pageReadTo())
        assertEquals(1059, dune.copy(position = "pdf2:2000:page:fit:100:0:0:0").pageReadTo())
        assertEquals(1, dune.copy(progress = 0).pageReadTo())
    }

    @Test fun onlyBooksOfPagesHaveOne() {
        assertNull(dune.copy(progress = null).pageReadTo())
        assertNull(dune.copy(format = BookFormat.EPUB).pageReadTo())
        assertNull(dune.copy(pages = null).pageReadTo())
    }
}
