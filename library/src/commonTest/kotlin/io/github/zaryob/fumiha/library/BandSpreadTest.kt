package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.state.DemoBook
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When the band of the book being read spreads out over the one before it, and how far. */
class BandSpreadTest {
    private fun book(id: Int, p: Int = 10) = DemoBook(
        id = id, t = "Book $id", a = "Author", f = "EPUB", p = p, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
        last = 0, added = 1, pages = 10, fixed = false, openedAt = 5,
    )

    private val all: (Int) -> Boolean = { true }

    @Test fun anotherBookSpreadsOverTheOneThatWasShown() {
        val shown = BandShown(listOf(book(1)))
        assertEquals(shown, bandLeaving(shown, 2, all))
    }

    @Test fun theFirstBandAndTheSameBookAreSimplyThere() {
        assertNull(bandLeaving(null, 1, all))
        assertNull(bandLeaving(BandShown(emptyList()), 1, all))
        assertNull(bandLeaving(BandShown(listOf(book(1, p = 10))), 1, all))
        assertNull(bandLeaving(BandShown(listOf(book(1))), null, all))
    }

    @Test fun aBookOpenedFromTheFrontOfTheStripWasShownAlready() {
        val shown = BandShown(listOf(book(1), book(2)), front = 1)
        assertNull(bandLeaving(shown, 2, all))
        assertEquals(shown, bandLeaving(shown, 3, all))
    }

    @Test fun turningTheStripIsNotAnotherBookReadLast() {
        assertNull(bandLeaving(BandShown(listOf(book(1), book(2)), front = 1), 1, all))
    }

    @Test fun aBookThatIsGoneLeavesNothingToSpreadOver() {
        assertNull(bandLeaving(BandShown(listOf(book(1))), 2) { it != 1 })
    }

    @Test fun theSpreadBeginsAtTheCoverAndEndsPastEveryCorner() {
        assertEquals(70f, spreadReach(70f, 390f, 186f, 0f))
        val whole = spreadReach(70f, 390f, 186f, 1f)
        assertTrue(whole >= hypot(390f - 72f, 186f - 93f))
        assertEquals(hypot(390f, 186f), whole)
    }
}
