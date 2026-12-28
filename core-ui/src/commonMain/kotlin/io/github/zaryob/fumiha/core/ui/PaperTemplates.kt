package io.github.zaryob.fumiha.core.ui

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.zaryob.fumiha.engine.inkWidthFactor
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.ink.pressureOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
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
 * The look a page on [template] is drawn in: as dark as what is around it, except on a paper the
 * reader brought in, which is a picture made to be written on in dark ink and stays light.
 */
fun paperLook(template: String): Look = if (isCustomTemplateId(template)) lightLook else currentLook

/** Whether a paper of this colour is a dark one, with light rules on it. */
internal fun isDarkPaper(surface: Color): Boolean = surface.luminance() < 0.2f

/** The dark ink the rules of every paper are thinned from. */
private val RuleInk = Color(0xFF1E1D1B)

/** A [tone] of a paper's rules on a paper that may be [dark]: there it is as thin, but of the light ink. Colours stay. */
internal fun paperRule(tone: Color, dark: Boolean): Color =
    if (dark && tone.copy(alpha = 1f) == RuleInk) NightLook.ink.copy(alpha = tone.alpha) else tone

/**
 * Vector paper template backdrop shared across Çalışma Notları, Live Note Card, and Split Pane.
 * Draws crisp e-ink-tuned guides, covers, or aspect-fitted custom templates directly onto native Canvas.
 */
@Composable
fun PaperTemplateSurface(
    template: String,
    modifier: Modifier = Modifier,
    surfaceColor: Color = paperLook(template).lift,
    /** Pixels to a page unit for papers that repeat; by default half a dp, off the page shape. */
    tileUnitPx: Float? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .background(surfaceColor),
    ) {
        PaperTemplateBackdrop(
            template = template,
            surfaceColor = surfaceColor,
            modifier = Modifier.matchParentSize(),
            tileUnitPx = tileUnitPx,
        )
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
    val clean = hex.trim().removePrefix("#")
    if (clean.isEmpty()) return fallback
    val value = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        3 -> {
            val r = ((value shr 8) and 0xf).toInt() * 17
            val g = ((value shr 4) and 0xf).toInt() * 17
            val b = (value and 0xf).toInt() * 17
            Color(r, g, b)
        }
        6 -> Color((0xFF000000L or value).toInt())
        8 -> Color(value.toInt())
        else -> fallback
    }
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

