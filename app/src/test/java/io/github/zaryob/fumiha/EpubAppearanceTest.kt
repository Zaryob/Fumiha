package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily as ReadiumFontFamily

class EpubAppearanceTest {
    @Test fun epubAppearanceMapsExtendedAndCustomFonts() {
        val base = initialCatalogState()
        assertEquals(ReadiumFontFamily("Newsreader"), epubPreferences(base.update("r.f.family" to "newsreader")).fontFamily)
        assertEquals(ReadiumFontFamily("Bookerly"), epubPreferences(base.update("r.f.family" to "bookerly")).fontFamily)
        assertEquals(ReadiumFontFamily.ACCESSIBLE_DFA, epubPreferences(base.update("r.f.family" to "accessible_dfa")).fontFamily)
        assertEquals(ReadiumFontFamily.IA_WRITER_DUOSPACE, epubPreferences(base.update("r.f.family" to "ia_duospace")).fontFamily)
        assertEquals(
            ReadiumFontFamily("EB Garamond"),
            epubPreferences(base.update("r.f.family" to "custom", "r.f.customName" to "EB Garamond")).fontFamily,
        )
        assertEquals(
            ReadiumFontFamily.SERIF,
            epubPreferences(base.update("r.f.family" to "custom", "r.f.customName" to "")).fontFamily,
        )
    }

    @Test fun automaticEpubColumnsFollowTheBookViewsOrientation() {
        val auto = initialCatalogState().update("r.a.cols" to "auto")
        assertEquals(ColumnCount.ONE, epubPreferences(auto, landscape = false).columnCount)
        assertEquals(ColumnCount.TWO, epubPreferences(auto, landscape = true).columnCount)
        assertEquals(ColumnCount.TWO, epubPreferences(auto.update("r.a.cols" to "2"), landscape = false).columnCount)
        assertEquals(ColumnCount.ONE, epubPreferences(auto.update("r.a.cols" to "1"), landscape = true).columnCount)
    }
}
