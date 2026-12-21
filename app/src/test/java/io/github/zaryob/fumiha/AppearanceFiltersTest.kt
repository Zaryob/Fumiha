package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AppearanceFiltersTest {

    @Test
    fun epubThemeKeyMapsBackgroundsAndDoesNotSplitPerBookBgFromGlobalNight() {
        assertFalse("r.bg must stay global with r.night instead of per-book", "r.bg" in epubAppearanceDefaults)
        val base = initialCatalogState()
        assertNull(epubThemeKey(base))
        assertEquals("dark", epubThemeKey(base.reduce("nightMode")))
        assertEquals("sepia", epubThemeKey(base.reduce("set:r.bg:sepia")))
        assertEquals("light", epubThemeKey(base.reduce("set:r.bg:light")))
        assertNull(epubThemeKey(base.reduce("set:r.bg:doc")))
    }
}
