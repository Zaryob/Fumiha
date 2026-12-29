package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmptyStateTest {
    @Test
    fun theCloudsHeapsAreRoundAboutAPointAtTheirRadius() {
        val from = Offset(60f, 54f)
        val to = Offset(144f, 62f)
        val middle = arcMiddle(from, to, 44f)
        assertEquals(44f, (from - middle).getDistance(), 0.1f)
        assertEquals(44f, (to - middle).getDistance(), 0.1f)
        // The heap rises over the line between its ends, so its middle lies under it.
        assertTrue(middle.y > (from.y + to.y) / 2)
    }

    @Test
    fun aDarkClothIsLightenedOnANightPageOnly() {
        val night = Color(0xFF121212)
        assertEquals(ClothNight.color, pictureColour(ClothNight.color, Color.White))
        assertTrue(pictureColour(ClothNight.color, night).luminance() > ClothNight.color.luminance())
    }
}
