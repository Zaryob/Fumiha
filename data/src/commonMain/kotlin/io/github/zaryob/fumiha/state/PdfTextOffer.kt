package io.github.zaryob.fumiha.state

/**
 * A line of type lower than this on the screen, in dp, is small to read: type of about twelve
 * points, which a line's box stands a little over.
 */
const val PDF_SMALL_LINE_DP = 13.5f

/** A page with fewer lines than this says nothing of the book's type: a title, a figure, a scan. */
const val PDF_TYPE_SAMPLE_LINES = 8

/**
 * Whether a page's type stays small on the screen. [lineHeights] are the heights of its lines of
 * text in the page's own units, and [dpPerUnit] how large one of those units is shown. The line in
 * the middle of the heights is the one judged, so a heading or a footnote does not decide for the page.
 */
fun pdfTypeIsSmall(lineHeights: List<Float>, dpPerUnit: Float): Boolean {
    val heights = lineHeights.filter { it > 0f }.sorted()
    if (heights.size < PDF_TYPE_SAMPLE_LINES || dpPerUnit <= 0f) return false
    return heights[heights.size / 2] * dpPerUnit < PDF_SMALL_LINE_DP
}
