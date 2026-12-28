package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.core.ui.HighlightGreys
import io.github.zaryob.fumiha.state.defaultPenPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The line under a saved pen in the pen row. */
class PenMarkColourTest {
    private val shown = Color(0xFF123456)

    private fun mark(index: Int, grey: Boolean) = defaultPenPreset(index).let { penMarkColour(it.tool, it.color, shown, grey) }

    @Test fun theYellowAndTheBlueHighlighterHaveGreysThatCanBeToldApart() {
        assertEquals(PenMarkGreys[0], mark(1, grey = true))
        assertEquals(PenMarkGreys[1], mark(2, grey = true))
        // An e-ink screen has sixteen greys, seventeen apart: these lie three of them from each other.
        PenMarkGreys.zipWithNext { lighter, darker -> assertTrue(lighter.red - darker.red >= 0.13f) }
    }

    @Test fun theLinesGoLighterToDarkerAsTheHighlightsDo() {
        assertEquals(HighlightGreys.size, PenMarkGreys.size)
        assertEquals(HighlightGreys.sortedByDescending { it.red }, HighlightGreys)
        assertEquals(PenMarkGreys.sortedByDescending { it.red }, PenMarkGreys)
    }

    @Test fun aScreenWithColoursShowsTheirOwn() {
        for (index in 0..4) assertEquals(shown, mark(index, grey = false))
    }

    @Test fun otherPensAndOtherColoursStayAsTheyWere() {
        for (index in listOf(0, 3, 4)) assertEquals(shown, mark(index, grey = true))
        assertEquals(shown, penMarkColour("pen", "#D4A017", shown, grey = true))
        // Any colour a highlighter is kept in shows a grey of its own.
        assertEquals(highlighterGrey("marker", "#1E1D1B"), penMarkColour("marker", "#1E1D1B", shown, grey = true))
    }
}
