package io.github.zaryob.fumiha.pdf

import io.github.zaryob.fumiha.engine.speechPageTurns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfSpeechTextTest {
    private fun line(text: String, top: Float = 0f) = PdfTextLine(text, PageBox(0f, top, 100f, top + 10f))
    private fun page(vararg blocks: PdfTextBlock, recognized: Boolean = true) =
        PdfPageText(100, 100, blocks.toList(), recognized)

    @Test fun wrappedWordIsJoinedWithoutHyphen() {
        val text = page(PdfTextBlock(listOf(line("Bu kita-"), line("bı okudum.")))).speechText()
        assertEquals("Bu kitabı okudum.", text)
    }

    @Test fun hyphenBeforeCapitalOrAfterNonLetterIsKept() {
        assertFalse(wrapsWord("Türk-", "İslam sentezi"))
        assertFalse(wrapsWord("1990 -", "sonra"))
        assertTrue(wrapsWord("yalnız-", "ca"))
        val text = page(PdfTextBlock(listOf(line("Türk-"), line("İslam sentezi")))).speechText()
        assertEquals("Türk- İslam sentezi", text)
    }

    @Test fun blocksBecomeParagraphsInOrderAndLinesJoinWithSpaces() {
        val text = page(
            PdfTextBlock(listOf(line("İlk satır"), line("ikinci satır"))),
            PdfTextBlock(listOf(line("Yeni paragraf."))),
        ).speechText()
        assertEquals("İlk satır ikinci satır\n\nYeni paragraf.", text)
    }

    @Test fun embeddedTextAlsoJoinsWrappedWords() {
        val text = page(PdfTextBlock(listOf(line("oku-"), line("yucu"))), recognized = false).speechText()
        assertEquals("okuyucu", text)
    }

    @Test fun figureBlocksAreNotSpoken() {
        val figure = PdfTextBlock(listOf(PdfTextLine("Şekil içi yazı", PageBox(0f, 0f, 50f, 50f), isFigure = true)))
        assertEquals("", page(figure).speechText())
        assertEquals("Metin paragrafı.", page(figure, PdfTextBlock(listOf(line("Metin paragrafı.", 60f)))).speechText())
    }

    @Test fun sentenceIsMarkedOnTheLinesItRunsThrough() {
        val block = page(
            PdfTextBlock(listOf(line("Birinci cümle bit-", 0f), line("ti. İkinci cümle", 10f), line("burada biter.", 20f))),
        ).speechBlocks().single()
        assertEquals("Birinci cümle bitti. İkinci cümle burada biter.", block.text)
        val second = block.text.indexOf("İkinci")
        assertEquals(listOf(0f, 10f), block.boxes(0, second - 1).map { it.top })
        assertEquals(listOf(10f, 20f), block.boxes(second, block.text.length).map { it.top })
    }

    @Test fun sentenceMarksOnlyItsPartOfALineItSharesWithAnother() {
        val block = page(PdfTextBlock(listOf(line("Kısa. Uzun olan", 0f), line("cümle bu.", 10f)))).speechBlocks().single()
        val first = block.boxes(0, 5).single()
        assertEquals(0f, first.left, 0.01f)
        assertEquals(100f * 5 / 15, first.right, 0.01f)
        val second = block.boxes(6, block.text.length)
        assertEquals(100f * 6 / 15, second.first().left, 0.01f)
        assertEquals(100f, second.first().right, 0.01f)
        assertEquals(listOf(0f, 100f), second.last().let { listOf(it.left, it.right) })
    }

    @Test fun ocrRepairsBrokenBlocksAndOmitsMarginNumbers() {
        val data = page(
            PdfTextBlock(listOf(line("17", 0f))),
            PdfTextBlock(listOf(line("Aynı cüm\u00ad", 18f))),
            PdfTextBlock(listOf(line("le başka", 31f))),
            PdfTextBlock(listOf(line("bir blokta bit‐", 45f), line("ti . Sonra.", 58f))),
            PdfTextBlock(listOf(line("— 18 —", 89f))),
        )
        assertEquals("Aynı cümle başka bir blokta bitti. Sonra.", data.speechText())
        val sentences = data.speechSentences(1, java.util.Locale.forLanguageTag("tr"), 75f to 61f)
        assertEquals(listOf(true, false), sentences.map { it.before })
        assertEquals(listOf(18f, 31f, 45f, 58f), sentences.first().boxes.map { it.top })
    }

    @Test fun labelledPageNumbersStayOutOfNarrationButBodyNumbersRemain() {
        val numbers = listOf("— 17 —", "Sayfa 17", "s. 17", "Page 17 of 241", "17 / 241", "XVII", "17 | Bölüm", "Başlık • 17")
        for (number in numbers) {
            val text = page(PdfTextBlock(listOf(
                line(number, 6f), line("1984", 30f), line("yılında 17. kattan indi.", 44f), line(number, 83f),
            )))
            assertEquals(number, "1984 yılında 17. kattan indi.", text.speechText())
        }
        assertEquals("17", page(PdfTextBlock(listOf(PdfTextLine("17", null)))).speechText())
    }

    @Test fun markedFootnotesAreSkippedAcrossBlocksWithoutChangingSearchOrHighlights() {
        fun small(text: String, top: Float) = PdfTextLine(text, PageBox(2f, top, 89f, top + 6f))
        for (recognized in listOf(true, false)) {
            val text = page(
                PdfTextBlock(listOf(line("İlk satır", 22f), line("burada biter.", 35f))),
                PdfTextBlock(listOf(small("¹ Kaynağın ilk satırı", 65f))),
                PdfTextBlock(listOf(small("ve devamı.", 73f), small("[2] Başka bir not.", 82f))),
                PdfTextBlock(listOf(line("Sayfa 9", 89f))),
                recognized = recognized,
            )
            val sentence = text.speechSentences(9, java.util.Locale.forLanguageTag("tr")).single()
            assertEquals("İlk satır burada biter.", sentence.text)
            assertEquals(listOf(22f, 35f), sentence.boxes.map { it.top })
            assertTrue(text.text.contains("Kaynağın"))
        }
    }

    @Test fun aNumberedListNearTheBottomIsStillRead() {
        val text = page(PdfTextBlock(listOf(
            line("Gerekli malzemeler", 47f), line("1. Bir kâğıt", 60f), line("2. Bir kalem", 73f),
        )))
        assertEquals("Gerekli malzemeler 1. Bir kâğıt 2. Bir kalem", text.speechText())
    }

    @Test fun runningTitlesAndPageNotesDoNotInterruptASentence() {
        val locale = java.util.Locale.forLanguageTag("tr")
        fun sample(header: String, body: String, footer: String) = page(
            PdfTextBlock(listOf(line(header, 1f))),
            PdfTextBlock(listOf(line(body, 37f))),
            PdfTextBlock(listOf(line("* Çevirmenin notu.", 70f))),
            PdfTextBlock(listOf(line(footer, 88f))),
        )
        val first = sample("8  Aynı Bölüm", "Bir sonraki", "Yazar Adı")
        val second = sample("Aynı Bölüm  9", "sayfada devam.", "Başka Bir Başlık")
        val a = PdfSpeechMargins(first, "Başka Bir Başlık", "Yazar Adı")
        val b = PdfSpeechMargins(second, "Başka Bir Başlık", "Yazar Adı")
        val pages = PdfSpeechPages()
        assertTrue(pages.accept(first.speechSentences(8, locale, running = a.omitted(b.keys))).isEmpty())
        val sentence = pages.accept(second.speechSentences(9, locale, running = b.omitted(a.keys))).single()
        assertEquals("Bir sonraki sayfada devam.", sentence.text)
        assertEquals(9, sentence.continuations.single().second.page)
        assertEquals("8 Aynı Bölüm", first.speechBlocks(a.omitted(emptySet())).first().text)
    }

    @Test fun nextPageCompletesOnlyTheUnfinishedSentence() {
        val pages = PdfSpeechPages()
        fun read(n: Int, text: String) = pages.accept(
            page(PdfTextBlock(listOf(line(text, 30f)))).speechSentences(n, java.util.Locale.forLanguageTag("tr")))
        assertEquals(listOf("İlk."), read(1, "İlk. Bu oku-").map { it.text })
        assertEquals(listOf(1 to "Bu okuyucu geldi.", 2 to "Sonra gitti."),
            read(2, "yucu geldi. Sonra gitti. Başka bir").map { it.page to it.text })
        assertEquals(listOf("Başka bir gün."), read(3, "gün. Son").map { it.text })
        assertEquals(listOf("Son"), pages.accept(emptyList()).map { it.text })
        assertTrue(pages.accept(emptyList()).isEmpty())
    }

    @Test fun unreadableEmbeddedFontFallsBackToOcr() {
        fun readable(text: String) = PdfTextLayout(100, 100, listOf(line(text))).hasReadableText()
        assertFalse(readable("\ufffd\ufffd\ue000 1"))
        assertFalse(readable("• • •"))
        assertFalse(readable("17"))
        assertTrue(PdfTextLayout(100, 100, listOf(line("17", 50f))).hasReadableText())
        assertTrue(readable("Şiir ve müzik."))
        assertTrue(readable("読書。"))
    }

    @Test fun crossPageSentenceKeepsTheSecondHighlightAndTurnsOnlyOnce() {
        val pages = PdfSpeechPages()
        val locale = java.util.Locale.forLanguageTag("tr")
        fun read(n: Int, text: String, top: Float) = pages.accept(
            page(PdfTextBlock(listOf(line(text, top)))).speechSentences(n, locale))
        assertTrue(read(1, "Dr. Can oku-", 70f).isEmpty())
        val sentence = read(2, "maya başladı.", 10f).single()
        assertEquals("Dr. Can okumaya başladı.", sentence.text)
        assertEquals(70f, sentence.boxes.single().top)
        val shown = mutableListOf<Int>()
        val turns = checkNotNull(speechPageTurns(sentence.text, locale, sentence.continuations) {
            assertEquals(10f, it.boxes.single().top)
            shown.add(it.page)
        })
        turns.at("Doktor Can ok".length)
        assertTrue(shown.isEmpty())
        turns.at("Doktor Can oku".length)
        turns.at(99)
        assertEquals(listOf(2), shown)
    }
}
