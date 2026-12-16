package io.github.zaryob.fumiha.prototype.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
