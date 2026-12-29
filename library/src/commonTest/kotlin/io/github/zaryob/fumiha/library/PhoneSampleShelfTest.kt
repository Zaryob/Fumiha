package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.data.SAMPLE_BOOK_FILE
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhoneSampleShelfTest {
    private fun shelved(id: Int, file: String) = DemoBook(
        id = id, t = "T", a = "A", f = "EPUB", p = 0, series = "", sn = 0, tags = emptyList(), mb = 0.1, dir = "", last = 0, added = 0,
        pages = 2, fixed = false, filename = file,
    )

    private fun library(vararg books: DemoBook) = initialCatalogState().withCatalog(books.toList(), CatalogView())

    @Test fun thePageAfterTheTourGivesWayToTheFirstBookOfOnesOwn() {
        val none = library()
        val sample = shelved(1, SAMPLE_BOOK_FILE)
        assertNull(none.onlySample())
        assertEquals(sample, library(sample).onlySample())
        assertNull(library(sample, shelved(2, "own.epub")).onlySample())
        assertNull(library(shelved(2, "own.epub")).onlySample())
    }
}
