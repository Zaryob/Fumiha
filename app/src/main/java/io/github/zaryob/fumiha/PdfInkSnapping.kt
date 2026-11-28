package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.snapLinearMarkPoints
import kotlin.math.max
import kotlin.math.min

/**
 * Subdivides a multi-line paragraph block into equal horizontal row bands when individual PDF line
 * bounding boxes cannot be matched verbatim, preventing marks from snapping to the whole block.
 */
internal fun subdivideParagraphBox(paragraphText: List<String>, paragraphBox: PageBox): List<PdfTextLine> {
    if (paragraphText.isEmpty() || paragraphBox.height <= 0f) return emptyList()
    val count = paragraphText.size
    val rowHeight = paragraphBox.height / count
    return paragraphText.mapIndexed { index, text ->
        val top = paragraphBox.top + index * rowHeight
        val bottom = if (index == count - 1) paragraphBox.bottom else paragraphBox.top + (index + 1) * rowHeight
        PdfTextLine(text, PageBox(paragraphBox.left, top, paragraphBox.right, bottom))
    }
}

/**
 * Snaps freehand "underline" or "strike" strokes to the baseline/midline of spanned PDF text words.
 * Multi-line drags produce one horizontal segment per covered line; strokes outside text fall back
 * to clean geometric straightening via [snapLinearMarkPoints].
 */
internal fun snapMarkToPdfTextLines(
    samples: List<InkSample>,
    tool: String,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<List<InkSample>> {
    if (tool != "underline" && tool != "strike") return listOf(samples)
    if (samples.size < 2) return emptyList()
    if (layout != null && layout.width > 0 && layout.height > 0 && projectionHeightInk > 0f && layout.lines.isNotEmpty()) {
        val sxInkToLayout = layout.width.toFloat() / READER_INK_WIDTH.toFloat()
        val syInkToLayout = layout.height.toFloat() / projectionHeightInk
        val layoutPts = samples.map { it.x * sxInkToLayout to it.y * syInkToLayout }
        val strokeMinX = layoutPts.minOf { it.first }
        val strokeMaxX = layoutPts.maxOf { it.first }
        val strokeMinY = layoutPts.minOf { it.second }
        val strokeMaxY = layoutPts.maxOf { it.second }

        val candidateHeights = layout.lines.mapNotNull { line ->
            line.takeIf { !it.isFigure }?.bounds?.height?.takeIf { it > 0f }
        }.sorted()
        val medianHeight = candidateHeights.getOrNull(candidateHeights.size / 2) ?: 0f

        // A stroke that stays within about one line of text marks one line only: the tolerance
        // bands of neighbouring lines overlap, so the nearest line wins instead of all of them.
        val strokeMeanY = layoutPts.map { it.second }.average().toFloat()
        val singleLine = medianHeight > 0f && strokeMaxY - strokeMinY <= medianHeight * 1.1f
        val snapped = ArrayList<Pair<Float, List<InkSample>>>()
        for (line in layout.lines) {
            if (line.isFigure) continue
            val words = line.words
            val lineBox = line.bounds ?: continue
            // Reject unsplit multi-line paragraph containers when median line height is clear.
            if (words.isEmpty() && candidateHeights.size >= 3 && medianHeight > 0f && lineBox.height > medianHeight * 2.2f) {
                continue
            }
            val lh = max(lineBox.height, 8f)
            val topTol = if (tool == "underline") lh * 0.25f else lh * 0.35f
            val botTol = if (tool == "underline") lh * 0.75f else lh * 0.35f
            if (strokeMaxY < lineBox.top - topTol || strokeMinY > lineBox.bottom + botTol) continue

            // Find horizontal extent along this line from samples whose Y falls inside this line's band.
            val bandSamplesX = ArrayList<Float>()
            for (i in layoutPts.indices) {
                val (px, py) = layoutPts[i]
                if (py in (lineBox.top - topTol)..(lineBox.bottom + botTol)) {
                    bandSamplesX += px
                }
                if (i > 0) {
                    val (ax, ay) = layoutPts[i - 1]
                    val midY = (lineBox.top + lineBox.bottom) * 0.5f
                    if ((ay <= midY && py >= midY) || (ay >= midY && py <= midY)) {
                        val denom = py - ay
                        val t = if (kotlin.math.abs(denom) > 1e-4f) ((midY - ay) / denom).coerceIn(0f, 1f) else 0.5f
                        bandSamplesX += ax + (px - ax) * t
                    }
                }
            }
            val spanMinX = (bandSamplesX.minOrNull() ?: strokeMinX)
            val spanMaxX = (bandSamplesX.maxOrNull() ?: strokeMaxX)
            val padX = lh * 0.25f

            val hitWords = words.filter { word ->
                val b = word.bounds
                b.right >= spanMinX - padX && b.left <= spanMaxX + padX &&
                    b.bottom >= lineBox.top - topTol && b.top <= lineBox.bottom + botTol
            }
            val (segLeft, segRight, segTop, segBottom) = if (hitWords.isNotEmpty()) {
                val box = hitWords.map { it.bounds }.reduce(PageBox::union)
                listOf(box.left, box.right, box.top, box.bottom)
            } else if (lineBox.right >= spanMinX - padX && lineBox.left <= spanMaxX + padX) {
                val clippedLeft = max(lineBox.left, min(spanMinX, spanMaxX))
                val clippedRight = min(lineBox.right, max(spanMinX, spanMaxX))
                if (clippedRight - clippedLeft < lh * 0.4f) continue
                listOf(clippedLeft, clippedRight, lineBox.top, lineBox.bottom)
            } else continue

            val wordH = max(segBottom - segTop, 6f)
            val snapYLayout = if (tool == "underline") {
                segBottom + max(1f, wordH * 0.08f)
            } else {
                (segTop + segBottom) * 0.52f
            }
            val startXInk = segLeft / sxInkToLayout
            val endXInk = segRight / sxInkToLayout
            val yInk = (snapYLayout / syInkToLayout).coerceIn(0f, projectionHeightInk)
            if (endXInk - startXInk >= 2f) {
                snapped += kotlin.math.abs(strokeMeanY - snapYLayout) to
                    listOf(InkSample(startXInk, yInk), InkSample(endXInk, yInk))
            }
        }
        if (snapped.isNotEmpty()) {
            return if (singleLine) listOf(snapped.minBy { it.first }.second) else snapped.map { it.second }
        }
    }

    val straight = snapLinearMarkPoints(samples.map { it.x to it.y }, tool)
    return if (straight.size >= 2) listOf(straight.map { (x, y) -> InkSample(x, y) }) else emptyList()
}
