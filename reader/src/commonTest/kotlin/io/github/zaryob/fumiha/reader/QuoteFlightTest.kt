package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuoteFlightTest {
    private fun near(a: Float, b: Float) = abs(a - b) < 0.001f

    @Test
    fun theCardLeavesUnseenAndSmallAndLandsAsItLiesOnTheSheet() {
        val start = quoteFlightPose(0f)
        assertTrue(near(start.along, 0f) && near(start.alpha, 0f) && near(start.scale, .94f) && near(start.turn, 0f))
        val end = quoteFlightPose(1f)
        assertTrue(near(end.along, 1f) && near(end.alpha, 1f) && near(end.scale, 1f) && near(end.turn, 0f) && near(end.lifted, 0f))
    }

    @Test
    fun theCardIsWhollySeenAfterATenthOfItsFlight() {
        assertTrue(near(quoteFlightPose(.1f).alpha, 1f))
        assertTrue(quoteFlightPose(.05f).alpha in .4f..(.6f))
    }

    @Test
    fun theCardIsOnItsPlaceBeforeTheEndAndOnlySettlesAfter() {
        val arrived = quoteFlightPose(.84f)
        assertTrue(near(arrived.along, 1f) && near(arrived.lifted, 0f))
        // The last part is a small breath in its place.
        assertTrue(quoteFlightPose(.92f).scale > 1f)
    }

    @Test
    fun theCardRisesAboveTheStraightWayAndLeansAsItDoes() {
        val highest = (1..999).map { quoteFlightPose(it / 1000f) }.maxBy { it.lifted }
        assertTrue(highest.lifted > .99f)
        assertTrue(highest.turn < -2.4f)
        val from = Offset(100f, 400f)
        val to = Offset(900f, 200f)
        val at = quoteFlightCorner(from, to, highest, lift = 46f)
        val straight = from.y + (to.y - from.y) * highest.along
        assertTrue(near(straight - at.y, 46f * highest.lifted))
        assertEquals(to, quoteFlightCorner(from, to, quoteFlightPose(1f), lift = 46f))
        assertEquals(from, quoteFlightCorner(from, to, quoteFlightPose(0f), lift = 46f))
    }

    @Test
    fun timeOutsideTheFlightIsItsNearestEnd() {
        assertEquals(quoteFlightPose(0f), quoteFlightPose(-1f))
        assertEquals(quoteFlightPose(1f), quoteFlightPose(3f))
    }

    @Test
    fun wordsChosenLongAgoAreNotFlownFrom() {
        assertTrue(quoteSourceFresh(0))
        assertTrue(quoteSourceFresh(QUOTE_SOURCE_FRESH_MS))
        assertFalse(quoteSourceFresh(QUOTE_SOURCE_FRESH_MS + 1))
    }

    @Test
    fun onlyAQuoteSentToANotebookBesideTheBookRemembersItsWords() {
        val words = androidx.compose.ui.geometry.Rect(10f, 20f, 300f, 60f)
        QuoteFlight.takeSource()
        quoteLeavesWith(io.github.zaryob.fumiha.state.ADD_QUOTE_HERE, words)
        assertEquals(null, QuoteFlight.takeSource())
        quoteLeavesWith("noteTool", words)
        assertEquals(null, QuoteFlight.takeSource())
        quoteLeavesWith("scrapAdd:split", words)
        assertEquals(words, QuoteFlight.takeSource())
        // Taken once: a quote placed later for another reason does not fly from the same words.
        assertEquals(null, QuoteFlight.takeSource())
        quoteLeavesWith("scrapAdd:full", null)
        assertEquals(null, QuoteFlight.takeSource())
    }
}
