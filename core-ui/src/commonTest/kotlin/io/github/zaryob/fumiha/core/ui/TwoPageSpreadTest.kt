package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The one width rule the reader asks before it shows an EPUB as two pages across. */
class TwoPageSpreadTest {
    private fun window(width: Int, height: Int) = WindowLayout(widthDp = width, heightDp = height)

    @Test
    fun theBoundaryIsSevenHundredPointsWide() {
        assertTrue(window(700, 500).canShowTwoPages)
        assertFalse(window(699, 500).canShowTwoPages)
    }

    @Test
    fun theWindowMustLieWiderThanItIsTall() {
        assertTrue(window(1000, 700).canShowTwoPages)
        // Exactly square does not lie across, and a window taller than wide runs the other way.
        assertFalse(window(1000, 1000).canShowTwoPages)
        assertFalse(window(1000, 1001).canShowTwoPages)
    }

    @Test
    fun aLowWindowWithItsBarDownTheSideKeepsOnePage() {
        // A phone on its side: wider than tall and over 700 dp, but the side bar leaves no room.
        assertFalse(window(900, 479).canShowTwoPages)
        assertTrue(window(900, 480).canShowTwoPages)
    }

    @Test
    fun aWindowFoldingInThreeKeepsTheWholeWidthForTheSpread() {
        // Two folds at a third and two thirds: a gutter on either one would leave a whole part
        // empty, so the two pages take the whole width and the spread is not inset at all.
        val folds = listOf(
            FoldLine(position = 400.dp, orientation = FoldOrientation.Vertical, separatesWindow = true),
            FoldLine(position = 800.dp, orientation = FoldOrientation.Vertical, separatesWindow = true),
        )
        val window = WindowLayout(widthDp = 1200, heightDp = 800, fold = folds.first(), folds = folds)
        assertEquals(1200, window.spreadWidthDp)
        assertEquals(0.dp to 0.dp, window.twoPageInsets)
        assertTrue(window.canShowTwoPages)
    }

    @Test
    fun aSeparatingVerticalFoldKeepsThePagesEvenOnItself() {
        val fold = FoldLine(position = 500.dp, orientation = FoldOrientation.Vertical, separatesWindow = true)
        val spread = window(1000, 700).copy(fold = fold)
        // A centred fold leaves the whole window for the two pages.
        assertEquals(1000, spread.spreadWidthDp)
        assertEquals(0.dp to 0.dp, spread.twoPageInsets)
        assertTrue(spread.canShowTwoPages)

        // Off centre, the pages shrink to the narrower half twice over and the gutter moves with them.
        val offCentre = window(1000, 700).copy(
            fold = fold.copy(position = 420.dp, start = 416.dp, end = 424.dp),
        )
        assertEquals(840, offCentre.spreadWidthDp)
        assertEquals(0.dp to 160.dp, offCentre.twoPageInsets)
        assertTrue(offCentre.canShowTwoPages)
    }

    @Test
    fun aFoldThatLeavesTheWindowWholeDoesNotMoveThePages() {
        val crease = FoldLine(
            position = 400.dp,
            orientation = FoldOrientation.Vertical,
            separatesWindow = false,
            start = 396.dp,
            end = 404.dp,
            occludes = true,
        )
        val window = window(1000, 700).copy(fold = crease)
        assertEquals(1000, window.spreadWidthDp)
        assertEquals(0.dp to 0.dp, window.twoPageInsets)
    }

    @Test
    fun aSpreadPinchedBelowReadableWidthDoesNotOpen() {
        // A fold near the edge leaves 2 x 300 dp of page: two pages would be too narrow.
        val fold = FoldLine(position = 300.dp, orientation = FoldOrientation.Vertical, separatesWindow = true)
        assertFalse(window(1000, 700).copy(fold = fold).canShowTwoPages)
    }

    @Test
    fun anUnmeasuredWindowShowsOnePage() {
        assertFalse(WindowLayout().canShowTwoPages)
    }
}
