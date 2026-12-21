package io.github.zaryob.fumiha.notebook

import io.github.zaryob.fumiha.ink.InkSample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScrapPenFeelTest {
    @Test
    fun aBarrelRollSurvivesThePageFile() {
        val samples = listOf(
            InkSample(10f, 20f, pressure = 0.4f, roll = 30),
            InkSample(30f, 40f, pressure = 0.6f, roll = -75),
        )
        val page = ScrapPage(strokes = listOf(penStroke("s", 4f, "#1E1D1B", "calligraphy", samples)))
        val read = decodeScrapPage(page.encode())
        val stroke = read.strokes.single()
        assertEquals("calligraphy", stroke.kind)
        assertEquals(listOf(30, -75), stroke.samples().map { it.roll })
        assertEquals(listOf(0.4f, 0.6f), stroke.samples().map { it.pressure })
        assertNull(stroke.samples().first().tiltX)
    }

    @Test
    fun aStrokeFromBeforeRollStillReads() {
        val old = """{"v":1,"strokes":[{"id":"s","w":3,"c":"#1E1D1B","pts":"10,20 30,40","kind":"calligraphy","feel":"500:12:-7"}]}"""
        val stroke = decodeScrapPage(old).strokes.single()
        assertEquals(0.5f, stroke.samples().first().pressure)
        assertNull(stroke.samples().last().pressure)
        assertEquals(12, stroke.samples().first().tiltX)
        assertEquals(-7, stroke.samples().first().tiltY)
        assertNull(stroke.samples().first().roll)
    }

    @Test
    fun aStrokeWithNoFeelKeepsTheOldEmptyList() {
        val stroke = penStroke("s", 3f, "#1E1D1B", "pen", listOf(InkSample(1f, 2f), InkSample(3f, 4f)))
        assertEquals(emptyList<PenFeel>(), stroke.feel)
    }
}
