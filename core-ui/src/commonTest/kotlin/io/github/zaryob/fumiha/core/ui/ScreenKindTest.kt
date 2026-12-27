package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The three questions a screen asks before it draws, answered for each kind of screen. */
class ScreenKindTest {
    private val cloths = listOf(ClothSea, ClothTile, ClothSaffron, ClothNight, ClothBrick, ClothPine, ClothPlum, ClothCoal)
    private val phone = WindowLayout(widthDp = 411, heightDp = 914)
    private val tablet = WindowLayout(widthDp = 930, heightDp = 1240)

    @AfterTest
    fun backToTheStart() {
        useNight(false)
        useLook(eInk = true)
    }

    private fun contrast(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + 0.05f) / (min(a.luminance(), b.luminance()) + 0.05f)

    @Test
    fun aPhoneIsLaidOutAsOneOnEveryKindOfScreen() {
        for (kind in ScreenKind.entries) for (night in listOf(false, true)) {
            val look = lookFor(kind, cloth = true, night = night)
            assertTrue(isPhoneLayout(look, phone), "$kind")
            assertTrue(isPhoneLayout(look, WindowLayout(widthDp = 914, heightDp = 411)), "$kind on its side")
            assertFalse(isPhoneLayout(look, tablet), "$kind tablet")
            assertFalse(isPhoneLayout(look, WindowLayout()), "$kind not measured")
        }
    }

    @Test
    fun onlyBlackAndWhiteEInkDrawsNoColour() {
        assertTrue(lookFor(ScreenKind.Colour, cloth = true, night = false).colours)
        assertTrue(lookFor(ScreenKind.ColourEInk, cloth = true, night = false).colours)
        assertTrue(lookFor(ScreenKind.ColourEInk, cloth = true, night = true).colours)
        assertFalse(lookFor(ScreenKind.MonoEInk, cloth = true, night = false).colours)
        assertFalse(lookFor(ScreenKind.MonoEInk, cloth = true, night = true).colours)
    }

    @Test
    fun nothingCastsAShadowOrMovesOnEInk() {
        for (kind in ScreenKind.entries) for (cloth in listOf(false, true)) for (night in listOf(false, true)) {
            assertEquals(kind == ScreenKind.Colour, lookFor(kind, cloth, night).shadows, "$kind $cloth $night")
        }
    }

    @Test
    fun aColourScreenIsNotAskedWhatItsWindowWears() {
        assertEquals(ClothLook, lookFor(ScreenKind.Colour, cloth = false, night = false))
        assertEquals(NightLook, lookFor(ScreenKind.Colour, cloth = false, night = true))
        assertEquals(ScreenKind.Colour, screenKind(eInk = false, colour = false))
    }

    @Test
    fun anEInkTabletKeepsItsOwnLook() {
        for (kind in listOf(ScreenKind.ColourEInk, ScreenKind.MonoEInk)) for (night in listOf(false, true)) {
            assertEquals(EInkLook, lookFor(kind, cloth = false, night = night))
        }
    }

    @Test
    fun colourEInkKeepsTheClothsAndBlackAndWhiteTakesTheirGreys() {
        useLook(eInk = true, colour = true, cloth = true)
        assertEquals(ClothBrick, ClothBrick.onThisScreen())
        assertEquals(ClothTile, notebookCloth("#2E5E8E"))
        useLook(eInk = true, colour = false, cloth = true)
        assertEquals(greyFor(ClothBrick), ClothBrick.onThisScreen())
        assertEquals(greyFor(ClothTile), notebookCloth("#2E5E8E"))
        useLook(eInk = false)
        assertEquals(ClothTile, notebookCloth("#2E5E8E"))
    }

    @Test
    fun everyClothHasAGreyOfItsOwnThatWordsCanBeReadOn() {
        val greys = cloths.map(::greyFor)
        assertEquals(cloths.size, greys.map { it.color to it.weave }.toSet().size)
        assertEquals(cloths.size, greys.map { it.color }.toSet().size)
        for (grey in greys) {
            assertEquals(grey.color.red, grey.color.green)
            assertEquals(grey.color.red, grey.color.blue)
            assertTrue(contrast(grey.color, grey.words) >= 4.5f, "$grey")
            assertTrue(contrast(grey.deep, Color.White) >= 3f, "$grey")
        }
        // The words on a cloth are as light on its grey, so a button on it is written the same way.
        for (cloth in cloths) assertEquals(cloth.words, greyFor(cloth).words)
    }

    @Test
    fun anyOtherColourTakesTheGreyThatIsAsLight() {
        assertEquals(Color.White, greyFor(Color.White))
        assertEquals(Color.Black, greyFor(Color.Black))
        val brown = greyFor(Color(0x807A5236))
        assertEquals(brown.red, brown.blue)
        assertEquals(Color(0x807A5236).alpha, brown.alpha)
    }

    @Test
    fun rulesAndGreyWordsCanBeSeenOnEInk() {
        for (look in listOf(EInkClothLook, EInkMonoLook, EInkNightLook)) {
            assertTrue(contrast(look.paper, look.secondary) >= 7f)
            assertTrue(contrast(look.paper, look.tertiary) >= 4.5f)
            assertTrue(contrast(look.paper, look.hairline) >= 2.5f)
            assertTrue(contrast(look.paper, look.tint) >= 1.15f)
            assertEquals(1f, look.hairline.alpha)
        }
    }

    @Test
    fun whatIsChosenIsMarkedWithinSightOnColourEInk() {
        useLook(eInk = false)
        assertEquals(ClothSea.color.copy(alpha = 0.15f), paleCloth(ClothSea.color))
        useLook(eInk = true, colour = true, cloth = true)
        assertEquals(ClothSea.color.copy(alpha = 0.28f), paleCloth(ClothSea.color))
    }

    @Test
    fun theFourHighlightsAreGreysOnlyWhereThereIsNoColour() {
        useLook(eInk = true, colour = false)
        assertTrue(highlightsInGrey, "a tablet too")
        useLook(eInk = true, colour = false, cloth = true)
        assertTrue(highlightsInGrey)
        useLook(eInk = true, colour = true, cloth = true)
        assertFalse(highlightsInGrey)
        useLook(eInk = false, colour = false)
        assertFalse(highlightsInGrey)
    }

    @Test
    fun blackWordsAreReadOnEveryHighlightAndNoTwoAreAlike() {
        val levels = HighlightGreys.map { (it.red * 255f).toInt() }
        // One of the sixteen greys of the panel each, from the lightest to the darkest.
        assertTrue(levels.all { it % 17 == 0 }, "$levels")
        assertEquals(levels.sortedDescending(), levels)
        for (grey in HighlightGreys) {
            assertTrue(contrast(grey, Color.Black) >= 5.5f)
            assertTrue(contrast(grey, EInkMonoLook.ink) >= 4.5f)
        }
        for ((light, dark) in HighlightGreys.zipWithNext()) assertTrue(contrast(light, dark) >= 1.15f)
        assertTrue(contrast(HighlightGreys.first(), Color.White) >= 1.3f)
        for (grey in HighlightNightGreys) assertTrue(contrast(grey, EInkNightLook.ink) >= 4.5f)
        for ((light, dark) in HighlightNightGreys.zipWithNext()) assertTrue(contrast(light, dark) >= 1.2f)
    }

    @Test
    fun aVeilGivesAPageTheGreyOfTheHighlight() {
        for (index in 0..3) {
            val light = highlightVeil(index, night = false)
            assertEquals(HighlightGreys[index].red, 1f - light.alpha, 0.005f)
            assertEquals(HighlightNightGreys[index].red, highlightVeil(index, night = true).alpha, 0.005f)
        }
        assertEquals(HighlightGreys[0], highlightGrey(-1))
    }
}
