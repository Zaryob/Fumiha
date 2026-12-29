package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubSelectionDragTest {
    @Test fun wordsThatAreStillChangingAreBeingDragged() {
        assertTrue(epubSelectionDragged("[0,true]"))
        assertTrue(epubSelectionDragged("[299, true]"))
    }

    @Test fun aTapThatLetsTheWordsGoIsNoDrag() {
        // Taken for one, it hid the sheet as if a handle were held, and the sheet never went down.
        assertFalse(epubSelectionDragged("[20,false]"))
    }

    @Test fun wordsHeldStillAreNotDragged() {
        assertFalse(epubSelectionDragged("[300,true]"))
        assertFalse(epubSelectionDragged("[-1,true]"))
    }

    @Test fun aPageThatDoesNotAnswerIsNotDragged() {
        listOf(null, "", "null", "true", "[]").forEach { assertFalse(epubSelectionDragged(it)) }
    }
}
