package io.github.zaryob.fumiha.data

import kotlin.test.Test
import kotlin.test.assertEquals

class BookReadTest {
    private val day = 86_400_000L
    private val dune = BookFile("dune.epub", "EPUB", 10)
    private val emma = BookFile("emma.epub", "EPUB", 20)

    @Test
    fun aBookIsReadOnSoManyDaysAndForSoLongOnEveryDevice() {
        val log = ReadingLog.of(listOf(
            ReadTime("phone", dune, listOf(ReadSpan(1_000, 61_000), ReadSpan(200_000, 260_000), ReadSpan(day * 3, day * 3 + 30_000))),
            // The same minute read on the tablet too counts once.
            ReadTime("tablet", dune, listOf(ReadSpan(1_000, 61_000), ReadSpan(day * 5, day * 5 + 30_000))),
            ReadTime("phone", emma, listOf(ReadSpan(day * 9, day * 9 + 5_000))),
        ))
        assertEquals(BookRead(3, 180_000), log.bookRead(dune) { it / day })
        assertEquals(BookRead(0, 0), log.bookRead(BookFile("other.pdf", "PDF", 1)) { it / day })
    }
}
