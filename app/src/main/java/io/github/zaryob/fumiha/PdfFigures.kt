package io.github.zaryob.fumiha

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal data class PdfRowGap(val left: Float, val right: Float, val textFraction: Float)

internal fun PdfTextLayout.columnGaps(raster: PdfRaster): Map<Int, PdfRowGap> {
    val bitmap = raster.bitmap
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val sx = bitmap.width.toFloat() / width
    val sy = bitmap.height.toFloat() / height
    val gaps = lines.mapIndexedNotNull { index, line ->
        val box = line.bounds ?: return@mapIndexedNotNull null
        if (box.left > width * .43f || box.right < width * .57f || box.width < width * .36f) return@mapIndexedNotNull null
        val left = floor(box.left * sx).toInt().coerceIn(0, bitmap.width)
        val right = ceil(box.right * sx).toInt().coerceIn(left, bitmap.width)
        val top = floor(box.top * sy).toInt().coerceIn(0, bitmap.height)
        val bottom = ceil(box.bottom * sy).toInt().coerceIn(top, bitmap.height)
        var previous = -1
        var gapStart = 0
        var gapEnd = 0
        for (x in left until right) {
            if ((top until bottom).none { y -> isInk(pixels[y * bitmap.width + x]) }) continue
            if (previous >= 0 && x - previous > gapEnd - gapStart &&
                (x + previous) / 2f in bitmap.width * .3f..bitmap.width * .7f
            ) {
                gapStart = previous
                gapEnd = x
            }
            previous = x
        }
        if (gapEnd - gapStart < bitmap.width * .04f) return@mapIndexedNotNull null
        val fraction = (gapStart - left).toFloat() / ((gapStart - left) + (right - gapEnd))
        index to PdfRowGap(gapStart / sx, gapEnd / sx, fraction)
    }
    return gaps.filter { (_, gap) ->
        gaps.count { (_, other) -> minOf(gap.right, other.right) > maxOf(gap.left, other.left) } >= 2
    }.toMap()
}

private fun isInk(color: Int): Boolean =
    3 * (color ushr 16 and 255) + 6 * (color ushr 8 and 255) + (color and 255) < 1850

internal fun PdfTextLayout.withFigures(raster: PdfRaster): PdfTextLayout {
    if (lines.any { it.bounds == null }) return this
    val scale = minOf(1f, 384f / maxOf(raster.bitmap.width, raster.bitmap.height))
    val sample = if (scale == 1f) raster.bitmap else Bitmap.createScaledBitmap(
        raster.bitmap, (raster.bitmap.width * scale).roundToInt().coerceAtLeast(1),
        (raster.bitmap.height * scale).roundToInt().coerceAtLeast(1), true,
    )
    try {
        return copy(lines = lines + findFigures(sample, width, height, lines.mapNotNull { it.bounds })
            .map { PdfTextLine("", it, isFigure = true) })
    } finally {
        if (sample !== raster.bitmap) sample.recycle()
    }
}

private fun findFigures(bitmap: Bitmap, pageWidth: Int, pageHeight: Int, text: List<PageBox>): List<PageBox> {
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val scaleX = width.toFloat() / pageWidth
    val scaleY = height.toFloat() / pageHeight
    for (box in text) {
        val left = (floor(box.left * scaleX).toInt() - 2).coerceIn(0, width)
        val right = (ceil(box.right * scaleX).toInt() + 2).coerceIn(left, width)
        val top = (floor(box.top * scaleY).toInt() - 2).coerceIn(0, height)
        val bottom = (ceil(box.bottom * scaleY).toInt() + 2).coerceIn(top, height)
        for (y in top until bottom) pixels.fill(-1, y * width + left, y * width + right)
    }

    val tile = 4
    val columns = (width + tile - 1) / tile
    val rows = (height + tile - 1) / tile
    val occupied = BooleanArray(columns * rows)
    for (y in tile until height - tile) {
        for (x in tile until width - tile) {
            if (isInk(pixels[y * width + x])) occupied[(y / tile) * columns + x / tile] = true
        }
    }

    val queue = IntArray(occupied.size)
    return buildList {
        for (start in occupied.indices) {
            if (!occupied[start]) continue
            var read = 0
            var end = 1
            queue[0] = start
            occupied[start] = false
            var left = columns
            var right = 0
            var top = rows
            var bottom = 0
            while (read < end) {
                val index = queue[read++]
                val x = index % columns
                val y = index / columns
                left = minOf(left, x)
                right = maxOf(right, x + 1)
                top = minOf(top, y)
                bottom = maxOf(bottom, y + 1)
                for (ny in maxOf(0, y - 1)..minOf(rows - 1, y + 1)) {
                    for (nx in maxOf(0, x - 1)..minOf(columns - 1, x + 1)) {
                        val neighbor = ny * columns + nx
                        if (!occupied[neighbor]) continue
                        occupied[neighbor] = false
                        queue[end++] = neighbor
                    }
                }
            }
            val spanX = right - left
            val spanY = bottom - top
            if (spanX < maxOf(5, columns / 10) || spanY < 4 || end < 12) continue
            if (text.isNotEmpty() && spanX * spanY > columns * rows * .72f) continue
            add(PageBox(
                maxOf(0, left * tile - tile) / scaleX, maxOf(0, top * tile - tile) / scaleY,
                minOf(width, right * tile + tile) / scaleX, minOf(height, bottom * tile + tile) / scaleY,
            ))
        }
    }
}
