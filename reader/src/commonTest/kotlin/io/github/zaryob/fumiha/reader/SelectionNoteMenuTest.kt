package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.ADD_QUOTE_HERE
import io.github.zaryob.fumiha.state.NEW_NOTE
import io.github.zaryob.fumiha.state.NOTE_KEPT
import io.github.zaryob.fumiha.state.QUOTE_OF_NOTE
import io.github.zaryob.fumiha.state.QUOTE_TOO
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SelectionNoteMenuTest {
    private val stroke = mapOf("w" to 2.0, "c" to "#111111", "pts" to "10,10 20,20")

    @Test fun detectsSavedTextOrInkNoteOnExistingAnnotationOnly() {
        val base = initialCatalogState().update("r.tool.mode" to "annotation", "r.tool.id" to "m1")
        assertFalse(base.selectionHasSavedNote())
        assertTrue(base.update("r.tool.note" to "Remember this").selectionHasSavedNote())
        assertTrue(base.update("r.tool.ink" to listOf(stroke)).selectionHasSavedNote())
        assertFalse(base.update("r.tool.mode" to "selection", "r.tool.note" to "Old").selectionHasSavedNote())
    }

    @Test fun headerQuoteButtonIsHiddenWhileEditingANote() {
        assertFalse(showsToolHeaderQuoteButton("selection", hasText = true, readingSavedNote = false, hasSavedNote = false))
        assertFalse(showsToolHeaderQuoteButton("annotation", hasText = true, readingSavedNote = false, hasSavedNote = true))
        assertFalse(showsToolHeaderQuoteButton("annotation", hasText = true, readingSavedNote = true, hasSavedNote = false))
        assertTrue(showsToolHeaderQuoteButton("annotation", hasText = true, readingSavedNote = true, hasSavedNote = true))
        assertTrue(showsToolHeaderQuoteButton("dictionary", hasText = true, readingSavedNote = false, hasSavedNote = false))
        assertFalse(showsToolHeaderQuoteButton("licenses", hasText = true, readingSavedNote = false, hasSavedNote = false))
        assertFalse(showsToolHeaderQuoteButton("elsewhere", hasText = true, readingSavedNote = false, hasSavedNote = false))
    }

    @Test fun saveNoteDispatchesQuoteOfNoteWhenToggledOn() {
        val actions = mutableListOf<String>()
        val state = initialCatalogState().update("r.tool.id" to "m1", QUOTE_TOO to true)
        saveNoteAndOptionalQuote(state, "selection", "My note") { actions += it }
        assertEquals(listOf("saveMark:My note", "$QUOTE_OF_NOTE:$NEW_NOTE"), actions)

        actions.clear()
        saveNoteAndOptionalQuote(state, "selection", "") { actions += it }
        assertEquals(listOf(ADD_QUOTE_HERE), actions)

        actions.clear()
        saveNoteAndOptionalQuote(state.update(QUOTE_TOO to false), "annotation", "Updated") { actions += it }
        assertEquals(listOf("annotationEdit:Updated", "set:$NOTE_KEPT:m1"), actions)
    }
}
