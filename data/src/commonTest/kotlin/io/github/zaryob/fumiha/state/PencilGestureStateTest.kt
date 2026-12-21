package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PencilGestureStateTest {
    private fun reader() = initialCatalogState().update("screen" to "reader")

    @Test
    fun theToolBeforeTheEraserIsRemembered() {
        val state = reader()
            .reduce("penTool:calligraphy")
            .reduce("penTool:eraser")
        assertEquals("calligraphy", state.s("r.pen.previous"))
        assertEquals("eraser", state.s("r.pen.tool"))
    }

    @Test
    fun squeezeOpensTheStylePaletteAndGivesAnEraserBackItsPen() {
        val state = reader()
            .reduce("penTool:charcoal")
            .reduce("penTool:eraser")
            .reduce("penPalette")
        assertTrue(state.b("r.pen.on"))
        assertTrue(state.b("r.pen.expanded"))
        assertEquals("charcoal", state.s("r.pen.tool"))
        assertEquals("style", state.s("r.pen.sub"))
        assertEquals("style", state.s("r.pen.paletteKind"))
        assertEquals(1, state.i("r.pen.paletteRequest"))
    }

    @Test
    fun inkAttributesOpenTheErasersOwnPanel() {
        val eraser = reader().reduce("penTool:eraser").reduce("penAttributes")
        assertNull(eraser.value("r.pen.sub"))
        assertEquals("eraser", eraser.s("r.pen.paletteKind"))
        assertEquals("eraser", eraser.penPanel())

        val pen = reader().reduce("penTool:pen").reduce("penAttributes")
        assertEquals("style", pen.s("r.pen.sub"))
        assertEquals("style", pen.penPanel())
    }
}
