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
}
