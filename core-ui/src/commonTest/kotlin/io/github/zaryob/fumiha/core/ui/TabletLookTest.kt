package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

/** How a screen's main button is told from the others. */
class TabletLookTest {
    @Test
    fun aPhoneFillsItWithInk() {
        for (ink in listOf(false, true)) for (eInk in listOf(false, true)) {
            assertEquals(MainButton.Ink, mainButton(tablet = false, inkOnTablet = ink, eInk = eInk))
        }
    }

    @Test
    fun aTabletLaysItOnThePlaneAndEInkFillsIt() {
        assertEquals(MainButton.Plane, mainButton(tablet = true, inkOnTablet = false, eInk = false))
        assertEquals(MainButton.Ink, mainButton(tablet = true, inkOnTablet = false, eInk = true))
    }

    @Test
    fun aButtonThatAsksForInkHasItOnEveryScreen() {
        for (eInk in listOf(false, true)) {
            assertEquals(MainButton.Ink, mainButton(tablet = true, inkOnTablet = true, eInk = eInk))
        }
    }

    @Test
    fun aSignIsDarkOnALightPageAndLightOnADarkOne() {
        val ink = Color.Magenta
        assertEquals(ClothSea.deep, signColour(ClothSea, Color.White, ink, colours = true))
        assertEquals(0x7FD0D8, signColour(ClothSea, Color.Black, ink, colours = true).rgb())
    }

    @Test
    fun aSignIsInkWithoutColoursWithoutAClothAndWhereItsShadeCouldNotBeRead() {
        val ink = Color.Magenta
        for (ground in listOf(Color.White, Color.Black)) {
            assertEquals(ink, signColour(ClothSea, ground, ink, colours = false))
            assertEquals(ink, signColour(null, ground, ink, colours = true))
        }
        assertEquals(ink, signColour(ClothSaffron, Color.White, ink, colours = true))
    }

    @Test
    fun aTouchOnASwitchTurnsItsSettingTheOtherWay() {
        assertEquals("set:r.a.hyph:false", switchAction("r.a.hyph", on = true))
        assertEquals("set:r.a.hyph:true", switchAction("r.a.hyph", on = false))
    }
}
