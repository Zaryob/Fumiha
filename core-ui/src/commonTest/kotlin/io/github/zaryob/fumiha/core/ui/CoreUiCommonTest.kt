package io.github.zaryob.fumiha.core.ui

import io.github.zaryob.fumiha.engine.BuiltInPaperTemplateIds
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.CalendarDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoreUiCommonTest {
    @Test
    fun parsesPaperInkColorsAndFallsBackOnInvalidHex() {
        assertEquals(Ink, parsePaperInkColor("", Ink))
        assertEquals(Ink, parsePaperInkColor("not-a-color", Ink))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF112233), parsePaperInkColor("#123"))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF1E1D1B), parsePaperInkColor("#1E1D1B"))
        assertEquals(androidx.compose.ui.graphics.Color(0x661E1D1B), parsePaperInkColor("#661E1D1B"))
    }

    @Test
    fun templateCatalogMatchesEngineIds() {
        assertEquals(33, BuiltInPaperTemplateCatalog.size)
        assertEquals(BuiltInPaperTemplateIds, BuiltInPaperTemplateCatalog.map { it.id }.toSet() - COVER_NONE_ID)
        // Built-in papers are named from the string resources; a paper of the reader's own has no such name.
        assertEquals(true, paperTemplateLabelRes("dot") != null)
        assertEquals(null, paperTemplateLabelRes("custom:1"))
    }

    @Test
    fun calendarDateWeekdayAndTiledGapScalingWorkAcrossTargets() {
        // 2026-12-17 is a Thursday (4); 2026-12-19 is Saturday (6); 2026-12-20 is Sunday (7).
        assertEquals(4, CalendarDate(2026, 12, 17).dayOfWeekIso())
        assertEquals(6, CalendarDate(2026, 12, 19).dayOfWeekIso())
        assertEquals(7, CalendarDate(2026, 12, 20).dayOfWeekIso())

        // Tiled steps obey explicit tileUnitPx (off-page scale) and fall back to width / 1000f.
        assertEquals(20f, tiledPaperGapPx("isometric", width = 600f, tileUnitPx = 0.5f))
        assertEquals(15f, tiledPaperGapPx("hexagon", width = 600f, tileUnitPx = 0.5f))
        assertEquals(48f, tiledPaperGapPx("dot", width = 1000f, tileUnitPx = null))
        assertNull(tiledPaperGapPx("cornell", width = 1000f, tileUnitPx = 0.5f))
        assertNull(tiledPaperGapPx("week@2026-12-14", width = 1000f, tileUnitPx = 0.5f))
    }

    @Test
    fun stripTextScaleClampsToRequestedCeiling() {
        assertEquals(13f, stripScaledSp(13, fontScale = 1.0f))
        assertEquals(13f, stripScaledSp(13, fontScale = 1.2f))
        assertEquals(13f * (1.2f / 1.5f), stripScaledSp(13, fontScale = 1.5f), 0.001f)
        assertEquals(13f * (1.35f / 1.5f), stripScaledSp(13, fontScale = 1.5f, maxScale = 1.35f), 0.001f)
    }
}
