package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import io.github.zaryob.fumiha.engine.CalendarDate
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * How far a bar along the bottom edge keeps its words from that edge, so that a phone's round
 * corners cut none of them. Nothing on a screen with square corners.
 */
@Composable
expect fun roundCornerRoom(): Dp

@Composable
expect fun screenWidthDp(): Int

@Composable
expect fun screenHeightDp(): Int

@Composable
expect fun smallestScreenWidthDp(): Int

@Composable
expect fun uppercaseLocalized(text: String): String

expect fun localizedNameComparator(): Comparator<String>

@Composable
expect fun currentDecimalSeparator(): Char

/** A percentage in the app's language. */
@Composable
expect fun percent(value: Int): String

/** A planner page's date, as the screen's language writes it. */
@Composable
expect fun formatDatedTemplateDate(date: CalendarDate): String

@Composable
expect fun formatDatedTemplateFullDate(date: CalendarDate): String

@Composable
expect fun formatDatedTemplateWeekday(date: CalendarDate): String

@Composable
expect fun PaperTemplateBackdrop(template: String, surfaceColor: Color, modifier: Modifier, tileUnitPx: Float? = null)

expect fun prototypeBodyTextStyle(): TextStyle

expect fun logWarning(message: String)

fun formatOneDecimal(value: Double): String {
    if (!value.isFinite()) return "0.0"
    val tenths = (value * 10.0).roundToLong()
    val sign = if (tenths < 0L) "-" else ""
    val absTenths = abs(tenths)
    return "$sign${absTenths / 10L}.${absTenths % 10L}"
}

/**
 * Called first in a window of its own: on e-ink it takes off the darkening the system lays over
 * everything behind the window. A whole panel would be drawn twice for it, and the window stands in a frame there.
 */
@Composable
expect fun UndimmedOnEInk()
