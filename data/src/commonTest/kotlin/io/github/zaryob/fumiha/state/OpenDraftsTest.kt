package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is being written over the page outlives every way out but its own cancel. */
class OpenDraftsTest {
    private val reader = initialCatalogState().update("screen" to "reader", "r.book" to 3, "r.page" to 7)

    /** Puts [action] to the state as both platforms do: what it leaves is put away first. */
    private fun UiState.leave(action: String): UiState {
        val left = draftsLeftBy(action)
        val kept = left.fold(this) { state, step -> state.reduce(step) }
        return if (left.isNotEmpty() && closesOnly(action)) kept else kept.reduce(action)
    }

    private fun UiState.entries() = list("notes.entries").filterIsInstance<Map<*, *>>()

    private val card = reader.reduce("liveOpen:Words of the book")
    private val typed = card.reduce("liveText:10:30, by the sea:\nlight = 5%")
    private val drawn = card.reduce("liveInk:3:#1E1D1B:11,22 33,44:1.5")

    @Test fun backAndEscapeSaveTheQuickNoteAndStayInTheBook() {
        for (way in listOf("back", "escape")) {
            val left = typed.leave(way)
            assertFalse(left.liveNoteOpen(), way)
            assertEquals("reader", left.s("screen"), way)
            assertEquals("10:30, by the sea:\nlight = 5%", left.entries().first()["body"], way)
            assertEquals(card.entries().size + 1, left.entries().size, way)
        }
    }

    @Test fun handwritingAloneIsSavedToo() {
        val saved = drawn.leave("back").entries().first()
        assertEquals("sketch", saved["kind"])
        assertEquals(1, (saved["ink"] as List<*>).size)
    }

    @Test fun anUntouchedQuickNoteWritesNothing() {
        for (note in listOf(card, card.reduce("liveText:  \n"))) for (way in listOf("back", "escape", "libDirect")) {
            val left = note.leave(way)
            assertFalse(left.liveNoteOpen(), way)
            assertEquals(card.entries().size, left.entries().size, way)
        }
    }

    @Test fun cancelThrowsTheQuickNoteAway() {
        val left = typed.leave("liveClose")
        assertFalse(left.liveNoteOpen())
        assertEquals(card.entries().size, left.entries().size)
        assertNull(left.storedDrafts())
        assertEquals("", left.reduce("liveOpen:Other words").s("r.live.text"))
    }

    @Test fun leavingTheBookOrOpeningAnotherQuickNoteSavesTheOneThatWasOpen() {
        for (way in listOf("lib", "libDirect", "go:notes", "open:4", "book:4", "tabclose:3", "liveOpen:Other words", "lassoNote", "lassoRect:0:0:9:9")) {
            assertEquals("liveSave", typed.liveNoteLeftBy(way), way)
        }
    }

    @Test fun whatStaysInTheBookLeavesTheQuickNoteOpen() {
        for (action in listOf("turn:1", "jump:9", "menu", "liveText:more", "liveTarget:x", "liveSave", "liveToSplit", "open:3", "tabclose:4", "penPick:1")) {
            assertNull(typed.liveNoteLeftBy(action), action)
        }
        val turned = typed.leave("turn:1")
        assertTrue(turned.liveNoteOpen())
        assertEquals(7, turned.i("r.live.page"))
    }

    @Test fun theQuestionWhetherToLeaveComesBeforeAnythingIsSaved() {
        val asking = typed.update("opt.exitConfirm" to true)
        assertNull(asking.liveNoteLeftBy("lib"))
        val asked = asking.leave("lib")
        assertTrue(asked.b("r.exitConfirm"))
        assertTrue(asked.liveNoteOpen())
        assertNull(asked.liveNoteLeftBy("back"))
        assertNull(asked.liveNoteLeftBy("escape"))
        assertEquals("liveSave", asked.liveNoteLeftBy("exitDocumentConfirm"))
    }

    @Test fun theQuickNoteComesBackAfterTheAppWasEnded() {
        val both = typed.reduce("liveInk:3:#1E1D1B:11,22 33,44:1.5").update("notes.active" to "nb-7", "r.live.location" to "a|b;c=d")
        val back = reader.withStoredDrafts(both.storedDrafts()!!)
        assertTrue(back.liveNoteOpen())
        for (key in listOf("quote", "text", "page", "location", "mode")) assertEquals(both.value("r.live.$key"), back.value("r.live.$key"), key)
        assertEquals(both.liveNoteInk(), back.liveNoteInk())
        assertEquals("nb-7", back.s("notes.active"))
        assertEquals(both.storedDrafts(), back.storedDrafts())
    }

    @Test fun nothingWrittenIsNothingStored() {
        assertNull(reader.storedDrafts())
        assertNull(card.storedDrafts())
        assertFalse(reader.withStoredDrafts("").liveNoteOpen())
        assertFalse(reader.withStoredDrafts("r.live.text=%ZZ").liveNoteOpen())
    }
}
