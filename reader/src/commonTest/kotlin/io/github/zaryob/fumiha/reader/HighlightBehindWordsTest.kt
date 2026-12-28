package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.zaryob.fumiha.core.ui.ClothLook
import io.github.zaryob.fumiha.core.ui.EInkClothLook
import io.github.zaryob.fumiha.core.ui.EInkMonoLook
import io.github.zaryob.fumiha.core.ui.EInkNightLook
import io.github.zaryob.fumiha.core.ui.HighlightGreys
import io.github.zaryob.fumiha.core.ui.HighlightNightGreys
import io.github.zaryob.fumiha.core.ui.NightLook
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The words of a mark in the list of notes can be read on what lies behind them, on every ground. */
class HighlightBehindWordsTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun aLightListHasTheHighlightsAsTheyAre() {
        for (look in listOf(ClothLook, EInkClothLook)) {
            assertEquals(highlightColors.map { it.second }, highlightColors.indices.map { highlightBehindWords(it, true, look, grey = false) })
            assertEquals(look.deep, highlightBehindWords(-1, true, look, grey = false))
            assertEquals(look.deep, highlightBehindWords(0, false, look, grey = false))
        }
        assertEquals(HighlightGreys, HighlightGreys.indices.map { highlightBehindWords(it, false, EInkMonoLook, grey = true) })
    }

    @Test
    fun theWordsAreReadableOnADarkList() {
        for (look in listOf(NightLook, EInkNightLook)) for (index in -1..3) for (colour in listOf(true, false)) {
            val behind = highlightBehindWords(index, colour, look, grey = false)
            assertTrue(contrast(look.ink, behind) > 4.3f, "$index $colour ${contrast(look.ink, behind)}")
        }
        assertEquals(HighlightNightGreys, HighlightNightGreys.indices.map { highlightBehindWords(it, false, EInkNightLook, grey = true) })
        HighlightNightGreys.forEach { assertTrue(contrast(EInkNightLook.ink, it) > 4.5f) }
    }

    @Test
    fun aDarkListTellsTheFourHighlightsApart() {
        val shown = highlightColors.indices.map { highlightBehindWords(it, true, NightLook, grey = false) }
        for (a in shown.indices) for (b in 0 until a) {
            val apart = abs(shown[a].red - shown[b].red) + abs(shown[a].green - shown[b].green) + abs(shown[a].blue - shown[b].blue)
            assertTrue(apart > 0.3f, "$a $b $apart")
        }
    }
}
