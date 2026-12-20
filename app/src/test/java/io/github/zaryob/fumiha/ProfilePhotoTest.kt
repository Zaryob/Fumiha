package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfilePhotoTest {

    @Test
    fun aLandscapeImageIsSquaredInTheMiddle() {
        assertEquals(SquareCrop(50, 0, 100), centerSquare(200, 100))
    }

    @Test
    fun aPortraitImageIsSquaredInTheMiddle() {
        assertEquals(SquareCrop(0, 50, 100), centerSquare(100, 200))
    }

    @Test
    fun anOddRemainderGoesToTheRightAndBottom() {
        assertEquals(SquareCrop(0, 0, 51), centerSquare(51, 52))
        assertEquals(SquareCrop(1, 0, 51), centerSquare(53, 51))
    }

    @Test
    fun aSquareImageKeepsAllOfItself() {
        assertEquals(SquareCrop(0, 0, 64), centerSquare(64, 64))
    }

    @Test
    fun anEmptyImageHasNoSquare() {
        assertNull(centerSquare(0, 120))
        assertNull(centerSquare(120, 0))
        assertNull(centerSquare(-1, 5))
    }
}
