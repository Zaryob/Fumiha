package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.pdf.TextTarget
import org.junit.Assert.assertEquals
import org.junit.Test

/** The number a mark keeps gives the page the colour it gives the menu and the lists; see HighlightOrderTest in the reader. */
class EpubMarkOrderTest {
    @Test
    fun yellowBlueGreenPink() {
        io.github.zaryob.fumiha.core.ui.useLook(eInk = false)
        val drawn = (0..3).map { index ->
            val mark = ReaderAnnotation(id = "m", target = TextTarget(page = 1, text = "a"), note = "", underline = false, colorIndex = index)
            (mark.epubStyle(color = true) as EpubHighlightStyle).tint
        }
        io.github.zaryob.fumiha.core.ui.useLook(eInk = true)
        assertEquals(listOf(EpubHighlightStyle.YELLOW, EpubHighlightStyle.BLUE, EpubHighlightStyle.GREEN, EpubHighlightStyle.PINK), drawn)
    }

    @Test
    fun fourGreysOnBlackAndWhiteEInk() {
        io.github.zaryob.fumiha.core.ui.useLook(eInk = true, colour = false)
        val drawn = (0..3).map { index ->
            val mark = ReaderAnnotation(id = "m", target = TextTarget(page = 1, text = "a"), note = "", underline = false, colorIndex = index)
            (mark.epubStyle(color = true) as EpubHighlightStyle).tint
        }
        assertEquals(listOf(0xDD, 0xCC, 0xAA, 0x88).map { 0xFF000000.toInt() or (it shl 16) or (it shl 8) or it }, drawn)
    }
}
