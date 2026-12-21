package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfWrappedSearchTest {
    @Test fun recognizedLineWrapKeepsBothSelectionBoxesAndPreservesOriginalText() {
        val first = PageBox(10f, 10f, 350f, 30f)
        val second = PageBox(10f, 32f, 280f, 52f)
        val block = PdfTextBlock(listOf(
            PdfTextLine("Çağdaş dünyada güçlen-", first),
            PdfTextLine("dirme üzerine", second),
        ))
        val image = PdfPageText(600, 800, listOf(block), recognized = true)
        assertEquals("Çağdaş dünyada güçlen- dirme üzerine", image.text)
        assertEquals(listOf(first.rect(), second.rect()), image.findText(4, "güçlendirme", 5).single().boxes)
        assertEquals(1, image.findText(4, "dünyada", 5).size)
        assertTrue(image.copy(recognized = false).findText(4, "güçlendirme", 5).isEmpty())
    }
}
