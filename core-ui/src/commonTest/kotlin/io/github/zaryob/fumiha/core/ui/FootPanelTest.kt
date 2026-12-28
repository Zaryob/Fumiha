package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FootPanelTest {
    @Test
    fun aMenuComesUpAndGoesDown() {
        assertEquals(FootMove(comes = true, goes = false), footMove(FootLevel.NONE, FootLevel.MENU))
        assertEquals(FootMove(comes = false, goes = true), footMove(FootLevel.MENU, FootLevel.NONE))
    }

    @Test
    fun aSheetRisesOverTheMenuAndUncoversItAgain() {
        assertEquals(FootMove(comes = true, goes = true), footMove(FootLevel.MENU, FootLevel.SHEET))
        assertEquals(FootMove(comes = false, goes = true), footMove(FootLevel.SHEET, FootLevel.MENU))
    }

    @Test
    fun aPageInsideTheSamePanelMovesNothing() {
        assertEquals(FootMove(comes = false, goes = false), footMove(FootLevel.MENU, FootLevel.MENU))
        assertEquals(FootMove(comes = false, goes = false), footMove(FootLevel.NONE, FootLevel.NONE))
    }

    @Test
    fun aPanelIsUpAfter200AndGoneAfter120Milliseconds() {
        assertEquals(0f, FootMotion.risen(0f))
        assertTrue(FootMotion.risen(199f) < 1f)
        assertEquals(1f, FootMotion.risen(200f))
        assertEquals(0f, FootMotion.left(0f))
        assertTrue(FootMotion.left(119f) < 1f)
        assertEquals(1f, FootMotion.left(120f))
    }

    @Test
    fun theButtonsSettleOneAfterAnotherAndAllAreInPlaceAtTheEnd() {
        assertEquals(0f, FootMotion.settled(26f, 0))
        val midway = (0..3).map { FootMotion.settled(100f, it) }
        assertEquals(midway.sortedDescending(), midway)
        assertEquals(4, midway.toSet().size)
        (0..12).forEach { assertEquals(1f, FootMotion.settled(FootMotion.END.toFloat(), it)) }
    }
}
