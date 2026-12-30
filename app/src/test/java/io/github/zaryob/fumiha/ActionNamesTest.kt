package io.github.zaryob.fumiha

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library and the reader send their actions as words through one door, and the reader's door is
 * asked first. A word the reader answers to takes the library's action before it gets there: with
 * "elsewhere" a book that is only on another device opened a word lookup instead of saying so. The
 * reader's own lookup is sent under a name of its own, and the reader no longer answers to the
 * library's word.
 */
class ActionNamesTest {
    /** What a `when (command)` with its branches at [indent] answers to. */
    private fun answered(path: String, indent: Int): Set<String> =
        Regex("""(?m)^ {$indent}((?:"\w+"(?:\s*,\s*)?)+) ->""").findAll(File(path).readText())
            .flatMap { Regex("\"(\\w+)\"").findAll(it.groupValues[1]) }.map { it.groupValues[1] }.toSet()

    private fun sources(module: String): String =
        File("../$module/src/commonMain").walk().filter { it.extension == "kt" }
            .joinToString("\n") { it.readText() }

    private val library = answered("../data/src/commonMain/kotlin/io/github/zaryob/fumiha/state/Reducer.kt", 12)
    private val reader = answered("src/main/java/io/github/zaryob/fumiha/ReadingModel.kt", 12)
    private val librarySources = sources("library")
    private val readerSources = sources("reader")

    @Test
    fun theReaderDoesNotAnswerToTheWordTheLibrarySends() {
        // The reader is asked first, so it must not answer to the word the library sends a book under.
        assertTrue("elsewhere" in library)
        assertTrue("elsewhere:" in librarySources)
        assertFalse("elsewhere" in reader)
    }

    @Test
    fun theWordLookupIsSentUnderANameOfItsOwn() {
        assertTrue("wordElsewhere" in reader)
        assertTrue("wordElsewhere:" in readerSources)
        assertFalse("elsewhere:" in readerSources)
    }
}
