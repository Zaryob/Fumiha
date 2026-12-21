package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfOcrLayoutTest {
    private val left = listOf(
        PdfTextLine("İlk satır", PageBox(15f, 45f, 489f, 65f)),
        PdfTextLine("İkinci satır", PageBox(15f, 69f, 441f, 89f)),
    )
    private val right = listOf(
        PdfTextLine("Sağ sayfa", PageBox(513f, 30f, 961f, 50f)),
        PdfTextLine("Türkçe metin", PageBox(513f, 54f, 932f, 74f)),
    )

    @Test fun wholePageResultsKeepEachLeafInReadingOrder() {
        val result = orderSeparatedOcrLines(1000, 700, 500, listOf(right[0], left[0], right[1], left[1]))
        assertEquals(left + right, result?.flatMap { it.lines })
    }

    @Test fun ambiguousLineFallsBackToIndependentRecognition() {
        val acrossGutter = PdfTextLine("Merged", PageBox(80f, 10f, 950f, 27f))
        assertNull(orderSeparatedOcrLines(1000, 700, 500, left + right + acrossGutter))
    }
}
