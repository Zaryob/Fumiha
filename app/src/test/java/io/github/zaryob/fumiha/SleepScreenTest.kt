package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepScreenTest {
    @Test fun anEInkReaderKeepsItsLightAndSleepsByItsOwnTimer() {
        assertEquals(SleepScreen.LeaveToDevice, sleepScreenOn(eInk = true))
    }

    @Test fun aColourScreenIsDarkenedByTheAppAsBefore() {
        assertEquals(SleepScreen.Darken, sleepScreenOn(eInk = false))
    }
}
