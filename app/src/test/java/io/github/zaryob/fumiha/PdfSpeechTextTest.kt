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
}
