package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothBrick
import io.github.zaryob.fumiha.core.ui.ClothPine
import io.github.zaryob.fumiha.core.ui.bindBook
import io.github.zaryob.fumiha.core.ui.greyFor
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.useLook
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Whose colour marks what is chosen: the last book's among the books, the last notebook's among the notebooks. */
class LibraryClothTest {
    private val book = DemoBook(
        id = 7001, t = "Book", a = "Author", f = "EPUB", p = 10, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
        last = 0, added = 1, pages = 10, fixed = false, openedAt = 5,
    )

    private fun shelf(cover: String) = initialCatalogState().withCatalog(listOf(book), CatalogView(recent = listOf(book)))
        .update("notes.list" to listOf(mapOf("id" to "a", "title" to "A", "template" to "dot", "count" to 0, "cover" to cover)))

    @BeforeTest fun colourScreen() {
        useLook(eInk = false)
        bindBook(book.id, ClothBrick)
    }

    @AfterTest fun screenNotKnown() = useLook(eInk = true)

    @Test fun theBookColoursTheNotebooksUntilOneIsOpened() {
        assertEquals(ClothBrick, libraryCloth(shelf("plain:#3D7051").reduce("notesIndex")))
    }

    @Test fun theNotebooksTakeTheNotebookAndTheBooksTheBook() {
        val opened = shelf("plain:#3D7051").reduce("noteOpen:a")
        assertEquals(ClothPine, libraryCloth(opened))
        val list = opened.reduce("notesIndex")
        assertEquals(ClothPine, libraryCloth(list))
        assertEquals(ClothPine, libraryCloth(list.update("notes.view" to "new")))
        assertEquals(ClothBrick, libraryCloth(list.reduce("lib")))
    }

    @Test fun aNotebookWithoutACoverLeavesTheBooksColour() {
        assertEquals(ClothBrick, libraryCloth(shelf("page").reduce("noteOpen:a").reduce("notesIndex")))
    }

    @Test fun aWhiteCoverMarksWithItsDarkerShade() {
        val deep = notebookCloth("#E4DFD3").deep
        assertEquals(Cloth(deep, deep), libraryCloth(shelf("plain:#E4DFD3").reduce("noteOpen:a")))
    }

    @Test fun blackAndWhiteKeepsItsGreys() {
        useLook(eInk = true)
        assertEquals(greyFor(ClothPine), libraryCloth(shelf("plain:#3D7051").reduce("noteOpen:a")))
    }

    @Test fun monoProgressBarUsesInkInsteadOfPaleCloth() {
        val saffron = io.github.zaryob.fumiha.core.ui.ClothSaffron.color
        val ink = io.github.zaryob.fumiha.core.ui.EInkMonoLook.ink
        assertEquals(saffron, shelfProgressColor(saffron, ink, drawsColour = true))
        assertEquals(ink, shelfProgressColor(saffron, ink, drawsColour = false))
    }
}
