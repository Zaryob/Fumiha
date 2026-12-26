package io.github.zaryob.fumiha.state

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class JumpTrailTest {
    @Test fun goesBackThroughEachJumpAndForwardAgain() {
        val trail = JumpTrail<Int>()
        trail.leave(3)
        trail.leave(40)
        // Read on to 92 after the second jump.
        assertEquals(40, trail.back(92))
        assertEquals(3, trail.back(40))
        assertNull(trail.back(3))
        assertEquals(40, trail.forward(3))
        assertEquals(92, trail.forward(40))
        assertFalse(trail.canGoForward)
        assertTrue(trail.canGoBack)
    }

    @Test fun aNewJumpGivesUpWhatLayAhead() {
        val trail = JumpTrail<Int>()
        trail.leave(3)
        trail.back(40)
        assertTrue(trail.canGoForward)
        trail.leave(5)
        assertFalse(trail.canGoForward)
        assertEquals(5, trail.back(70))
    }

    @Test fun theSamePlaceIsKeptOnceAndOldOnesFallAway() {
        val trail = JumpTrail<Int>()
        trail.leave(3)
        trail.leave(3)
        trail.back(9)
        assertFalse(trail.canGoBack)
        for (page in 1..80) trail.leave(page)
        var steps = 0
        while (trail.back(0) != null) steps++
        assertEquals(50, steps)
    }

    @Test fun theOfferOfTheWayBackLastsThreeTurnsAfterAJump() {
        var left = returnOfferAfter(0, jumped = true, turned = false, canReturn = true)
        assertEquals(RETURN_OFFER_TURNS, left)
        // Something that is neither a jump nor a turn leaves it as it is.
        assertEquals(left, returnOfferAfter(left, jumped = false, turned = false, canReturn = true))
        repeat(2) {
            left = returnOfferAfter(left, jumped = false, turned = true, canReturn = true)
            assertTrue(left > 0)
        }
        left = returnOfferAfter(left, jumped = false, turned = true, canReturn = true)
        assertEquals(0, left)
        assertEquals(0, returnOfferAfter(left, jumped = false, turned = true, canReturn = true))
        // A second jump offers it anew, and with no way back there is nothing to offer.
        assertEquals(RETURN_OFFER_TURNS, returnOfferAfter(1, jumped = true, turned = false, canReturn = true))
        assertEquals(0, returnOfferAfter(2, jumped = true, turned = false, canReturn = false))
    }
}
