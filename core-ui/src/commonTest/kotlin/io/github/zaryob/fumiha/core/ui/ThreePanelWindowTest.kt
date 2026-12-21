package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The one rule that lets a phone folding in three lay its panels between the two hinges. It is not
 * a width rule: a wide tablet, an e-reader or a desktop window and a one-hinge phone never take it.
 */
class ThreePanelWindowTest {
    private fun fold(
        position: Int,
        orientation: FoldOrientation = FoldOrientation.Vertical,
        separatesWindow: Boolean = true,
        start: Int = position,
        end: Int = position,
    ): FoldLine = FoldLine(
        position = position.dp,
        orientation = orientation,
        separatesWindow = separatesWindow,
        start = start.dp,
        end = end.dp,
    )

    private fun window(widthDp: Int, vararg folds: FoldLine): WindowLayout = WindowLayout(
        widthDp = widthDp,
        heightDp = 800,
        fold = folds.firstOrNull(),
        folds = folds.toList(),
    )

    @Test
    fun aWindowWithoutAFoldNeverShowsThreePanels() {
        assertFalse(WindowLayout(widthDp = 1200, heightDp = 800).threePanels)
        assertFalse(WindowLayout(widthDp = 1600, heightDp = 1000).threePanels)
    }

    @Test
    fun aOneHingePhoneKeepsItsTwoPanelLayout() {
        assertFalse(window(1200, fold(600)).threePanels)
    }

    @Test
    fun twoVerticalFoldsWithRoomForEachPartShowThreePanels() {
        assertTrue(window(1200, fold(400), fold(800)).threePanels)
        // The boundary: three parts of exactly the readable width.
        assertTrue(window(900, fold(300), fold(600)).threePanels)
    }

    @Test
    fun aPartTooNarrowKeepsTodaysLayout() {
        // 250 / 400 / 250: the outer parts are below 300 dp.
        assertFalse(window(900, fold(250), fold(650)).threePanels)
    }

    @Test
    fun horizontalFoldsNeverShowThreePanels() {
        assertFalse(
            window(1200, fold(400, FoldOrientation.Horizontal), fold(800, FoldOrientation.Horizontal)).threePanels,
        )
        // One horizontal fold among the two also rules the three columns out.
        assertFalse(window(1200, fold(400), fold(800, FoldOrientation.Horizontal)).threePanels)
    }

    @Test
    fun aWideTabletAnEReaderOrADesktopWindowDoesNotChange() {
        // No folds however wide: the rule is about hinges, not about the window's width.
        assertFalse(WindowLayout(widthDp = 2000, heightDp = 1400).threePanels)
        assertFalse(WindowLayout(widthDp = 1860, heightDp = 2480).threePanels)
        assertFalse(WindowLayout(widthDp = 2560, heightDp = 1440).threePanels)
    }

    @Test
    fun theHingeStripItselfIsNotCountedAsAPart() {
        // 396 / 392 / 396 clear of two eight dp hinges; all three parts still have room.
        assertTrue(
            window(1200, fold(400, start = 396, end = 404), fold(800, start = 796, end = 804)).threePanels,
        )
        // Two wide hinges can leave the middle part too narrow while the outer ones still fit.
        assertFalse(
            window(1200, fold(410, start = 350, end = 470), fold(790, start = 730, end = 850)).threePanels,
        )
    }

    @Test
    fun aLowLandscapeWindowKeepsItsSideBarAndItsLayout() {
        // Wider than tall and under 480 dp high: today's one bar down the right edge, not
        // three columns sharing its width.
        val low = WindowLayout(
            widthDp = 1200,
            heightDp = 400,
            fold = fold(400),
            folds = listOf(fold(400), fold(800)),
        )
        assertTrue(low.usesSideBar)
        assertFalse(low.threePanels)
    }

    @Test
    fun theFirstFoldKeepsItsMeaning() {
        val first = fold(400)
        val layout = window(1200, first, fold(800))
        assertEquals(first, layout.fold)
        assertEquals(listOf(first, fold(800)), layout.folds)
    }

    @Test
    fun aFlatFoldStillCountsAsAHingeForThePanelRule() {
        // A fully open tri-fold reports flat folds; they are still the dividers between the panels.
        assertTrue(window(1200, fold(400, separatesWindow = false), fold(800, separatesWindow = false)).threePanels)
    }

    @Test
    fun anUnmeasuredWindowDoesNotTakeTheRule() {
        assertFalse(WindowLayout(folds = listOf(fold(400), fold(800))).threePanels)
    }
}
