package io.github.zaryob.fumiha.ink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PencilRulesTest {
    @Test
    fun everySystemPreferenceMapsToAnAction() {
        assertEquals(PENCIL_ACTION_IGNORE, pencilActionForPreference(0))
        assertEquals(PENCIL_ACTION_SWITCH_ERASER, pencilActionForPreference(1))
        assertEquals(PENCIL_ACTION_SWITCH_PREVIOUS, pencilActionForPreference(2))
        assertEquals(PENCIL_ACTION_SHOW_COLOR_PALETTE, pencilActionForPreference(3))
        assertEquals(PENCIL_ACTION_SHOW_INK_ATTRIBUTES, pencilActionForPreference(4))
        assertEquals(PENCIL_ACTION_SHOW_CONTEXTUAL_PALETTE, pencilActionForPreference(5))
        assertEquals(PENCIL_ACTION_IGNORE, pencilActionForPreference(6))
        assertEquals(PENCIL_ACTION_IGNORE, pencilActionForPreference(-1))
    }

    @Test
    fun doubleTapSwitchesToTheEraserAndBackToThePenThatWasWriting() {
        val toEraser = pencilToolForAction(PENCIL_ACTION_SWITCH_ERASER, "calligraphy", "")
        assertEquals("eraser", toEraser)

        val backToPen = pencilToolForAction(PENCIL_ACTION_SWITCH_ERASER, "eraser", "calligraphy")
        assertEquals("calligraphy", backToPen)

        // Without a remembered pen, the eraser returns to the plain pen.
        assertEquals("pen", pencilToolForAction(PENCIL_ACTION_SWITCH_ERASER, "eraser", ""))
        assertEquals("pen", pencilToolForAction(PENCIL_ACTION_SWITCH_ERASER, "eraser", "eraser"))
    }

    @Test
    fun switchPreviousSwapsWithTheToolInHandBeforeThisOne() {
        assertEquals("eraser", pencilToolForAction(PENCIL_ACTION_SWITCH_PREVIOUS, "pen", "eraser"))
        assertEquals("pencil", pencilToolForAction(PENCIL_ACTION_SWITCH_PREVIOUS, "eraser", "pencil"))
        assertNull(pencilToolForAction(PENCIL_ACTION_SWITCH_PREVIOUS, "pen", ""))
        assertNull(pencilToolForAction(PENCIL_ACTION_SWITCH_PREVIOUS, "pen", "pen"))
    }

    @Test
    fun paletteAndIgnoreActionsDoNotChangeTheTool() {
        assertNull(pencilToolForAction(PENCIL_ACTION_SHOW_COLOR_PALETTE, "pen", "eraser"))
        assertNull(pencilToolForAction(PENCIL_ACTION_SHOW_INK_ATTRIBUTES, "pen", "eraser"))
        assertNull(pencilToolForAction(PENCIL_ACTION_SHOW_CONTEXTUAL_PALETTE, "pen", "eraser"))
        assertNull(pencilToolForAction(PENCIL_ACTION_IGNORE, "pen", "eraser"))
        assertNull(pencilToolForAction(PENCIL_ACTION_RUN_SYSTEM_SHORTCUT, "pen", "eraser"))
    }
}
