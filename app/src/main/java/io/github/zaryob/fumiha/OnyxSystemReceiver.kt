package io.github.zaryob.fumiha

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.onyx.android.sdk.utils.BroadcastHelper
import com.onyx.android.sdk.utils.DeviceReceiver

/** Normalized system overlay/display events emitted by BOOX firmware. */
sealed interface OnyxSystemEvent {
    data class NotificationPanelChanged(val open: Boolean) : OnyxSystemEvent
    data class FloatMenuConflictChanged(val open: Boolean) : OnyxSystemEvent
    data object ScreenTurnedOn : OnyxSystemEvent
}

internal const val ONYX_FLOAT_BUTTON_STATUS_REQUEST = "onyx.action.REQUIRE_FLOAT_BUTTON_STATUS"

internal fun interpretOnyxBroadcast(
    action: String?,
    dialogType: String?,
    floatMenuOpen: Boolean,
): OnyxSystemEvent? = when (action) {
    DeviceReceiver.SYSTEM_UI_DIALOG_OPEN_ACTION ->
        if (dialogType == DeviceReceiver.DIALOG_TYPE_NOTIFICATION_PANEL) {
            OnyxSystemEvent.NotificationPanelChanged(open = true)
        } else {
            null
        }
    DeviceReceiver.SYSTEM_UI_DIALOG_CLOSE_ACTION ->
        if (dialogType == DeviceReceiver.DIALOG_TYPE_NOTIFICATION_PANEL) {
            OnyxSystemEvent.NotificationPanelChanged(open = false)
        } else {
            null
        }
    OnyxSystemReceiver.LEGACY_NOTIFICATION_PANEL_OPEN ->
        OnyxSystemEvent.NotificationPanelChanged(open = true)
    OnyxSystemReceiver.LEGACY_NOTIFICATION_PANEL_CLOSE ->
        OnyxSystemEvent.NotificationPanelChanged(open = false)
    BroadcastHelper.FLOAT_BUTTON_MENU_STATE_CHANGED_ACTION ->
        OnyxSystemEvent.FloatMenuConflictChanged(open = floatMenuOpen)
    Intent.ACTION_SCREEN_ON ->
        OnyxSystemEvent.ScreenTurnedOn
    else -> null
}

/**
 * Listens for BOOX system notification shade, system floating-button menu, and screen-on events
 * so Fumiha pauses raw hardware stylus rendering cleanly whenever system chrome overlaps the page.
 */
internal class OnyxSystemReceiver(
    private val onEvent: (OnyxSystemEvent) -> Unit,
) : BroadcastReceiver() {

    fun register(context: Context) {
        runCatching {
            val filter = IntentFilter().apply {
                addAction(DeviceReceiver.SYSTEM_UI_DIALOG_OPEN_ACTION)
                addAction(DeviceReceiver.SYSTEM_UI_DIALOG_CLOSE_ACTION)
                addAction(LEGACY_NOTIFICATION_PANEL_OPEN)
                addAction(LEGACY_NOTIFICATION_PANEL_CLOSE)
                addAction(BroadcastHelper.FLOAT_BUTTON_MENU_STATE_CHANGED_ACTION)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            BroadcastHelper.ensureRegisterReceiver(context, this, filter)
            context.sendBroadcast(Intent(ONYX_FLOAT_BUTTON_STATUS_REQUEST))
        }
    }

    fun unregister(context: Context) {
        runCatching { BroadcastHelper.ensureUnregisterReceiver(context, this) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val event = interpretOnyxBroadcast(
            action = intent.action,
            dialogType = intent.getStringExtra(DeviceReceiver.DIALOG_TYPE),
            floatMenuOpen = intent.getBooleanExtra(BroadcastHelper.FLOAT_BUTTON_MENU_STATE, false),
        ) ?: return
        onEvent(event)
    }

    companion object {
        const val LEGACY_NOTIFICATION_PANEL_OPEN = "com.android.systemui.NOTIFICAION_PANEL_OPEN_ACTION"
        const val LEGACY_NOTIFICATION_PANEL_CLOSE = "com.android.systemui.NOTIFICAION_PANEL_CLOSE_ACTION"
    }
}
