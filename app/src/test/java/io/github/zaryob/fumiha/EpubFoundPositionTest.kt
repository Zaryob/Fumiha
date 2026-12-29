package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Test

class EpubFoundPositionTest {
    @Test
    fun aPlaceStaysInItsFileFromItsFirstPositionToItsLast() {
        assertEquals(4, positionAt(3..6, 0.0))
        assertEquals(6, positionAt(3..6, 0.5))
        assertEquals(7, positionAt(3..6, 1.0))
        assertEquals(1, positionAt(0..0, 0.9))
    }
}
