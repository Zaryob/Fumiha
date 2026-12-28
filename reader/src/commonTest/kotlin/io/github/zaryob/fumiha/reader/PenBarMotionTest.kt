package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PenBarMotionTest {
    private val slides = PenBarWay(PenBarSide.BOTTOM, 100f)
    private val stretches = PenBarWay(PenBarSide.BOTTOM, null)

    @Test
    fun aPhonesPensComeOneAfterAnotherAndAreAllThereAfter340Milliseconds() {
        val midway = (0..PenBarTiming.LAST_PEN).map { PenBarTiming.penOut(180f, it) }
        assertEquals(midway.sortedDescending(), midway)
        assertEquals(5, midway.toSet().size)
        (0..9).forEach { assertEquals(1f, PenBarTiming.penOut(PenBarTiming.PHONE.toFloat(), it)) }
        assertEquals(1f, PenBarTiming.slid(PenBarTiming.PHONE.toFloat()))
    }

    @Test
    fun aTabletsBarAndItsButtonsAreThereAfter320Milliseconds() {
        assertEquals(0f, PenBarTiming.stretched(0f))
        assertEquals(1f, PenBarTiming.stretched(PenBarTiming.TABLET.toFloat()))
        (0..20).forEach { assertEquals(1f, PenBarTiming.buttonIn(PenBarTiming.TABLET.toFloat(), it)) }
        assertTrue(PenBarTiming.buttonIn(120f, 0) > PenBarTiming.buttonIn(120f, 3))
    }

    @Test
    fun aBarIsGoneAfter120Milliseconds() {
        assertEquals(0f, PenBarTiming.left(0f))
        assertTrue(PenBarTiming.left(119f) < 1f)
        assertEquals(1f, PenBarTiming.left(120f))
    }

    @Test
    fun aBarFoundOpenStandsAndOneThatIsOpenedComes() {
        val motion = PenBarMotion(null, null)
        motion.goTo(true, moving = true)
        assertFalse(motion.coming)
        motion.goTo(false, moving = true)
        assertFalse(motion.coming)
        motion.goTo(true, moving = true)
        assertTrue(motion.coming)
        assertEquals(1f, motion.hidden(slides))
        assertEquals(1f, motion.hidden(stretches))
        assertEquals(2, motion.moves)
        motion.goTo(true, moving = true)
        assertEquals(2, motion.moves)
    }

    @Test
    fun whereNothingMayMoveTheBarIsWholeAtOnce() {
        val motion = PenBarMotion(null, null)
        motion.goTo(false, moving = false)
        motion.goTo(true, moving = false)
        assertFalse(motion.coming)
        assertEquals(0f, motion.hidden(slides))
        assertEquals(0f, motion.hidden(stretches))
        assertEquals(0, motion.moves)
        // The same when less motion is asked for while a bar is on its way.
        motion.goTo(false, moving = true)
        motion.goTo(true, moving = true)
        motion.goTo(true, moving = false)
        assertEquals(0f, motion.hidden(stretches))
    }

    @Test
    fun aTabletsBarGrowsFromItsEndAtTheRoundButton() {
        val bar = Size(64f, 400f)
        assertEquals(Rect(0f, 300f, 64f, 400f), stretchedPart(bar, .25f, PenBarSide.BOTTOM))
        assertEquals(Rect(0f, 0f, 64f, 100f), stretchedPart(bar, .25f, PenBarSide.TOP))
        assertEquals(Rect(300f, 0f, 400f, 64f), stretchedPart(Size(400f, 64f), .25f, PenBarSide.RIGHT))
        assertEquals(0, buttonOrder(Offset(32f, 370f), bar, PenBarSide.BOTTOM))
        assertEquals(5, buttonOrder(Offset(32f, 30f), bar, PenBarSide.BOTTOM))
        assertEquals(0, buttonOrder(Offset(32f, 30f), bar, PenBarSide.TOP))
    }
}
