package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChosenQuotesTest {
    private fun row(notebook: String, item: String, text: String) =
        mapOf("noteId" to notebook, "noteTitle" to "Çalışma Defteri", "scrapPage" to 0, "itemId" to item, "text" to text, "page" to 1)

    private val list = initialCatalogState().update(
        "r.bookScrapQuotes" to listOf(row("nb-1", "q-1", "Gökyüzünü okumayı"), row("nb-1", "q-2", "Onları"), row("nb-2", "q-1", "Fener")),
        "r.annotations" to listOf(ReaderResult(id = "a", text = "Onları", page = 1)),
    )

    @Test
    fun aChosenQuoteIsToldFromAMark() {
        assertEquals(ChosenQuote("nb-1", "q-1"), quoteOfNoteId(quoteNoteId("nb-1", "q-1")))
        assertNull(quoteOfNoteId("ann-1"))
        val chosen = list.reduce("notesSelectToggle").reduce("notesSelectAll:a,${quoteNoteId("nb-1", "q-1")},${quoteNoteId("nb-2", "q-1")}")
        assertEquals(setOf("a"), chosen.visibleSelectedNoteIds())
        assertEquals(listOf(ChosenQuote("nb-1", "q-1"), ChosenQuote("nb-2", "q-1")), chosen.visibleSelectedQuotes())
    }

    @Test
    fun aQuoteTheListDoesNotShowIsNotTaken() {
        val chosen = list.reduce("notesSelectToggle").reduce("notesSelectAll:${quoteNoteId("nb-1", "q-1")},${quoteNoteId("nb-1", "q-2")}")
        assertEquals(listOf(ChosenQuote("nb-1", "q-2")), chosen.update("r.notes.q" to "onları").visibleSelectedQuotes())
        assertEquals(emptyList(), chosen.update("r.notes.type" to "underline").visibleSelectedQuotes())
        assertEquals(emptyList(), chosen.update("r.bookScrapQuotes" to emptyList<Any>()).visibleSelectedQuotes())
    }

    @Test
    fun aQuoteTakenOutLeavesTheOthers() {
        val left = list.withoutQuotes(listOf(ChosenQuote("nb-1", "q-1"))).list("r.bookScrapQuotes")
        assertEquals(listOf("Onları", "Fener"), left.map { (it as Map<*, *>)["text"] })
    }
}
