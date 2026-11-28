package io.github.zaryob.fumiha

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class PageBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2

    fun union(other: PageBox) = PageBox(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))
}

internal data class PdfTextLine(
    val text: String,
    val bounds: PageBox?,
    val isFigure: Boolean = false,
    val words: List<PdfTextWord> = emptyList(),
)

internal data class PdfTextBlock(val lines: List<PdfTextLine>) {
    val text get() = lines.joinToString(" ") { it.text }
    val bounds get() = lines.mapNotNull { it.bounds }.reduceOrNull(PageBox::union)
    val figure get() = lines.singleOrNull()?.takeIf { it.isFigure }?.bounds
}

internal data class PdfTextLayout(val width: Int, val height: Int, val lines: List<PdfTextLine>)

internal fun orderPdfText(layout: PdfTextLayout): List<PdfTextBlock> {
    val lines = layout.lines.filter { it.text.isNotBlank() || it.isFigure }
    val positioned = lines.mapNotNull { line -> line.bounds?.let { Positioned(line, it) } }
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
        val band = mutableListOf<Positioned>()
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

private data class Positioned(val line: PdfTextLine, val bounds: PageBox)

private fun findGutter(lines: List<Positioned>, width: Float, lineHeight: Float): Float? {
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

private fun paragraphs(lines: List<Positioned>, width: Float, typicalHeight: Float): List<PdfTextBlock> = buildList {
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
 * Splits a page into natural reading regions for article column mode: full-width spanning titles or
 * abstracts followed by left/right column bands separated by a vertical gutter, or a single full-page
 * fallback when no clear multi-column gutter exists.
 */
internal fun detectColumnRegions(pageWidth: Float, pageHeight: Float, layout: PdfTextLayout): List<PageBox> {
    if (pageWidth <= 0f || pageHeight <= 0f) return emptyList()
    val full = PageBox(0f, 0f, pageWidth, pageHeight)
    val positioned = layout.lines
        .filter { (it.text.isNotBlank() || it.isFigure) && it.bounds != null }
        .map { Positioned(it, it.bounds!!) }
    if (positioned.isEmpty()) return listOf(full)
    val heights = positioned.filterNot { it.line.isFigure }.map { it.bounds.height }.sorted()
    val lineHeight = heights.getOrNull(heights.size / 2) ?: return listOf(full)
    val gutter = findGutter(positioned, pageWidth, lineHeight) ?: return listOf(full)
    val pad = lineHeight * 0.6f
    val sorted = positioned.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
    val fullWidth = sorted.filter { it.bounds.width >= pageWidth * .62f || (it.bounds.left < gutter && it.bounds.right > gutter) }
    val columnLines = sorted.filter { it !in fullWidth }
    val regions = mutableListOf<PageBox>()

    fun boxFrom(items: List<Positioned>, clampLeft: Float, clampRight: Float): PageBox? {
        if (items.isEmpty()) return null
        val union = items.map { it.bounds }.reduce(PageBox::union)
        return PageBox(
            left = max(clampLeft, union.left - pad),
            top = max(0f, union.top - pad),
            right = min(clampRight, union.right + pad),
            bottom = min(pageHeight, union.bottom + pad),
        )
    }

    val spanTop = fullWidth.takeIf { it.isNotEmpty() }
    var colIndex = 0
    val currentBand = mutableListOf<Positioned>()
    fun flushBand() {
        boxFrom(currentBand.filter { it.bounds.right <= gutter }, 0f, gutter + pad)?.let(regions::add)
        boxFrom(currentBand.filter { it.bounds.left >= gutter }, max(0f, gutter - pad), pageWidth)?.let(regions::add)
        currentBand.clear()
    }

    val spanningGroup = mutableListOf<Positioned>()
    spanTop?.forEach { spanLine ->
        while (colIndex < columnLines.size && columnLines[colIndex].bounds.centerY < spanLine.bounds.centerY) {
            if (spanningGroup.isNotEmpty()) {
                boxFrom(spanningGroup, 0f, pageWidth)?.let(regions::add)
                spanningGroup.clear()
            }
            currentBand.add(columnLines[colIndex++])
        }
        flushBand()
        spanningGroup.add(spanLine)
    }
    if (spanningGroup.isNotEmpty()) {
        boxFrom(spanningGroup, 0f, pageWidth)?.let(regions::add)
    }
    currentBand.addAll(columnLines.drop(colIndex))
    flushBand()
    return regions.ifEmpty { listOf(full) }
}
