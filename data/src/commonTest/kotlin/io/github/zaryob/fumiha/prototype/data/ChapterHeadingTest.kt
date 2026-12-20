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
        assertFalse(isFileLabel("Chapter 2"))
        assertFalse(isFileLabel("Wagner Olayı"))
        assertFalse(isFileLabel("1984"))
    }
}
