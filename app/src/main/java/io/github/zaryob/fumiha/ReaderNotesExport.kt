package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.pdf.R as PdfR

import io.github.zaryob.fumiha.state.inkFields
import io.github.zaryob.fumiha.state.inkSheetPage
import android.content.Context
import android.text.TextUtils.htmlEncode
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.inkWidthFactor
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.data.ReaderNotes
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.inkStrokeOpacity
import io.github.zaryob.fumiha.state.shapeDashIntervals
import io.github.zaryob.fumiha.state.shapeLineStyles
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.StudyEntryView
import io.github.zaryob.fumiha.reader.R as ReaderResources
import io.github.zaryob.fumiha.pdf.PdfInkSheet
import io.github.zaryob.fumiha.pdf.PdfNoteEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal data class NotesExportOptions(
    val includeChapter: Boolean = true,
    val includeTime: Boolean = true,
    val includePage: Boolean = true,
    val selectedIds: Set<String>? = null,
)

internal fun chapterForPage(page: Int, chapters: List<DocumentChapter>): String? =
    if (page <= 0 || chapters.isEmpty()) null
    else chapters.lastOrNull { it.page <= page }?.title?.trim()?.takeIf { it.isNotEmpty() }

internal fun formatExportTimestamp(millis: Long): String? =
    if (millis <= 0L) null
    else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

internal fun buildNoteMetadataParts(
    label: String,
    chapter: String?,
    pageLabel: String?,
    timestamp: String?,
    options: NotesExportOptions,
): List<String> = listOfNotNull(
    label.takeIf { it.isNotBlank() },
    chapter?.takeIf { options.includeChapter && it.isNotBlank() },
    pageLabel?.takeIf { options.includePage && it.isNotBlank() },
    timestamp?.takeIf { options.includeTime && it.isNotBlank() },
)

internal fun readerNoteHeading(
    context: Context,
    format: BookFormat,
    mark: ReaderAnnotation,
    chapters: List<DocumentChapter>,
    options: NotesExportOptions,
): String {
    val label = context.getString(
        if (io.github.zaryob.fumiha.state.quoteOfNoteId(mark.id) != null) io.github.zaryob.fumiha.reader.R.string.reader_notebook_quote_short
        else if (mark.style == "box") R.string.tools_sel_box else if (mark.underline) R.string.tools_underline else R.string.tools_highlight,
    )
    val page = mark.target.page.takeIf { it > 0 }
    val locator = mark.target.locator?.let { runCatching { JSONObject(it) }.getOrNull() }
    val resource = locator?.optString("title")?.takeIf { it.isNotBlank() }
        ?: locator?.optString("href")?.takeIf { it.isNotBlank() }
    val chapter = resource ?: chapterForPage(mark.target.page, chapters)
    val pageLabel = when {
        page == null -> null
        format == BookFormat.PDF -> context.getString(PdfR.string.tools_notes_export_page, page)
        else -> context.getString(R.string.tools_notes_export_position, page)
    }
    val time = formatExportTimestamp(mark.createdAt)
    return buildNoteMetadataParts(label, chapter, pageLabel, time, options).joinToString(" · ")
}

internal fun decodeInk(raw: String): List<DemoStroke> = decodeInkStrokes(raw).map { it.first }

/**
 * Saved strokes as the open book keeps them: what draws each, and with it the name, the note and
 * the text it stands by when it was saved with them. A stroke saved without them is exactly what
 * [decodeInk] gives.
 */
internal fun decodeInkFields(raw: String): List<Map<String, Any>> =
    decodeInkStrokes(raw).map { (stroke, kept) -> stroke.inkFields() + kept }

private val inkKeptFields = listOf(
    io.github.zaryob.fumiha.state.INK_ID, io.github.zaryob.fumiha.state.INK_GROUP, io.github.zaryob.fumiha.state.INK_ANCHOR,
)

private fun decodeInkStrokes(raw: String): List<Pair<DemoStroke, Map<String, String>>> {
    val strokes = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return (0 until strokes.length()).mapNotNull { index ->
        val stroke = strokes.optJSONObject(index) ?: return@mapNotNull null
        val kept = inkKeptFields.mapNotNull { key -> (stroke.opt(key) as? String)?.takeIf { it.isNotEmpty() }?.let { key to it } }.toMap()
        val width = stroke.optDouble("w").toFloat().takeIf { it.isFinite() && it > 0 } ?: return@mapNotNull null
        val points = stroke.optString("pts").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val color = stroke.optString("c", "#000")
        val kind = stroke.optString("kind").ifBlank { if (color == "#E4C680") "marker" else "" }
        val pageWidth = stroke.optDouble("pageWidth", 0.0).toFloat().takeIf { it.isFinite() && it > 0 } ?: 0f
        DemoStroke(width, color, points, kind, pageWidth, paperAspect = stroke.optDouble("paperAspect", 0.0).toFloat(),
            dash = stroke.optString("dash").takeIf { it in shapeLineStyles }.orEmpty(),
            text = stroke.optString("text")) to kept
    }
}

/** The annotations of a notes export, already named and in page order, as the PDF printer takes them. */
internal fun pdfNoteEntries(
    context: Context,
    book: Book,
    notes: ReaderNotes,
    options: NotesExportOptions,
    chapters: List<DocumentChapter>,
): List<PdfNoteEntry> =
    notes.annotations.mapNotNull { (id, raw) -> ReaderAnnotation.decode(id, raw) }
        .filter { options.selectedIds?.contains(it.id) != false }
        .sortedBy { it.target.page }
        .map {
            PdfNoteEntry(
                heading = readerNoteHeading(context, book.format, it, chapters, options),
                quote = it.target.text,
                note = it.note,
                ink = it.inkStrokes(),
            )
        }

/** The handwriting a notes export prints after its text, labelled by page. */
internal fun pdfInkSheets(context: Context, notes: ReaderNotes, options: NotesExportOptions): List<PdfInkSheet> {
    if (options.selectedIds != null) return emptyList()
    val pages = notes.ink.mapNotNull { (slot, raw) ->
        slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to decodeInk(raw) }
    }.filter { it.second.isNotEmpty() }.sortedBy { it.first }.map { (page, strokes) ->
        val label = if (options.includePage) context.getString(PdfR.string.tools_notes_export_page, inkSheetPage(page)) else null
        PdfInkSheet(label, strokes)
    }
    val notebook = notes.ink["notebook"]?.let(::decodeInk).orEmpty()
    return if (notebook.isEmpty()) pages else pages + PdfInkSheet(context.getString(PdfR.string.tools_notes_export_ink_notebook), notebook)
}

internal fun Appendable.writeReaderNotes(
    context: Context,
    book: Book,
    notes: ReaderNotes,
    options: NotesExportOptions = NotesExportOptions(),
    chapters: List<DocumentChapter> = emptyList(),
) {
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

    val selected = options.selectedIds
    val marks = notes.annotations.mapNotNull { (id, raw) -> ReaderAnnotation.decode(id, raw) }
        .filter { selected == null || it.id in selected }
        .sortedBy { it.target.page }
    if (marks.isNotEmpty()) {
        append("<h2>", htmlEncode(context.getString(ReaderResources.string.tools_annotations)), "</h2>\n")
        for (mark in marks) {
            val heading = readerNoteHeading(context, book.format, mark, chapters, options)
            append("<section><h3>", htmlEncode(heading), "</h3><blockquote>", htmlEncode(mark.target.text), "</blockquote>\n")
            if (mark.note.isNotBlank()) append("<p class=\"note\">", htmlEncode(mark.note), "</p>\n")
            // A note written by hand comes with its handwriting.
            appendInkSvg(htmlEncode(heading), mark.inkStrokes())
            append("</section>\n")
        }
    }

    if (selected == null && notes.text.isNotBlank()) {
        append("<h2>", htmlEncode(context.getString(PdfR.string.tools_notes_export_notebook)), "</h2>\n")
        append("<p class=\"note\">", htmlEncode(notes.text), "</p>\n")
    }

    if (selected == null) {
        val inkPages = notes.ink.mapNotNull { (slot, raw) ->
            slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to raw }
        }.sortedBy { it.first }
        if (inkPages.isNotEmpty() || "notebook" in notes.ink) {
            append("<h2>", htmlEncode(context.getString(PdfR.string.tools_notes_export_ink)), "</h2>\n")
            for ((page, raw) in inkPages) {
                val label = if (options.includePage) context.getString(PdfR.string.tools_notes_export_page, inkSheetPage(page)) else ""
                appendInk(label, decodeInk(raw))
            }
            notes.ink["notebook"]?.let {
                appendInk(context.getString(PdfR.string.tools_notes_export_ink_notebook), decodeInk(it))
            }
        }
    }
    append("</body></html>\n")
}

internal fun Appendable.writeReaderNotesMarkdown(
    context: Context,
    book: Book,
    notes: ReaderNotes,
    options: NotesExportOptions = NotesExportOptions(),
    chapters: List<DocumentChapter> = emptyList(),
) {
    val title = book.title.ifBlank { book.filename }
    append("# ", title, "\n\n")
    val meta = listOf(book.author, book.filename).filter { it.isNotBlank() }.joinToString(" · ")
    if (meta.isNotEmpty()) append("_", meta, "_\n\n")

    val selected = options.selectedIds
    val marks = notes.annotations.mapNotNull { (id, raw) -> ReaderAnnotation.decode(id, raw) }
        .filter { selected == null || it.id in selected }
        .sortedBy { it.target.page }
    if (marks.isNotEmpty()) {
        append("## ", context.getString(ReaderResources.string.tools_annotations), "\n\n")
        for (mark in marks) {
            val heading = readerNoteHeading(context, book.format, mark, chapters, options)
            if (heading.isNotBlank()) append("### ", heading, "\n\n")
            mark.target.text.trim().lines().forEach { line -> append("> ", line, "\n") }
            append("\n")
            if (mark.note.isNotBlank()) append(mark.note.trim(), "\n\n")
            val cardStrokes = mark.inkStrokes()
            if (cardStrokes.isNotEmpty()) {
                appendInkSvg(htmlEncode(heading.ifBlank { "Ink" }), cardStrokes)
                append("\n")
            }
            append("---\n\n")
        }
    }
    if (selected == null && notes.text.isNotBlank()) {
        append("## ", context.getString(PdfR.string.tools_notes_export_notebook), "\n\n")
        append(notes.text.trim(), "\n\n")
    }
    if (selected == null) {
        val inkPages = notes.ink.mapNotNull { (slot, raw) ->
            slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to decodeInk(raw) }?.takeIf { it.second.isNotEmpty() }
        }.sortedBy { it.first }
        val notebookInk = notes.ink["notebook"]?.let(::decodeInk).orEmpty()
        if (inkPages.isNotEmpty() || notebookInk.isNotEmpty()) {
            append("## ", context.getString(PdfR.string.tools_notes_export_ink), "\n\n")
            for ((page, strokes) in inkPages) {
                val label = if (options.includePage) context.getString(PdfR.string.tools_notes_export_page, inkSheetPage(page)) else ""
                if (label.isNotBlank()) append("### ", label, "\n\n")
                strokes.filter { it.kind == "textbox" && it.text.isNotBlank() }.forEach { tb ->
                    append(tb.text.trim(), "\n\n")
                }
                appendInkSvg(htmlEncode(label.ifBlank { "Ink" }), strokes)
                append("\n")
            }
            if (notebookInk.isNotEmpty()) {
                val nbLabel = context.getString(PdfR.string.tools_notes_export_ink_notebook)
                append("### ", nbLabel, "\n\n")
                notebookInk.filter { it.kind == "textbox" && it.text.isNotBlank() }.forEach { tb ->
                    append(tb.text.trim(), "\n\n")
                }
                appendInkSvg(htmlEncode(nbLabel), notebookInk)
                append("\n")
            }
        }
    }
}

internal fun Appendable.writeReaderNotesPlainText(
    context: Context,
    book: Book,
    notes: ReaderNotes,
    options: NotesExportOptions = NotesExportOptions(),
    chapters: List<DocumentChapter> = emptyList(),
) {
    val title = book.title.ifBlank { book.filename }
    append(title, "\n")
    val meta = listOf(book.author, book.filename).filter { it.isNotBlank() }.joinToString(" · ")
    if (meta.isNotEmpty()) append(meta, "\n")
    append("\n")

    val selected = options.selectedIds
    val marks = notes.annotations.mapNotNull { (id, raw) -> ReaderAnnotation.decode(id, raw) }
        .filter { selected == null || it.id in selected }
        .sortedBy { it.target.page }
    if (marks.isNotEmpty()) {
        append(context.getString(ReaderResources.string.tools_annotations), "\n\n")
        for (mark in marks) {
            val heading = readerNoteHeading(context, book.format, mark, chapters, options)
            if (heading.isNotBlank()) append("[", heading, "]\n")
            append("\"", mark.target.text.trim(), "\"\n")
            if (mark.note.isNotBlank()) append(mark.note.trim(), "\n")
            if (mark.inkStrokes().isNotEmpty()) {
                append("[", context.getString(PdfR.string.tools_notes_export_ink), "]\n")
            }
            append("\n")
        }
    }
    if (selected == null && notes.text.isNotBlank()) {
        append(context.getString(PdfR.string.tools_notes_export_notebook), "\n\n")
        append(notes.text.trim(), "\n\n")
    }
    if (selected == null) {
        val inkPages = notes.ink.mapNotNull { (slot, raw) ->
            slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to decodeInk(raw) }?.takeIf { it.second.isNotEmpty() }
        }.sortedBy { it.first }
        val notebookInk = notes.ink["notebook"]?.let(::decodeInk).orEmpty()
        if (inkPages.isNotEmpty() || notebookInk.isNotEmpty()) {
            append(context.getString(PdfR.string.tools_notes_export_ink), "\n\n")
            for ((page, strokes) in inkPages) {
                val pagePart = if (options.includePage) context.getString(PdfR.string.tools_notes_export_page, inkSheetPage(page)) else null
                val countLabel = context.resources.getQuantityString(ReaderResources.plurals.tools_ink_strokes, strokes.size, strokes.size)
                append("[", listOfNotNull(pagePart, countLabel).joinToString(" · "), "]\n")
                strokes.filter { it.kind == "textbox" && it.text.isNotBlank() }.forEach { tb ->
                    append(tb.text.trim(), "\n")
                }
                append("\n")
            }
            if (notebookInk.isNotEmpty()) {
                val nbLabel = context.getString(PdfR.string.tools_notes_export_ink_notebook)
                val countLabel = context.resources.getQuantityString(ReaderResources.plurals.tools_ink_strokes, notebookInk.size, notebookInk.size)
                append("[", nbLabel, " · ", countLabel, "]\n")
                notebookInk.filter { it.kind == "textbox" && it.text.isNotBlank() }.forEach { tb ->
                    append(tb.text.trim(), "\n")
                }
                append("\n")
            }
        }
    }
}

internal fun readerNoteLocation(context: Context, format: BookFormat, target: TextTarget): String? {
    val page = target.page.takeIf { it > 0 }
    if (format == BookFormat.PDF) return page?.let { context.getString(PdfR.string.tools_notes_export_page, it) }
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
        if (stroke.kind == "textbox" && stroke.text.isNotBlank()) {
            val point = points.first()
            val fontSize = (stroke.w * 1.8f).coerceAtLeast(12f)
            stroke.text.lines().forEachIndexed { idx, line ->
                val y = point.y + idx * fontSize * 1.25f
                append("<text x=\"${point.x}\" y=\"$y\" fill=\"$color\" font-size=\"$fontSize\" font-family=\"sans-serif\">${htmlEncode(line)}</text>\n")
            }
        } else if (stroke.kind == "fill" && points.size >= 3) {
            val coords = points.joinToString(" ") { "${it.x},${it.y}" }
            append("<polygon points=\"$coords\" fill=\"$color\" opacity=\"$opacity\"/>\n")
        } else if (points.size == 1) {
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
    append("# ").append(title.ifBlank { "Notebook" }).append("\n\n")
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

internal fun Appendable.writeStudyNotebookPlainText(title: String, entries: List<StudyEntryView>, handwriting: String = "[Handwritten drawing]") {
    append(title.ifBlank { "Notebook" }).append("\n\n")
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
            append(handwriting).append("\n\n")
        }
        append("---\n\n")
    }
}

private val inkColor = Regex("#[\\da-fA-F]{3}(?:[\\da-fA-F]{3})?")
