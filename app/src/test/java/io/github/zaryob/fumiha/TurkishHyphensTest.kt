package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.TurkishHyphens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurkishHyphensTest {
    private fun split(text: String) = TurkishHyphens.hyphenate(text).replace(TurkishHyphens.SOFT_HYPHEN, '-')

    @Test fun oneConsonantGoesWithTheNextSyllable() {
        assertEquals("bi-çim-de", split("biçimde"))
        assertEquals("ta-ra-fın-dan", split("tarafından"))
        assertEquals("ge-liş-me-le-ri", split("gelişmeleri"))
    }

    @Test fun twoConsonantsAreSplitBetweenThem() {
        assertEquals("dal-gın", split("dalgın"))
        assertEquals("an-ne-mi", split("annemi"))
    }

    @Test fun threeConsonantsBreakBeforeTheLast() {
        assertEquals("kork-tu", split("korktu"))
        assertEquals("Türk-çe-nin", split("Türkçenin"))
    }

    @Test fun dottedAndDotlessLettersAreVowelsInBothCases() {
        assertEquals("İs-tan-bul", split("İstanbul"))
        assertEquals("İS-TAN-BUL", split("İSTANBUL"))
        assertEquals("ya-ğı-şın", split("yağışın"))
        assertEquals("IR-MAK-LAR", split("IRMAKLAR"))
    }

    @Test fun neverBreaksBesideAnApostropheOrHyphen() {
        assertEquals("Ar-ra-kis'e", split("Arrakis'e"))
        assertEquals("Ar-ra-kis’in", split("Arrakis’in"))
        assertEquals("Ges-se-rit-Lon-ca", split("Gesserit-Lonca"))
        val tail = TurkishHyphens.hyphenate("Arrakis'e")
        assertFalse(tail.contains("${TurkishHyphens.SOFT_HYPHEN}'") || tail.contains("'${TurkishHyphens.SOFT_HYPHEN}"))
    }

    @Test fun leavesTwoLettersOnEachSide() {
        assertEquals(listOf(2, 4), TurkishHyphens.breaks("annemi"))
        assertEquals("ara-ba", split("araba"))
        assertEquals("oku-la", split("okula"))
        assertEquals("ki-tap", split("kitap"))
    }

    @Test fun shortWordsAreUntouched() {
        for (word in listOf("ata", "anne", "ev", "göz", "bir", "ağaç")) assertEquals(word, TurkishHyphens.hyphenate(word))
    }

    @Test fun numbersAddressesAndWordsWithDigitsAreUntouched() {
        for (word in listOf("1234567", "3.14159", "https://example.com/kitaplar", "ornek@posta.com", "www.kitaplarim.com",
            "dosya.txt", "COVID19dan", "a/b/cdefg", "Kitap2")) {
            assertEquals(word, TurkishHyphens.hyphenate(word))
        }
    }

    @Test fun otherScriptsAndMarkedWordsAreUntouched() {
        assertEquals("Привет", TurkishHyphens.hyphenate("Привет"))
        assertEquals("gel\u00adişme", TurkishHyphens.hyphenate("gel\u00adişme"))
        assertEquals("i\u0307stanbul", TurkishHyphens.hyphenate("i\u0307stanbul"))
    }

    @Test fun punctuationAroundAWordStaysWhereItIs() {
        assertEquals("“Dal-gın,", split("“Dalgın,"))
        assertEquals("(bi-çim-de)", split("(biçimde)"))
        assertEquals("dal-gın…", split("dalgın…"))
    }

    @Test fun wordsWithoutAVowelHaveNoBreak() {
        assertEquals(emptyList<Int>(), TurkishHyphens.breaks("pfrtsk"))
    }

    @Test fun recognisesTurkishTags() {
        assertTrue(TurkishHyphens.isTurkish("tr"))
        assertTrue(TurkishHyphens.isTurkish("TR-tr"))
        assertTrue(TurkishHyphens.isTurkish("tr_TR"))
        assertFalse(TurkishHyphens.isTurkish("en"))
        assertFalse(TurkishHyphens.isTurkish("trk"))
        assertFalse(TurkishHyphens.isTurkish(null))
    }

    @Test fun theScriptGoesBeforeTheHeadEnds() {
        val page = "<html><head><title>Çöl</title></head><body>x</body></html>".toByteArray()
        val result = String(withScriptInHead(page, "run();"), Charsets.UTF_8)
        assertTrue(result.indexOf("<script") in result.indexOf("</title>") until result.indexOf("</head>"))
        assertTrue(result.contains("run();"))
        assertTrue(result.endsWith("<body>x</body></html>"))
    }

    @Test fun aPageWithoutAHeadIsLeftAlone() {
        val page = "<html><body>x</body></html>".toByteArray()
        assertEquals(page.toList(), withScriptInHead(page, "run();").toList())
    }
}
