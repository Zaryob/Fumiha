package io.github.zaryob.fumiha.ink

import kotlin.math.roundToInt

/**
 * One point of a stroke. The pencil also keeps the pen's tilt, because the BOOX pencil widens as
 * the pen leans and the saved stroke has to be drawn as wide as it was written.
 *
 * [roll] is the barrel-roll angle of a Pencil Pro in degrees, for the calligraphy nibs only. It is
 * the last field of the encoded sample, so a reader that predates it still parses the point and
 * simply draws the nib at its fixed angle.
 */
data class InkSample(
    val x: Float,
    val y: Float,
    val pressure: Float? = null,
    val tiltX: Int? = null,
    val tiltY: Int? = null,
    val roll: Int? = null,
)

fun normalizeInkPressure(pressure: Float, maximum: Float): Float? =
    if (maximum.isFinite() && maximum > 0f && pressure.isFinite() && pressure > 0f) {
        (pressure / maximum).coerceIn(0f, 1f)
    } else null

fun usesPressureWidth(tool: String): Boolean =
    tool == "pen" || tool == "brush" || tool == "pencil" || tool == "charcoal" ||
        tool == "calligraphy" || tool == "calligraphyLeft"

/**
 * Tools whose hardware preview changes with pen pressure. The marker and the ballpoint are drawn at
 * a fixed width by the built-in renderer, but the BOOX engine shapes them with pressure, so their
 * pressure is kept too.
 */
fun recordsInkPressure(tool: String): Boolean = usesPressureWidth(tool) || tool == "marker" || tool == "ballpoint"

/**
 * The BOOX pencil and charcoal widen as the pen leans (the firmware builds both with tilt on, at a
 * tilt scale of 3), so their strokes keep the pen's tilt.
 */
fun recordsInkTilt(tool: String): Boolean = tool == "pencil" || tool == "charcoal"

/** Only the calligraphy nibs turn with the barrel of a Pencil Pro. */
fun recordsInkRoll(tool: String): Boolean = tool == "calligraphy" || tool == "calligraphyLeft"

fun inkWidthFactor(pressure: Float?): Float = pressure?.let { 0.45f + it * 0.9f } ?: 1f

fun parseInkSamples(encoded: String): List<InkSample> = encoded.splitToSequence(' ').mapNotNull { point ->
    val parts = point.split(',')
    val x = parts.getOrNull(0)?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null
    val y = parts.getOrNull(1)?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null
    val pressure = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..1_000 }?.div(1_000f)
    val tiltX = parts.getOrNull(3)?.toIntOrNull()
    val tiltY = parts.getOrNull(4)?.toIntOrNull()
    // A sixth field is the Pencil Pro's barrel roll. Older strokes stop at five fields.
    val roll = parts.getOrNull(5)?.toIntOrNull()?.takeIf { it in -180..180 }
    when {
        tiltX != null && tiltY != null -> InkSample(x, y, pressure, tiltX, tiltY, roll)
        roll != null -> InkSample(x, y, pressure, roll = roll)
        else -> InkSample(x, y, pressure)
    }
}.toList()

fun encodeInkSamples(points: List<InkSample>): String = points.joinToString(" ") { point ->
    val xy = "${point.x.roundToInt()},${point.y.roundToInt()}"
    val pressure = point.pressure?.let { (it.coerceIn(0f, 1f) * 1_000f).roundToInt() }
    val tilt = point.tiltX != null && point.tiltY != null
    when {
        // The roll goes last so every older parser reads the same five fields it always did.
        point.roll != null -> buildString {
            append(xy).append(',')
            if (pressure != null) append(pressure)
            append(',')
            if (tilt) append(point.tiltX)
            append(',')
            if (tilt) append(point.tiltY)
            append(',').append(point.roll)
        }
        tilt -> "$xy,${pressure ?: -1},${point.tiltX},${point.tiltY}"
        pressure != null -> "$xy,$pressure"
        else -> xy
    }
}
