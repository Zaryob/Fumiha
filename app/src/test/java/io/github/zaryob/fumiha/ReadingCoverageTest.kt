package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingCoverageTest {
    @Test fun persistsVisiblePositionsWithoutFillingGapsFromJumps() {
        val coverage = ReadingCoverage()
        coverage.show(0..1, 1_000)
        coverage.show(49..49, 4_000)
        coverage.show(76..76, 4_300)
        coverage.show(null, 7_000)

        assertEquals(listOf(0..1, 76..76), coverage.ranges(100))
        assertNull(coverage.changes(7_000, flush = false))
        val saved = checkNotNull(coverage.changes(7_000, flush = true))
        assertNull(coverage.changes(8_000, flush = true))
        assertEquals(listOf(0..1, 76..76), ReadingCoverage(saved).ranges(100))
    }
}
