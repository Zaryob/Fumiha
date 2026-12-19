package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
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
}
