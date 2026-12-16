package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePaceTest {
    @Test fun theRatioIsThatOfTheStepsSomebodyListensTo() {
        assertEquals(1f, VoiceCost(fixed = .25f, step = .15f).ratio, .001f)
        assertEquals(2f, VoiceCost(fixed = .25f, step = .05f).ratio, .001f)
    }

    @Test fun oneSlowBreathMovesTheMeasureOnlyPartOfTheWay() {
        val usual = VoiceCost(.1f, .05f)
        val after = usual.after(VoiceCost(.1f, .25f))
        assertTrue(after.step in .1f..(.15f))
    }

    @Test fun threadsGoToTheStrongCores() {
        // Kirin 710: four strong and four weak.
        assertEquals(4, strongCores(List(4) { 1_700_000 } + List(4) { 2_200_000 }))
        // One prime core, three strong, four weak.
        assertEquals(4, strongCores(List(4) { 1_800_000 } + List(3) { 2_420_000 } + 2_840_000))
        // Two strong, six weak.
        assertEquals(2, strongCores(List(6) { 2_000_000 } + List(2) { 2_600_000 }))
        assertEquals(4, strongCores(List(8) { 2_000_000 }))
        // The device does not tell.
        assertEquals(4, strongCores(List(8) { 0 }))
        assertEquals(2, strongCores(List(4) { 0 }))
        assertEquals(1, strongCores(listOf(0)))
    }
}
