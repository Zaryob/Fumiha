package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals

/** How a screen's main button is told from the others. */
class TabletLookTest {
    @Test
    fun aPhoneFillsItWithInk() {
        for (ink in listOf(false, true)) for (shadows in listOf(false, true)) {
            assertEquals(MainButton.Ink, mainButton(tablet = false, inkOnTablet = ink, shadows = shadows))
        }
    }

    @Test
    fun aTabletLaysItOnThePlaneAndEInkFramesIt() {
        assertEquals(MainButton.Plane, mainButton(tablet = true, inkOnTablet = false, shadows = true))
        assertEquals(MainButton.FramedPlane, mainButton(tablet = true, inkOnTablet = false, shadows = false))
    }

    @Test
    fun aButtonThatAsksForInkHasItOnEveryScreen() {
        for (shadows in listOf(false, true)) {
            assertEquals(MainButton.Ink, mainButton(tablet = true, inkOnTablet = true, shadows = shadows))
        }
    }
}
