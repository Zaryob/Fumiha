package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How the sentence read aloud is marked, as the kind of screen decides. */
class SpokenMarkTest {
    private fun contrast(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + 0.05f) / (min(a.luminance(), b.luminance()) + 0.05f)

    /** [top] laid over [bottom], as a page shows the two. */
    private fun over(top: Color, bottom: Color) = Color(
        red = top.red * top.alpha + bottom.red * (1 - top.alpha),
        green = top.green * top.alpha + bottom.green * (1 - top.alpha),
        blue = top.blue * top.alpha + bottom.blue * (1 - top.alpha),
    )

    @Test
    fun aBlackAndWhiteScreenKeepsTheLine() {
        assertEquals(SpokenMark.Line, spokenMark(ScreenKind.MonoEInk))
    }

    @Test
    fun aColourScreenWashesTheWords() {
        assertEquals(SpokenMark.Wash, spokenMark(ScreenKind.Colour))
        assertEquals(SpokenMark.Wash, spokenMark(ScreenKind.ColourEInk))
    }

    @Test
    fun theWashIsLightOnALightPageAndLetsThePageShowThrough() {
        val wash = spokenWash(night = false)
        assertTrue(wash.luminance() > 0.8f)
        assertTrue(wash.alpha in 0.4f..0.8f)
        assertTrue(contrast(over(wash, Color.White), Color.Black) >= 7f)
    }

    @Test
    fun theWashStaysDarkOnANightPage() {
        val wash = spokenWash(night = true)
        assertTrue(wash.luminance() < 0.1f)
        val page = Color(0xFF121212)
        for (look in listOf(NightLook, TabletNightLook, EInkNightLook, EInkMonoNightLook)) {
            assertTrue(contrast(over(wash, page), look.ink) >= 4.5f, "$look")
        }
    }

    @Test
    fun aPageTakesTheWashAsAHexColour() {
        assertEquals("#FFF1C98C", spokenWashHex(night = false))
        assertEquals("#4A3D1F8C", spokenWashHex(night = true))
    }
}
