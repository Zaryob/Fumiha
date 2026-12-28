package io.github.zaryob.fumiha.library

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.github.zaryob.fumiha.state.DemoBook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class BookOpeningTest {
    private fun book(id: Int) = DemoBook(id, "Kitap", "Yazar", "EPUB", 0, "", 0, emptyList(), 1.0, "", 0, 0, 10, false)

    private fun opening(id: Int, began: TimeSource.Monotonic.ValueTimeMark) = BookOpening.Opening(
        book = book(id),
        from = Rect.Zero,
        ground = null,
        picture = null,
        color = false,
        images = null,
        waitsForPage = true,
        began = began,
    )

    @Test
    fun aPageShownAfterTheCoverStartsCounts() {
        val opening = opening(7, TimeSource.Monotonic.markNow())
        BookOpening.pageShown(7)
        assertTrue(BookOpening.firstPageShown(opening))
    }

    @Test
    fun aPageShownJustBeforeTheCoverStartsCounts() {
        // The reader can report its first page before the library dispatches the open action.
        BookOpening.pageShown(7)
        val opening = opening(7, TimeSource.Monotonic.markNow())
        assertTrue(BookOpening.firstPageShown(opening))
    }

    @Test
    fun anotherBooksPageDoesNotEndTheWait() {
        BookOpening.pageShown(8)
        val opening = opening(7, TimeSource.Monotonic.markNow())
        assertFalse(BookOpening.firstPageShown(opening))
    }

    @Test
    fun aPageFromAClosedSessionDoesNotEndTheWait() {
        BookOpening.pageShown(7)
        // The page belonged to a reading session that has since closed, so the new cover must wait.
        val start = TimeSource.Monotonic.markNow()
        // Spin until the grace window has passed.
        while (start.elapsedNow().inWholeMilliseconds <= 300L) { }
        val opening = opening(7, TimeSource.Monotonic.markNow())
        assertFalse(BookOpening.firstPageShown(opening))
    }

    /** When the cover turns, touched at 0 and off its place [late] ms after, its page there from [ready] on. */
    private fun turnsAt(ready: Long?, late: Long = 0): Long =
        (late..5000L).first { coverMayTurn(it - late, it, pageReady = ready != null && it >= ready) }

    @Test
    fun aPageReadyEarlyLetsTheCoverTurnWhileItGrows() {
        assertEquals(TURN_FROM_MS.toLong(), turnsAt(ready = 20))
        assertEquals(OPENING_MS, TURN_FROM_MS + TURN_MS)
    }

    @Test
    fun theOpeningIsLongEnoughToSeeAndMostOfItIsTheTurn() {
        assertEquals(1000, OPENING_MS)
        assertEquals(800, GROW_MS)
        assertEquals(780, TURN_MS)
        // What the cover turns through after it has stopped growing.
        assertEquals(200, OPENING_MS - GROW_MS)
    }

    @Test
    fun aPageReadyLateKeepsTheCoverShutUntilThen() {
        assertEquals(900L, turnsAt(ready = 900))
    }

    @Test
    fun aPageThatNeverComesKeepsTheCoverShutNoLongerThanTheLimit() {
        assertEquals(PAGE_WAIT_MS, turnsAt(ready = null))
        // The limit counts from the touch, however late the cover left its place.
        assertEquals(PAGE_WAIT_MS, turnsAt(ready = null, late = 400))
    }

    private val from = Rect(Offset(20f, 100f), Size(50f, 70f))

    @Test
    fun theCoverLeavesFromItsPlaceAndEndsPastTheEdgeOfAnUprightScreen() {
        val window = Size(400f, 800f)
        val first = coverFlight(from, window, 0f, 0f, 0f)
        assertEquals(from, first.cover)
        assertEquals(0f, first.degrees)
        val last = coverFlight(from, window, 1f, 1f, 0f)
        assertEquals(Rect(Offset.Zero, window), last.cover)
        assertEquals(last.cover, last.page)
        assertTrue(last.degrees > 90f)
    }

    @Test
    fun onAWideScreenTheCoverOpensFromTheMiddleAndItsInsideIsGoneAtTheEnd() {
        val window = Size(1200f, 800f)
        val shut = coverFlight(from, window, 1f, 0f, 0f)
        assertEquals(Rect(600f, 0f, 1200f, 800f), shut.cover)
        // The left page is not seen before the cover lies on it.
        assertEquals(shut.cover, coverFlight(from, window, 1f, 0.5f, 0f).page)
        assertEquals(Rect(0f, 0f, 600f, 800f), coverFlight(from, window, 1f, 0f, 1f).cover)
        val last = coverFlight(from, window, 1f, 1f, 0f)
        assertEquals(Rect(Offset.Zero, window), last.page)
        assertEquals(180f, last.degrees)
        assertEquals(0f, last.lining)
    }
}
