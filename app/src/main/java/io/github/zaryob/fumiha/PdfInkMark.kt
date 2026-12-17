package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.parseStrokePoints
import kotlin.math.max
import kotlin.math.min

internal class PdfInkMark(stroke: DemoStroke, width: Float, height: Float) {
    private val parts = parseStrokePoints(stroke.pts)
        .filter { (x, y) -> x.isFinite() && y.isFinite() }
        .map { (x, y) -> x / READER_INK_WIDTH * width to y / READER_INK_HEIGHT * height }
        .zipWithNext()
    private val radius = (stroke.pageWidth / READER_INK_WIDTH * width / 2).coerceAtLeast(1f)
    private val underline = stroke.kind == "underline"

    fun hit(x: Float, y: Float, slop: Float): Boolean {
        val tolerance = max(radius, slop)
        return intersects(PageBox(x - tolerance, y - tolerance, x + tolerance, y + tolerance))
    }

    fun covers(box: PageBox): Boolean {
        if (box.width <= 0 || box.height <= 0) return false
        val trim = min(2f, box.width * 0.16f)
        val area = if (underline) {
            PageBox(box.left + trim, box.centerY, box.right - trim, box.bottom + max(radius, box.height * 0.45f))
        } else {
            val vertical = min(radius, box.height * .25f)
            PageBox(box.left + trim, box.top - vertical, box.right - trim, box.bottom + vertical)
        }
        return intersects(area)
    }

    private fun intersects(box: PageBox): Boolean = parts.any { (from, to) ->
        val dx = to.first - from.first
        val dy = to.second - from.second
        var earliest = 0f
        var latest = 1f
        fun clip(origin: Float, delta: Float, minEdge: Float, maxEdge: Float): Boolean {
            if (delta == 0f) return origin in minEdge..maxEdge
            val a = (minEdge - origin) / delta
            val b = (maxEdge - origin) / delta
            earliest = max(earliest, min(a, b))
            latest = min(latest, max(a, b))
            return earliest <= latest
        }
        clip(from.first, dx, box.left, box.right) && clip(from.second, dy, box.top, box.bottom)
    }
}

internal typealias PdfTextWord = io.github.zaryob.fumiha.prototype.data.PdfTextWord

internal fun PdfPageText.wordsUnder(mark: PdfInkMark): List<PdfTextWord> = wordsUnder(listOf(mark))

internal fun PdfPageText.wordsUnder(marks: List<PdfInkMark>): List<PdfTextWord> =
    blocks.flatMap { block -> block.lines.flatMap(PdfTextLine::words) }.filter { word -> marks.any { it.covers(word.bounds) } }
