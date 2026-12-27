package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.state.CatalogFolder
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoShelf
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which tab of the phone's bar is lit, and where there is no bar. */
class PhoneLibraryTabTest {
    private val library = initialCatalogState()
        .withCatalog(emptyList(), CatalogView(folders = listOf(CatalogFolder("a", "A", null, 0)), shelves = listOf(DemoShelf("S", emptyList(), 1))))
        .reduce("lib")

    @Test fun theLibraryAndItsMorePage() {
        assertEquals("library", library.phoneTab())
        assertEquals("more", library.reduce("sheet:home").phoneTab())
        assertEquals("search", library.reduce("go:search").phoneTab())
    }

    @Test fun sheetsAndPagesLieOverTheBar() {
        for (sheet in listOf("add", "source", "filter", "sort", "authors")) assertEquals(null, library.reduce("sheet:$sheet").phoneTab(), sheet)
        assertEquals(null, library.reduce("select").phoneTab())
    }

    @Test fun aShelfAFolderAndFavoritesHaveTheWayBackInstead() {
        assertEquals(null, library.reduce("set:lib.source:shelves").reduce("shelf:0").phoneTab())
        assertEquals(null, library.reduce("set:lib.source:folders").reduce("dir:a").phoneTab())
        assertEquals(null, library.reduce("set:lib.source:favorites").phoneTab())
        // Left with nothing open, it is all the books again.
        assertEquals("library", library.reduce("set:lib.source:shelves").reduce("shelf:0").reduce("up").phoneTab())
    }

    @Test fun threeCoversAcrossAPhone() {
        assertEquals(3, coversAcross(360f))
        assertEquals(3, coversAcross(430f))
        assertEquals(4, coversAcross(560f))
    }

    @Test fun coversBesideTheBookBeingRead() {
        // What is left of 800 and 640 dp beside the bar and the book being read, and a page of its own.
        assertEquals(4, sideCoversAcross(482f))
        assertEquals(2, sideCoversAcross(322f))
        assertEquals(6, sideCoversAcross(800f))
        assertEquals(4, sideCoversAcross(464f, least = 97f))
    }
}
