package io.github.zaryob.fumiha.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookmarkWordsTest {
    @Test
    fun aPageIsToldByItsFirstWordsOnOneLine() {
        assertEquals("İlk sürü burnu alçaktan geçti", firstWords("\n İlk  sürü\nburnu al\u00ADçaktan\tgeçti \n"))
        assertEquals("", firstWords(" \n\uFFFC"))
        val long = firstWords("kelime ".repeat(60))
        assertTrue(long.length <= 120 && long.endsWith("kelime"))
        assertEquals(120, firstWords("あ".repeat(300)).length)
    }

    @Test
    fun aPlaceKeepsItsFormWithTheWordsInIt() {
        // The three ways a page or a letter is written: an older version splits them at the colons.
        for (place in listOf("3", "txt1:1200:4", "pdf2:3:page:fit:100:0:0:0")) {
            assertEquals("", wordsOfBookmark(place))
            val kept = bookmarkWithWords(place, "Saat 9:30: \"erken\"")
            assertTrue(kept.startsWith("$place:"))
            assertEquals("Saat 9:30: \"erken\"", wordsOfBookmark(kept))
            assertEquals(kept, bookmarkWithWords(kept, "başka"))
        }
        assertEquals("3", bookmarkWithWords("3", ""))
    }

    @Test
    fun aPlaceInAnEpubStaysTheSameObject() {
        val place = """{"href":"a.xhtml","locations":{"position":3,"progression":0.5},"text":{"highlight":"x"}}"""
        val kept = bookmarkWithWords(place, "Dedi ki: \"gel\" \\ git")
        assertEquals("Dedi ki: \"gel\" \\ git", wordsOfBookmark(kept))
        assertEquals((parseRecord(place) as Map<*, *>), (parseRecord(kept) as Map<*, *>) - "firstWords")
        assertEquals("{broken", bookmarkWithWords("{broken", "x"))
        assertEquals("", wordsOfBookmark(null))
    }

    @Test
    fun aChaptersTitleIsNotSaidTwice() {
        assertEquals("Kuşlar döndü", wordsUnderTitle("Martın Dokuzu Kuşlar döndü", "Martın  Dokuzu"))
        assertEquals("“Gel” dedi", wordsUnderTitle("Mektup. “Gel” dedi", "Mektup"))
        assertEquals("Birkaç gün", wordsUnderTitle("Birkaç gün", "Bir"))
        assertEquals("", wordsUnderTitle("Mektup", "Mektup"))
        assertEquals("İlk sürü", wordsUnderTitle("İlk sürü", ""))
    }
}
