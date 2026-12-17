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
            // 「何だ？」と聞いた。 What was said is followed by the particle that quotes it.
            if (last in "」』" && flat[end] in "とっ") continue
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

// Japanese and Chinese are written without spaces: a breath ends after one of these, and never
// before one of them or before a closing bracket.
private const val WIDE_STOPS = "、。，．！？；：…‥"
private const val WIDE_CLOSERS = "」』）〕］｝〉》】〙〗’”)]}"

/** Whether a word is likely to begin with [next] after [before]: Japanese particles and endings are written in hiragana. */
private fun wordSeam(before: Char, next: Char) =
    before in '\u3041'..'\u3096' && (next in '\u30a1'..'\u30fa' || next in '\u4e00'..'\u9fff' || next in '\u3400'..'\u4dbf')

/** Prefer a clause, then a conjunction, then a word boundary. Never split decimal numbers or times. */
private fun speechCut(text: String, start: Int, end: Int, limit: Int, preferred: Int = limit): Int {
    val last = minOf(start + limit, end - 1)
    val minimum = minOf(25, limit / 3)
    val target = minOf(start + preferred, end - minimum)
    var clause = -1
    var join = -1
    var word = -1
    var space = -1
    var seam = -1
    for (i in start + 1..last) {
        if (!text[i].isWhitespace()) {
            if (i - start < minimum || end - i < minimum) continue
            if (text[i - 1] in WIDE_STOPS) {
                if (text[i] !in WIDE_STOPS && text[i] !in WIDE_CLOSERS && (clause < 0 || i <= target)) clause = i
            } else if (i >= start + limit / 2 && wordSeam(text[i - 1], text[i])) {
                seam = i
            }
            continue
        }
        if (text[i - 1].isWhitespace()) continue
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
        seam > start -> seam
        // A run without spaces or stops still has to fit the engine.
        text[last].isLowSurrogate() -> last - 1
        else -> last
    }
}

/**
 * Give the voice the whole sentence, so that it is said in one tone; a sentence cut to be heard
 * sooner sounds broken. Only one longer than the voice can take at once, [limit] letters, is said
 * in breaths, cut where the sentence itself pauses wherever it can be.
 */
internal fun breaths(text: String, limit: Int = BREATH_LETTERS): List<String> = buildList {
    require(limit >= 2)
    val end = text.trimEnd().length
    var start = 0
    while (start < end) {
        while (start < end && text[start].isWhitespace()) start++
        if (start >= end) break
        val cut = if (end - start <= limit) end else speechCut(text, start, end, limit)
        add(text.substring(start, cut).trimEnd())
        start = cut
    }
}

/** How many letters a breath holds at most, in a language written with an alphabet. */
internal const val BREATH_LETTERS = 260

/**
 * How many letters a breath of [locale] holds at most. A letter of Japanese or Korean says as much
 * as two or three of an alphabet, and the voice was taught on breaths that much shorter.
 */
internal fun breathLetters(locale: Locale) = if (locale.language in denseLanguages) 120 else BREATH_LETTERS

private val denseLanguages = setOf("ja", "ko", "zh")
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
