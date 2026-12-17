package io.github.zaryob.fumiha.prototype.ui

import android.graphics.Bitmap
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
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.zaryob.fumiha.engine.inkWidthFactor
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.parseInkSamples
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NoteTemplateChoices: List<Pair<String, String>> = listOf(
    "dot" to "Noktalı",
    "ruled" to "Çizgili",
    "grid" to "Kareli",
    "blank" to "Düz",
)

val LocalCustomTemplateBitmap: ProvidableCompositionLocal<(String) -> Bitmap?> =
    staticCompositionLocalOf { { null } }

/**
 * Vector paper template backdrop shared across Çalışma Notları, Live Note Card, and Split Pane.
 * Draws crisp e-ink-tuned guides, covers, or aspect-fitted custom templates directly onto native Canvas.
 */
@Composable
fun PaperTemplateSurface(
    template: String,
    modifier: Modifier = Modifier,
    surfaceColor: Color = PaperLift,
    /** Pixels to a page unit for papers that repeat; by default half a dp, off the page shape. */
    tileUnitPx: Float? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val bmp = if (isCustomTemplateId(template)) LocalCustomTemplateBitmap.current(template) else null
    val words = rememberTemplateWords()
    Box(
        modifier
            .background(surfaceColor),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawIntoCanvas {
                // Off the page shape, one page unit is half a dp: dots 24dp apart whatever the pad's size.
                drawPaperTemplate(it.nativeCanvas, size.width, size.height, template, bmp, surfaceColor.toArgb(), tileUnitPx ?: 0.5.dp.toPx(), words)
            }
        }
        content()
    }
}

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

/** Interactive pill badge linking a Working Note citation directly to its source page (and back). */
@Composable
fun CitationPill(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Row(
        modifier
            .background(Paper)
            .border(if (emphasized) 2.dp else 1.dp, Ink)
            .action(action)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon("open", Modifier.size(14.dp), Ink)
        Text(
            text = label,
            color = Ink,
            fontSize = 14.sp,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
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
