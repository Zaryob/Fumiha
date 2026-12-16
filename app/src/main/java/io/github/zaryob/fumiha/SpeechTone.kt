package io.github.zaryob.fumiha

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * [sound] with its sharpest hissing taken back: an s that stands out from the rest of the voice is
 * lowered by at most five decibels while it lasts, and what lies above the voice altogether is let go.
 * Everything else is left as it is.
 */
internal fun softened(sound: ShortArray, rate: Int): ShortArray {
    val under = LowPass(HISS_HZ, rate)
    val top = LowPass(TOP_HZ, rate)
    val quick = 1 - exp(-1.0 / (rate * .002))
    val slow = 1 - exp(-1.0 / (rate * .040))
    var hiss = 0.0
    var whole = 0.0
    return ShortArray(sound.size) { at ->
        val x = sound[at].toDouble()
        val low = under.next(x)
        val high = x - low
        val level = abs(high)
        hiss += (level - hiss) * if (level > hiss) quick else slow
        whole += (abs(x) - whole) * slow
        // Beyond this share of the whole the hissing is what is heard.
        val over = hiss / (whole * SHARE + QUIET)
        val less = if (over > 1) over.pow(-.5).coerceAtLeast(MOST) else 1.0
        top.next(low + high * less).coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble()).toInt().toShort()
    }
}

/** A low pass of the second order, without a rise before its edge. */
private class LowPass(edge: Double, rate: Int) {
    private val angle = 2 * PI * edge / rate
    private val alpha = sin(angle) / (2 * .7071)
    private val a0 = 1 + alpha
    private val b1 = (1 - cos(angle)) / a0
    private val b0 = b1 / 2
    private val a1 = -2 * cos(angle) / a0
    private val a2 = (1 - alpha) / a0
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun next(x: Double): Double {
        val y = b0 * x + b1 * x1 + b0 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }
}

private const val HISS_HZ = 5_500.0
private const val TOP_HZ = 14_000.0
private const val SHARE = .55
private const val QUIET = 60.0

/** Five decibels. */
private const val MOST = .56
