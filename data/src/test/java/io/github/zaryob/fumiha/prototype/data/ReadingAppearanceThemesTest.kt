package io.github.zaryob.fumiha.prototype.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingAppearanceThemesTest {

    @Test
    fun nightModeSyncsWithReadingBackground() {
        var state = initialCatalogState().update("screen" to "reader")
        assertFalse(state.isNightMode())
        assertEquals("doc", state.readingBackground())

        state = state.reduce("nightMode")
        assertTrue(state.isNightMode())
        assertEquals("night", state.readingBackground())

        state = state.reduce("set:r.bg:sepia")
        assertFalse(state.isNightMode())
        assertEquals("sepia", state.readingBackground())

        state = state.reduce("nightMode")
        assertTrue(state.isNightMode())
        assertEquals("night", state.readingBackground())
        state = state.reduce("nightMode")
        assertFalse(state.isNightMode())
        assertEquals("sepia", state.readingBackground())
    }

    @Test
    fun leavingNightThemeTurnsOffNightModeEvenAfterTypographyAdjustmentOrCustomThemeSwitch() {
        var state = initialCatalogState().update("screen" to "reader", "r.bg" to "sepia")

        // Enter Gece theme -> night mode ON.
        state = state.reduce("theme:Gece")
        assertTrue(state.isNightMode())
        assertEquals("night", state.readingBackground())

        // Simulate user tweaking font size while in Gece theme (which clears r.theme to "").
        state = state.update("r.theme" to "")
        // Now pick Kalın theme -> night mode MUST still turn off and restore sepia!
        state = state.reduce("theme:Kalın")
        assertFalse("Leaving Gece theme after font tweak must clear night mode", state.isNightMode())
        assertEquals("sepia", state.readingBackground())

        // Also verify Gece -> legacy custom theme (without saved r.bg) exits night mode cleanly.
        val legacyCustom = mapOf("r.f.size" to 22.0)
        state = state.update("r.customThemes.0.saved" to true, "r.customThemes.0.values" to legacyCustom)
            .reduce("theme:Gece")
        assertTrue(state.isNightMode())
        state = state.reduce("theme:custom:0")
        assertFalse("Switching from Gece to a light custom theme must exit night mode", state.isNightMode())
    }

    @Test
    fun customThemesSaveApplyRenameAndReset() {
        var state = initialCatalogState().update(
            "screen" to "reader",
            "r.f.size" to 24.0,
            "r.f.family" to "sans",
            "r.f.weight" to 700.0,
            "r.f.line" to 1.85,
            "r.f.margin" to 32.0,
            "r.bg" to "sepia",
        )

        state = state.reduce("themeSave:0")
        val saved = state.customTheme(0)
        assertTrue(saved.saved)
        assertEquals("custom:0", state.s("r.theme"))
        assertEquals(24.0, (saved.values["r.f.size"] as Number).toDouble(), 0.001)
        assertEquals("sepia", saved.values["r.bg"])

        state = state.reduce("themeRename:0:Akşam")
        assertEquals("Akşam", state.customTheme(0).name)

        state = state.reduce("theme:Varsayılan").reduce("set:r.bg:doc")
        assertEquals(19.0, state.n("r.f.size"), 0.001)
        assertEquals("doc", state.readingBackground())

        state = state.reduce("theme:custom:0")
        assertEquals("custom:0", state.s("r.theme"))
        assertEquals(24.0, state.n("r.f.size"), 0.001)
        assertEquals("sans", state.s("r.f.family"))
        assertEquals(700.0, state.n("r.f.weight"), 0.001)
        assertEquals("sepia", state.readingBackground())

        state = state.reduce("themeReset:0")
        assertFalse(state.customTheme(0).saved)
        assertEquals("Özel 1", state.customTheme(0).name)
        assertEquals("Varsayılan", state.s("r.theme"))
    }
}
