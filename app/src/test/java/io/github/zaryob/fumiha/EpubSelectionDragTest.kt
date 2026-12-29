package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
        listOf(null, "", "null", "true", "[]").forEach {
            assertFalse(epubSelectionDragged(it))
            assertFalse(epubTapLetGo(tap = 200, pickedAt = 100, answer = it))
        }
    }

    private val taps = PageTaps(slop = 8f, longPressMs = 400)

    @Test fun aTapThatLetsTheWordsGoIsKnownAtOnce() {
        taps.down(10f, 10f, at = 1_000)
        assertFalse(epubTapLetGo(taps.last, pickedAt = 500, answer = "[5,false]"))
        taps.moved(13f, 10f)
        taps.up(at = 1_080)
        assertTrue(epubTapLetGo(taps.last, pickedAt = 500, answer = "[5,false]"))
    }

    @Test fun aHandleBeingDraggedIsWaitedFor() {
        // The words stay picked, whatever was tapped before.
        assertFalse(epubTapLetGo(tap = 1_000, pickedAt = 500, answer = "[5,true]"))
        // The touch on the handle is not on the page: the last tap there is from before the words were picked.
        assertFalse(epubTapLetGo(tap = 400, pickedAt = 500, answer = "[5,false]"))
        assertFalse(epubTapLetGo(tap = null, pickedAt = 500, answer = "[5,false]"))
    }

    @Test fun aLongPressADragAndTwoFingersAreNoTap() {
        taps.down(10f, 10f, at = 1_000)
        taps.up(at = 1_401)
        assertNull(taps.last)
        taps.down(10f, 10f, at = 2_000)
        taps.moved(40f, 10f)
        taps.moved(10f, 10f)
        taps.up(at = 2_050)
        assertNull(taps.last)
        taps.down(10f, 10f, at = 3_000)
        taps.lost()
        taps.up(at = 3_050)
        assertNull(taps.last)
    }

    @Test fun eachTapIsItsOwn() {
        taps.down(10f, 10f, at = 1_000)
        taps.up(at = 1_050)
        val first = taps.last
        // Until the next tap is whole, what the page tells late is still about the first.
        taps.down(10f, 10f, at = 1_300)
        assertEquals(first, taps.last)
        taps.up(at = 1_350)
        assertNotEquals(first, taps.last)
    }
}
