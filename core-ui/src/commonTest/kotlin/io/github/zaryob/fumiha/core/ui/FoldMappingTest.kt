package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FoldMappingTest {
    @Test
    fun aVerticalHalfOpenedFoldIsBook() {
        assertEquals(WindowPosture.Book, foldPosture(halfOpened = true, FoldOrientation.Vertical))
    }

    @Test
    fun aHorizontalHalfOpenedFoldIsTabletop() {
        assertEquals(WindowPosture.Tabletop, foldPosture(halfOpened = true, FoldOrientation.Horizontal))
    }

    @Test
    fun aFlatFoldIsFlatWhicheverWayItRuns() {
        assertEquals(WindowPosture.Flat, foldPosture(halfOpened = false, FoldOrientation.Vertical))
        assertEquals(WindowPosture.Flat, foldPosture(halfOpened = false, FoldOrientation.Horizontal))
    }

    @Test
    fun aVerticalFoldIsPlacedOnTheWindowsXAxis() {
        val fold = foldLineOf(
            orientation = FoldOrientation.Vertical,
            bounds = FoldBounds(startDp = 400f, endDp = 408f),
            separatesWindow = true,
            occludes = false,
        )
        assertEquals(404.dp, fold.position)
        assertEquals(400.dp, fold.start)
        assertEquals(408.dp, fold.end)
        assertEquals(8.dp, fold.thickness)
        assertEquals(FoldOrientation.Vertical, fold.orientation)
        assertTrue(fold.separatesWindow)
        assertFalse(fold.occludes)
    }

    @Test
    fun aHorizontalFoldIsPlacedOnTheWindowsYAxis() {
        val fold = foldLineOf(
            orientation = FoldOrientation.Horizontal,
            bounds = FoldBounds(startDp = 300f, endDp = 300f),
            separatesWindow = true,
            occludes = false,
        )
        assertEquals(300.dp, fold.position)
        assertEquals(0.dp, fold.thickness)
        assertEquals(FoldOrientation.Horizontal, fold.orientation)
    }

    @Test
    fun anOccludingHingeKeepsItsWholeStrip() {
        val fold = foldLineOf(
            orientation = FoldOrientation.Vertical,
            bounds = FoldBounds(startDp = 398f, endDp = 410f),
            separatesWindow = false,
            occludes = true,
        )
        assertTrue(fold.occludes)
        assertFalse(fold.separatesWindow)
        assertEquals(398.dp, fold.start)
        assertEquals(410.dp, fold.end)
        assertEquals(12.dp, fold.thickness)
        // The middle of the strip is where a layout looks first, and it is under the hinge.
        assertTrue(fold.start < fold.position && fold.position < fold.end)
    }

    @Test
    fun aFoldWithoutBoundsIsJustALine() {
        val fold = FoldLine(300.dp, FoldOrientation.Vertical, separatesWindow = false)
        assertEquals(300.dp, fold.start)
        assertEquals(300.dp, fold.end)
        assertEquals(0.dp, fold.thickness)
        assertFalse(fold.occludes)
    }
}
