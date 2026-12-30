package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class QuickToolRequestTest {
    @Test fun aShortcutToTurnAsksForTheTurn() {
        assertEquals("turn:-1", quickToolRequest("prev"))
        assertEquals("turn:1", quickToolRequest("next"))
        assertEquals("ch:-1", quickToolRequest("prevch"))
        assertEquals("ch:1", quickToolRequest("nextch"))
    }

    @Test fun theNotebookOpensBesideTheBook() {
        assertEquals("notebookOpen", quickToolRequest("notebook"))
        assertEquals("split:text", quickToolRequest("split"))
    }

    /** What only the screen holding the book can do keeps the bar's own word. */
    @Test fun whatTheScreenMustDoIsAskedForAsItIs() {
        listOf("bm", "find", "backpos", "tts").forEach { key ->
            assertEquals(key, quickToolRequest(key))
        }
    }

    @Test fun theReadersOwnShortcutsAreTheReducers() {
        listOf("menu", "toc", "pen", "eraser", "fplus", "fminus", "progress", "look", "display", "night").forEach { key ->
            assertEquals("zact:$key", quickToolRequest(key))
        }
    }
}
