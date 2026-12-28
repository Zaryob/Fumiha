package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotebookArrivalTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    @Test
    fun onlyANotebookThatComesToThePageOrLeavesItMoves() {
        val alone = initialCatalogState().update("screen" to "reader", "r.book" to 1, "r.split" to null, "r.loading" to false, "r.err" to false)
        val beside = alone.update("r.split" to "text")
        assertTrue(alone.notebookMovesTo(beside))
        assertTrue(beside.notebookMovesTo(alone))
        assertFalse(beside.notebookMovesTo(beside.update("r.page" to 3)))
        assertFalse(alone.notebookMovesTo(alone.update("r.split" to "doc")))
        assertFalse(beside.notebookMovesTo(beside.update("r.split" to "doc")))
        // Alone on the screen, or beside another book, it is another page altogether.
        assertFalse(beside.notebookMovesTo(alone.update("r.scrap.full" to true)))
        assertFalse(alone.notebookMovesTo(beside.update("r.book" to 2)))
        assertFalse(alone.update("r.loading" to true).notebookMovesTo(beside))
    }

    @Test
    fun theOldTextGivesWayToTheNewOne() {
        val timing = NotebookArrivalTiming
        assertEquals(1f, timing.oldText(0f, coming = true))
        assertEquals(1f, timing.paper(0f, coming = true))
        assertEquals(0f, timing.oldText(85f, coming = true))
        assertEquals(0f, timing.paper(136f, coming = true), .001f)
        assertEquals(0f, timing.oldText(104f, coming = false), .001f)
        assertEquals(1f, timing.paper(104f, coming = false), .001f)
        assertEquals(0f, timing.paper(260f, coming = false))
    }

    @Test
    fun aWayTurnedBackOnTakesItsShareOfTheTime() {
        assertEquals(340, NotebookArrivalTiming.way(coming = true, share = 1f))
        assertEquals(260, NotebookArrivalTiming.way(coming = false, share = 1f))
        assertEquals(170, NotebookArrivalTiming.way(coming = true, share = .5f))
        assertEquals(120, NotebookArrivalTiming.way(coming = false, share = .1f))
    }

    @Test
    fun theNotebookLeavesOverItsOwnEdgeWithItsHandle() {
        val size = Size(1000f, 600f)
        val right = arrivalArea(size, stacked = false, bookFirst = true, edge = 497f, divider = 500f, grip = Size(10f, 44f))
        assertEquals(Rect(497f, 0f, 1000f, 600f), right.side)
        assertEquals(Rect(0f, 0f, 497f, 600f), right.book)
        assertEquals(Offset(505f, 0f), right.travel)
        val left = arrivalArea(size, stacked = false, bookFirst = false, edge = 503f, divider = 500f, grip = null)
        assertEquals(Offset(-503f, 0f), left.travel)
        assertEquals(Rect(503f, 0f, 1000f, 600f), left.book)
        val below = arrivalArea(size, stacked = true, bookFirst = true, edge = 296f, divider = 300f, grip = Size(60f, 28f))
        assertEquals(Offset(0f, 314f), below.travel)
        assertEquals(Rect(0f, 0f, 1000f, 296f), below.book)
        val above = arrivalArea(size, stacked = true, bookFirst = false, edge = 304f, divider = 300f, grip = null)
        assertEquals(Offset(0f, -304f), above.travel)
        assertEquals(Rect(0f, 304f, 1000f, 600f), above.book)
    }

    @Test
    fun onlyTheBooksPartOfThePictureIsLookedAt() {
        val pixels = IntArray(4 * 3) { it }
        assertContentEquals(intArrayOf(2, 3, 6, 7), lookedAt(pixels, 4, Rect(16f, 0f, 32f, 16f)))
        assertContentEquals(intArrayOf(), lookedAt(IntArray(0), 0, Rect(0f, 0f, 8f, 8f)))
    }

    @Test
    fun aPageIsLaidAnewOnceItsWordsStandStillInNewPlaces() {
        val before = IntArray(100) { if (it % 2 == 0) white else black }
        val after = IntArray(100) { if (it % 3 == 0) white else black }
        val empty = IntArray(100) { white }
        assertFalse(pageLaidAnew(before, null, after))
        assertFalse(pageLaidAnew(before, before, before))
        assertFalse(pageLaidAnew(before, before, after))
        assertFalse(pageLaidAnew(before, empty, empty))
        assertTrue(pageLaidAnew(before, after, after))
        // From an empty page to an empty page of another colour there are no words to wait for.
        assertTrue(pageLaidAnew(empty, IntArray(100) { black }, IntArray(100) { black }))
    }

    @Test
    fun aPagesViewIsPutWhereItStandsInThePicture() {
        assertEquals(IntRect(0, 40, 600, 840), placeInPicture(Rect(100f, 90f, 700f, 890f), Offset(100f, 50f)))
        assertEquals(IntRect(10, 0, 611, 800), placeInPicture(Rect(10.4f, 0f, 610.6f, 800.2f), Offset.Zero))
    }
}
