package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Leaving a note keeps what was written in it, as its Done does. */
class OpenNoteTest {
    private val stroke = mapOf("w" to 3.0, "c" to "#1E1D1B", "pts" to "11,22 33,44")

    /** Words chosen on the page, their menu gone over to the note. */
    private val newNote = initialCatalogState()
        .update("screen" to "reader", "r.tool.mode" to "selection", "r.tool.id" to "older", "r.tool.text" to "Words", "r.tool.note" to "older note")
        .reduce("noteTool")

    /** A marked note, opened again. */
    private fun kept(note: String = "First", ink: List<Any> = emptyList()) = initialCatalogState()
        .update("screen" to "reader", "r.tool.mode" to "annotation", "r.tool.id" to "m1", "r.tool.text" to "Words", "r.tool.note" to note, "r.tool.ink" to ink)
        .reduce("noteTool")

    @Test fun aNewNoteBeginsEmptyAndAnOldOneWithItsText() {
        assertEquals("selectionNote", newNote.s("r.tool.mode"))
        assertEquals("", newNote.noteDraft())
        assertEquals("annotationNote", kept().s("r.tool.mode"))
        assertEquals("First", kept().noteDraft())
    }

    @Test fun aSavedNoteIsReadBeforeItsEditWritesIt() {
        val read = kept().update(NOTE_READ to true)
        assertTrue(read.b(NOTE_READ))
        // Its Edit puts the reading away, and so does opening the note from the menu to write it.
        assertFalse(read.reduce("noteEdit").b(NOTE_READ))
        val menu = read.update("r.tool.mode" to "annotation")
        assertFalse(menu.reduce("noteTool").b(NOTE_READ))
        // The reading gives way to the mark's own menu, which keeps its colour and its ways to copy.
        assertEquals("annotation", read.reduce("annotationMenu").s("r.tool.mode"))
    }

    @Test fun backKeepsTheTextOfANewNote() {
        val typed = newNote.reduce("noteText:10:30, by the sea:\nlight")
        assertEquals(BackLayer.ToolCard, typed.backLayer())
        val left = typed.noteLeftBy("back")
        assertEquals(UnkeptNote(null, "10:30, by the sea:\nlight", blank = false), left)
        assertEquals("saveMark:10:30, by the sea:\nlight", left?.action)
        assertTrue(left!!.toldAfter("back"))
    }

    @Test fun backKeepsAnEdit() {
        val left = kept().reduce("noteText:Second").noteLeftBy("back")
        assertEquals("m1", left?.mark)
        assertEquals("annotationEdit:Second", left?.action)
        assertTrue(left!!.toldAfter("back"))
    }

    @Test fun backOnAnUntouchedNoteWritesNothing() {
        assertNull(newNote.noteLeftBy("back"))
        assertNull(newNote.reduce("noteText:  ").noteLeftBy("back"))
        assertNull(kept(ink = listOf(stroke)).noteLeftBy("back"))
        assertNull(kept().reduce("noteText:Second").reduce("noteText:First").noteLeftBy("back"))
    }

    @Test fun backOnAnEmptiedNoteKeepsTheMarkWithoutANote() {
        val left = kept().reduce("noteText:").noteLeftBy("back")
        assertEquals("annotationEdit:", left?.action)
        assertFalse(left!!.toldAfter("back"))
    }

    @Test fun handwritingAloneIsKeptToo() {
        assertEquals("saveMark:", newNote.reduce("noteInk:3:#1E1D1B:11,22 33,44").noteLeftBy("back")?.action)
        assertEquals("annotationEdit:First", kept().reduce("noteInk:3:#1E1D1B:11,22 33,44").noteLeftBy("back")?.action)
        assertEquals("annotationEdit:First", kept(ink = listOf(stroke)).reduce("noteUndoInk").noteLeftBy("back")?.action)
    }

    @Test fun everyWayOutKeepsAndOnlyThoseToThePageSaySo() {
        val typed = kept().reduce("noteText:Second")
        for (way in listOf("dismissTool", "back", "escape")) assertTrue(typed.noteLeftBy(way)!!.toldAfter(way), way)
        for (way in listOf("annotationGo:m1", "liveOpen:Words", "lib", "open:2")) assertFalse(typed.noteLeftBy(way)!!.toldAfter(way), way)
    }

    @Test fun writingOnDoneAndTakingTheMarkAwayAreNotLeaving() {
        val typed = kept().reduce("noteText:Second")
        for (action in listOf("noteText:Third", "noteInk:3:#1E1D1B:1,2", "saveMark:Second", "annotationEdit:Second", "annotationDelete:m1")) {
            assertNull(typed.noteLeftBy(action), action)
        }
    }

    @Test fun theMenuOfAMarkHasNothingToKeep() {
        val menu = initialCatalogState().update("screen" to "reader", "r.tool.mode" to "annotation", "r.tool.id" to "m1", "r.tool.note" to "First")
        assertNull(menu.noteLeftBy("dismissTool"))
    }
}
