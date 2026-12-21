package io.github.zaryob.fumiha

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tour's words are written for English, Turkish and Japanese, not translated word for word:
 * every name the English file has, those two have, and nothing else. Their step lines are all there.
 */
class TourTranslationsTest {
    private val root: File = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }

    private fun names(file: File): Set<String> =
        Regex("<(string|string-array)\\s+name=\"([^\"]+)\"").findAll(file.readText())
            .map { it.groupValues[2] }
            .toSet()

    private fun check(folder: String) {
        val base = File(root, "$folder/src/commonMain/composeResources")
        val english = names(File(base, "values/tour_strings.xml"))
        assertEquals("Turkish is missing names from $folder", english, names(File(base, "values-tr/tour_strings.xml")))
        assertEquals("Japanese is missing names from $folder", english, names(File(base, "values-ja/tour_strings.xml")))
        assertTrue("no tour strings in $folder", english.isNotEmpty())
    }

    @Test
    fun theTourHasTheSameWordsInAllThreeLanguages() {
        check("reader")
        check("library")
    }

    @Test
    fun allSevenStepsAreWrittenInAllThreeLanguages() {
        val steps = (1..7).map { "tour_step_$it" }.toSet()
        val base = File(root, "reader/src/commonMain/composeResources")
        assertTrue(names(File(base, "values/tour_strings.xml")).containsAll(steps))
        assertTrue(names(File(base, "values-tr/tour_strings.xml")).containsAll(steps))
        assertTrue(names(File(base, "values-ja/tour_strings.xml")).containsAll(steps))
    }
}
