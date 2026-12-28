package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThinWaysTest {
    private val ink = Color(0xFF15171C)
    private val upright = WindowLayout(widthDp = 360, heightDp = 800)

    @Test
    fun onlyAnUprightPhoneThatIsNotEInkHasTheThinForm() {
        assertTrue(isThinWays(upright, ScreenKind.Colour))
        assertTrue(isThinWays(WindowLayout(widthDp = 320, heightDp = 640), ScreenKind.Colour))
        assertFalse(isThinWays(upright, ScreenKind.ColourEInk))
        assertFalse(isThinWays(upright, ScreenKind.MonoEInk))
        assertFalse(isThinWays(WindowLayout(widthDp = 800, heightDp = 360), ScreenKind.Colour))
        assertFalse(isThinWays(WindowLayout(widthDp = 992, heightDp = 1323), ScreenKind.Colour))
        assertFalse(isThinWays(WindowLayout(), ScreenKind.Colour))
    }

    @Test
    fun theWaysAreInTheBooksDarkShadeWhereItCanBeRead() {
        for (cloth in listOf(ClothSea, ClothTile, ClothNight, ClothBrick, ClothPine, ClothPlum, ClothCoal))
            assertEquals(cloth.deep, wayColour(cloth, Color.White, ink))
        assertEquals(ink, wayColour(ClothSaffron, Color.White, ink))
        assertEquals(ink, wayColour(null, Color.White, ink))
    }

    @Test
    fun onANightPageTheWaysAreAsLightAsItsWords() {
        val pale = Color(0xFFE0E0E0)
        for (cloth in listOf(ClothSea, ClothSaffron)) assertEquals(pale, wayColour(cloth, Color(0xFF121212), pale))
    }

    @Test
    fun theWaysStandSideBySideWhileTheirWordsFit() {
        assertFalse(waysStack(340f, 120f, 220f))
        assertTrue(waysStack(339f, 120f, 220f))
    }

    @Test
    fun aPileShowsNoMoreThanThreeCovers() {
        assertEquals(0.dp, coverPileWidth(0, 17.dp, 5.dp))
        assertEquals(17.dp, coverPileWidth(1, 17.dp, 5.dp))
        assertEquals(41.dp, coverPileWidth(3, 17.dp, 5.dp))
        assertEquals(41.dp, coverPileWidth(9, 17.dp, 5.dp))
    }
}
