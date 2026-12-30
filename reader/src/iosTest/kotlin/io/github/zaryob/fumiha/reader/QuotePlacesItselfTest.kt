package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapbookController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Stands here because opening a notebook reads the device's clock, which a test on the Android side of the build does not have. */
class QuotePlacesItselfTest {
    @Test
    fun aQuoteSentToAPhonesNotebookPlacesItselfAndLiesPicked() {
        val quote = ScrapItem("q-1", "quote", 0f, 0f, 400f, "Words of the book")
        val book = ScrapbookController(
            scope = CoroutineScope(Dispatchers.Unconfined), loadPages = { emptyList() }, loadLegacy = { emptyList() }, savePages = { _, _ -> },
            loadPosition = { 0 }, savePosition = { _, _ -> }, onStorageError = {},
        )
        book.open("nb-1")
        assertTrue(book.loaded)
        book.takePen()
        book.pending = quote
        book.placeWaitingQuote(penAway = true)
        assertEquals(null, book.pending)
        assertEquals(setOf("q-1"), book.selection)
        assertFalse(book.penBarOpen)
        assertEquals("select", book.mode)
        // Another one takes a place of its own.
        book.pending = quote.copy(id = "q-2")
        book.placeWaitingQuote(penAway = true)
        assertEquals(setOf("q-2"), book.selection)
        assertEquals(2, book.page.items.map { it.x to it.y }.toSet().size)
    }
}
