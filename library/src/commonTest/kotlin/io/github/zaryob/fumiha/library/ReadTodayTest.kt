package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.state.CatalogReadingStats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadTodayTest {
    private fun read(millis: Long) = CatalogReadingStats(millis, List(7) { 0L }, millis, emptyMap())

    @Test fun wholeMinutesAreSaid() {
        assertEquals(42, minutesReadToday(read(42 * 60_000L + 59_000L)))
    }

    @Test fun nothingIsSaidOfADayWithoutAMinute() {
        assertNull(minutesReadToday(null))
        assertNull(minutesReadToday(read(59_000L)))
    }
}
