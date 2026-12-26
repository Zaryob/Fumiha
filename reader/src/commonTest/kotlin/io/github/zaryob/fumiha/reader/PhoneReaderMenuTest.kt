package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneReaderMenuTest {
    // The library's button is 90 wide with its word and the bookmark's 80; the other words take 150; an icon alone is 48.
    private fun step(available: Float) = phoneActionRowStep(available, library = 90f, bookmark = 80f, words = 150f, icon = 48f)

    @Test fun everyWordStaysWhereTheRowHoldsThem() {
        assertEquals(0, step(320f))
        assertEquals(0, step(400f))
    }

    @Test fun theWayBackLosesItsWordFirst() {
        assertEquals(1, step(319f))
        assertEquals(1, step(278f))
    }

    @Test fun theBookmarkLosesItsWordNext() {
        assertEquals(2, step(277f))
        assertEquals(2, step(246f))
    }

    @Test fun onlyIconsAreLeftWhereNoWordFits() {
        assertEquals(3, step(245f))
    }
}
