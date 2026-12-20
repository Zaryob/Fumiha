package io.github.zaryob.fumiha.prototype.library

import androidx.compose.ui.geometry.Rect
import io.github.zaryob.fumiha.prototype.data.DemoBook
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class BookOpeningTest {
    private fun book(id: Int) = DemoBook(id, "Kitap", "Yazar", "EPUB", 0, "", 0, emptyList(), 1.0, "", 0, 0, 10, false)

    private fun opening(id: Int, began: TimeSource.Monotonic.ValueTimeMark) = BookOpening.Opening(
        book = book(id),
        from = Rect.Zero,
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
}
