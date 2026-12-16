package io.github.zaryob.fumiha.prototype.data

fun mirrorTouchZones(zones: List<String>): List<String> =
    zones.chunked(3).flatMap { it.reversed() }

fun touchZonePreset(preset: String, leftHand: Boolean, custom: List<String> = emptyList()): List<String> {
    val rightHand = when (preset) {
        "classic" -> "prev menu next prev menu next prev menu next"
        "one" -> "prev menu next prev menu next prev next next"
        "all" -> "prev next next prev menu next prev next next"
        else -> return if (leftHand) mirrorTouchZones(custom) else custom
    }.split(' ')
    return if (leftHand) mirrorTouchZones(rightHand) else rightHand
}

fun touchZoneIndex(xFraction: Float, yFraction: Float): Int {
    val column = (xFraction.coerceIn(0f, 1f) * 3).toInt().coerceAtMost(2)
    val row = (yFraction.coerceIn(0f, 1f) * 3).toInt().coerceAtMost(2)
    return row * 3 + column
}
