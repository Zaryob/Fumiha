package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The book and its notebook behind two tabs on an upright phone. */
class SplitTabsTest {
    private val reading = initialCatalogState().update("screen" to "reader", "r.book" to 3, "r.menu" to false)
    private val tabbed = reading.reduce("split:text").reduce(splitTabbedAction(true))

    @Test fun twoTabsAreTheWayOfAColourPhoneAndTheStackOfEInk() {
        assertTrue(reading.splitInTabs(eInk = false))
        assertFalse(reading.splitInTabs(eInk = true))
    }

    @Test fun whatWasChosenHoldsOnEveryScreen() {
        val stacked = reading.reduce("set:$SPLIT_FORM:$SPLIT_STACKED")
        assertFalse(stacked.splitInTabs(eInk = false))
        val tabs = stacked.reduce("set:$SPLIT_FORM:$SPLIT_IN_TABS")
        assertTrue(tabs.splitInTabs(eInk = true))
    }

    @Test fun aNotebookOpensInFrontAndTheTabsGoToAndFro() {
        assertTrue(tabbed.notebookTabInFront())
        val book = tabbed.reduce(splitTabAction(notebook = false))
        assertTrue(book.notebookInTab())
        assertFalse(book.notebookTabInFront())
        assertTrue(book.reduce(splitTabAction(notebook = true)).notebookTabInFront())
    }

    @Test fun aChangeOfTabShutsWhatWasOpenOverThePageLeft() {
        val book = tabbed.reduce(splitTabAction(notebook = false)).update("r.menu" to true, "r.panel" to "split", "r.sel" to "bar", "r.tool.mode" to "selection")
        val notebook = book.reduce(splitTabAction(notebook = true))
        assertFalse(notebook.b("r.menu"))
        assertEquals("", notebook.s("r.panel"))
        assertEquals("", notebook.s("r.sel"))
        assertEquals("", notebook.s("r.tool.mode"))
    }

    @Test fun backGoesToTheBookFirstAndOnlyThenShutsTheNotebook() {
        assertEquals(BackLayer.NotebookPen, tabbed.backLayer(notebookPen = true))
        assertEquals(BackLayer.NotebookTab, tabbed.backLayer())
        for (key in listOf("back", "escape")) {
            val book = tabbed.reduce(key)
            assertEquals("text", book.s("r.split"))
            assertFalse(book.notebookTabInFront())
            assertEquals(BackLayer.SidePage, book.backLayer())
            assertEquals("", book.reduce(key).s("r.split"))
        }
    }

    @Test fun sharingTheScreenTheNotebookHasNoTab() {
        val beside = tabbed.reduce(splitTabbedAction(false))
        assertFalse(beside.notebookInTab())
        assertEquals(BackLayer.SidePage, beside.backLayer())
    }

    @Test fun theNotebookButtonOpensTheTabAndNeverShutsIt() {
        assertTrue("split:text" in reading.notebookTabActions())
        val book = tabbed.reduce(splitTabAction(notebook = false))
        val asked = book.notebookTabActions().fold(book) { state, action -> state.reduce(action) }
        assertEquals("text", asked.s("r.split"))
        assertTrue(asked.notebookTabInFront())
    }

    @Test fun aNotebookOpenedLaterIsInFrontAgain() {
        val shut = tabbed.reduce(splitTabAction(notebook = false)).reduce("split:text").reduce(SPLIT_TAB_FORGET)
        assertTrue(shut.reduce("split:text").notebookTabInFront())
    }
}
