package io.github.zaryob.fumiha.state

import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class PenSlotsFillAndTextBoxTest {
    @Test
    fun oneEraserGestureIsOneUndoAndDoesNotChangeTheOtherSurface() {
        val original = initialCatalogState().reduce("open:7")
            .reduce("ink:3:#000:12,12 18,18:pen")
            .reduce("ink:4:#000:34,34 42,42:pencil")
            .reduce("inksplit:2:#000:10,10 20,20:pen")
        val erased = original.reduce("eraseInkBatch:page:1,0,1")
        assertTrue(erased.ink().isEmpty())
        assertEquals(original.ink(true), erased.ink(true))
        val restored = erased.reduce("undo:page")
        assertEquals(original.ink(), restored.ink())
        assertTrue(restored.reduce("redo:page").ink().isEmpty())
    }


    @Test
    fun penSlotsCapAtFiveAndDeletedSlotDoesNotResurrectOldSettings() {
        assertEquals(5, PEN_SLOT_MAX)
        assertEquals(16, penPalette16.size)
        var state = initialCatalogState().update("screen" to "reader")
        assertEquals(PEN_SLOT_DEFAULT, state.penSlotCount())

        // Add slot 3 and customize it to purple charcoal width 14.
        state = state.reduce("penPresetAdd")
        assertEquals(4, state.penSlotCount())
        assertEquals(3, state.i("r.pen.slot"))
        state = state.reduce("penPresetTip:charcoal")
            .reduce("set:r.pen.w:14")
            .reduce("set:r.pen.color:#6B4E9B")
        assertEquals("charcoal", state.penPreset(3).tool)
        assertEquals(14, state.penPreset(3).width)
        assertEquals("#6B4E9B", state.penPreset(3).color)

        // Delete slot 3, then add a new slot 3: it must come back with clean defaults, NOT purple charcoal!
        state = state.reduce("penPresetRemove:3")
        assertEquals(3, state.penSlotCount())
        assertNull(state.value("r.pen.presets.3.color"))
        state = state.reduce("penPresetAdd")
        assertEquals(4, state.penSlotCount())
        assertNotEquals("#6B4E9B", state.penPreset(3).color)
        assertEquals(defaultPenPreset(3), state.penPreset(3))

        // Cap at PEN_SLOT_MAX (5).
        repeat(5) { state = state.reduce("penPresetAdd") }
        assertEquals(5, state.penSlotCount())

        // Cannot go below PEN_SLOT_MIN (1), and removed slots 1..4 are cleared.
        repeat(10) { state = state.reduce("penPresetRemove:0") }
        assertEquals(PEN_SLOT_MIN, state.penSlotCount())
        assertNull(state.value("r.pen.presets.1.tool"))
        assertNull(state.value("r.pen.presets.2.tool"))
    }

    @Test
    fun fillToolFindsInnermostEnclosingClosedPolygon() {
        val outerRect = DemoStroke(3f, "#1E1D1B", "100,100 500,100 500,500 100,500 100,100", kind = "shapes")
        val innerRect = DemoStroke(3f, "#1E1D1B", "200,200 350,200 350,350 200,350 200,200", kind = "shapes")
        val openLine = DemoStroke(3f, "#1E1D1B", "50,50 400,50", kind = "pen")

        val strokes = listOf(outerRect, innerRect, openLine)
        val innerHit = findEnclosingClosedPolygon(strokes, 260f, 260f)
        assertNotNull(innerHit)
        assertEquals(200f, innerHit!!.first().first, 0.1f)

        val outerHit = findEnclosingClosedPolygon(strokes, 140f, 140f)
        assertNotNull(outerHit)
        assertEquals(100f, outerHit!!.first().first, 0.1f)

        assertNull(findEnclosingClosedPolygon(strokes, 600f, 600f))
    }

    @Test
    fun aNewColourTakesThePlaceOfTheOneAlreadyInTheArea() {
        val outer = "100,100 500,100 500,500 100,500 100,100"
        val inner = "200,200 350,200 350,350 200,350 200,200"
        var state = initialCatalogState().update("screen" to "reader", "r.book" to 1, "r.page" to 1)
        for (fill in listOf("#2E5E8E:$outer", "#3D7051:$inner", "#D4A017:$outer")) state = state.reduce("inkFill:page:$fill")
        assertEquals(listOf("#D4A017", "#3D7051"), state.ink(split = false).map { it.c })
    }

    @Test
    fun textBoxAndFillTargetPageOrSplitSurfaceIndependently() {
        var state = initialCatalogState().update("screen" to "reader", "r.book" to 1, "r.page" to 1)
        state = state.reduce("inkFill:page:#2E5E8E:100,100 300,100 300,300 100,300 100,100")
        assertEquals(1, state.ink(split = false).size)
        assertEquals(0, state.ink(split = true).size)

        // Now open split ink pane and apply Fill and TextBox there: book page ink must stay at 1!
        state = state.update("r.split" to "ink")
            .reduce("inkFill:split:#3D7051:120,120 280,120 280,280 120,280 120,120")
            .reduce("inkTextOpen:split:220:400:-1")
        assertTrue(state.b("r.pen.textDraft.open"))
        assertTrue(state.b("r.pen.textDraft.split"))
        state = state.reduce("inkTextCommit:split:220:400:18:#B84336:-1:Defter+Notu")

        assertEquals(1, state.ink(split = false).size, "Book page must not receive split pane fill/textbox")
        assertEquals(2, state.ink(split = true).size)
        assertEquals("fill", state.ink(split = true)[0].kind)
        assertEquals("textbox", state.ink(split = true)[1].kind)
        assertEquals("Defter Notu", state.ink(split = true)[1].text)
    }

    @Test
    fun theFillKeepsItsColoursOpenUntilThePageIsTouched() {
        val filling = initialCatalogState().reduce("penSphere").reduce("penTool:shapes").reduce("penTool:fill")
        assertEquals("fill", filling.penPanel())
        val red = filling.reduce("set:r.pen.color:#B3261E")
        assertEquals("fill", red.s("r.pen.tool"), "a colour gave the fill up")
        assertEquals("fill", red.penPanel(), "a colour put the panel away")
        for (touch in listOf("inkFill:page:#B3261E:0,0 10,0 10,10", "inkFillMiss:No closed area here")) {
            val touched = red.reduce(touch)
            assertEquals(null, touched.penPanel(), touch)
            assertEquals("fill", touched.s("r.pen.tool"), touch)
        }
        // Its button brings the colours back, and puts them away again.
        val again = red.reduce("penFold").reduce("penTool:fill")
        assertEquals("fill", again.penPanel())
        assertEquals(null, again.reduce("penTool:fill").penPanel())
        assertEquals("shapes", red.reduce("penTool:shapes").penPanel())
    }

    @Test
    fun aMessageGoesWithoutTouchingAnythingElse() {
        val told = initialCatalogState().update("msg" to "Saved", "dictionaryImportStatus" to "Dictionary added")
        val over = told.reduce("messageOver")
        assertEquals("", over.s("msg"))
        assertEquals("Dictionary added", over.s("dictionaryImportStatus"))
        assertEquals("", told.reduce("dictionaryMessageOver").s("dictionaryImportStatus"))
        assertEquals(told.update("msg" to ""), over)
    }
}
