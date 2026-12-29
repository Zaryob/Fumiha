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

    @Test
    fun whatWasChosenIsSaidInARow() {
        val and = "%1\$s ve %2\$s"
        val comma = "%1\$s, %2\$s"
        assertEquals("", namedInARow(emptyList(), and, comma))
        assertEquals("“Bitti”", namedInARow(listOf("“Bitti”"), and, comma))
        assertEquals("“Bitti” ve “PDF”", namedInARow(listOf("“Bitti”", "“PDF”"), and, comma))
        assertEquals("“Bitti”, “PDF” ve “Deniz”", namedInARow(listOf("“Bitti”", "“PDF”", "“Deniz”"), and, comma))
    }

    @Test
    fun anEmptyLibrarysWordsStandAboveTheMiddle() {
        assertEquals(336, emptyStateTop(room = 1000, height = 200, lift = 64))
        // A low room has them at its head, not above it.
        assertEquals(0, emptyStateTop(room = 300, height = 200, lift = 64))
    }
}
