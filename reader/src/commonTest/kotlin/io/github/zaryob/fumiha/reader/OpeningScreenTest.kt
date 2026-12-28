package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpeningScreenTest {
    @Test fun theCoverIsAsHighAsDrawnUprightAndOnItsSide() {
        assertEquals(390.dp, openingCoverHeight(1150.dp))
        assertTrue(abs(openingCoverHeight(862.6.dp).value - 316.5f) < 0.5f)
    }

    @Test fun aLowerWindowGetsASmallerCover() {
        assertTrue(openingCoverHeight(OpeningDrawnFrom) < 180.dp)
    }

    @Test fun thePageStandsAboveTheMiddleButNeverPastTheTop() {
        assertEquals(190, openingTop(free = 500, lift = 60))
        assertEquals(0, openingTop(free = 80, lift = 60))
        assertEquals(0, openingTop(free = -40, lift = 60))
    }
}
