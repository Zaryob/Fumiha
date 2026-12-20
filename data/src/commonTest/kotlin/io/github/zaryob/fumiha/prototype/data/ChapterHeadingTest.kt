package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.DocumentChapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChapterHeadingTest {
    @Test
    fun flatChaptersAreNumberedInOrder() {
        val chapters = listOf(
            DocumentChapter("The Ninth of March", 1),
            DocumentChapter("The Letter", 2),
            DocumentChapter("South of the Flats", 3),
        )
        assertEquals(ChapterHeading(1, "The Ninth of March"), chapterHeading(chapters, 1))
        assertEquals(ChapterHeading(2, "The Letter"), chapterHeading(chapters, 2))
        assertEquals(ChapterHeading(3, "South of the Flats"), chapterHeading(chapters, 9))
        assertNull(chapterHeading(emptyList(), 1))
    }

    @Test
    fun nestedEntriesKeepTheirTopLevelNumber() {
        val chapters = listOf(
            DocumentChapter("Giriş", 1, level = 0),
            DocumentChapter("Birinci Kısım", 5, level = 0),
            DocumentChapter("Alt başlık", 7, level = 1),
            DocumentChapter("İkinci Kısım", 20, level = 0),
        )
        assertEquals(ChapterHeading(2, "Alt başlık"), chapterHeading(chapters, 8))
        assertEquals(ChapterHeading(3, "İkinci Kısım"), chapterHeading(chapters, 21))
    }

    @Test
    fun fileLabelsFallBackToTheTopLevelTitle() {
        val chapters = listOf(
            DocumentChapter("Wagner Olayı", 1, level = 0),
            DocumentChapter("Untitled.FR12 - 0004_2R", 4, level = 1),
        )
        assertEquals(ChapterHeading(1, "Wagner Olayı"), chapterHeading(chapters, 5))
        assertEquals(ChapterHeading(1, ""), chapterHeading(listOf(DocumentChapter("Untitled.FR12 - 0004_2R", 1)), 1))
    }

    @Test
    fun recognisesFileLabels() {
        assertTrue(isFileLabel("Untitled.FR12 - 0004_2R"))
        assertTrue(isFileLabel("Microsoft Word - tez son.docx"))
        assertTrue(isFileLabel("kitap_baski.pdf"))
        assertTrue(isFileLabel("0004_2R"))
        assertTrue(isFileLabel("Frederic Gros - Yurumenin Felsefesi h - 0001"))
        assertTrue(isFileLabel("Book-012"))
        assertFalse(isFileLabel("Chapter 2"))
        assertFalse(isFileLabel("Wagner Olayı"))
        assertFalse(isFileLabel("1984"))
        assertFalse(isFileLabel("Bölüm - 12"))
    }

    @Test
    fun aPagePerOutlineIsAPageIndex() {
        // A scanning tool's outline: one entry per page, each titled with the same prefix and its page.
        val scan = (1..192).map {
            DocumentChapter("Frederic Gros - Yurumenin Felsefesi h - ${it.toString().padStart(4, '0')}", it)
        }
        assertTrue(isPageIndexOutline(scan, pages = 192))

        // Numbered from zero, as some scanners do.
        val zeroBased = (1..20).map { DocumentChapter("Page ${(it - 1).toString().padStart(3, '0')}", it) }
        assertTrue(isPageIndexOutline(zeroBased, pages = 20))

        // Consecutive pages and short page labels, even when the numbers do not match the pages.
        val shiftedLabels = (1..20).map { DocumentChapter("s. ${it + 100}", it) }
        assertTrue(isPageIndexOutline(shiftedLabels, pages = 20))
        val fileLabels = (1..20).map { DocumentChapter("Book-${it + 100}", it) }
        assertTrue(isPageIndexOutline(fileLabels, pages = 20))
    }

    @Test
    fun onePageChaptersKeepTheirContents() {
        // A poetry collection: every poem is one page, so the pages run consecutively, but the
        // titles are real names and the outline is a contents, not a page index.
        val poems = listOf(
            "Sonbahar", "Deniz Kenarında", "Gece Yarısı", "Sabah", "Yağmur", "Sessizlik",
            "Yolculuk", "Hatıra", "Ayrılık", "Bekleyiş", "Şehir", "Köprü", "Martı", "Rüzgâr",
            "Ağaç", "Toprak", "Deniz", "Gökyüzü", "Yıldızlar", "Ay Işığı", "Güneş", "Bulut",
            "Kar", "Ateş", "Su", "Taş", "Kuş", "Balık", "Çiçek", "Bahçe", "Ev", "Oda",
            "Pencere", "Kapı", "Sokak", "Meydan", "Liman", "Gemi", "Ada", "Ufuk",
        )
        val chapters = poems.mapIndexed { index, title -> DocumentChapter(title, index + 1) }
        assertEquals(40, chapters.size)
        assertFalse(isPageIndexOutline(chapters, pages = 40))

        // The same forty consecutive pages labelled as pages are a page index.
        val labelled = (1..40).map { DocumentChapter("Page $it", it) }
        assertTrue(isPageIndexOutline(labelled, pages = 40))
    }

    @Test
    fun realChaptersAreNotAPageIndex() {
        // Chapter numbers rise, but their pages are spread through the book, as chapters are.
        val chapters = (1..10).map { DocumentChapter("Chapter $it", 1 + (it - 1) * 9) }
        assertFalse(isPageIndexOutline(chapters, pages = 100))

        // Too few entries to be a page index, even when they open consecutive pages.
        assertFalse(isPageIndexOutline((1..5).map { DocumentChapter("Part $it", it) }, pages = 5))

        // A chapter and its section share a page: an outline with nesting, not a page index.
        val nested = (1..20).flatMap {
            listOf(DocumentChapter("Chapter $it", it), DocumentChapter("Section $it", it, level = 1))
        }
        assertFalse(isPageIndexOutline(nested, pages = 20))
        assertFalse(isPageIndexOutline(emptyList(), pages = 10))
    }
}
