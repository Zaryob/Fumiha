package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.state.touchZonePreset
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ZonesScreenTest {
    private val classic = touchZonePreset("classic", false)

    @Test fun aColumnThatDoesOneThingIsOneArea() {
        assertEquals(listOf(listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8)), zoneAreas(classic))
        assertEquals(setOf(3, 4, 5), zoneNameCells(classic))
    }

    @Test fun aChangedCornerHasItsOwnName() {
        val zones = classic.toMutableList().also { it[8] = "bm" }
        assertEquals(setOf(3, 4, 5, 8), zoneNameCells(zones))
    }

    @Test fun anAreaRoundACornerIsNamedOnceBesideTheMiddle() {
        assertEquals(setOf(3, 4, 5), zoneNameCells(touchZonePreset("one", false)))
        assertEquals(setOf(3, 4, 5), zoneNameCells(touchZonePreset("all", false)))
        assertEquals(setOf(3, 4, 5), zoneNameCells(touchZonePreset("all", true)))
    }

    @Test fun zonesThatOnlyTouchAtACornerAreApart() {
        val zones = listOf("bm", "menu", "menu", "menu", "bm", "menu", "menu", "menu", "menu")
        assertEquals(listOf(listOf(0), listOf(1, 2, 5, 8, 7, 6, 3).sorted(), listOf(4)), zoneAreas(zones))
        // The last of a row and the first of the next are not neighbours.
        assertEquals(9, zoneAreas(listOf("a", "b", "c", "c", "d", "e", "e", "f", "g")).size)
    }

    @Test fun aPhoneListsEveryActionWithASign() {
        assertEquals(zoneActions.keys, zoneSigns.keys)
        assertEquals("menu", zoneSigns.keys.first())
    }

    @Test fun theMapKeepsItsShapeAndFits() {
        val drawn = zoneMapSize(320.dp, 444.dp, 231f / 438f)
        assertEquals(444.dp, drawn.height)
        assertTrue(abs(drawn.width.value - 234.2f) < .1f)
        val wide = zoneMapSize(300.dp, 270.dp, 2f)
        assertEquals(300.dp, wide.width)
        assertEquals(150.dp, wide.height)
        // The smallest map an upright phone draws still leaves a finger's width to each zone.
        assertTrue((zoneMapSize(320.dp, 288.dp, 231f / 438f).width - 6.dp) / 3 >= 44.dp)
    }
}
