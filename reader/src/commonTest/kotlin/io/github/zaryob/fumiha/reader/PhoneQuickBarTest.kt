package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhoneQuickBarTest {
    @Test
    fun theBarLiesOverTheFootUnlessTheSideWasChosen() {
        assertFalse(phoneQuickAtSide(""))
        assertFalse(phoneQuickAtSide(PHONE_QUICK_FOOT))
        // What a tablet keeps for its own bar is no choice of a side.
        assertFalse(phoneQuickAtSide("v"))
        assertTrue(phoneQuickAtSide(PHONE_QUICK_SIDE))
    }

    @Test
    fun theSizeKeptIsHeldBetweenFourFifthsAndSixFifths() {
        assertEquals(1f, phoneQuickScale(0))
        assertEquals(1f, phoneQuickScale(100))
        assertEquals(.8f, phoneQuickScale(50))
        assertEquals(1.2f, phoneQuickScale(300))
        assertEquals(56.dp, phoneQuickHeight(100))
    }

    @Test
    fun aFewButtonsShareTheWidthAndManyKeepASeventhEach() {
        assertEquals(72.dp, phoneQuickCellWidth(360.dp, 5))
        assertEquals(360.dp / 7, phoneQuickCellWidth(360.dp, 7))
        assertEquals(360.dp / 7, phoneQuickCellWidth(360.dp, 10))
        assertEquals(360.dp, phoneQuickCellWidth(360.dp, 0))
    }
}
