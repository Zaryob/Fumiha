package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SlidingMarkTest {
    private val narrow = Rect(0f, 0f, 40f, 46f)
    private val wide = Rect(40f, 0f, 140f, 46f)

    @Test
    fun theFirstChoiceShownDoesNotSlide() {
        val mark = SlidingMark("a")
        mark.choose("a", allowed = true, at = narrow)
        assertFalse(mark.moving)
        assertEquals(wide, mark.placeTo(wide))
    }

    @Test
    fun anotherChoiceSetsOutFromWhereTheMarkWas() {
        val mark = SlidingMark("a")
        mark.choose("b", allowed = true, at = narrow)
        assertTrue(mark.moving)
        assertEquals(narrow, mark.placeTo(wide))
    }

    @Test
    fun whereNothingMayMoveTheMarkIsThereAtOnce() {
        val mark = SlidingMark("a")
        mark.choose("b", allowed = false, at = narrow)
        assertFalse(mark.moving)
        assertEquals("b", mark.chosen)
        assertEquals(wide, mark.placeTo(wide))
    }

    @Test
    fun anotherQuestionInTheSameRowDoesNotSlide() {
        val mark = SlidingMark("a", of = 1)
        mark.choose("b", allowed = true, at = narrow, about = 2)
        assertFalse(mark.moving)
        assertEquals(wide, mark.placeTo(wide))
        mark.choose("a", allowed = true, at = wide, about = 2)
        assertTrue(mark.moving)
    }

    @Test
    fun aMarkThatComesOrGoesDoesNotSlide() {
        val mark = SlidingMark(null)
        mark.choose("a", allowed = true, at = null)
        assertFalse(mark.moving)
        mark.choose(null, allowed = true, at = narrow)
        assertFalse(mark.moving)
    }

    @Test
    fun theWidthTravelsWithThePlaceAndEndsExactly() {
        val mark = SlidingMark("a")
        mark.choose("b", allowed = true, at = narrow)
        mark.comeTo(.5f)
        assertEquals(Rect(20f, 0f, 90f, 46f), mark.placeTo(wide))
        mark.comeTo(1f)
        assertFalse(mark.moving)
        assertEquals(wide, mark.placeTo(wide))
    }

    @Test
    fun aTouchOnTheWayTurnsTheMarkFromWhereItIs() {
        val mark = SlidingMark("a")
        mark.choose("b", allowed = true, at = narrow)
        mark.comeTo(.5f)
        val between = mark.placeTo(wide)
        mark.choose("a", allowed = true, at = between)
        assertTrue(mark.moving)
        assertEquals(between, mark.placeTo(narrow))
    }
}
