package io.github.zaryob.fumiha

import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitSpeechTest {
    private val rate = 44_100

    /** Tones and silences by turns, in milliseconds, beginning with a silence. */
    private fun sound(vararg lengths: Int): ShortArray = lengths.flatMapIndexed { at, length ->
        List(length * rate / 1000) { i -> if (at % 2 == 1) (9_000 * sin(i * .05)).toInt().toShort() else 0 }
    }.toShortArray()

    private fun ShortArray.millis() = size * 1000 / rate

    @Test fun silenceAtBothEndsIsLetGo() {
        val within = speechWithin(sound(400, 1000, 500), rate)
        assertTrue("$within", abs(within.count() * 1000 / rate - 1120) < 25)
    }

    @Test fun sentencesAreCutInTheSilenceBetweenThemAndNotAtAComma() {
        val pieces = checkNotNull(splitSpeech(sound(400, 900, 120, 900, 350, 2000, 500), listOf(19, 20), rate))
        assertEquals(2, pieces.size)
        assertTrue("${pieces[0].millis()}", abs(pieces[0].millis() - 2040) < 30)
        assertTrue("${pieces[1].millis()}", abs(pieces[1].millis() - 2120) < 30)
    }

    @Test fun sentencesWithoutASilenceBetweenThemAreLeftWhole() = assertNull(splitSpeech(sound(400, 4000, 500), listOf(20, 20), rate))
}
