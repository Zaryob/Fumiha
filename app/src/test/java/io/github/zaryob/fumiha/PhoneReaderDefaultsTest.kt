package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.state.PHONE_MARGIN_DEFAULT

import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.shared.ExperimentalReadiumApi

@OptIn(ExperimentalReadiumApi::class)
class PhoneReaderDefaultsTest {
    @Test fun phoneDefaultsUseNarrowerMarginsWhileTabletsKeep56() {
        val phone = epubAppearanceDefaults(phone = true)
        val tablet = epubAppearanceDefaults(phone = false)
        assertEquals(PHONE_MARGIN_DEFAULT, phone["r.f.margin"])
        assertEquals(TABLET_MARGIN_DEFAULT, tablet["r.f.margin"])
        assertEquals(24.0, PHONE_MARGIN_DEFAULT, 0.001)
        assertEquals(56.0, TABLET_MARGIN_DEFAULT, 0.001)
        assertEquals(tablet, epubAppearanceDefaults)

        val phonePrefs = epubPreferences(initialCatalogState().update("r.f.margin" to phone["r.f.margin"]))
        assertEquals(24.0 / 56.0, phonePrefs.pageMargins ?: 0.0, 0.001)
    }

    @Test fun phonesStaySingleColumnInLandscapeWhileTabletsSplitIntoTwo() {
        // 360x800 dp phone rotated to landscape: width 800dp >= 700dp, but smallestScreenWidthDp is 360.
        assertFalse(shouldUseTwoColumns(widthPx = 2400, heightPx = 1080, density = 3f, smallestScreenWidthDp = 360))
        // 800dp tablet in landscape: splits into two columns.
        assertTrue(shouldUseTwoColumns(widthPx = 2560, heightPx = 1600, density = 2f, smallestScreenWidthDp = 800))
        // 800dp tablet in portrait: stays single column.
        assertFalse(shouldUseTwoColumns(widthPx = 1600, heightPx = 2560, density = 2f, smallestScreenWidthDp = 800))

        val base = initialCatalogState()
        assertEquals(ColumnCount.ONE, epubPreferences(base, landscape = false).columnCount)
        assertEquals(ColumnCount.TWO, epubPreferences(base, landscape = true).columnCount)
        assertEquals(ColumnCount.TWO, epubPreferences(base.update("r.a.cols" to "2"), landscape = false).columnCount)
    }

    @Test fun penStartOpensPenBarAndClosesMenu() {
        val started = initialCatalogState()
            .update("r.menu" to true, "r.panel" to "more", "r.quick" to false, "r.pen.on" to false)
            .reduce("penStart")
        assertTrue(started.b("r.pen.on"))
        assertTrue(started.penExpanded())
        assertFalse(started.b("r.menu"))
        assertFalse(started.b("r.quickOpen"))
    }
}
