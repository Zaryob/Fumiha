package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchCountsTest {
    @Test fun eachTabKeepsItsNumberWhileTheOtherIsOpen() {
        val both = SearchCounts().with("book", marks = false, found = 12).with("book", marks = true, found = null).with("book", marks = true, found = 1)
        assertEquals(SearchCounts("book", text = 12, marks = 1), both)
    }

    @Test fun otherWordsBeginAnew() {
        val before = SearchCounts("book", text = 12, marks = 1)
        assertEquals(SearchCounts("sea"), before.with("sea", marks = false, found = null))
        assertEquals(SearchCounts("sea", text = 3), before.with("sea", marks = false, found = 3))
    }
}
