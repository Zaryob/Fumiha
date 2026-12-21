package io.github.zaryob.fumiha.ink

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InkSamplesRollTest {
    /** The parser as it stood before roll existed: five fields, and a sixth ignored entirely. */
    private fun legacyParse(encoded: String): List<InkSample> = encoded.split(' ').mapNotNull { point ->
        val parts = point.split(',')
        val x = parts.getOrNull(0)?.toFloatOrNull() ?: return@mapNotNull null
        val y = parts.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
        val pressure = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..1_000 }?.div(1_000f)
        val tiltX = parts.getOrNull(3)?.toIntOrNull()
        val tiltY = parts.getOrNull(4)?.toIntOrNull()
        if (tiltX != null && tiltY != null) InkSample(x, y, pressure, tiltX, tiltY) else InkSample(x, y, pressure)
    }

    @Test
    fun oldStrokesStillParse() {
        assertEquals(listOf(InkSample(10f, 20f)), parseInkSamples("10,20"))
        assertEquals(listOf(InkSample(10f, 20f, 0.5f)), parseInkSamples("10,20,500"))
        assertEquals(
            listOf(InkSample(10f, 20f, 0.5f, 12, -7)),
            parseInkSamples("10,20,500,12,-7"),
        )
        assertEquals(listOf(InkSample(10f, 20f)), parseInkSamples("broken,20 10,20"))
    }

    @Test
    fun rollRoundTripsAsTheLastField() {
        val points = listOf(
            InkSample(10.4f, 20.6f, roll = 33),
            InkSample(30f, 40f, pressure = 0.5f, roll = -120),
            InkSample(50f, 60f, pressure = 0.25f, tiltX = 15, tiltY = -8, roll = 90),
        )
        assertEquals(
            points.map { it.copy(x = it.x.roundToInt().toFloat(), y = it.y.roundToInt().toFloat()) },
            parseInkSamples(encodeInkSamples(points)),
        )
    }

    @Test
    fun aRollPointIsStillReadableByTheOldParser() {
        val encoded = encodeInkSamples(listOf(InkSample(10f, 20f, pressure = 0.5f, roll = 45)))
        val old = legacyParse(encoded).single()
        assertEquals(10f, old.x)
        assertEquals(20f, old.y)
        assertEquals(0.5f, old.pressure)
        assertNull(old.tiltX)
        assertNull(old.tiltY)
        assertEquals(45, parseInkSamples(encoded).single().roll)
    }

    @Test
    fun aRollOutsideOneTurnIsRejected() {
        assertNull(parseInkSamples("10,20,,,,200").single().roll)
        assertNull(parseInkSamples("10,20,0,0,0,181").single().roll)
    }

    @Test
    fun onlyCalligraphyTipsKeepAContinuousRoll() {
        assertEquals(true, recordsInkRoll("calligraphy"))
        assertEquals(true, recordsInkRoll("calligraphyLeft"))
        assertEquals(false, recordsInkRoll("pen"))
        assertEquals(false, recordsInkRoll("pencil"))
        assertEquals(false, recordsInkRoll("eraser"))
    }

    @Test
    fun barrelRollTurnsOnlyTheNib() {
        val rest = CommonSoftwareInk.calligraphyNibAngleRadians("calligraphy", null)
        assertEquals(-45.0 * PI / 180.0, rest, 1e-9)
        assertEquals(45.0 * PI / 180.0, CommonSoftwareInk.calligraphyNibAngleRadians("calligraphyLeft", null), 1e-9)
        assertEquals(45.0 * PI / 180.0, CommonSoftwareInk.calligraphyNibAngleRadians("calligraphy", 90f), 1e-9)
        assertEquals(135.0 * PI / 180.0, CommonSoftwareInk.calligraphyNibAngleRadians("calligraphyLeft", 90f), 1e-9)
        // A missing sample (NaN) keeps the fixed lean.
        assertEquals(rest, CommonSoftwareInk.calligraphyNibAngleRadians("calligraphy", Float.NaN), 1e-9)
    }
}
