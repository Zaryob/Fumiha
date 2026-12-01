package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.inkSheetPage
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.inkMultipliesOntoPage
import io.github.zaryob.fumiha.prototype.data.inkStrokeOpacity
import io.github.zaryob.fumiha.prototype.data.shapeDashIntervals
import io.github.zaryob.fumiha.prototype.data.parseStrokePoints
import org.json.JSONArray
import java.io.OutputStream

internal fun writeInkPdf(
    context: Context,
    title: String,
    savedInk: Map<String, String>,
    output: OutputStream,
) {
    val pages = savedInk.mapNotNull { (slot, raw) ->
        val paperNumber = if (slot == "notebook") Int.MAX_VALUE else slot.toIntOrNull() ?: return@mapNotNull null
        val strokes = runCatching { JSONArray(raw) }.getOrNull() ?: return@mapNotNull null
        val label = if (slot == "notebook") context.getString(R.string.tools_notes_export_ink_notebook)
        else context.getString(R.string.tools_notes_export_page, inkSheetPage(paperNumber))
        if (paperNumber > 0 && strokes.length() > 0) InkPdfPage(paperNumber, label, strokes) else null
    }.sortedBy { it.order }
    require(pages.isNotEmpty())

    val pdf = PdfDocument()
    try {
        for ((index, inkPage) in pages.withIndex()) {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
            try {
                drawInkPage(page.canvas, title, inkPage)
            } finally {
                pdf.finishPage(page)
            }
        }
        pdf.writeTo(output)
    } finally {
        pdf.close()
    }
}

private data class InkPdfPage(val order: Int, val label: String, val strokes: JSONArray)

private fun drawInkPage(canvas: Canvas, title: String, page: InkPdfPage) {
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 14f
    }
    canvas.drawColor(Color.WHITE)
    val titleLength = headerPaint.breakText(title, true, 523f, null)
    canvas.drawText(title, 0, titleLength, 36f, 44f, headerPaint)
    canvas.drawText(page.label, 36f, 65f, headerPaint)

    val defaultAspect = READER_INK_WIDTH.toFloat() / READER_INK_HEIGHT
    val aspect = (0 until page.strokes.length()).firstNotNullOfOrNull { index ->
        page.strokes.optJSONObject(index)?.optDouble("paperAspect")?.toFloat()?.takeIf { it in 0.1f..10f }
    } ?: defaultAspect
    val width = minOf(523f, 730f * aspect)
    val height = width / aspect
    val left = (595f - width) / 2
    val top = 76f + (730f - height) / 2
    canvas.save()
    canvas.clipRect(left, top, left + width, top + height)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    for (index in 0 until page.strokes.length()) {
        val stroke = page.strokes.optJSONObject(index) ?: continue
        val points = parseStrokePoints(stroke.optString("pts")).filter { (x, y) -> x.isFinite() && y.isFinite() }
        val first = points.firstOrNull() ?: continue
        val color = stroke.optString("c")
        val kind = stroke.optString("kind")
        val thickness = stroke.optDouble("pageWidth").takeIf { it.isFinite() && it > 0 }
            ?: stroke.optDouble("w").takeIf { it.isFinite() && it > 0 }
            ?: continue
        val hex = if (color.length == 4 && color.startsWith('#')) {
            color.substring(1).map { "$it$it" }.joinToString("", prefix = "#")
        } else color
        paint.color = runCatching { Color.parseColor(hex) }.getOrDefault(Color.BLACK)
        val storedWidth = stroke.optDouble("w", thickness).toFloat()
        paint.alpha = (255 * inkStrokeOpacity(kind, storedWidth)).toInt()
        paint.strokeWidth = thickness.toFloat() * width / READER_INK_WIDTH
        paint.strokeCap = Paint.Cap.ROUND
        // A dotted or dashed shape keeps its line style on paper.
        paint.pathEffect = shapeDashIntervals(stroke.optString("dash"), paint.strokeWidth)
            ?.let { android.graphics.DashPathEffect(it, 0f) }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            paint.blendMode = if (inkMultipliesOntoPage(kind)) android.graphics.BlendMode.MULTIPLY else null
        }
        val x = left + first.first * width / READER_INK_WIDTH
        val y = top + first.second * height / READER_INK_HEIGHT
        val textBody = stroke.optString("text")
        when {
            kind == "textbox" && textBody.isNotBlank() -> {
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                paint.textSize = (storedWidth * 1.8f * width / READER_INK_WIDTH).coerceAtLeast(8f)
                val lineStep = paint.textSize * 1.25f
                textBody.lines().forEachIndexed { idx, line ->
                    canvas.drawText(line, x, y + idx * lineStep, paint)
                }
            }
            kind == "fill" && points.size >= 3 -> {
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                val path = Path().apply {
                    moveTo(x, y)
                    for ((px, py) in points.drop(1)) lineTo(left + px * width / READER_INK_WIDTH, top + py * height / READER_INK_HEIGHT)
                    close()
                }
                canvas.drawPath(path, paint)
            }
            points.size == 1 -> {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x, y, paint.strokeWidth / 2f, paint)
            }
            else -> {
                paint.style = Paint.Style.STROKE
                val path = Path().apply {
                    moveTo(x, y)
                    for ((px, py) in points.drop(1)) lineTo(left + px * width / READER_INK_WIDTH, top + py * height / READER_INK_HEIGHT)
                }
                canvas.drawPath(path, paint)
            }
        }
    }
    canvas.restore()
}
