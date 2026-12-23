package io.github.zaryob.fumiha.boox

import org.junit.Assert.assertEquals
import org.junit.Test

class FastPenWidthTest {
    /** The share of its full width the engine itself drew a 33 pixel pen at, for each pressure. */
    private val measured = mapOf(
        0.02f to 0.094f, 0.05f to 0.166f, 0.1f to 0.249f, 0.2f to 0.377f, 0.35f to 0.527f,
        0.5f to 0.652f, 0.65f to 0.761f, 0.8f to 0.862f, 1f to 0.987f,
    )

    @Test
    fun aSavedFountainStrokeIsAsWideAsTheFirmwareWroteIt() {
        measured.forEach { (pressure, share) -> assertEquals(share * 33.19f, fastPenWidth(33.19f, pressure), 0.2f) }
    }

    @Test
    fun aThinPenKeepsALineThatCanBeSeen() {
        assertEquals(2f, fastPenWidth(5f, 0.02f), 0f)
        assertEquals(1f, fastPenWidth(1f, 0f), 0f)
    }
}
