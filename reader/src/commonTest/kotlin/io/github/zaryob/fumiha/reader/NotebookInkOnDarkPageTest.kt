package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.zaryob.fumiha.core.ui.NightLook
import io.github.zaryob.fumiha.core.ui.greyFor
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.ink.CommonSoftwareInk
import io.github.zaryob.fumiha.ink.notebookInkColor
import io.github.zaryob.fumiha.ink.penPalette16
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What is written in a notebook can be seen on a dark page, and looks as it always has on a light one. */
class NotebookInkOnDarkPageTest {
    private val lightInk = Color(0xFFECEAE4)

    private fun contrastOnDark(ink: Color): Float = (ink.luminance() + 0.05f) / (NightLook.lift.luminance() + 0.05f)

    @Test
    fun blackAndNearlyBlackInkIsLightOnADarkPage() {
        for (hex in listOf("#1E1D1B", "#000", "#000000", "#15171C", "#222222", "#333333", "#0A0A40", "1e1d1b")) {
            assertEquals(lightInk, notebookInkShown(hex, colorScreen = true, dark = true), hex)
            // A black-and-white panel shows that light as its own grey.
            assertEquals(greyFor(lightInk), notebookInkShown(hex, colorScreen = false, dark = true), hex)
        }
    }

    @Test
    fun everyOtherColourOfThePensStaysAsItIs() {
        for ((hex, name) in penPalette16.drop(1)) {
            assertEquals(parsePaperInkColor(hex), notebookInkShown(hex, colorScreen = true, dark = true), name)
        }
    }

    @Test
    fun nothingAPenWritesIsLostOnADarkPage() {
        for ((hex, name) in penPalette16) for (colorScreen in listOf(true, false)) {
            assertTrue(contrastOnDark(notebookInkShown(hex, colorScreen, dark = true)) > 2f, name)
        }
    }

    @Test
    fun aLightPageShowsTheInkAsItIsKept() {
        for ((hex, name) in penPalette16.dropLast(1) + ("#661E1D1B" to "marker") + ("#222222" to "grey")) for (colorScreen in listOf(true, false)) {
            assertEquals(parsePaperInkColor(hex), notebookInkShown(hex, colorScreen, dark = false), name)
            for (tool in listOf("pen", "marker", "pencil")) {
                assertEquals(parsePaperInkColor(notebookInkColor(tool, hex)), notebookLiveInk(tool, hex, colorScreen, dark = false), "$name $tool")
            }
        }
    }

    @Test
    fun aSeeThroughStrokeStaysSeeThrough() {
        assertEquals(lightInk.copy(alpha = 0x66 / 255f), notebookInkShown("#661E1D1B", colorScreen = true, dark = true))
    }

    @Test
    fun aMarkerUnderThePenIsLaidOverADarkPageAndDoesNotDarkenIt() {
        val yellow = notebookLiveInk("marker", "#D4A017", colorScreen = true, dark = true)
        assertTrue(abs(yellow.alpha - DARK_PAPER_MARKER_OPACITY) < 0.01f)
        assertTrue(yellow.alpha < CommonSoftwareInk.MARKER_NIGHT_ALPHA)
        assertEquals(Color(0xFFD4A017), yellow.copy(alpha = 1f))
        assertEquals(lightInk, notebookLiveInk("pen", "#1E1D1B", colorScreen = true, dark = true))
    }
}
