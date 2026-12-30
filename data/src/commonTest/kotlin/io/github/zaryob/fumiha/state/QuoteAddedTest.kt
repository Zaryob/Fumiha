package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A quote that went into a notebook by itself: the line that says so, and the question where it belongs. */
class QuoteAddedTest {
    private val reading = initialCatalogState().update("screen" to "reader", "r.book" to 3)
    private val added = reading.update("r.scrapToast" to quoteAddedFields("nb-1", "Gezi", 2, "q-1", madePage = false))

    @Test fun theQuestionIsAskedAndPutAwayAndTheLineStays() {
        val asked = added.reduce(CHOOSE_QUOTE_NOTEBOOK)
        assertTrue(asked.choosesQuoteNotebook())
        val shut = asked.reduce("$CHOOSE_QUOTE_NOTEBOOK:false")
        assertFalse(shut.choosesQuoteNotebook())
        assertTrue(shut.quoteJustAdded())
        assertEquals("nb-1", shut.s("r.scrapToast.noteId"))
    }

    @Test fun nothingIsAskedOfAQuotePlacedByHandOrOfNone() {
        assertFalse(reading.reduce(CHOOSE_QUOTE_NOTEBOOK).choosesQuoteNotebook())
        val byHand = reading.update("r.scrapToast" to mapOf("noteId" to "nb-1", "itemId" to "q-1"))
        assertFalse(byHand.quoteJustAdded())
        assertFalse(byHand.reduce(CHOOSE_QUOTE_NOTEBOOK).choosesQuoteNotebook())
    }

    @Test fun theNotebookLastChosenIsRememberedWhileItIsThere() {
        assertEquals("nb-2", notebookForQuotes("nb-2", listOf("nb-1", "nb-2")))
        assertNull(notebookForQuotes("nb-9", listOf("nb-1", "nb-2")))
        assertNull(notebookForQuotes(null, listOf("nb-1")))
    }

    @Test
    fun theQuoteGoesWithTheNoteOnlyWhereItWasAskedFor() {
        val words = initialCatalogState().update("r.tool.mode" to "selection", "r.tool.text" to "Gökyüzünü okumayı", QUOTE_TOO to true)
        val page = words.reduce("noteTool")
        assertFalse(page.b(QUOTE_TOO))
        val note = page.reduce("noteText:Defterin ilk dersi.").unkeptNote()!!
        assertFalse(page.quoteGoesWith(note, "back"))
        val asked = page.reduce("set:$QUOTE_TOO:true")
        assertTrue(asked.quoteGoesWith(note, "back"))
        // Another book opened over it is no Done: the note is kept, and nothing more is done unseen.
        assertFalse(asked.quoteGoesWith(note, "open:3"))
        assertFalse(asked.quoteGoesWith(note.copy(blank = true), "back"))
    }

    @Test
    fun theLineSaysWhetherANoteWasKeptWithTheQuote() {
        assertFalse(added.b("r.scrapToast.withNote"))
        assertTrue(reading.update("r.scrapToast" to quoteAddedFields("nb-1", "Gezi", 2, "q-1", false, withNote = true)).b("r.scrapToast.withNote"))
    }
}
