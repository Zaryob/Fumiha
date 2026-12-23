package io.github.zaryob.fumiha.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompactInkTest {
    @Test
    fun aStraightLineKeepsItsEnds() {
        val xs = FloatArray(200) { it.toFloat() }
        assertContentEquals(intArrayOf(0, 199), CommonSoftwareInk.keptPoints(xs, FloatArray(200) { it / 2f }, null))
    }

    @Test
    fun aLineThatThinsKeepsWhereItThins() {
        val xs = FloatArray(101) { it.toFloat() }
        val sizes = FloatArray(101) { if (it < 20) 1f + it / 5f else 5f }
        val kept = CommonSoftwareInk.keptPoints(xs, FloatArray(101), sizes)
        assertTrue(kept.any { it in 19..21 }, "the width would have been lost: ${kept.toList()}")
    }

    @Test
    fun aCurveLosesPointsButNotItsShape() {
        val count = 400
        val xs = FloatArray(count) { 200f + 100f * cos(it * PI / 200).toFloat() }
        val ys = FloatArray(count) { 200f + 100f * sin(it * PI / 200).toFloat() }
        val kept = CommonSoftwareInk.keptPoints(xs, ys, null)
        assertTrue(kept.size < count / 2, "${kept.size} of $count points kept")
        for (k in 1 until kept.size) {
            val mx = (xs[kept[k - 1]] + xs[kept[k]]) / 2f
            val my = (ys[kept[k - 1]] + ys[kept[k]]) / 2f
            assertTrue(abs(hypot(mx - 200f, my - 200f) - 100f) < 0.25f)
        }
    }

    @Test
    fun aPenRestingInOneSpotIsOnePointAsWideAsItGrew() {
        val sizes = floatArrayOf(1f, 3f, 2f)
        val kept = CommonSoftwareInk.keptPoints(floatArrayOf(5f, 5f, 5f), floatArrayOf(5f, 5f, 5f), sizes)
        assertEquals(1, kept.size)
        assertEquals(3f, sizes[kept.single()])
    }
}
