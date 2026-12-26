package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class OfflineTranslatorTest {

    @Test
    fun normalizeTranslationLangAcceptsSupportedCodesAndFallsBackCleanly() {
        assertEquals("en", normalizeTranslationLang("EN-US", "tr"))
        assertEquals("tr", normalizeTranslationLang("tr_TR", "en"))
        assertEquals("ja", normalizeTranslationLang("ja", "en"))
        assertEquals("tr", normalizeTranslationLang("xx", "tr"))
        assertEquals("en", normalizeTranslationLang("", "en"))
    }

    @Test
    fun detectTranslationSourceLanguageResolvesMetadataScriptsAndStopwords() {
        assertEquals("tr" to null, detectTranslationSourceLanguage("Bu kitap sessiz bir bahçe üzerine yazılmıştır ve çok güzeldir."))
        assertEquals("en" to null, detectTranslationSourceLanguage("The quiet moss grows along the stone wall with soft green leaves."))
        assertEquals("ja" to null, detectTranslationSourceLanguage("静かな庭の苔についての物語です。"))
        assertEquals("de" to null, detectTranslationSourceLanguage("Der stille Garten und die grünen Blätter auf der Straße."))
        assertEquals("fr" to null, detectTranslationSourceLanguage(" text ", metadataLang = "fr-FR"))
        // Unsupported metadata language surfaces warning tag when text does not match another supported script.
        val (supported, unsupported) = detectTranslationSourceLanguage("", metadataLang = "el")
        assertNull(supported)
        assertEquals("el", unsupported)
    }

    @Test
    fun splitTranslationChunksPreservesParagraphsAndRespectsLimit() {
        assertTrue(splitTranslationChunks("   ").isEmpty())
        assertEquals(listOf("Hello world"), splitTranslationChunks("Hello world", maxChunkChars = 100))

        val p1 = "A".repeat(40)
        val p2 = "B".repeat(40)
        val p3 = "C".repeat(40)
        val chunks = splitTranslationChunks("$p1\n\n$p2\n\n$p3", maxChunkChars = 90)
        assertEquals(2, chunks.size)
        assertEquals("$p1\n\n$p2", chunks[0])
        assertEquals(p3, chunks[1])

        val longText = List(30) { "word$it" }.joinToString(" ")
        val wordChunks = splitTranslationChunks(longText, maxChunkChars = 60)
        assertTrue(wordChunks.size >= 3)
        assertTrue(wordChunks.all { it.length <= 60 })
        assertEquals(longText, wordChunks.joinToString(" "))
    }

    @Test
    fun aDownloadIsGivenUpOnceTheConnectionStaysGone() {
        val failure = runCatching {
            runBlocking { withTimeout(5_000) { failWhenGone({ false }, { awaitCancellation() }, patience = 3, pause = 10) } }
        }.exceptionOrNull()
        assertTrue("$failure", failure is java.io.IOException)
    }

    @Test
    fun aConnectionThatOnlyBlinksDoesNotEndTheDownload() {
        var looks = 0
        var done = false
        runBlocking {
            failWhenGone({ looks++ % 2 == 0 }, { delay(150); done = true }, patience = 3, pause = 10)
        }
        assertTrue(done)
    }
}
