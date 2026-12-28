package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotebookOpeningTest {
    private val library = NotebookSpot(null, "library")
    private val shelf = NotebookSpot(null, "shelf")
    private val reader = NotebookSpot(null, "reader")
    private val page = NotebookSpot("nb-1", "notes")

    @Test
    fun aNotebookOpensFromTheShelfAndTheLibraryAndClosesBackToThem() {
        for (from in listOf(library, shelf)) {
            assertEquals(NotebookMove.OPENS, notebookMove(from, page))
            assertEquals(NotebookMove.CLOSES, notebookMove(page, from))
        }
    }

    @Test
    fun noCoverMovesBetweenABookAndANotebookNorBetweenTwoNotebooks() {
        assertEquals(NotebookMove.NONE, notebookMove(reader, page))
        assertEquals(NotebookMove.NONE, notebookMove(page, reader))
        assertEquals(NotebookMove.NONE, notebookMove(page, NotebookSpot("nb-2", "notes")))
        assertEquals(NotebookMove.NONE, notebookMove(library, shelf))
    }

    @Test
    fun theTurnTakesWhatTheBandAndTheRiseLeaveOfASecond() {
        assertEquals(1000, NOTEBOOK_OPENING_MS)
        assertEquals(600, NOTEBOOK_CLOSING_MS)
        assertEquals(260, NOTEBOOK_TURN_FROM_MS)
        assertEquals(740, NOTEBOOK_TURN_MS)
    }

    @Test
    fun theCoverWaitsForThePageButNotForLongerThanABookDoes() {
        fun turnsAt(ready: Long?) =
            (0L..5000L).first { coverMayTurn(it, it, pageReady = ready != null && it >= ready, from = NOTEBOOK_TURN_FROM_MS) }
        assertEquals(260L, turnsAt(ready = 10))
        assertEquals(700L, turnsAt(ready = 700))
        assertEquals(PAGE_WAIT_MS, turnsAt(ready = null))
    }

    @Test
    fun theBandComesOffBeforeTheCoverTurns() {
        val shut = notebookOpeningAt(0f, 0f)
        assertEquals(0f, shut.band)
        assertEquals(0f, shut.grown)
        assertEquals(1f, notebookOpeningAt(0.2f, 0f).band)
        assertEquals(0f, notebookClosingAt(0.26f, lands = true).turning)
        val open = notebookOpeningAt(1f, 1f)
        assertEquals(1f, open.grown)
        assertEquals(1f, open.shown)
    }

    @Test
    fun aClosingCoverEndsShutInItsPlace() {
        assertEquals(1f, notebookClosingAt(1f, lands = true).turning)
        val last = notebookClosingAt(0f, lands = true)
        assertEquals(0f, last.band)
        assertEquals(0f, last.grown)
        assertEquals(0f, last.turning)
        assertEquals(1f, last.shown)
    }

    @Test
    fun aClosingCoverWithNoPlaceToGoShutsWhereItIsAndThenFades() {
        for (left in listOf(1f, 0.6f, 0.26f, 0.1f, 0f)) assertEquals(1f, notebookClosingAt(left, lands = false).grown)
        assertEquals(1f, notebookClosingAt(0.26f, lands = false).shown)
        assertTrue(notebookClosingAt(0.1f, lands = false).shown < 1f)
        assertEquals(0f, notebookClosingAt(0f, lands = false).shown)
    }
}
