package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryModelsCommonTest {
    private val alpha = Book("a", "new-version.pdf", BookFormat.PDF, "Alpha", "Nora Vale", added = 50L)
    private val beta = Book("b", "Beta.epub", BookFormat.EPUB, "Beta Atlas", "Iris Calder", added = 1L, opened = 10L)
    private val gamma = Book("c", "gamma-files.pdf", BookFormat.PDF, "Gamma", added = 3L, opened = 20L)
    private val library = listOf(gamma, alpha, beta)

    @Test
    fun formatDetectionHandlesExtensionsAndMimes() {
        assertEquals(BookFormat.PDF, BookFormat.detect("long Name.PdF", "application/octet-stream"))
        assertEquals(BookFormat.PDF, BookFormat.detect("untitled", "application/pdf; charset=binary"))
        assertEquals(BookFormat.EPUB, BookFormat.detect("unknown", BookFormat.EPUB.mime))
        assertEquals(BookFormat.FB2, BookFormat.detect("story.fb2.zip", "application/zip"))
        assertEquals(BookFormat.MOBI, BookFormat.detect("reader.azw3", "application/octet-stream"))
        assertNull(BookFormat.detect("book.zip", "application/zip"))
    }

    @Test
    fun queryMatchesAcrossMetadataAndSortsAllOrders() {
        val tagged = alpha.copy(series = "Yolculuk Defteri", seriesIndex = 2, tags = listOf("tarih", "mimari"))
        val second = beta.copy(series = "Yolculuk Defteri", seriesIndex = 1, tags = listOf("roman"))
        assertEquals(listOf(tagged, second), listOf(tagged, second, gamma).matching("yolculuk", null, SortOrder.TITLE))
        assertEquals(listOf(tagged), listOf(tagged, second, gamma).matching("mimari", null, SortOrder.TITLE))
        assertEquals(listOf(alpha), library.matching("  noRA \t version ", BookFormat.PDF, SortOrder.TITLE))
        assertEquals(listOf(beta), library.matching("atl Iris", null, SortOrder.TITLE))
        assertEquals(emptyList(), library.matching("Nora", BookFormat.EPUB, SortOrder.TITLE))

        assertEquals(listOf(alpha, beta, gamma), library.matching("", null, SortOrder.TITLE))
        assertEquals(listOf(gamma, beta, alpha), library.matching("", null, SortOrder.TITLE_DESC))
        assertEquals(listOf(beta, alpha, gamma), library.matching("", null, SortOrder.AUTHOR))
        assertEquals(listOf(alpha, beta, gamma), library.matching("", null, SortOrder.AUTHOR_DESC))
        assertEquals(listOf(alpha, gamma, beta), library.matching("", null, SortOrder.ADDED))
        assertEquals(listOf(beta, gamma, alpha), library.matching("", null, SortOrder.ADDED_ASC))
        assertEquals(listOf(gamma, beta, alpha), library.matching("", null, SortOrder.OPENED))
        assertEquals(listOf(beta, gamma, alpha), library.matching("", null, SortOrder.OPENED_ASC))

        val sizes = listOf(alpha.copy(size = 900L), gamma, beta.copy(size = 200L))
        assertEquals(listOf("b", "a", "c"), sizes.matching("", null, SortOrder.SIZE).map(Book::id))
        assertEquals(listOf("a", "b", "c"), sizes.matching("", null, SortOrder.SIZE_DESC).map(Book::id))
    }

    @Test
    fun bookLocationAndPaperTemplateFallback() {
        val first = BookLocation("treeA", "root", "file:///a")
        val second = BookLocation("treeB", "nested", "file:///b")
        val book = alpha.copy(locations = listOf(first, second))
        assertEquals(second, book.location("treeB", "nested"))
        assertEquals(first, book.location("missing"))
        assertNull(alpha.location())

        assertEquals(NotePaperTemplate.DOT, NotePaperTemplate.fromId("unknown"))
        assertEquals("cornell", NotePaperTemplate.fromId("cornell").id)
        assertEquals("custom:1", NotePaperTemplate.fromId("custom:1").id)
    }

    @Test
    fun resolveBookTitleAndFilenameCleanup() {
        assertEquals("Design Patterns Paper", resolveBookTitle("untitled", "Design_Patterns-Paper.pdf"))
        assertEquals("Clean Title", resolveBookTitle("Clean Title", "ignored_file.pdf"))
        assertEquals(
            "Her Şey Ne Anlama Geliyor",
            titleFromFilename(
                "Her Şey Ne Anlama Geliyor -- Thomas Nagel -- 1_, 2004 -- Paradigma Yayınları -- c0b11ce6101fbc3ab5490fdbc1190bb5 -- Anna’s Archive.pdf",
            ),
        )
        assertEquals(
            "Sonsuza Tanıklık: Seçme Yazılar - Emmanuel Levinas",
            titleFromFilename("Sonsuza Tanıklık_ Seçme Yazılar - Emmanuel Levinas (2003, Metis Yayınları) - libgen.li.pdf"),
        )
        assertEquals(
            "Her Şey Ne Anlama Geliyor",
            resolveBookTitle(
                "Her Şey Ne Anlama Geliyor Thomas Nagel 1 , 2004 Paradigma Yayınları c0b11ce6101fbc3ab5490fdbc1190bb5 Anna’s Archive",
                "Her Şey Ne Anlama Geliyor -- Thomas Nagel -- 1_, 2004 -- Paradigma Yayınları -- c0b11ce6101fbc3ab5490fdbc1190bb5 -- Anna’s Archive.pdf",
            ),
        )
    }

    @Test
    fun decodePdfAndRepairMetadataText() {
        assertEquals("Yarının Kısa Tarihi", decodePdfText("Yarının Kısa Tarihi".encodeToByteArray()))
        val pdfDocBytes = byteArrayOf(
            'B'.code.toByte(), 'a'.code.toByte(), 'k'.code.toByte(), 0x9A.toByte(), 'm'.code.toByte(),
            ' '.code.toByte(),
            'S'.code.toByte(), 'a'.code.toByte(), 'n'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 0x9A.toByte(),
        )
        assertEquals("Bakım Sanatı", decodePdfText(pdfDocBytes))

        val utf16Be = byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x00, 0xDC.toByte(), 0x00, 't'.code.toByte())
        assertEquals("Üt", decodePdfText(utf16Be))

        val utf8Broken = "Homo Deus: Yarının Kısa Tarihi".encodeToByteArray().joinToString("") {
            (it.toInt() and 0xff).toChar().toString()
        }
        assertEquals("Homo Deus: Yarının Kısa Tarihi", cleanMetadataText(utf8Broken))
        assertTrue(titleNeedsRepair(utf8Broken))

        assertEquals("Aşkın Metafiziği", cleanMetadataText("Aþkýn Metafiziði"))
        assertTrue(titleNeedsRepair("Aþkýn Metafiziði"))
        assertEquals("İstanbul Ğ Ş", cleanMetadataText("Ýstanbul Ð Þ"))
        assertEquals("", cleanMetadataText("ŷ~\u0096ºrÓ%»S¯Í\u0081Üiq±Þ>C"))
        assertEquals("Wagner Olayı", cleanMetadataText("Wagner Olayı"))
        assertFalse(titleNeedsRepair("Wagner Olayı"))
    }
}
