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
    fun theInkAndPaperOfAnEInkTabletStayAsTheyAre() {
        assertEquals(Color(0xFF1E1D1B), EInkLook.ink)
        assertEquals(Color(0xFFF6F4EF), EInkLook.paper)
        assertEquals(Color(0xFFFAF8F4), EInkLook.lift)
        assertEquals(Color(0xFFEEEAE1), EInkLook.tint)
        assertEquals(Color(0xFFE4DFD3), EInkLook.deep)
        assertEquals(Color(0xFF5B574F), EInkLook.secondary)
        assertEquals(Color(0xFF8C867C), EInkLook.tertiary)
        assertEquals(Color(0x1F1E1D1B), EInkLook.hairline)
        assertEquals(Color(0x381E1D1B), EInkLook.hairlineStrong)
        assertEquals(false, EInkLook.shadows)
        assertEquals(false, EInkLook.clothed)
    }

    @Test
    fun aPhoneOfEInkHasTheSameInkAndPaper() {
        for (look in listOf(EInkClothLook, EInkMonoLook)) {
            assertEquals(EInkLook.ink, look.ink)
            assertEquals(EInkLook.paper, look.paper)
            assertEquals(EInkLook.lift, look.lift)
        }
    }

    @Test
    fun theAppStartsInTheEInkLookAndTakesTheOtherOnlyWhenTold() {
        assertEquals(EInkLook, currentLook)
        assertEquals(EInkLook.ink, Ink)
        useLook(eInk = false)
        assertEquals(ClothLook.paper, Paper)
        useLook(eInk = true)
        assertEquals(EInkLook.paper, Paper)
    }
}
