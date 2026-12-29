package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlin.test.Test
import kotlin.test.assertEquals

class ShownPagesTest {
    private val pages = initialCatalogState().withDocument(DocumentTimeline(4, emptyList(), emptyList()))
    /** Four chapters of 3, 1, 5 and 2 positions. */
    private val positions = pages.update("r.pos" to mapOf("starts" to listOf(1, 4, 5, 10), "total" to 11, "at" to 7, "marks" to mapOf("a" to 6)))

    @Test fun aBookOfPagesShowsItsPages() {
        val state = pages.update("r.page" to 3)
        assertEquals(4, state.shownPages)
        assertEquals(3, state.shownPage)
        assertEquals(2, state.shownPageOf(2))
        assertEquals(2, state.pageAtShown(2))
    }

    @Test fun theWayBackIsOfferedByThePageLeftWhileTurnsRemain() {
        val jumped = pages.update("r.page" to 3, "r.prev" to 1, "r.returnPage" to 1, "r.canReturn" to true, "r.returnOffer" to 2)
        assertEquals(1, jumped.returnOfferPage)
        assertEquals(null, jumped.update("r.returnOffer" to 0).returnOfferPage)
        assertEquals(null, jumped.update("r.canReturn" to false).returnOfferPage)
        // The page left has the number of the one shown, or none was kept: the offer is made without a number.
        assertEquals(0, jumped.update("r.returnPage" to 3).returnOfferPage)
        assertEquals(0, jumped.update("r.returnPage" to null).returnOfferPage)
    }

    @Test fun aBookOfChaptersShowsItsPositions() {
        assertEquals(11, positions.shownPages)
        assertEquals(7, positions.update("r.page" to 3).shownPage)
        // The place is still the last chapter's: the new one shows its first position.
        assertEquals(10, positions.update("r.page" to 4).shownPage)
        assertEquals(listOf(1, 4, 5, 10), (1..4).map(positions::shownPageOf))
        assertEquals(listOf(1, 1, 1, 2, 3, 3, 3, 3, 3, 4, 4), (1..11).map(positions::pageAtShown))
        assertEquals(6, positions.shownPageOf(ReaderResult("a", "", 3), "marks"))
        assertEquals(5, positions.shownPageOf(ReaderResult("b", "", 3), "marks"))
    }

    @Test fun aBookmarkIsPutOnThePlaceShown() {
        val page = pages.update("r.page" to 3).reduce("bm")
        assertEquals(listOf(3), page.ints("r.bms"))
        assertEquals(emptyList(), page.reduce("bm").ints("r.bms"))

        // Two of one chapter are two bookmarks.
        val inside = positions.update("r.page" to 3, "r.bms" to listOf(5)).reduce("bm")
        assertEquals(listOf(5, 7), inside.ints("r.bms"))
        assertEquals(listOf(7), inside.bookmarksHere)
        assertEquals(listOf(5), inside.reduce("bm").ints("r.bms"))
        // One further down the same screen is there too, until another place is shown.
        val screen = inside.update("r.bms" to listOf(5, 8), "r.pos.here" to listOf(8))
        assertEquals(listOf(8), screen.bookmarksHere)
        assertEquals(emptyList(), screen.update("r.page" to 4).bookmarksHere)
    }

    @Test fun aBookmarkOnTheSecondOfTwoFlowingPagesIsHereToo() {
        val open = pages.update("r.page" to 3, "r.bms" to listOf(4))
        // Where nothing says what else the screen holds, only its own number counts.
        assertEquals(emptyList(), open.bookmarksHere)
        val two = open.update("r.pos.page" to 3, "r.pos.here" to listOf(4), "r.pos.far" to listOf(4))
        assertEquals(listOf(4), two.bookmarksHere)
        assertEquals(emptyList(), two.reduce("bm").ints("r.bms"))
        // What was said of one page says nothing of the next.
        assertEquals(emptyList(), two.update("r.page" to 2).bookmarksHere)
        // With none on the screen the mark goes to where it begins.
        assertEquals(listOf(3), open.update("r.bms" to emptyList<Int>()).reduce("bm").ints("r.bms"))
    }

    @Test fun bothPagesOfASpreadAreBookmarkedTogether() {
        val book = DemoBook(1, "T", "A", "", 1, "", 0, emptyList(), 0.0, "", 0, 0, 10, fixed = true)
        val spread = pages.withCatalog(listOf(book), CatalogView())
            .update("r.book" to 1, "r.landscape" to true, "r.pdf.spread" to true, "r.page" to 3)
        // A bookmark on the page standing beside the one shown is one the button marks.
        val right = spread.update("r.bms" to listOf(4))
        assertEquals(listOf(4), right.bookmarksHere)
        // With none here a tap puts one on the page shown, the left one.
        assertEquals(listOf(3), spread.reduce("bm").ints("r.bms"))
        // With one or both here a tap takes them both off.
        assertEquals(emptyList(), right.reduce("bm").ints("r.bms"))
        assertEquals(emptyList(), spread.update("r.bms" to listOf(3, 4)).reduce("bm").ints("r.bms"))
    }
}
