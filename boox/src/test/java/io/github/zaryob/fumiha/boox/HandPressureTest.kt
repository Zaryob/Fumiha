package io.github.zaryob.fumiha.boox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** A finger's stroke is given an ordinary hand's pressure, so every pen draws it as it draws the pen's. */
class HandPressureTest {
    private fun stroke(pressure: Float, points: Int = 21, step: Float = 20f) = FloatArray(points * 5) { at ->
        when (at % 5) {
            0 -> at / 5 * step
            1 -> 100f
            2 -> pressure
            else -> Float.NaN
        }
    }

    private fun FloatArray.pressures() = filterIndexed { at, _ -> at % 5 == 2 }

    @Test
    fun aStrokeWithoutPressureSwellsFromItsEndsToAnOrdinaryHand() {
        for (kind in listOf("pen", "brush", "pencil", "charcoal", "calligraphy", "calligraphyLeft")) {
            val pressures = withHandPressure(kind, stroke(-1f), 10f).pressures()
            assertEquals(kind, 0.6f, pressures[pressures.size / 2], 1e-4f)
            assertEquals(kind, 0.21f, pressures.first(), 1e-4f)
            assertEquals(kind, 0.21f, pressures.last(), 1e-4f)
        }
    }

    @Test
    fun itsPointsStandCloseEnoughToRoundItsCorners() {
        val drawn = withHandPressure("brush", stroke(-1f), 24f)
        val xs = drawn.filterIndexed { at, _ -> at % 5 == 0 }
        assertEquals(0f, xs.first(), 0f)
        assertEquals(400f, xs.last(), 0f)
        assertTrue(xs.zipWithNext().all { (one, next) -> next - one in 0f..3.5f })
        assertTrue(drawn.filterIndexed { at, _ -> at % 5 == 1 }.all { kotlin.math.abs(it - 100f) < 0.01f })
    }

    @Test
    fun aPensStrokeAndThePensOfOneWidthAreLeftAsTheyAre() {
        val pen = stroke(0.3f)
        assertSame(pen, withHandPressure("brush", pen, 10f))
        val finger = stroke(-1f)
        assertSame(finger, withHandPressure("ballpoint", finger, 10f))
        assertSame(finger, withHandPressure("marker", finger, 10f))
    }
}
