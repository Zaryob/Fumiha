package io.github.zaryob.fumiha.pdf

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Finds the inked area of a rendered page sample so wide scanner or publisher margins can be
 * trimmed cleanly. Estimates paper brightness from the outer strips so yellowed or grey scans
 * still crop, skips thin dark scanner edge lines separated by clean paper, and enforces a minimum
 * box so sparse chapter-ending pages never blow up to fill the screen.
 */
internal object PdfAutoCrop {
    fun detectContentBounds(
        pixels: IntArray,
        sampleWidth: Int,
        sampleHeight: Int,
        pageWidth: Float,
        pageHeight: Float,
    ): PageBox = detectContentBoundsInRegion(
        pixels = pixels,
        stride = sampleWidth,
        regionLeft = 0,
        regionTop = 0,
        regionRight = sampleWidth,
        regionBottom = sampleHeight,
        targetLeft = 0f,
        targetTop = 0f,
        targetRight = pageWidth,
        targetBottom = pageHeight,
    )

    internal fun detectContentBoundsInRegion(
        pixels: IntArray,
        stride: Int,
        regionLeft: Int,
        regionTop: Int,
        regionRight: Int,
        regionBottom: Int,
        targetLeft: Float,
        targetTop: Float,
        targetRight: Float,
        targetBottom: Float,
    ): PageBox {
        val full = PageBox(targetLeft, targetTop, targetRight, targetBottom)
        val regionW = regionRight - regionLeft
        val regionH = regionBottom - regionTop
        val targetW = targetRight - targetLeft
        val targetH = targetBottom - targetTop
        if (regionW < 8 || regionH < 8 || stride < regionRight || pixels.size < regionBottom * stride || targetW <= 0f || targetH <= 0f) {
            return full
        }

        val paperLuma = estimatePaperLuminance(pixels, stride, regionLeft, regionTop, regionRight, regionBottom)
        val inkCeiling = min(230, (paperLuma - 28).coerceAtLeast(60))

        val rows = IntArray(regionH)
        val cols = IntArray(regionW)
        for (y in 0 until regionH) {
            val rowOffset = (regionTop + y) * stride + regionLeft
            for (x in 0 until regionW) {
                if (pixelLuma(pixels[rowOffset + x]) < inkCeiling) {
                    rows[y]++
                    cols[x]++
                }
            }
        }

        val minColInk = max(2, regionH / 96)
        val minRowInk = max(2, regionW / 96)
        val maxBorderX = max(3, regionW / 30)
        val maxBorderY = max(3, regionH / 30)

        val leftIdx = findStartIgnoringBorder(cols, minColInk, maxBorderX)
        val rightIdx = findEndIgnoringBorder(cols, minColInk, maxBorderX)
        val topIdx = findStartIgnoringBorder(rows, minRowInk, maxBorderY)
        val bottomIdx = findEndIgnoringBorder(rows, minRowInk, maxBorderY)

        if (leftIdx == -1 || topIdx == -1 || rightIdx <= leftIdx + 3 || bottomIdx <= topIdx + 3) {
            return full
        }

        val rawW = rightIdx - leftIdx + 1
        val rawH = bottomIdx - topIdx + 1
        if (rawW >= regionW * 0.96f && rawH >= regionH * 0.96f) {
            return full
        }

        val padX = targetW * 0.025f
        val padY = targetH * 0.025f
        var left = (targetLeft + leftIdx.toFloat() / regionW * targetW - padX).coerceAtLeast(targetLeft)
        var right = (targetLeft + (rightIdx + 1).toFloat() / regionW * targetW + padX).coerceAtMost(targetRight)
        var top = (targetTop + topIdx.toFloat() / regionH * targetH - padY).coerceAtLeast(targetTop)
        var bottom = (targetTop + (bottomIdx + 1).toFloat() / regionH * targetH + padY).coerceAtMost(targetBottom)

        val minWidth = targetW * 0.35f
        if (right - left < minWidth) {
            val center = (left + right) / 2f
            left = (center - minWidth / 2f).coerceAtLeast(targetLeft)
            right = (left + minWidth).coerceAtMost(targetRight)
            left = (right - minWidth).coerceAtLeast(targetLeft)
        }
        val minHeight = targetH * 0.25f
        if (bottom - top < minHeight) {
            val center = (top + bottom) / 2f
            top = (center - minHeight / 2f).coerceAtLeast(targetTop)
            bottom = (top + minHeight).coerceAtMost(targetBottom)
            top = (bottom - minHeight).coerceAtLeast(targetTop)
        }

        return PageBox(left, top, right, bottom)
    }

    internal fun pixelLuma(argb: Int): Int {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    private fun estimatePaperLuminance(
        pixels: IntArray,
        stride: Int,
        regionLeft: Int,
        regionTop: Int,
        regionRight: Int,
        regionBottom: Int,
    ): Int {
        val w = regionRight - regionLeft
        val h = regionBottom - regionTop
        val samples = IntArray(256)
        var count = 0
        val xStart = regionLeft + (w * 0.02f).roundToInt().coerceAtLeast(1)
        val xEnd = regionRight - (w * 0.02f).roundToInt().coerceAtLeast(1)
        val yStart = regionTop + (h * 0.02f).roundToInt().coerceAtLeast(1)
        val yEnd = regionBottom - (h * 0.02f).roundToInt().coerceAtLeast(1)
        if (xEnd <= xStart || yEnd <= yStart) return 255
        val stepX = max(1, (xEnd - xStart) / 32)
        val stepY = max(1, (yEnd - yStart) / 32)

        for (x in xStart until xEnd step stepX) {
            if (count < samples.size) samples[count++] = pixelLuma(pixels[yStart * stride + x])
            if (count < samples.size) samples[count++] = pixelLuma(pixels[(yEnd - 1) * stride + x])
        }
        for (y in yStart until yEnd step stepY) {
            if (count < samples.size) samples[count++] = pixelLuma(pixels[y * stride + xStart])
            if (count < samples.size) samples[count++] = pixelLuma(pixels[y * stride + xEnd - 1])
        }
        if (count == 0) return 255
        val slice = samples.copyOf(count)
        slice.sort()
        return slice[(count * 3) / 4].coerceIn(100, 255)
    }

    private fun findStartIgnoringBorder(counts: IntArray, threshold: Int, maxBorder: Int): Int {
        var i = 0
        while (i < counts.size && counts[i] < threshold) i++
        if (i >= counts.size) return -1
        if (i <= maxBorder) {
            var j = i
            while (j < counts.size && j <= maxBorder + 2 && counts[j] >= threshold) j++
            if (j < counts.size - 2 && counts[j] < threshold && counts[j + 1] < threshold) {
                var k = j + 2
                while (k < counts.size && counts[k] < threshold) k++
                if (k < counts.size) return k
            }
        }
        return i
    }

    private fun findEndIgnoringBorder(counts: IntArray, threshold: Int, maxBorder: Int): Int {
        var i = counts.lastIndex
        while (i >= 0 && counts[i] < threshold) i--
        if (i < 0) return -1
        val minEdge = counts.lastIndex - maxBorder
        if (i >= minEdge) {
            var j = i
            while (j >= 0 && j >= minEdge - 2 && counts[j] >= threshold) j--
            if (j > 2 && counts[j] < threshold && counts[j - 1] < threshold) {
                var k = j - 2
                while (k >= 0 && counts[k] < threshold) k--
                if (k >= 0) return k
            }
        }
        return i
    }
}
