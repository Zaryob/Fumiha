package io.github.zaryob.fumiha

import android.graphics.Point
import android.graphics.RectF

internal fun PdfPageText.findText(page: Int, query: String, limit: Int): List<TextTarget> = buildList {
    val needle = query.trim().replace(whitespace, " ")
    if (needle.isEmpty() || limit <= 0) return@buildList
    for (block in blocks) {
        if (block.figure != null) continue
        val lines = block.lines.map { it.text.replace(whitespace, " ") }
        val paragraph = lines.joinToString(" ")
        var match = paragraph.indexOf(needle, ignoreCase = true)
        while (match >= 0 && size < limit) {
            val end = match + needle.length
            var offset = 0
            val bounds = lines.mapIndexedNotNull { index, line ->
                val first = offset
                offset += line.length + 1
                block.lines[index].bounds?.takeIf { first < end && first + line.length > match }?.rect()
            }
            val excerpt = paragraph.substring((match - 42).coerceAtLeast(0), (end + 48).coerceAtMost(paragraph.length))
            add(TextTarget(page, excerpt, boxes = bounds))
            match = paragraph.indexOf(needle, startIndex = end, ignoreCase = true)
        }
        if (size == limit) break
    }
}

internal fun PdfPageText.selectText(page: Int, from: Point, to: Point): TextTarget? {
    val point = from == to
    val area = RectF(minOf(from.x, to.x) - 4f, minOf(from.y, to.y) - 4f,
        maxOf(from.x, to.x) + 4f, maxOf(from.y, to.y) + 4f)
    val lines = blocks.asSequence().filter { it.figure == null }.flatMap { it.lines.asSequence() }
        .mapNotNull { line -> line.bounds?.rect()?.let { line.text to it } }
        .filter { (_, box) -> RectF.intersects(area, box) }
        .toList()
    val selection = if (point) listOfNotNull(lines.minByOrNull { (_, box) -> kotlin.math.abs(box.centerY() - from.y) })
    else lines
    if (selection.isEmpty()) return null
    return TextTarget(page, selection.joinToString(" ") { it.first }, boxes = selection.map { it.second })
}

private val whitespace = Regex("\\s+")
