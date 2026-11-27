package io.github.zaryob.fumiha.prototype.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.zaryob.fumiha.engine.inkWidthFactor
import io.github.zaryob.fumiha.engine.parseInkSamples
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NoteTemplateChoices: List<Pair<String, String>> = listOf(
    "dot" to "Noktalı",
    "ruled" to "Çizgili",
    "grid" to "Kareli",
    "blank" to "Düz",
)

/**
 * Vector paper template backdrop shared across Çalışma Notları, Live Note Card, and Split Pane.
 * Draws crisp hairline dots, rules, or square grid directly on warm PaperLift without blurry bitmaps.
 */
@Composable
fun PaperTemplateSurface(
    template: String,
    modifier: Modifier = Modifier,
    surfaceColor: Color = PaperLift,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .background(surfaceColor),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            when (template) {
                "dot" -> {
                    val step = 22.dp.toPx()
                    val r = 1.dp.toPx()
                    val dotColor = InkTertiary.copy(alpha = 0.34f)
                    var y = step
                    while (y < h) {
                        var x = step
                        while (x < w) {
                            drawCircle(dotColor, radius = r, center = Offset(x, y))
                            x += step
                        }
                        y += step
                    }
                }
                "ruled" -> {
                    val step = 28.dp.toPx()
                    val marginX = 34.dp.toPx()
                    drawLine(
                        color = HighlightRose.copy(alpha = 0.42f),
                        start = Offset(marginX, 0f),
                        end = Offset(marginX, h),
                        strokeWidth = 1.dp.toPx(),
                    )
                    var y = step
                    while (y < h) {
                        drawLine(
                            color = Hairline,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                        y += step
                    }
                }
                "grid" -> {
                    val step = 22.dp.toPx()
                    val stroke = 0.8.dp.toPx()
                    var x = step
                    while (x < w) {
                        drawLine(Hairline, Offset(x, 0f), Offset(x, h), strokeWidth = stroke)
                        x += step
                    }
                    var y = step
                    while (y < h) {
                        drawLine(Hairline, Offset(0f, y), Offset(w, y), strokeWidth = stroke)
                        y += step
                    }
                }
            }
        }
        content()
    }
}

/** Interactive pill badge linking a Working Note citation directly to its source page (and back). */
@Composable
fun CitationPill(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val bg = if (emphasized) Ink else PaperTint
    val fg = if (emphasized) Paper else Ink
    Row(
        modifier
            .clip(PillShape)
            .background(bg)
            .border(1.dp, if (emphasized) Ink else HairlineStrong, PillShape)
            .action(action)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon("open", Modifier.size(14.dp), fg)
        Text(
            text = label,
            color = fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Lightweight stroke descriptor shared across reader and notes modules without pulling :data into :core-ui. */
data class PaperInkStroke(
    val width: Float,
    val colorHex: String,
    val points: String,
    val paperAspect: Float = 0f,
)

fun parsePaperInkColor(hex: String, fallback: Color = Ink): Color {
    val clean = hex.trim()
    if (clean.isEmpty()) return fallback
    return runCatching { Color(AndroidColor.parseColor(clean)) }.getOrDefault(fallback)
}

/** Renders normalized logical ink strokes scaled smoothly into any card or canvas viewport. */
@Composable
fun PaperInkPreview(
    strokes: List<PaperInkStroke>,
    modifier: Modifier = Modifier,
    logicalWidth: Float = 1000f,
    logicalHeight: Float = 1400f,
) {
    Canvas(modifier) {
        val aspect = strokes.firstOrNull { it.paperAspect.isFinite() && it.paperAspect > 0f }?.paperAspect
        val fittedWidth = if (aspect != null) minOf(size.width, size.height * aspect) else size.width
        val fittedHeight = if (aspect != null) minOf(size.height, size.width / aspect) else size.height
        val offset = Offset((size.width - fittedWidth) / 2f, (size.height - fittedHeight) / 2f)
        val sx = fittedWidth / logicalWidth.coerceAtLeast(1f)
        val sy = fittedHeight / logicalHeight.coerceAtLeast(1f)
        val widthScale = sx.coerceIn(0.25f, 2f)
        for (stroke in strokes) {
            val samples = parseInkSamples(stroke.points)
            val pts = samples.map { offset + Offset(it.x * sx, it.y * sy) }
            if (pts.isEmpty()) continue
            val color = parsePaperInkColor(stroke.colorHex, Ink)
            val strokePx = (stroke.width * widthScale).coerceIn(1.2.dp.toPx(), 10.dp.toPx())
            if (samples.any { it.pressure != null }) {
                drawPath(pressureOutline(pts.zip(samples.map { it.pressure }), strokePx), color)
            } else if (pts.size == 1) {
                drawCircle(color = color, radius = strokePx / 2f, center = pts[0])
            } else {
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val cur = pts[i]
                        if (i == 1) {
                            lineTo((prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                        } else {
                            quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                        }
                    }
                    lineTo(pts.last().x, pts.last().y)
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

fun pressureOutline(points: List<Pair<Offset, Float?>>, width: Float): Path = Path().apply {
    val radii = points.map { (_, pressure) -> width * inkWidthFactor(pressure) / 2f }
    points.forEachIndexed { index, (point, _) ->
        val radius = radii[index]
        addOval(Rect(point.x - radius, point.y - radius, point.x + radius, point.y + radius), Path.Direction.Clockwise)
        if (index == 0) return@forEachIndexed
        val previous = points[index - 1].first
        val vector = point - previous
        val length = vector.getDistance()
        if (length == 0f) return@forEachIndexed
        val normal = Offset(-vector.y / length, vector.x / length)
        val start = normal * radii[index - 1]
        val end = normal * radius
        moveTo(previous.x - start.x, previous.y - start.y)
        lineTo(point.x - end.x, point.y - end.y)
        lineTo(point.x + end.x, point.y + end.y)
        lineTo(previous.x + start.x, previous.y + start.y)
        close()
    }
}
