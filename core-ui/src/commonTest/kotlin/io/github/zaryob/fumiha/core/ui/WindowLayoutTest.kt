package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowLayoutTest {
    @Test
    fun widthClassBoundaries() {
        assertEquals(WindowWidthClass.Compact, WindowLayout(widthDp = 0, heightDp = 800).widthClass)
        assertEquals(WindowWidthClass.Compact, WindowLayout(widthDp = 599, heightDp = 800).widthClass)
        assertEquals(WindowWidthClass.Medium, WindowLayout(widthDp = 600, heightDp = 800).widthClass)
        assertEquals(WindowWidthClass.Medium, WindowLayout(widthDp = 839, heightDp = 800).widthClass)
        assertEquals(WindowWidthClass.Expanded, WindowLayout(widthDp = 840, heightDp = 800).widthClass)
        assertEquals(WindowWidthClass.Expanded, WindowLayout(widthDp = 1280, heightDp = 800).widthClass)
    }

    @Test
    fun narrowPhoneBreakpointIsFourHundred() {
        assertTrue(WindowLayout(widthDp = 399, heightDp = 800).isVeryNarrowWidth)
        assertFalse(WindowLayout(widthDp = 400, heightDp = 800).isVeryNarrowWidth)
    }

    @Test
    fun phoneBreakpointIsFourHundredEighty() {
        assertTrue(WindowLayout(widthDp = 479, heightDp = 800).isPhoneWidth)
        assertFalse(WindowLayout(widthDp = 480, heightDp = 800).isPhoneWidth)
    }

    @Test
    fun sideBySideBreakpointIsFiveHundredSixty() {
        assertFalse(WindowLayout(widthDp = 559, heightDp = 800).showsSideBySide)
        assertTrue(WindowLayout(widthDp = 560, heightDp = 800).showsSideBySide)
    }

    @Test
    fun tabletBreakpointIsSixHundred() {
        assertFalse(WindowLayout(widthDp = 599, heightDp = 800).isTabletWidth)
        assertTrue(WindowLayout(widthDp = 600, heightDp = 800).isTabletWidth)
    }

    @Test
    fun smallScreenUsesTheWindowsNarrowSide() {
        // A phone on its side keeps the narrow side of the upright window, as the old smallest width did.
        assertTrue(WindowLayout(widthDp = 800, heightDp = 360).isSmallScreen)
        assertTrue(WindowLayout(widthDp = 360, heightDp = 800).isSmallScreen)
        assertFalse(WindowLayout(widthDp = 600, heightDp = 800).isSmallScreen)
        assertFalse(WindowLayout(widthDp = 800, heightDp = 600).isSmallScreen)
        assertEquals(600, WindowLayout(widthDp = 600, heightDp = 1000).smallestWidthDp)
    }

    @Test
    fun smallScreenBoundaryIsFiveHundredNinetyNine() {
        assertTrue(WindowLayout(widthDp = 599, heightDp = 900).isSmallScreen)
        assertFalse(WindowLayout(widthDp = 600, heightDp = 900).isSmallScreen)
        // The narrow side is short even though the window is wide.
        assertTrue(WindowLayout(widthDp = 900, heightDp = 599).isSmallScreen)
    }

    @Test
    fun largeScreenBreakpointIsEightHundredForty() {
        assertFalse(WindowLayout(widthDp = 839, heightDp = 1000).isLargeScreen)
        assertTrue(WindowLayout(widthDp = 840, heightDp = 1000).isLargeScreen)
        // Held on its side the narrow side stays the same, as the old smallest width did.
        assertTrue(WindowLayout(widthDp = 1280, heightDp = 840).isLargeScreen)
        assertFalse(WindowLayout(widthDp = 1280, heightDp = 839).isLargeScreen)
    }

    @Test
    fun wideBreakpointIsSevenHundred() {
        assertFalse(WindowLayout(widthDp = 699, heightDp = 800).isWideWidth)
        assertTrue(WindowLayout(widthDp = 700, heightDp = 800).isWideWidth)
    }

    @Test
    fun shortWindowBreakpointIsFourHundredEighty() {
        assertTrue(WindowLayout(widthDp = 800, heightDp = 479).isShortWindow)
        assertFalse(WindowLayout(widthDp = 800, heightDp = 480).isShortWindow)
    }

    @Test
    fun lowWindowBreakpointIsSevenHundred() {
        assertTrue(WindowLayout(widthDp = 800, heightDp = 699).isLowWindow)
        assertFalse(WindowLayout(widthDp = 800, heightDp = 700).isLowWindow)
    }

    @Test
    fun sideBarNeedsAWindowWiderThanItIsTallAndLow() {
        // A phone on its side: 480 dp is the short-window line, and the window must lie across.
        assertTrue(WindowLayout(widthDp = 850, heightDp = 390).usesSideBar)
        assertTrue(WindowLayout(widthDp = 667, heightDp = 375).usesSideBar)
        assertTrue(WindowLayout(widthDp = 850, heightDp = 479).usesSideBar)
        assertFalse(WindowLayout(widthDp = 850, heightDp = 480).usesSideBar)
        assertFalse(WindowLayout(widthDp = 390, heightDp = 850).usesSideBar)
        assertFalse(WindowLayout(widthDp = 390, heightDp = 390).usesSideBar)
        // A ten-inch tablet on its side is wide but not low, so its bars stay where they were.
        assertFalse(WindowLayout(widthDp = 1120, heightDp = 840).usesSideBar)
        assertFalse(WindowLayout(widthDp = 1024, heightDp = 768).usesSideBar)
        // Half-folded on a table, the reader has its own two bands and keeps them.
        assertFalse(WindowLayout(widthDp = 850, heightDp = 390, posture = WindowPosture.Tabletop).usesSideBar)
    }

    @Test
    fun noFoldAndFlatPostureAreTheDefaults() {
        val window = WindowLayout(widthDp = 800, heightDp = 600)
        assertNull(window.fold)
        assertEquals(WindowPosture.Flat, window.posture)
        assertTrue(window.isSpecified)
    }

    @Test
    fun foldAndPostureAreCarried() {
        val fold = FoldLine(position = 400.dp, orientation = FoldOrientation.Vertical, separatesWindow = true)
        val window = WindowLayout(
            widthDp = 800,
            heightDp = 900,
            fold = fold,
            posture = WindowPosture.Book,
        )
        assertEquals(fold, window.fold)
        assertEquals(FoldOrientation.Vertical, window.fold?.orientation)
        assertTrue(window.fold?.separatesWindow == true)
        assertEquals(WindowPosture.Book, window.posture)
    }

    @Test
    fun coverWindowBoundariesAreThreeHundredAndFourHundredEighty() {
        // Small on both sides and standing upright, on a platform that has cover screens.
        assertTrue(cover(300, 480).isCoverWindow)
        assertTrue(cover(340, 480).isCoverWindow)
        assertTrue(cover(479, 480).isCoverWindow)
        assertFalse(cover(299, 400).isCoverWindow)
        assertFalse(cover(400, 299).isCoverWindow)
        assertFalse(cover(481, 480).isCoverWindow)
        assertFalse(cover(400, 481).isCoverWindow)
        // A square is two halves of a landscape phone, not a cover.
        assertFalse(cover(400, 400).isCoverWindow)
        assertFalse(cover(300, 300).isCoverWindow)
    }

    @Test
    fun aCoverWindowIsNotAPhoneUprightOrOnItsSide() {
        assertFalse(cover(412, 915).isCoverWindow)
        assertFalse(cover(360, 800).isCoverWindow)
        assertFalse(cover(915, 412).isCoverWindow)
        assertFalse(cover(800, 360).isCoverWindow)
    }

    @Test
    fun aPhoneOrSmallReaderInFullScreenIsNotACover() {
        // Ordinary phones, also with a large display size: all taller than the widest cover.
        assertFalse(cover(320, 569).isCoverWindow)
        assertFalse(cover(360, 640).isCoverWindow)
        assertFalse(cover(411, 731).isCoverWindow)
        assertFalse(cover(360, 720).isCoverWindow)
        assertFalse(cover(432, 768).isCoverWindow)
        // Small 300-ppi e-ink readers in dp: 4" to 6" screens at their usual densities.
        assertFalse(cover(320, 533).isCoverWindow)
        assertFalse(cover(400, 533).isCoverWindow)
        assertFalse(cover(536, 724).isCoverWindow)
        assertFalse(cover(480, 800).isCoverWindow)
        // A small 4" reader is narrower than a cover, and a 6" one wider.
        assertFalse(cover(240, 400).isCoverWindow)
    }

    @Test
    fun halfAPhoneInSplitScreenIsNotACoverOnlyBecauseItSharesTheScreen() {
        // The halves a phone leaves when another app is beside it, in dp: stacked on 360x800,
        // 393x873, 412x915 and 430x932 phones. Every one is small and upright, like a cover.
        val halves = listOf(360 to 395, 393 to 431, 412 to 452, 430 to 461)
        for ((width, height) in halves) {
            val shared = WindowLayout(widthDp = width, heightDp = height, hasCoverScreen = true, sharesScreen = true)
            assertFalse(shared.isCoverWindow)
            // Size alone would have called it a cover: that is why the window must say it shares.
            val alone = WindowLayout(widthDp = width, heightDp = height, hasCoverScreen = true)
            assertTrue(alone.isCoverWindow)
        }
        // A cover-sized window that shares the screen is never a cover, however it is shaped.
        assertFalse(WindowLayout(widthDp = 400, heightDp = 480, hasCoverScreen = true, sharesScreen = true).isCoverWindow)
    }

    @Test
    fun aPlatformWithoutCoverScreensNeverShowsOne() {
        // iOS: a small iPad window in Stage Manager or Split View is a real reader window.
        assertFalse(WindowLayout(widthDp = 400, heightDp = 480).isCoverWindow)
        assertFalse(WindowLayout(widthDp = 360, heightDp = 395).isCoverWindow)
        assertFalse(WindowLayout(widthDp = 320, heightDp = 400).isCoverWindow)
        // The two facts default to false: an unmeasured preview draws the reader, not a cover.
        val fallback = WindowLayout()
        assertFalse(fallback.hasCoverScreen)
        assertFalse(fallback.sharesScreen)
        assertFalse(fallback.isCoverWindow)
    }

    @Test
    fun aCoverWindowIsNotALowWindowThatTakesTheSideBar() {
        val low = cover(850, 390)
        assertTrue(low.usesSideBar)
        assertFalse(low.isCoverWindow)
        val phoneOnItsSide = cover(667, 375)
        assertTrue(phoneOnItsSide.usesSideBar)
        assertFalse(phoneOnItsSide.isCoverWindow)
    }

    @Test
    fun noCoverWindowUsesTheSideBar() {
        // Every cover-sized window is taller than it is wide, so none of them is a low window.
        for (width in 300..480 step 10) {
            for (height in (width + 1)..480 step 10) {
                val window = cover(width, height)
                assertTrue(window.isCoverWindow)
                assertFalse(window.usesSideBar)
            }
        }
    }

    /** A window on a platform that has cover screens and does not share the display. */
    private fun cover(widthDp: Int, heightDp: Int): WindowLayout =
        WindowLayout(widthDp = widthDp, heightDp = heightDp, hasCoverScreen = true)

    @Test
    fun anUnmeasuredWindowIsNotSpecified() {
        val fallback = WindowLayout()
        assertFalse(fallback.isSpecified)
        assertNull(fallback.fold)
        assertEquals(WindowPosture.Flat, fallback.posture)
    }
}
