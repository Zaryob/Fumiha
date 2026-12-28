package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The form of a button on e-ink in each of its states, and its sizes. */
class EInkFormsTest {
    @Test
    fun aButtonAloneStandsInAFrame() {
        assertEquals(EInkForm(EInkGround.Paper, EInkEdge.Solid), eInkForm())
    }

    @Test
    fun aCellHasNoFrameOfItsOwn() {
        for (chosen in listOf(false, true)) for (disabled in listOf(false, true)) {
            assertEquals(EInkEdge.None, eInkForm(chosen, disabled, cell = true).edge)
        }
    }

    @Test
    fun whatIsChosenLiesOnAPaleGroundOverALine() {
        assertEquals(EInkForm(EInkGround.Chosen, EInkEdge.Solid, foot = true), eInkForm(chosen = true))
        assertEquals(EInkForm(EInkGround.Chosen, EInkEdge.None, foot = true), eInkForm(chosen = true, cell = true))
    }

    @Test
    fun whatCannotBePressedIsDashedEvenIfChosenOrMain() {
        val dashed = EInkForm(EInkGround.Paper, EInkEdge.Dashed)
        assertEquals(dashed, eInkForm(disabled = true))
        assertEquals(dashed, eInkForm(chosen = true, disabled = true))
        assertEquals(dashed, eInkForm(main = true, disabled = true))
    }

    @Test
    fun theMainButtonIsFilled() {
        assertEquals(EInkForm(EInkGround.Ink, EInkEdge.None), eInkForm(main = true))
    }

    @Test
    fun aButtonsSignIsNeverUnderTwentyTwo() {
        assertEquals(22f, eInkMark("close", 18f))
        assertEquals(22f, eInkMark("close", 20f))
        assertEquals(28f, eInkMark("pen", 28f))
        // A tick on a cover is no button, and the arrow under a word stays smaller than the word's own sign.
        assertEquals(16f, eInkMark("done", 16f))
        assertEquals(18f, eInkMark("down", 12f))
    }

    @Test
    fun aSignsLineIsTwoDpAtItsLeastSize() {
        assertTrue(EINK_ICON_LINE / ICON_GRID * EINK_MARK >= 2f)
    }

    @Test
    fun aButtonTurnsBlackUnderAFingerAndACoverDoesNot() {
        assertTrue(eInkPressShows(48f))
        assertTrue(eInkPressShows(66f))
        assertFalse(eInkPressShows(160f))
        assertFalse(eInkPressShows(800f))
    }

    @Test
    fun theLinesAreAsDrawn() {
        assertEquals(1.5.dp, EInkFrameLine)
        assertEquals(1.dp, EInkCellLine)
        assertEquals(5.dp, EInkChosenLine)
        assertEquals(48.dp, EInkTouch)
    }
}
