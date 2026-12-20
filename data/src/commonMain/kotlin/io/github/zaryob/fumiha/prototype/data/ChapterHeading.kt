package io.github.zaryob.fumiha.prototype.data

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

private val fileLabelStart = Regex("""^(untitled|microsoft word|document\d*)\b""", RegexOption.IGNORE_CASE)
private val fileExtension = Regex("""\.(pdf|docx?|odt|rtf|indd|qxd|qxp|tex|ps|eps|fr\d+)\b""", RegexOption.IGNORE_CASE)
private val layoutCode = Regex("""^[\w.\- ]*\d+_\w*$""")

/** True for outline titles that are a source file or a layout job's label rather than a chapter name. */
internal fun isFileLabel(title: String): Boolean =
    fileLabelStart.containsMatchIn(title) || fileExtension.containsMatchIn(title) ||
        (layoutCode.matches(title) && title.none { it.isLetter() && it.isLowerCase() })
