package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchEmptyTest {
    @Test
    fun theHeadingNamesTheWordsWithoutTheSpacesRoundThem() {
        assertEquals("kelebek", searchedWords("  kelebek "))
        assertEquals("mavi kelebek", searchedWords("mavi \t  kelebek"))
    }

    @Test
    fun nothingTypedHasNoWordsToName() {
        assertEquals("", searchedWords("   "))
    }
}
