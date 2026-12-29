package io.github.zaryob.fumiha.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em

private val TAG = Regex("""<!--.*?-->|<(/?)([a-zA-Z][a-zA-Z0-9]*)((?:\s[^>]*)?)/?>""", RegexOption.DOT_MATCHES_ALL)
private val ENTITY = Regex("""&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});""")
private val HREF = Regex("""href\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
private val SPACES = Regex("\\s+")

/** The tags a dictionary's meaning is written with. Anything else between angle brackets is its text. */
private val BLOCKS = setOf("p", "div", "ul", "ol", "dl", "dt", "dd", "h1", "h2", "h3", "h4", "h5", "h6", "table", "tr", "blockquote", "hr")
private val INLINE = setOf("b", "strong", "i", "em", "u", "s", "sup", "sub", "small", "big", "span", "font", "a", "td", "th", "tt", "code", "c",
    "k", "ex", "abr", "kref", "rref", "dtrn", "co", "img", "html", "body", "head", "br", "li", "center", "cite", "var", "abbr", "q")

private val ENTITIES = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0", "ndash" to "–", "mdash" to "—",
    "hellip" to "…", "middot" to "·", "bull" to "•", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "deg" to "°", "times" to "×",
)

private fun plain(text: String): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    val code = when {
        name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(16)
        name.startsWith("#") -> name.drop(1).toIntOrNull()
        else -> return@replace ENTITIES[name] ?: match.value
    }
    when (code) {
        null, 0, in 0xD800..0xDFFF -> match.value
        in 1..0xFFFF -> code.toChar().toString()
        in 0x10000..0x10FFFF -> charArrayOf((0xD800 + ((code - 0x10000) shr 10)).toChar(), (0xDC00 + ((code - 0x10000) and 0x3FF)).toChar()).concatToString()
        else -> match.value
    }
}

/**
 * A meaning as its dictionary lays it out: many StarDict files write theirs as HTML, which was shown
 * with its tags. Bold and slanted words, paragraphs and numbered senses are kept; colours are not, as
 * most vanish on E Ink. A word that leads to another entry is given to [onWord] when it is touched.
 * A meaning without tags is left as it is.
 */
internal fun dictionaryMarkup(source: String, onWord: ((String) -> Unit)? = null): AnnotatedString {
    fun known(match: MatchResult) = match.value.startsWith("<!--") || match.groupValues[2].lowercase().let { it in BLOCKS || it in INLINE }
    if (TAG.findAll(source).none { known(it) }) return AnnotatedString(source)
    return buildAnnotatedString {
        var started = false
        var endsInSpace = true
        // The breaks asked for since the last letter, at most one empty line.
        var breaks = 0
        val lists = ArrayDeque<Int>()
        val open = ArrayDeque<Pair<String, Int>>()
        var link: Pair<String, Int>? = null
        fun put(text: String) {
            var words = SPACES.replace(plain(text).replace('\u00A0', '\u0001'), " ").replace('\u0001', '\u00A0')
            if (endsInSpace || breaks > 0) words = words.trimStart(' ')
            if (words.isEmpty()) return
            if (started && breaks > 0) append("\n".repeat(breaks))
            breaks = 0
            append(words)
            started = true
            endsInSpace = words.endsWith(' ')
        }
        fun lineBreak(count: Int) { breaks = maxOf(breaks, count) }
        fun close(name: String) {
            val at = open.indexOfLast { it.first == name }
            if (at < 0) return
            val from = open.removeAt(at).second
            if (from >= length) return
            val style = when (name) {
                "b", "strong", "k", "h1", "h2", "h3", "h4", "h5", "h6", "dt", "th" -> SpanStyle(fontWeight = FontWeight.Bold)
                "i", "em", "ex", "abr", "cite", "var" -> SpanStyle(fontStyle = FontStyle.Italic)
                "u" -> SpanStyle(textDecoration = TextDecoration.Underline)
                "s" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                "sup" -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = .75.em)
                "sub" -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = .75.em)
                else -> return
            }
            addStyle(style, from, length)
        }
        fun closeLink() {
            val (word, from) = link ?: return
            link = null
            if (from >= length || word.isEmpty() || onWord == null) return
            addLink(LinkAnnotation.Clickable(word, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))) { onWord(word) }, from, length)
        }
        fun begin(): Int { if (started && breaks > 0) { append("\n".repeat(breaks)); breaks = 0; endsInSpace = true }; return length }

        var at = 0
        for (match in TAG.findAll(source)) {
            if (!known(match)) continue
            put(source.substring(at, match.range.first))
            at = match.range.last + 1
            val name = match.groupValues[2].lowercase()
            val ends = match.groupValues[1].isNotEmpty()
            when {
                name.isEmpty() -> Unit
                name == "br" -> lineBreak(minOf(2, breaks + 1))
                name == "ul" || name == "ol" -> {
                    if (ends) lists.removeLastOrNull() else lists.addLast(if (name == "ol") 1 else 0)
                    lineBreak(1)
                }
                name == "li" -> {
                    lineBreak(1)
                    if (!ends) {
                        val number = lists.removeLastOrNull()
                        put(if (number == null || number == 0) "• " else "$number. ")
                        if (number != null) lists.addLast(if (number == 0) 0 else number + 1)
                    }
                }
                name == "td" -> if (ends) put(" ")
                name in BLOCKS -> {
                    if (ends) close(name)
                    lineBreak(if (name == "p") 2 else 1)
                    if (!ends) open.addLast(name to begin())
                }
                name == "a" || name == "kref" -> {
                    closeLink()
                    if (!ends) {
                        val href = HREF.find(match.groupValues[3])?.let { it.groupValues[2] + it.groupValues[3] + it.groupValues[4] }.orEmpty()
                        // A link out of the dictionary has nowhere to go here and is read as plain words.
                        if (name == "kref") link = "" to begin()
                        else if (href.startsWith("bword://", ignoreCase = true)) link = plain(href.drop(8)).trim() to begin()
                    }
                }
                ends -> close(name)
                else -> open.addLast(name to begin())
            }
        }
        put(source.substring(at))
        closeLink()
        while (open.isNotEmpty()) close(open.last().first)
    }
}

private val SENSE = Regex("""^(?:[1-9][0-9]?[.)]|•)\s*""")
private val SECOND_SENSE = Regex("""\s2[.)]\s""")
private val SOUND = Regex("""^[/\[].*[/\]]$""")
private const val FIRST_MEANING_LENGTH = 240

/** The one word [text] is, without the marks that stand against it, or nothing when it is more than one. */
fun singleWord(text: String): String? = text.replace("\u00ad", "").trim().takeIf { it.none(Char::isWhitespace) }
    ?.trim { !it.isLetterOrDigit() }?.takeIf { it.isNotEmpty() && it.length <= 40 }

/**
 * The first of the meanings an entry for [word] gives, in one line: the first numbered one where they
 * are numbered, otherwise the first line that is neither the word again nor how it is said.
 */
fun firstMeaning(word: String, definition: String): String {
    val lines = dictionaryMarkup(definition).text.lines().map(String::trim).filter(String::isNotEmpty)
    val line = lines.firstOrNull { SENSE.containsMatchIn(it) && SENSE.replace(it, "").isNotBlank() }
        ?: lines.firstOrNull { !it.equals(word, ignoreCase = true) && !SOUND.matches(it) } ?: return ""
    val sense = SENSE.replace(line, "")
    return (if (sense != line) sense.split(SECOND_SENSE, limit = 2).first() else sense).trim().take(FIRST_MEANING_LENGTH)
}
