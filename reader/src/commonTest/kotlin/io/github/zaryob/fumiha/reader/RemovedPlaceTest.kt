package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemovedPlaceTest {
    @Test fun aBookmarkTakenOutOfTheListIsNamedByItsChapter() {
        assertEquals("Letter", RemovedPlace("Letter", listOf(2, 9)).chapterFor(listOf(2, 9)))
    }

    @Test fun theNameIsNotPutToAnotherBookmark() {
        // It came back, or one more was deleted from the page itself.
        assertNull(RemovedPlace("Letter", listOf(2, 9)).chapterFor(listOf(2, 5, 9)))
        assertNull(RemovedPlace("Letter", listOf(2, 9)).chapterFor(listOf(2)))
    }

    @Test fun aChapterWithoutANameSaysNothing() {
        assertNull(RemovedPlace("", listOf(2)).chapterFor(listOf(2)))
    }
}
