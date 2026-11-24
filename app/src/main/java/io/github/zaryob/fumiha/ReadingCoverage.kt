package io.github.zaryob.fumiha

import java.util.BitSet

internal const val EPUB_COVERAGE_SLOTS = 1_000

internal class ReadingCoverage(private val visited: BitSet = BitSet()) {
    private val unsaved = BitSet()
    private var visible: IntRange? = null
    private var visibleSince = 0L
    private var savedAt = 0L

    fun show(range: IntRange?, now: Long) {
        if (range == visible) return
        settle(now)
        visible = range
        visibleSince = now
    }

    fun settle(now: Long) {
        val range = visible ?: return
        if (now - visibleSince < 2_000) return
        for (slot in range) {
            if (visited[slot]) continue
            visited.set(slot)
            unsaved.set(slot)
        }
    }

    fun changes(now: Long, flush: Boolean): BitSet? {
        if (unsaved.isEmpty || (!flush && now - savedAt < 30_000)) return null
        savedAt = now
        return (unsaved.clone() as BitSet).also { unsaved.clear() }
    }

    fun ranges(slots: Int): List<IntRange> = buildList {
        var first = visited.nextSetBit(0)
        while (first in 0 until slots) {
            val end = minOf(visited.nextClearBit(first), slots)
            add(first until end)
            first = visited.nextSetBit(end)
        }
    }
}
