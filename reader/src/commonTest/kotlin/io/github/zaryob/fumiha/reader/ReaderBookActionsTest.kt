package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals

class ReaderBookActionsTest {
    @Test fun aTabletsBarOffersTheBookmarkBesideTheNotebook() {
        assertEquals(listOf("notebookOpen", "bm"), readerBookActions(initialCatalogState(), bookmark = true))
    }

    @Test fun listeningStandsFirstWhenTheBookCanBeReadAloud() {
        val state = initialCatalogState().update("r.ttsSupported" to true)
        assertEquals(listOf("tts", "notebookOpen", "bm"), readerBookActions(state, bookmark = true))
    }

    @Test fun searchJoinsTheTabletsBarWhenTheBookCanBeSearched() {
        val state = initialCatalogState().update("r.searchSupported" to true)
        assertEquals(listOf("notebookOpen", "bm", "find"), readerBookActions(state, bookmark = true))
        val onSide = state.update("r.menu" to true, "r.focus" to "side", "r.split" to "doc", "r.compare.total" to 10)
        assertEquals(listOf("notebookOpen", "bm"), readerBookActions(onSide, bookmark = true))
        assertEquals(listOf("notebookOpen"), readerBookActions(state, bookmark = false))
    }

    @Test fun theBarBesideANotebookKeepsItsOwnCells() {
        assertEquals(listOf("notebookOpen"), readerBookActions(initialCatalogState(), bookmark = false))
    }

    @Test fun theBookmarkSignIsFilledOnceThePageHasOne() {
        assertEquals("bookmark", readerBookmarkIcon(marked = false))
        assertEquals("bookmarkFilled", readerBookmarkIcon(marked = true))
    }
}
