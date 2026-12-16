package io.github.zaryob.fumiha.prototype.ui

import io.github.zaryob.fumiha.engine.BuiltInPaperTemplateIds
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import kotlin.test.Test
import kotlin.test.assertEquals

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
        assertEquals(31, BuiltInPaperTemplateCatalog.size)
        assertEquals(BuiltInPaperTemplateIds, BuiltInPaperTemplateCatalog.map { it.id }.toSet() - COVER_NONE_ID)
        assertEquals("Noktalı 1", paperTemplateLabel("dot"))
        assertEquals("Özel Ad", paperTemplateLabel("custom:1") { "Özel Ad" })
        assertEquals("Özel Şablon", paperTemplateLabel("custom:1"))
    }
}
