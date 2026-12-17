package io.github.zaryob.fumiha.convert

import java.io.File
import java.io.IOException
import java.io.OutputStream

/** A book read from Japanese plain text: its pages as XHTML bodies, and the headings that lead into them. */
internal class AozoraBook(val title: String, val author: String, val pages: List<String>, val nav: List<NavPoint>)

/**
 * Turns Japanese plain text into an EPUB of vertical lines, so that it is laid out, paged and read
 * aloud like any other Japanese book. Text in the form Aozora Bunko publishes keeps what its marks
 * say: furigana (漢字《かんじ》, ｜から《まで》) and the notes in ［＃…］ for emphasis dots, side
 * lines, bold type, headings, indents, lines set at the foot and page breaks. The file's first lines
 * become the title and the author, and the list of marks that follows them is left out, as is every
 * note the reader has no use for.
 */
internal object AozoraToEpub {
    fun convert(text: String, target: File) {
        val temporary = File(target.parentFile, target.name + ".part")
        try {
            temporary.outputStream().buffered().use { out -> convert(text, out) }
            if (!temporary.renameTo(target)) throw IOException("Cannot store converted book")
        } finally {
            temporary.delete()
        }
    }

    fun convert(text: String, out: OutputStream) {
        val book = read(text)
        val builder = EpubBuilder(ConvertedMetadata(title = book.title, authors = listOf(book.author).filter { it.isNotBlank() }, language = "ja"), out)
        book.pages.forEachIndexed { index, body ->
            val page = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n")
                .append("<html xmlns=\"http://www.w3.org/1999/xhtml\" lang=\"ja\" xml:lang=\"ja\"><head><meta charset=\"UTF-8\"/><title>")
                .append(EpubBuilder.esc(book.title)).append("</title>")
                .append("<link rel=\"stylesheet\" type=\"text/css\" href=\"../styles/aozora.css\"/></head><body>")
                .append(body).append("</body></html>")
            builder.addXhtml(pageName(index), page.toString(), inSpine = true)
        }
        builder.addResource("styles/aozora.css", "text/css", CSS.toByteArray())
        builder.nav = book.nav
        builder.finish()
    }

    /** The title and the author a file in the Aozora form opens with; both empty for any other text. */
    fun names(text: String): Pair<String, String> {
        val head = Source(text).head.map { Line(it).base.toString().trim() }
        return head.firstOrNull().orEmpty() to head.drop(1).lastOrNull().orEmpty()
    }

    fun read(text: String): AozoraBook {
        val source = Source(text)
        val writer = Writer()
        val head = source.head.map(::Line)
        head.forEachIndexed { index, line ->
            val (open, close) = when {
                index == 0 -> "<h1>" to "</h1>"
                index == head.lastIndex -> "<div class=\"author\">" to "</div>"
                else -> "<div class=\"sub\">" to "</div>"
            }
            writer.page.append(open).append(line.html()).append(close)
        }
        source.body.forEach(writer::add)
        if (source.foot.isNotEmpty()) {
            writer.turn()
            writer.page.append("<div class=\"colophon\">")
            source.foot.forEach { line ->
                writer.page.append("<p>").append(if (line.isBlank()) "<br/>" else Line(line).html()).append("</p>")
            }
            writer.page.append("</div>")
        }
        writer.turn()
        if (writer.pages.isEmpty()) writer.pages += "<p><br/></p>"
        val names = head.map { it.base.toString().trim() }
        return AozoraBook(names.firstOrNull().orEmpty(), names.drop(1).lastOrNull().orEmpty(), writer.pages, writer.nav)
    }

    private fun pageName(index: Int) = "text/p" + (index + 1).toString().padStart(4, '0') + ".xhtml"

    /** The lines of a file, told apart: what names the book, the text itself, and the colophon. */
    private class Source(text: String) {
        val head: List<String>
        val body: List<String>
        val foot: List<String>

        init {
            val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n').map { it.trimEnd() }
            var from = 0
            var until = lines.size
            var names = emptyList<String>()
            // Only the colophon every Aozora file ends with shows that its first lines are names.
            val colophon = lines.indexOfLast { it.startsWith(COLOPHON) }
            if (colophon > 0) {
                until = colophon
                val blank = lines.indexOfFirst { it.isBlank() }
                if (blank in 1..HEAD_LINES) {
                    names = lines.subList(0, blank)
                    from = blank
                }
            }
            val rule = (from until until).firstOrNull { lines[it].isNotBlank() }?.takeIf { ruled(lines[it]) }
            val closing = rule?.let { opened -> (opened + 1 until until).firstOrNull { ruled(lines[it]) } }
            if (closing != null) from = closing + 1
            while (from < until && lines[from].isBlank()) from++
            while (until > from && lines[until - 1].isBlank()) until--
            head = names
            body = lines.subList(from, until)
            foot = if (colophon > 0) lines.subList(colophon, lines.size).dropLastWhile { it.isBlank() } else emptyList()
        }

        private fun ruled(line: String) = line.length >= 20 && line.all { it == '-' }
    }

    private class Style(val open: String, val close: String, val level: Int = 0)

    private class Mark(val start: Int, var end: Int, val style: Style)

    /** One line of the text: its letters without the marks, and what the marks said about them. */
    private class Line(raw: String) {
        val base = StringBuilder()
        val marks = mutableListOf<Mark>()
        var noted = false
        var turns = false
        var indent: Int? = null
        var foot: Int? = null

        /** What a note said about the lines from here on: the indent, or the foot, or their end. */
        var blockIndent: Pair<Int, Int>? = null
        var blockFoot: Int? = null
        var blockEnds = false

        init {
            val begun = ArrayDeque<Pair<String, Int>>()
            var bar = -1
            var at = 0
            while (at < raw.length) {
                val letter = raw[at]
                val close = if (letter == '《') raw.indexOf('》', at + 1) else if (raw.startsWith(NOTE, at) || raw.startsWith(GAIJI, at)) raw.indexOf('］', at) else -1
                when {
                    letter == '｜' -> bar = base.length
                    close < 0 -> base.append(letter)
                    letter == '《' -> {
                        val start = if (bar >= 0) bar else wordStart()
                        if (start < base.length && close > at + 1) {
                            marks += Mark(start, base.length, Style("<ruby>", "<rt>" + EpubBuilder.esc(raw.substring(at + 1, close)) + "</rt></ruby>"))
                            at = close
                        } else base.append(letter)
                        bar = -1
                    }
                    letter == '※' -> {
                        base.append(UNICODE.find(raw.substring(at, close))?.groupValues?.get(1)?.toIntOrNull(16)
                            ?.takeIf(Character::isValidCodePoint)?.let { String(Character.toChars(it)) } ?: "※")
                        at = close
                    }
                    else -> {
                        noted = true
                        note(raw.substring(at + NOTE.length, close), begun)
                        at = close
                    }
                }
                at++
            }
        }

        /** Where the word under a reading begins: the letters of one kind that stand before it. */
        private fun wordStart(): Int {
            var start = base.length
            val kind = if (start > 0) kind(base[start - 1]) else 0
            if (kind == 0) return start
            while (start > 0 && kind(base[start - 1]) == kind) start--
            return start
        }

        private fun kind(letter: Char) = when {
            letter in '\u4E00'..'\u9FFF' || letter in '\u3400'..'\u4DBF' || letter in '\uF900'..'\uFAFF' || letter in "々〆〇ヶ仝※" || letter.isSurrogate() -> 1
            letter in 'ぁ'..'ゖ' || letter in "ゝゞ" -> 2
            letter in 'ァ'..'ヺ' || letter in "ーヽヾ" -> 3
            letter.isLetterOrDigit() -> 4
            else -> 0
        }

        private fun note(note: String, begun: ArrayDeque<Pair<String, Int>>) {
            val about = ABOUT.matchEntire(note)
            if (about != null) {
                val (word, _, said) = about.destructured
                val start = base.lastIndexOf(word)
                if (start < 0) return
                val reading = READING.matchEntire(said)?.groupValues?.get(1)
                val style = if (reading != null) Style("<ruby>", "<rt>" + EpubBuilder.esc(reading) + "</rt></ruby>") else style(said)
                if (style != null) marks += Mark(start, start + word.length, style)
                return
            }
            val number = NUMBER.find(note)?.value?.map { if (it in '０'..'９') it - 0xFEE0 else it }?.joinToString("")?.toIntOrNull()?.coerceIn(0, MOST_INDENT)
            val second = NUMBER.findAll(note).drop(1).firstOrNull()?.value?.map { if (it in '０'..'９') it - 0xFEE0 else it }?.joinToString("")
                ?.toIntOrNull()?.coerceIn(0, MOST_INDENT)
            when {
                note in TURNS -> turns = true
                note.startsWith("ここから") && note.endsWith("字下げ") -> blockIndent = when {
                    "折り返して" !in note -> (number ?: 0).let { it to it }
                    "天付き" in note -> 0 to (number ?: 0)
                    else -> (number ?: 0) to (second ?: number ?: 0)
                }
                note.startsWith("ここから") && (note.endsWith("地付き") || note.endsWith("字上げ")) -> blockFoot = number ?: 0
                note.startsWith("ここで") && note.endsWith("終わり") -> blockEnds = true
                note.endsWith("字下げ") -> indent = number
                note == "地付き" || note.startsWith("地から") && note.endsWith("字上げ") -> {
                    // Only a whole line can stand at the foot; a signature after text is set off by a space.
                    if (base.isBlank()) foot = number ?: 0 else base.append('　')
                }
                note.endsWith("終わり") -> {
                    val kind = note.removeSuffix("終わり")
                    val opened = begun.indexOfLast { it.first == kind }
                    if (opened < 0) return
                    style(kind)?.let { marks += Mark(begun[opened].second, base.length, it) }
                    begun.removeAt(opened)
                }
                style(note) != null -> begun += note to base.length
            }
        }

        private fun style(kind: String): Style? {
            val plain = kind.removePrefix("左に")
            val heading = HEADING.matchEntire(plain)
            return when {
                heading != null -> Style("<b>", "</b>", level = "大中小".indexOf(heading.groupValues[1]) + 1)
                plain.endsWith("傍点") -> DOTS[plain.removeSuffix("傍点")]?.let {
                    Style(if (it.isEmpty()) "<em class=\"dot\">" else "<em class=\"dot\" style=\"text-emphasis:$it;-webkit-text-emphasis:$it\">", "</em>")
                }
                plain in SIDE_LINES -> SIDE_LINES.getValue(plain).let {
                    Style(if (it.isEmpty()) "<span class=\"line\">" else "<span class=\"line\" style=\"text-decoration-style:$it\">", "</span>")
                }
                plain == "太字" -> Style("<b>", "</b>")
                plain == "斜体" -> Style("<i>", "</i>")
                plain == "縦中横" -> Style("<span class=\"tcy\">", "</span>")
                else -> null
            }
        }

        /** The level of the heading this line is, when a heading is all it holds; 0 otherwise. */
        fun heading(): Int {
            val mark = marks.firstOrNull { it.style.level > 0 } ?: return 0
            if (base.substring(0, mark.start).isNotBlank() || base.substring(mark.end).isNotBlank()) return 0
            marks -= mark
            return mark.style.level
        }

        fun html(): String {
            val sorted = marks.filter { it.end > it.start }.sortedWith(compareBy<Mark>({ it.start }, { -it.end }))
            val open = ArrayDeque<Mark>()
            val out = StringBuilder()
            var next = 0
            for (at in 0..base.length) {
                while (open.isNotEmpty() && open.last().end <= at) out.append(open.removeLast().style.close)
                while (next < sorted.size && sorted[next].start == at) {
                    val mark = sorted[next++]
                    // Marks that cross are cut short, so that every tag closes inside the one around it.
                    open.lastOrNull()?.let { if (mark.end > it.end) mark.end = it.end }
                    if (mark.end > at) {
                        out.append(mark.style.open)
                        open.addLast(mark)
                    }
                }
                if (at < base.length) out.append(EpubBuilder.esc(base[at].toString()))
            }
            return out.toString()
        }
    }

    private class Writer {
        val pages = mutableListOf<String>()
        val nav = mutableListOf<NavPoint>()
        val page = StringBuilder()
        private var letters = 0
        private var blanks = 0
        private var headings = 0
        private var indent: Pair<Int, Int>? = null
        private var foot: Int? = null

        fun turn() {
            if (page.isNotEmpty()) pages += page.toString()
            page.setLength(0)
            letters = 0
            blanks = 0
        }

        fun add(raw: String) {
            if (raw.isBlank()) {
                // A long book without page breaks is cut where it pauses, to keep each page light to lay out.
                if (letters > LONG_PAGE) turn() else if (page.isNotEmpty() && ++blanks <= 2) page.append("<p><br/></p>")
                return
            }
            val line = Line(raw)
            line.blockIndent?.let { indent = it }
            line.blockFoot?.let { foot = it }
            if (line.blockEnds) {
                indent = null
                foot = null
            }
            if (line.base.isNotBlank() || !line.noted) write(line)
            if (line.turns) turn()
        }

        private fun write(line: Line) {
            val level = line.heading()
            if (level > 0 && letters > SHORT_PAGE || letters > LONGEST_PAGE) turn()
            blanks = 0
            letters += line.base.length
            val atFoot = line.foot ?: foot
            val (first, rest) = line.indent?.let { it to it } ?: indent ?: (0 to 0)
            val text = if (atFoot != null) line.html().trimStart('　') else line.html()
            val tag = if (level > 0) "h" + (level + 1) else "p"
            if (level > 0) nav += NavPoint(line.base.toString().trim(), pageName(pages.size) + "#h" + ++headings, level)
            // The reader's own paragraph settings fall on p alone, so a div carries what must hold.
            when {
                atFoot != null -> page.append("<div class=\"foot\" style=\"margin-inline-end:").append(atFoot).append("em\">").append(text).append("</div>")
                first > 0 || rest > 0 -> {
                    page.append("<div style=\"margin-inline-start:").append(rest).append("em\"><").append(tag)
                    if (level > 0) page.append(" id=\"h").append(headings).append('"')
                    if (first != rest) page.append(" style=\"text-indent:").append(first - rest).append("em\"")
                    page.append('>').append(text).append("</").append(tag).append("></div>")
                }
                else -> {
                    page.append('<').append(tag)
                    if (level > 0) page.append(" id=\"h").append(headings).append('"')
                    page.append('>').append(text).append("</").append(tag).append('>')
                }
            }
        }
    }

    private const val NOTE = "［＃"
    private const val GAIJI = "※［＃"
    private const val COLOPHON = "底本："
    private const val HEAD_LINES = 8
    private const val MOST_INDENT = 30
    private const val SHORT_PAGE = 6_000
    private const val LONG_PAGE = 24_000
    private const val LONGEST_PAGE = 40_000
    private val ABOUT = Regex("「(.+?)」(に|は|の)(.+)")
    private val READING = Regex("(?:左に)?「(.+)」の(?:注記|ルビ)")
    private val HEADING = Regex("(?:同行|窓)?([大中小])見出し")
    private val NUMBER = Regex("[0-9０-９]+")
    private val UNICODE = Regex("U\\+([0-9A-Fa-f]{4,6})")
    private val TURNS = setOf("改ページ", "改丁", "改段", "改見開き")
    private val DOTS = mapOf(
        "" to "", "白ゴマ" to "open sesame", "丸" to "filled circle", "白丸" to "open circle", "黒三角" to "filled triangle",
        "白三角" to "open triangle", "二重丸" to "open double-circle", "蛇の目" to "filled double-circle", "ばつ" to "'×'",
    )
    private val SIDE_LINES = mapOf("傍線" to "", "二重傍線" to "double", "鎖線" to "dashed", "破線" to "dashed", "波線" to "wavy")
    private val CSS = """
        html { writing-mode: vertical-rl; -webkit-writing-mode: vertical-rl; -epub-writing-mode: vertical-rl; }
        body { line-break: strict; }
        p { margin: 0; text-indent: 0; }
        h1, h2, h3, h4 { font-weight: bold; line-height: 1.4; margin-inline: 0; }
        h1 { font-size: 1.5em; margin-block: 0 1em; }
        h2 { font-size: 1.3em; margin-block: 1em; }
        h3 { font-size: 1.15em; margin-block: 0.75em; }
        h4 { font-size: 1em; margin-block: 0.5em; }
        rt { font-size: 0.5em; }
        .sub { font-size: 1.15em; }
        .author, .foot { text-align: end; }
        .author { margin-block: 0.5em 2em; }
        .dot { font-style: normal; text-emphasis: sesame; -webkit-text-emphasis: sesame; }
        .line { text-decoration: underline; text-underline-position: right; }
        .tcy { text-combine-upright: all; -webkit-text-combine: horizontal; }
        .colophon { font-size: 0.85em; }
    """.trimIndent()
}
