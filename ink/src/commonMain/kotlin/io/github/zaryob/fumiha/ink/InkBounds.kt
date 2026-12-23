package io.github.zaryob.fumiha.ink

fun isOnInkPaper(x: Float, y: Float): Boolean =
    x in 0f..READER_INK_WIDTH.toFloat() && y in 0f..READER_INK_HEIGHT.toFloat()

/** Returns the first intersection when a segment starts on paper and ends outside. */
fun inkPaperExit(fromX: Float, fromY: Float, toX: Float, toY: Float): Pair<Float, Float> {
    val dx = toX - fromX
    val dy = toY - fromY
    val xFraction = when {
        toX < 0f -> -fromX / dx
        toX > READER_INK_WIDTH -> (READER_INK_WIDTH - fromX) / dx
        else -> 1f
    }
    val yFraction = when {
        toY < 0f -> -fromY / dy
        toY > READER_INK_HEIGHT -> (READER_INK_HEIGHT - fromY) / dy
        else -> 1f
    }
    val fraction = minOf(xFraction, yFraction)
    return (fromX + fraction * dx).coerceIn(0f, READER_INK_WIDTH.toFloat()) to
        (fromY + fraction * dy).coerceIn(0f, READER_INK_HEIGHT.toFloat())
}

/** The lines of a piece of handwriting, each point a fraction of [width] and [height] of its own box. */
data class InkSnippet(val width: Float, val height: Float, val lines: List<List<Pair<Float, Float>>>)

private const val SNIPPET_GAP = 70f
private const val SNIPPET_MAX_WIDTH = 620f
private const val SNIPPET_MAX_HEIGHT = 170f
private const val SNIPPET_POINTS = 48

/**
 * The first thing written on a page, to show beside its entry in a list: the strokes from the
 * first one on that stay close together, a word or a short line. A whole page shrunk to a list
 * row is a smudge; its opening words are what the reader knows it by.
 *
 * Marks over the text (marker, underline, strike) and typed boxes are not handwriting and are
 * left out; a page with nothing else gives no snippet.
 */
fun inkSnippet(strokes: List<DemoStroke>): InkSnippet? {
    var left = 0f
    var top = 0f
    var right = 0f
    var bottom = 0f
    val lines = ArrayList<List<Pair<Float, Float>>>()
    for (stroke in strokes) {
        if (stroke.kind in penMarkTools || stroke.kind == "textbox") continue
        val points = parseStrokePoints(stroke.pts).filter { (x, y) -> x.isFinite() && y.isFinite() }
        if (points.isEmpty()) continue
        val l = points.minOf { it.first }
        val t = points.minOf { it.second }
        val r = points.maxOf { it.first }
        val b = points.maxOf { it.second }
        if (lines.isEmpty()) {
            // A first stroke larger than the piece itself (a frame, a long arrow) is not its opening word.
            if (r - l > SNIPPET_MAX_WIDTH || b - t > SNIPPET_MAX_HEIGHT) continue
            left = l; top = t; right = r; bottom = b
        } else {
            val near = l <= right + SNIPPET_GAP && r >= left - SNIPPET_GAP && t <= bottom + SNIPPET_GAP && b >= top - SNIPPET_GAP
            val fits = maxOf(right, r) - minOf(left, l) <= SNIPPET_MAX_WIDTH && maxOf(bottom, b) - minOf(top, t) <= SNIPPET_MAX_HEIGHT
            if (!near || !fits) break
            left = minOf(left, l); top = minOf(top, t); right = maxOf(right, r); bottom = maxOf(bottom, b)
        }
        val step = ((points.size + SNIPPET_POINTS - 1) / SNIPPET_POINTS).coerceAtLeast(1)
        lines += points.filterIndexed { index, _ -> index % step == 0 || index == points.lastIndex }
    }
    if (lines.isEmpty()) return null
    // A dot or a short dash still needs a box to be drawn in.
    val width = (right - left).coerceAtLeast(12f)
    val height = (bottom - top).coerceAtLeast(12f)
    val padX = (width - (right - left)) / 2f
    val padY = (height - (bottom - top)) / 2f
    return InkSnippet(width, height, lines.map { line ->
        line.map { (x, y) -> (x - left + padX) / width to (y - top + padY) / height }
    })
}

/** The shortest way a finger goes for its touch to be a line and not a hand resting, in dp. */
private const val DRAWN_LINE_DP = 24f

/** A touch wider than this is the side of a hand, in dp. */
private const val HAND_CONTACT_DP = 30f

/**
 * Whether [samples] are a line a finger drew, for a touch the system took away before it lifted.
 * [paperWidthDp] and [paperHeightDp] are the size of the paper on screen and [contactDp] the widest
 * the touch has been, 0 where the screen does not tell.
 */
fun isDrawnLine(samples: List<InkSample>, paperWidthDp: Float, paperHeightDp: Float, contactDp: Float): Boolean {
    if (contactDp > HAND_CONTACT_DP) return false
    var way = 0f
    for (i in 1 until samples.size) {
        val dx = (samples[i].x - samples[i - 1].x) / READER_INK_WIDTH * paperWidthDp
        val dy = (samples[i].y - samples[i - 1].y) / READER_INK_HEIGHT * paperHeightDp
        way += kotlin.math.sqrt(dx * dx + dy * dy)
        if (way >= DRAWN_LINE_DP) return true
    }
    return false
}
