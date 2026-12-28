package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneOpenBooksTest {
    private fun step(front: Int, moved: Float, rightToLeft: Boolean = false) = stripStep(front, 4, moved, 32f, rightToLeft)

    @Test
    fun aStrokeBringsTheNextBookOrTheOneBefore() {
        assertEquals(1, step(0, -80f))
        assertEquals(1, step(2, 80f))
    }

    @Test
    fun aShortStrokeLeavesTheStripAsItIs() {
        assertEquals(1, step(1, -31f))
        assertEquals(1, step(1, 31f))
    }

    @Test
    fun theStripEndsAtItsFirstAndLastBook() {
        assertEquals(0, step(0, 80f))
        assertEquals(3, step(3, -80f))
    }

    @Test
    fun aRightToLeftStripRunsTheOtherWay() {
        assertEquals(2, step(1, 80f, rightToLeft = true))
        assertEquals(0, step(1, -80f, rightToLeft = true))
    }
}
