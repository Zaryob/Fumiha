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

    @Test fun aStepRowShowsAsManyDecimalsAsItsStepHas() {
        assertEquals("19", stepValueText(19.0, 1.0))
        assertEquals("24", stepValueText(24.0, 4.0))
        assertEquals("1.55", stepValueText(1.55, .05))
        assertEquals("1,30", stepValueText(1.3, .05, ','))
        assertEquals("0.3", stepValueText(0.30000000000000004, .1))
        assertEquals("0.07", stepValueText(0.07, .01))
        assertEquals("0.0", stepValueText(-0.0, .1))
    }

    @Test fun aLineSpacingNearANamedOneIsThatOne() {
        assertEquals(1.3, lineSpacingPreset(1.3))
        assertEquals(1.55, lineSpacingPreset(1.5))
        assertEquals(1.8, lineSpacingPreset(1.85))
        assertEquals(null, lineSpacingPreset(1.4))
        assertEquals(null, lineSpacingPreset(2.2))
    }
}
