package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSCalendar
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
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
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current.density
    if (containerHeightPx > 0 && density > 0f) {
        return (containerHeightPx / density).roundToInt()
    }
    return UIScreen.mainScreen.bounds.useContents { size.height.roundToInt() }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun smallestScreenWidthDp(): Int = UIScreen.mainScreen.bounds.useContents {
    min(size.width, size.height).roundToInt()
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
actual fun PaperTemplateBackdrop(template: String, surfaceColor: Color, modifier: Modifier, tileUnitPx: Float?) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val guideColor = Ink.copy(alpha = 0.24f)
        val strokeWidth = 1.dp.toPx()

        if (isCoverTemplateId(template)) {
            val inset = 12.dp.toPx()
            drawRect(
                color = Ink.copy(alpha = 0.45f),
                topLeft = Offset(inset, inset),
                size = Size((w - inset * 2f).coerceAtLeast(0f), (h - inset * 2f).coerceAtLeast(0f)),
                style = Stroke(width = strokeWidth),
            )
            return@Canvas
        }

        when (template) {
            "blank" -> Unit
            "dot", "dot-tight" -> {
                val spacing = (if (template == "dot-tight") 16.dp else 24.dp).toPx()
                val radius = 1.dp.toPx()
                var y = spacing
                while (y < h) {
                    var x = spacing
                    while (x < w) {
                        drawCircle(color = guideColor, radius = radius, center = Offset(x, y))
                        x += spacing
                    }
                    y += spacing
                }
            }
            "grid", "grid-small", "mm-paper" -> {
                val spacing = (if (template == "grid") 24.dp else 16.dp).toPx()
                var x = spacing
                while (x < w) {
                    drawLine(guideColor, Offset(x, 0f), Offset(x, h), strokeWidth)
                    x += spacing
                }
                var y = spacing
                while (y < h) {
                    drawLine(guideColor, Offset(0f, y), Offset(w, y), strokeWidth)
                    y += spacing
                }
            }
            "vertical" -> {
                val spacing = 24.dp.toPx()
                var x = spacing
                while (x < w) {
                    drawLine(guideColor, Offset(x, 0f), Offset(x, h), strokeWidth)
                    x += spacing
                }
            }
            "cornell" -> {
                val cueX = w * 0.28f
                val summaryY = h * 0.82f
                drawLine(Ink.copy(alpha = 0.4f), Offset(cueX, 0f), Offset(cueX, summaryY), strokeWidth)
                drawLine(Ink.copy(alpha = 0.4f), Offset(0f, summaryY), Offset(w, summaryY), strokeWidth)
                val spacing = 24.dp.toPx()
                var y = spacing
                while (y < summaryY) {
                    drawLine(guideColor, Offset(cueX, y), Offset(w, y), strokeWidth)
                    y += spacing
                }
            }
            else -> {
                val spacing = when (template) {
                    "ruled-wide" -> 30.dp.toPx()
                    "ruled-narrow" -> 18.dp.toPx()
                    else -> 24.dp.toPx()
                }
                var y = spacing
                while (y < h) {
                    drawLine(guideColor, Offset(0f, y), Offset(w, y), strokeWidth)
                    y += spacing
                }
            }
        }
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
