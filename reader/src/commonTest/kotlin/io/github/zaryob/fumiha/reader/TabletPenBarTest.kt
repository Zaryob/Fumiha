package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.reader.PenBarPart.CLOSE
import io.github.zaryob.fumiha.reader.PenBarPart.DELETE
import io.github.zaryob.fumiha.reader.PenBarPart.ERASER
import io.github.zaryob.fumiha.reader.PenBarPart.FOLD
import io.github.zaryob.fumiha.reader.PenBarPart.MORE
import io.github.zaryob.fumiha.reader.PenBarPart.PENS
import io.github.zaryob.fumiha.reader.PenBarPart.REDO
import io.github.zaryob.fumiha.reader.PenBarPart.RULE
import io.github.zaryob.fumiha.reader.PenBarPart.SELECT
import io.github.zaryob.fumiha.reader.PenBarPart.SHAPES
import io.github.zaryob.fumiha.reader.PenBarPart.TEXT
import io.github.zaryob.fumiha.reader.PenBarPart.UNDO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TabletPenBarTest {
    private val upright = 56.dp
    private val sideways = 48.dp
    private val book = tabletBarOrder(notebook = false, buttonAbove = false, low = false)
    private val notebook = tabletBarOrder(notebook = true, buttonAbove = false, low = false)

    private fun assertLength(expected: Double, actual: Dp) = assertTrue(abs(expected - actual.value) < .5, "$actual")

    @Test
    fun aBookKeepsItsOrder() {
        assertEquals(listOf(PENS, RULE, ERASER, UNDO, REDO, RULE, SHAPES, TEXT, RULE, MORE, CLOSE), book)
    }

    /** Alone and beside a book a notebook's bar is this same one. */
    @Test
    fun aNotebookHasTheBooksOrderWithSelectWhereABookHasMore() {
        assertEquals(book.map { if (it == MORE) SELECT else it }, notebook)
    }

    @Test
    fun theWayOutIsAtTheRoundButtonOnEitherSideOfIt() {
        assertEquals(listOf(CLOSE, SELECT, RULE, PENS, RULE, ERASER, UNDO, REDO, RULE, SHAPES, TEXT),
            tabletBarOrder(notebook = true, buttonAbove = true, low = false))
        assertEquals(listOf(CLOSE, MORE, RULE, PENS, RULE, ERASER, UNDO, REDO, RULE, SHAPES, TEXT),
            tabletBarOrder(notebook = false, buttonAbove = true, low = false))
        // A bar with no round button beside it folds with a button of its own, past the way out.
        assertEquals(book + FOLD, tabletBarOrder(notebook = false, buttonAbove = false, low = false, folds = true))
    }

    @Test
    fun deleteIsAddedAtTheFarEndAndMovesNothing() {
        assertEquals(listOf(DELETE, RULE) + notebook, tabletBarOrder(notebook = true, buttonAbove = false, low = false, picked = true))
        assertEquals(listOf(DELETE) + notebook, tabletBarOrder(notebook = true, buttonAbove = false, low = true, picked = true))
        assertEquals(tabletBarOrder(notebook = true, buttonAbove = true, low = false) + listOf(RULE, DELETE),
            tabletBarOrder(notebook = true, buttonAbove = true, low = false, picked = true))
    }

    @Test
    fun theButtonsAreLowerOnATabletHeldSideways() {
        assertEquals(upright, tabletBarButton(widthDp = 865, heightDp = 1150))
        assertEquals(sideways, tabletBarButton(widthDp = 1150, heightDp = 865))
    }

    @Test
    fun aBarIsAsLongAsItsButtonsMakeIt() {
        // Three pens and the button that adds one.
        assertLength(671.0, tabletBarLength(book, upright, pens = 4))
        assertEquals(tabletBarLength(book, upright, 4), tabletBarLength(notebook, upright, 4))
    }

    @Test
    fun onlyThePensScrollWhereTheToolsFit() {
        assertEquals(PenBarScroll.NONE, tabletBarScroll(book, upright, pens = 4, room = 751.dp))
        // Held sideways three pens stay in sight and the button that adds one scrolls with them.
        assertEquals(PenBarScroll.PENS, tabletBarScroll(book, sideways, pens = 4, room = 539.dp))
        assertTrue(tabletBarLength(book, sideways, pens = 3) + (PenBarMore - PenBarRule) <= 539.dp)
        val picked = tabletBarOrder(notebook = true, buttonAbove = false, low = true, picked = true)
        assertEquals(PenBarScroll.PENS, tabletBarScroll(picked, sideways, pens = 4, room = 539.dp))
        // A button in the middle of the screen leaves no room for a pen beside the tools: the tools scroll too.
        assertEquals(PenBarScroll.TOOLS, tabletBarScroll(book, sideways, pens = 4, room = 370.dp))
    }

    @Test
    fun aNotebooksBarStandsAtItsButtonAsABooksDoes() {
        // Under the bar: the bar ends where the button's own margin begins.
        assertEquals(80, penBarTop(buttonTop = 751, buttonHeight = 76, buttonAbove = false, bar = 671, area = 1100, edge = 8))
        // Over it: the bar begins where that margin ends.
        assertEquals(96, penBarTop(buttonTop = 20, buttonHeight = 76, buttonAbove = true, bar = 671, area = 1100, edge = 8))
        // A bar as long as its room keeps off the end of the screen.
        assertEquals(8, penBarTop(buttonTop = 539, buttonHeight = 76, buttonAbove = false, bar = 536, area = 810, edge = 8))
        assertEquals(266, penBarTop(buttonTop = 190, buttonHeight = 76, buttonAbove = true, bar = 536, area = 810, edge = 8))
    }
}
