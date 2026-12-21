package io.github.zaryob.fumiha

import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.window.layout.FoldingFeature as WindowFoldingFeature
import androidx.window.testing.layout.FoldingFeature as FakeFoldingFeature
import androidx.window.testing.layout.TestWindowLayoutInfo
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.WindowPosture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Feeds the window manager's own folding feature — a fake one, so any device can run it — through
 * the mapping the activities use. The bounds are window pixels and the density is 2, so a pixel
 * edge halves into a dp edge.
 */
@RunWith(AndroidJUnit4::class)
class WindowFoldTest {
    private fun fold(
        windowBounds: Rect = Rect(0, 0, 1600, 2000),
        center: Int = 800,
        size: Int = 0,
        state: WindowFoldingFeature.State = WindowFoldingFeature.State.HALF_OPENED,
        orientation: WindowFoldingFeature.Orientation = WindowFoldingFeature.Orientation.VERTICAL,
    ): WindowFold = TestWindowLayoutInfo(
        listOf(FakeFoldingFeature(windowBounds, center, size, state, orientation)),
    ).toWindowFold(density = 2f)

    @Test
    fun aVerticalHalfOpenedFoldIsBook() {
        val window = fold()
        assertEquals(WindowPosture.Book, window.posture)
        val fold = window.fold ?: error("a half-opened fold has a fold line")
        assertEquals(FoldOrientation.Vertical, fold.orientation)
        assertEquals(400f, fold.position.value)
        assertEquals(400f, fold.start.value)
        assertEquals(400f, fold.end.value)
        assertEquals(0f, fold.thickness.value)
        assertTrue(fold.separatesWindow)
        assertFalse(fold.occludes)
    }

    @Test
    fun aHorizontalHalfOpenedFoldIsTabletop() {
        val window = fold(
            center = 600,
            orientation = WindowFoldingFeature.Orientation.HORIZONTAL,
        )
        assertEquals(WindowPosture.Tabletop, window.posture)
        val fold = window.fold ?: error("a half-opened fold has a fold line")
        assertEquals(FoldOrientation.Horizontal, fold.orientation)
        assertEquals(300f, fold.position.value)
    }

    @Test
    fun aFlatFoldLeavesTheDeviceFlat() {
        val window = fold(state = WindowFoldingFeature.State.FLAT)
        assertEquals(WindowPosture.Flat, window.posture)
        val fold = window.fold ?: error("a flat fold still has a fold line")
        // The hinge is still there to draw around; only the posture is flat.
        assertEquals(400f, fold.position.value)
        assertFalse(fold.separatesWindow)
    }

    @Test
    fun aHalfOpenedFoldSeparatesTheWindowAndAFlatOneDoesNot() {
        assertTrue(fold().fold?.separatesWindow == true)
        assertFalse(fold(state = WindowFoldingFeature.State.FLAT).fold?.separatesWindow == true)
    }

    @Test
    fun anOccludingHingeKeepsItsWholeStrip() {
        val window = fold(center = 400, size = 8)
        val fold = window.fold ?: error("an occluding hinge has a fold line")
        assertTrue(fold.occludes)
        assertEquals(198f, fold.start.value)
        assertEquals(202f, fold.end.value)
        assertEquals(4f, fold.thickness.value)
        assertEquals(200f, fold.position.value)
    }

    @Test
    fun aWindowWithoutAHingeIsFlatAndHasNoFold() {
        val window = TestWindowLayoutInfo(emptyList()).toWindowFold(density = 2f)
        assertNull(window.fold)
        assertTrue(window.folds.isEmpty())
        assertEquals(WindowPosture.Flat, window.posture)
    }

    @Test
    fun aPhoneThatFoldsInThreeReportsBothFoldsFromTheLeft() {
        // The window manager may list the right hinge first; the reader needs them left to right.
        val window = TestWindowLayoutInfo(
            listOf(
                FakeFoldingFeature(
                    Rect(0, 0, 2400, 2000), 1600, 0,
                    WindowFoldingFeature.State.FLAT, WindowFoldingFeature.Orientation.VERTICAL,
                ),
                FakeFoldingFeature(
                    Rect(0, 0, 2400, 2000), 800, 0,
                    WindowFoldingFeature.State.FLAT, WindowFoldingFeature.Orientation.VERTICAL,
                ),
            ),
        ).toWindowFold(density = 2f)
        assertEquals(listOf(400f, 800f), window.folds.map { it.position.value })
        // The first fold keeps the meaning every one-hinge layout was built on.
        assertEquals(400f, window.fold?.position?.value)
    }

    @Test
    fun oneHingeHasOneFoldInItsList() {
        val window = fold()
        assertEquals(1, window.folds.size)
        assertEquals(window.fold, window.folds.single())
    }
}
