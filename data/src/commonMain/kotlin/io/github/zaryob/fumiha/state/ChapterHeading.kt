package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.DocumentChapter

/** The chapter a page is in, as the reader names it: its number among the top-level chapters and a readable title. */
data class ChapterHeading(val number: Int, val title: String)

/**
 * Names the chapter [page] falls in. Nested outline entries keep the number of the top-level chapter they sit
 * under, and a title that is only a leftover file or layout label is dropped, falling back to the top-level title.
 */
fun chapterHeading(chapters: List<DocumentChapter>, page: Int): ChapterHeading? {
    if (chapters.isEmpty()) return null
    val current = chapters.indexOfLast { it.page <= page }.coerceAtLeast(0)
    val topLevel = chapters.minOf { it.level }
    val top = (current downTo 0).firstOrNull { chapters[it].level <= topLevel } ?: current
    val number = (0..top).count { chapters[it].level <= topLevel }.coerceAtLeast(1)
    val title = listOf(chapters[current].title, chapters[top].title)
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && !isFileLabel(it) }
        .orEmpty()
    return ChapterHeading(number, title)
}

private val fileLabelStart = Regex("""^(untitled|unknown|bilinmiyor|bilinmeyen|microsoft word|document\d*)\b""", RegexOption.IGNORE_CASE)
private val fileExtension = Regex("""\.(pdf|docx?|odt|rtf|indd|qxd|qxp|tex|ps|eps|fr\d+)\b""", RegexOption.IGNORE_CASE)
private val layoutCode = Regex("""^[\w.\- ]*\d+_\w*$""")
// A scanning tool names its output "<author> - <title> - 0001": a separator and a page index at the end.
private val trailingScanNumber = Regex("""[\s\-–—]\s*\d{3,}$""")

/** True for outline titles that are a source file or a layout job's label rather than a chapter name. */
internal fun isFileLabel(title: String): Boolean =
    fileLabelStart.containsMatchIn(title) || fileExtension.containsMatchIn(title) ||
        trailingScanNumber.containsMatchIn(title) ||
        (layoutCode.matches(title) && title.none { it.isLetter() && it.isLowerCase() })

/** Fewest entries an outline needs before it can be a page index rather than a chapter list. */
private const val PAGE_INDEX_MIN_ENTRIES = 8

/** The last number in a title, as a scanning tool numbers its pages. */
private val trailingNumber = Regex("""(\d+)(?!.*\d)""")

/**
 * True when an outline labels a book's pages instead of its chapters. A scanning tool leaves one
 * entry per page, often titled with one shared prefix and the page number ("... - 0001", "... -
 * 0002"). Such a book is read as having no chapters: the status row shows the page, the chapter
 * label is hidden, and the contents does not list every page.
 *
 * Two shapes count. Most titles share one prefix, end in a number that rises with the page, and
 * that number is the page it opens (or one before); or most entries open consecutive single pages
 * *and* read like page labels. Consecutive pages alone prove nothing: a poetry collection whose
 * poems each take one page opens consecutive pages too, and is a real contents.
 */
fun isPageIndexOutline(chapters: List<DocumentChapter>, pages: Int): Boolean {
    val usable = chapters.filter { it.page in 1..pages && it.title.isNotBlank() }
    if (usable.size < PAGE_INDEX_MIN_ENTRIES) return false
    val ordered = usable.sortedBy { it.page }
    // A page index names each page once; a chapter and its section can share a page.
    if (ordered.map { it.page }.distinct().size < ordered.size) return false
    // A numbered outline stays a page index even when it is not consecutive, as a scanner that
    // skipped a blank page leaves it.
    if (hasNumberedPageTitles(ordered)) return true
    val consecutive = ordered.zipWithNext().count { (first, second) -> second.page == first.page + 1 }
    if (consecutive * 10 < (ordered.size - 1) * 9) return false
    return mostlyPageLabels(ordered)
}

/** "12", "Page 12", "s. 12" or "p. 12": a title that labels a page rather than names a chapter. */
private val pageLabel = Regex("""^(page|s\.?|p\.?)?\s*\d+$""", RegexOption.IGNORE_CASE)

/**
 * Most titles read as page labels: a scanning tool's file label, or a bare page number. Together
 * with a run of consecutive pages these make a page index; without them that run is a book of
 * short, one-page chapters.
 */
private fun mostlyPageLabels(ordered: List<DocumentChapter>): Boolean {
    val labels = ordered.count { chapter ->
        val title = chapter.title.trim()
        pageLabel.matches(title) || isFileLabel(title)
    }
    return labels * 10 >= ordered.size * 8
}

private data class NumberedTitle(val prefix: String, val number: Long, val page: Int)

private fun numberedTitle(chapter: DocumentChapter): NumberedTitle? {
    val match = trailingNumber.find(chapter.title) ?: return null
    val number = match.value.toLongOrNull() ?: return null
    val prefix = chapter.title.substring(0, match.range.first)
        .replace(Regex("\\s+"), " ").trim().lowercase()
    return NumberedTitle(prefix, number, chapter.page)
}

private fun hasNumberedPageTitles(ordered: List<DocumentChapter>): Boolean {
    val numbered = ordered.mapNotNull(::numberedTitle)
    // Most titles must carry the number, or this is not a numbered outline at all.
    if (numbered.size * 10 < ordered.size * 9) return false
    val prefix = numbered.groupingBy { it.prefix }.eachCount().maxByOrNull { it.value }?.key ?: return false
    val samePrefix = numbered.filter { it.prefix == prefix }
    if (samePrefix.size * 10 < ordered.size * 9) return false
    // The number has to be the page it opens, not a chapter number that happens to rise.
    val onTheirPage = samePrefix.count { it.number == it.page.toLong() || it.number == it.page - 1L }
    if (onTheirPage * 10 < ordered.size * 8) return false
    val rising = samePrefix.zipWithNext().count { (first, second) -> second.number > first.number }
    return rising * 10 >= (samePrefix.size - 1) * 9
}
