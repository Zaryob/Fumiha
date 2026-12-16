package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingPaceTest {
    private val minute = 60_000L

    @Test fun paceWaitsForEnoughReading() {
        assertNull(bookReadingMillis(4 * minute, 50, 100))
        assertNull(bookReadingMillis(30 * minute, 1, 100))
        assertNull(bookReadingMillis(30 * minute, 0, 100))
        assertNull(bookReadingMillis(30 * minute, 10, 0))
    }

    @Test fun paceScalesTimeSpentToTheWholeBook() {
        assertEquals(300 * minute, bookReadingMillis(30 * minute, 10, 100))
        // Coverage never counts for more than the book holds.
        assertEquals(30 * minute, bookReadingMillis(30 * minute, 140, 100))
        // Hundreds of hours for one book is a tablet left open, not a pace.
        assertNull(bookReadingMillis(6_000 * minute, 2, 100))
    }

    @Test fun coverageCountsTheSlotsBetweenScreens() {
        // A PDF read page by page: every slot is its own page.
        assertEquals(5, coveredSlots(intArrayOf(0, 1, 2, 3, 4), 100))
        // A reflowed book whose screens are three or four slots apart: 0..13, and the last screen's own step.
        assertEquals(16, coveredSlots(intArrayOf(0, 3, 7, 10, 13), 1_000))
        // A jump ahead is not reading: the gap counts for one screen, not for its length.
        assertEquals(15, coveredSlots(intArrayOf(0, 3, 6, 500, 503), 1_000))
        assertEquals(1, coveredSlots(intArrayOf(7), 1_000))
        assertEquals(0, coveredSlots(intArrayOf(), 1_000))
        assertEquals(3, coveredSlots(intArrayOf(0, 400, 800), 3))
    }

    @Test fun timeLeftOnTheLibraryRowComesFromProgress() {
        assertEquals(225, minutesLeftAt(300 * minute, 25))
        assertEquals(0, minutesLeftAt(300 * minute, 100))
    }

    @Test fun timeLeftFollowsThePageAndTheChapter() {
        val timeline = DocumentTimeline(100, listOf(DocumentChapter("One", 1), DocumentChapter("Two", 41)), emptyList())
        fun at(page: Int, pace: Long?): UiState {
            val data = mapOf("screen" to "reader", "r" to mapOf("page" to page, "paceMs" to pace))
            return UiState(data, Fixture(data, emptyList(), emptyList(), emptyList(), timeline), emptyList())
        }
        // 100 minutes for 100 pages: a minute a page, half of the page in view still to read.
        val reading = at(31, 100 * minute)
        assertEquals(70, reading.minutesLeftInBook())
        assertEquals(10, reading.minutesLeftInChapter())
        assertEquals(60, at(41, 100 * minute).minutesLeftInChapter())
        assertEquals(1, at(100, 100 * minute).minutesLeftInBook())
        assertEquals(20, reading.minutesLeftInBook(page = 81))
        assertNull(at(31, null).minutesLeftInBook())
        assertNull(at(31, null).minutesLeftInChapter())
    }

    @Test fun anUnreadBookIsEstimatedAtTheUsualPaceAndLeansTowardsTheReadersOwn() {
        val page = PAGE_READING_MILLIS
        assertEquals(page * 168, estimatedBookMillis(0, 0.0, 168, page))
        // Thirty pages at half the usual time: most of the way to the reader's own pace.
        val quick = estimatedBookMillis(page * 15, 30.0, 168, page)!!
        assertTrue(quick < page * 168 * 6 / 10 && quick > page * 168 / 2)
        // One page left open for five hours does not make the book take a month.
        assertTrue(estimatedBookMillis(5 * 3_600_000L, 1.0, 168, page)!! < page * 168 * 3 / 2)
        assertEquals(null, estimatedBookMillis(0, 0.0, 0, page))
    }
}
