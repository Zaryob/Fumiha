package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.core.ui.HighlightGreys
import io.github.zaryob.fumiha.state.defaultPenPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The line under a saved pen in the pen row. */
class PenMarkColourTest {
    private val shown = Color(0xFF123456)

    private fun mark(index: Int, grey: Boolean) = defaultPenPreset(index).let { penMarkColour(it.tool, it.color, shown, grey) }

    @Test fun theYellowAndTheBlueHighlighterHaveTheGreysOfTheirHighlights() {
        assertEquals(HighlightGreys[0], mark(1, grey = true))
        assertEquals(HighlightGreys[1], mark(2, grey = true))
        assertNotEquals(mark(1, grey = true), mark(2, grey = true))
    }

    @Test fun aScreenWithColoursShowsTheirOwn() {
        for (index in 0..4) assertEquals(shown, mark(index, grey = false))
    }

    @Test fun otherPensAndOtherColoursStayAsTheyWere() {
        for (index in listOf(0, 3, 4)) assertEquals(shown, mark(index, grey = true))
        assertEquals(shown, penMarkColour("pen", "#D4A017", shown, grey = true))
        assertEquals(shown, penMarkColour("marker", "#1E1D1B", shown, grey = true))
    }
}
