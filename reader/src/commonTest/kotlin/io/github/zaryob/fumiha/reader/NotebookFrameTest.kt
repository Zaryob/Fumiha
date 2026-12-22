package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.DemoBook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The notebook's menu stands in the frame a book's menu has. These hold what the frame keeps for
 * it: which page is open, where the way back leads from each place a notebook can stand in, and
 * which book the notebook belongs with.
 */
class NotebookFrameTest {
    private fun book(id: Int, title: String) = DemoBook(
        id = id, t = title, a = "", f = "EPUB", p = 0, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
        last = 0, added = id, pages = 10, fixed = false,
    )

    private val library = listOf(book(1, "Sisli Liman"), book(2, "Gelgit ve Fenerler"))

    @Test fun theMenuOpensOnThePlaceAndShutsWithEveryPageAndSubPageForgotten() {
        val frame = NotebookFrameState()
        assertFalse(frame.menu)
        frame.open()
        assertTrue(frame.menu)
        assertEquals("", frame.panel)
        frame.show("look")
        frame.sub = "light"
        frame.close()
        assertFalse(frame.menu)
        assertEquals("", frame.panel)
        assertEquals("", frame.sub)
    }

    @Test fun aPageOpensFromItsButtonAndShutsFromTheSameButton() {
        val frame = NotebookFrameState()
        frame.open()
        frame.show("pages")
        assertEquals("pages", frame.panel)
        frame.show("more")
        assertEquals("more", frame.panel)
        // The open page's own button puts it away; the menu stays, on the notebook's place.
        frame.show("more")
        assertEquals("", frame.panel)
        assertTrue(frame.menu)
    }

    @Test fun anotherPageNeverInheritsTheSubPageOfTheOneBeforeIt() {
        val frame = NotebookFrameState()
        frame.open("look")
        frame.sub = "refresh"
        frame.show("more")
        assertEquals("", frame.sub)
        frame.sub = "rename"
        frame.open("pages")
        assertEquals("", frame.sub)
    }

    @Test fun whatTheMenuAskedOfThePageOutlivesTheMenu() {
        val frame = NotebookFrameState()
        frame.open("look")
        // Choosing a paper shuts the menu and puts the papers in the sheet's place.
        frame.close()
        frame.asked = "template"
        assertFalse(frame.menu)
        assertEquals("template", frame.asked)
    }

    @Test fun theWayBackLeadsToWhereTheNotebookWasOpenedFrom() {
        // Over a book's pages it goes back to the book; on its own screen to the notebooks or the library.
        assertEquals("scrapClose", notebookLeaveAction("overlay"))
        assertEquals("back", notebookLeaveAction("full"))
        // Beside a book the top bar is the reading screen's, and leaves it as the book's own does.
        assertEquals("lib", notebookLeaveAction("split"))
    }

    @Test fun aNotebookBelongsWithTheBookItWasMadeForOrIsUsedFrom() {
        assertEquals(2, notebookLinkedBook(library, notebookBook = 2, readerBook = 1, overBook = false)?.id)
        // Its own book comes before the one it happens to lie over.
        assertEquals(2, notebookLinkedBook(library, notebookBook = 2, readerBook = 1, overBook = true)?.id)
    }

    @Test fun aNotebookOfNoBookTakesTheBookItLiesOverAndNoneOnItsOwnScreen() {
        assertEquals(1, notebookLinkedBook(library, notebookBook = 0, readerBook = 1, overBook = true)?.id)
        // On its own screen the reader's last book is not on screen and is not the notebook's.
        assertNull(notebookLinkedBook(library, notebookBook = 0, readerBook = 1, overBook = false))
        // A book that has left the library is not offered.
        assertNull(notebookLinkedBook(library, notebookBook = 9, readerBook = 0, overBook = false))
    }
}
