package io.github.zaryob.fumiha.library

import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How the birds come into the empty library, and when they come again. */
class EmptyLibraryBirdsTest {
    @Test fun everyBirdIsInItsPlaceAndStillAtTheEnd() {
        for (count in listOf(1, 6, 9)) for (index in 0 until count) {
            assertEquals(0f, birdFlown(0f, index, count))
            assertEquals(1f, birdFlown(1f, index, count))
            assertEquals(0f, wingBeat(1f, index))
        }
        assertEquals(1f, sunBelow(0f))
        assertEquals(0f, sunBelow(1f))
    }

    @Test fun theBirdsSetOutOneAfterAnother() {
        val flown = (0 until 9).map { birdFlown(0.2f, it, 9) }
        assertEquals(flown.sortedDescending(), flown)
        assertTrue(flown.first() > flown.last())
    }

    @Test fun theWingsBeatOnTheWay() {
        assertTrue((1..20).any { abs(wingBeat(it / 40f, 0)) > 0.5f })
    }

    @Test fun aSheetOrTheReadingOfTheLibraryDoesNotBringTheBirdsAnew() {
        assertFalse(leftEmptyLibrary("library", held = false, sources = false))
    }

    @Test fun anotherScreenABookOrAFolderDoes() {
        assertTrue(leftEmptyLibrary("notes", held = false, sources = false))
        assertTrue(leftEmptyLibrary("library", held = true, sources = false))
        assertTrue(leftEmptyLibrary("library", held = false, sources = true))
    }

    @Test fun theTabletsPictureGivesWayWhereTheWordsNeedTheRoom() {
        assertNotNull(tabletSkyHeight(740.dp, 300.dp))
        assertNotNull(tabletSkyHeight(1200.dp, 300.dp))
        assertNull(tabletSkyHeight(480.dp, 300.dp))
        assertNull(tabletSkyHeight(740.dp, 600.dp))
    }
}
