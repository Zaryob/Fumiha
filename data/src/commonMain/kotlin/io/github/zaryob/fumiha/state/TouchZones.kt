package io.github.zaryob.fumiha.state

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

/** Where a layout of the reader's own starts, and what its picture shows until there is one: the classic one with a bookmark in the last corner. */
fun touchZoneExample(leftHand: Boolean): List<String> =
    touchZonePreset("custom", leftHand, touchZonePreset("classic", false).toMutableList().also { it[8] = "bm" })

/**
 * The layout of the reader's own: the zones in use while it is chosen, and what was kept of it while a
 * ready-made one is. Until there is one, the layout it starts at.
 */
fun UiState.ownTouchZones(): List<String> =
    if (s("zp") == "custom") strings("zones") else strings("ownZones").ifEmpty { touchZoneExample(leftHand) }

/** The zones in use with the one at [index] doing [action]. */
fun UiState.touchZonesWith(index: Int, action: String): List<String> =
    strings("zones").mapIndexed { i, now -> if (i == index) action else now }

/**
 * True where giving the zone at [index] the [action] would put another layout in the place of the
 * reader's own one that is kept: under a ready-made layout a change makes a layout of one's own of it.
 */
fun UiState.replacesOwnTouchZones(index: Int, action: String): Boolean {
    val kept = strings("ownZones")
    if (s("zp") == "custom" || kept.isEmpty()) return false
    val changed = touchZonesWith(index, action)
    return changed != strings("zones") && changed != kept
}

fun touchZoneIndex(xFraction: Float, yFraction: Float): Int {
    val column = (xFraction.coerceIn(0f, 1f) * 3).toInt().coerceAtMost(2)
    val row = (yFraction.coerceIn(0f, 1f) * 3).toInt().coerceAtMost(2)
    return row * 3 + column
}

/** How much of the page's width at either side is for turning it, also where a mark reaches there. */
private const val MARK_EDGE = 0.18f

/** A mark at least this wide, as a share of the page, leaves no side of its lines to turn the page by. */
private const val MARK_WIDE = 0.6f

/**
 * What a tap on a mark is for, all as shares of the page's width: the tap [x], and the mark from
 * [left] to [right]. A page marked from end to end left nowhere to turn it by, so at its sides a tap
 * on a wide mark is the page's; a marked word opens wherever it stands. While this mark's own tools
 * are open ([toolsOpen]) the next tap on it is the page's as well, so the menu is never out of reach.
 */
fun markTapIsPages(x: Float, left: Float, right: Float, toolsOpen: Boolean): Boolean =
    toolsOpen || (right - left >= MARK_WIDE && (x < MARK_EDGE || x > 1f - MARK_EDGE))
