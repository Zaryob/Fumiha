package io.github.zaryob.fumiha.state

import kotlin.test.assertEquals
import kotlin.test.Test

class TouchZonesTest {
    @Test fun aPageMarkedFromEndToEndIsStillTurnedAtItsSides() {
        assertEquals(true, markTapIsPages(0.05f, 0.04f, 0.96f, toolsOpen = false))
        assertEquals(true, markTapIsPages(0.95f, 0.04f, 0.96f, toolsOpen = false))
        assertEquals(false, markTapIsPages(0.5f, 0.04f, 0.96f, toolsOpen = false))
        // A marked word at the head of a line opens where it stands.
        assertEquals(false, markTapIsPages(0.08f, 0.04f, 0.15f, toolsOpen = false))
        assertEquals(false, markTapIsPages(0.93f, 0.88f, 0.96f, toolsOpen = false))
        // With its tools open, a second tap in the middle is the menu's.
        assertEquals(true, markTapIsPages(0.5f, 0.04f, 0.96f, toolsOpen = true))
    }

    @Test fun eachPresetMirrorsEveryRow() {
        for (preset in listOf("classic", "one", "all")) {
            val right = touchZonePreset(preset, leftHand = false)
            val left = touchZonePreset(preset, leftHand = true)
            for (row in 0..2) for (column in 0..2) {
                val y = (row + 0.5f) / 3f
                val x = (column + 0.5f) / 3f
                assertEquals(right[touchZoneIndex(1f - x, y)], left[touchZoneIndex(x, y)])
            }
        }
    }

    @Test fun customMappingMirrorsAndRestores() {
        val custom = listOf("prev", "menu", "next", "bm", "none", "fplus", "refresh", "prevch", "nextch")
        val mirrored = touchZonePreset("custom", leftHand = true, custom)
        assertEquals(listOf("next", "menu", "prev", "fplus", "none", "bm", "nextch", "prevch", "refresh"), mirrored)
        assertEquals(custom, mirrorTouchZones(mirrored))
    }

    @Test fun aLayoutOfOnesOwnStartsAtTheOneItsPictureShows() {
        val own = initialCatalogState().reduce("set:zp:all").reduce("set:zp:custom")
        assertEquals(touchZoneExample(false), own.strings("zones"))
        // Chosen again, or with the other hand, it stays the reader's.
        val changed = own.reduce("zsel:0").reduce("zset:refresh")
        assertEquals("refresh", changed.reduce("set:zp:custom").strings("zones")[0])
        assertEquals("refresh", changed.reduce("set:hand:left").strings("zones")[2])
    }

    @Test fun rightToLeftBookTurnsForwardOnTheLeft() {
        val book = initialCatalogState().update("r.rtl" to true)
        assertEquals("next", book.readerZones()[touchZoneIndex(0.1f, 0.5f)])
        assertEquals("prev", book.readerZones()[touchZoneIndex(0.9f, 0.5f)])
        assertEquals(initialCatalogState().strings("zones"), initialCatalogState().readerZones())
    }

    @Test fun leftHandKeepsForwardOnTheLeftInRightToLeftBook() {
        val leftHand = initialCatalogState().reduce("set:hand:left")
        assertEquals("next", leftHand.readerZones()[touchZoneIndex(0.1f, 0.5f)])
        assertEquals(leftHand.readerZones(), leftHand.update("r.rtl" to true).readerZones())
    }

    @Test fun screenEdgesAreInTheOutermostZones() {
        assertEquals(0, touchZoneIndex(0f, 0f))
        assertEquals(2, touchZoneIndex(1f, 0f))
        assertEquals(6, touchZoneIndex(0f, 1f))
        assertEquals(8, touchZoneIndex(1f, 1f))
    }
}
