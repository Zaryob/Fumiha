package io.github.zaryob.fumiha

import java.text.BreakIterator
import java.util.Locale

/** Keep source offsets intact for the reader. Only the copy sent to the voice is cleaned up. */
internal data class SpeechSegment(val start: Int, val end: Int, val text: String)

internal fun speechSentences(text: String, locale: Locale): Sequence<String> = speechSegments(text, locale).map { it.text }

private val wrappedLine = Regex("""(?<=\p{L})[-‐\u00ad]\h*\R\h*(?=\p{Ll})""")
private val invisible = Regex("[\u00ad\u200b\ufeff]")
private val spaces = Regex("""[\s\p{Z}]+""")
private val beforePunctuation = Regex(""" +(?=[.,;:!?])""")
private val apostrophe = Regex("""(?<=\p{L}) *(['’]) *(?=\p{Ll})""")
private val titles = Regex("""(?<!\p{L})(Prof|Doç|Dr|Sn)\.(?=\s+\p{Lu})""")

internal fun spokenText(text: String, locale: Locale): String {
    val printed = text.replace(wrappedLine, "").replace(invisible, "")
        .replace(spaces, " ").trim().replace(beforePunctuation, "").replace(apostrophe, "$1")
    val clean = SpokenNames.current.apply(printed, locale)
    if (locale.language != "tr") return clean
    return titles.replace(clean) {
        when (it.groupValues[1]) {
            "Dr" -> "Doktor"
            "Prof" -> "Profesör"
            "Doç" -> "Doçent"
            else -> "Sayın"
        }
    }
}

private val abbreviation = Regex(
    """(?:^|[\s("“])(?:\p{Lu}|(?:\p{Lu}\.)+\p{Lu}|Dr|Prof|Doç|Yrd|Öğr|Gör|Av|Sn|Hz|St|Mr|Mrs|Ms|""" +
        """Arş|Uzm|Yrdm|Müh|Alb|Org|No|Mad|Cad|Sok|Mah|Tel|Bkz|bkz|örn|Örn|s|ss|sf|c|çev|haz|ed)\.$""",
)
private val ordinal = Regex("""(?:^|\s)\d{1,3}\.$""")
private val singleLineBreak = Regex("""\r\n|[\n\r\u2028]""")

internal fun continuesAfterPeriod(left: String, next: Char? = null): Boolean =
    left.endsWith('.') && (abbreviation.containsMatchIn(left.takeLast(32)) ||
        (next?.isLetter() != false && ordinal.containsMatchIn(left.takeLast(8))))

/** Ignore soft line breaks when looking for sentences, without shifting any indices. */
internal fun speechSegments(text: String, locale: Locale): Sequence<SpeechSegment> = sequence {
    val flat = singleLineBreak.replace(text) { if (it.value.length == 2) "  " else " " }
    val boundaries = BreakIterator.getSentenceInstance(locale).apply { setText(flat) }
    var start = boundaries.first()
    while (true) {
        val end = boundaries.next()
        if (end == BreakIterator.DONE) break
        var to = end
        while (to > start && text[to - 1].isWhitespace()) to--
        if (to > start && end < flat.length) {
            val last = flat[to - 1]
            if (last == '.' && continuesAfterPeriod(flat.substring(maxOf(start, to - 32), to), flat[end])) continue
            // “Geldin mi?” diye sordu.
            if (last in "”’»\"" && flat[end].isLowerCase()) continue
        }
        while (start < to) {
            while (start < to && text[start].isWhitespace()) start++
            if (start == to) break
            val cut = if (to - start <= 700) to else speechCut(text, start, to, 700)
            val part = text.substring(start, cut).trimEnd()
            if (part.any(Char::isLetterOrDigit)) yield(SpeechSegment(start, start + part.length, part))
            start = cut
        }
        start = end
    }
}

internal fun sentenceStart(text: String, offset: Int, locale: Locale): Int =
    speechSegments(text, locale).takeWhile { it.start <= offset }.lastOrNull()?.start ?: 0

private val conjunctions = setOf("ve", "veya", "ama", "fakat", "ancak", "çünkü", "oysa", "and", "but", "or")
private val attachedWords = setOf("de", "da", "ki", "mi", "mı", "mu", "mü", "ile", "için", "gibi", "kadar")
private val titlesBeforeName = setOf("Profesör", "Doktor", "Doçent", "Sayın")

/** Prefer a clause, then a conjunction, then a word boundary. Never split decimal numbers or times. */
private fun speechCut(text: String, start: Int, end: Int, limit: Int, preferred: Int = limit): Int {
    val last = minOf(start + limit, end - 1)
    val minimum = minOf(25, limit / 3)
    val target = minOf(start + preferred, end - minimum)
    var clause = -1
    var join = -1
    var word = -1
    var space = -1
    for (i in start + 1..last) {
        if (!text[i].isWhitespace() || text[i - 1].isWhitespace()) continue
        space = i
        if (i - start < minimum || end - i < minimum) continue
        if (text[i - 1] in ",;:—–") {
            if (clause < 0 || i <= target) clause = i
            continue
        }
        if (i < start + limit / 2) continue
        val before = text.substring(maxOf(start, i - 12), i).substringAfterLast(' ')
        val after = text.substring(i + 1, minOf(i + 13, end)).substringBefore(' ')
        val next = text[i + 1]
        if (before in conjunctions || before in titlesBeforeName || after in attachedWords ||
            continuesAfterPeriod(before, next) || text[i - 1] in "-‐\u00ad'’" ||
            (before.firstOrNull()?.isUpperCase() == true && next.isUpperCase()) ||
            (text[i - 1].isDigit() && next.isDigit())
        ) continue
        if (after in conjunctions) join = i
        word = i
    }
    return when {
        clause > start -> clause
        end - start <= limit -> end
        join > start -> join
        word > start -> word
        space > start -> space
        // A run without spaces (for example CJK text) still has to fit the engine.
        text[last].isLowSurrogate() -> last - 1
        else -> last
    }
}

/**
 * Give the voice a whole sentence whenever possible. Only long ones need a shorter opening clause,
 * and an [urgent] one, which somebody waits in silence for, a shorter one still; or one that must
 * be ready before what sounds now has been heard begins with no more than [first] letters. What
 * follows such a breath grows from breath to breath by [growth], at most, the times faster the
 * voice is made than it speaks: each is then ready before the one before it ends, and none is waited for.
 */
internal fun breaths(
    text: String, limit: Int = 260, urgent: Boolean = false, growth: Float = 0f,
    first: Int = if (urgent) URGENT_LETTERS else 0,
): List<String> = buildList {
    require(limit >= 2)
    val end = text.trimEnd().length
    var start = 0
    while (start < end) {
        while (start < end && text[start].isWhitespace()) start++
        if (start >= end) break
        val opening = isEmpty() && end - start >= 210
        val grown = if (first > 0 && growth > 1f && isNotEmpty()) minOf(limit, maxOf(GROWN_LETTERS, (last().length * growth).toInt())) else limit
        val cut = if (first > 0 && isEmpty() && end - start > first + 25) speechCut(text, start, end, first)
            else if (grown < limit && end - start > grown + 25) speechCut(text, start, end, grown)
            else if (!opening && end - start <= limit) end
            else speechCut(text, start, end, limit, if (opening) 90 else limit)
        add(text.substring(start, cut).trimEnd())
        start = cut
    }
}

internal const val URGENT_LETTERS = 100

/** The least a breath grows to after an urgent one: shorter ones would cost more than they save. */
internal const val GROWN_LETTERS = 30

/** The engine counts characters in the pronunciation, while page boundaries refer to printed text. */
internal fun speechOffset(text: String, offset: Int, locale: Locale): Int {
    // Include the first letter on the new page. It can change the pronunciation of a
    // preceding title ("Dr. Can") or turn a line-ending hyphen into a joined word.
    var at = offset.coerceIn(0, text.length)
    while (at < text.length && text[at].isWhitespace()) at++
    if (at == text.length) return spokenText(text, locale).length
    return (spokenText(text.take(at + 1), locale).length - 1).coerceAtLeast(0)
}

/** One per playback of a sentence. A replay starts again with its first page. */
internal fun interface SpeechProgress {
    fun at(offset: Int)
}

internal fun <T> speechPageTurns(
    text: String, locale: Locale, breaks: List<Pair<Int, T>>, show: (T) -> Unit,
): SpeechProgress? {
    if (breaks.isEmpty()) return null
    val turns = breaks.map { (index, page) -> speechOffset(text, index, locale) to page }
    var next = 0
    return SpeechProgress { offset ->
        while (next < turns.size && offset >= turns[next].first) show(turns[next++].second)
    }
}
