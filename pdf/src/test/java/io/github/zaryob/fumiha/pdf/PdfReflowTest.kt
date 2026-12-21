package io.github.zaryob.fumiha.pdf

import io.github.zaryob.fumiha.engine.TurkishHyphens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfReflowTest {
    @Test fun rejoinsSoftHyphenatedWrappedTurkishAndEnglishWords() {
        val blocks = listOf(
            PdfTextBlock(
                listOf(
                    PdfTextLine("Bene Gesserit okulunda öğretmenim-", PageBox(40f, 100f, 500f, 118f)),
                    PdfTextLine("di ve extra-", PageBox(40f, 122f, 500f, 140f)),
                    PdfTextLine("ordinarily long words were rejoined.", PageBox(40f, 144f, 500f, 162f)),
                ),
            ),
        )
        val reflow = PdfReflow.buildReflowPage(1, PdfPageText(595, 842, blocks, recognized = false))
        assertFalse(reflow.emptyNeedsOcr)
        assertEquals(
            listOf(ReflowItem.Paragraph("Bene Gesserit okulunda öğretmenimdi ve extraordinarily long words were rejoined.")),
            reflow.items,
        )
    }

    @Test fun keepsIntentionalHyphensBeforeDigitsOrUppercase() {
        val joined = PdfReflow.joinWrappedLines(listOf("20-", "year non-", "Turkish phrase"))
        assertEquals("20-year non-Turkish phrase", joined)
    }

    @Test fun detectsLargerHeadingsAndPreservesFiguresInOrder() {
        val blocks = listOf(
            PdfTextBlock(listOf(PdfTextLine("Bölüm 1: Başlangıç", PageBox(40f, 60f, 400f, 88f)))), // 28pt tall
            PdfTextBlock(
                listOf(
                    PdfTextLine("İlk paragraf normal boyutta başlar ve", PageBox(40f, 110f, 500f, 126f)),
                    PdfTextLine("ikinci satırda devam eder.", PageBox(40f, 130f, 500f, 146f)),
                ),
            ),
            PdfTextBlock(listOf(PdfTextLine("", PageBox(80f, 180f, 480f, 380f), isFigure = true))),
            PdfTextBlock(
                listOf(
                    PdfTextLine("Şeklin altındaki paragraf burada sürer.", PageBox(40f, 400f, 500f, 416f)),
                ),
            ),
        )
        val reflow = PdfReflow.buildReflowPage(2, PdfPageText(595, 842, blocks, recognized = false))
        assertEquals(4, reflow.items.size)
        assertEquals(ReflowItem.Heading("Bölüm 1: Başlangıç"), reflow.items[0])
        assertEquals(ReflowItem.Paragraph("İlk paragraf normal boyutta başlar ve ikinci satırda devam eder."), reflow.items[1])
        assertEquals(ReflowItem.Figure(PageBox(80f, 180f, 480f, 380f)), reflow.items[2])
        assertEquals(ReflowItem.Paragraph("Şeklin altındaki paragraf burada sürer."), reflow.items[3])
    }

    @Test fun emptyOrNullContentFlagsEmptyNeedsOcr() {
        val nullPage = PdfReflow.buildReflowPage(1, null)
        assertTrue(nullPage.emptyNeedsOcr)
        assertTrue(nullPage.items.isEmpty())

        val emptyPage = PdfReflow.buildReflowPage(3, PdfPageText(595, 842, emptyList(), recognized = false))
        assertTrue(emptyPage.emptyNeedsOcr)
        assertTrue(emptyPage.items.isEmpty())
    }

    @Test fun displayTextInsertsSoftHyphensOnlyForTurkish() {
        val tr = PdfReflow.displayText("öğretmenlerimiz", hyphenate = true)
        assertTrue("Expected soft hyphens in Turkish word", TurkishHyphens.SOFT_HYPHEN in tr)
        assertEquals("öğretmenlerimiz", PdfReflow.displayText("öğretmenlerimiz", hyphenate = false))

        val en = PdfReflow.displayText("extraordinarily", hyphenate = true)
        assertFalse("English words must not be broken with Turkish rules", TurkishHyphens.SOFT_HYPHEN in en)
    }

    @Test fun positionCodecSupportsReflowLayout() {
        val encoded = PdfReadingPosition(7, "reflow", "fit", 100, 0, 0, 0).encode()
        val decoded = PdfReadingPosition.decode(encoded)
        assertEquals(7, decoded?.page)
        assertEquals("reflow", decoded?.layout)
    }
}
