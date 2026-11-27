package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrontLightStepsTest {
    @Test fun mapsDeviceStepsAndClampsEndpoints() {
        val steps = FrontLightSteps(listOf(100, 0, 3, 3, 9))
        assertEquals(3, steps.lastIndex)
        assertEquals(2, steps.nearest(10))
        assertEquals(0, steps.at(-1))
        assertEquals(100, steps.at(99))
        assertNull(FrontLightSteps(emptyList()).nearest(10))
        assertNull(FrontLightSteps(emptyList()).at(0))
    }
}
