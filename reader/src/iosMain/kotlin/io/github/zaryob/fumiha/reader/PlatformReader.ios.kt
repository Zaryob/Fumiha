package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.ink.CommonSoftwareInk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.core.ui.InnerBackHandler
import io.github.zaryob.fumiha.core.ui.InnerPage
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_columns_auto_one_page
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSRelativeDateTimeFormatter
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIDevice
import platform.posix.memcpy

internal actual val readerSleepTimer: Boolean = true

internal actual val holdsFlowingScreen: Boolean = false

@Composable
internal actual fun deviceStatusText(): String {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        UIDevice.currentDevice.batteryMonitoringEnabled = true
        while (true) {
            delay(30_000L)
            tick++
        }
    }
    val time = remember(tick) {
        val formatter = NSDateFormatter().apply {
            dateStyle = NSDateFormatterNoStyle
            timeStyle = NSDateFormatterShortStyle
        }
        formatter.stringFromDate(NSDate())
    }
    val level = UIDevice.currentDevice.batteryLevel
    val battery = if (level >= 0f) (level * 100f).roundToInt().coerceIn(0, 100) else null
    return battery?.let { "$time · ${percent(it)}" } ?: time
}

@Composable
internal actual fun epubAutoColumnsLabel(): String =
    stringResource(Res.string.reader_columns_auto_one_page)

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun rememberReaderPreviewFont(
    assetPath: String?,
    customFilePath: String?,
): FontFamily? {
    val path = customFilePath?.takeIf { it.isNotEmpty() } ?: return null
    return remember(path) {
        runCatching {
            val data = NSData.dataWithContentsOfFile(path) ?: return@runCatching null
            val len = data.length.toInt()
            if (len <= 0 || data.bytes == null) return@runCatching null
            val bytes = ByteArray(len)
            bytes.usePinned { pinned ->
                memcpy(pinned.addressOf(0), data.bytes, data.length)
            }
            FontFamily(Font(identity = path, data = bytes))
        }.getOrNull()
    }
}

@Composable
internal actual fun usesSoftwareSampleStroke(tool: String): Boolean = CommonSoftwareInk.draws(tool)

internal actual fun DrawScope.drawSoftwareSampleStroke(
    tool: String,
    packed: FloatArray,
    strokeWidth: Float,
    color: Color,
): Boolean = CommonSoftwareInk.draw(this, tool, packed, strokeWidth, color)


actual fun currentUptimeMillis(): Long = (NSProcessInfo.processInfo.systemUptime * 1000.0).toLong()

actual fun currentEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual class PlatformLock actual constructor() {
    internal val lock = NSRecursiveLock()
}

actual fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T {
    lock.lock.lock()
    return try {
        block()
    } finally {
        lock.lock.unlock()
    }
}

actual fun currentCalendarDate(): CalendarDate {
    val comps = NSCalendar.currentCalendar.components(
        NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay,
        fromDate = NSDate(),
    )
    return CalendarDate(comps.year.toInt(), comps.month.toInt(), comps.day.toInt())
}

actual fun currentFirstDayOfWeekIso(): Int {
    val apple = NSCalendar.currentCalendar.firstWeekday.toInt()
    return if (apple == 1) 7 else (apple - 1).coerceIn(1, 7)
}

actual fun formatRelativeDayTime(epochMillis: Long): String {
    val date = NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)
    val calendar = NSCalendar.currentCalendar
    if (calendar.isDateInToday(date) || calendar.isDateInYesterday(date)) {
        return NSDateFormatter().apply {
            doesRelativeDateFormatting = true
            dateStyle = NSDateFormatterMediumStyle
            timeStyle = NSDateFormatterNoStyle
        }.stringFromDate(date)
    }
    return NSRelativeDateTimeFormatter().localizedStringForDate(date, relativeToDate = NSDate())
}

internal actual val flowUprightTwoColumnsMinDp: Int? = null

internal actual val flowAutoSetsTwoColumns: Boolean = false

internal actual val pdfReflows: Boolean = false

internal actual val sharesBookFile: Boolean = false

@Composable
internal actual fun windowHeightPx(): Int = LocalWindowInfo.current.containerSize.height

@Composable
internal actual fun PlatformBackHandler(showsBeneath: Boolean, overPage: Boolean, onBack: () -> Unit) =
    InnerBackHandler(InnerPage(over = overPage, showsBeneath = showsBeneath), onBack)

@Composable
internal actual fun NotebookPopup(
    alignment: Alignment,
    offset: IntOffset,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
        content = content,
    )
}
