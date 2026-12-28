package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageSweepsTest {
    @Test
    fun aMarkGoesFromLineToLineByTheirLengths() {
        val lines = listOf(40f, 100f, 60f)
        assertEquals(listOf(0f..25f, null, null), linePieces(lines, 0f, .125f))
        assertEquals(listOf(0f..40f, 0f..60f, null), linePieces(lines, 0f, .5f))
        assertEquals(listOf(0f..40f, 0f..100f, 0f..60f), linePieces(lines, 0f, 1f))
    }

    @Test
    fun whatIsStillToComeBeginsWhereTheMarkEnds() {
        assertEquals(listOf(null, 60f..100f, 0f..60f), linePieces(listOf(40f, 100f, 60f), .5f, 1f))
    }

    @Test
    fun noPartOfNothing() {
        assertEquals(listOf(null, null), linePieces(listOf(40f, 100f), 0f, 0f))
        assertEquals(listOf(null, null), linePieces(listOf(40f, 100f), 1f, 1f))
        assertTrue(linePieces(emptyList(), 0f, 1f).isEmpty())
        assertNull(linePieces(listOf(0f, 10f), 0f, 1f).first())
    }

    @Test
    fun aMarkBeginsAtNothingAndEndsWhole() {
        assertEquals(0f, markSwept(0f))
        assertEquals(1f, markSwept(1f))
        assertTrue(markSwept(.5f) > .5f)
    }
}
