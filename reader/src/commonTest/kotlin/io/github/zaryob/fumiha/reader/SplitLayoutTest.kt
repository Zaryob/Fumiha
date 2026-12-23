package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
        // The old 45/55 stop is no longer offered; it lies between two stops and restores to one of them.
        assertTrue(splitStopOf("55") in listOf(SplitStop.BookForty, SplitStop.Even))
        assertEquals(SplitStop.Even, splitStopOf(null))
    }

    @Test
    fun eachStopSavesTheRatiosNotebookShare() {
        assertEquals("50", SplitStop.Even.storedValue)
        assertEquals("40", SplitStop.BookSixty.storedValue)
        assertEquals("30", SplitStop.BookSeventy.storedValue)
    }

    private fun fold(
        position: Int,
        start: Int = position,
        end: Int = position,
    ): FoldLine = FoldLine(
        position = position.dp,
        orientation = FoldOrientation.Vertical,
        separatesWindow = true,
        start = start.dp,
        end = end.dp,
    )

    @Test
    fun threePanelsSitBetweenTwoFolds() {
        val geometry = threePanelGeometry(1200.dp, listOf(fold(400), fold(800)))!!
        assertEquals(400f, geometry.left.value)
        assertEquals(400f, geometry.book.value)
        assertEquals(400f, geometry.right.value)
        assertEquals(0f, geometry.leftStart.value)
        assertEquals(400f, geometry.bookStart.value)
        assertEquals(800f, geometry.rightStart.value)
        assertEquals(400f, geometry.firstDivider.value)
        assertEquals(800f, geometry.secondDivider.value)
    }

    @Test
    fun aThickHingeKeepsItsWholeStripEmpty() {
        val geometry = threePanelGeometry(
            1200.dp,
            listOf(fold(400, start = 396, end = 404), fold(800, start = 796, end = 804)),
        )!!
        // The left pane ends before the first hinge and the middle starts after it.
        assertEquals(396f, geometry.left.value)
        assertEquals(404f, geometry.bookStart.value)
        assertEquals(392f, geometry.book.value)
        assertEquals(804f, geometry.rightStart.value)
        assertEquals(396f, geometry.right.value)
    }

    @Test
    fun noPanelCrossesAFold() {
        val folds = listOf(fold(400, start = 396, end = 404), fold(800, start = 796, end = 804))
        val geometry = threePanelGeometry(1200.dp, folds)!!
        assertTrue(geometry.leftStart + geometry.left <= folds[0].start)
        assertTrue(geometry.bookStart >= folds[0].end)
        assertTrue(geometry.bookStart + geometry.book <= folds[1].start)
        assertTrue(geometry.rightStart >= folds[1].end)
    }

    @Test
    fun threePanelsNeedExactlyTwoVerticalFolds() {
        assertNull(threePanelGeometry(1200.dp, emptyList()))
        assertNull(threePanelGeometry(1200.dp, listOf(fold(600))))
        assertNull(
            threePanelGeometry(
                1200.dp,
                listOf(
                    FoldLine(400.dp, FoldOrientation.Horizontal, separatesWindow = true),
                    FoldLine(800.dp, FoldOrientation.Horizontal, separatesWindow = true),
                ),
            ),
        )
        assertNull(threePanelGeometry(1200.dp, listOf(fold(400), fold(800), fold(1100))))
    }

    @Test
    fun aPartWithNoWidthLeavesNoThreePanelGeometry() {
        assertNull(threePanelGeometry(1200.dp, listOf(fold(0), fold(800))))
        assertNull(threePanelGeometry(1200.dp, listOf(fold(400), fold(1200))))
        assertNull(threePanelGeometry(800.dp, listOf(fold(400), fold(400))))
    }

    @Test
    fun aDividerLetGoAtAnEdgeClosesThePageItWasDraggedOver() {
        assertEquals(SplitPage.Book, splitDragCloses(0.05f))
        assertEquals(SplitPage.Book, splitDragCloses(SPLIT_CLOSE_SHARE))
        assertEquals(SplitPage.Side, splitDragCloses(0.96f))
        // Anywhere else it settles on the nearest stop, as it always did.
        assertNull(splitDragCloses(0.22f))
        assertNull(splitDragCloses(0.5f))
        assertNull(splitDragCloses(0.78f))
        assertEquals(SplitStop.BookSeventy, nearestSplitStop(0.78f))
        // Either page can be made the small one.
        assertEquals(SplitStop.BookThirty, nearestSplitStop(0.22f))
        assertEquals(SplitStop.BookForty, nearestSplitStop(0.42f))
        SplitStop.entries.forEach { assertEquals(it, splitStopOf(it.storedValue)) }
    }

    @Test
    fun theSidePagesInkStepsAreSentToTheSidePageAndNothingElseIs() {
        assertEquals("side:ink:3:#000:1,2 3,4:pen:0:", sideInkAction("ink:3:#000:1,2 3,4:pen:0:"))
        assertEquals("side:eraseInkAt:page:stroke:12:1,2", sideInkAction("eraseInkAt:page:stroke:12:1,2"))
        assertEquals("side:eraseInkBatch:page:0,2", sideInkAction("eraseInkBatch:page:0,2"))
        assertEquals("side:undo:page", sideInkAction("undo:page"))
        // What is not ink stays what it was: folding the pen's panel, turning the page.
        assertEquals("penFold", sideInkAction("penFold"))
        assertEquals("compareTurn:1", sideInkAction("compareTurn:1"))
    }

    @Test
    fun theLanguagesAPackIsMissingForAreReadFromEitherPlatformsList() {
        assertEquals(listOf("tr"), languageCodesIn("tr"))
        assertEquals(listOf("en", "tr"), languageCodesIn("EN + TR"))
        assertEquals(listOf("en", "tr"), languageCodesIn("en / tr"))
        assertEquals(emptyList(), languageCodesIn(""))
    }
}
