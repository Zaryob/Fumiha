package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSBundle
import platform.Foundation.NSCalendar
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterFullStyle
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterPercentStyle
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.currentLocale
import platform.Foundation.decimalSeparator
import platform.Foundation.localizedStandardCompare
import platform.Foundation.localizedUppercaseString
import platform.UIKit.UIScreen

@Composable
actual fun roundCornerRoom(): Dp = 0.dp

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun screenWidthDp(): Int {
    // The hosting window first (Stage Manager, Split View), never the display.
    val window = LocalWindowLayout.current
    if (window.isSpecified) return window.widthDp
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val density = LocalDensity.current.density
    if (containerWidthPx > 0 && density > 0f) {
        return (containerWidthPx / density).roundToInt()
    }
    return UIScreen.mainScreen.bounds.useContents { size.width.roundToInt() }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun screenHeightDp(): Int {
    val window = LocalWindowLayout.current
    if (window.isSpecified) return window.heightDp
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current.density
    if (containerHeightPx > 0 && density > 0f) {
        return (containerHeightPx / density).roundToInt()
    }
    return UIScreen.mainScreen.bounds.useContents { size.height.roundToInt() }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun smallestScreenWidthDp(): Int {
    val window = LocalWindowLayout.current
    if (window.isSpecified) return window.smallestWidthDp
    return UIScreen.mainScreen.bounds.useContents {
        min(size.width, size.height).roundToInt()
    }
}

@OptIn(BetaInteropApi::class)
@Composable
actual fun uppercaseLocalized(text: String): String =
    NSString.create(string = text).localizedUppercaseString

@OptIn(BetaInteropApi::class)
actual fun localizedNameComparator(): Comparator<String> = Comparator { a, b ->
    NSString.create(string = a).localizedStandardCompare(b).toInt()
}

@Composable
actual fun currentDecimalSeparator(): Char = remember {
    NSLocale.currentLocale.decimalSeparator.firstOrNull() ?: '.'
}

@Composable
actual fun percent(value: Int): String = remember(value) {
    val formatter = NSNumberFormatter().apply {
        numberStyle = NSNumberFormatterPercentStyle
        maximumFractionDigits = 0u
        // The language the app is shown in, as on Android, not the region: English with a Turkish
        // region read "%7" beside English words.
        val language = NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String ?: "en"
        locale = NSLocale(localeIdentifier = language)
    }
    formatter.stringFromNumber(NSNumber(double = value / 100.0)) ?: "$value%"
}

@Composable
actual fun formatDatedTemplateDate(date: CalendarDate): String = remember(date) {
    val components = NSDateComponents().apply {
        year = date.year.toLong()
        month = date.month.toLong()
        day = date.day.toLong()
    }
    val nsDate = NSCalendar.currentCalendar.dateFromComponents(components)
    if (nsDate != null) {
        NSDateFormatter().apply {
            dateStyle = NSDateFormatterMediumStyle
            timeStyle = NSDateFormatterNoStyle
        }.stringFromDate(nsDate)
    } else {
        date.toString()
    }
}

@Composable
actual fun formatDatedTemplateFullDate(date: CalendarDate): String = remember(date) {
    val components = NSDateComponents().apply {
        year = date.year.toLong()
        month = date.month.toLong()
        day = date.day.toLong()
    }
    val nsDate = NSCalendar.currentCalendar.dateFromComponents(components)
    if (nsDate != null) {
        NSDateFormatter().apply {
            dateStyle = NSDateFormatterFullStyle
            timeStyle = NSDateFormatterNoStyle
        }.stringFromDate(nsDate)
    } else {
        date.toString()
    }
}

@Composable
actual fun formatDatedTemplateWeekday(date: CalendarDate): String = remember(date) {
    val components = NSDateComponents().apply {
        year = date.year.toLong()
        month = date.month.toLong()
        day = date.day.toLong()
    }
    val nsDate = NSCalendar.currentCalendar.dateFromComponents(components)
    if (nsDate != null) {
        NSDateFormatter().apply {
            dateFormat = "EEEE"
        }.stringFromDate(nsDate)
    } else {
        ""
    }
}

@Composable
actual fun PaperTemplateBackdrop(template: String, surfaceColor: Color, modifier: Modifier, tileUnitPx: Float?) {
    val customBmp = if (isCustomTemplateId(template)) LocalCustomTemplateImageBitmap.current(template) else null
    val words = rememberCommonTemplateWords(template)
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        if (customBmp != null && customBmp.width > 0 && customBmp.height > 0 && size.width > 0f && size.height > 0f) {
            drawRect(surfaceColor)
            val bw = customBmp.width.toFloat()
            val bh = customBmp.height.toFloat()
            val fit = min(size.width / bw, size.height / bh)
            val dstW = (bw * fit).roundToInt().coerceAtLeast(1)
            val dstH = (bh * fit).roundToInt().coerceAtLeast(1)
            val left = ((size.width - dstW) / 2f).roundToInt()
            val top = ((size.height - dstH) / 2f).roundToInt()
            drawImage(
                image = customBmp,
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(dstW, dstH),
            )
            return@Canvas
        }
        drawPaperTemplateCompose(
            templateId = template,
            surfaceColor = surfaceColor,
            tileUnitPx = tileUnitPx ?: 0.5.dp.toPx(),
            words = words,
            textMeasurer = textMeasurer,
        )
    }
}

actual fun prototypeBodyTextStyle(): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
)

actual fun logWarning(message: String) {
    println("WARN Fumiha: $message")
}

@Composable
actual fun systemReducesMotion(): Boolean = platform.UIKit.UIAccessibilityIsReduceMotionEnabled()
