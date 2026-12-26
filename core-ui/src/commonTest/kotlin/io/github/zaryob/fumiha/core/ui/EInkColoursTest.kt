package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The colours an e-ink screen is drawn in. They were chosen on the panels themselves, so a change
 * to the look of phones and colour tablets must leave these numbers as they are.
 */
class EInkColoursTest {
    @Test
    fun theInkAndPaperOfAnEInkScreenStayAsTheyAre() {
        assertEquals(Color(0xFF1E1D1B), Ink)
        assertEquals(Color(0xFFF6F4EF), Paper)
        assertEquals(Color(0xFFFAF8F4), PaperLift)
        assertEquals(Color(0xFFEEEAE1), PaperTint)
        assertEquals(Color(0xFFE4DFD3), PaperDeep)
        assertEquals(Color(0xFF5B574F), InkSecondary)
        assertEquals(Color(0xFF8C867C), InkTertiary)
        assertEquals(Color(0x1F1E1D1B), Hairline)
        assertEquals(Color(0x381E1D1B), HairlineStrong)
    }
}
