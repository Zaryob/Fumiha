package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationPacksTest {
    @Test
    fun everyLanguageSaysHowItsPackIs() {
        val packs = packStates(setOf("en", "tr"), mapOf("de" to PACK_COMING, "fr" to PACK_WIFI, "en" to PACK_COMING))
        assertEquals(TRANSLATION_LANGUAGES.map { it.code }.toSet(), packs.keys)
        assertEquals(listOf(PACK_HERE, PACK_HERE, PACK_COMING, PACK_WIFI, PACK_NONE), listOf("en", "tr", "de", "fr", "es").map { packs[it] })
        assertEquals(packs, initialCatalogState().update("r.translate.packs" to packs).packStates())
        assertTrue(initialCatalogState().packStates().isEmpty())
    }

    @Test
    fun anotherLanguageIsOfferedOnlyWhenItCanBeTranslatedNow() {
        val packs = packStates(setOf("en", "tr"), emptyMap())
        assertEquals("en", otherTarget("tr", "de", packs))
        assertEquals("tr", otherTarget("en", "de", packs))
        assertNull(otherTarget("fr", "de", packs))
        assertNull(otherTarget("tr", "en", packStates(setOf("tr"), emptyMap())))
        assertNull(otherTarget("tr", "de", emptyMap()))
    }

    @Test
    fun aPackIsAnnouncedOnlyWhenItsTranslationIsNotOnTheScreen() {
        val reading = initialCatalogState().update("screen" to "reader", "r.translate.src" to "tr", "r.translate.dst" to "de",
            "r.tool.mode" to null, "r.split" to null)
        assertFalse(reading.translationAwaits(listOf("de")))
        assertTrue(reading.update("r.tool.mode" to "translate").translationAwaits(listOf("de")))
        assertTrue(reading.update("r.split" to "translate").translationAwaits(listOf("de", "tr")))
        assertFalse(reading.update("r.tool.mode" to "translate", "r.translate.dst" to "fr").translationAwaits(listOf("de")))
    }
}
