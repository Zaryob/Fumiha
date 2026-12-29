package io.github.zaryob.fumiha.library

import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TabletHomeTest {
    @Test
    fun threeOpenBooksLeaveTheBookItsDrawnWidth() {
        // The band of an upright tablet 862.6 dp wide, less 24.1 dp at each side.
        val inner = 814.4.dp
        assertEquals(3, openBooksShown(inner, open = 4, notebook = true))
        assertTrue(abs(openBooksWidth(3).value - 179.3f) < 0.1f)
        assertTrue(abs(heroBookWidth(inner, 3, notebook = true).value - 322.7f) < 0.5f)
    }

    @Test
    fun fewerOpenBooksAreShownWhereTheBandIsNarrow() {
        assertEquals(0, openBooksShown(552.dp, open = 3, notebook = true))
        assertEquals(2, openBooksShown(640.dp, open = 3, notebook = true))
        assertEquals(3, openBooksShown(552.dp, open = 3, notebook = false))
        assertEquals(0, openBooksShown(814.4.dp, open = 0, notebook = true))
    }

    @Test
    fun oneOpenBookKeepsTheRoomOfTwo() {
        assertEquals(openBooksWidth(2), openBooksWidth(1))
        assertEquals(1, openBooksShown(814.4.dp, open = 1, notebook = true))
    }
}
