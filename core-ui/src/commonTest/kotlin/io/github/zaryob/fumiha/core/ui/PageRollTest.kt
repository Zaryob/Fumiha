package io.github.zaryob.fumiha.core.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PageRollTest {
    @Test
    fun aPageLiesFlatBeforeItIsTurnedAndIsGoneAfter() {
        val before = PageRoll(1000f, 0f)
        for (at in 0..1000 step 100) assertEquals(at.toFloat(), before.seen(at.toFloat()))
        val after = PageRoll(1000f, 1f)
        for (at in 0..1000 step 50) assertTrue(after.seen(at.toFloat()) <= 1f, "$at is still seen at ${after.seen(at.toFloat())}")
    }

    @Test
    fun theSheetIsNeitherTornNorStretched() {
        for (turned in 1..19) {
            val roll = PageRoll(1000f, turned / 20f)
            for (at in 0 until 1000) {
                val moved = abs(roll.seen(at + 1f) - roll.seen(at.toFloat()))
                assertTrue(moved <= 1.001f, "at $at, turned $turned: $moved")
            }
        }
    }

    @Test
    fun itTurnsItsBackPastTheTopOfTheRoll() {
        val roll = PageRoll(1000f, .5f)
        assertEquals(0f, roll.angle(roll.fold - 10f))
        assertTrue(roll.angle(roll.fold + roll.radius) in .99f..1.01f)
        assertEquals(PI.toFloat(), roll.angle(1000f))
        assertTrue(roll.seen(1000f) < roll.fold)
    }
}
