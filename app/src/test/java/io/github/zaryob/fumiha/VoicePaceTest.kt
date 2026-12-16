package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePaceTest {
    @Test fun aQuickDeviceTakesEveryStepAndWaitsForNothing() {
        val quick = VoiceCost(fixed = .08f, step = .055f)
        assertEquals(VoiceCost.FULL_STEPS, quick.steps)
        assertEquals(0, quick.lead)
        assertTrue(quick.ratio > 1.8f)
    }

    @Test fun aSlowerDeviceGivesUpStepsBeforeItGivesUpTheFlow() {
        val slower = VoiceCost(fixed = .12f, step = .1f)
        assertEquals(5, slower.steps)
        assertEquals(0, slower.lead)
    }

    @Test fun aDeviceThatCannotKeepUpGathersMoreTheSlowerItIs() {
        val near = VoiceCost(fixed = .12f, step = .16f)
        val far = VoiceCost(fixed = .6f, step = .4f)
        assertEquals(VoiceCost.FEWEST_STEPS, near.steps)
        assertEquals(8, near.lead)
        assertTrue(far.lead > near.lead)
        assertTrue(far.ratio < 1f)
        assertEquals(VoiceCost.PREPARE_STEPS, far.unhurriedSteps)
    }

    @Test fun oneSlowBreathMovesTheMeasureOnlyPartOfTheWay() {
        val usual = VoiceCost(.1f, .05f)
        val after = usual.after(VoiceCost(.1f, .25f))
        assertTrue(after.step in .1f..(.15f))
    }
}
