package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

/** The ink and the paper of an e-ink screen. They were chosen on the panels themselves and do not follow the white look. */
class EInkColoursTest {
    @Test
    fun aColourPanelKeepsTheWarmInkAndPaperItWasChosenWith() {
        assertEquals(Color(0xFF1E1D1B), EInkClothLook.ink)
        assertEquals(Color(0xFFF6F4EF), EInkClothLook.paper)
        assertEquals(Color(0xFFFAF8F4), EInkClothLook.lift)
    }

    @Test
    fun aBlackAndWhitePanelHasNoneOfThatWarmth() {
        for (colour in listOf(EInkMonoLook.ink, EInkMonoLook.paper, EInkMonoLook.lift)) {
            assertEquals(colour.red, colour.green, "$colour")
            assertEquals(colour.red, colour.blue, "$colour")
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
