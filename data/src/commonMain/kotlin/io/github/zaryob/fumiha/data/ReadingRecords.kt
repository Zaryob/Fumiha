package io.github.zaryob.fumiha.data

/**
 * The form in which Android and iOS keep what a reader adds to a book: a mark on its text, a page
 * of a notebook, the place reached. Both write the same JSON, and either reads the other's.
 *
 * Every record carries its form's number in "v". A record written before the number was kept has
 * none and reads as form 0; a record from a later form is read for the fields this one knows, so a
 * device that has not been updated yet keeps what it can of a newer one's marks.
 *
 * A mark (kept under the kind "annotation"):
 * - "page": the page it is on, from 1; "text": the words it marks; "locator": where they are in a
 *   reflowable book, as the EPUB engine places them, absent in a PDF;
 * - "style": highlight, underline, strike, wavy or box, a frame round the words; form 0 had only
 *   "underline", true or false. A frame says false there and keeps its colour, so an app that does
 *   not know it shows a highlight of that colour;
 * - "hlc": the colour of a highlight or a frame, 0 to 3, or absent for grey; "note": the reader's note;
 * - "ink": strokes of handwriting on the note; "boxes": the marked lines' rectangles on a PDF page;
 * - "createdAt": when it was made, in milliseconds since 1970.
 *
 * A notebook page and the place reached in a book are kept in the library backup, whose own
 * "version" counts its layout; the page's payload carries "v" like a mark.
 */
const val READING_RECORD_FORMAT = io.github.zaryob.fumiha.notebook.NOTEBOOK_RECORD_FORMAT

/** A mark on a book's text, as either app reads it back. */
data class MarkRecord(
    val format: Int,
    val page: Int,
    val text: String,
    val locator: String?,
    val style: String,
    val colorIndex: Int,
    val note: String,
    val createdAt: Long,
    val boxes: List<List<Double>>,
    val inkStrokes: Int,
)

/** The marks' styles; a record with another is read as a highlight. */
val MARK_STYLES = setOf("highlight", "underline", "strike", "wavy", "box")

/** Whether a mark of [style] is drawn in a colour of its own; a line is as dark as the words. */
fun markHasColour(style: String): Boolean = style == "highlight" || style == "box"

/** What a mark of [style] says in the record's "underline", all that an app not knowing the style goes by. */
fun markSaysUnderline(style: String): Boolean = !markHasColour(style)

/** Reads a mark written by either app in any form; null when it is not a mark at all. */
fun readMarkRecord(raw: String): MarkRecord? {
    val fields = parseRecord(raw) as? Map<*, *> ?: return null
    val page = (fields["page"] as? Number)?.toInt() ?: return null
    val text = fields["text"] as? String ?: return null
    val underline = fields["underline"] as? Boolean ?: false
    val style = (fields["style"] as? String)?.takeIf { it in MARK_STYLES } ?: if (underline) "underline" else "highlight"
    return MarkRecord(
        format = recordFormat(fields),
        page = page,
        text = text,
        locator = (fields["locator"] as? String)?.ifEmpty { null },
        style = style,
        colorIndex = (fields["hlc"] as? Number)?.toInt()?.takeIf { it in 0..3 } ?: -1,
        note = fields["note"] as? String ?: "",
        createdAt = (fields["createdAt"] as? Number)?.toLong() ?: 0L,
        boxes = (fields["boxes"] as? List<*>).orEmpty().mapNotNull { box ->
            (box as? List<*>)?.mapNotNull { (it as? Number)?.toDouble() }?.takeIf { it.size == 4 }
        },
        inkStrokes = (fields["ink"] as? List<*>)?.size ?: 0,
    )
}

/** The form a record was written in: 0 for one written before forms were numbered. */
fun recordFormat(raw: String): Int = (parseRecord(raw) as? Map<*, *>)?.let(::recordFormat) ?: 0

private fun recordFormat(fields: Map<*, *>): Int = (fields["v"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0

/** No record the reader writes is nested anywhere near this deep. */
const val RECORD_DEPTH_LIMIT = 64

/** Reads a JSON value: objects as maps, arrays as lists, numbers as Long or Double. Null when malformed. */
fun parseRecord(raw: String): Any? = runCatching {
    val reader = RecordReader(raw)
    val value = reader.value()
    reader.end()
    value
}.getOrNull()

private class RecordReader(private val text: String) {
    private var at = 0

    /** How many objects and lists the reader is inside; a file nested without end must not exhaust the stack. */
    private var depth = 0

    private inline fun <T> nested(read: () -> T): T {
        require(++depth <= RECORD_DEPTH_LIMIT) { "Nested too deep at $at" }
        return try {
            read()
        } finally {
            depth--
        }
    }

    fun end() {
        space()
        require(at == text.length) { "Trailing content at $at" }
    }

    fun value(): Any? {
        space()
        return when (val ch = text.getOrNull(at) ?: error("Unexpected end")) {
            '{' -> nested { obj() }
            '[' -> nested { list() }
            '"' -> string()
            't' -> word("true", true)
            'f' -> word("false", false)
            'n' -> word("null", null)
            else -> if (ch == '-' || ch.isDigit()) number() else error("Unexpected '$ch' at $at")
        }
    }

    private fun obj(): Map<String, Any?> {
        at++
        val map = LinkedHashMap<String, Any?>()
        space()
        if (peek() == '}') { at++; return map }
        while (true) {
            space()
            val name = string()
            space()
            expect(':')
            map[name] = value()
            space()
            when (text.getOrNull(at++)) {
                ',' -> continue
                '}' -> return map
                else -> error("Expected , or } at ${at - 1}")
            }
        }
    }

    private fun list(): List<Any?> {
        at++
        val items = ArrayList<Any?>()
        space()
        if (peek() == ']') { at++; return items }
        while (true) {
            items += value()
            space()
            when (text.getOrNull(at++)) {
                ',' -> continue
                ']' -> return items
                else -> error("Expected , or ] at ${at - 1}")
            }
        }
    }

    private fun string(): String {
        expect('"')
        val out = StringBuilder()
        while (true) {
            val ch = text.getOrNull(at++) ?: error("Unterminated string")
            when (ch) {
                '"' -> return out.toString()
                '\\' -> when (val escaped = text.getOrNull(at++) ?: error("Unterminated escape")) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    'u' -> {
                        out.append(text.substring(at, at + 4).toInt(16).toChar())
                        at += 4
                    }
                    else -> out.append(escaped)
                }
                else -> out.append(ch)
            }
        }
    }

    private fun number(): Any {
        val start = at
        while (at < text.length && (text[at].isDigit() || text[at] in "+-.eE")) at++
        val raw = text.substring(start, at)
        return raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: error("Bad number '$raw'")
    }

    private fun word(word: String, value: Any?): Any? {
        require(text.startsWith(word, at)) { "Expected $word at $at" }
        at += word.length
        return value
    }

    private fun peek(): Char? = text.getOrNull(at)

    private fun expect(ch: Char) {
        require(text.getOrNull(at) == ch) { "Expected '$ch' at $at" }
        at++
    }

    private fun space() {
        while (at < text.length && text[at].isWhitespace()) at++
    }
}
