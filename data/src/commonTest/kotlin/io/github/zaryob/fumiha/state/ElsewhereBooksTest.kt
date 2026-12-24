package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Books whose file is on another device: seen in the library, and never offered for reading here. */
class ElsewhereBooksTest {
    private fun book(id: Int, title: String, progress: Int, elsewhere: Boolean = false) = DemoBook(
        id, title, "", "EPUB", progress, "", 0, emptyList(), 1.0, "", 1, 0, 0, false, openedAt = 100L - id, elsewhere = elsewhere,
    )

    private val here = listOf(book(1, "Dune", 40), book(2, "Emma", 100))
    private val away = listOf(book(3, "Build", 79, elsewhere = true), book(4, "Puslu", 100, elsewhere = true))
    private val state = initialCatalogState()
        .withCatalog(here, CatalogView(recent = here.take(1), elsewhere = away, finishedElsewhere = 2))
        .update("screen" to "library", "sync.connected" to true, "lib.source" to "all")

    @Test
    fun theyStandAmongTheBooksOfThisDeviceUntilHidden() {
        assertEquals(listOf(1, 2, 3, 4), state.libraryBooks().map { it.id })
        assertEquals(listOf(1, 3), state.reduce("filt:status:reading").libraryBooks().map { it.id })
        val hidden = state.reduce("tog:lib.elsewhereHidden")
        assertEquals(listOf(1, 2), hidden.libraryBooks().map { it.id })
        // Hidden, a book read to its end still counts, as it does on the other device.
        assertEquals(3, hidden.finishedBooks)
        // Without a sync there is no other device to have them.
        val alone = state.update("sync.connected" to false)
        assertEquals(listOf(1, 2), alone.libraryBooks().map { it.id })
        assertEquals(1, alone.finishedBooks)
    }

    @Test
    fun theyAreNotOfferedToReadOnNorChosenWithOthers() {
        assertEquals(listOf(1), state.recent.map { it.id })
        assertTrue(state.books.none { it.elsewhere })
        for (source in listOf("recent", "favorites", "folders", "shelves")) {
            assertTrue(state.reduce("set:lib.source:$source").libraryBooks().none { it.elsewhere }, source)
        }
        val choosing = state.update("lib.select" to true).reduce("selall")
        assertEquals(listOf(1, 2), choosing.ints("lib.sel"))
    }

    @Test
    fun aTapSaysWhereTheFileIsAndOpensNothing() {
        val told = state.reduce("elsewhere:3")
        assertEquals("elsewhere", told.s("sheet"))
        assertEquals(3, told.i("lib.book"))
        assertEquals("library", told.s("screen"))
        assertEquals("", told.reduce("sheet:elsewhere").s("sheet"))
    }
}
