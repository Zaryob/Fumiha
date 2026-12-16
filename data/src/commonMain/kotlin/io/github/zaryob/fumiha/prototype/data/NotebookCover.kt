package io.github.zaryob.fumiha.prototype.data

/**
 * A notebook's cover: a cloth of one colour with a printed pattern, bound with thread along its
 * spine, and its name on a paper slip. Kept as "pattern:colour".
 */
data class NotebookCover(val pattern: String, val color: String) {
    fun encode(): String = "$pattern:$color"
}

/** Printed patterns, the plain cloth first. Waves, hemp leaf, pinstripe and dots are old book-cloth prints. */
val notebookCoverPatterns = listOf("plain" to "Düz", "waves" to "Dalga", "leaf" to "Yaprak", "stripes" to "Çizgili", "dots" to "Noktalı")

/** Cloth colours that stay apart on a colour E Ink panel and, by their lightness, on a grey one. */
val notebookCoverColors = listOf(
    "#2E5E8E" to "Mavi", "#9C4434" to "Kırmızı", "#3D7051" to "Yeşil", "#B07E1C" to "Sarı",
    "#5F4A82" to "Mor", "#6E473B" to "Kahverengi", "#1E1D1B" to "Siyah", "#E4DFD3" to "Beyaz",
)

/** Kept in place of a cover when the notebook should show its latest page instead. */
const val NOTEBOOK_COVER_PAGE = "page"

/** The cover a notebook wears until one is chosen: always the same one for the same notebook. */
fun defaultNotebookCover(notebookId: String): NotebookCover {
    // Notebook ids are times, so those of one day differ in a few last digits; stirred, they fall far apart.
    var seed = notebookId.hashCode()
    seed = (seed xor (seed ushr 16)) * 0x45d9f3b
    seed = (seed xor (seed ushr 13)) * 0x45d9f3b
    seed = (seed xor (seed ushr 16)) and Int.MAX_VALUE
    // Black and white cloth are left to be chosen; a shelf of defaults should show its colours.
    val colors = notebookCoverColors.size - 2
    return NotebookCover(notebookCoverPatterns[seed % notebookCoverPatterns.size].first,
        notebookCoverColors[seed / notebookCoverPatterns.size % colors].first)
}

/** The cover kept as [raw] for a notebook, its default when none was chosen, or null when it shows its page. */
fun notebookCover(raw: String, notebookId: String): NotebookCover? {
    if (raw == NOTEBOOK_COVER_PAGE) return null
    val pattern = raw.substringBefore(':')
    val color = raw.substringAfter(':', "")
    val known = notebookCoverPatterns.any { it.first == pattern } && notebookCoverColors.any { it.first == color }
    return if (known) NotebookCover(pattern, color) else defaultNotebookCover(notebookId)
}
