package io.github.zaryob.fumiha.pdf

import io.github.zaryob.fumiha.engine.TurkishHyphens

import io.github.zaryob.fumiha.engine.looksLikeTurkishOcrPage

sealed interface ReflowItem {
    data class Heading(val text: String) : ReflowItem
    data class Paragraph(val text: String) : ReflowItem
    data class Figure(val bounds: PageBox) : ReflowItem
}

data class ReflowPage(
    val page: Int,
    val items: List<ReflowItem>,
    val recognized: Boolean,
    val emptyNeedsOcr: Boolean,
)

/**
 * Reconstructs clean reading-order headings, de-hyphenated paragraphs, and inline figures from a
 * PDF page's extracted layout blocks.
 */
object PdfReflow {
    fun buildReflowPage(page: Int, content: PdfPageText?): ReflowPage {
        if (content == null) {
            return ReflowPage(page = page, items = emptyList(), recognized = false, emptyNeedsOcr = true)
        }
        val lineHeights = content.blocks
            .asSequence()
            .flatMap { it.lines.asSequence() }
            .filter { !it.isFigure && it.text.isNotBlank() && it.bounds != null }
            .map { it.bounds!!.height }
            .sorted()
            .toList()
        val medianBodyHeight = lineHeights.getOrNull(lineHeights.size / 2)

        val items = buildList {
            for (block in content.blocks) {
                val fig = block.figure
                if (fig != null) {
                    add(ReflowItem.Figure(fig))
                    continue
                }
                val textLines = block.lines.filter { !it.isFigure && it.text.isNotBlank() }
                if (textLines.isEmpty()) continue
                val joined = joinWrappedLines(textLines.map { it.text })
                if (joined.isBlank()) continue
                if (isHeading(textLines, joined, medianBodyHeight)) {
                    add(ReflowItem.Heading(joined))
                } else {
                    add(ReflowItem.Paragraph(joined))
                }
            }
        }
        return ReflowPage(
            page = page,
            items = items,
            recognized = content.recognized,
            emptyNeedsOcr = items.isEmpty(),
        )
    }

    internal fun joinWrappedLines(lines: List<String>): String {
        val out = StringBuilder()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (out.isEmpty()) {
                out.append(line)
                continue
            }
            val last = out[out.length - 1]
            val prev = if (out.length >= 2) out[out.length - 2] else '\u0000'
            val first = line[0]
            when {
                (last == '-' || last == TurkishHyphens.SOFT_HYPHEN) && prev.isLetter() && first.isLowerCase() -> {
                    out.deleteCharAt(out.length - 1)
                    out.append(line)
                }
                (last == '-' || last == TurkishHyphens.SOFT_HYPHEN) && (prev.isLetterOrDigit() || prev == '\u0000') && first.isLetterOrDigit() -> {
                    out.append(line)
                }
                else -> {
                    out.append(' ').append(line)
                }
            }
        }
        return out.toString()
    }

    private fun isHeading(lines: List<PdfTextLine>, text: String, medianBodyHeight: Float?): Boolean {
        if (text.length > 120) return false
        if (text.endsWith('.') || text.endsWith(',') || text.endsWith(';')) return false
        val heights = lines.mapNotNull { it.bounds?.height }.sorted()
        val blockHeight = heights.getOrNull(heights.size / 2)
        if (medianBodyHeight != null && medianBodyHeight > 0f && blockHeight != null && blockHeight >= medianBodyHeight * 1.22f) {
            return true
        }
        if (lines.size == 1 && text.length <= 60) {
            val letters = text.filter { it.isLetter() }
            if (letters.length >= 3 && letters.all { it.isUpperCase() }) return true
        }
        return false
    }

    /** Inserts soft hyphens on Turkish text when [hyphenate] is enabled; other languages rely on OS dictionaries. */
    fun displayText(text: String, hyphenate: Boolean): String {
        if (!hyphenate || !looksTurkish(text)) return text
        val out = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            if (text[i].isWhitespace()) {
                out.append(text[i++])
            } else {
                var end = i
                while (end < text.length && !text[end].isWhitespace()) end++
                out.append(TurkishHyphens.hyphenate(text.substring(i, end)))
                i = end
            }
        }
        return out.toString()
    }

    internal fun looksTurkish(text: String): Boolean =
        text.any { it in "çğıİöşüÇĞÖŞÜ" } || looksLikeTurkishOcrPage(listOf(text))
}
