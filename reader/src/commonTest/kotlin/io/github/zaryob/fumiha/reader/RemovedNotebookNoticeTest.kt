package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Where a notebook deleted a moment ago is offered back. */
class RemovedNotebookNoticeTest {
    @Test
    fun itIsSaidOnceAndNeverInAWindowOfItsOwn() {
        assertTrue(offersNotebookBack("full", onTop = true))
        assertTrue(offersNotebookBack("split", onTop = true))
        assertTrue(offersNotebookBack("pair", onTop = true))
        assertFalse(offersNotebookBack("pair", onTop = false))
        assertFalse(offersNotebookBack("window", onTop = true))
        assertFalse(offersNotebookBack("menu", onTop = true))
    }

    @Test
    fun aSheetOrAMenuKeepsItsPlace() {
        val list = initialCatalogState().update("notes.browse" to true)
        assertTrue(notebookOfferInSight(list, "full", menu = false))
        assertFalse(notebookOfferInSight(list.update("notes.menu" to "nb-1"), "full", menu = false))
        assertFalse(notebookOfferInSight(list.update("notes.view" to "bin"), "full", menu = false))
        val page = list.update("notes.browse" to false)
        assertTrue(notebookOfferInSight(page, "full", menu = false))
        assertFalse(notebookOfferInSight(page, "full", menu = true))
    }
}
