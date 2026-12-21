package io.github.zaryob.fumiha.state

/**
 * The top and bottom margin a flowing page starts with, in dp. 0 adds nothing: the page keeps the
 * padding it had before a reader could set these margins, so an update moves no text and no stored
 * ink until a margin is chosen.
 */
const val PAGE_MARGIN_TOP_DEFAULT = 0.0
const val PAGE_MARGIN_BOTTOM_DEFAULT = 0.0

/**
 * The fixed top and bottom edge a flowing page had before these margins could be set, in dp. The
 * iOS reader starts from it, and its layout key keeps the old signature while it is in force.
 */
const val PAGE_MARGIN_LEGACY_EDGE = 28.0

/** The largest top or bottom margin a flowing page may be given. */
const val PAGE_MARGIN_VERTICAL_MAX = 64.0

/** The side margin a flowing page starts with on a phone, in dp, so its lines stay comfortable. */
const val PHONE_MARGIN_DEFAULT = 24.0

/**
 * How much of [available] is left over above a whole number of [lineHeight] lines. Trimming it
 * from a page makes the page a whole number of lines tall, so its last line is never cut at the
 * foot and carried half-read to the next page.
 */
fun lineSnapPadding(available: Double, lineHeight: Double): Double {
    if (!available.isFinite() || available <= 0.0 || lineHeight <= 0.0) return 0.0
    val lines = kotlin.math.floor(available / lineHeight)
    if (lines < 1.0) return 0.0
    return available - lines * lineHeight
}
