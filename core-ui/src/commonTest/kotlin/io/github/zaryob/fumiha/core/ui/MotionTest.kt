package io.github.zaryob.fumiha.core.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class MotionTest {
    @Test
    fun nothingMovesWhereMotionIsNotAllowed() {
        assertIs<SnapSpec<Float>>(motionSpec<Float>(allowed = false, duration = Motion.LONG))
    }

    @Test
    fun theSharedDurationsAndCurvesAreUsed() {
        val spec = assertIs<TweenSpec<Float>>(motionSpec<Float>(allowed = true, duration = Motion.MEDIUM, easing = Motion.Enter))
        assertEquals(Motion.MEDIUM, spec.durationMillis)
        assertEquals(Motion.Enter, spec.easing)
    }

    @Test
    fun touchSizeEnforcesMinimumTargetsOnTabletAndEInk() {
        assertEquals(48.dp, touchSizeFor(0.dp, phone = true, eInk = false))
        assertEquals(48.dp, touchSizeFor(0.dp, phone = false, eInk = true))
        assertEquals(44.dp, touchSizeFor(0.dp, phone = false, eInk = false))
        assertEquals(44.dp, touchSizeFor(36.dp, phone = false, eInk = false))
        assertEquals(56.dp, touchSizeFor(56.dp, phone = false, eInk = false))
    }
}
