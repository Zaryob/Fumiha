package io.github.zaryob.fumiha.data

import android.text.Html
import java.io.BufferedReader

private val entryTag = Regex("<ent>(.*?)</ent>", RegexOption.DOT_MATCHES_ALL)
private val definitionTag = Regex("<(def|er)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
private val gcideEntity = Regex("<([A-Za-z]+)/(?!>)")

internal fun readGcide(input: BufferedReader, checkCancelled: () -> Unit, add: (String, String) -> Unit) {
    val paragraph = StringBuilder()
    val definition = StringBuilder()
    var inParagraph = false
    var term = ""

    fun addParagraph() {
        val next = entryTag.find(paragraph)?.groupValues?.get(1)?.let(::plainGcide)
        if (next != null && !next.equals(term, ignoreCase = true)) {
            add(term, definition.toString())
            term = next
            definition.clear()
        }
        if (term.isEmpty()) return
        for (match in definitionTag.findAll(paragraph)) {
            val remaining = 8_000 - definition.length
            if (remaining < 2) break
            val text = plainGcide(match.groupValues[2])
            if (text.isBlank()) continue
            if (definition.isNotEmpty()) definition.append('\n')
            definition.append(text.take(8_000 - definition.length))
        }
    }

    for (line in input.lineSequence()) {
        checkCancelled()
        var cursor = 0
        while (cursor < line.length) {
            if (!inParagraph) {
                val start = line.indexOf("<p>", cursor)
                if (start < 0) break
                cursor = start + 3
                inParagraph = true
            }
            val end = line.indexOf("</p>", cursor)
            val limit = if (end < 0) line.length else end
            val chars = minOf(limit - cursor, 256 * 1024 - paragraph.length)
            paragraph.append(line, cursor, cursor + chars)
            if (end < 0) {
                if (paragraph.length < 256 * 1024) paragraph.append(' ')
                break
            }
            addParagraph()
            paragraph.clear()
            inParagraph = false
            cursor = end + 4
        }
    }
    add(term, definition.toString())
}

private fun plainGcide(text: String): String {
    if ('<' !in text && '&' !in text) return text.trim()
    // The master files spell character entities as <aacute/ and end line breaks as <br/.
    val html = gcideEntity.replace(text) { match ->
        val entity = match.groupValues[1]
        if (entity == "br") "<br>" else "&$entity;"
    }
    return Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString().trim()
}
