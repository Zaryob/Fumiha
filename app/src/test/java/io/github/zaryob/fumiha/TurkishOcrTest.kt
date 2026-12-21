package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.PageBox
import io.github.zaryob.fumiha.pdf.PdfPageText
import io.github.zaryob.fumiha.pdf.PdfTextBlock
import io.github.zaryob.fumiha.pdf.PdfTextLine
import io.github.zaryob.fumiha.pdf.PdfTextWord
import io.github.zaryob.fumiha.pdf.TurkishWords
import io.github.zaryob.fumiha.pdf.turkishOcrFixes
import io.github.zaryob.fumiha.pdf.withTurkishLetters

import io.github.zaryob.fumiha.engine.firstLetterIsSmall
import io.github.zaryob.fumiha.engine.letterIsDotless
import io.github.zaryob.fumiha.engine.mayOpenWithSmallI
import io.github.zaryob.fumiha.engine.restoreDotlessI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TurkishOcrTest {
    private fun page(vararg lines: String) = PdfPageText(1000, 1400, listOf(PdfTextBlock(lines.map { text ->
        PdfTextLine(text, PageBox(0f, 0f, 900f, 30f), words = text.split(' ').map { PdfTextWord(it, PageBox(0f, 0f, 10f, 30f)) })
    })), recognized = true)

    @Test fun lettersTheRecognitionMisreadAreRestored() {
        assertEquals("Çocuklar ıslak kaldırımda koşuşuyor.", turkishOcrFixes("Çocuklar 1slak kaldırımda koşuşuyor."))
        assertEquals("söndüğünde", turkishOcrFixes("söndüğűnde"))
        assertEquals("ŞİMŞEKLE BİRLİKTE, İNCE", turkishOcrFixes("şİMŞEKLE BİRLİKTE, iNCE"))
    }

    @Test fun numbersAndOrdinaryWordsAreLeftAlone() {
        val text = "1. bölüm, 12 sayfa, 1a maddesi, 3/1 oranı, 2021'de ve 10.000 kişi."
        assertEquals(text, turkishOcrFixes(text))
        assertEquals("Şu iki şey: ABD ve aB.", turkishOcrFixes("Şu iki şey: ABD ve aB."))
    }

    @Test fun onlyATurkishPageIsChangedAndEveryWordKeepsItsLength() {
        val turkish = page("Şubat ayının soğuk bir sabahında", "Çocuklar 1slak kaldırımda koşuşuyor.")
        val fixed = turkish.withTurkishLetters()
        assertEquals("Çocuklar ıslak kaldırımda koşuşuyor.", fixed.blocks[0].lines[1].text)
        assertEquals("ıslak", fixed.blocks[0].lines[1].words[1].text)
        val words = { text: PdfPageText -> text.blocks.flatMap { it.lines }.flatMap { it.words }.map { it.text.length } }
        assertEquals(words(turkish), words(fixed))
        val other = page("Kossuth tér 1, Győr", "A 1slak test page in English.")
        assertSame(other, other.withTurkishLetters())
        val native = turkish.copy(recognized = false)
        assertSame(native, native.withTurkishLetters())
    }

    private val words by lazy { TurkishWords(java.io.File("src/main/assets/dictionaries/tr.dawg").readBytes()) }

    @Test fun theDictionaryKnowsTurkishWordsAndNothingElse() {
        for (word in listOf("kaldırımda", "ışıklar", "sıradan", "ayının", "güvercin", "öğretmen", "ve", "bir")) assertEquals(word, true, words.has(word))
        for (word in listOf("kaldrmda", "ışiklar", "sradan", "kapidan", "ışık1ar", "")) assertEquals(word, false, words.has(word))
    }

    @Test fun aDotlessIThatWasNotSeenIsRestoredWhereOnlyOneWordFits() {
        val misread = "Çocuklar ıslak kaldrmda koşuşuyor, Işiklar söndü, sradan bir gün, kapidan çıktı."
        assertEquals("Çocuklar ıslak kaldırımda koşuşuyor, Işıklar söndü, sıradan bir gün, kapıdan çıktı.",
            turkishOcrFixes(misread, words))
        assertEquals("KALDIRIMDA", turkishOcrFixes("KALDRMDA", words))
    }

    @Test fun wordsTheDictionaryKnowsOrThatAreNotTurkishAreLeftAlone() {
        val text = "Paul, Jessica ve Arrakis; iki kişi bir ilin içinde. Duke Leto Atreides, Kuisatz Haderah."
        assertEquals(text, turkishOcrFixes(text, words))
    }

    @Test fun turkishLettersReadWithoutTheirMarksAreRestored() {
        assertEquals("Ağaçların gölgesinde oturan şoför, şoför.", turkishOcrFixes("Ağaçların gölgesinde oturan şofoor, şofor.", words))
        assertEquals("GÖĞE YÜKSELDİ, döküyordu, sürüsünü, camlarına, yaşlı", turkishOcrFixes("GÜĞE YÜKSELDİ, dökiiyordu, süriüsünü, camlarnna, yaşh", words))
        assertEquals("üzüm, güneşin, şoför, gözlüğünü", turkishOcrFixes("üzũm, güneșin, şofồr, gözlūğünü", words))
    }

    @Test fun anIInTheWrongSizeOrReadAsAnotherLetterIsRestored() {
        assertEquals("YÜKSELDİ. YÜKSELDİ. göl balığı", turkishOcrFixes("YÜKSELDÍ. YÜKSELDi. göl balığI", words))
        assertEquals("Yaşlı öğretmen, camlarına, Ilık süt", turkishOcrFixes("Yaşlh öğretmen, camlaruna, Ilhk süt", words))
        assertEquals("İzmir, iPhone, McDonald, ABD", turkishOcrFixes("İzmir, iPhone, McDonald, ABD", words))
        assertEquals("İğneada'dan, İğneada'dan, Ankara'ya ve 'gel' dedi", turkishOcrFixes("Îğneada'dan, iğneada'dan, ankara'ya ve 'gel' dedi", words))
    }

    @Test fun aDotlessIIsLookedForBeforeAnyOtherLetter() {
        // With one more letter changed "kaldrmda" could also be "kaldırında"; with only the ı it is one word.
        assertEquals("kaldırımda", turkishOcrFixes("kaldrmda", words))
    }

    @Test fun aWordThatBeginsWithACapitalIsOnlyGivenItsDotlessI() {
        assertEquals("Duke Leto ve Sut", turkishOcrFixes("Duke Leto ve Sut", words))
    }

    @Test fun aCapitalIMayBeADotlessIOnlyInsideASentenceAndInATurkishWord() {
        assertTrue(mayOpenWithSmallI("Islak", "Çocuklar", words))
        assertTrue(mayOpenWithSmallI("Ilık,", "bir", words))
        assertFalse(mayOpenWithSmallI("Islak", "durdu.", words))
        assertFalse(mayOpenWithSmallI("Islak", "dedi: «", words))
        assertFalse(mayOpenWithSmallI("Islak", null, words))
        assertFalse(mayOpenWithSmallI("Isparta'dan", "Dün", words))
        assertFalse(mayOpenWithSmallI("ISLAK", "bir", words))
        assertFalse(mayOpenWithSmallI("Islak", "bir", null))
    }

    /** A line of print 40 pixels high, small letters from row 16 and capitals from row 4, to row 34. */
    private fun printed(firstTop: Int): (Int, Int) -> Boolean {
        val letters = buildList {
            add(Triple(10, 14, firstTop))
            for (x in 20 until 200 step 12) add(Triple(x, x + 8, if (x % 60 == 20) 4 else 16))
        }
        val specks = setOf(5 to 30, 150 to 2)
        return { x, y -> (x to y) in specks || letters.any { (from, to, top) -> x in from until to && y in top until 34 } }
    }

    @Test fun theHeightOfTheFirstLetterTellsADotlessIFromACapital() {
        assertTrue(firstLetterIsSmall(printed(16), 0, 40, 0, 200, 9, 60))
        assertFalse(firstLetterIsSmall(printed(4), 0, 40, 0, 200, 9, 60))
        assertFalse(firstLetterIsSmall(printed(16), 0, 6, 0, 200, 9, 60))
    }

    @Test fun aDotOverTheLetterTellsAnIFromADotlessI() {
        val dotted = printed(16).let { ink -> { x: Int, y: Int -> ink(x, y) || x in 10 until 14 && y in 9 until 13 } }
        assertTrue(letterIsDotless(printed(16), 0, 40, 0, 200, 9, 15))
        assertFalse(letterIsDotless(dotted, 0, 40, 0, 200, 9, 15))
        // A capital I has no dot either, and its stroke runs down unbroken.
        assertTrue(letterIsDotless(printed(4), 0, 40, 0, 200, 9, 15))
        assertFalse(letterIsDotless(printed(16), 0, 40, 0, 200, 15, 19))
    }

    @Test fun anIPrintedWithoutADotIsReadAsADotlessI() {
        assertEquals("ılgın", restoreDotlessI("ilgın", words) { it == 0 })
        assertEquals("Hanım,", restoreDotlessI("Hanim,", words) { it == 3 })
        assertEquals("dükkânların", restoreDotlessI("dükkânlarin", words) { true })
        assertEquals("ilgın", restoreDotlessI("ilgın", words) { false })
        // A word read right is left alone, however its letters look.
        assertEquals("sinir", restoreDotlessI("sinir", words) { true })
        assertEquals("kalite", restoreDotlessI("kalite", words) { true })
        assertEquals("ilgın", restoreDotlessI("ilgın", null) { true })
    }

    @Test fun aCapitalIIsToldFromAnİByItsDot() {
        assertEquals("Isparta'dan", restoreDotlessI("İsparta'dan", words) { true })
        assertEquals("İsparta'dan", restoreDotlessI("İsparta'dan", words) { false })
        assertEquals("Isparta'dan", restoreDotlessI("lsparta'dan", words) { true })
        assertEquals("İğneada'dan", restoreDotlessI("lğneada'dan", words) { false })
        assertEquals("İĞNEADA", restoreDotlessI("İĞNEADA", words) { true })
    }

    @Test fun aCapitalIReadAsAnLIsRestored() {
        assertEquals("Dün Isparta'dan, İğneada'dan; Ilık süt", turkishOcrFixes("Dün lsparta'dan, lğneada'dan; llık süt", words))
        assertEquals("Isparta ve İzmir", turkishOcrFixes("Isparta ve İzmir", words))
        assertEquals("ilk lise", turkishOcrFixes("ilk lise", words))
    }

    @Test fun anIReadForADotlessIIsLookedForBeforeTheOtherWayRound() {
        assertEquals("ayının dükkânların", turkishOcrFixes("ayınin dükkânlarin", words))
    }

    @Test fun theStrokesOfAnIOrAnLAreRestoredInANameToo() {
        assertEquals("Ilık süt, gülümsedi", turkishOcrFixes("Ihk süt, güiümsedi", words))
    }
}
