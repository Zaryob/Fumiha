package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PageCurlTest {
    private fun near(expected: Offset, actual: Offset) =
        assertTrue((expected - actual).getDistance() < .5f, "expected $expected, was $actual")

    private fun area(shape: List<Offset>): Float = abs(shape.indices.sumOf { i ->
        val a = shape[i]
        val b = shape[(i + 1) % shape.size]
        (a.x * b.y - b.x * a.y).toDouble()
    }.toFloat()) / 2

    @Test
    fun aPagePulledToTheLeftUncoversTheNextOne() {
        assertEquals(1, curlDelta(-20f, rightToLeft = false))
        assertEquals(-1, curlDelta(20f, rightToLeft = false))
    }

    @Test
    fun aBookFromRightToLeftIsPulledTheOtherWay() {
        assertEquals(1, curlDelta(20f, rightToLeft = true))
        assertEquals(-1, curlDelta(-20f, rightToLeft = true))
        assertEquals(0, curlDelta(0f, rightToLeft = true))
    }

    @Test
    fun aPageTakenByItsEdgeIsOverWhenTheFingerReachesTheOther() {
        assertEquals(.5f, curlGone(1000f, 500f, 1000f, toLeft = true))
        assertEquals(1f, curlGone(1000f, 0f, 1000f, toLeft = true))
        assertEquals(.5f, curlGone(0f, 500f, 1000f, toLeft = false))
    }

    @Test
    fun aPageTakenElsewhereHasAsFarToGoAsTheFingerHasRoom() {
        assertEquals(1f, curlGone(600f, 0f, 1000f, toLeft = true))
        // Too near the side it is pulled to: the way is never shorter than this, or a twitch would turn it.
        assertEquals(100f / 450f, curlGone(100f, 0f, 1000f, toLeft = true), .001f)
        // Back past where it was taken it lies flat, and goes no further.
        assertEquals(0f, curlGone(600f, 700f, 1000f, toLeft = true))
    }

    @Test
    fun aPageLetGoOfGoesOverPastTheMiddleOrWithAFlick() {
        assertTrue(curlFinishes(.51f, 0f))
        assertFalse(curlFinishes(.5f, 0f))
        assertFalse(curlFinishes(.2f, .3f))
        assertTrue(curlFinishes(.1f, .8f))
        assertFalse(curlFinishes(.1f, -.8f))
    }

    @Test
    fun noPageTakesLongerThanItMayToComeToRest() {
        for (step in 0..10) for (finishes in listOf(true, false)) assertTrue(curlSettleMs(step / 10f, finishes) in 120..300)
        assertTrue(curlSettleMs(.1f, false) < curlSettleMs(.5f, false))
    }

    @Test
    fun aSheetLiesFlatBeforeItIsTurnedAndIsGoneAfter() {
        assertEquals(1000f * 1600f, area(PageFold(1000f, 1600f, .0001f, lift = 0f).flat), 1000f)
        assertEquals(0f, area(PageFold(1000f, 1600f, 1f).flat), 1f)
        assertEquals(1000f * 1600f, area(PageFold(1000f, 1600f, 1f).gone), 1f)
    }

    @Test
    fun theFoldRunsMidwayBetweenTheCornerAndWhereItIsNow() {
        for (top in listOf(false, true)) for (tenth in 1..9) {
            val fold = PageFold(1000f, 1600f, tenth / 10f, tilt = 120f, fromTop = top)
            assertEquals(1000f - 200f * tenth, fold.lifted.x, .1f)
            near(fold.lifted, fold.seen(fold.corner))
            near(fold.middle, fold.seen(fold.middle))
            assertEquals(1000f * 1600f, area(fold.flat) + area(fold.gone), 200f)
        }
    }

    @Test
    fun aViewOfTheSystemsCurlsToThePageBesideItAndNotToOneFarOff() {
        assertTrue(curlsTo(4, 5))
        assertTrue(curlsTo(5, 4))
        assertTrue(curlsTo(4, 6))
        assertFalse(curlsTo(4, 4))
        assertFalse(curlsTo(4, 40))
    }

    @Test
    fun theSheetIsLiftedAtTheCornerItWasTakenNear() {
        assertTrue(PageFold(1000f, 1600f, .3f, tilt = 100f).lifted.y < 1600f)
        assertTrue(PageFold(1000f, 1600f, .3f, tilt = 100f, fromTop = true).lifted.y > 0f)
    }
}
