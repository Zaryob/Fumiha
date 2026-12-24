package io.github.zaryob.fumiha.state

import kotlin.math.abs

/** Where words were found: in the [chapter]th text, from 0, and how far [at] into it, from 0 to 1. */
data class FoundWords(val chapter: Int, val at: Double)

/**
 * The texts of a book's chapters, to find words in. A MOBI or an FB2 book is no EPUB: each device cuts
 * it into chapters its own way, and a place kept by one names a file the other does not have. The words
 * a mark lies on are the same in both, whatever white space stands between them.
 */
class BookWords(chapters: List<String>) {
    private val texts = chapters.map(::compact)
    private val total = texts.sumOf { it.length }.coerceAtLeast(1)

    /**
     * The place of [words]. Where the book has them more than once, the ones between [before] and
     * [after] are meant, and of those the ones nearest [share] of the way through the book.
     */
    fun find(words: String, before: String, after: String, share: Double): FoundWords? {
        val sought = compact(words).take(LONGEST).ifEmpty { return null }
        val lead = compact(before).takeLast(CONTEXT)
        val tail = compact(words + after).drop(sought.length).take(CONTEXT)
        var best: FoundWords? = null
        var bestScore = Double.MAX_VALUE
        var start = 0
        for ((index, text) in texts.withIndex()) {
            var at = text.indexOf(sought)
            while (at >= 0) {
                var score = abs((start + at).toDouble() / total - share)
                if (lead.isNotEmpty() && text.startsWith(lead, at - lead.length)) score -= 1
                if (tail.isNotEmpty() && text.startsWith(tail, at + sought.length)) score -= 1
                if (score < bestScore) {
                    bestScore = score
                    best = FoundWords(index, at.toDouble() / text.length)
                }
                at = text.indexOf(sought, at + 1)
            }
            start += text.length
        }
        return best
    }

    private companion object {
        const val LONGEST = 200
        const val CONTEXT = 12

        fun compact(text: String): String = buildString(text.length) {
            for (c in text) if (!c.isWhitespace() && c != '\u00AD') append(c)
        }
    }
}
