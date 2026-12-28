package io.github.zaryob.fumiha.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.currentDecimalSeparator
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.prototypeBodyTextStyle
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.buttonGap
import io.github.zaryob.fumiha.core.ui.disabledAlpha
import io.github.zaryob.fumiha.core.ui.EInkSwitch
import io.github.zaryob.fumiha.core.ui.LeadsOn
import io.github.zaryob.fumiha.core.ui.LocalEInk
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Whether the settings, the profile, the statistics and the sync questions are drawn as a phone has
 * them. A tablet keeps its own.
 */
@Composable
internal fun phonePages(): Boolean = phoneLayout()

/** How low a row of a phone's page may be; the search's finds stand a little higher. */
internal val LocalPhoneRowHeight = compositionLocalOf { 58.dp }

/** The room on both sides of what is written on a phone's page. */
internal val PhoneSide = 20.dp

/** One piece of writing, with its size and the height of its line as the page asks for them. */
@Composable
internal fun PhoneText(
    text: String,
    size: Float,
    line: Float,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Ink,
    font: FontFamily = UiFont,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    spacing: Float = 0f,
) = BasicText(
    text, modifier,
    style = TextStyle(
        color = color, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFamily = font, textAlign = align,
        letterSpacing = spacing.sp, platformStyle = prototypeBodyTextStyle().platformStyle,
        // Every line is as high as it is asked to be, the first and the last too.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    ),
    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/**
 * The head of a phone's page: the way back, the page's name, and at its end what can be done there.
 * A name too long for the row is set a little smaller rather than cut.
 */
@Composable
internal fun PhoneHead(title: String, back: String? = "back", end: @Composable RowScope.() -> Unit = {}) {
    val label = tr("Geri")
    MirroredRow(
        Modifier.fillMaxWidth().height(60.dp).background(Paper).padding(start = if (back == null) PhoneSide else 6.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(buttonGap(6.dp)),
    ) {
        if (back != null) PhoneIconButton("back", label, back)
        BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val font = TitleFont
            val room = constraints.maxWidth
            // Large type is cut at 16 on some names; e-ink goes on down.
            val least = if (LocalEInk.current) 14f / density.fontScale.coerceAtLeast(1f) else 16f
            val size = remember(title, room, density, font, least) {
                val style = TextStyle(fontFamily = font, fontWeight = FontWeight.Black, letterSpacing = (-0.4).sp)
                generateSequence(24f) { it - 0.5f }.takeWhile { it > least }
                    .firstOrNull { measurer.measure(title, style.copy(fontSize = it.sp), maxLines = 1, density = density).size.width <= room } ?: least
            }
            PhoneText(title, size, 30f, Modifier.semantics { heading() }, FontWeight.Black, font = font, maxLines = 1, spacing = -0.4f)
        }
        end()
    }
}

/** A place to touch with only an icon in it, as large as a finger needs. */
@Composable
internal fun PhoneIconButton(icon: String, label: String, action: String, modifier: Modifier = Modifier, enabled: Boolean = true) = Box(
    modifier.size(48.dp).alpha(if (enabled) 1f else disabledAlpha(.35f)).semantics { contentDescription = label }.eInkAlone(disabled = !enabled).action(action, enabled = enabled),
    contentAlignment = Alignment.Center,
) { Icon(icon, Modifier.size(22.dp), Ink) }

/** A word at the end of a page's head that does something there. */
@Composable
internal fun PhoneHeadWord(label: String, action: String) = Box(
    Modifier.height(48.dp).eInkAlone().action(action).padding(horizontal = 12.dp), contentAlignment = Alignment.Center,
) { PhoneText(label, 15f, 18f, weight = FontWeight.Bold, maxLines = 1) }

/** The name over one part of a page, in the colour of the book being read. */
@Composable
internal fun PhonePart(label: String) = Box(
    Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = PhoneSide, end = PhoneSide, top = 14.dp, bottom = 4.dp),
    contentAlignment = Alignment.CenterStart,
) { PhoneText(label, 14f, 18f, Modifier.semantics { heading() }, FontWeight.ExtraBold, Accent) }

/**
 * One row of a phone's page, from edge to edge with a thin grey rule under it: what it is, a few
 * words on it, and at its end what it stands at or what is done with it.
 */
@Composable
internal fun PhoneRow(
    label: String,
    note: String = "",
    action: String? = null,
    icon: String? = null,
    value: String = "",
    arrow: Boolean = action != null,
    low: Dp = LocalPhoneRowHeight.current,
    chosen: Boolean = false,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val line = Accent
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = low)
            .then(if (chosen) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, Offset.Zero, Size(5.dp.toPx(), size.height)) } else Modifier)
            .bottomRule(1.dp, Hairline)
            .then(if (action != null) Modifier.semantics { if (chosen) selected = true }.action(action) else Modifier)
            .padding(horizontal = PhoneSide, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, Modifier.size(23.dp), Ink)
        PhoneRowWords(label, note, Modifier.weight(1f))
        if (value.isNotEmpty()) PhoneText(value, 15f, 18f, Modifier.widthIn(max = 170.dp), maxLines = 1)
        if (end != null) end() else if (arrow) LeadsOn { PhoneText("›", 18f, 18f, weight = FontWeight.Medium) }
    }
}

@Composable
private fun PhoneRowWords(label: String, note: String, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PhoneText(label, 16f, 21f, weight = FontWeight.SemiBold, maxLines = 2)
        if (note.isNotEmpty()) PhoneText(note, 13f, 18f, maxLines = 3)
    }

/** Something that is on or off: the whole row turns it, and its switch fills with the book's colour while it is on. */
@Composable
internal fun PhoneSwitchRow(label: String, path: String, on: Boolean, note: String = "", low: Dp = LocalPhoneRowHeight.current,
    /** What a touch does where it is more than keeping the switch's own setting. */
    action: String = "set:$path:${!on}",
) {
    val fill = if (on) Accent else InkTertiary
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = low).bottomRule(1.dp, Hairline).testTag("switch-$path")
            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(on) }
            .action(action, role = Role.Switch)
            .padding(horizontal = PhoneSide, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PhoneRowWords(label, note, Modifier.weight(1f))
        if (LocalEInk.current) EInkSwitch(on) else Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
            drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
            drawCircle(Color.White, 12.dp.toPx(), Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
        }
    }
}

/** [value] with as many decimals as [step] has, and the decimal mark of the reader's language. */
internal fun phoneStepText(value: Double, step: Double, separator: Char = '.'): String {
    val decimals = if (step >= 1.0) 0 else if (step >= 0.1) 1 else 2
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return if (decimals == 0) "$sign$scaled" else "$sign${scaled / scale}$separator${(scaled % scale).toString().padStart(decimals, '0')}"
}

/** A number between a step down and a step up. */
@Composable
internal fun PhoneStepRow(label: String, path: String, value: Double, min: Double, max: Double, step: Double, unit: String = "") {
    val now = value.coerceIn(min, max)
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PhoneText(label, 16f, 21f, Modifier.weight(1f), FontWeight.SemiBold, maxLines = 2)
        PhoneIconButton("minus", "$label −", "step:$path:${-step}:$min:$max", enabled = now > min + step / 2)
        PhoneText(phoneStepText(now, step, currentDecimalSeparator()) + unit, 17f, 18f,
            Modifier.widthIn(min = 44.dp), FontWeight.Bold, align = TextAlign.Center, maxLines = 1)
        PhoneIconButton("plus", "$label +", "step:$path:$step:$min:$max", enabled = now < max - step / 2)
    }
}

/** One of a few choices, on the grey plane they share; one that [opens] has more to choose from under it. */
internal class PhoneChoice(val label: String, val chosen: Boolean, val opens: Boolean = false, val onTouch: () -> Unit)

/** A question with its few answers under it, and under them what the answer changes. */
@Composable
internal fun PhoneChoiceBlock(label: String, note: String = "", content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 12.dp, bottom = 14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    if (label.isNotEmpty()) PhoneText(label, 16f, 18f, weight = FontWeight.SemiBold)
    content()
    if (note.isNotEmpty()) PhoneText(note, 13f, 18f)
}

/**
 * A few choices beside each other. They share the row evenly while every name fits its part; names
 * of very different lengths get as much as they need, and names too long for the row two lines.
 */
@Composable
internal fun PhoneChoices(choices: List<PhoneChoice>, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val line = Accent
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val font = UiFont
    val room = constraints.maxWidth.toFloat()
    val names = choices.map { it.label + if (it.opens) " ⌄" else "" }
    val (type, parts) = remember(names, room, density, font) {
        val pad = with(density) { 12.dp.toPx() }
        fun needs(size: Float) = names.map {
            measurer.measure(it, TextStyle(fontSize = size.sp, fontWeight = FontWeight.ExtraBold, fontFamily = font), maxLines = 1, density = density).size.width + pad
        }
        val even = List(names.size) { 1f }
        val large = needs(15f)
        val small = needs(14f)
        when {
            large.max() <= room / names.size -> 15f to even
            small.max() <= room / names.size -> 14f to even
            // What is left over is shared evenly, on top of what each name needs.
            small.sum() <= room -> 14f to small.map { it + (room - small.sum()) / names.size }
            else -> 13f to even
        }
    }
    val mark = rememberSlidingMark(choices.indices.filter { choices[it].chosen }.singleOrNull(), of = choices.map { it.label })
    Row(Modifier.fillMaxWidth().background(PaperTint).slidingMarkRow(mark).eInkCells().height(IntrinsicSize.Min)) {
        choices.forEachIndexed { index, choice ->
            Box(
                Modifier.weight(parts[index]).fillMaxHeight().heightIn(min = eInkTouchSize(46.dp))
                    .slidingMark(mark, index, choice.chosen) {
                        drawRect(Paper)
                        drawRect(paleCloth(line))
                        footLine(line, 4.dp)
                    }
                    .eInkCell(choice.chosen)
                    .semantics { selected = choice.chosen }
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.RadioButton, onClick = choice.onTouch)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                PhoneText(names[index], type, 18f, weight = if (choice.chosen) FontWeight.ExtraBold else buttonWeight(FontWeight.Medium), align = TextAlign.Center, maxLines = 2)
            }
        }
    }
}

/** The one thing a page is for, as a black bar; what stands beside it to turn it down is grey. */
@Composable
internal fun PhoneBigButton(label: String, action: String, modifier: Modifier = Modifier, icon: String? = null, plain: Boolean = false, enabled: Boolean = true) = Row(
    modifier.heightIn(min = 52.dp).alpha(if (enabled) 1f else disabledAlpha(.45f)).background(if (plain) PaperTint else Ink).eInkAlone(main = !plain).action(action, enabled = enabled).padding(horizontal = 12.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
) {
    val words = if (plain) Ink else Paper
    if (icon != null) Icon(icon, Modifier.size(20.dp), words)
    PhoneText(label, 16f, 18f, weight = if (plain) FontWeight.Bold else FontWeight.ExtraBold, color = words, align = TextAlign.Center, maxLines = 2)
}

/** How much of something is done, as a bar that fills with the book's colour. */
@Composable
internal fun PhoneMeter(fraction: Float, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(10.dp).background(PaperTint)) {
    if (fraction > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(Accent))
}

/** What rises from the foot of a phone's page to ask something: the question, what it means, and the answers side by side. */
@Composable
internal fun PhoneQuestion(title: String, text: String, modifier: Modifier = Modifier, answers: @Composable RowScope.() -> Unit) = if (phoneLibraryOnSide()) PhoneSideQuestion(title, text, modifier, answers) else Column(
    modifier.fillMaxWidth().risenEdge(1.dp).background(Paper).clearOfHomeBar(),
) {
    Column(Modifier.padding(start = PhoneSide, end = PhoneSide, top = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PhoneText(title, 21f, 26f, Modifier.semantics { heading() }, FontWeight.ExtraBold, font = TitleFont)
        PhoneText(text, 15f, 22f)
    }
    MirroredRow(
        Modifier.fillMaxWidth().padding(start = PhoneSide, end = PhoneSide, top = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), content = answers,
    )
}
