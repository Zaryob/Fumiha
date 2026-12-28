package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneOpenBooksTest {
    private fun step(front: Int, moved: Float, rightToLeft: Boolean = false) = stripStep(front, 4, moved, 32f, rightToLeft)

    @Test
    fun aStrokeBringsTheNextBookOrTheOneBefore() {
        assertEquals(1, step(0, -80f))
        assertEquals(1, step(2, 80f))
    }

    @Test
    fun aShortStrokeLeavesTheStripAsItIs() {
        assertEquals(1, step(1, -31f))
        assertEquals(1, step(1, 31f))
    }

    @Test
    fun theStripEndsAtItsFirstAndLastBook() {
        assertEquals(0, step(0, 80f))
        assertEquals(3, step(3, -80f))
    }

    @Test
    fun aRightToLeftStripRunsTheOtherWay() {
        assertEquals(2, step(1, 80f, rightToLeft = true))
        assertEquals(0, step(1, -80f, rightToLeft = true))
    }

    @Test
    fun theOpenBooksShareTheNotebooksRowOnceThereAreSeveral() {
        assertEquals(LibraryWays.Both, libraryWays(thin = true, open = 2, notebook = true, covers = true))
        assertEquals(LibraryWays.Both, libraryWays(thin = true, open = 9, notebook = true, covers = true))
        assertEquals(LibraryWays.Books, libraryWays(thin = true, open = 4, notebook = false, covers = true))
        // The library as a list has no notebook in it.
        assertEquals(LibraryWays.Books, libraryWays(thin = true, open = 4, notebook = true, covers = false))
    }

    @Test
    fun withOneBookOrNoneTheRowIsTheNotebooks() {
        for (open in 0..1) {
            assertEquals(LibraryWays.Notebook, libraryWays(thin = true, open = open, notebook = true, covers = true))
            assertEquals(LibraryWays.None, libraryWays(thin = true, open = open, notebook = false, covers = true))
        }
    }

    @Test
    fun outsideTheThinFormTheRowNeverHoldsTheOpenBooks() {
        for (open in 0..4) {
            assertEquals(LibraryWays.Notebook, libraryWays(thin = false, open = open, notebook = true, covers = true))
            assertEquals(LibraryWays.None, libraryWays(thin = false, open = open, notebook = true, covers = false))
        }
    }
}
