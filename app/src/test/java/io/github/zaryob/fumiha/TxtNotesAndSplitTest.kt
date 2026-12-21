package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A text-flow book's pages move with the type: a mark must paint only its own words where they are
 * now, and opening the drawing split must leave the pen as it was.
 */
class TxtNotesAndSplitTest {
    @Test
    fun aSavedTextMarkPaintsOnlyItsOwnRange() {
        // The same words stand twice; the locator says which one was marked.
        assertEquals(8 until 11, savedMarkRange("one two one", sliceStart = 0, locator = "txt1:8:1", quote = "one"))
        assertEquals(4 until 7, savedMarkRange("abc xyz abc", sliceStart = 100, locator = "txt1:104:3", quote = "xyz"))
    }

    @Test
    fun anOldTextMarkPaintsItsFirstMatchOnce() {
        assertEquals(0 until 3, savedMarkRange("one two one", sliceStart = 0, locator = null, quote = "one"))
        assertNull(savedMarkRange("one two one", sliceStart = 0, locator = null, quote = "absent"))
    }

    @Test
    fun aTextNoteFollowsItsWordsToThePageTheyAreOnNow() {
        val pages = listOf(0..99, 100..199, 200..299)
        assertEquals(2, pagedNotePage(fallbackPage = 1, locator = "txt1:150:1", pages = pages))
        assertEquals(3, pagedNotePage(fallbackPage = 1, locator = "txt1:900:1", pages = pages))
        assertEquals(1, pagedNotePage(fallbackPage = 1, locator = null, pages = pages))
        assertEquals(4, pagedNotePage(fallbackPage = 4, locator = "txt1:150:1", pages = null))
    }

    @Test
    fun openingTheDrawingSplitLeavesThePenAsItWas() {
        // A finger that opens the drawing split still turns the book's page with a swipe.
        assertFalse(penAfterSplitChange("ink", penWasOn = false))
        assertTrue(penAfterSplitChange("ink", penWasOn = true))
        assertFalse(penAfterSplitChange("text", penWasOn = true))
        assertFalse(penAfterSplitChange(null, penWasOn = true))
    }
}
