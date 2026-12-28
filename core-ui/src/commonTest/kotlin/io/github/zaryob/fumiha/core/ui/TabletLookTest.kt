package io.github.zaryob.fumiha.core.ui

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
}
