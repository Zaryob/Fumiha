package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals

class ColourMarkTest {
    @Test
    fun aFrameGivenAnotherColourStaysAFrame() {
        val inspected = initialCatalogState().update("r.tool.mode" to "annotation", "r.tool.style" to "box")
        assertEquals("markSelection:box", inspected.colourMark())
        assertEquals("markSelection:highlight", inspected.update("r.tool.style" to "wavy").colourMark())
        // Words just chosen are highlighted, whatever mark was looked at before them.
        assertEquals("markSelection:highlight", inspected.update("r.tool.mode" to "selection").colourMark())
    }
}
