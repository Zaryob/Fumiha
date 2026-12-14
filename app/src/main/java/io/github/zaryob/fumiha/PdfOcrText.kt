package io.github.zaryob.fumiha

import android.graphics.Point
import android.graphics.RectF

internal fun PdfPageText.findText(page: Int, query: String, limit: Int): List<TextTarget> = buildList {
    val needle = query.trim().replace(whitespace, " ")
    if (needle.isEmpty() || limit <= 0) return@buildList
    for (block in blocks) {
        if (block.figure != null) continue
        val lines = block.lines.map { it.text.trim().replace(whitespace, " ") }
        val wraps = if (recognized) lines.zipWithNext().mapIndexedNotNull { index, (line, next) ->
            (index + 1).takeIf { wrapsWord(line, next) }
        }.toSet() else emptySet()
        val remaining = limit - size
        val ordinary = block.findInParagraph(page, needle, lines, emptySet()).take(remaining)
        val wrapped = if (wraps.isEmpty()) emptySequence()
        else block.findInParagraph(page, needle, lines, wraps).take(remaining)
        addAll((ordinary + wrapped).sortedBy { it.first }.take(remaining).map { it.second })
        if (size == limit) break
    }
}

internal fun wrapsWord(line: String, next: String): Boolean =
    line.endsWith('-') && line.dropLast(1).lastOrNull()?.isLetter() == true && next.firstOrNull()?.isLowerCase() == true

internal fun PdfPageText.speechText(): String = speechBlocks().joinToString("\n\n") { it.text }

/** A paragraph as it is read aloud, with the lines of the page its characters came from. */
internal class PdfSpeechBlock(val text: String, private val lines: List<Pair<IntRange, PageBox?>>) {
    /** The boxes of the lines that hold the characters from [start] until [end] of [text]. */
    fun boxes(start: Int, end: Int): List<PageBox> =
        lines.filter { (range, _) -> !range.isEmpty() && range.first < end && range.last >= start }.mapNotNull { it.second }
}

/** The page's paragraphs in reading order, without figures and with words split at a line end joined. */
internal fun PdfPageText.speechBlocks(): List<PdfSpeechBlock> = blocks.filter { it.figure == null }.mapNotNull { block ->
    val lines = block.lines.map { it.text.trim().replace(whitespace, " ") to it.bounds }.filter { it.first.isNotEmpty() }
    if (lines.isEmpty()) return@mapNotNull null
    val text = StringBuilder()
    val ranges = lines.mapIndexed { index, (line, bounds) ->
        val wraps = lines.getOrNull(index + 1)?.let { wrapsWord(line, it.first) } == true
        val start = text.length
        text.append(if (wraps) line.dropLast(1) else line)
        val range = start until text.length
        if (!wraps && index < lines.lastIndex) text.append(' ')
        range to bounds
    }
    PdfSpeechBlock(text.toString(), ranges)
}

private fun PdfTextBlock.findInParagraph(
    page: Int,
    needle: String,
    lines: List<String>,
    wraps: Set<Int>,
): Sequence<Pair<Int, TextTarget>> = sequence {
    val text = StringBuilder()
    val joins = mutableListOf<Int>()
    val ranges = lines.mapIndexed { index, line ->
        val start = text.length
        text.append(if (index + 1 in wraps) line.dropLast(1) else line)
        val range = start until text.length
        if (index + 1 in wraps) joins.add(text.length) else text.append(' ')
        range
    }
    val paragraph = text.toString().trimEnd()
    var match = paragraph.indexOf(needle, ignoreCase = true)
    while (match >= 0) {
        val end = match + needle.length
        if (joins.isEmpty() || joins.any { it > match && it < end }) {
            val matchingLines = ranges.indices.filter { !ranges[it].isEmpty() && ranges[it].first < end && ranges[it].last >= match }
            val bounds = matchingLines.mapNotNull { linesIndex -> this@findInParagraph.lines[linesIndex].bounds?.rect() }
            val excerpt = paragraph.substring((match - 42).coerceAtLeast(0), (end + 48).coerceAtMost(paragraph.length))
            yield((matchingLines.firstOrNull() ?: 0) to TextTarget(page, excerpt, boxes = bounds))
        }
        match = paragraph.indexOf(needle, startIndex = end, ignoreCase = true)
    }
}

internal fun PdfPageText.selectText(page: Int, from: Point, to: Point): TextTarget? {
    val point = from == to
    val area = RectF(minOf(from.x, to.x) - 4f, minOf(from.y, to.y) - 4f,
        maxOf(from.x, to.x) + 4f, maxOf(from.y, to.y) + 4f)
    val textLines = blocks.asSequence().filter { it.figure == null }.flatMap { it.lines.asSequence() }
    val words = textLines.flatMap { it.words.asSequence() }.filter { RectF.intersects(area, it.bounds.rect()) }.toList()
    if (words.isNotEmpty()) {
        val selection = if (point) listOf(words.minBy { word ->
            val box = word.bounds
            val dx = ((box.left + box.right) / 2 - from.x)
            val dy = box.centerY - from.y
            dx * dx + dy * dy
        }) else words
        return TextTarget(page, selection.joinToString(" ") { it.text }, boxes = selection.map { it.bounds.rect() })
    }
    val lines = textLines.mapNotNull { line -> line.bounds?.rect()?.let { line.text to it } }
        .filter { (_, box) -> RectF.intersects(area, box) }
        .toList()
    val selection = if (point) listOfNotNull(lines.minByOrNull { (_, box) -> kotlin.math.abs(box.centerY() - from.y) })
    else lines
    if (selection.isEmpty()) return null
    return TextTarget(page, selection.joinToString(" ") { it.first }, boxes = selection.map { it.second })
}

private val whitespace = Regex("\\s+")
