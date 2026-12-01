package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.engine.DocumentChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotesExportOptionsTest {

    @Test
    fun chapterForPageResolvesLastChapterAtOrBeforePage() {
        val chapters = listOf(
            DocumentChapter("Giriş", 1),
            DocumentChapter("Birinci Bölüm", 12),
            DocumentChapter("İkinci Bölüm", 45),
        )
        assertEquals("Giriş", chapterForPage(5, chapters))
        assertEquals("Birinci Bölüm", chapterForPage(12, chapters))
        assertEquals("Birinci Bölüm", chapterForPage(44, chapters))
        assertEquals("İkinci Bölüm", chapterForPage(90, chapters))
        assertNull(chapterForPage(0, chapters))
    }

    @Test
    fun metadataPartsRespectAllThreeExportToggles() {
        val full = buildNoteMetadataParts(
            label = "Vurgu",
            chapter = "Bölüm 1",
            pageLabel = "Sayfa 14",
            timestamp = "2026-12-01 10:30",
            options = NotesExportOptions(includeChapter = true, includeTime = true, includePage = true),
        )
        assertEquals(listOf("Vurgu", "Bölüm 1", "Sayfa 14", "2026-12-01 10:30"), full)

        val noChapterOrTime = buildNoteMetadataParts(
            label = "Vurgu",
            chapter = "Bölüm 1",
            pageLabel = "Sayfa 14",
            timestamp = "2026-12-01 10:30",
            options = NotesExportOptions(includeChapter = false, includeTime = false, includePage = true),
        )
        assertEquals(listOf("Vurgu", "Sayfa 14"), noChapterOrTime)

        val labelOnly = buildNoteMetadataParts(
            label = "Alt çizgi",
            chapter = "Bölüm 1",
            pageLabel = "Sayfa 14",
            timestamp = "2026-12-01 10:30",
            options = NotesExportOptions(includeChapter = false, includeTime = false, includePage = false),
        )
        assertEquals(listOf("Alt çizgi"), labelOnly)

        assertNull(formatExportTimestamp(0L))
        assertNotNull(formatExportTimestamp(1_700_000_000_000L))
    }
}
