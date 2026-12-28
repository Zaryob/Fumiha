package io.github.zaryob.fumiha.core.ui

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.RoundedCorner
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.toLocalDate
import java.text.Collator
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

val LocalCustomTemplateBitmap: ProvidableCompositionLocal<(String) -> Bitmap?> =
    staticCompositionLocalOf { { null } }

/** A percentage written the way [locale] writes it: "%40" in Turkish, "40%" in English and Japanese. */
fun percentText(value: Int, locale: Locale): String =
    NumberFormat.getPercentInstance(locale).format(value / 100.0)

@Composable
actual fun roundCornerRoom(): Dp {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0.dp
    val view = LocalView.current
    val screen = LocalConfiguration.current
    val radius = remember(view, screen) {
        view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
    }
    // Where the arc is deepest it takes this much of its radius from both edges.
    return with(LocalDensity.current) { (radius * .3f).toDp() }.coerceAtMost(16.dp)
}

// The window layout is the one source for width decisions; the configuration answers only until a
// platform root has measured the hosting window (previews, isolated tests).
@Composable
actual fun screenWidthDp(): Int {
    val window = LocalWindowLayout.current
    return if (window.isSpecified) window.widthDp else LocalConfiguration.current.screenWidthDp
}

@Composable
actual fun screenHeightDp(): Int {
    val window = LocalWindowLayout.current
    return if (window.isSpecified) window.heightDp else LocalConfiguration.current.screenHeightDp
}

@Composable
actual fun smallestScreenWidthDp(): Int {
    val window = LocalWindowLayout.current
    return if (window.isSpecified) window.smallestWidthDp else LocalConfiguration.current.smallestScreenWidthDp
}

@Composable
actual fun uppercaseLocalized(text: String): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    return text.uppercase(locale)
}

actual fun localizedNameComparator(): Comparator<String> {
    val collator = Collator.getInstance(Locale.forLanguageTag("tr"))
    return Comparator { a, b -> collator.compare(a, b) }
}

@Composable
actual fun currentDecimalSeparator(): Char {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { DecimalFormatSymbols.getInstance(locale).decimalSeparator }
}

@Composable
actual fun percent(value: Int): String = percentText(value, LocalConfiguration.current.locales[0])

/** The words printed on papers, read from the screen's language. */
@Composable
fun rememberTemplateWords(): TemplateWords {
    val fiveW = stringArrayResource(R.array.paper_words_five_w)
    val academic = stringArrayResource(R.array.paper_words_academic)
    val todo = stringResource(R.string.paper_words_todo)
    val notes = stringResource(R.string.paper_words_notes)
    val locale = LocalConfiguration.current.locales[0]
    return remember(fiveW.contentToString(), academic.contentToString(), todo, notes, locale) {
        TemplateWords(fiveW = fiveW.toList(), academic = academic.toList(), todo = todo, notes = notes, locale = locale)
    }
}

/** The paper of a notebook's pages for a file, with its words in the language of [resources]. */
fun paperPrinter(resources: android.content.res.Resources): PaperPrinter {
    val words = TemplateWords(
        fiveW = resources.getStringArray(R.array.paper_words_five_w).toList(),
        academic = resources.getStringArray(R.array.paper_words_academic).toList(),
        todo = resources.getString(R.string.paper_words_todo),
        notes = resources.getString(R.string.paper_words_notes),
        locale = resources.configuration.locales[0] ?: Locale.getDefault(),
    )
    return PaperPrinter { template, image, tileUnitPx ->
        drawIntoCanvas {
            drawPaperTemplate(it.nativeCanvas, size.width, size.height, template, image?.asAndroidBitmap(), lightLook.lift.toArgb(), tileUnitPx, words)
        }
    }
}

@Composable
actual fun formatDatedTemplateDate(date: CalendarDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(date, locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date.toLocalDate())
    }
}

@Composable
actual fun formatDatedTemplateFullDate(date: CalendarDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(date, locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date.toLocalDate())
    }
}

@Composable
actual fun formatDatedTemplateWeekday(date: CalendarDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(date, locale) {
        date.toLocalDate().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale)
    }
}

@Composable
actual fun PaperTemplateBackdrop(template: String, surfaceColor: Color, modifier: Modifier, tileUnitPx: Float?) {
    val bmp = if (isCustomTemplateId(template)) {
        LocalCustomTemplateImageBitmap.current(template)?.asAndroidBitmap()
            ?: LocalCustomTemplateBitmap.current(template)
    } else null
    val words = rememberTemplateWords()
    Canvas(modifier) {
        drawIntoCanvas {
            // Off the page shape, one page unit is half a dp: dots 24dp apart whatever the pad's size.
            drawPaperTemplate(it.nativeCanvas, size.width, size.height, template, bmp, surfaceColor.toArgb(), tileUnitPx ?: 0.5.dp.toPx(), words)
        }
    }
}

actual fun prototypeBodyTextStyle(): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

actual fun logWarning(message: String) {
    Log.w("Fumiha", message)
}

/** Android's own "Remove animations" sets the animator scale to nought. */
@Composable
actual fun systemReducesMotion(): Boolean {
    val resolver = androidx.compose.ui.platform.LocalContext.current.contentResolver
    return remember(resolver) {
        android.provider.Settings.Global.getFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
actual fun UndimmedOnEInk() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    if (!castsShadow) SideEffect { window.setDimAmount(0f) }
}
