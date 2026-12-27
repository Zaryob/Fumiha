package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What reaches the strips an iPhone keeps along its edges, and how far it is drawn into them. */
class ScreenEdgesTest {
    private val upright = EdgeReach(top = 62f, bottom = 34f)
    private val onSide = EdgeReach(left = 62f, right = 30f)

    @Test
    fun aMenuAtTheFootReachesBehindTheHomeBarAlone() {
        assertEquals(EdgeReach(bottom = 34f), edgeReach(0f, 640f, 402f, 840f, 402f, 874f, upright))
    }

    @Test
    fun aSheetAsTallAsThePageGoesUnderTheClockToo() {
        assertEquals(EdgeReach(top = 62f, bottom = 34f), edgeReach(0f, 62f, 402f, 840f, 402f, 874f, upright))
    }

    @Test
    fun aFieldBesideTheCameraReachesTheEdgeOnItsOwnSide() {
        assertEquals(EdgeReach(left = 62f), edgeReach(62f, 0f, 312f, 348f, 874f, 402f, onSide))
        assertEquals(EdgeReach(right = 30f), edgeReach(776f, 0f, 844f, 402f, 874f, 402f, onSide))
    }

    @Test
    fun aCardInTheMiddleAndAScreenWithoutStripsReachNothing() {
        assertTrue(edgeReach(10f, 300f, 392f, 500f, 402f, 874f, upright).none)
        assertTrue(edgeReach(0f, 0f, 402f, 874f, 402f, 874f, EdgeReach()).none)
    }
}
