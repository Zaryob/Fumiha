package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Books removed without a question, and what putting them back brings with them. */
class RemovedBooksTest {
    private fun book(id: Int, title: String) = DemoBook(id, title, "", "EPUB", 10, "", 0, emptyList(), 1.0, "", 1, 0, 0, false)

    private val all = listOf(book(1, "Dune"), book(2, "Emma"), book(3, "Build"))
    private val state = initialCatalogState().withCatalog(all, CatalogView())
        .update("r.tabs" to listOf(1, 2, 3), "r.tabsUsed" to listOf(3, 1, 2))

    /** The library without [ids], as it is once their tabs have gone with them. */
    private fun without(ids: List<Int>, removed: RemovedBooks) = state
        .withCatalog(all.filter { it.id !in ids }, CatalogView())
        .update("lib.removed" to removed, "r.tabs" to listOf(1, 2, 3) - ids.toSet(), "r.tabsUsed" to listOf(3, 1, 2) - ids.toSet())

    @Test
    fun nothingIsOfferedUntilABookIsRemoved() = assertNull(state.removedBooks())

    @Test
    fun severalBooksAreRememberedTogether() {
        val removed = state.removing(listOf(2, 3))
        assertEquals(listOf(2, 3), removed.ids)
        assertEquals("Emma", removed.title)
        assertEquals(removed, without(listOf(2, 3), removed).removedBooks())
    }

    @Test
    fun theirTabsComeBackWhereTheyWere() {
        val back = without(listOf(2), state.removing(listOf(2))).let { it.puttingBack(it.removedBooks()!!) }
        assertNull(back.removedBooks())
        assertEquals(listOf(1, 2, 3), back.readerTabs())
        assertEquals(listOf(3, 1, 2), back.ints("r.tabsUsed"))
    }

    @Test
    fun aBookOpenedSinceKeepsItsTabAndOneClosedSinceStaysClosed() {
        val gone = without(listOf(2), state.removing(listOf(2))).update("r.tabs" to listOf(3, 4), "r.tabsUsed" to listOf(3, 4))
        val back = gone.puttingBack(gone.removedBooks()!!)
        assertEquals(listOf(2, 3, 4), back.readerTabs())
        assertEquals(listOf(2, 3, 4), back.ints("r.tabsUsed"))
    }

    @Test
    fun aBookThatWasNotOpenGetsNoTab() {
        val closed = state.update("r.tabs" to listOf(1), "r.tabsUsed" to listOf(1))
        val back = closed.puttingBack(closed.removing(listOf(2)))
        assertEquals(listOf(1), back.readerTabs())
    }
}
