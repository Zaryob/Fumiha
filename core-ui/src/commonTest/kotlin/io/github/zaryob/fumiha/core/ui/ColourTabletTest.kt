package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which screens wear the colour tablet's look; every other one must stay as it is. */
class ColourTabletTest {
    private val upright = WindowLayout(widthDp = 930, heightDp = 1240)

    @Test
    fun aColourTabletIsOneEitherWayRound() {
        assertTrue(isColourTablet(ClothLook, eInk = false, window = upright))
        assertTrue(isColourTablet(ClothLook, eInk = false, window = WindowLayout(widthDp = 1240, heightDp = 930)))
        assertTrue(isColourTablet(NightLook, eInk = false, window = upright))
    }

    @Test
    fun anEInkScreenIsNot() {
        assertFalse(isColourTablet(EInkLook, eInk = false, window = upright))
        assertFalse(isColourTablet(ClothLook, eInk = true, window = upright))
    }

    @Test
    fun aPhoneIsNotEvenOpenedOut() {
        assertFalse(isColourTablet(ClothLook, eInk = false, window = WindowLayout(widthDp = 411, heightDp = 914)))
        assertFalse(isColourTablet(ClothLook, eInk = false, window = WindowLayout(widthDp = 914, heightDp = 411)))
        val fold = FoldLine(position = 400.dp, orientation = FoldOrientation.Vertical, separatesWindow = true)
        assertFalse(isColourTablet(ClothLook, eInk = false, window = WindowLayout(widthDp = 800, heightDp = 900, fold = fold)))
    }

    @Test
    fun aWindowNotYetMeasuredIsNot() {
        assertFalse(isColourTablet(ClothLook, eInk = false, window = WindowLayout()))
    }

    @Test
    fun theMainButtonIsGreyOnAColourTabletUnlessItAsksForInk() {
        assertFalse(mainButtonIsInk(eInk = false, colourTablet = true, inkOnTablet = false))
        assertTrue(mainButtonIsInk(eInk = false, colourTablet = true, inkOnTablet = true))
    }

    @Test
    fun theMainButtonStaysInkOnAPhoneAndFramedOnEInk() {
        for (ink in listOf(false, true)) {
            assertTrue(mainButtonIsInk(eInk = false, colourTablet = false, inkOnTablet = ink))
            assertFalse(mainButtonIsInk(eInk = true, colourTablet = false, inkOnTablet = ink))
        }
    }
}
