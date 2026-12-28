package io.github.zaryob.fumiha.library

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookClosingTest {
    private val reading = BookSpot(7, "reader")

    @Test
    fun aBookClosesOnTheWayToTheScreensThatShowBooks() {
        for (screen in listOf("library", "search", "stats", "profile")) assertTrue(bookCloses(reading, BookSpot(null, screen)), screen)
    }

    @Test
    fun noCoverClosesOnTheWayToANotebookAnotherBookOrAPageOverThisOne() {
        assertFalse(bookCloses(reading, BookSpot(null, "notes")))
        assertFalse(bookCloses(reading, BookSpot(8, "reader")))
        assertFalse(bookCloses(reading, BookSpot(null, "zones")))
        assertFalse(bookCloses(reading, BookSpot(null, "settings")))
        assertFalse(bookCloses(reading, BookSpot(null, "stats", overBook = true)))
        // A book that did not open has no page to close.
        assertFalse(bookCloses(BookSpot(null, "reader"), BookSpot(null, "library")))
        assertFalse(bookCloses(BookSpot(null, "search"), BookSpot(null, "library")))
    }

    @Test
    fun theCoverEndsShutInItsPlace() {
        assertEquals(600, BOOK_CLOSING_MS)
        for (wide in listOf(false, true)) {
            val first = bookClosingAt(0f, wide, lands = true)
            assertEquals(1f, first.grown)
            assertEquals(1f, first.turned)
            assertEquals(wide, first.down)
            val last = bookClosingAt(1f, wide, lands = true)
            assertEquals(0f, last.grown)
            assertEquals(0f, last.turned)
            assertEquals(1f, last.shown)
            assertFalse(last.down)
        }
    }

    @Test
    fun onAWideScreenTheInsideOfTheCoverComesBackBeforeItLifts() {
        assertEquals(0f, bookClosingAt(0f, wide = true, lands = true).lining)
        val lifts = bookClosingAt(0.1f, wide = true, lands = true)
        assertEquals(1f, lifts.lining)
        assertEquals(1f, lifts.turned)
        assertEquals(1f, lifts.grown)
    }

    @Test
    fun aCoverWithNoPlaceToGoShutsWhereItIsAndThenFades() {
        for (gone in listOf(0f, 0.3f, 0.75f, 1f)) assertEquals(1f, bookClosingAt(gone, wide = false, lands = false).grown)
        val shut = bookClosingAt(0.75f, wide = false, lands = false)
        assertEquals(0f, shut.turned)
        assertEquals(1f, shut.shown)
        assertEquals(0f, bookClosingAt(1f, wide = false, lands = false).shown)
    }

    @Test
    fun aPlaceIsLookedForUntilTheCoverLeavesThePageAndKeptFromThenOn() {
        val place = Rect(10f, 20f, 110f, 160f)
        var seen: Rect? = null
        val landing = CoverLanding { seen }
        assertNull(landing.at(chosen = false))
        seen = place
        assertEquals(place, landing.at(chosen = false))
        seen = null
        assertEquals(place, landing.at(chosen = true))
        // One that comes only after the cover has set out is too late.
        val late = CoverLanding { seen }
        assertNull(late.at(chosen = true))
        seen = place
        assertNull(late.at(chosen = true))
    }
}
