package io.github.zaryob.fumiha.pdf

import java.util.Locale

private const val ROMAN_PAGE = """(?=[ivxlcdm])m{0,3}(?:cm|cd|d?c{0,3})(?:xc|xl|l?x{0,3})(?:ix|iv|v?i{0,3})"""
private val printedPage = Regex(
    """(?i)[\s\p{Pd}•·|()\[\]]*(?:(?:sayfa|page|s|p)[.:]?\s*)?""" +
        """(?:\d{1,4}(?:\s*(?:/|of)\s*\d{1,4})?|$ROMAN_PAGE)[\s\p{Pd}•·|()\[\]]*""",
)
private val numberedTitle = Regex("""(?:^\d{1,4}\s*[|•·]\s*\p{L}|\p{L}\s*[|•·]\s*\d{1,4}$)""")
private val noteLabel = Regex("""(?i)^(?:dipnot|footnote)\b""")
private val noteMark = Regex("""^(?:[*†‡⁎¹²³⁰⁴-⁹]+|\[\d{1,3}]|\(\d{1,3}\)|\d{1,3}[.)]?\s+)\s*\S""")
private val runningNumber = Regex("""^\d{1,4}[\s\p{Pd}·•|]+|[\s\p{Pd}·•|]+\d{1,4}$""")
private val spacing = Regex("""[\s\p{Z}]+""")

private fun String.compact() = trim().replace(spacing, " ")

internal fun PdfTextLine.isSpeechPageLabel(height: Int): Boolean {
    val y = bounds?.centerY ?: return false
    if (height <= 0 || y in height * .14f..height * .86f) return false
    val label = text.compact()
    return printedPage.matches(label) || (label.length <= 80 && numberedTitle.containsMatchIn(label))
}

/** Track only short running heads and feet. Keep the original lines for search and selection. */
internal class PdfSpeechMargins(page: PdfPageText, title: String, author: String) {
    private val fixed = setOf(title.compact().lowercase(Locale.ROOT), author.compact().lowercase(Locale.ROOT))
    private val candidates = buildMap {
        for (block in page.blocks) for (line in block.lines) {
            val box = line.bounds ?: continue
            if (line.isFigure || line.isSpeechPageLabel(page.height)) continue
            val edge = when {
                box.centerY < page.height * .14f -> "top"
                box.centerY > page.height * .86f -> "bottom"
                else -> continue
            }
            val label = line.text.compact().replace(runningNumber, "").lowercase(Locale.ROOT)
            if (label.length !in 3..80 || label.last() in ".!?;:,…" || label.none(Char::isLetter)) continue
            put(line, edge to label)
        }
    }
    val keys = candidates.values.filterNot { it.second in fixed }.toSet()

    fun omitted(neighbours: Set<Pair<String, String>>): Set<PdfTextLine> =
        candidates.filterValues { it.second in fixed || it in neighbours }.keys
}

/** A note needs a marker and a change in the layout. A numbered list in the body stays audible. */
internal fun PdfPageText.footnoteLines(): Set<PdfTextLine> {
    val lines = blocks.flatMap { it.lines }.filter { !it.isFigure && it.bounds != null && it.text.isNotBlank() }
    val body = lines.mapNotNull { it.bounds }.filter { it.centerY in height * .14f..height * .65f && it.height > 0 }
    val typical = body.map { it.height }.sorted().getOrNull(body.size / 2)
    val omitted = mutableSetOf<PdfTextLine>()
    var previous: PageBox? = null
    var note: PageBox? = null
    for (line in lines) {
        val box = line.bounds ?: continue
        val prior = previous
        previous = box
        if (box.centerY < height * .58f || line.isSpeechPageLabel(height)) {
            note = null
            continue
        }
        val text = line.text.compact()
        val continuation = note?.let {
            box.top >= it.top && box.top - it.bottom <= it.height * 1.5f && box.height <= it.height * 1.25f &&
                box.left < it.right && box.right > it.left
        } == true
        val separated = prior != null && typical != null && box.top - prior.bottom >= typical
        val starts = noteLabel.containsMatchIn(text) || typical != null && noteMark.containsMatchIn(text) &&
            (box.height <= typical * .85f || separated && box.height <= typical * 1.1f)
        note = if (starts || continuation) box else null
        if (note != null) omitted += line
    }
    return omitted
}
