package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.epubMarkName
import io.github.zaryob.fumiha.state.epubMarkSweepScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MadeMarkTest {
    @Test
    fun aFrameInABookIsNamedAndKeepsItsColour() {
        assertEquals(
            "<div data-fumiha-mark=\"a-1\" class=\"fumiha-box\" style=\"--fumiha-frame:#2E5E8E\"></div>",
            nameEpubMark(EpubBoxStyle.element(0xFF2E5E8E.toInt()), "a-1"),
        )
    }

    @Test
    fun `the boxes of a mark carry its name and keep their look`() {
        assertEquals(
            "<div data-fumiha-mark=\"a-1\" class=\"fumiha-strike\"></div>",
            nameEpubMark("<div class=\"fumiha-strike\"></div>", "a-1"),
        )
        assertEquals("\n<div data-fumiha-mark=\"m\"><span class=\"x\"/></div>", nameEpubMark("\n<div><span class=\"x\"/></div>", "m"))
    }

    @Test
    fun `a name that does not belong in a page is left out`() {
        assertNull(epubMarkName("a\"><script>"))
        assertNull(epubMarkName(""))
        assertEquals("<div></div>", nameEpubMark("<div></div>", "a'b"))
    }

    @Test
    fun `the page is asked for the mark by its name`() {
        assertTrue(epubMarkSweepScript("m-7").endsWith("window.__fumihaSweep.boxes('m-7',450);"))
    }
}
