package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.ink.CommonSoftwareInk
import io.github.zaryob.fumiha.state.notebookInkColor
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a highlighter leaves on the page of a black-and-white e-ink screen. */
class HighlighterGreyTest {
    /** Yellow, blue, green and pink, as the pens keep them. */
    private val highlighters = listOf("#D4A017", "#2E5E8E", "#3D7051", "#B44B7D")

    /** One grey of an e-ink screen, which has sixteen. */
    private val step = 1f / 15f

    private fun mono(tool: String, hex: String, night: Boolean = false, colorScreen: Boolean = false) =
        strokeInkShown(tool, hex, colorScreen, night, mono = true)

    @Test fun eachHighlighterWritesInTheGreyOfItsMarkInThePenRow() {
        assertEquals(PenMarkGreys, highlighters.map { mono("marker", it) })
        assertEquals(PenMarkGreys, highlighters.map { penMarkColour("marker", it, Color.Black, grey = true) })
        // A panel without colours whose colour setting is on shows the same.
        assertEquals(PenMarkGreys, highlighters.map { mono("marker", it, colorScreen = true) })
    }

    @Test fun onAWhitePageTheyAreDifferentGreysOfTheScreen() {
        val veil = CommonSoftwareInk.MARKER_ALPHA
        val onPage = highlighters.map { mono("marker", it).red * veil + 1f - veil }
        onPage.zipWithNext { lighter, darker -> assertTrue(lighter - darker > step, "$onPage") }
        assertTrue(1f - onPage.first() > step)
    }

    @Test fun onANightPageTheyLightItUpDifferently() {
        val inks = highlighters.map { mono("marker", it, night = true) }
        val veil = DARK_PAPER_MARKER_OPACITY
        // What each adds to the page's own dark; all of them leave the page's light words readable.
        inks.map { it.red * veil }.zipWithNext { lighter, darker -> assertTrue(lighter - darker > 0.06f) }
        for (hex in highlighters) assertEquals(mono("marker", hex, night = true), mono("marker", inkForDarkPaper(hex), night = true))
    }

    @Test fun otherPensAndOtherColoursStayAsTheyWere() {
        for (night in listOf(false, true)) for (color in listOf(false, true)) {
            for (tool in listOf("", "pen", "brush", "ballpoint", "pencil", "charcoal", "calligraphy", "underline", "fill")) for (hex in highlighters + "#1E1D1B") {
                assertEquals(resolveDisplayInkColor(hex, color, night), strokeInkShown(tool, hex, color, night, mono = true), "$tool $hex")
            }
        }
        assertNull(highlighterGrey("pen", "#D4A017"))
    }

    @Test fun everyOtherHighlighterColourTakesTheGreyOfItsLightness() {
        val light = mono("marker", "#F2EFE9")
        val mid = mono("marker", "#B84336")
        val dark = mono("marker", "#1E1D1B")
        assertTrue(light.red > mid.red && mid.red > dark.red)
        // On the four fixed greys' scale, and never darker than the darkest of them.
        assertTrue(dark.red >= PenMarkGreys.last().red - 0.001f)
        assertTrue(light.red <= PenMarkGreys.first().red + 0.001f)
        for (hex in listOf("#F2EFE9", "#B84336", "#1E1D1B")) {
            val shown = mono("marker", hex)
            assertEquals(shown.red, shown.green)
            assertEquals(shown.green, shown.blue)
        }
        // By night the greys stay within the night list's range.
        for (hex in listOf("#F2EFE9", "#B84336", "#1E1D1B")) {
            val shown = mono("marker", hex, night = true)
            assertTrue(shown.red >= HighlighterNightGreys.last().red - 0.001f)
            assertTrue(shown.red <= HighlighterNightGreys.first().red + 0.001f)
        }
        // A colour that cannot be read keeps the old way.
        assertNull(highlighterGrey("marker", "not a colour"))
    }

    @Test fun aWarmInkIsAGreyOfTheScreenNotOfItsOwnWarmth() {
        for (hex in listOf("#1E1D1B", "#8C867C", "#F2EFE9", "#555555")) {
            for (night in listOf(false, true)) {
                val shown = resolveDisplayInkColor(hex, colorScreen = false, nightMode = night)
                assertEquals(shown.red, shown.green, "$hex $night")
                assertEquals(shown.green, shown.blue, "$hex $night")
            }
        }
        // A colour the panel cannot name takes the screen's ink, which is a grey of its own.
        assertEquals(Ink, resolveDisplayInkColor("#B84336", colorScreen = false, nightMode = false))
        assertEquals(swatch("#8C867C"), resolveDisplayInkColor("#8C867C", colorScreen = true, nightMode = false))
    }

    @Test fun aScreenWithColoursShowsTheirOwn() {
        for (hex in highlighters) for (night in listOf(false, true)) {
            assertEquals(swatch(hex), strokeInkShown("marker", hex, colorScreen = true, nightMode = night, mono = false))
        }
    }

    @Test fun aNotebooksHighlighterHasTheSameGreysAsSeeThroughAsItWas() {
        for (hex in highlighters) {
            val kept = notebookInkColor("marker", hex)
            val shown = notebookInkShown(kept, colorScreen = false, dark = false, mono = true)
            assertEquals(mono("marker", hex), shown.copy(alpha = 1f))
            assertTrue(abs(shown.alpha - 0x66 / 255f) < 0.01f)
            assertEquals(shown, notebookLiveInk("marker", hex, colorScreen = false, dark = false, mono = true))
            val dark = notebookLiveInk("marker", hex, colorScreen = false, dark = true, mono = true)
            assertEquals(mono("marker", hex, night = true), dark.copy(alpha = 1f))
            assertTrue(abs(dark.alpha - DARK_PAPER_MARKER_OPACITY) < 0.01f)
            // Another pen of the same colour keeps it.
            assertEquals(notebookInkShown(hex, colorScreen = false, dark = false), notebookInkShown(hex, colorScreen = false, dark = false, mono = true))
        }
    }
}
