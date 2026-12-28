package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.resources.Res
import io.github.zaryob.fumiha.core.ui.resources.paper_words_academic
import io.github.zaryob.fumiha.core.ui.resources.paper_words_five_w
import io.github.zaryob.fumiha.core.ui.resources.paper_words_notes
import io.github.zaryob.fumiha.core.ui.resources.paper_words_todo
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getStringArray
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
// The pages stand clear of the round corners as they are laid out; on a phone on its side only the
// home bar is left to stand clear of.
actual fun roundCornerRoom(): Dp = LocalScreenEdges.current.foot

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

private fun NSDateFormatter.write(date: CalendarDate): String? {
    val components = NSDateComponents().apply {
        year = date.year.toLong()
        month = date.month.toLong()
        day = date.day.toLong()
    }
    return NSCalendar.currentCalendar.dateFromComponents(components)?.let(::stringFromDate)
}

private fun mediumDate(date: CalendarDate): String = NSDateFormatter().apply {
    dateStyle = NSDateFormatterMediumStyle
    timeStyle = NSDateFormatterNoStyle
}.write(date) ?: date.toString()

private fun fullDate(date: CalendarDate): String = NSDateFormatter().apply {
    dateStyle = NSDateFormatterFullStyle
    timeStyle = NSDateFormatterNoStyle
}.write(date) ?: date.toString()

private fun weekday(date: CalendarDate): String = NSDateFormatter().apply { dateFormat = "EEEE" }.write(date).orEmpty()

@Composable
actual fun formatDatedTemplateDate(date: CalendarDate): String = remember(date) { mediumDate(date) }

@Composable
actual fun formatDatedTemplateFullDate(date: CalendarDate): String = remember(date) { fullDate(date) }

@Composable
actual fun formatDatedTemplateWeekday(date: CalendarDate): String = remember(date) { weekday(date) }

@Composable
actual fun PaperTemplateBackdrop(template: String, surfaceColor: Color, modifier: Modifier, tileUnitPx: Float?) {
    val customBmp = if (isCustomTemplateId(template)) LocalCustomTemplateImageBitmap.current(template) else null
    val words = rememberCommonTemplateWords(template)
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        drawBackdrop(template, customBmp, surfaceColor, tileUnitPx ?: 0.5.dp.toPx(), words, textMeasurer, ScreenText)
    }
}

private fun DrawScope.drawBackdrop(
    template: String,
    customBmp: ImageBitmap?,
    surfaceColor: Color,
    tileUnitPx: Float,
    words: CommonTemplateWords,
    textMeasurer: TextMeasurer,
    drawText: DrawText,
) {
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
        return
    }
    drawPaperTemplateCompose(
        templateId = template,
        surfaceColor = surfaceColor,
        tileUnitPx = tileUnitPx,
        words = words,
        textMeasurer = textMeasurer,
        drawText = drawText,
    )
}

/** The papers named in [templates] for a file, their words read once in the app's language. */
suspend fun paperPrinter(templates: Set<String>, textMeasurer: TextMeasurer, drawText: DrawText): PaperPrinter {
    val fiveW = getStringArray(Res.array.paper_words_five_w)
    val academic = getStringArray(Res.array.paper_words_academic)
    val todo = getString(Res.string.paper_words_todo)
    val notes = getString(Res.string.paper_words_notes)
    val plain = CommonTemplateWords(fiveW, academic, todo, notes)
    val dated = templates.mapNotNull { id -> datedTemplate(id)?.let { id to it } }.associate { (id, plan) ->
        id to when (plan.kind) {
            DatedPlanner.DAY -> plain.copy(dayTitle = fullDate(plan.start))
            DatedPlanner.WEEK -> plain.copy(
                weekTitle = "${mediumDate(plan.start)} – ${mediumDate(plan.start.plusDays(6))}",
                weekDayNames = (0L until 7L).map { weekday(plan.start.plusDays(it)) },
            )
        }
    }
    return PaperPrinter { template, image, tileUnitPx ->
        drawBackdrop(template, image, lightLook.lift, tileUnitPx, dated[template] ?: plain, textMeasurer, drawText)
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

// No iPhone or iPad has an e-ink screen.
@Composable
actual fun UndimmedOnEInk() = Unit
