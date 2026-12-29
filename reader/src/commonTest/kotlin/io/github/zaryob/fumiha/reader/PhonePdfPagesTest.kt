package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class PhonePdfPagesTest {
    @Test
    fun onlyABookOfFixedPagesHasItsPagesAsAList() {
        assertEquals(PAGES_TAB, indexTab(PAGES_TAB, fixed = true))
        assertEquals("toc", indexTab(PAGES_TAB, fixed = false))
        assertEquals("notes", indexTab("ink", fixed = true))
        assertEquals("bm", indexTab("bm", fixed = false))
    }

    @Test
    fun theListOpensOnTheRowOfThePageBeingRead() {
        assertEquals(1, pageRowStart(1, 2))
        assertEquals(1, pageRowStart(2, 2))
        assertEquals(7, pageRowStart(8, 2))
        assertEquals(5, pageRowStart(7, 4))
        assertEquals(1, pageRowStart(0, 2))
    }
}
