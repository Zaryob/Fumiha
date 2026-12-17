package io.github.zaryob.fumiha.data

import java.io.IOException
import java.io.Reader

private val termBank = Regex("term_bank_(\\d+)\\.json")
private const val MAX_ENTRY_CHARS = 2_000
private const val MAX_JSON_DEPTH = 64

// Structured glosses are small pages of their own; these of their parts start a line.
private val lineTags = setOf("div", "p", "li", "ul", "ol", "tr", "table", "br", "details", "summary")
private val unreadTags = setOf("rt", "rp", "img")

/** Whether [name] is one of the numbered word lists of a Yomitan dictionary. */
internal fun isYomitanTermBank(name: String) = termBank.matches(name.substringAfterLast('/'))

internal fun yomitanBankNumber(name: String) =
    termBank.matchEntire(name.substringAfterLast('/'))?.groupValues?.get(1)?.toIntOrNull() ?: 0

/** The dictionary's name, from its `index.json`. */
internal fun yomitanTitle(reader: Reader): String? =
    ((JsonInput(reader).value() as? Map<*, *>)?.get("title") as? String)?.trim()?.takeIf { it.isNotEmpty() }

/**
 * Gathers the words of a Yomitan dictionary. A word list gives every sense of a word a row of its own,
 * so the rows of one word are joined into one entry. The entry is filed under the word as it is
 * written and under its reading, since a book may print either.
 */
internal class YomitanTerms(private val add: (String, String) -> Unit) {
    private var word = ""
    private var reading = ""
    private val senses = mutableListOf<String>()

    fun read(reader: Reader, checkCancelled: () -> Unit) {
        JsonInput(reader).members { member ->
            checkCancelled()
            val row = member as? List<*> ?: return@members
            val written = (row.getOrNull(0) as? String)?.trim().orEmpty()
            if (written.isEmpty()) return@members
            val read = (row.getOrNull(1) as? String)?.trim().orEmpty()
            // Older dictionaries list the glosses at the end of the row instead of in a list of their own.
            val glosses = (row.getOrNull(5) as? List<*> ?: row.drop(5).filterIsInstance<String>())
                .mapNotNull(::glossText).filter(String::isNotBlank)
            if (glosses.isEmpty()) return@members
            if (written != word || read != reading) {
                finish()
                word = written
                reading = read
            }
            val kind = (row.getOrNull(2) as? String)?.trim().orEmpty()
            val sense = glosses.joinToString(if (glosses.any { '\n' in it }) "\n" else "; ")
            senses += if (kind.isEmpty()) sense else "($kind) $sense"
        }
    }

    /** Files the word read last. Called once more after the last word list. */
    fun finish() {
        if (senses.isNotEmpty()) {
            val head = if (reading.isEmpty() || reading == word) word else "$word【$reading】"
            val entry = (listOf(head) + senses.distinct()).joinToString("\n").take(MAX_ENTRY_CHARS)
            add(word, entry)
            if (reading.isNotEmpty() && reading != word) add(reading, entry)
        }
        senses.clear()
        word = ""
        reading = ""
    }
}

private fun glossText(gloss: Any?): String? = when (gloss) {
    is String -> gloss.trim()
    is Map<*, *> -> when (gloss["type"]) {
        "text" -> (gloss["text"] as? String)?.trim()
        "structured-content" -> buildString { plainText(gloss["content"], this, 0) }
            .lines().map(String::trim).filter(String::isNotEmpty).joinToString("\n")
        else -> null
    }
    // A list here points an inflected form at its plain one, which the reader works out by itself.
    else -> null
}

private fun plainText(content: Any?, out: StringBuilder, depth: Int) {
    if (depth > MAX_JSON_DEPTH) return
    when (content) {
        is String -> out.append(content)
        is List<*> -> content.forEach { plainText(it, out, depth + 1) }
        is Map<*, *> -> {
            val tag = content["tag"] as? String
            if (tag in unreadTags || (content["data"] as? Map<*, *>)?.get("content") == "attribution") return
            val line = tag in lineTags
            if (line) out.append('\n')
            plainText(content["content"], out, depth + 1)
            if (line) out.append('\n') else if (tag == "td" || tag == "th") out.append(' ')
        }
    }
}

/**
 * A reader of JSON that hands out the members of a long list one at a time, so that a word list never
 * has to be held whole. Objects come out as maps, lists as lists, numbers as doubles.
 */
internal class JsonInput(private val reader: Reader) {
    private var held = -2

    /** Reads the list the text consists of, handing each of its members to [each]. */
    fun members(each: (Any?) -> Unit) {
        if (next() != '['.code) throw IOException("Not a JSON list")
        if (peek() == ']'.code) return
        while (true) {
            each(value())
            when (next()) {
                ','.code -> continue
                ']'.code -> return
                else -> throw IOException("Broken JSON list")
            }
        }
    }

    fun value(depth: Int = 0): Any? {
        if (depth > MAX_JSON_DEPTH) throw IOException("JSON is nested too deeply")
        return when (val first = next()) {
            '{'.code -> buildMap {
                if (peek() == '}'.code) {
                    next()
                    return@buildMap
                }
                while (true) {
                    if (next() != '"'.code) throw IOException("Broken JSON object")
                    val name = string()
                    if (next() != ':'.code) throw IOException("Broken JSON object")
                    put(name, value(depth + 1))
                    when (next()) {
                        ','.code -> continue
                        '}'.code -> break
                        else -> throw IOException("Broken JSON object")
                    }
                }
            }
            '['.code -> buildList {
                if (peek() == ']'.code) {
                    next()
                    return@buildList
                }
                while (true) {
                    add(value(depth + 1))
                    when (next()) {
                        ','.code -> continue
                        ']'.code -> break
                        else -> throw IOException("Broken JSON list")
                    }
                }
            }
            '"'.code -> string()
            -1 -> throw IOException("JSON ends early")
            else -> word(first)
        }
    }

    private fun word(first: Int): Any? {
        val text = StringBuilder().append(first.toChar())
        while (true) {
            val c = read()
            if (c == -1 || c.toChar().isWhitespace() || c.toChar() in ",]}") {
                held = c
                break
            }
            text.append(c.toChar())
        }
        return when (val word = text.toString()) {
            "true" -> true
            "false" -> false
            "null" -> null
            else -> word.toDoubleOrNull() ?: throw IOException("Broken JSON value")
        }
    }

    private fun string(): String {
        val text = StringBuilder()
        while (true) {
            when (val c = read()) {
                -1 -> throw IOException("JSON ends early")
                '"'.code -> return text.toString()
                '\\'.code -> when (val escaped = read()) {
                    'n'.code -> text.append('\n')
                    't'.code -> text.append('\t')
                    'r'.code -> text.append('\r')
                    'b'.code -> text.append('\b')
                    'f'.code -> text.append('\u000c')
                    'u'.code -> {
                        var code = 0
                        repeat(4) {
                            val digit = Character.digit(read(), 16)
                            if (digit < 0) throw IOException("Broken JSON text")
                            code = code * 16 + digit
                        }
                        text.append(code.toChar())
                    }
                    -1 -> throw IOException("JSON ends early")
                    else -> text.append(escaped.toChar())
                }
                else -> text.append(c.toChar())
            }
        }
    }

    /** The next character that is not white space, or -1 at the end. */
    private fun next(): Int {
        while (true) {
            val c = read()
            if (c == -1 || !(c.toChar().isWhitespace() || c == 0xFEFF)) return c
        }
    }

    private fun peek(): Int = next().also { held = it }

    private fun read(): Int {
        if (held == -2) return reader.read()
        return held.also { held = -2 }
    }
}
