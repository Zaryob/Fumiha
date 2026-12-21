package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SplitLayoutTest {
    private val verticalFold = FoldLine(
        position = 500.dp,
        orientation = FoldOrientation.Vertical,
        separatesWindow = true,
    )

    @Test
    fun theDividerSitsExactlyOnTheFold() {
        val geometry = splitGeometry(800.dp, verticalFold, bookShare = 0.5f)
        assertEquals(500f, geometry.divider.value)
        assertEquals(500f, geometry.book.value)
        assertEquals(300f, geometry.notebook.value)
        assertTrue(geometry.pinned)
    }

    @Test
    fun theFoldOutranksTheChosenStop() {
        val geometry = splitGeometry(800.dp, verticalFold, bookShare = SplitStop.BookSeventy.bookShare)
        assertEquals(500f, geometry.divider.value)
        assertEquals(500f, geometry.book.value)
    }

    @Test
    fun aHalfOpenedBookIsFiftyFiftyOnItsFold() {
        val centered = FoldLine(420.dp, FoldOrientation.Vertical, separatesWindow = true)
        val geometry = splitGeometry(840.dp, centered, bookShare = SplitStop.Even.bookShare)
        assertEquals(420f, geometry.divider.value)
        assertEquals(geometry.book.value, geometry.notebook.value)
    }

    @Test
    fun anOccludingHingeLeavesItsWidthEmpty() {
        val hinge = FoldLine(
            position = 500.dp,
            orientation = FoldOrientation.Vertical,
            separatesWindow = true,
            start = 496.dp,
            end = 504.dp,
            occludes = true,
        )
        val geometry = splitGeometry(800.dp, hinge, bookShare = 0.5f)
        assertEquals(496f, geometry.book.value)
        assertEquals(296f, geometry.notebook.value)
        assertEquals(8f, geometry.hinge.value)
        assertEquals(500f, geometry.divider.value)
    }

    @Test
    fun swappedBookSitsOnTheOtherSideOfTheHinge() {
        val hinge = FoldLine(
            position = 500.dp,
            orientation = FoldOrientation.Vertical,
            separatesWindow = true,
            start = 496.dp,
            end = 504.dp,
            occludes = true,
        )
        val geometry = splitGeometry(800.dp, hinge, bookShare = 0.5f, bookFirst = false)
        assertEquals(296f, geometry.book.value)
        assertEquals(496f, geometry.notebook.value)
    }

    @Test
    fun aFoldThatDoesNotSeparateTheWindowLeavesTheDividerFree() {
        val flat = FoldLine(500.dp, FoldOrientation.Vertical, separatesWindow = false)
        val geometry = splitGeometry(800.dp, flat, bookShare = SplitStop.BookSixty.bookShare)
        assertEquals(480f, geometry.divider.value, 0.01f)
        assertFalse(geometry.pinned)
    }

    @Test
    fun withoutAFoldTheStopPlacesTheDivider() {
        val geometry = splitGeometry(1000.dp, fold = null, bookShare = SplitStop.BookSixty.bookShare)
        assertEquals(600f, geometry.divider.value, 0.01f)
        assertEquals(600f, geometry.book.value, 0.01f)
        assertEquals(400f, geometry.notebook.value, 0.01f)
    }

    @Test
    fun aDragSettlesOnTheNearestStop() {
        assertEquals(SplitStop.Even, nearestSplitStop(0.52f))
        assertEquals(SplitStop.BookSixty, nearestSplitStop(0.58f))
        assertEquals(SplitStop.BookSeventy, nearestSplitStop(0.66f))
        assertEquals(SplitStop.BookSeventy, nearestSplitStop(0.9f))
    }

    @Test
    fun storedRatiosRestoreTheirStop() {
        assertEquals(SplitStop.Even, splitStopOf("50"))
        assertEquals(SplitStop.BookSixty, splitStopOf("40"))
        assertEquals(SplitStop.BookSeventy, splitStopOf("30"))
        // The old 45/55 stop is no longer offered; it restores to the nearest stop, 50/50.
        assertEquals(SplitStop.Even, splitStopOf("55"))
        assertEquals(SplitStop.Even, splitStopOf(null))
    }

    @Test
    fun eachStopSavesTheRatiosNotebookShare() {
        assertEquals("50", SplitStop.Even.storedValue)
        assertEquals("40", SplitStop.BookSixty.storedValue)
        assertEquals("30", SplitStop.BookSeventy.storedValue)
    }
}
