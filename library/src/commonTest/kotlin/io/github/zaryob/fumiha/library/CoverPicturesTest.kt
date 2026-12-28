package io.github.zaryob.fumiha.library

import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which covers stay at hand for when the library is shown again. */
class CoverPicturesTest {
    private fun kept(limit: Long) = KeptByBook<String>(limit) { it.length.toLong() }

    @Test fun theOneUsedLongestAgoGivesWay() {
        val kept = kept(6)
        kept[1] = "aa"
        kept[2] = "bb"
        kept[3] = "cc"
        assertEquals("aa", kept[1])
        kept[4] = "dd"
        assertNull(kept[2])
        assertEquals(listOf("aa", "cc", "dd"), listOf(kept[1], kept[3], kept[4]))
    }

    @Test fun aNewPictureTakesThePlaceOfTheOld() {
        val kept = kept(6)
        kept[1] = "aaaa"
        kept[1] = "bbbb"
        kept[2] = "cc"
        assertEquals("bbbb", kept[1])
        assertEquals("cc", kept[2])
    }

    @Test fun whatIsTakenOutLeavesItsRoom() {
        val kept = kept(4)
        kept[1] = "aaaa"
        kept.remove(1)
        assertNull(kept[1])
        kept[2] = "bbbb"
        assertEquals("bbbb", kept[2])
    }

    @Test fun onePictureTooLargeDoesNotDriveOutTheOthers() {
        val kept = kept(4)
        kept[1] = "aa"
        kept[2] = "bbbbbb"
        assertEquals("aa", kept[1])
        assertNull(kept[2])
    }

    @Test fun aLargeCoverIsKeptSmallInItsOwnShape() {
        assertEquals(IntSize(427, 640), fitted(1600, 2400, 640))
        assertEquals(IntSize(300, 420), fitted(300, 420, 640))
        assertEquals(IntSize(640, 1), fitted(4000, 2, 640))
    }
}
