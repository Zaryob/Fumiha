package io.github.zaryob.fumiha.prototype.data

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
