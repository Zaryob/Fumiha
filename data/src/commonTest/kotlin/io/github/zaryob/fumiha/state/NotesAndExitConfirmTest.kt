package io.github.zaryob.fumiha.state

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class NotesAndExitConfirmTest {

    @Test
    fun exitConfirmBypassesDirectLibraryLinkAndClosesWhenSwitchingBooks() {
        val books = listOf(
            DemoBook(1, "Kitap 1", "Yazar", "EPUB", 10, "", 0, emptyList(), 1.0, "", 0, 0, 100, false),
            DemoBook(2, "Kitap 2", "Yazar", "PDF", 20, "", 0, emptyList(), 2.0, "", 0, 0, 50, true),
        )
        var state = initialCatalogState().copy(books = books).update("screen" to "reader", "r.book" to 1, "opt.exitConfirm" to true)

        // Back asks for confirmation.
        state = state.reduce("back")
        assertEquals("reader", state.s("screen"))
        assertTrue(state.b("r.exitConfirm"))

        // Opening another book while confirm dialog is visible dismisses the dialog.
        val switched = state.reduce("open:2")
        assertEquals(2, switched.i("r.book"))
        assertFalse(switched.b("r.exitConfirm"), "Exit confirm dialog must not linger over newly opened book")

        // Home screen card 'fumiha://library' dispatches libDirect and goes straight to library without confirm modal.
        val directLib = state.reduce("libDirect")
        assertEquals("library", directLib.s("screen"))
        assertFalse(directLib.b("r.exitConfirm"))
    }

    @Test
    fun backLeavesABookThatIsStillOpeningWithoutAsking() {
        val opening = initialCatalogState().update(
            "screen" to "reader", "r.book" to 1, "opt.exitConfirm" to true, "r.loading" to true,
        )

        // The question has no page to stand over yet, so neither way out asks it.
        val back = opening.reduce("back")
        assertEquals("library", back.s("screen"))
        assertFalse(back.b("r.exitConfirm"))
        val lib = opening.reduce("lib")
        assertEquals("library", lib.s("screen"))
        assertFalse(lib.b("r.exitConfirm"))

        // Once the book is open the question is asked as before.
        assertTrue(opening.update("r.loading" to false).reduce("back").b("r.exitConfirm"))
    }

    @Test
    fun filterChangeClearsSelectionAndVisibleSelectedIdsExcludesHiddenNotes() {
        val annotations = listOf(
            ReaderResult(id = "n1", text = "Birinci vurgu", page = 2, style = "highlight", colorIndex = 0),
            ReaderResult(id = "n2", text = "İkinci vurgu", page = 5, style = "highlight", colorIndex = 1),
            ReaderResult(id = "n3", text = "Alt çizgili cümle", page = 8, style = "underline", colorIndex = -1),
        )
        var state = initialCatalogState().update(
            "screen" to "reader",
            "r.book" to 1,
            "r.toc" to "notes",
            "r.annotations" to annotations,
        )

        state = state.reduce("notesSelectToggle")
            .reduce("notesSelectAll:n1,n2,n3")
        assertEquals(setOf("n1", "n2", "n3"), state.visibleSelectedNoteIds())

        // Even if selection state held n1..n3 before a direct filter state update, visibleSelectedNoteIds filters them.
        val onlyUnderlineState = state.update("r.notes.type" to "underline")
        assertEquals(setOf("n3"), onlyUnderlineState.visibleSelectedNoteIds())

        // Changing filter via Reducer clears selection and confirmDelete immediately.
        val afterFilterAction = state.reduce("set:r.notes.type:underline")
        assertTrue(afterFilterAction.strings("r.notes.selected").isEmpty())
        assertFalse(afterFilterAction.b("r.notes.confirmDelete"))

        // Switching books resets note selection and filters.
        val polluted = state.update("r.notes.q" to "eski", "r.notes.type" to "underline", "r.notes.select" to true, "r.notes.selected" to listOf("n3"))
        val nextBook = polluted.reduce("open:2")
        assertEquals("", nextBook.s("r.notes.q"))
        assertEquals("all", nextBook.s("r.notes.type"))
        assertFalse(nextBook.b("r.notes.select"))
        assertTrue(nextBook.strings("r.notes.selected").isEmpty())
    }
}
