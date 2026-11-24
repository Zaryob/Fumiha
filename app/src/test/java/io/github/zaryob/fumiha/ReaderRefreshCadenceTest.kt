package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderRefreshCadenceTest {
    @Test fun countsPageChangesAcrossViewsAndResetsForAnotherBook() {
        val refresh = ReaderRefreshCadence()
        val first = Any()
        val second = Any()

        assertFalse(refresh.pageDisplayed(first, "1", 2))
        assertFalse(refresh.pageDisplayed(first, "1", 2))
        assertFalse(refresh.pageDisplayed(first, "2", 2))
        assertFalse(refresh.pageDisplayed(first, "2", 2))
        assertTrue(refresh.pageDisplayed(first, "3", 2))
        assertFalse(refresh.pageDisplayed(first, "4", 2))
        assertFalse(refresh.pageDisplayed(second, "4", 2))
        assertFalse(refresh.pageDisplayed(second, "5", 2))
        assertTrue(refresh.pageDisplayed(second, "6", 2))
    }

    @Test fun changingTheIntervalOrRefreshingManuallyClearsTheCount() {
        val refresh = ReaderRefreshCadence()
        val document = Any()

        assertFalse(refresh.pageDisplayed(document, "1", 5))
        assertFalse(refresh.pageDisplayed(document, "2", 5))
        assertFalse(refresh.pageDisplayed(document, "3", 2))
        refresh.resetCount()
        assertFalse(refresh.pageDisplayed(document, "4", 2))
        assertTrue(refresh.pageDisplayed(document, "5", 2))
        assertFalse(refresh.pageDisplayed(document, "6", 0))
        assertFalse(refresh.pageDisplayed(document, "7", 0))
        assertFalse(refresh.pageDisplayed(document, "8", 2))
        assertTrue(refresh.pageDisplayed(document, "9", 2))
    }
}
