package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShelvesTest {
    private val sea = DemoShelf("Deniz", listOf(1, 2), 10)
    private val school = DemoShelf("Okul", listOf(2), 11)
    private fun state(vararg shelves: DemoShelf) = initialCatalogState().withCatalog(emptyList(), CatalogView(shelves = shelves.toList()))
    private fun UiState.ids(shelf: Long) = catalog!!.shelves.single { it.catalogId == shelf }.ids

    @Test
    fun aBookIsTickedOnEachShelfByItself() {
        val state = state(sea, school).ticked(school.touched(listOf(1), before = listOf(2))!!)
        assertEquals(listOf(2, 1), state.ids(11))
        assertEquals(listOf(1, 2), state.ids(10))
        assertTrue(state.catalog!!.shelves.all { it.holds(listOf(1)) })
        val off = state.ticked(sea.touched(listOf(1), before = listOf(1, 2))!!)
        assertEquals(listOf(2), off.ids(10))
        assertEquals(listOf(2, 1), off.ids(11))
    }

    @Test
    fun severalBooksAreAddedAndATouchTakenBackLeavesTheOnesThatWereThere() {
        val chosen = listOf(1, 2, 3)
        assertFalse(school.holds(chosen))
        val on = school.touched(chosen, before = school.ids)!!
        assertEquals(ShelfTick(11, listOf(1, 3), on = true), on)
        val full = state(school).ticked(on).catalog!!.shelves.single()
        assertTrue(full.holds(chosen))
        assertEquals(ShelfTick(11, listOf(1, 3), on = false), full.touched(chosen, before = school.ids))
        // All of them were on it from the start: then it is all of them that come off.
        assertEquals(ShelfTick(10, listOf(1, 2), on = false), sea.touched(listOf(1, 2), before = sea.ids))
        assertNull(sea.touched(emptyList(), sea.ids))
    }

    @Test
    fun theTouchReadsBackFromItsAction() {
        for (tick in listOf(ShelfTick(7, listOf(1, 2), true), ShelfTick(7, listOf(3), false))) {
            assertEquals(tick, shelfTickOf(tick.action.removePrefix("catalog:")))
        }
        for (bad in listOf("onShelf:7:", "onShelf:x:1", "favorite:7:1", "onShelf:7")) assertNull(shelfTickOf(bad))
    }

    @Test
    fun theOpenShelfStaysOpenWhenItsPlaceChangesAndIsLeftWhenItGoes() {
        val open = state(sea, school).update("lib.source" to "shelves", "lib.shelf" to 1, "sheet" to "deleteShelf")
        val moved = open.withCatalog(emptyList(), CatalogView(shelves = listOf(DemoShelf("Bilim", emptyList(), 12), sea, school)))
        assertEquals(2, moved.i("lib.shelf", -1))
        assertEquals("deleteShelf", moved.s("sheet"))
        val gone = open.withCatalog(emptyList(), CatalogView(shelves = listOf(sea)))
        assertNull(gone.value("lib.shelf"))
        assertNull(gone.value("sheet"))
    }
}
