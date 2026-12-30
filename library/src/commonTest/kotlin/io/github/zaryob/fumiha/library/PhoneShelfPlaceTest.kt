package io.github.zaryob.fumiha.library

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the phone's list of books stands when the library is on the screen again. */
class PhoneShelfPlaceTest {
    @Test fun anotherBookBeingReadBringsTheListToItsHead() {
        assertTrue(toHead(was = 1, now = 2, index = 5, offset = 40))
        assertTrue(toHead(was = null, now = 2, index = 5, offset = 40))
    }

    @Test fun theSameBookLeavesTheListWhereItWas() {
        assertFalse(toHead(was = 1, now = 1, index = 5, offset = 40))
        assertFalse(toHead(was = 1, now = 1, index = 5, offset = 0))
        assertFalse(toHead(was = 1, now = 1, index = 0, offset = 12))
    }

    @Test fun aListAtItsHeadShowsTheBookThatCameInAboveIt() {
        assertTrue(toHead(was = 1, now = 1, index = 0, offset = 0))
        assertTrue(toHead(was = 1, now = 1, index = 1, offset = 0))
    }

    @Test fun withoutABookBeingReadTheListStays() {
        assertFalse(toHead(was = 1, now = null, index = 5, offset = 40))
        assertFalse(toHead(was = null, now = null, index = 0, offset = 0))
    }

    @Test fun theBandIsTheHeadOfACoverPage() {
        assertEquals(7, headBook(band = 7, reading = 7, first = 3))
    }

    @Test fun withoutABandTheBookBeingReadIsTheHeadOnlyAsTheFirstRow() {
        assertEquals(7, headBook(band = null, reading = 7, first = 7))
        assertNull(headBook(band = null, reading = 7, first = 3))
        assertNull(headBook(band = null, reading = null, first = 3))
    }

    @Test fun shelfBottomPaddingClearsHomeBarAndSelectionFooter() {
        assertEquals(12.dp, shelfBottomPadding(12.dp, 0.dp, selecting = false))
        assertEquals(33.dp, shelfBottomPadding(12.dp, 21.dp, selecting = false))
        assertEquals(93.dp, shelfBottomPadding(12.dp, 21.dp, selecting = true))
    }
}
