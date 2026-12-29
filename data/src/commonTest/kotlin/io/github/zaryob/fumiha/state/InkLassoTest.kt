package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.INK_SHEET_BREAK
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InkLassoTest {
    private val inside = DemoStroke(3f, "#1E1D1B", "120,150,500 280,150,700", "pen").inkFields() + (INK_ID to "a1") + (INK_ANCHOR to "x")
    private val outside = DemoStroke(3f, "#1E1D1B", "120,600 280,600", "pen").inkFields()
    private val blank = UiState(emptyMap(), Fixture(emptyMap(), emptyList(), emptyList(), emptyList(), null), emptyList())
    private val loop = listOf(100f to 100f, 300f to 100f, 300f to 200f, 100f to 200f)

    private fun page() = blank.update(
        "r.pen.on" to true, "r.pen.tool" to "lasso", "r.book" to 1, "r.page" to 4, "r.ink.1:4" to listOf(inside, outside),
    )

    private fun kept() = page().let { it.reduce(it.lassoAction(loop, phone = true)!!) }

    @Test
    fun onAPhoneTheLoopWaitsAndNothingOpens() {
        val state = kept()
        assertTrue(!state.liveNoteOpen())
        assertEquals(loop, state.lassoLoop())
        assertEquals("lassoRect:100:100:300:200", state.lassoNoteAction())
        assertEquals(listOf(inside, outside), state.list("r.ink.1:4"))
    }

    @Test
    fun elsewhereItOpensTheNoteAsBefore() {
        assertEquals("lassoRect:100:100:300:200", page().lassoAction(loop, phone = false))
        assertEquals("lassoRect:100:100:300:200", page().update("r.pen.on" to false).lassoAction(loop, phone = true))
        assertEquals("lassoRect:100:100:300:200", page().update("r.split" to "text").lassoAction(loop, phone = true))
        assertNull(page().lassoAction(emptyList(), phone = true))
    }

    @Test
    fun deletingTakesOnlyWhatTheLoopHoldsAndUndoBringsItBack() {
        val state = kept()
        val actions = lassoEraseActions(state.lassoCaught())
        assertEquals(listOf("eraseInkBatch:page:#a1"), actions)
        val erased = actions.fold(state, UiState::reduce)
        assertEquals(listOf<Any?>(outside), erased.list("r.ink.1:4"))
        assertEquals(listOf<Any?>(inside, outside), erased.reduce("undo:page").list("r.ink.1:4"))
    }

    @Test
    fun aCopyStandsBesideAndIsAStrokeOfItsOwn() {
        val state = kept()
        val copied = state.reduce(lassoCopyAction(state.lassoCaught())!!)
        val ink = copied.list("r.ink.1:4")
        assertEquals(listOf<Any?>(inside, outside), ink.take(2))
        val copy = ink[2] as Map<*, *>
        assertEquals("144,174,500 304,174,700", copy["pts"])
        assertTrue(INK_ID !in copy && INK_ANCHOR !in copy)
        assertEquals(listOf<Any?>(inside, outside), copied.reduce("undo:page").list("r.ink.1:4"))
    }

    @Test
    fun aCopyStaysOnThePaper() {
        val low = DemoStroke(3f, "#1E1D1B", "900,1300 995,1330", "pen").inkFields()
        assertEquals("876,1276 971,1306", (inkCopies(listOf("0"), emptyList(), listOf(low)).single() as Map<*, *>)["pts"])
        val wide = DemoStroke(3f, "#1E1D1B", "0,1300 1000,1330", "pen").inkFields()
        assertEquals("0,1276 1000,1306", (inkCopies(listOf("0"), emptyList(), listOf(wide)).single() as Map<*, *>)["pts"])
        assertEquals(emptyList(), inkCopies(listOf("0"), emptyList(), listOf(mapOf("kind" to INK_SHEET_BREAK, "pts" to ""))))
    }

    @Test
    fun leavingTurningThePageOrAnotherToolTouchesNoStroke() {
        val state = kept()
        val ways = listOf(state.reduce("lassoCancel"), state.reduce("lassoDrop"), state.reduce("penTool:eraser"),
            state.reduce("pendone"), state.update("r.page" to 5), state.reduce("lassoNote"))
        for (left in ways) {
            assertEquals(emptyList(), left.lassoLoop())
            assertEquals(ErasedInk(emptyList(), emptyList()), left.lassoCaught())
            assertEquals(listOf<Any?>(inside, outside), left.list("r.ink.1:4"))
        }
    }

    @Test
    fun strokesCarriedFromAnotherLayoutAreNamedApart() {
        val state = blank.update("r.pen.on" to true, "r.pen.tool" to "lasso", "r.book" to 1, "r.epub" to true)
        val sheet = state.inkSheet()
        val with = state.update(CARRIED_INK_PATH to listOf(inside), CARRIED_INK_SHEET_SHOWN to sheet, inkPath(1, sheet) to listOf(outside))
        val caught = with.reduce(with.lassoAction(loop, phone = true)!!).lassoCaught()
        assertEquals(listOf("eraseInkCarried:page:a1"), lassoEraseActions(caught))
        assertEquals("inkCopy:page:#a1", lassoCopyAction(caught))
    }
}
