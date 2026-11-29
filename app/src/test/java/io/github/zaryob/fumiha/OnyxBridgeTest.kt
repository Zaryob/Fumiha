package io.github.zaryob.fumiha

import android.content.Intent
import com.onyx.android.sdk.api.device.epd.UpdateOption
import com.onyx.android.sdk.api.device.epd.UpdateMode
import com.onyx.android.sdk.pen.TouchHelper
import com.onyx.android.sdk.utils.BroadcastHelper
import com.onyx.android.sdk.utils.DeviceReceiver
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.inkWidthFactor
import io.github.zaryob.fumiha.engine.normalizeInkPressure
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.engine.recordsInkTilt
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.InkProjection
import io.github.zaryob.fumiha.prototype.data.findErasedStrokeIndices
import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily as ReadiumFontFamily

class OnyxBridgeTest {
    @Test fun clipsExcludeRegionsToSurfaceBoundsForToolbarAndSheetOverlays() {
        val canvas = BooxRect(0, 0, 1404, 1872)
        val floatingBar = BooxRect(300, 120, 1100, 204)
        val offscreen = BooxRect(-40, -40, 0, 0)
        val partialSheet = BooxRect(-20, 1400, 1500, 1950)

        val (limit, excludes) = computeStylusLimitAndExcludes(
            surfaceBounds = canvas,
            floatingOverlays = listOf(floatingBar, offscreen, partialSheet, floatingBar),
        )

        assertEquals(canvas, limit)
        assertEquals(
            listOf(
                BooxRect(300, 120, 1100, 204),
                BooxRect(0, 1400, 1404, 1872),
            ),
            excludes,
        )
    }

    @Test fun limitsRawDrawingToTheVisiblePageAndKeepsItsToolbarInteractive() {
        val surface = BooxRect(0, 0, 100, 180)
        val paper = BooxRect(10, -40, 90, 140)
        val bar = BooxRect(0, 120, 100, 150)
        val footer = BooxRect(0, 150, 100, 180)
        val (bounds, excludes) = computeStylusLimitAndExcludes(surface, listOf(bar, footer), paper)
        assertEquals(BooxRect(10, 0, 90, 140), bounds)
        assertEquals(listOf(BooxRect(10, 120, 90, 140)), excludes)
        assertTrue(!computeStylusLimitAndExcludes(surface, emptyList(), footer.copy(left = 110)).first.isValid)
    }

    @Test fun mapsPressureAndKeepsLegacyInkReadable() {
        val paper = InkProjection(20f, -80f, 200f, 400f)
        val projected = projectOnyxSample(120f, 20f, normalizeInkPressure(512f, 4096f), paper)
        assertEquals(500f, projected.x, .001f)
        assertEquals(333.25f, projected.y, .001f)
        assertEquals(.125f, projected.pressure ?: 0f, .001f)
        assertNull(normalizeInkPressure(1f, 0f))
        assertEquals(listOf(InkSample(5f, 8f), InkSample(10f, 20f, .125f)),
            parseInkSamples("5,8 " + encodeInkSamples(listOf(InkSample(10f, 20f, projected.pressure)))))
        assertTrue(inkWidthFactor(.125f) < inkWidthFactor(.875f))
    }

    @Test fun aPencilStrokeKeepsThePensTiltThroughASave() {
        val paper = InkProjection(0f, 0f, 1000f, 1333f)
        val tilted = projectOnyxSample(100f, 200f, .5f, paper, 30 to -12)
        val restored = parseInkSamples(encodeInkSamples(listOf(tilted, InkSample(5f, 6f, null, 4, 7))))
        assertEquals(InkSample(100f, 200f, .5f, 30, -12), restored[0])
        // A sample with tilt but no pressure keeps its tilt and stays without pressure.
        assertEquals(InkSample(5f, 6f, null, 4, 7), restored[1])
        // Strokes saved before tilt was kept still read as they did.
        assertEquals(listOf(InkSample(1f, 2f, .3f)), parseInkSamples("1,2,300"))
        assertTrue(recordsInkTilt("pencil"))
        assertTrue(recordsInkTilt("charcoal"))
        assertTrue(!recordsInkTilt("ballpoint"))
    }

    @Test fun theCalligraphyNibsAreTheDevicesSquarePenAtItsTwoAngles() {
        // The device's square pen; the right hand's nib at -135 degrees, thick going down to the right.
        assertEquals(TouchHelper.STROKE_STYLE_SQUARE_PEN, OnyxPenTool.fromToolId("calligraphy").toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_SQUARE_PEN, OnyxPenTool.fromToolId("calligraphyLeft").toTouchHelperStyle())
        assertEquals(-135f, calligraphyNibAngle("calligraphy"))
        assertEquals(-45f, calligraphyNibAngle("calligraphyLeft"))
        // Redrawn on the app's canvas, which lies mirrored against the panel, the nib turns the other way.
        assertEquals(135f, calligraphyRedrawAngle("calligraphy"))
        assertEquals(45f, calligraphyRedrawAngle("calligraphyLeft"))
        // The engine draws the square pen twice as wide as it is given.
        assertEquals(64.6875f, calligraphyRedrawWidth(32.34375f))
        // A 0.5 mm nib on the device: 31.8 px wide, ratio 5.9; the ratio stays within 1 and 10.
        assertEquals(5.9f, calligraphyNibRatio(31.7923f), 0.01f)
        assertEquals(10f, calligraphyNibRatio(200f))
        assertEquals(1f, calligraphyNibRatio(2f))
        assertTrue(OnyxPenTool.fromToolId("calligraphy").usesRawPreview)
        assertTrue(io.github.zaryob.fumiha.engine.recordsInkPressure("calligraphyLeft"))
    }

    @Test fun usesRegalForTextAndGrayscaleForIllustrations() {
        assertEquals(UpdateMode.REGAL, readerUpdateMode("regal", textPage = true))
        assertEquals(UpdateMode.GU, readerUpdateMode("regal", textPage = false))
        assertEquals(UpdateMode.GU, readerUpdateMode("normal", textPage = true))
        assertEquals(UpdateMode.DU, readerUpdateMode("fast", textPage = false))
    }

    @Test fun palmLockDisableRegionPreservesFloatingToolbarExcludes() {
        val canvas = BooxRect(0, 0, 1872, 1404)
        val toolbar = BooxRect(1780, 240, 1852, 920)

        val (disable, excludes) = computeDisableAndExcludeBounds(canvas, listOf(toolbar))

        assertEquals(listOf(canvas), disable)
        assertEquals(listOf(toolbar), excludes)
    }

    @Test fun mapsAllPenToolsAndRefreshPresetsToOnyxSdkConstants() {
        assertEquals(TouchHelper.STROKE_STYLE_FOUNTAIN, OnyxPenTool.FOUNTAIN.toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_CHARCOAL_V2, OnyxPenTool.PENCIL.toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_NEO_BRUSH, OnyxPenTool.BRUSH.toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_MARKER, OnyxPenTool.MARKER.toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_CHARCOAL, OnyxPenTool.CHARCOAL.toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_DASH, OnyxPenTool.LASSO.toTouchHelperStyle())

        assertEquals(UpdateOption.NORMAL, BooxRefreshPreset.NORMAL.toUpdateOption())
        assertEquals(UpdateOption.REGAL, BooxRefreshPreset.REGAL.toUpdateOption())
        assertEquals(UpdateOption.FAST_X, BooxRefreshPreset.FAST_X.toUpdateOption())
    }

    @Test fun interpretsSystemNotificationAndFloatMenuBroadcastsSafely() {
        val openShade = interpretOnyxBroadcast(
            action = DeviceReceiver.SYSTEM_UI_DIALOG_OPEN_ACTION,
            dialogType = DeviceReceiver.DIALOG_TYPE_NOTIFICATION_PANEL,
            floatMenuOpen = false,
        )
        assertEquals(OnyxSystemEvent.NotificationPanelChanged(true), openShade)

        val otherDialog = interpretOnyxBroadcast(
            action = DeviceReceiver.SYSTEM_UI_DIALOG_OPEN_ACTION,
            dialogType = "volume_dialog",
            floatMenuOpen = false,
        )
        assertNull(otherDialog)

        val floatMenu = interpretOnyxBroadcast(
            action = BroadcastHelper.FLOAT_BUTTON_MENU_STATE_CHANGED_ACTION,
            dialogType = null,
            floatMenuOpen = true,
        )
        assertEquals(OnyxSystemEvent.FloatMenuConflictChanged(true), floatMenu)

        val screenOn = interpretOnyxBroadcast(
            action = Intent.ACTION_SCREEN_ON,
            dialogType = null,
            floatMenuOpen = false,
        )
        assertTrue(screenOn is OnyxSystemEvent.ScreenTurnedOn)
    }

    @Test fun geometricEraserOnlyMatchesIntersectedStrokes() {
        val strokes = listOf(
            DemoStroke(3f, "#1E1D1B", "50,50 250,50"),
            DemoStroke(3f, "#2E5E8E", "600,800 700,900"),
        )
        val erased = findErasedStrokeIndices(strokes, listOf(140f to 55f, 160f to 48f), radius = 24f)
        assertEquals(setOf(0), erased)
    }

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
