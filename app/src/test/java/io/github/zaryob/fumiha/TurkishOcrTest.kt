package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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
}
