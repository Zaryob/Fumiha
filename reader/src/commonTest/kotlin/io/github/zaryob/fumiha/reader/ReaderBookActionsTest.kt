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

    @Test fun theBarBesideANotebookKeepsItsOwnCells() {
        assertEquals(listOf("notebookOpen"), readerBookActions(initialCatalogState(), bookmark = false))
    }

    @Test fun theBookmarkSignIsFilledOnceThePageHasOne() {
        assertEquals("bookmark", readerBookmarkIcon(marked = false))
        assertEquals("bookmarkFilled", readerBookmarkIcon(marked = true))
    }
}
