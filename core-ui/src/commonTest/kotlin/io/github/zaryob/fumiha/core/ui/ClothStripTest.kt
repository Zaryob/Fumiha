package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClothStripTest {
    @Test fun byDayTheBandHasTheColoursOfItsCover() {
        val strip = clothStrip(ClothBrick, "waves", sewn = true, night = false)
        assertEquals(ClothBrick.color, strip.cloth)
        assertEquals(ClothBrick.deep, strip.edge)
        assertEquals(Color.White, strip.stitch)
    }

    @Test fun aLightClothIsSewnInInk() {
        assertEquals(ClothLook.ink, clothStrip(ClothSaffron, "plain", sewn = true, night = false).stitch)
    }

    @Test fun aBooksBandHasNoStitches() {
        assertNull(clothStrip(ClothSea, "waves", sewn = false, night = false).stitch)
    }

    @Test fun byNightTheClothIsLighterAndTheThreadDimmer() {
        val strip = clothStrip(ClothBrick, "waves", sewn = true, night = true)
        near(Color(0xFFBB5244), strip.cloth)
        near(Color(0xFF8F3327), strip.edge)
        assertEquals(Color(0xFFE3E5EA), strip.stitch)
    }

    private fun near(wanted: Color, got: Color) {
        val apart = maxOf(abs(wanted.red - got.red), abs(wanted.green - got.green), abs(wanted.blue - got.blue))
        assertTrue(apart <= 1.6f / 255f, "$wanted $got")
    }
}
