package io.github.zaryob.fumiha.engine

import kotlin.math.roundToInt

data class InkSample(val x: Float, val y: Float, val pressure: Float? = null)

fun normalizeInkPressure(pressure: Float, maximum: Float): Float? =
    if (maximum.isFinite() && maximum > 0f && pressure.isFinite() && pressure > 0f) {
        (pressure / maximum).coerceIn(0f, 1f)
    } else null

fun usesPressureWidth(tool: String): Boolean =
    tool == "pen" || tool == "brush" || tool == "pencil" || tool == "charcoal"

/**
 * Tools whose hardware preview changes with pen pressure. The marker and the ballpoint are drawn at
 * a fixed width by the built-in renderer, but the BOOX engine shapes them with pressure, so their
 * pressure is kept too.
 */
fun recordsInkPressure(tool: String): Boolean = usesPressureWidth(tool) || tool == "marker" || tool == "ballpoint"

fun inkWidthFactor(pressure: Float?): Float = pressure?.let { 0.45f + it * 0.9f } ?: 1f

fun parseInkSamples(encoded: String): List<InkSample> = encoded.splitToSequence(' ').mapNotNull { point ->
    val parts = point.split(',')
    val x = parts.getOrNull(0)?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null
    val y = parts.getOrNull(1)?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null
    val pressure = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..1_000 }?.div(1_000f)
    InkSample(x, y, pressure)
}.toList()

fun encodeInkSamples(points: List<InkSample>): String = points.joinToString(" ") { point ->
    val xy = "${point.x.roundToInt()},${point.y.roundToInt()}"
    point.pressure?.let { "$xy,${(it.coerceIn(0f, 1f) * 1_000f).roundToInt()}" } ?: xy
}
