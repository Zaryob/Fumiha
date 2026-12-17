package io.github.zaryob.fumiha

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Splits landscape two-page PDF scans into individual cropped halves, locating the spine gutter
 * near the center of the page (whether bright paper or a dark vertical spine shadow) and cropping
 * each half independently. Portrait pages fall back to normal whole-page auto-cropping.
 */
internal object PdfSpreadSplit {
    fun isSpreadPage(pageWidth: Float, pageHeight: Float): Boolean = pageWidth > pageHeight * 1.05f

    /**
     * Finds the normalized horizontal split position in `[0.42f, 0.58f]`. Handles both clean
     * white center gutters and dark full-height spine shadow bands.
     */
    fun findSpineGutter(pixels: IntArray, width: Int, height: Int): Float {
        if (width < 16 || height < 8 || pixels.size < width * height) return 0.5f

        val paperLuma = estimateCenterPaperLuma(pixels, width, height)
        val inkCeiling = min(230, (paperLuma - 28).coerceAtLeast(60))

        val xMin = (width * 0.42f).roundToInt().coerceIn(2, width - 3)
        val xMax = (width * 0.58f).roundToInt().coerceIn(xMin + 1, width - 2)
        val colInk = IntArray(width)
        for (x in xMin..xMax) {
            var count = 0
            for (y in 0 until height) {
                if (PdfAutoCrop.pixelLuma(pixels[y * width + x]) < inkCeiling) count++
            }
            colInk[x] = count
        }

        // If a dark vertical spine shadow spans >= 85% of the page height inside the center band
        // and is flanked by lower-ink inner margins, split right down the middle of that spine band.
        val spineBandThreshold = (height * 0.85f).roundToInt()
        val flankLimit = (height * 0.30f).roundToInt()
        var bestSpineStart = -1
        var bestSpineEnd = -1
        var runStart = -1
        for (x in xMin..xMax) {
            if (colInk[x] >= spineBandThreshold) {
                if (runStart == -1) runStart = x
            } else if (runStart != -1) {
                val end = x - 1
                val leftOk = runStart == 0 || colInk[runStart - 1] < flankLimit
                val rightOk = end + 1 >= width || colInk[end + 1] < flankLimit
                if (leftOk && rightOk && end - runStart >= bestSpineEnd - bestSpineStart) {
                    bestSpineStart = runStart
                    bestSpineEnd = end
                }
                runStart = -1
            }
        }
        if (runStart != -1) {
            val leftOk = runStart == 0 || colInk[runStart - 1] < flankLimit
            val rightOk = xMax + 1 >= width || colInk[xMax + 1] < flankLimit
            if (leftOk && rightOk && xMax - runStart >= bestSpineEnd - bestSpineStart) {
                bestSpineStart = runStart
                bestSpineEnd = xMax
            }
        }
        if (bestSpineStart != -1 && bestSpineEnd - bestSpineStart <= max(2, (width * 0.08f).roundToInt())) {
            val mid = (bestSpineStart + bestSpineEnd + 1) / 2f
            return (mid / width).coerceIn(0.42f, 0.58f)
        }

        // Otherwise pick the midpoint of the widest minimal-ink gutter run closest to 0.5.
        var minInk = Int.MAX_VALUE
        for (x in xMin..xMax) minInk = min(minInk, colInk[x])
        val tolerance = max(minInk + max(1, height / 64), minInk)
        var bestRunCenter = width / 2f
        var bestRunLen = -1
        var curStart = -1
        for (x in xMin..xMax) {
            if (colInk[x] <= tolerance) {
                if (curStart == -1) curStart = x
            } else if (curStart != -1) {
                val len = x - curStart
                val center = (curStart + x) / 2f
                if (len > bestRunLen || (len == bestRunLen && abs(center - width / 2f) < abs(bestRunCenter - width / 2f))) {
                    bestRunLen = len
                    bestRunCenter = center
                }
                curStart = -1
            }
        }
        if (curStart != -1) {
            val len = xMax + 1 - curStart
            val center = (curStart + xMax + 1) / 2f
            if (len > bestRunLen || (len == bestRunLen && abs(center - width / 2f) < abs(bestRunCenter - width / 2f))) {
                bestRunCenter = center
            }
        }
        return (bestRunCenter / width).coerceIn(0.42f, 0.58f)
    }

    /**
     * Crops the requested reading half (`0` = first page in reading order, `1` = second page) of a
     * landscape spread, or the whole page when portrait.
     */
    fun splitHalfBounds(
        pixels: IntArray,
        sampleWidth: Int,
        sampleHeight: Int,
        pageWidth: Float,
        pageHeight: Float,
        halfIndex: Int,
        rtl: Boolean = false,
    ): PageBox {
        if (!isSpreadPage(pageWidth, pageHeight)) {
            return PdfAutoCrop.detectContentBounds(pixels, sampleWidth, sampleHeight, pageWidth, pageHeight)
        }
        val gutterNorm = findSpineGutter(pixels, sampleWidth, sampleHeight)
        val gutterSampleX = (gutterNorm * sampleWidth).roundToInt().coerceIn(4, sampleWidth - 4)
        val gutterPageX = gutterNorm * pageWidth
        val wantRight = (halfIndex % 2 == 1) xor rtl
        return if (!wantRight) {
            PdfAutoCrop.detectContentBoundsInRegion(
                pixels = pixels,
                stride = sampleWidth,
                regionLeft = 0,
                regionTop = 0,
                regionRight = gutterSampleX,
                regionBottom = sampleHeight,
                targetLeft = 0f,
                targetTop = 0f,
                targetRight = gutterPageX,
                targetBottom = pageHeight,
            )
        } else {
            PdfAutoCrop.detectContentBoundsInRegion(
                pixels = pixels,
                stride = sampleWidth,
                regionLeft = gutterSampleX,
                regionTop = 0,
                regionRight = sampleWidth,
                regionBottom = sampleHeight,
                targetLeft = gutterPageX,
                targetTop = 0f,
                targetRight = pageWidth,
                targetBottom = pageHeight,
            )
        }
    }

    private fun estimateCenterPaperLuma(pixels: IntArray, w: Int, h: Int): Int {
        val samples = IntArray(128)
        var count = 0
        val stepY = max(1, h / 16)
        val stepX = max(1, w / 16)
        for (y in 0 until h step stepY) {
            if (count < samples.size) samples[count++] = PdfAutoCrop.pixelLuma(pixels[y * w + (w * 0.04f).roundToInt()])
            if (count < samples.size) samples[count++] = PdfAutoCrop.pixelLuma(pixels[y * w + (w * 0.96f).roundToInt().coerceAtMost(w - 1)])
        }
        for (x in 0 until w step stepX) {
            if (count < samples.size) samples[count++] = PdfAutoCrop.pixelLuma(pixels[(h * 0.04f).roundToInt() * w + x])
            if (count < samples.size) samples[count++] = PdfAutoCrop.pixelLuma(pixels[(h * 0.96f).roundToInt().coerceAtMost(h - 1) * w + x])
        }
        if (count == 0) return 255
        val slice = samples.copyOf(count)
        slice.sort()
        return slice[(count * 3) / 4].coerceIn(100, 255)
    }
}
