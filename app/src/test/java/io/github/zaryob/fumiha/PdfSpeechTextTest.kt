package io.github.zaryob.fumiha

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
