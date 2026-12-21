package io.github.zaryob.fumiha.ink

import android.view.MotionEvent

/**
 * How far a stylus leans, as degrees along each side of the page, for the pencil and the charcoal,
 * which lay a wider band when the pen is held at a slant. [history] is a past position, or -1.
 *
 * Both writers read a stroke through this: the ink view, and Compose's pointer filter when the pen
 * is the notebook's beside the book. A finger, an eraser and a tool that does not follow the lean
 * keep none.
 */
fun inkTilt(tool: String, event: MotionEvent, index: Int, history: Int = -1): Pair<Int, Int>? {
    if (!recordsInkTilt(tool) || event.getToolType(index) != MotionEvent.TOOL_TYPE_STYLUS) return null
    val lean = if (history < 0) {
        event.getAxisValue(MotionEvent.AXIS_TILT, index)
    } else {
        event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, index, history)
    }
    val facing = if (history < 0) {
        event.getAxisValue(MotionEvent.AXIS_ORIENTATION, index)
    } else {
        event.getHistoricalAxisValue(MotionEvent.AXIS_ORIENTATION, index, history)
    }
    if (!lean.isFinite() || !facing.isFinite() || lean <= 0f) return null
    val degrees = Math.toDegrees(lean.toDouble())
    return (degrees * kotlin.math.sin(facing.toDouble())).toInt() to
        (-degrees * kotlin.math.cos(facing.toDouble())).toInt()
}

/** Whether a stroke of [tool] keeps the stylus's force at all: only its own pens, and never erasing. */
fun inkKeepsPressure(tool: String, stylus: Boolean, erasing: Boolean): Boolean =
    usesPressureWidth(tool) && stylus && !erasing

/**
 * The pressure a stroke keeps. [previous] keeps the last real pressure when an event reports none,
 * as the first stylus touch sometimes does. A finger and the eraser carry none.
 */
fun inkPressure(
    tool: String,
    rawPressure: Float,
    stylus: Boolean,
    erasing: Boolean,
    previous: Float?,
): Float? = if (inkKeepsPressure(tool, stylus, erasing)) {
    normalizeInkPressure(rawPressure, 1f) ?: previous
} else null
