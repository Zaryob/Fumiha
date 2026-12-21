package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderShortcutTest {
    @Test fun arrowsAndSpaceTurnThePages() {
        assertEquals(ReaderShortcut.PagePrevious, readerShortcut(ShortcutKey.Left))
        assertEquals(ReaderShortcut.PageNext, readerShortcut(ShortcutKey.Right))
        assertEquals(ReaderShortcut.PageNext, readerShortcut(ShortcutKey.Space))
        assertEquals(ReaderShortcut.PagePrevious, readerShortcut(ShortcutKey.Space, shift = true))
    }

    @Test fun theCommandKeyCarriesTheRestOfTheTable() {
        assertEquals(ReaderShortcut.FindInBook, readerShortcut(ShortcutKey.F, command = true))
        assertEquals(ReaderShortcut.NewNote, readerShortcut(ShortcutKey.N, command = true))
        assertEquals(ReaderShortcut.SplitNotebook, readerShortcut(ShortcutKey.D, command = true))
        assertEquals(ReaderShortcut.QuotePrevious, readerShortcut(ShortcutKey.BracketLeft, command = true))
        assertEquals(ReaderShortcut.QuoteNext, readerShortcut(ShortcutKey.BracketRight, command = true))
        // A command key on a page key, or a bare letter, is the text field's, not the reader's.
        assertNull(readerShortcut(ShortcutKey.Left, command = true))
        assertNull(readerShortcut(ShortcutKey.F))
        assertNull(readerShortcut(ShortcutKey.Space, command = true))
        assertNull(readerShortcut(ShortcutKey.Space, command = true, shift = true))
    }

    @Test fun altNeverCarriesAShortcut() {
        // AltGr types with the same bits, and `[` and `]` need it on a Turkish keyboard.
        assertNull(readerShortcut(ShortcutKey.F, command = true, alt = true))
        assertNull(readerShortcut(ShortcutKey.Space, alt = true))
        assertNull(readerShortcut(ShortcutKey.Left, alt = true))
    }

    @Test fun everyShortcutHasOneBindingAndNoTwoRowsClash() {
        val shortcuts = readerShortcutBindings.map { it.shortcut }.toSet()
        assertEquals(ReaderShortcut.entries.toSet(), shortcuts)
        val rows = readerShortcutBindings.map { Triple(it.key, it.command, it.shift) }
        assertEquals(rows.size, rows.toSet().size)
    }

    @Test fun pageTurnsAndTheRestOfTheTableReachTheReadersOwnActions() {
        assertEquals("turn:1", readerShortcutAction(ReaderShortcut.PageNext, 4, emptyList()))
        assertEquals("turn:-1", readerShortcutAction(ReaderShortcut.PagePrevious, 4, emptyList()))
        assertEquals("find", readerShortcutAction(ReaderShortcut.FindInBook, 4, emptyList()))
        assertEquals("noteNewPage", readerShortcutAction(ReaderShortcut.NewNote, 4, emptyList()))
        assertEquals("split:text", readerShortcutAction(ReaderShortcut.SplitNotebook, 4, emptyList()))
    }

    @Test fun quotesAreWalkedInReadingOrderAndStopAtTheEdges() {
        val rows = listOf(
            mapOf("page" to 30, "noteId" to "nb-2", "itemId" to "q-b"),
            mapOf("page" to 10, "noteId" to "nb-1", "itemId" to "q-a"),
            mapOf("page" to 20, "noteId" to "nb-1", "itemId" to "q-c"),
            // A quote with no place, or with no notebook to open, is not one to walk to.
            mapOf("page" to 0, "noteId" to "nb-1", "itemId" to "q-empty"),
            mapOf("page" to 15, "noteId" to "", "itemId" to "q-nobody"),
        )
        val quotes = quotesIntoBook(bookId = 7, rows)
        assertEquals(listOf(10, 20, 30), quotes.map { it.page })
        assertEquals(BookQuote(20, "nb-1", 7, "q-c"), quoteFrom(quotes, 10, forward = true))
        assertEquals(BookQuote(10, "nb-1", 7, "q-a"), quoteFrom(quotes, 20, forward = false))
        assertNull(quoteFrom(quotes, 30, forward = true))
        assertNull(quoteFrom(quotes, 10, forward = false))
    }

    @Test fun pageKeyTurnsAsideWhenATextFieldTakesTheKeys() {
        val reader = initialCatalogState().update("screen" to "reader", "r.split" to null, "r.menu" to false)
        assertTrue(reader.readerPageKeysFree())
        // The find box, the page box and a note's editor each wait for the page's own keys.
        assertFalse(reader.update("r.menu" to true).readerPageKeysFree())
        assertFalse(reader.update("r.goto" to true).readerPageKeysFree())
        assertFalse(reader.update("r.live.open" to true).readerPageKeysFree())
        assertFalse(reader.update("r.pen.textDraft" to mapOf("open" to true)).readerPageKeysFree())
        assertFalse(reader.update("r.split" to "text").readerPageKeysFree())
        assertFalse(reader.update("screen" to "notes").readerPageKeysFree())
        // The pen's width slider keeps the page keys while it is open.
        assertFalse(
            reader.update("r.pen.on" to true, "r.pen.tool" to "pen", "r.pen.sub" to "style").readerPageKeysFree(),
        )
        // A selection or an annotation leaves the page's keys to the page.
        assertTrue(reader.update("r.tool.mode" to "selection").readerPageKeysFree())
        assertTrue(reader.update("r.tool.mode" to "annotation").readerPageKeysFree())
    }

    @Test fun aQuoteJumpIsTheNotesListsOwnWayBackIntoTheBook() {
        val quotes = quotesIntoBook(
            bookId = 7,
            listOf(
                mapOf("page" to 10, "noteId" to "nb-1", "itemId" to "q-a"),
                mapOf("page" to 20, "noteId" to "nb-1", "itemId" to "q-b"),
            ),
        )
        assertEquals("noteCiteJump:nb-1:7:20:q-b", readerShortcutAction(ReaderShortcut.QuoteNext, 10, quotes))
        assertEquals("noteCiteJump:nb-1:7:10:q-a", readerShortcutAction(ReaderShortcut.QuotePrevious, 20, quotes))
        // None past the last quote: no action, so the key leaves the page where it is.
        assertNull(readerShortcutAction(ReaderShortcut.QuoteNext, 20, quotes))
        assertNull(readerShortcutAction(ReaderShortcut.QuotePrevious, 10, quotes))
    }
}
