package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneSideReaderTest {
    @Test
    fun theLineUnderThePageIsAsLongAsWhatIsRead() {
        assertEquals(0.25f, readFraction(3, 12))
        assertEquals(1f, readFraction(12, 12))
        // A page past the last one known, and a book not laid out yet, draw nothing out of place.
        assertEquals(1f, readFraction(13, 12))
        assertEquals(0f, readFraction(1, 0))
    }

    @Test
    fun theFirstColumnOfChaptersTakesTheOddOne() {
        assertEquals(2, sideRows(4))
        assertEquals(3, sideRows(5))
        assertEquals(1, sideRows(1))
        assertEquals(1, sideRows(0))
    }
}
