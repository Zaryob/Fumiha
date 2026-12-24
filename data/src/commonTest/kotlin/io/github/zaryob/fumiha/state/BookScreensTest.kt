package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookScreensTest {
    // Four files of three positions each, two screens each here, as in the book that skipped pages.
    private val starts = listOf(1, 4, 7, 10)

    private fun state(screens: BookScreens, file: Int, part: Int, count: Int, position: Int): UiState {
        screens.measured(file, count)
        return initialCatalogState().update(
            "r.epub" to true, "r.pos.total" to 12, "r.pos.starts" to starts, "r.pos.at" to position, "r.page" to file + 1,
            "r.scr.starts" to starts, "r.scr.counts" to screens.counts(file), "r.scr.file" to file, "r.part" to part, "r.parts" to count,
        )
    }

    @Test
    fun everyTurnCountsOnByOne() {
        val screens = BookScreens(starts, 12)
        val shown = starts.indices.flatMap { file -> (1..2).map { part -> state(screens, file, part, 2, starts[file] + (part - 1) * 2).screenPage } }
        assertEquals((1..8).toList(), shown)
        assertEquals(8, state(screens, 3, 2, 2, 12).screenPages)
    }

    @Test
    fun filesOfOtherLengthsThanReckonedDoNotBreakTheCount() {
        val real = listOf(3, 7, 1, 5)
        for (from in real.indices) {
            val screens = BookScreens(starts, 12)
            // On to the end, back to the beginning and on again, from wherever the book was opened.
            val path = (from..3).flatMap { file -> (1..real[file]).map { file to it } } +
                (3 downTo 0).flatMap { file -> (real[file] downTo 1).map { file to it } }.drop(1)
            val shown = path.map { (file, part) -> state(screens, file, part, real[file], starts[file]).screenPage }
            shown.zipWithNext().forEachIndexed { at, (a, b) ->
                val near = path[at + 1].first <= 1
                assertTrue(kotlin.math.abs(a - b) == 1 || near, "from $from at $at: $a then $b")
            }
            val again = real.indices.flatMap { file -> (1..real[file]).map { state(screens, file, it, real[file], starts[file]).screenPage } }
            assertEquals((1..16).toList(), again)
        }
    }

    @Test
    fun aTypedPageLeadsToItsOwnScreen() {
        val screens = BookScreens(starts, 12)
        starts.indices.forEach { screens.measured(it, 2) }
        val at = state(screens, 0, 1, 2, 1)
        for (page in 1..8) assertEquals(Triple((page - 1) / 2, (page - 1) % 2, 2), at.placeOfScreen(page))
        assertEquals(Triple(3, 1, 2), at.placeOfScreen(99))
    }

    @Test
    fun whatIsKeptByPositionIsShownByPageAndStaysAsItIs() {
        val screens = BookScreens(starts, 12)
        starts.indices.forEach { screens.measured(it, 2) }
        val at = state(screens, 1, 2, 2, 6)
        assertEquals(4, at.screenPageOf(6))
        assertEquals(5, at.screenPageOf(7))
        // A bookmark is still kept by its position, which is the same on every device.
        assertEquals(listOf(6), at.reduce("zact:bm").ints("r.bms"))
        // Without a count the numbers are the positions, and a book of pages keeps its own.
        assertEquals(6, at.update("r.scr.counts" to emptyList<Int>()).screenPage)
        assertEquals(12, at.update("r.scr.counts" to emptyList<Int>()).screenPages)
    }

    @Test
    fun whatIsKnownIsKept() {
        val screens = BookScreens(starts, 12)
        screens.measured(1, 5)
        screens.measured(3, 2)
        assertEquals("1:5,3:2", screens.saved())
        assertEquals(screens.counts(0), BookScreens(starts, 12, screens.saved()).counts(0))
        assertEquals(listOf(3, 3, 3, 3), BookScreens(starts, 12, "9:4,x,1:-3").counts(0))
    }
}
