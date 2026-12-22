package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.state.initialCatalogState
import io.github.zaryob.fumiha.state.pdfSpread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BesideReaderTest {
    private fun book(id: Int, title: String, format: String, opened: Long, author: String = "") = DemoBook(
        id = id, t = title, a = author, f = format, p = 0, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
        last = 0, added = id, pages = 10, fixed = format == "PDF", openedAt = opened,
    )

    private val library = listOf(
        book(1, "Sisli Liman", "EPUB", opened = 300, author = "Kerem Yalçın"),
        book(2, "Gelgit ve Fenerler", "PDF", opened = 500),
        book(3, "Bahçedeki Saat", "TXT", opened = 0),
        book(4, "Göçmen Kuşların Yolu", "EPUB", opened = 400, author = "Deniz Arat"),
    )

    @Test fun everyFormatStandsBesideAnyBookTheOneReadLastFirst() {
        val listed = besideCandidates(library, own = 1, query = "")
        assertEquals(listOf(2, 4, 3), listed.map { it.id })
    }

    @Test fun theListIsSearchedByTitleAndByAuthor() {
        assertEquals(listOf(4), besideCandidates(library, own = 1, query = "göçmen").map { it.id })
        assertEquals(listOf(4), besideCandidates(library, own = 1, query = " deniz ").map { it.id })
        assertEquals(emptyList(), besideCandidates(library, own = 1, query = "yok böyle kitap"))
        // The book being read is never offered beside itself, whatever is typed.
        assertEquals(emptyList(), besideCandidates(library, own = 1, query = "sisli"))
    }

    @Test fun whatStandsBesideWhatIsTheFirstReadersToKeep() {
        for (action in listOf("split:text", "split:translate", "compare:same", "compare:choose", "compare:7", "compare:close",
            "set:r.splitRatio:40", "set:r.splitStyle:v", "tog:r.splitSwap", "set:r.split:null")) {
            assertTrue(isBesideFrameAction(action), action)
        }
        // What is done to a book goes to that book's own reader.
        for (action in listOf("turn:1", "zone:4", "set:r.f.size:21", "splittext:abc", "compareTurn:1", "panel:split", "tts",
            "set:r.menu:false", "undo")) {
            assertFalse(isBesideFrameAction(action), action)
        }
    }

    @Test fun choosingSomethingElseBesideTakesTheSecondReadersPlace() {
        for (action in listOf("split:text", "compare:same", "compare:choose", "compare:close", "compare:3", "set:r.split:null")) {
            assertTrue(besideFrameActionEnds(action), action)
        }
        for (action in listOf("set:r.splitRatio:30", "set:r.splitStyle:h", "tog:r.splitSwap")) {
            assertFalse(besideFrameActionEnds(action), action)
        }
    }

    @Test fun theSecondReaderIsDrawnFromItsOwnBookWithTheLayoutOfTheFirst() {
        val first = initialCatalogState().update(
            "r.book" to 1, "r.page" to 4, "r.split" to "doc", "r.splitStyle" to "v", "r.splitSwap" to true, "r.splitRatio" to "40",
            "r.compare" to mapOf("reader" to true, "book" to 2, "title" to "Gelgit ve Fenerler"),
        )
        val second = initialCatalogState().update("r.book" to 2, "r.page" to 37, "r.f.size" to 23.0)
        val shown = besideFrontView(second, first, title = "Sisli Liman", place = "4 / 12")

        // Its own book, place and look.
        assertEquals(2, shown.i("r.book"))
        assertEquals(37, shown.i("r.page"))
        assertEquals(23.0, shown.n("r.f.size"))
        // The first reader's layout, and the first book named as the one beside.
        assertEquals("v", shown.s("r.splitStyle"))
        assertTrue(shown.b("r.splitSwap"))
        assertEquals("40", shown.s("r.splitRatio"))
        assertEquals("Sisli Liman", shown.s("r.compare.title"))
        assertEquals("4 / 12", shown.s("r.compare.place"))
        assertTrue(shown.besideReader())
        assertTrue(shown.readsBeside())
        // The first reader's own view is the one in the book's place.
        assertTrue(first.besideReader())
        assertFalse(first.readsBeside())
        // Two readers are never one book shown twice: no single line runs under both.
        assertFalse(shown.sideSameBook())
        assertFalse(first.sideAcross())
        assertFalse(first.sideHasPages())
    }

    @Test fun oneBookIsNeverOpenInBothReaders() {
        assertTrue(heldByOtherReader("kitap-a", other = "kitap-a"))
        assertFalse(heldByOtherReader("kitap-a", other = "kitap-b"))
        // A reader with no book open, or none beside, holds nothing.
        assertFalse(heldByOtherReader("kitap-a", other = null))
        assertFalse(heldByOtherReader("", other = ""))
    }

    @Test fun closingTheSecondColumnGoesBackToWhatTheColumnsWere() {
        assertEquals("auto", columnsAfterSpread(before = "auto", autoIsTwo = false))
        assertEquals("1", columnsAfterSpread(before = "1", autoIsTwo = false))
        // "Automatic" that lays two columns in this view would leave the second page standing.
        assertEquals("1", columnsAfterSpread(before = "auto", autoIsTwo = true))
        // Nothing remembered: the book was opened with two columns already set.
        assertEquals("1", columnsAfterSpread(before = null, autoIsTwo = false))
    }

    @Test fun twoPagesOfOneBookAreOneThingOnlyWhileTheyTurnTogether() {
        val together = initialCatalogState().update(
            "r.book" to 2, "r.page" to 3, "r.split" to "doc",
            "r.compare" to mapOf("book" to 2, "page" to 4, "total" to 6, "linked" to true),
        )
        assertTrue(together.sideSameBook())
        assertTrue(together.sideAcross())
        val apart = together.update("r.compare.linked" to false)
        assertTrue(apart.sideSameBook())
        assertFalse(apart.sideAcross())
    }

    @Test fun aBookKeptAsFacingPagesShowsThemLyingAcrossAsItAlwaysDid() {
        val base = initialCatalogState()
        // "r.pdf.spread" is the value the old facing-pages setting saved; "This book" now sets it.
        val kept = base.withCatalog(library, checkNotNull(base.catalog))
            .withDocument(DocumentTimeline(pages = 6, chapters = emptyList(), passages = emptyList()))
            .update("r.book" to 2, "r.page" to 1, "r.pdf.spread" to true, "r.pdf.zoom" to "fit", "r.landscape" to true)
        assertTrue(kept.pdfSpread())
        assertFalse(kept.update("r.landscape" to false).pdfSpread())
        assertFalse(kept.update("r.pdf.spread" to false).pdfSpread())
        // The pen, a page not shown whole or something beside the page take the facing page away, as before.
        assertFalse(kept.update("r.pen.on" to true).pdfSpread())
        assertFalse(kept.update("r.pdf.layout" to "columns").pdfSpread())
        assertFalse(kept.update("r.split" to "text").pdfSpread())
        // A book laid out for the page has its two columns instead.
        assertFalse(kept.update("r.book" to 1).pdfSpread())
    }
}
