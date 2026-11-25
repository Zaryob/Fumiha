package io.github.zaryob.fumiha

import android.content.Intent
import com.onyx.android.sdk.api.device.epd.UpdateOption
import com.onyx.android.sdk.pen.TouchHelper
import com.onyx.android.sdk.utils.BroadcastHelper
import com.onyx.android.sdk.utils.DeviceReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun palmLockDisableRegionPreservesFloatingToolbarExcludes() {
        val canvas = BooxRect(0, 0, 1872, 1404)
        val toolbar = BooxRect(1780, 240, 1852, 920)

        val (disable, excludes) = computeDisableAndExcludeBounds(canvas, listOf(toolbar))

        assertEquals(listOf(canvas), disable)
        assertEquals(listOf(toolbar), excludes)
    }

    @Test fun mapsAllPenToolsAndRefreshPresetsToOnyxSdkConstants() {
        assertEquals(TouchHelper.STROKE_STYLE_FOUNTAIN, OnyxPenTool.FOUNTAIN.toTouchHelperStyle())
        assertEquals(TouchHelper.STROKE_STYLE_PENCIL, OnyxPenTool.PENCIL.toTouchHelperStyle())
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
}
