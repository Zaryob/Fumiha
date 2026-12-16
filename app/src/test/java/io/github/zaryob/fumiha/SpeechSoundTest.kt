package io.github.zaryob.fumiha

import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeechSoundTest {
    @get:Rule val files = TemporaryFolder()
    private val rate = 44_100

    private fun tone(hertz: Double, loud: Double, millis: Int = 1000) = ShortArray(rate * millis / 1000) { (loud * sin(2 * PI * hertz * it / rate)).toInt().toShort() }
    private fun ShortArray.level() = drop(size / 4).let { part -> sqrt(part.sumOf { it.toDouble() * it } / part.size) }
    private fun decibels(a: ShortArray, b: ShortArray) = 20 * log10(a.level() / b.level())

    @Test fun onlyTheEdgesAreSoftened() {
        val sound = tone(300.0, 9_000.0)
        val soft = softenEdges(sound.copyOf(), rate)
        val edge = rate * 8 / 1000
        assertEquals(0, soft.first().toInt())
        assertEquals(0, soft.last().toInt())
        assertArrayEquals(sound.copyOfRange(edge, sound.size - edge), soft.copyOfRange(edge, soft.size - edge))
        assertEquals(1, softenEdges(shortArrayOf(5), rate).size)
    }

    @Test fun whereSomethingIsSaidIsFound() {
        val within = speechWithin(ShortArray(rate * 4 / 10) + tone(200.0, 9_000.0) + ShortArray(rate / 2), rate)
        assertTrue("$within", abs(within.first - rate * 4 / 10) <= rate / 50 && abs(within.count() - rate) <= rate / 50)
    }

    @Test fun keptSpeechComesBackSampleForSample() {
        val kept = PreparedSpeech(files.newFolder())
        val sound = ShortArray(50_000) { (it * 7_919).toShort() }
        val key = kept.key("M4", "<tr>Merhaba.</tr>", true)
        assertNull(kept.read(key))
        kept.write(key, sound, rate, draft = true)
        assertTrue(!kept.has(key) && kept.has(key, draft = true))
        assertArrayEquals(sound, kept.read(key))
        val better = sound.reversedArray()
        kept.write(key, better, rate)
        assertTrue(kept.has(key) && !kept.has(key, draft = true))
        assertArrayEquals(better, kept.read(key))
        assertNotEquals(key, kept.key("M3", "<tr>Merhaba.</tr>", true))
    }

    @Test fun aFileCutOffIsNotPlayed() {
        val folder = files.newFolder()
        val kept = PreparedSpeech(folder)
        val key = kept.key("M4", "x", true)
        kept.write(key, ShortArray(1_000) { it.toShort() }, rate)
        val file = folder.walk().single(File::isFile)
        file.writeBytes(file.readBytes().copyOf(500))
        assertNull(kept.read(key))
        assertTrue(!file.exists())
    }

    @Test fun whatEarlierVersionsKeptIsLetGo() {
        val folder = files.newFolder()
        val kept = PreparedSpeech(folder)
        val old = File(folder, "ab").apply { mkdirs() }.resolve("abcd.snd").apply { writeText("aac") }
        val keys = List(3) { kept.key("M4", "$it", true) }
        keys.forEachIndexed { at, key ->
            kept.write(key, ShortArray(1_000), rate)
            folder.walk().filter { it.name.startsWith(key) }.single().setLastModified(1_000_000L * (at + 1))
        }
        kept.trim(limit = 4_100)
        assertTrue(!old.exists())
        assertEquals(listOf(false, true, true), keys.map { kept.has(it) })
    }

    @Test fun softeningLowersTheHissAndLeavesTheVoice() {
        val voice = tone(400.0, 8_000.0)
        assertTrue(abs(decibels(softened(voice, rate), voice)) < .3)
        val speech = tone(2_500.0, 5_000.0)
        assertTrue("${decibels(softened(speech, rate), speech)}", abs(decibels(softened(speech, rate), speech)) < 1)
        val hiss = tone(8_000.0, 8_000.0)
        val less = decibels(softened(hiss, rate), hiss)
        assertTrue("$less", less in -7.0..-2.0)
        val loud = ShortArray(rate) { if (it / 40 % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        assertEquals(loud.size, softened(loud, rate).size)
    }

    @Test fun sentencesSpokenInOneGoArePartedWhereTheVoiceRests() {
        // Said for so many tenths of a second each, with a rest after it; the second has a comma in it.
        fun spoken(vararg parts: Pair<Double, Double>) = parts.fold(ShortArray(0)) { all, (said, rest) -> all + tone(200.0, 9_000.0, (said * 1000).toInt()) + ShortArray((rate * rest).toInt()) }
        val sound = spoken(.5 to .3, 1.0 to .2, 1.0 to .3, .4 to .3, .9 to .0)
        val cuts = sentenceCuts(sound, rate, listOf(5, 20, 4, 9))
        val places = listOf(.65, 3.15, 3.85)
        assertEquals(places.size, cuts.size)
        for ((place, cut) in places.zip(cuts)) assertEquals(place, cut / rate.toDouble(), .03)
        // The third runs into the fourth: only what comes before is certain.
        assertEquals(1, sentenceCuts(spoken(1.0 to .3, 2.5 to .3, 1.0 to .0), rate, listOf(10, 10, 15, 10)).size)
        assertEquals(emptyList<Int>(), sentenceCuts(tone(2_000.0, 9_000.0), rate, listOf(10, 10)))
        assertEquals(emptyList<Int>(), sentenceCuts(ShortArray(rate), rate, listOf(10, 10)))
    }

    @Test fun whatWasPreparedIsNotCountedAgain() {
        val tr = java.util.Locale.forLanguageTag("tr")
        val kept = PreparedSpeech(files.newFolder())
        val texts = listOf("Kapıyı açtı.", "Kimse yoktu.", "Geri döndü.")
        assertEquals(texts.sumOf { it.length }, kept.lettersLeft(texts, NEURAL_VOICE + "M3", tr))
        kept.write(kept.key("M3", neuralPrompt(texts[0], tr), true), ShortArray(10), rate)
        // A draft made while it was listened to is made again in full quality.
        kept.write(kept.key("M3", neuralPrompt(texts[1], tr), true), ShortArray(10), rate, draft = true)
        assertEquals(texts[1].length + texts[2].length, kept.lettersLeft(texts, NEURAL_VOICE + "M3", tr))
        assertEquals(texts.sumOf { it.length }, kept.lettersLeft(texts, NEURAL_VOICE + "F1", tr))
    }
}
