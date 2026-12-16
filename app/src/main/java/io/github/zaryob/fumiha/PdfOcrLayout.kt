package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.reader.PdfOcrMode

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PdfOcrOptions(
    val mode: PdfOcrMode = PdfOcrMode.AUTO,
    val divisionPercent: Int = 50,
    val force: Boolean = false,
)

internal fun detectPdfOcrDivision(bitmap: Bitmap): Float? {
    if (bitmap.width < bitmap.height * 1.15f) return null
    val preview = Bitmap.createScaledBitmap(bitmap, 180, 120, true)
    try {
        val pixels = IntArray(preview.width * preview.height)
        preview.getPixels(pixels, 0, preview.width, 0, 0, preview.width, preview.height)
        val dark = IntArray(preview.width)
        for (y in 12 until 108) for (x in dark.indices) {
            val pixel = pixels[y * preview.width + x]
            if (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel) < 510) dark[x]++
        }
        val center = dark.size / 2
        val leftInk = dark.slice(25..60).average()
        val rightInk = dark.slice(119..154).average()
        val flank = minOf(leftInk, rightInk)
        if (flank < 2.0) return null
        val gutter = (center - 24..center + 24).minBy { x ->
            (dark[x - 1] + dark[x] + dark[x + 1]) / 3f + abs(x - center) * .035f
        }
        val gapInk = (dark[gutter - 1] + dark[gutter] + dark[gutter + 1]) / 3f
        return (gutter.toFloat() / preview.width).takeIf { gapInk < flank * .35 }
    } finally {
        if (preview !== bitmap) preview.recycle()
    }
}

internal fun pdfOcrSplitPoint(width: Int, fraction: Float): Int =
    (width * fraction).roundToInt().coerceIn(1, width - 1)

/** Uses full-page OCR when the lines already fall on separate leaves. */
internal fun orderSeparatedOcrLines(
    width: Int, height: Int, split: Int, lines: List<PdfTextLine>,
): List<PdfTextBlock>? {
    val left = mutableListOf<PdfTextLine>()
    val right = mutableListOf<PdfTextLine>()
    val tolerance = width * .012f
    for (line in lines) {
        val bounds = line.bounds ?: return null
        val center = (bounds.left + bounds.right) / 2
        when {
            center < split && bounds.right <= split + tolerance -> left.add(line)
            center >= split && bounds.left >= split - tolerance -> right.add(line)
            else -> return null
        }
    }
    if (left.size < 2 || right.size < 2) return null
    return orderPdfText(PdfTextLayout(width, height, left)) + orderPdfText(PdfTextLayout(width, height, right))
}
