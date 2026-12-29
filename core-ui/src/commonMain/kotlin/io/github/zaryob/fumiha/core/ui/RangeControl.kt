package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToLong

@Composable
fun Control(
    path: String,
    label: String,
    value: Double,
    min: Double,
    max: Double,
    step: Double,
    modifier: Modifier = Modifier,
    unit: String = "",
    ticks: List<Double> = emptyList(),
    accessibilityLabel: String = label,
    onPreview: ((Double?) -> Unit)? = null,
    /**
     * A name for each value, where a number says nothing to the reader, as with the weight of type.
     * It stands where the number would, in a box of the same size, and is not typed into.
     */
    valueWords: ((Double) -> String)? = null,
) {
    val change = LocalDispatch.current
    val focusManager = LocalFocusManager.current
    val title = tr(label)
    val description = tr(accessibilityLabel)
    val decimalSeparator = currentDecimalSeparator()
    var preview by remember(path) { mutableStateOf<Double?>(null) }
    var field by remember(path) { mutableStateOf<String?>(null) }
    var fieldFocused by remember(path) { mutableStateOf(false) }
    val live = preview ?: value
    fun commit(next: Double) {
        preview = null
        field = null
        change("set:$path:${displayNumber(quantize(next, min, max, step))}")
    }
    fun applyField() {
        val next = field?.replace(',', '.')?.toDoubleOrNull()
        if (next != null && next.isFinite()) commit(next)
        field = null
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stackLabel = maxWidth < 500.dp || LocalDensity.current.fontScale > 1.3f
        Column {
            if (stackLabel) Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!stackLabel) {
                    Text(title, Modifier.width(128.dp), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                T(
                    "−",
                    "step:$path:${displayNumber(-step)}:${displayNumber(min)}:${displayNumber(max)}",
                    Modifier.width(52.dp),
                    horizontalPadding = 0.dp,
                )
                BlackSlider(
                    value = live,
                    min = min,
                    max = max,
                    step = step,
                    label = description,
                    modifier = Modifier.weight(1f).widthIn(min = 40.dp),
                    ticks = ticks,
                    onValueChange = {
                        preview = it
                        onPreview?.invoke(it)
                    },
                    onValueCommit = {
                        if (it == null) preview = null else commit(it)
                        onPreview?.invoke(null)
                    },
                )
                if (valueWords != null) WholeWords(
                    valueWords(quantize(live, min, max, step)),
                    Modifier.width(76.dp).height(48.dp).plane().eInkAlone().padding(horizontal = 3.dp)
                        .semantics { contentDescription = description },
                    fontSize = 15, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, leading = 2,
                ) else BasicTextField(
                    value = field ?: displayNumber(live).replace('.', decimalSeparator),
                    onValueChange = { next -> field = next },
                    modifier = Modifier
                        .width(76.dp)
                        .height(48.dp)
                        .plane()
                        .eInkAlone()
                        .onFocusChanged {
                            if (fieldFocused && !it.isFocused) applyField()
                            fieldFocused = it.isFocused
                        }
                        .semantics { contentDescription = if (unit.isEmpty()) description else "$description ${unit.trim()}" },
                    textStyle = LocalTextStyle.current.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                        color = Ink,
                    ),
                    cursorBrush = SolidColor(Ink),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        applyField()
                        focusManager.clearFocus()
                    }),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.Center) { inner() } },
                )
                T(
                    "+",
                    "step:$path:${displayNumber(step)}:${displayNumber(min)}:${displayNumber(max)}",
                    Modifier.width(52.dp),
                    horizontalPadding = 0.dp,
                )
            }
        }
    }
}

enum class SliderMarkerShape { LINE, DIAMOND, DOT }

data class SliderMarker(val value: Double, val shape: SliderMarkerShape)

@Composable
fun BlackSlider(
    value: Double,
    min: Double,
    max: Double,
    step: Double,
    label: String,
    modifier: Modifier = Modifier,
    ticks: List<Double> = emptyList(),
    onValueChange: (Double) -> Unit,
    onValueCommit: (Double?) -> Unit,
    covered: List<ClosedFloatingPointRange<Double>> = emptyList(),
    markers: List<SliderMarker> = emptyList(),
    /** A phone's own form: a thick grey rail filled in the book's colour up to a ringed thumb, with no marks on it. */
    plain: Boolean = false,
) {
    val fillColour = Accent
    val railColour = Hairline
    val tablet = tabletLayout()
    val update by rememberUpdatedState(onValueChange)
    val commit by rememberUpdatedState(onValueCommit)
    val description = tr(label)
    val span = max - min
    val clamped = value.coerceIn(min, max)
    val fraction = if (span > 0) ((clamped - min) / span).toFloat() else 0f
    val markerHeight = if (markers.isEmpty()) 0.dp else 28.dp
    Canvas(
        modifier
            .height(48.dp + markerHeight)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clamped.toFloat(),
                    range = min.toFloat()..max.toFloat(),
                    steps = if (step > 0) (round(span / step).toInt() - 1).coerceAtLeast(0) else 0,
                )
                setProgress {
                    if (it.isFinite()) {
                        commit(quantize(it.toDouble(), min, max, step))
                        true
                    } else {
                        false
                    }
                }
            }
            .pointerInput(min, max, step) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val halfThumb = 11.dp.toPx()
                    val travel = (size.width - 2 * halfThumb).coerceAtLeast(1f)
                    fun at(position: Float): Double {
                        val progress = ((position - halfThumb) / travel).coerceIn(0f, 1f)
                        return quantize(min + progress * span, min, max, step)
                    }
                    var next = at(down.position.x)
                    var finished = false
                    // A finger that sets off up or down is scrolling the list the slider stands in:
                    // the slider lets it go without ever having shown another value. The value
                    // moves once the finger has gone sideways, or is set where a still finger lifts.
                    var taken = false
                    var shown = false
                    val slop = viewConfiguration.touchSlop
                    down.consume()
                    try {
                        do {
                            val pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (pointer.isConsumed) break
                            if (!taken && pointer.pressed) {
                                val moved = pointer.position - down.position
                                if (abs(moved.y) > slop && abs(moved.y) > abs(moved.x)) break
                                if (abs(moved.x) > slop) taken = true
                            }
                            if (taken || !pointer.pressed) {
                                next = at(pointer.position.x)
                                pointer.consume()
                            }
                            if (!pointer.pressed) {
                                finished = true
                                break
                            }
                            if (taken) {
                                shown = true
                                update(next)
                            }
                        } while (true)
                    } finally {
                        // A touch let go to the list showed nothing, so there is nothing to take back.
                        if (finished || shown) commit(next.takeIf { finished })
                    }
                }
            },
    ) {
        val halfThumb = 11.dp.toPx()
        val travel = (size.width - 2 * halfThumb).coerceAtLeast(0f)
        val height = 34.dp.toPx()
        val centerX = halfThumb + travel * fraction
        val trackTop = markerHeight.toPx()
        val trackY = trackTop + (size.height - trackTop) / 2
        fun xFor(value: Double): Float =
            halfThumb + if (span > 0) ((value - min) / span).coerceIn(0.0, 1.0).toFloat() * travel else 0f
        val thumbRadius = 8.5.dp.toPx().coerceAtMost(height / 2f)
        if (plain) {
            val thick = 6.dp.toPx()
            drawRect(railColour, Offset(halfThumb, trackY - thick / 2), Size(travel, thick))
            drawRect(fillColour, Offset(halfThumb, trackY - thick / 2), Size(centerX - halfThumb, thick))
            val radius = 12.dp.toPx()
            if (castsShadow) drawCircle(Color(0x2615171C), radius + 2.dp.toPx(), Offset(centerX, trackY + 2.dp.toPx()))
            drawCircle(if (currentLook.dark && !castsShadow) Paper else Color.White, radius, Offset(centerX, trackY))
            drawCircle(fillColour, radius - 3.25.dp.toPx(), Offset(centerX, trackY), style = Stroke(width = 6.5.dp.toPx()))
            return@Canvas
        }
        drawRect(if (tablet) RangeLine else Ink, Offset(0f, trackY - 0.75.dp.toPx()), Size(size.width, 1.5.dp.toPx()))
        for (range in covered) {
            val left = halfThumb + range.start.toFloat() * travel
            val width = ((range.endInclusive - range.start).toFloat() * travel).coerceAtLeast(1.dp.toPx())
            drawRect(InkSecondary, Offset(left, size.height - 5.dp.toPx()), Size(width, 2.5.dp.toPx()))
        }
        if (span > 0) {
            ticks.forEach { tick ->
                drawRect(if (tablet) InkSecondary else Ink, Offset(xFor(tick), trackY - 5.5.dp.toPx()), Size(1.5.dp.toPx(), 11.dp.toPx()))
            }
        }
        val diamond = Path()
        for ((value, shape) in markers) {
            val x = xFor(value)
            when (shape) {
                SliderMarkerShape.LINE ->
                    drawLine(Ink, Offset(x, 1.dp.toPx()), Offset(x, 8.dp.toPx()), strokeWidth = 2.dp.toPx())
                SliderMarkerShape.DIAMOND -> {
                    val y = 13.dp.toPx()
                    val radius = 4.dp.toPx()
                    diamond.reset()
                    diamond.moveTo(x, y - radius)
                    diamond.lineTo(x + radius, y)
                    diamond.lineTo(x, y + radius)
                    diamond.lineTo(x - radius, y)
                    diamond.close()
                    drawPath(diamond, Ink)
                }
                SliderMarkerShape.DOT -> drawCircle(Ink, radius = 3.dp.toPx(), center = Offset(x, 23.dp.toPx()))
            }
        }
        if (tablet) drawSliderThumb(Offset(centerX, trackY), thumbRadius, fillColour, SliderClothRing)
        else drawSliderThumb(Offset(centerX, trackY), thumbRadius)
    }
}

/** How far a slider's thumb reaches from its centre, the same on every slider in the app. */
val SliderThumbRadius = 8.5.dp

/** How thick the ring of a slider's thumb is on a tablet, where it is of the book's cloth. */
val SliderClothRing = 3.75.dp

/**
 * The one thumb every slider draws: an open ring on the paper, so all of them look alike. On a
 * tablet [ring] is the book's cloth and [thick] is [SliderClothRing]; a thicker ring grows
 * inwards, and the thumb stays as large as it was.
 */
fun DrawScope.drawSliderThumb(center: Offset, radius: Float = SliderThumbRadius.toPx(), ring: Color = Ink, thick: Dp = 2.dp) {
    val middle = if (thick == 2.dp) radius else radius + 1.dp.toPx() - thick.toPx() / 2f
    drawCircle(color = if (tabletNight) Color.White else Paper, radius = middle, center = center)
    drawCircle(color = ring, radius = middle, center = center, style = Stroke(width = thick.toPx()))
}

private fun quantize(value: Double, min: Double, max: Double, step: Double): Double {
    val clamped = value.coerceIn(min, max)
    if (step <= 0) return clamped
    val steps = round((clamped - min) / step).toLong()
    return (round((min + step * steps) * 1_000_000.0) / 1_000_000.0).coerceIn(min, max)
}

/** Three decimals are finer than any step here; a value kept as a float came back as 1.2000000476837158. */
private fun displayNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    val scaled = (abs(value) * 1000.0 + 0.5).toLong()
    if (scaled == 0L) return "0"
    val whole = scaled / 1000L
    val frac = (scaled % 1000L).toInt()
    val sign = if (value < 0) "-" else ""
    if (frac == 0) return "$sign$whole"
    val fracText = frac.toString().padStart(3, '0').trimEnd('0')
    return "$sign$whole.$fracText"
}
