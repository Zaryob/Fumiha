package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A sideways drag in the book turns the page the way it is pulled, at a chapter's end and in a
 * right-to-left book too. A drag that is really a selection, a pinch or a tap belongs to the page.
 */
class SwipeTurnTest {
    private val slop = 8f
    private val longPress = 500L

    private fun direction(dx: Float, dy: Float, heldMs: Long = 120) =
        swipeDirection(dx = dx, dy = dy, slop = slop, heldMs = heldMs, longPressMs = longPress)

    @Test
    fun pullingThePageToTheLeftGoesForward() {
        assertEquals(1, swipeTurn(direction(-240f, 12f), rightToLeft = false))
        assertEquals(-1, swipeTurn(direction(240f, -12f), rightToLeft = false))
    }

    @Test
    fun aRightToLeftBookGoesForwardToTheRight() {
        assertEquals(1, swipeTurn(direction(240f, 12f), rightToLeft = true))
        assertEquals(-1, swipeTurn(direction(-240f, 12f), rightToLeft = true))
    }

    @Test
    fun aTapOrAShortDragIsNoSwipe() {
        assertEquals(0, direction(3f, 1f))
    }

    @Test
    fun aMostlyDownwardDragIsNoSwipe() {
        assertEquals(0, direction(20f, 90f))
    }

    @Test
    fun aFingerHeldFirstIsDrawingASelectionNotTurningThePage() {
        assertEquals(0, direction(-240f, 8f, heldMs = 900))
    }

    @Test
    fun aStylusDragIsTheInksAndNeverTurnsThePage() {
        // The pen in the notebook beside the book still writes on the page with the same drag a
        // finger uses to turn it; the page must not turn under the stylus.
        assertEquals(
            0,
            swipeDirection(dx = -240f, dy = 12f, slop = slop, heldMs = 120, longPressMs = longPress, stylus = true),
        )
        assertEquals(
            0,
            swipeDirection(dx = 240f, dy = 12f, slop = slop, heldMs = 120, longPressMs = longPress, stylus = true),
        )
    }
}
