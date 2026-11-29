package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.inkSheetPage
import android.content.Context
import android.text.TextUtils.htmlEncode
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.inkWidthFactor
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.data.ReaderNotes
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.inkStrokeOpacity
import io.github.zaryob.fumiha.prototype.data.shapeDashIntervals
import io.github.zaryob.fumiha.prototype.data.shapeLineStyles
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.StudyEntryView
import io.github.zaryob.fumiha.prototype.reader.R as ReaderResources
import org.json.JSONArray
import org.json.JSONObject

internal fun decodeInk(raw: String): List<DemoStroke> {
    val strokes = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return (0 until strokes.length()).mapNotNull { index ->
        val stroke = strokes.optJSONObject(index) ?: return@mapNotNull null
        val width = stroke.optDouble("w").toFloat().takeIf { it.isFinite() && it > 0 } ?: return@mapNotNull null
        val points = stroke.optString("pts").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val color = stroke.optString("c", "#000")
        val kind = stroke.optString("kind").ifBlank { if (color == "#E4C680") "marker" else "" }
        val pageWidth = stroke.optDouble("pageWidth", 0.0).toFloat().takeIf { it.isFinite() && it > 0 } ?: 0f
        DemoStroke(width, color, points, kind, pageWidth, paperAspect = stroke.optDouble("paperAspect", 0.0).toFloat(),
            dash = stroke.optString("dash").takeIf { it in shapeLineStyles }.orEmpty())
    }
}

internal fun Appendable.writeReaderNotes(context: Context, book: Book, notes: ReaderNotes) {
    val language = context.resources.configuration.locales[0].toLanguageTag()
    val title = book.title.ifBlank { book.filename }
    append("<!doctype html>\n<html lang=\"", htmlEncode(language), "\"><meta charset=\"utf-8\">\n")
    append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>", htmlEncode(title), "</title>\n")
    append("""
        <style>
        body { margin: 2rem auto; max-width: 44rem; padding: 0 1rem; font: 1rem/1.5 system-ui, sans-serif; }
        blockquote { margin: 0.5rem 0; padding-inline-start: 1rem; border-inline-start: 2px solid; }
        .note, blockquote { white-space: pre-wrap; overflow-wrap: anywhere; }
        svg { display: block; max-width: 100%; height: auto; border: 1px solid #999; background: white; }
        </style>
        <body>
    """.trimIndent())
    append("<h1>", htmlEncode(title), "</h1><p>")
    append(htmlEncode(listOf(book.author, book.filename).filter { it.isNotBlank() }.joinToString(" · ")), "</p>\n")

    val marks = notes.annotations.mapNotNull { (id, raw) -> ReaderAnnotation.decode(id, raw) }.sortedBy { it.target.page }
    if (marks.isNotEmpty()) {
        append("<h2>", htmlEncode(context.getString(ReaderResources.string.tools_annotations)), "</h2>\n")
        for (mark in marks) {
            val label = context.getString(if (mark.underline) R.string.tools_underline else R.string.tools_highlight)
            val location = readerNoteLocation(context, book.format, mark.target)
            val heading = listOfNotNull(label, location).joinToString(" · ")
            append("<section><h3>", htmlEncode(heading), "</h3><blockquote>", htmlEncode(mark.target.text), "</blockquote>\n")
            if (mark.note.isNotBlank()) append("<p class=\"note\">", htmlEncode(mark.note), "</p>\n")
            // A note written by hand comes with its handwriting.
            appendInkSvg(htmlEncode(heading), mark.inkStrokes())
            append("</section>\n")
        }
    }

    if (notes.text.isNotBlank()) {
        append("<h2>", htmlEncode(context.getString(R.string.tools_notes_export_notebook)), "</h2>\n")
        append("<p class=\"note\">", htmlEncode(notes.text), "</p>\n")
    }

    val inkPages = notes.ink.mapNotNull { (slot, raw) ->
        slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to raw }
    }.sortedBy { it.first }
    if (inkPages.isNotEmpty() || "notebook" in notes.ink) {
        append("<h2>", htmlEncode(context.getString(R.string.tools_notes_export_ink)), "</h2>\n")
        for ((page, raw) in inkPages) {
            val label = context.getString(R.string.tools_notes_export_page, inkSheetPage(page))
            appendInk(label, decodeInk(raw))
        }
        notes.ink["notebook"]?.let {
            appendInk(context.getString(R.string.tools_notes_export_ink_notebook), decodeInk(it))
        }
    }
    append("</body></html>\n")
}

internal fun readerNoteLocation(context: Context, format: BookFormat, target: TextTarget): String? {
    val page = target.page.takeIf { it > 0 }
    if (format == BookFormat.PDF) return page?.let { context.getString(R.string.tools_notes_export_page, it) }
    val locator = target.locator?.let { runCatching { JSONObject(it) }.getOrNull() }
    val resource = locator?.optString("title")?.takeIf { it.isNotBlank() }
        ?: locator?.optString("href")?.takeIf { it.isNotBlank() }
    val position = page?.let { context.getString(R.string.tools_notes_export_position, it) }
    return listOfNotNull(resource, position).joinToString(" · ").ifEmpty { null }
}

private fun Appendable.appendInk(label: String, strokes: List<DemoStroke>) {
    if (strokes.isEmpty()) return
    val escapedLabel = htmlEncode(label)
    append("<h3>", escapedLabel, "</h3>\n")
    appendInkSvg(escapedLabel, strokes)
}

private fun Appendable.appendInkSvg(label: String, strokes: List<DemoStroke>) {
    if (strokes.isEmpty()) return
    append("<svg xmlns=\"http://www.w3.org/2000/svg\" role=\"img\" aria-label=\"$label\" ")
    val aspect = strokes.firstNotNullOfOrNull { it.paperAspect.takeIf { ratio -> ratio in 0.1f..10f } }
    val height = aspect?.let { (READER_INK_WIDTH / it).toInt() } ?: READER_INK_HEIGHT
    val viewHeight = READER_INK_HEIGHT
    append("viewBox=\"0 0 $READER_INK_WIDTH $viewHeight\" width=\"$READER_INK_WIDTH\" height=\"$height\" preserveAspectRatio=\"none\">\n")
    for (stroke in strokes) {
        val points = parseInkSamples(stroke.pts).filter { it.x in 0f..READER_INK_WIDTH.toFloat() && it.y in 0f..READER_INK_HEIGHT.toFloat() }
        if (points.isEmpty()) continue
        val color = stroke.c.takeIf(inkColor::matches) ?: "#000"
        val width = stroke.pageWidth.takeIf { it > 0f } ?: stroke.w
        val cap = "round"
        val opacity = inkStrokeOpacity(stroke.kind, stroke.w)
        if (points.size == 1) {
            val point = points.single()
            append("<circle cx=\"${point.x}\" cy=\"${point.y}\" r=\"${width * inkWidthFactor(point.pressure) / 2}\" fill=\"$color\" opacity=\"$opacity\"/>\n")
        } else if (points.any { it.pressure != null }) {
            append("<g stroke=\"$color\" opacity=\"$opacity\" stroke-linecap=\"round\">\n")
            for ((from, to) in points.zipWithNext()) {
                val thickness = width * (inkWidthFactor(from.pressure) + inkWidthFactor(to.pressure)) / 2
                append("<line x1=\"${from.x}\" y1=\"${from.y}\" x2=\"${to.x}\" y2=\"${to.y}\" stroke-width=\"$thickness\"/>\n")
            }
            append("</g>\n")
        } else {
            val coordinates = points.joinToString(" ") { "${it.x.toInt()},${it.y.toInt()}" }
            append("<polyline points=\"$coordinates\" stroke=\"$color\" stroke-width=\"$width\" stroke-opacity=\"$opacity\" ")
            shapeDashIntervals(stroke.dash, width)?.let { append("stroke-dasharray=\"${it.joinToString(" ")}\" ") }
            append("stroke-linecap=\"$cap\" stroke-linejoin=\"round\" fill=\"none\"/>\n")
        }
    }
    append("</svg>\n")
}

internal fun Appendable.writeStudyNotebookMarkdown(title: String, entries: List<StudyEntryView>) {
    append("# ").append(title.ifBlank { "Çalışma Defteri" }).append("\n\n")
    for (entry in entries) {
        val meta = listOfNotNull(
            entry.bookTitle.takeIf { it.isNotBlank() },
            entry.page.takeIf { it > 0 }?.let { "s. $it" },
        ).joinToString(" · ")
        val linkBook = entry.bookKey?.takeIf { it.isNotBlank() } ?: entry.bookId?.toString()?.takeIf { it.isNotBlank() }
        val sourceLink = linkBook?.let { bookId ->
            val encodedId = java.net.URLEncoder.encode(bookId, "UTF-8")
            val targetPage = entry.page.coerceAtLeast(1)
            "[Kaynağı Fumiha’da aç](fumiha://open?bookId=$encodedId&page=$targetPage)"
        }
        if (entry.quote.isNotBlank()) {
            entry.quote.lineSequence().forEach { line ->
                append("> ").append(line).append('\n')
            }
            if (meta.isNotEmpty() || sourceLink != null) {
                append(listOfNotNull(meta.takeIf { it.isNotEmpty() }?.let { "_${it}_" }, sourceLink).joinToString(" · ")).append('\n')
            }
            append('\n')
        } else if (meta.isNotEmpty() || sourceLink != null) {
            append(listOfNotNull(meta.takeIf { it.isNotEmpty() }?.let { "_${it}_" }, sourceLink).joinToString(" · ")).append("\n\n")
        }
        if (entry.body.isNotBlank()) {
            append(entry.body.trim()).append("\n\n")
        }
        if (entry.inkStrokes.isNotEmpty()) {
            appendInkSvg(htmlEncode(meta.ifEmpty { "Sketch" }), entry.inkStrokes)
            append('\n')
        }
        append("---\n\n")
    }
}

internal fun Appendable.writeStudyNotebookPlainText(title: String, entries: List<StudyEntryView>) {
    append(title.ifBlank { "Çalışma Defteri" }).append("\n\n")
    for (entry in entries) {
        val meta = listOfNotNull(
            entry.bookTitle.takeIf { it.isNotBlank() },
            entry.page.takeIf { it > 0 }?.let { "s. $it" },
        ).joinToString(" · ")
        if (entry.quote.isNotBlank()) {
            append("“").append(entry.quote.trim()).append("”\n")
            if (meta.isNotEmpty()) append("[").append(meta).append("]\n")
            append('\n')
        } else if (meta.isNotEmpty()) {
            append("[").append(meta).append("]\n\n")
        }
        if (entry.body.isNotBlank()) {
            append(entry.body.trim()).append("\n\n")
        }
        if (entry.inkStrokes.isNotEmpty()) {
            append("[El yazısı çizimi]\n\n")
        }
        append("---\n\n")
    }
}

private val inkColor = Regex("#[\\da-fA-F]{3}(?:[\\da-fA-F]{3})?")
