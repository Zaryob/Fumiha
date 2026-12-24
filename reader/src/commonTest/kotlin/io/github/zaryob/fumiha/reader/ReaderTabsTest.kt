package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class ReaderTabsTest {
    private val tabs = listOf(0f to 200, 200f to 100, 300f to 100, 400f to 100)

    @Test
    fun theArrowsCountTheBooksOutOfSight() {
        assertEquals(0 to 0, hiddenTabs(tabs, scrolled = 0, room = 500))
        assertEquals(0 to 2, hiddenTabs(tabs, scrolled = 0, room = 300))
        assertEquals(1 to 0, hiddenTabs(tabs, scrolled = 200, room = 300))
        assertEquals(1 to 1, hiddenTabs(tabs, scrolled = 150, room = 250))
    }

    @Test
    fun aRowNotYetLaidOutHidesNothing() {
        assertEquals(0 to 0, hiddenTabs(tabs, scrolled = 0, room = 0))
        assertEquals(0 to 0, hiddenTabs(emptyList(), scrolled = 0, room = 300))
    }
}
