package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which touch at the left edge of a page goes back, and which stays the page's. */
class EdgeSwipeTest {
    private val swipe = EdgeSwipe(slop = 20f, restMs = 400)

    private fun from(x: Float, y: Float = 500f, picksWords: Boolean = true) = swipe.down(x, y, at = 0, edge = 60f, picksWords = picksWords)

    @Test fun aFingerThatComesInFromTheEdgeGoesBack() {
        from(5f)
        assertFalse(swipe.comesIn(20f, 502f, 30))
        assertTrue(swipe.comesIn(40f, 505f, 60))
        // It is found once; from then on the gesture is followed.
        assertFalse(swipe.comesIn(80f, 505f, 90))
    }

    @Test fun oneThatBeganFurtherInTurnsThePage() {
        from(60f)
        assertFalse(swipe.comesIn(200f, 500f, 60))
    }

    @Test fun aTapAndADragAlongTheEdgeStayThePages() {
        from(5f)
        assertFalse(swipe.comesIn(9f, 503f, 60))
        from(5f)
        assertFalse(swipe.comesIn(12f, 540f, 60))
        assertFalse(swipe.comesIn(200f, 540f, 90))
    }

    @Test fun aFingerThatRestedPicksAWord() {
        from(5f)
        assertFalse(swipe.comesIn(40f, 500f, 500))
        assertFalse(swipe.comesIn(90f, 500f, 520))
    }

    @Test fun aSecondFingerEndsIt() {
        from(5f)
        swipe.giveUp()
        assertFalse(swipe.comesIn(90f, 500f, 60))
    }

    @Test fun whereNoWordCanBePickedAFingerMayRestFirst() {
        from(0f, picksWords = false)
        assertFalse(swipe.comesIn(0f, 500f, 700))
        assertTrue(swipe.comesIn(700f, 500f, 900))
    }

    @Test fun onlyADeviceWithoutKeysGoesBackByASwipe() {
        assertTrue(goesBackBySwipe(navigation = 2, edges = 0))
        assertFalse(goesBackBySwipe(navigation = 0, edges = 80))
        assertFalse(goesBackBySwipe(navigation = 1, edges = 80))
        // One that does not say is known by the edges it keeps for it.
        assertTrue(goesBackBySwipe(navigation = -1, edges = 80))
        assertFalse(goesBackBySwipe(navigation = -1, edges = 0))
    }
}
