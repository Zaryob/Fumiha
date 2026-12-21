package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChapterScreensTest {
    @Test
    fun aFlowingChapterIsCountedByTheScreensThePersonTurns() {
        // A chapter laid out in one screen while the book counts three positions in it: the row
        // says (1/1), because that is the one screen the person turns.
        assertEquals(1 to 1, chapterScreensOf(parts = 1, part = 1, page = 1, chapterStart = 1, chapterEnd = 3, flowing = true))
        assertEquals(2 to 3, chapterScreensOf(parts = 3, part = 2, page = 4, chapterStart = 4, chapterEnd = 9, flowing = true))
    }

    @Test
    fun aFlowingChapterWithNoScreensYetShowsNoCount() {
        assertNull(chapterScreensOf(parts = 0, part = 0, page = 1, chapterStart = 1, chapterEnd = 3, flowing = true))
    }

    @Test
    fun aPagedBookIsCountedByItsPages() {
        assertEquals(2 to 5, chapterScreensOf(parts = 0, part = 0, page = 6, chapterStart = 5, chapterEnd = 9, flowing = false))
    }
}
