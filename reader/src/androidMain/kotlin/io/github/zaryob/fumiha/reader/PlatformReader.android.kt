package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.ink.SoftwareInk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import io.github.zaryob.fumiha.core.ui.LocalBackSwipe
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.toCalendarDate
import io.github.zaryob.fumiha.core.ui.percentText
import java.io.File
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

internal actual val readerSleepTimer: Boolean = true

internal actual val holdsFlowingScreen: Boolean = true

@Composable
internal actual fun deviceStatusText(): String {
    val context = LocalContext.current
    var battery by remember { mutableStateOf<Int?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(context) {
        fun level(intent: Intent?): Int? {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            return if (level >= 0 && scale > 0) level * 100 / scale else null
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(received: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) battery = level(intent) ?: battery
                now = System.currentTimeMillis()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        battery = level(context.registerReceiver(receiver, filter)) ?: battery
        onDispose { context.unregisterReceiver(receiver) }
    }
    val time = remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) }
    val locale = LocalConfiguration.current.locales[0]
    return battery?.let { "$time · ${percentText(it, locale)}" } ?: time
}

@Composable
internal actual fun epubAutoColumnsLabel(): String = "Otomatik"

@Composable
internal actual fun rememberReaderPreviewFont(
    assetPath: String?,
    customFilePath: String?,
): FontFamily? {
    val context = LocalContext.current
    return remember(context, assetPath, customFilePath) {
        when {
            !assetPath.isNullOrEmpty() -> runCatching {
                FontFamily(Typeface.createFromAsset(context.assets, assetPath))
            }.getOrNull()
            !customFilePath.isNullOrEmpty() -> runCatching {
                val file = File(customFilePath)
                if (file.isFile) FontFamily(Typeface.createFromFile(file)) else null
            }.getOrNull()
            else -> null
        }
    }
}

@Composable
internal actual fun usesSoftwareSampleStroke(tool: String): Boolean =
    LocalNativeStrokeRenderer.current == null && SoftwareInk.draws(tool)

internal actual fun DrawScope.drawSoftwareSampleStroke(
    tool: String,
    packed: FloatArray,
    strokeWidth: Float,
    color: Color,
): Boolean {
    var drawn = false
    drawIntoCanvas { drawn = SoftwareInk.draw(it.nativeCanvas, tool, packed, strokeWidth, color.toArgb()) }
    return drawn
}


actual fun currentUptimeMillis(): Long = SystemClock.uptimeMillis()

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual class PlatformLock actual constructor()

actual fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T = synchronized(lock, block)

actual fun currentCalendarDate(): CalendarDate = LocalDate.now().toCalendarDate()

actual fun currentFirstDayOfWeekIso(): Int = WeekFields.of(Locale.getDefault()).firstDayOfWeek.value

actual fun formatRelativeDayTime(epochMillis: Long): String = DateUtils.getRelativeTimeSpanString(
    epochMillis,
    System.currentTimeMillis(),
    DateUtils.DAY_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE,
).toString()

// The book view's own style sheet sets two columns from 60em on, which is this many dp.
internal actual val flowUprightTwoColumnsMinDp: Int? = 960

internal actual val flowAutoSetsTwoColumns: Boolean = true

internal actual val pdfReflows: Boolean = true

internal actual val sharesBookFile: Boolean = true

@Composable
internal actual fun windowHeightPx(): Int = LocalView.current.rootView.height

@Composable
internal actual fun PlatformBackHandler(showsBeneath: Boolean, overPage: Boolean, onBack: () -> Unit) {
    SwipeBackHandler(swipe = LocalBackSwipe.current.takeIf { showsBeneath }, onBack = onBack)
}

/**
 * A menu over the notebook, in a window of its own. Android shows the bars it hides whenever such
 * a window takes the focus, over the page and the notebook's own bottom row; the menu asks for
 * them hidden as the notebook's window under it does.
 */
@Composable
internal actual fun NotebookPopup(
    alignment: Alignment,
    offset: IntOffset,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val host = LocalView.current
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        val menu = LocalView.current
        DisposableEffect(menu) {
            hideBarsAsUnder(host, menu.rootView)
            onDispose {}
        }
        content()
    }
}

private fun hideBarsAsUnder(host: View, menu: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val shown = host.rootWindowInsets?.isVisible(WindowInsets.Type.systemBars()) ?: true
        if (shown) return
        menu.windowInsetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    } else {
        @Suppress("DEPRECATION")
        menu.systemUiVisibility = host.rootView.systemUiVisibility
    }
}
