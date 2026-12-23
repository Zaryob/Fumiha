package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MenuOverPagesTest {
    @Test
    fun theSheetKeepsTheBarsHeightFreeOnLargeScreensOnly() {
        assertEquals(MenuTopBarHeight, sheetBand(smallScreen = false, underTopBar = true))
        assertEquals(0.dp, sheetBand(smallScreen = true, underTopBar = true))
        // The lower of two pages is never under the bar and keeps its room.
        assertEquals(0.dp, sheetBand(smallScreen = false, underTopBar = false))
    }

    @Test
    fun onlyTheUpperOfTwoStackedPagesReachesTheTop() {
        for (inBookPlace in listOf(true, false)) for (bookFirst in listOf(true, false)) {
            assertTrue(paneReachesTop(stacked = false, bookFirst = bookFirst, inBookPlace = inBookPlace))
        }
        assertTrue(paneReachesTop(stacked = true, bookFirst = true, inBookPlace = true))
        assertFalse(paneReachesTop(stacked = true, bookFirst = true, inBookPlace = false))
        assertTrue(paneReachesTop(stacked = true, bookFirst = false, inBookPlace = false))
        assertFalse(paneReachesTop(stacked = true, bookFirst = false, inBookPlace = true))
    }

    @Test
    fun thePenButtonStandsClearOfTheMenu() {
        // Its own place is free: it stays there.
        assertEquals(800, penButtonOverMenu(rest = 800, height = 150, top = 120, panelTop = 1500))
        // Under the panel, it stands on the panel's edge; under the bar, just below the bar.
        assertEquals(1350, penButtonOverMenu(rest = 1900, height = 150, top = 120, panelTop = 1500))
        assertEquals(120, penButtonOverMenu(rest = 0, height = 150, top = 120, panelTop = 1500))
        // A menu that leaves no room for it leaves it out.
        assertNull(penButtonOverMenu(rest = 800, height = 150, top = 120, panelTop = 200))
    }
}
