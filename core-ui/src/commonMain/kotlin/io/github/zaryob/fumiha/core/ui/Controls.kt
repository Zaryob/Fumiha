package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun B(
    icon: String?,
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    io: Boolean = false,
    selected: Boolean = false,
    disabled: Boolean = false,
    sub: String? = null,
    boxed: Boolean = false,
    /** The label's size, smaller where its longest word would otherwise be broken in two. */
    labelSize: Int = 14,
) {
    val dispatch = LocalDispatch.current
    val display = tr(label)
    val iconOnly = io && icon != null && !LocalLabels.current
    val interactions = remember { MutableInteractionSource() }
    // On e-ink the press is drawn over the button, and nothing in it is set anew.
    val eInk = LocalEInk.current
    val pressed = !eInk && interactions.collectIsPressedAsState().value
    var showLabel by remember(display, action) { mutableStateOf(false) }
    val active = (selected || pressed) && !disabled
    val foreground = if (disabled) DisabledInk else Ink
    // What is chosen is marked in the book's colour; what is only pressed, in ink.
    val mark = if (selected) Accent else Ink
    val markHeight = if (selected) chosenLine(2.dp) else 2.dp
    val borderColor = if (disabled) DisabledInk else mark
    val tablet = tabletLayout()
    Column(
        modifier = modifier
            .widthIn(min = if (iconOnly) 48.dp else 64.dp)
            .heightIn(min = 48.dp)
            .background(if (boxed && !tablet) Paper else Color.Transparent)
            .then(
                when {
                    boxed && tablet -> Modifier.greyButton(selected && !disabled, pressed && !disabled, mark)
                    boxed -> Modifier.border(if (active) 2.dp else 1.dp, borderColor)
                    active -> Modifier.drawBehind {
                        val h = markHeight.toPx()
                        val pad = 8.dp.toPx()
                        drawRect(
                            color = mark,
                            topLeft = Offset(pad, size.height - h),
                            size = Size((size.width - 2 * pad).coerceAtLeast(0f), h),
                        )
                    }
                    else -> Modifier
                }
            )
            .then(if (boxed || iconOnly) Modifier.eInkAlone(selected, disabled) else Modifier)
            .combinedClickable(
                enabled = !disabled,
                role = Role.Button,
                interactionSource = interactions,
                indication = eInkPress(),
                onLongClick = if (iconOnly) ({ showLabel = true }) else null,
                onClick = { dispatch(action) },
            )
            .semantics {
                contentDescription = display
                if (selected) this.selected = true
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        icon?.let { Icon(it, Modifier.size(if (iconOnly) 24.dp else 22.dp), foreground) }
        if (!iconOnly) {
            Text(
                display,
                color = foreground,
                fontWeight = if (active) FontWeight.Bold else buttonWeight(FontWeight.Medium),
                textAlign = TextAlign.Center,
                fontSize = labelSize.sp,
                lineHeight = (labelSize + 2).sp,
            )
        }
        sub?.let {
            Text(
                it,
                Modifier.widthIn(max = 150.dp),
                color = if (disabled) DisabledInk else InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 13.sp,
                lineHeight = 16.sp,
            )
        }
        if (iconOnly && showLabel) ButtonLabel(display) { showLabel = false }
    }
}

private object LabelPosition : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val above = anchorBounds.top - popupContentSize.height
        val y = if (above >= 0) above else anchorBounds.bottom
        return IntOffset(x, y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
    }
}

@Composable
private fun ButtonLabel(label: String, dismiss: () -> Unit) {
    Popup(
        popupPositionProvider = LabelPosition,
        onDismissRequest = dismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .raisedBox(1.5.dp)
                .clickable(interactionSource = null, indication = null, onClick = dismiss)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = Ink, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun T(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    disabled: Boolean = false,
    icon: String? = null,
    horizontalPadding: Dp = 14.dp,
    fontSize: Int = 15,
    wrapLabel: Boolean = false,
    outlined: Boolean = true,
    /**
     * The one thing a screen is there to do. On a phone it is the only filled button, on a tablet a
     * grey plane like the others with its words in bold, and on an e-ink tablet filled again. It is not read out as "selected".
     */
    primary: Boolean = false,
    /** A main button that is filled with ink on a tablet too: the way on from an empty library or a tour step. */
    inkOnTablet: Boolean = false,
) {
    TextControl(
        label = label,
        action = action,
        modifier = modifier,
        selected = selected,
        disabled = disabled,
        icon = icon,
        horizontalPadding = horizontalPadding,
        fontSize = fontSize,
        outerBorder = outlined,
        wrapLabel = wrapLabel,
        primary = primary,
        inkOnTablet = inkOnTablet,
    )
}

@Composable
private fun TextControl(
    label: String,
    action: String,
    modifier: Modifier,
    selected: Boolean,
    disabled: Boolean,
    icon: String?,
    horizontalPadding: Dp,
    fontSize: Int,
    outerBorder: Boolean,
    wrapLabel: Boolean = false,
    primary: Boolean = false,
    inkOnTablet: Boolean = false,
    /** One of a tablet's choices, which lie side by side on a grey plane drawn under all of them: the mark they share, and its place among them. */
    onPlane: Pair<SlidingMark, Int>? = null,
) {
    val dispatch = LocalDispatch.current
    val interactions = remember { MutableInteractionSource() }
    val eInk = LocalEInk.current
    val pressed = !eInk && interactions.collectIsPressedAsState().value
    val active = (selected || primary || pressed) && !disabled
    val tablet = tabletLayout()
    val main = if (primary && !disabled) mainButton(tablet, inkOnTablet, eInk) else null
    val filled = main == MainButton.Ink
    val foreground = if (disabled) DisabledInk else if (filled) Paper else Ink
    // What is chosen is marked in the book's colour; what is only pressed, and the main button, in ink.
    val mark = if (selected && !primary) Accent else Ink
    val markHeight = if (selected && !primary) chosenLine(2.5.dp) else 2.5.dp
    val borderColor = if (disabled) DisabledInk else mark
    // On a tablet a button is a grey plane, the main one too unless it asks for ink.
    val grey = outerBorder && !filled && tablet
    Row(
        modifier
            .widthIn(min = if (icon == null) 48.dp else 56.dp)
            .heightIn(min = 48.dp)
            .background(if (filled) Ink else if (outerBorder && !grey) Paper else Color.Transparent)
            .then(
                when {
                    grey -> Modifier.greyButton(selected && !disabled, pressed && !disabled, mark)
                    onPlane != null -> Modifier.slidingMark(onPlane.first, onPlane.second, selected && !disabled, PaperTint) { clothGround(mark) }
                        .then(if (pressed && !disabled) Modifier.background(PressedTone) else Modifier)
                    outerBorder -> Modifier.border(if (active) 2.dp else 1.dp, borderColor)
                    active -> Modifier.drawBehind {
                        val h = markHeight.toPx()
                        drawRect(
                            color = mark,
                            topLeft = Offset(0f, size.height - h),
                            size = Size(size.width, h),
                        )
                    }
                    else -> Modifier
                }
            )
            .then(
                when {
                    onPlane != null -> Modifier.eInkCell(selected, disabled, ruled = false)
                    outerBorder -> Modifier.eInkAlone(selected && !primary, disabled, main = filled)
                    else -> Modifier
                }
            )
            .clickable(
                enabled = !disabled,
                role = Role.Button,
                interactionSource = interactions,
                indication = eInkPress(),
                onClick = { dispatch(action) },
            )
            .semantics { if (selected) this.selected = true }
            .padding(
                horizontal = horizontalPadding + if (outerBorder) 2.dp else 0.dp,
                vertical = if (wrapLabel) 6.dp else 0.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val display = tr(label)
        icon?.let {
            Box(Modifier.semantics { contentDescription = display }) { Icon(it, color = foreground) }
        }
        // A step up or down is a sign as large as any other on e-ink, not the small character.
        val step = if (!eInk) null else when (label) { "−" -> "minus"; "+" -> "plus"; else -> null }
        if (step != null) Box(Modifier.semantics { contentDescription = display }) { Icon(step, color = foreground) }
        else Text(
            display,
            color = foreground,
            fontWeight = if (active) FontWeight.Bold else buttonWeight(FontWeight.Medium),
            fontSize = fontSize.sp,
            maxLines = if (wrapLabel) Int.MAX_VALUE else 1,
            textAlign = if (wrapLabel) TextAlign.Center else TextAlign.Start,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Text in a narrow place that is written smaller rather than have a word broken in two. It may still
 * go on to the next line between its words, [maxLines] of them.
 */
@Composable
fun WholeWords(
    text: String, modifier: Modifier = Modifier, fontSize: Int = 14, color: Color = Ink, fontWeight: FontWeight = FontWeight.Medium,
    textAlign: TextAlign = TextAlign.Start, maxLines: Int = 2, inner: Modifier = Modifier,
    /** How far the lines stand apart beyond the size of the type. */
    leading: Int = 3,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val style = LocalTextStyle.current.copy(fontWeight = fontWeight)
        val room = constraints.maxWidth
        val bounded = constraints.hasBoundedWidth
        val size = remember(text, room, style, androidx.compose.ui.platform.LocalDensity.current) {
            if (!bounded) fontSize else (fontSize downTo 8).firstOrNull { size ->
                text.split(' ').all { measurer.measure(it, style.copy(fontSize = size.sp), maxLines = 1, softWrap = false).size.width <= room }
            } ?: 8
        }
        Text(text, inner, color = color, fontSize = size.sp, lineHeight = (size + leading).sp, fontWeight = fontWeight, textAlign = textAlign,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

data class Choice(
    val label: String,
    val action: String,
    val selected: Boolean = false,
    val disabled: Boolean = false,
)

@Composable
fun Segment(options: List<Choice>, modifier: Modifier = Modifier, equalWidths: Boolean = true) {
    SegmentButtons(options, modifier, equalWidths)
}

@Composable
private fun SegmentButtons(options: List<Choice>, modifier: Modifier, equalWidths: Boolean) {
    if (!equalWidths) return SegmentRow(options, modifier, equalWidths, phone = false, fontSize = 15)
    // A choice that does not fit its part takes a second line; cut to dots it said nothing. That is
    // so on a phone, and as much in a narrow column of a wide screen with many choices in a row.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val labels = options.map { tr(it.label) }
        val style = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold)
        val bounded = constraints.hasBoundedWidth
        val room = with(density) { ((maxWidth - (options.size - 1).dp) / options.size).toPx() }
        val fits = remember(labels, room, bounded) {
            val side = with(density) { 16.dp.toPx() }
            !bounded || labels.all { measurer.measure(it, style.copy(fontSize = 15.sp), maxLines = 1).size.width + side <= room }
        }
        if (fits) return@BoxWithConstraints SegmentRow(options, Modifier.fillMaxWidth(), equalWidths, phone = false, fontSize = 15)
        // Nor is a word broken in two: when the longest word of a choice is wider than its part, every
        // choice is written a little smaller.
        val words = labels.flatMap { it.split(' ') }
        val part = room - with(density) { 6.dp.toPx() }
        val size = remember(words, part) {
            // Large type asks for more room: a word is set smaller still rather than broken in two.
            (15 downTo 7).firstOrNull { size ->
                words.all { measurer.measure(it, style.copy(fontSize = size.sp), maxLines = 1).size.width <= part }
            } ?: 7
        }
        SegmentRow(options, Modifier.fillMaxWidth(), equalWidths, phone = true, fontSize = size)
    }
}

@Composable
private fun SegmentRow(options: List<Choice>, modifier: Modifier, equalWidths: Boolean, phone: Boolean, fontSize: Int) {
    // A phone's choices lie side by side on one grey plane, a tablet's in cells of the same size
    // that thin grey rules part.
    if (phoneLayout()) return PlaneSegmentRow(options, modifier, equalWidths, fontSize)
    val tablet = tabletLayout()
    val slide = rememberSegmentMark(options)
    Row(
        modifier
            .plane()
            .slidingMarkRow(slide)
            .eInkCells()
            .then(if (phone) Modifier.height(IntrinsicSize.Min) else Modifier),
    ) {
        options.forEachIndexed { index, choice ->
            TextControl(
                label = choice.label,
                action = choice.action,
                modifier = if (phone) Modifier.weight(1f).fillMaxHeight() else if (equalWidths) Modifier.weight(1f) else Modifier,
                selected = choice.selected,
                disabled = choice.disabled,
                icon = null,
                horizontalPadding = if (phone) 3.dp else if (equalWidths) 8.dp else 16.dp,
                fontSize = fontSize,
                outerBorder = false,
                wrapLabel = phone,
                onPlane = if (tablet) slide to index else null,
            )
            if (index < options.lastIndex) {
                Box(
                    Modifier
                        .width(1.dp)
                        .then(if (phone) Modifier.fillMaxHeight() else Modifier.height(48.dp))
                        .background(if (tablet && !LocalEInk.current) Hairline else if (choice.disabled) DisabledInk else Ink),
                )
            }
        }
    }
}

/**
 * What is on or off, as a round switch that fills with the book's colour while it is on: a tablet's
 * size unless another is given. E-ink has a square one of its own.
 */
@Composable
fun RoundSwitch(on: Boolean, width: Dp = 54.dp, height: Dp = 32.dp, knob: Dp = 26.dp, off: Color = switchOffColour()) {
    if (LocalEInk.current) return EInkSwitch(on)
    val fill = if (on) Accent else off
    Canvas(Modifier.size(width = width, height = height)) {
        drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
        drawCircle(Color.White, knob.toPx() / 2, Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
    }
}

/** The grey of a tablet's switch that is off; around a page read at night, the grey that belongs there. */
private fun switchOffColour(): Color = if (currentLook.dark) InkTertiary else Color(0xFF8C91A0)

/** What a touch on the switch of [path] does while it is [on]. */
internal fun switchAction(path: String, on: Boolean): String = "set:$path:${!on}"

/**
 * Turns the setting at [path] on or off: one switch on a tablet, two choices side by side elsewhere.
 * [label] is the name of the row it stands in, read out with the switch and its state.
 */
@Composable
fun Toggle(path: String, value: Boolean, modifier: Modifier = Modifier, label: String = "") {
    if (tabletLayout()) {
        val name = tr(label)
        Box(
            modifier.heightIn(min = 48.dp).testTag("switch-$path")
                .semantics {
                    toggleableState = ToggleableState(value)
                    if (name.isNotEmpty()) contentDescription = name
                }
                .action(switchAction(path, value), role = Role.Switch),
            contentAlignment = Alignment.Center,
        ) { RoundSwitch(value) }
        return
    }
    SegmentButtons(
        listOf(
            Choice("Açık", "set:$path:true", selected = value),
            Choice("Kapalı", "set:$path:false", selected = !value),
        ),
        modifier,
        equalWidths = false,
    )
}

@Composable
fun Pager(action: String, page: Int, pages: Int, modifier: Modifier = Modifier) {
    val prevLabel = tr("Önceki")
    val nextLabel = tr("Sonraki")
    val prevEnabled = page > 0
    val nextEnabled = page < pages - 1
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .eInkAlone(disabled = !prevEnabled)
                .action("$action:-1", enabled = prevEnabled)
                .semantics(mergeDescendants = true) { contentDescription = prevLabel },
            contentAlignment = Alignment.Center,
        ) {
            Text("‹", color = if (prevEnabled) Ink else DisabledInk, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        Text(
            "${page + 1} / ${pages.coerceAtLeast(1)}",
            modifier = Modifier.widthIn(min = 64.dp),
            textAlign = TextAlign.Center,
            color = InkSecondary,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
        )
        Box(
            Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .eInkAlone(disabled = !nextEnabled)
                .action("$action:1", enabled = nextEnabled)
                .semantics(mergeDescendants = true) { contentDescription = nextLabel },
            contentAlignment = Alignment.Center,
        ) {
            Text("›", color = if (nextEnabled) Ink else DisabledInk, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun Sheet(
    title: String,
    closeAction: String,
    modifier: Modifier = Modifier,
    /** A question that offers its own ways out may stand without the header's close. */
    showClose: Boolean = true,
    /** What stays in sight under a long sheet while the rest scrolls, as its header does above. */
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Paper)
            .risenEdge(1.5.dp)
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title.isNotEmpty()) {
            MirroredRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Every sheet is headed as the notebooks' are; grey capitals were the faintest thing on it.
                Text(tr(title), Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    fontFamily = TitleFont, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (showClose) T("Kapat", closeAction)
            }
        }
        // A sheet taller than the room it is given scrolls between its header and its foot; the
        // last rows used to stand out of reach below the screen. One that fits is laid out as before.
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        foot?.invoke(this)
    }
}

@Composable
fun Chip(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    removeAction: String? = null,
) {
    val dispatch = LocalDispatch.current
    val interactions = remember { MutableInteractionSource() }
    val pressed = !LocalEInk.current && interactions.collectIsPressedAsState().value
    val active = selected || pressed
    val display = tr(label)
    val mark = if (selected) Accent else Ink
    val tablet = tabletLayout()
    val rule = if (LocalEInk.current) Ink else ruleColour()
    Row(
        modifier
            .height(48.dp)
            .then(if (tablet) Modifier.greyButton(selected, pressed, mark) else Modifier.background(Paper).border(if (active) 2.dp else 1.dp, mark))
            .eInkAlone(selected),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .height(48.dp)
                .widthIn(min = 48.dp)
                .clickable(role = Role.Button, interactionSource = interactions, indication = eInkPress()) { dispatch(action) }
                .semantics { if (selected) this.selected = true }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(display, color = Ink, fontWeight = if (active) FontWeight.Bold else buttonWeight(FontWeight.Medium), maxLines = 1)
        }
        if (removeAction != null) {
            val remove = tr("Kaldır")
            Box(
                Modifier
                    .size(48.dp)
                    .drawBehind { drawRect(rule, Offset.Zero, Size(1.dp.toPx(), size.height)) }
                    .action(removeAction)
                    .semantics { contentDescription = "$remove $display" },
                contentAlignment = Alignment.Center,
            ) {
                Text("×", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun UpperLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        uppercaseLocalized(tr(text)),
        modifier,
        color = InkSecondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
    )
}

/**
 * A type size for a label in a strip of fixed cells: it grows with the reader’s type size up to a
 * fifth more, and no further, so that six labels side by side on a phone are not cut short.
 */
internal fun stripScaledSp(size: Int, fontScale: Float, maxScale: Float = STRIP_TEXT_SCALE): Float =
    size * (if (fontScale > maxScale) maxScale / fontScale else 1f)

@Composable
fun stripTextSize(size: Int, maxScale: Float = STRIP_TEXT_SCALE): androidx.compose.ui.unit.TextUnit {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return stripScaledSp(size, scale, maxScale).sp
}

private const val STRIP_TEXT_SCALE = 1.2f

/** The mark the [options] share. It slides only where one of them is chosen: several lit at once have no one place. */
@Composable
private fun rememberSegmentMark(options: List<Choice>): SlidingMark =
    rememberSlidingMark(options.indices.filter { options[it].selected && !(options[it].disabled && tabletLayout()) }.singleOrNull(), of = options.map { it.label })

/**
 * A row of choices as a phone shows it: words on a grey plane with nothing between them, the
 * chosen one heavier, on a deeper grey, over a line in the book's colour.
 */
@Composable
private fun PlaneSegmentRow(options: List<Choice>, modifier: Modifier, equalWidths: Boolean, fontSize: Int) {
    val line = Accent
    // The chosen one lies on a wash of the book's colour, as a chosen row of a list does.
    val wash = line.copy(alpha = 0.15f)
    val slide = rememberSegmentMark(options)
    Row(modifier.background(PaperTint).slidingMarkRow(slide).eInkCells().height(IntrinsicSize.Min)) {
        options.forEachIndexed { index, choice ->
            Box(
                (if (equalWidths) Modifier.weight(1f) else Modifier)
                    .fillMaxHeight().heightIn(min = eInkTouchSize(46.dp))
                    .slidingMark(slide, index, choice.selected) {
                        drawRect(Paper)
                        drawRect(wash)
                        footLine(line, 4.dp)
                    }
                    .eInkCell(choice.selected, choice.disabled)
                    .semantics { selected = choice.selected }
                    .action(choice.action, enabled = !choice.disabled, role = androidx.compose.ui.semantics.Role.RadioButton)
                    .padding(horizontal = if (equalWidths) 4.dp else 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr(choice.label), color = if (choice.disabled) DisabledInk else Ink, fontSize = fontSize.sp, lineHeight = (fontSize + 3).sp,
                    fontFamily = UiFont, fontWeight = if (choice.selected) FontWeight.ExtraBold else buttonWeight(FontWeight.Medium),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            }
        }
    }
}

/**
 * A button of a tablet: a grey plane without a frame, on pale cloth over a line of [mark]
 * where it is chosen, and a tone darker while it is pressed.
 */
private fun Modifier.greyButton(selected: Boolean, pressed: Boolean, mark: Color, inset: Dp = 2.dp): Modifier =
    background(PaperTint)
        .then(if (selected) Modifier.chosenCloth(mark, inset = inset) else Modifier)
        .then(if (pressed) Modifier.background(PressedTone) else Modifier)
