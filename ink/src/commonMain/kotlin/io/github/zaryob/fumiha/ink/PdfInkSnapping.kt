package io.github.zaryob.fumiha.ink

import io.github.zaryob.fumiha.ink.InkSample
import io.github.zaryob.fumiha.ink.encodeInkSamples
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class PageBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2

    fun union(other: PageBox) = PageBox(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))

    /** True when the middle of this box lies in [other], so a box reached only by a corner is left out. */
    fun middleIn(other: PageBox): Boolean = (left + right) / 2f in other.left..other.right && centerY in other.top..other.bottom
}

data class PdfTextWord(val text: String, val bounds: PageBox)

/** The words whose middle lies in [box], in the order they are given. */
fun List<PdfTextWord>.middleInside(box: PageBox): List<PdfTextWord> = filter { it.bounds.middleIn(box) }

data class PdfTextLine(
    val text: String,
    val bounds: PageBox?,
    val isFigure: Boolean = false,
    val words: List<PdfTextWord> = emptyList(),
)

data class PdfTextBlock(val lines: List<PdfTextLine>) {
    val text get() = lines.joinToString(" ") { it.text }
    val bounds get() = lines.mapNotNull { it.bounds }.reduceOrNull(PageBox::union)
    val figure get() = lines.singleOrNull()?.takeIf { it.isFigure }?.bounds
}

data class PdfTextLayout(val width: Int, val height: Int, val lines: List<PdfTextLine>)

fun orderPdfText(layout: PdfTextLayout): List<PdfTextBlock> {
    val lines = layout.lines.filter { it.text.isNotBlank() || it.isFigure }
    val positioned = lines.mapNotNull { line -> line.bounds?.let { PositionedLine(line, it) } }
    if (positioned.size != lines.size || positioned.isEmpty()) {
        return lines.map { PdfTextBlock(listOf(it)) }
    }
    val width = layout.width.toFloat()
    val heights = positioned.filterNot { it.line.isFigure }.map { it.bounds.height }.sorted()
    val lineHeight = heights.getOrNull(heights.size / 2) ?: return paragraphs(positioned, width, 0f)
    val gutter = findGutter(positioned, width, lineHeight)
    val sorted = positioned.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
    if (gutter == null) return paragraphs(sorted, width, lineHeight)
    return buildList {
        val band = mutableListOf<PositionedLine>()
        fun flushBand() {
            addAll(paragraphs(band.filter { it.bounds.right <= gutter }, width, lineHeight))
            addAll(paragraphs(band.filter { it.bounds.left >= gutter }, width, lineHeight))
            band.clear()
        }
        val fullWidth = sorted.filter { it.bounds.left < gutter && it.bounds.right > gutter }
        val remaining = sorted.filter { it.bounds.right <= gutter || it.bounds.left >= gutter }
        var index = 0
        for (line in fullWidth) {
            while (index < remaining.size && remaining[index].bounds.centerY < line.bounds.centerY) {
                band.add(remaining[index++])
            }
            flushBand()
            add(PdfTextBlock(listOf(line.line)))
        }
        band.addAll(remaining.drop(index))
        flushBand()
    }
}

private data class PositionedLine(val line: PdfTextLine, val bounds: PageBox)

private fun findGutter(lines: List<PositionedLine>, width: Float, lineHeight: Float): Float? {
    val margin = width * .012f
    return (32..68 step 2).mapNotNull { percent ->
        val x = width * percent / 100f
        val left = lines.filter { !it.line.isFigure && it.bounds.right <= x - margin && it.bounds.width >= width * .12f }
        val right = lines.filter { !it.line.isFigure && it.bounds.left >= x + margin && it.bounds.width >= width * .12f }
        if (left.size < 2 || right.size < 2) return@mapNotNull null
        val overlap = min(left.maxOf { it.bounds.bottom }, right.maxOf { it.bounds.bottom }) -
            max(left.minOf { it.bounds.top }, right.minOf { it.bounds.top })
        if (overlap < lineHeight * 1.5f) return@mapNotNull null
        val supportedLines = left.size + right.size
        if (supportedLines < lines.size * .55f) return@mapNotNull null
        val gap = right.minOf { it.bounds.left } - left.maxOf { it.bounds.right }
        x to (supportedLines + (gap - abs(x - width / 2)) / width)
    }.maxByOrNull { it.second }?.first
}

private fun paragraphs(lines: List<PositionedLine>, width: Float, typicalHeight: Float): List<PdfTextBlock> = buildList {
    var previous: PageBox? = null
    val paragraph = mutableListOf<PdfTextLine>()
    for (line in lines) {
        val bounds = line.bounds
        val before = previous
        if (line.line.isFigure) {
            if (paragraph.isNotEmpty()) add(PdfTextBlock(paragraph.toList()))
            paragraph.clear()
            previous = null
            add(PdfTextBlock(listOf(line.line)))
            continue
        }
        if (before != null && (bounds.top < before.top + typicalHeight * .5f ||
                bounds.top - before.bottom > typicalHeight * .85f ||
                abs(bounds.left - before.left) > width * .035f)
        ) {
            add(PdfTextBlock(paragraph.toList()))
            paragraph.clear()
        }
        paragraph.add(line.line)
        previous = bounds
    }
    if (paragraph.isNotEmpty()) add(PdfTextBlock(paragraph.toList()))
}

/**
 * Subdivides a multi-line paragraph block into equal horizontal row bands when individual PDF line
 * bounding boxes cannot be matched verbatim, preventing marks from snapping to the whole block.
 */
fun subdivideParagraphBox(paragraphText: List<String>, paragraphBox: PageBox): List<PdfTextLine> {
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
fun snapMarkToPdfTextLines(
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
                        val t = if (abs(denom) > 1e-4f) ((midY - ay) / denom).coerceIn(0f, 1f) else 0.5f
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
                snapped += abs(strokeMeanY - snapYLayout) to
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

data class CircleHighlightSegment(
    val samples: List<InkSample>,
    val pageWidth: Float,
)

/**
 * Turns a closed circle/oval loop in ink coordinates into one horizontal marker segment per
 * covered text line in [layout]. Returns empty when no text words lie inside the loop so a circle
 * drawn in a margin or over an illustration stays as ordinary ink.
 */
fun snapCircleToPdfTextLines(
    loopInk: List<Pair<Float, Float>>,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<CircleHighlightSegment> {
    if (loopInk.size < 3 || layout == null || layout.width <= 0 || layout.height <= 0 ||
        projectionHeightInk <= 0f || layout.lines.isEmpty()
    ) return emptyList()

    val sxInkToLayout = layout.width.toFloat() / READER_INK_WIDTH.toFloat()
    val syInkToLayout = layout.height.toFloat() / projectionHeightInk
    val loopLayout = loopInk.map { (x, y) -> x * sxInkToLayout to y * syInkToLayout }
    val loopMinX = loopLayout.minOf { it.first }
    val loopMaxX = loopLayout.maxOf { it.first }
    val loopMinY = loopLayout.minOf { it.second }
    val loopMaxY = loopLayout.maxOf { it.second }

    val candidateHeights = layout.lines.mapNotNull { line ->
        line.takeIf { !it.isFigure }?.bounds?.height?.takeIf { it > 0f }
    }.sorted()
    val medianHeight = candidateHeights.getOrNull(candidateHeights.size / 2) ?: 0f

    val segments = ArrayList<CircleHighlightSegment>()
    for (line in layout.lines) {
        if (line.isFigure) continue
        val lineBox = line.bounds ?: continue
        if (line.words.isEmpty() && candidateHeights.size >= 3 && medianHeight > 0f && lineBox.height > medianHeight * 2.2f) {
            continue
        }
        if (lineBox.right < loopMinX || lineBox.left > loopMaxX || lineBox.bottom < loopMinY || lineBox.top > loopMaxY) {
            continue
        }
        val box = if (line.words.isNotEmpty()) {
            val hitWords = line.words.filter { word ->
                val b = word.bounds
                b.width > 0f && b.height > 0f &&
                    pointInLoop(b.left + b.width * 0.2f, b.centerY, loopLayout) &&
                    pointInLoop(b.right - b.width * 0.2f, b.centerY, loopLayout)
            }
            if (hitWords.isEmpty()) continue
            hitWords.map { it.bounds }.reduce(PageBox::union)
        } else {
            val scan = scanlineSpanInLoop(lineBox.centerY, loopLayout) ?: continue
            val clippedLeft = max(lineBox.left, scan.first)
            val clippedRight = min(lineBox.right, scan.second)
            if (clippedRight - clippedLeft < max(lineBox.height * 0.4f, 8f)) continue
            PageBox(clippedLeft, lineBox.top, clippedRight, lineBox.bottom)
        }

        val pageWidth = (box.height / layout.width.toFloat() * READER_INK_WIDTH).coerceIn(10f, 90f)
        val rawStartX = (box.left / sxInkToLayout).coerceIn(0f, READER_INK_WIDTH.toFloat())
        val rawEndX = (box.right / sxInkToLayout).coerceIn(0f, READER_INK_WIDTH.toFloat())
        val yInk = (box.centerY / syInkToLayout).coerceIn(0f, projectionHeightInk)
        val inset = min((rawEndX - rawStartX) * 0.12f, pageWidth * 0.15f)
        val startX = rawStartX + inset
        val endX = rawEndX - inset
        if (endX - startX >= 2f) {
            segments += CircleHighlightSegment(listOf(InkSample(startX, yInk), InkSample(endX, yInk)), pageWidth)
        }
    }
    return segments.sortedBy { it.samples.first().y }
}

private fun scanlineSpanInLoop(y: Float, loop: List<Pair<Float, Float>>): Pair<Float, Float>? {
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var j = loop.lastIndex
    for (i in loop.indices) {
        val (xi, yi) = loop[i]
        val (xj, yj) = loop[j]
        if ((yi > y) != (yj > y) && abs(yj - yi) > 1e-4f) {
            val crossX = (xj - xi) * (y - yi) / (yj - yi) + xi
            if (crossX < minX) minX = crossX
            if (crossX > maxX) maxX = crossX
        }
        j = i
    }
    return if (minX.isFinite() && maxX.isFinite() && maxX > minX) minX to maxX else null
}

private val epubCircleBoxPattern =
    Regex("""\[\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*]""")

/**
 * Parses the JSON line boxes `[[left, top, right, bottom], ...]` (in EPUB view pixels) returned by
 * the EPUB circle-to-highlight script into marker [DemoStroke]s in ink coordinates.
 */
fun parseEpubCircleHighlightStrokes(
    rawJsResult: String?,
    projection: InkProjection,
    color: String,
    density: Float,
): List<DemoStroke> {
    if (rawJsResult.isNullOrBlank() || projection.width <= 0f || projection.height <= 0f) return emptyList()
    val safeDensity = density.coerceAtLeast(1f)
    val strokes = ArrayList<DemoStroke>()
    for (match in epubCircleBoxPattern.findAll(rawJsResult)) {
        val left = match.groupValues[1].toFloatOrNull() ?: continue
        val top = match.groupValues[2].toFloatOrNull() ?: continue
        val right = match.groupValues[3].toFloatOrNull() ?: continue
        val bottom = match.groupValues[4].toFloatOrNull() ?: continue
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) continue
        if (right <= left || bottom <= top) continue
        val pageWidth = ((bottom - top) / projection.width * READER_INK_WIDTH).coerceIn(10f, 90f)
        val rawStartX = ((left - projection.left) / projection.width * READER_INK_WIDTH).coerceIn(0f, READER_INK_WIDTH.toFloat())
        val rawEndX = ((right - projection.left) / projection.width * READER_INK_WIDTH).coerceIn(0f, READER_INK_WIDTH.toFloat())
        val yInk = (((top + bottom) * 0.5f - projection.top) / projection.height * READER_INK_HEIGHT).coerceIn(0f, READER_INK_HEIGHT.toFloat())
        val inset = min((rawEndX - rawStartX) * 0.12f, pageWidth * 0.15f)
        val startX = rawStartX + inset
        val endX = rawEndX - inset
        if (endX - startX >= 2f) {
            val widthDp = ((bottom - top) / safeDensity).coerceIn(8f, 40f)
            val samples = listOf(InkSample(startX, yInk), InkSample(endX, yInk))
            strokes += DemoStroke(widthDp, color, encodeInkSamples(samples), "marker", pageWidth)
        }
    }
    return strokes
}
