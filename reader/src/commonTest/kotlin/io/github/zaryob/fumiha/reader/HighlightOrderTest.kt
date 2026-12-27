package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.ink.highlightMarkerColor
import kotlin.test.Test
import kotlin.test.assertEquals

/** A mark keeps its colour as a number. Everything that shows it must read the number the same way. */
class HighlightOrderTest {
    private val names = listOf("Sarı", "Mavi", "Yeşil", "Pembe")

    /** Which of the four a colour is, by the parts of light that are strong in it. */
    private fun nameOf(color: Color): String = when {
        color.blue > color.red && color.blue > color.green -> "Mavi"
        color.green > color.red && color.green > color.blue -> "Yeşil"
        color.blue > color.green -> "Pembe"
        else -> "Sarı"
    }

    @Test
    fun theMenuTheListAndAMarkOnThePageAgree() {
        assertEquals(names, highlightColors.map { it.first })
        assertEquals(names, highlightColors.map { nameOf(it.second) })
        assertEquals(names, SHARED_HIGHLIGHT_SWATCHES.map(::nameOf))
        assertEquals(names, names.indices.map { nameOf(parsePaperInkColor(highlightMarkerColor(true, it))) })
    }
}
