package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

/** The ink and the paper of an e-ink screen. They were chosen on the panels themselves and do not follow the white look. */
class EInkColoursTest {
    @Test
    fun theInkAndPaperOfEInkStayAsTheyAre() {
        for (look in listOf(EInkClothLook, EInkMonoLook)) {
            assertEquals(Color(0xFF1E1D1B), look.ink)
            assertEquals(Color(0xFFF6F4EF), look.paper)
            assertEquals(Color(0xFFFAF8F4), look.lift)
        }
    }

    @Test
    fun theAppStartsInTheEInkLookAndTakesTheOtherOnlyWhenTold() {
        assertEquals(EInkMonoLook, currentLook)
        assertEquals(EInkMonoLook.ink, Ink)
        useLook(eInk = false)
        assertEquals(ClothLook.paper, Paper)
        useLook(eInk = true)
        assertEquals(EInkMonoLook.paper, Paper)
    }
}
