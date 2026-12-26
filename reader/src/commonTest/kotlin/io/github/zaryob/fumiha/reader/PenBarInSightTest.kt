package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PenBarInSightTest {
    // Five cells of 50 with a gap of 2 between them: they begin at 0, 52, 104, 156 and 208.
    private val ends = listOf(50, 102, 154, 206, 258)

    private fun at(cell: Int, now: Int) = barScrollFor(ends, cell, now, room = 110, gap = 2)

    @Test
    fun aCellInSightLeavesTheBarWhereItIs() {
        assertNull(at(1, now = 0))
        assertNull(at(-1, now = 0))
        assertNull(at(9, now = 0))
        assertNull(barScrollFor(ends, 3, 0, room = 0, gap = 2))
    }

    @Test
    fun aCellPastTheEndComesInWholeWithTheBarStartingOnACell() {
        assertEquals(104, at(3, now = 0))
        assertEquals(156, at(4, now = 0))
    }

    @Test
    fun aCellBeforeTheStartBecomesTheFirst() {
        assertEquals(52, at(1, now = 80))
        assertEquals(0, at(0, now = 20))
    }
}

class PenBarRoomTest {
    @Test
    fun aNarrowPhoneKeepsOnePenTheEraserAndUndo() {
        assertEquals(3, frequentCellsThatFit(androidx.compose.ui.unit.Dp(344f), pinned = 3))
        assertEquals(4, frequentCellsThatFit(androidx.compose.ui.unit.Dp(344f), pinned = 2))
    }

    @Test
    fun aWiderOneHasAllFive() {
        assertEquals(5, frequentCellsThatFit(androidx.compose.ui.unit.Dp(440f), pinned = 3))
        assertEquals(5, frequentCellsThatFit(androidx.compose.ui.unit.Dp(900f), pinned = 3))
    }
}
