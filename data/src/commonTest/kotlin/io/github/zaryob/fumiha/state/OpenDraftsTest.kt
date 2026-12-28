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

    private val box = reader.update("r.pen.on" to true).reduce("inkTextOpen:page:220:400:-1")
    private val worded = box.reduce("inkTextDraft:Margin: 5% & more\nsecond line").reduce("inkTextSize:22")
    private val placed = worded.reduce(worded.pageTextSave())
    private fun UiState.boxes() = ink(split = false).filter { it.kind == "textbox" }

    @Test fun backAndEscapePutTheTextBoxOnThePageAndLeaveThePenOut() {
        for (way in listOf("back", "escape")) {
            val left = worded.leave(way)
            assertFalse(left.b("r.pen.textDraft.open"), way)
            assertTrue(left.b("r.pen.on"), way)
            val kept = left.boxes().single()
            assertEquals("Margin: 5% & more\nsecond line", kept.text, way)
            assertEquals(22f, kept.w, way)
            assertEquals("220,400", kept.pts, way)
        }
    }

    @Test fun anEmptyOrUnchangedTextBoxWritesNothing() {
        for (way in listOf("back", "escape")) {
            assertEquals(emptyList(), box.leave(way).boxes(), way)
            assertEquals(emptyList(), box.reduce("inkTextDraft:  ").leave(way).boxes(), way)
            val again = placed.reduce("inkTextOpen:page:230:405:0")
            assertEquals(placed.boxes(), again.leave(way).boxes(), way)
            assertEquals(placed.boxes(), again.reduce("inkTextDraft:").leave(way).boxes(), way)
        }
    }

    @Test fun cancelLeavesThePageAsItWas() {
        assertEquals(emptyList(), worded.leave("inkTextClose").boxes())
        val again = placed.reduce("inkTextOpen:page:220:400:0").reduce("inkTextDraft:Other")
        assertEquals(placed.boxes(), again.leave("inkTextClose").boxes())
    }

    @Test fun turningThePagePutsTheTextBoxOnThePageItWasOpenedOn() {
        for (way in listOf("turn:1", "jump:9", "ch:1", "lib", "open:4")) assertEquals(worded.pageTextSave(), worded.pageTextLeftBy(way), way)
        for (action in listOf("inkTextDraft:x", "inkTextSize:12", "inkTextClose", worded.pageTextSave(), "open:3")) assertNull(worded.pageTextLeftBy(action), action)
    }

    @Test fun anEditedTextBoxIsFoundAgainWhenThePageWasLaidOutAnew() {
        val other = mapOf("w" to 3.0, "c" to "#1E1D1B", "pts" to "1,1 2,2")
        val edited = placed.reduce("inkTextOpen:page:220:400:0").reduce("inkTextDraft:Changed")
        val path = edited.inkKey(false)
        val moved = edited.update(path to listOf(other) + edited.list(path)).leave("back")
        assertEquals(listOf("", "Changed"), moved.ink(split = false).map { it.text })
        val gone = edited.update(path to listOf(other)).leave("back")
        assertEquals(listOf("", "Changed"), gone.ink(split = false).map { it.text })
    }

    @Test fun theTextBoxComesBackOnItsOwnPageAfterTheAppWasEnded() {
        val stored = worded.storedDrafts()!!
        assertEquals(worded.pageTextSave(), reader.withStoredDrafts(stored).pageTextSave())
        val elsewhere = reader.update("r.page" to 8)
        assertTrue(elsewhere === elsewhere.withStoredDrafts(stored))
        assertNull(box.storedDrafts())
    }
}
