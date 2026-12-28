package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.data.BookRead
import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BookFinishTest {
    private fun book(id: Int, fixed: Boolean) =
        DemoBook(id, "Book $id", "", if (fixed) "PDF" else "EPUB", 40, "", 0, emptyList(), 1.0, "", 1, 0, 0, fixed)

    private fun reading(pages: Int, page: Int, vararg more: Pair<String, Any?>): UiState {
        val books = listOf(book(1, fixed = true), book(2, fixed = false))
        return initialCatalogState().withCatalog(books, CatalogView(recent = books))
            .withDocument(DocumentTimeline(pages = pages, chapters = emptyList(), passages = emptyList()))
            .update("screen" to "reader", "r.book" to 1, "r.page" to page, "r.tabs" to listOf(1), *more)
    }

    @Test
    fun goingOnFromTheLastPageFinishesABookOnce() {
        for (move in listOf(LastMove.Forward, LastMove.ToLibrary)) {
            assertTrue(bookEnds(move, onLastPage = true, progress = 99))
            assertTrue(bookEnds(move, onLastPage = true, progress = null))
            assertFalse(bookEnds(move, onLastPage = false, progress = 99))
            assertFalse(bookEnds(move, onLastPage = true, progress = 100))
        }
        assertFalse(bookEnds(LastMove.Elsewhere, onLastPage = true, progress = 99))
    }

    @Test
    fun aVoiceThatHasReadEverythingFinishesTheBookWhereverThePageStands() {
        assertTrue(bookEnds(LastMove.VoiceEnded, onLastPage = false, progress = 97))
        assertFalse(bookEnds(LastMove.VoiceEnded, onLastPage = true, progress = 100))
    }

    @Test
    fun aPageThatIsOnlySeenLeavesTheBookUnfinishedAndAFinishedOneFinished() {
        assertEquals(99, keptProgress(null, 100))
        assertEquals(99, keptProgress(40, 100))
        assertEquals(12, keptProgress(40, 12))
        assertEquals(100, keptProgress(100, 12))
    }

    @Test
    fun theLastPageOfABookOfPages() {
        assertFalse(reading(8, 7).onLastPage())
        assertTrue(reading(8, 8).onLastPage())
        assertTrue(reading(1, 1).onLastPage())
        assertFalse(reading(8, 8, "r.loading" to true).onLastPage())
        assertFalse(reading(8, 8, "r.err" to true).onLastPage())
    }

    @Test
    fun theLastTwoPagesAreInViewTogether() {
        val spread = arrayOf<Pair<String, Any?>>("r.landscape" to true, "r.pdf.spread" to true, "r.pdf.zoom" to "fit", "r.pdf.layout" to "page", "r.pdf.grid" to 1)
        assertTrue(reading(8, 7, *spread).pdfSpread())
        assertTrue(reading(8, 7, *spread).onLastPage())
        assertFalse(reading(8, 5, *spread).onLastPage())
        val linked = arrayOf<Pair<String, Any?>>("r.split" to "doc", "r.compare.linked" to true, "r.compare.book" to 1)
        assertTrue(reading(8, 7, *linked).onLastPage())
        assertFalse(reading(8, 6, *linked).onLastPage())
        assertFalse(reading(8, 7, "r.split" to "doc", "r.compare.linked" to false, "r.compare.book" to 1).onLastPage())
    }

    @Test
    fun theLastScreenOfTheLastChapterOfAFlowingBook() {
        fun at(file: Int, screen: Int, screens: Int) = reading(90, 88, "r.book" to 2, "r.epub" to true,
            "r.scr.starts" to listOf(1, 30, 60), "r.scr.file" to file, "r.part" to screen, "r.parts" to screens)
        assertTrue(at(2, 5, 5).onLastPage())
        assertFalse(at(2, 4, 5).onLastPage())
        assertFalse(at(1, 5, 5).onLastPage())
        // Its last page by number is no end while its screens are not known.
        assertFalse(reading(90, 90, "r.book" to 2, "r.epub" to true).onLastPage())
        // Where a chapter is one page of the book and its files are not counted.
        assertTrue(reading(3, 3, "r.book" to 2, "r.epub" to true, "r.part" to 4, "r.parts" to 4).onLastPage())
        assertFalse(reading(3, 2, "r.book" to 2, "r.epub" to true, "r.part" to 4, "r.parts" to 4).onLastPage())
    }

    @Test
    fun aBookIsLeftForTheLibraryByAnyOfItsWaysOut() {
        val state = reading(8, 8)
        fun move(action: String, from: UiState = state) = from.moveOf(action, from.reduce(action))
        for (action in listOf("lib", "back", "tabclose:1")) assertEquals(LastMove.ToLibrary, move(action), action)
        // Found by a search, it is left for the search.
        assertEquals(LastMove.ToLibrary, move("back", state.update("stack" to listOf("search"))))
        // Back closes the menu first, and a question to be answered leaves nothing yet.
        assertEquals(LastMove.Elsewhere, move("back", state.update("r.menu" to true)))
        val asked = state.update("opt.exitConfirm" to true)
        assertEquals(LastMove.Elsewhere, move("lib", asked))
        assertEquals(LastMove.ToLibrary, move("exitDocumentConfirm", asked.reduce("lib")))
    }

    @Test
    fun aBookPutAsideForSomethingElseIsNotLeft() {
        val state = reading(8, 8)
        fun move(action: String, from: UiState = state) = from.moveOf(action, from.reduce(action))
        assertEquals(LastMove.Elsewhere, move("libDirect"))
        assertEquals(LastMove.Elsewhere, move("go:notes"))
        assertEquals(LastMove.Elsewhere, move("go:settings"))
        assertEquals(LastMove.Elsewhere, move("tabclose:1", state.update("r.tabs" to listOf(1, 2))))
        assertEquals(LastMove.Elsewhere, move("turn:1"))
        // Going about in the library is no leaving of a book.
        assertEquals(LastMove.Elsewhere, move("lib", state.update("screen" to "notes")))
    }

    @Test
    fun aFinishedBookStandsClosedUntilItIsLeft() {
        val menu = reading(8, 8, "r.menu" to true, "opt.exitConfirm" to true, "r.split" to "text")
        assertEquals("turn:1", menu.whileFinished("turn:1"))
        val closed = menu.withBookFinished("26 Ara", BookRead(6, 13_200_000))
        assertFalse(closed.b("r.menu"))
        assertEquals("26 Ara", closed.s("r.finishedDay"))
        assertEquals(6, closed.i("r.finishedDays"))
        // The page under the cover is not there to be turned.
        for (action in listOf("turn:1", "turn:-1", "zone:5", "escape", "jump:3")) assertEquals(null, closed.whileFinished(action), action)
        // Back leads to the library at once, past the notebook beside the page and past the question.
        for (action in listOf("back", "lib")) {
            val left = closed.reduce(assertNotNull(closed.whileFinished(action)))
            assertEquals("library", left.s("screen"), action)
            assertFalse(left.b("r.finished"))
        }
        assertEquals(BackLayer.Book, closed.backLayer())
    }

    @Test
    fun aBookFinishedOnItsWayOutIsLeftTheWayThatWasAskedFor() {
        val closed = reading(8, 8).withBookFinished("26 Ara", read = null, by = "tabclose:1")
        val left = closed.reduce(assertNotNull(closed.whileFinished("back")))
        assertEquals("library", left.s("screen"))
        assertTrue(left.readerTabs().isEmpty())
        // Opened again it begins without the cover over it.
        assertFalse(closed.reduce("open:1").b("r.finished"))
    }
}
