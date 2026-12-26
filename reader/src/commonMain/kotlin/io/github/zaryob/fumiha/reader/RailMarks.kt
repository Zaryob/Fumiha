package io.github.zaryob.fumiha.reader

import kotlin.math.abs

/** What stands at a place on the book's line: the heavier kinds are named later, and win where marks meet. */
internal enum class RailMarkKind { Highlight, Note, Bookmark }

/** One of the reader's own marks on the book's line: where it stands on the line, and what a touch on it does. */
internal data class RailMark(val at: Double, val kind: RailMarkKind, val action: String)

/**
 * Where the place shown as [shown] stands on the line: its number in a book of fixed pages, and in
 * a flowing book the part of a hundred its position is of [shownPages], as the line itself counts.
 */
internal fun railMarkValue(shown: Int, shownPages: Int, epub: Boolean): Double =
    if (epub) (shown - 1).coerceAtLeast(0) * 100.0 / shownPages.coerceAtLeast(1) else shown.toDouble()

/**
 * The marks as the line can show them: in the order of the book, and those that would stand on
 * one another, nearer than [share] of the line's [span], as one. The one kept is the first of
 * them, so a touch goes to where the group begins; it is drawn as the heaviest kind among them.
 */
internal fun mergeRailMarks(marks: List<RailMark>, span: Double, share: Double = 0.02): List<RailMark> {
    val reach = span.coerceAtLeast(1.0) * share
    val merged = mutableListOf<RailMark>()
    for (mark in marks.sortedBy { it.at }) {
        val last = merged.lastOrNull()
        if (last != null && mark.at - last.at < reach) {
            if (mark.kind > last.kind) merged[merged.lastIndex] = last.copy(kind = mark.kind)
        } else merged += mark
    }
    return merged
}

/** The mark a touch at [value] means: the nearest one no farther than [reach] along the line, or none. */
internal fun nearestRailMark(marks: List<RailMark>, value: Double, reach: Double): RailMark? =
    marks.minByOrNull { abs(it.at - value) }?.takeIf { abs(it.at - value) <= reach }
