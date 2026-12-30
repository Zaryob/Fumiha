package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.FootLevel
import io.github.zaryob.fumiha.core.ui.FootMove
import io.github.zaryob.fumiha.core.ui.footMove
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToolSheetMotionTest {
    private fun upright(mode: String) = toolLevel(mode, menuLies = true, cardIsSheet = true)
    private fun onSide(mode: String) = toolLevel(mode, menuLies = true, cardIsSheet = false)

    @Test
    fun aCardComesUpOverTheMenuItIsCalledFrom() {
        listOf("dictionary", "translate", "selectionNote").forEach {
            assertEquals(FootMove(comes = true, goes = true), footMove(upright("selection"), upright(it)))
        }
        assertEquals(FootMove(comes = true, goes = true), footMove(upright("annotation"), upright("annotationNote")))
    }

    @Test
    fun fromOneCardToAnotherNothingMoves() {
        assertEquals(FootMove(comes = false, goes = false), footMove(upright("dictionary"), upright("translate")))
    }

    @Test
    fun aClosedToolGoesDown() {
        assertEquals(FootMove(comes = false, goes = true), footMove(upright("selection"), upright("")))
        assertEquals(FootMove(comes = false, goes = true), footMove(upright("dictionary"), upright("")))
    }

    @Test
    fun whatIsNoSheetCoversTheSheetThatCalledIt() {
        assertTrue(footMove(upright("selection"), upright("name")).comes)
        assertTrue(footMove(upright("dictionary"), upright("licenses")).comes)
        assertTrue(footMove(onSide("selection"), onSide("dictionary")).comes)
    }

    @Test
    fun aTabletHasNoSheets() {
        listOf("selection", "dictionary", "name").forEach {
            assertEquals(FootLevel.NONE, toolLevel(it, menuLies = false, cardIsSheet = false))
        }
    }

    @Test
    fun aSheetIsSeenLeavingThePageItWasOpenedOn() {
        val stand = ToolStand(FootLevel.NONE, "page")
        assertTrue(stand.moves(FootLevel.MENU, "page"))
        assertTrue(stand.moves(FootLevel.NONE, "page"))
        assertTrue(stand.moves(FootLevel.NONE, "page"))
    }

    @Test
    fun aSheetIsGoneAtOnceWhereSomethingElseCame() {
        val together = ToolStand(FootLevel.MENU, "page")
        assertFalse(together.moves(FootLevel.NONE, "note"))
        // The other thing came a moment before the sheet closed.
        val before = ToolStand(FootLevel.MENU, "page")
        assertTrue(before.moves(FootLevel.MENU, "note"))
        assertFalse(before.moves(FootLevel.NONE, "note"))
        // It came while the sheet was on its way out.
        val after = ToolStand(FootLevel.MENU, "page")
        assertTrue(after.moves(FootLevel.NONE, "page"))
        assertFalse(after.moves(FootLevel.NONE, "next page"))
    }

    @Test
    fun aSheetComesUpWhereverItIsCalled() {
        val stand = ToolStand(FootLevel.NONE, "page")
        assertTrue(stand.moves(FootLevel.MENU, "next page"))
        assertTrue(stand.moves(FootLevel.SHEET, "note"))
        assertTrue(stand.moves(FootLevel.NONE, "note"))
    }

    @Test
    fun aSheetGoesDownUnderTheLiveNoteThatIsCalledFromIt() {
        val page = ToolGround(listOf("reader", 1, 12), note = false)
        val stand = ToolStand(FootLevel.MENU, page)
        assertTrue(stand.moves(FootLevel.NONE, page.copy(note = true)))
        assertTrue(stand.toNote)
        // It goes on while the note stands there.
        assertTrue(stand.moves(FootLevel.NONE, page.copy(note = true)))
        assertTrue(stand.toNote)
        // The next sheet is not under a note any more.
        assertTrue(stand.moves(FootLevel.MENU, page))
        assertFalse(stand.toNote)
        assertTrue(stand.moves(FootLevel.NONE, page))
        assertFalse(stand.toNote)
        // With another page coming too the sheet is gone at once.
        val turned = ToolStand(FootLevel.MENU, page)
        assertFalse(turned.moves(FootLevel.NONE, ToolGround(listOf("reader", 1, 13), note = true)))
        assertFalse(turned.toNote)
    }
}
