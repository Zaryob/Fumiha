package io.github.zaryob.fumiha.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

data class StrokeData(
    val width: Float,
    val color: String,
    val points: List<InkSample>,
    val kind: String,
    val pageWidth: Float = 0f,
    val dash: String = "",
    val text: String = "",
)
fun DrawScope.displayPoint(paper: InkSample, projection: InkProjection?) = Offset(
    (projection?.left ?: 0f) + paper.x / READER_INK_WIDTH * (projection?.width ?: size.width),
    (projection?.top ?: 0f) + paper.y / READER_INK_HEIGHT * (projection?.height ?: size.height),
)
fun DrawScope.drawVectorStrokeEntry(
    entry: StrokeData,
    displayed: List<Pair<Offset, Float?>>,
    displayWidth: Float,
    color: Color,
    multiplyStroke: Boolean,
    effect: PathEffect?,
    shapeDash: PathEffect?,
    isLassoPreview: Boolean,
    /** In as few points as show the same shape, for a stroke written into a file. */
    compact: Boolean = false,
) {
    if (entry.kind == "fill" && displayed.size >= 3) {
        val fillPath = Path().apply {
            displayed.forEachIndexed { index, (point, _) ->
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            close()
        }
        drawPath(
            fillPath,
            color,
            blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver,
        )
        return
    }
    val blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver
    if (usesPressureWidth(entry.kind) && displayed.any { it.second != null }) {
        val outline = if (!compact) pressureOutline(displayed, displayWidth) else CommonSoftwareInk.band(
            FloatArray(displayed.size) { displayed[it].first.x }, FloatArray(displayed.size) { displayed[it].first.y },
            FloatArray(displayed.size) { displayWidth * inkWidthFactor(displayed[it].second) / 2f }, compact = true,
        )
        drawPath(outline, color, blendMode = blendMode)
    } else if (displayed.size == 1) {
        drawCircle(color, displayWidth / 2f, displayed.first().first, blendMode = blendMode)
    } else {
        val shown = if (!compact) displayed else CommonSoftwareInk.keptPoints(
            FloatArray(displayed.size) { displayed[it].first.x }, FloatArray(displayed.size) { displayed[it].first.y }, null,
        ).map { displayed[it] }
        val line = Path().apply {
            shown.forEachIndexed { index, (point, _) ->
                if (index == 0) moveTo(point.x, point.y)
                if (index > 0 || shown.size == 1) lineTo(point.x, point.y)
            }
        }
        drawPath(
            line,
            color,
            style = Stroke(
                width = displayWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = effect ?: shapeDash,
            ),
            blendMode = blendMode,
        )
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
