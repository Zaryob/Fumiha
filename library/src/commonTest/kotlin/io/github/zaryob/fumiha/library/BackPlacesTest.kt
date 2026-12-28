package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.state.BackLayer
import io.github.zaryob.fumiha.state.CatalogFolder
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoShelf
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.backLayer
import io.github.zaryob.fumiha.state.backLeavesBook
import io.github.zaryob.fumiha.state.changesScreen
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Which screen lies under the one a Back gesture draws aside. */
class BackPlacesTest {
    private val phone = BackLayout(phone = true)
    private val opened = BackLayout(phone = true, opened = true)
    private val tablet = BackLayout(phone = false)
    private val library = initialCatalogState()
        .withCatalog(emptyList(), CatalogView(
            folders = listOf(CatalogFolder("a", "A", null, 0), CatalogFolder("b", "B", "a", 0)),
            shelves = listOf(DemoShelf("S", emptyList(), 1)),
        )).reduce("lib")

    private fun UiState.under(layout: BackLayout = phone) = beneath(layout)?.backPlace(layout)?.name

    @Test fun settingsLieOnTheLibraryAndTheirPagesOnTheirList() {
        val settings = library.reduce("go:settings")
        assertEquals("library", settings.under())
        val page = settings.reduce("set:set.page:library")
        assertEquals("settings/", page.under())
        assertEquals("settings/library", page.reduce("set:set.page:library/folders").under())
        // Beside their list the pages were not opened over anything.
        assertNull(page.beneath(BackLayout(phone = true, stacked = false)))
        assertEquals("library", settings.under(tablet))
    }

    @Test fun theLibrarysPagesLieOnTheLibrary() {
        for (sheet in listOf("sort", "filter", "book")) assertEquals("library", library.reduce("sheet:$sheet").under(), sheet)
        assertEquals("sheet/filter", library.reduce("sheet:authors").under())
        assertEquals("library", library.reduce("sheet:home").under())
        assertEquals("library", library.reduce("go:search").under())
    }

    @Test fun aSheetThatOnlyLiesAtTheFootShowsNoScreenUnderneath() {
        assertNull(library.reduce("sheet:add").beneath(phone))
        assertNull(library.reduce("sheet:sort").beneath(tablet))
        assertNull(library.reduce("select").beneath(phone))
        assertNull(library.beneath(phone))
    }

    @Test fun outOfAShelfOrTheLastFolderAPhoneShowsAllTheBooks() {
        val shelf = library.reduce("set:lib.source:shelves").reduce("shelf:0")
        assertEquals("library", shelf.under())
        assertEquals("all", shelf.beneath(phone)?.s("lib.source"))
        val folder = library.reduce("set:lib.source:folders").reduce("dir:b")
        assertEquals("part/folders/a/-1", folder.under())
        assertEquals("all", folder.reduce("dir:a").beneath(phone)?.s("lib.source"))
        assertEquals("library", library.reduce("set:lib.source:favorites").under())
        // There the shelf stands beside the library.
        assertNull(shelf.beneath(opened))
    }

    @Test fun anOpenNotebookHasAWayOfItsOwn() {
        val shelf = library.reduce("go:notes").reduce("set:notes.browse:true")
        assertEquals("library", shelf.under())
        assertEquals("notes", shelf.reduce("set:notes.view:new").under())
        assertNull(shelf.reduce("set:notes.browse:false").beneath(phone))
    }

    @Test fun lookingUnderneathChangesNothing() {
        val editing = library.reduce("go:profile").reduce("set:profile.edit:true").reduce("set:profile.draft.name:Ada")
        assertEquals("profile", editing.under())
        assertTrue(editing.b("profile.edit"))
        assertEquals("Ada", editing.s("profile.draft.name"))
    }

    @Test fun onlyWhatLeadsToAnotherScreenIsFollowed() {
        assertTrue(library.reduce("go:settings").backLayer().changesScreen)
        assertTrue(library.reduce("sheet:sort").backLayer().changesScreen)
        assertFalse(library.backLayer().changesScreen)
        for (layer in listOf(BackLayer.Pen, BackLayer.NoteCard, BackLayer.SyncOffer, BackLayer.Book)) assertFalse(layer.changesScreen, layer.name)
    }

    private val book = library.reduce("set:screen:reader").reduce("set:r.book:3")

    @Test fun anOpenBookLiesOnTheLibraryItIsLeftFor() {
        assertEquals("library", book.beneathBook(phone)?.backPlace(phone)?.name)
        assertEquals("reader", book.s("screen"))
        assertNull(library.beneathBook(phone))
        // First the menu goes, or the question is asked, or the book has not come up yet.
        assertNull(book.reduce("set:r.menu:true").beneathBook(phone))
        assertNull(book.reduce("set:opt.exitConfirm:true").beneathBook(phone))
        assertNull(book.reduce("set:r.loading:true").beneathBook(phone))
        assertNull(book.beneath(phone))
    }

    @Test fun aFingerFollowsOutOfABookOnlyWhereBackDoesNothingElseFirst() {
        assertTrue(book.backLeavesBook(book.backLayer()))
        val menu = book.reduce("set:r.menu:true")
        assertFalse(menu.backLeavesBook(menu.backLayer()))
        assertFalse(book.reduce("set:r.pdf.cropSelect:true").let { it.backLeavesBook(it.backLayer()) })
        assertFalse(library.backLeavesBook(library.backLayer()))
        // Under the closed cover of a finished book there is no page to draw aside.
        val finished = book.reduce("set:r.finished:true")
        assertEquals(BackLayer.Book, finished.backLayer())
        assertFalse(finished.backLeavesBook(finished.backLayer()))
        assertNull(finished.beneathBook(phone))
    }

    @Test fun thePageFallsBackUnlessTheBookIsLeft() {
        assertEquals(BookAside.FOLLOWS, bookAside(active = true, screen = "reader", below = "library"))
        assertEquals(BookAside.FALLS_BACK, bookAside(active = false, screen = "reader", below = "library"))
        assertEquals(BookAside.LEAVES, bookAside(active = false, screen = "library", below = "library"))
        assertEquals(BookAside.ENDS, bookAside(active = false, screen = "notes", below = "library"))
    }
}
