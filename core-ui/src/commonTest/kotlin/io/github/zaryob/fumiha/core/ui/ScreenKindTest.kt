package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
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
    fun aWindowIsAPhonesOrATabletsByItsSizeAlone() {
        for (window in listOf(phone, WindowLayout(widthDp = 914, heightDp = 411))) {
            assertTrue(isPhoneLayout(window))
            assertFalse(isTabletLayout(window))
        }
        for (window in listOf(tablet, WindowLayout(widthDp = 1240, heightDp = 930))) {
            assertTrue(isTabletLayout(window))
            assertFalse(isPhoneLayout(window))
        }
        assertFalse(isPhoneLayout(WindowLayout()), "not measured")
        assertFalse(isTabletLayout(WindowLayout()), "not measured")
    }

    @Test
    fun anOpenedPhoneIsNoTablet() {
        val fold = FoldLine(position = 400.dp, orientation = FoldOrientation.Vertical, separatesWindow = true)
        val opened = WindowLayout(widthDp = 800, heightDp = 900, fold = fold)
        assertTrue(isPhoneLayout(opened))
        assertFalse(isTabletLayout(opened))
    }

    @Test
    fun onlyBlackAndWhiteEInkDrawsNoColour() {
        assertTrue(lookFor(ScreenKind.Colour, night = false).colours)
        assertTrue(lookFor(ScreenKind.ColourEInk, night = false).colours)
        assertTrue(lookFor(ScreenKind.ColourEInk, night = true).colours)
        assertFalse(lookFor(ScreenKind.MonoEInk, night = false).colours)
        assertFalse(lookFor(ScreenKind.MonoEInk, night = true).colours)
    }

    @Test
    fun nothingCastsAShadowOnEInk() {
        for (kind in ScreenKind.entries) for (night in listOf(false, true)) {
            assertEquals(kind == ScreenKind.Colour, lookFor(kind, night).shadows, "$kind $night")
        }
    }

    @Test
    fun aColourScreenHasTheWhiteLookOrTheNightOne() {
        assertEquals(ClothLook, lookFor(ScreenKind.Colour, night = false))
        assertEquals(NightLook, lookFor(ScreenKind.Colour, night = true))
        assertEquals(ScreenKind.Colour, screenKind(eInk = false, colour = false))
    }

    @Test
    fun colourEInkKeepsTheClothsAndBlackAndWhiteTakesTheirGreys() {
        useLook(eInk = true, colour = true)
        assertEquals(ClothBrick, ClothBrick.onThisScreen())
        assertEquals(ClothTile, notebookCloth("#2E5E8E"))
        useLook(eInk = true, colour = false)
        assertEquals(greyFor(ClothBrick), ClothBrick.onThisScreen())
        assertEquals(greyFor(ClothTile), notebookCloth("#2E5E8E"))
        useLook(eInk = false)
        assertEquals(ClothTile, notebookCloth("#2E5E8E"))
    }

    @Test
    fun everyClothHasAGreyOfItsOwnThatWordsCanBeReadOn() {
        val greys = cloths.map(::greyFor)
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
    fun blackAndWhiteDrawsTrueGreysAndNoWarmCast() {
        for (look in listOf(EInkMonoLook, EInkMonoNightLook)) {
            for (colour in listOf(look.ink, look.paper, look.lift, look.tint, look.deep, look.secondary, look.tertiary, look.hairline, look.hairlineStrong)) {
                assertEquals(colour.red, colour.green, "$colour")
                assertEquals(colour.red, colour.blue, "$colour")
            }
        }
        // The colour e-ink's own warm paper is untouched.
        assertTrue(EInkClothLook.paper != EInkMonoLook.paper)
    }

    @Test
    fun eachGreyHighlightToneHasItsOwnBottomEdge() {
        val edges = (0..3).map(::greyHighlightEdge)
        assertEquals(4, edges.toSet().size)
        assertEquals(GreyHighlightEdge.THIN, greyHighlightEdge(0))
        assertEquals(GreyHighlightEdge.HEAVY, greyHighlightEdge(3))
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
        useLook(eInk = true, colour = true)
        assertEquals(ClothSea.color.copy(alpha = 0.28f), paleCloth(ClothSea.color))
    }

    @Test
    fun theFourHighlightsAreGreysOnlyWhereThereIsNoColour() {
        useLook(eInk = true, colour = false)
        assertTrue(highlightsInGrey)
        useLook(eInk = true, colour = true)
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

    @Test
    fun aTabletHasANightLookOfItsOwnAndOnEInkTheCommonOne() {
        assertEquals(TabletNightLook, lookFor(ScreenKind.Colour, night = true, tablet = true))
        assertEquals(ClothLook, lookFor(ScreenKind.Colour, night = false, tablet = true))
        for (kind in listOf(ScreenKind.ColourEInk, ScreenKind.MonoEInk))
            assertEquals(lookFor(kind, night = true), lookFor(kind, night = true, tablet = true))
    }

    @Test
    fun onATabletsNightPlanesEveryClothIsSeenAndWordsAreReadOnWhatIsChosen() {
        useLook(eInk = false)
        useNight(true, tablet = true)
        fun near(expected: Color, actual: Color) {
            for ((a, b) in listOf(expected.red to actual.red, expected.green to actual.green, expected.blue to actual.blue)) assertEquals(a, b, 0.02f)
        }
        near(Color(0xFF5CC3CD), nightLine(ClothSea.color))
        near(Color(0xFF14434A), paleCloth(nightLine(ClothSea.color)))
        for (cloth in cloths) {
            val line = nightLine(cloth.color)
            assertTrue(contrast(line, TabletNightLook.paper) >= 3.5f, "$cloth")
            assertTrue(contrast(paleCloth(line), TabletNightLook.ink) >= 7f, "$cloth")
        }
    }
}
