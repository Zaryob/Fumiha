package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.inkSheetPage
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.ReaderNotes
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.shapeDashIntervals
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.StudyEntryView
import io.github.zaryob.fumiha.prototype.data.inkMultipliesOntoPage
import io.github.zaryob.fumiha.prototype.data.inkStrokeOpacity
import io.github.zaryob.fumiha.prototype.data.parseStrokePoints
import io.github.zaryob.fumiha.prototype.reader.R as ReaderResources
import java.io.OutputStream

private const val PAGE_WIDTH = 595
private const val PAGE_HEIGHT = 842
private const val MARGIN = 48f
private const val TEXT_WIDTH = PAGE_WIDTH - 2 * MARGIN

/**
 * Lays text out on A4 pages from top to bottom, starting a new page whenever the next line no
 * longer fits. Everything is black on white, so the file prints and reads the same on E Ink.
 */
private class PdfFlow(private val output: OutputStream) {
    private val pdf = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var number = 0
    private var y = MARGIN

    val canvas: Canvas get() = (page ?: newPage()).canvas

    private fun newPage(): PdfDocument.Page {
        page?.let(pdf::finishPage)
        number += 1
        y = MARGIN
        return pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create()).also {
            it.canvas.drawColor(Color.WHITE)
            page = it
        }
    }

    fun breakPage() {
        newPage()
    }

    fun space(points: Float) {
        y += points
    }

    /** Draws [text], indented by [indent], with an optional rule down its left edge as a quotation mark. */
    fun text(text: String, paint: TextPaint, indent: Float = 0f, quoteRule: Boolean = false, after: Float = 6f) {
        if (text.isBlank()) return
        val width = (TEXT_WIDTH - indent).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .build()
        var line = 0
        while (line < layout.lineCount) {
            if (page == null || y + layout.getLineBottom(line) - layout.getLineTop(line) > PAGE_HEIGHT - MARGIN) newPage()
            // As many lines as fit on this page, drawn as one slice of the layout.
            var last = line
            val sliceTop = layout.getLineTop(line)
            while (last + 1 < layout.lineCount && y + layout.getLineBottom(last + 1) - sliceTop <= PAGE_HEIGHT - MARGIN) last++
            val sliceBottom = layout.getLineBottom(last)
            val canvas = canvas
            canvas.save()
            canvas.translate(MARGIN + indent, y - sliceTop)
            canvas.clipRect(0f, sliceTop.toFloat(), width.toFloat(), sliceBottom.toFloat())
            layout.draw(canvas)
            canvas.restore()
            if (quoteRule) {
                canvas.drawRect(MARGIN + indent - 10f, y, MARGIN + indent - 8f, y + sliceBottom - sliceTop, rulePaint)
            }
            y += sliceBottom - sliceTop
            line = last + 1
        }
        y += after
    }

    fun rule() {
        if (page == null || y + 12f > PAGE_HEIGHT - MARGIN) newPage()
        y += 4f
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 0.75f, rulePaint)
        y += 10f
    }

    /** Draws handwriting in a box as wide as the text, starting a new page when it does not fit. */
    fun ink(strokes: List<DemoStroke>, label: String?) {
        if (strokes.isEmpty()) return
        val aspect = strokes.firstNotNullOfOrNull { it.paperAspect.takeIf { ratio -> ratio in 0.1f..10f } }
            ?: (READER_INK_WIDTH.toFloat() / READER_INK_HEIGHT)
        val maxHeight = PAGE_HEIGHT - 2 * MARGIN - 24f
        val width = minOf(TEXT_WIDTH, maxHeight * aspect)
        val height = width / aspect
        if (page == null || y + height + 24f > PAGE_HEIGHT - MARGIN) newPage()
        if (label != null) text(label, captionPaint, after = 4f)
        val left = MARGIN + (TEXT_WIDTH - width) / 2
        canvas.drawRect(left, y, left + width, y + height, framePaint)
        drawStrokes(canvas, strokes, left, y, width, height)
        y += height + 12f
    }

    fun finish() {
        if (page == null) newPage()
        page?.let(pdf::finishPage)
        page = null
        pdf.writeTo(output)
        pdf.close()
    }

    fun close() {
        page?.let(pdf::finishPage)
        page = null
        pdf.close()
    }
}

private val rulePaint = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }
private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 0.75f }
private val titlePaint = textPaint(20f, Typeface.create(Typeface.SERIF, Typeface.BOLD))
private val headingPaint = textPaint(14f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD))
private val subheadingPaint = textPaint(11f, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD))
private val bodyPaint = textPaint(11.5f, Typeface.create(Typeface.SERIF, Typeface.NORMAL))
private val quotePaint = textPaint(11.5f, Typeface.create(Typeface.SERIF, Typeface.ITALIC))
private val captionPaint = textPaint(9.5f, Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL))

private fun textPaint(size: Float, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.BLACK
    textSize = size
    typeface = face
}

/** Draws strokes saved in the reader's ink coordinates into the given box. */
internal fun drawStrokes(canvas: Canvas, strokes: List<DemoStroke>, left: Float, top: Float, width: Float, height: Float) {
    canvas.save()
    canvas.clipRect(left, top, left + width, top + height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    for (stroke in strokes) {
        val points = parseStrokePoints(stroke.pts).filter { (x, y) -> x.isFinite() && y.isFinite() }
        val first = points.firstOrNull() ?: continue
        val hex = stroke.c.let { color ->
            if (color.length == 4 && color.startsWith('#')) color.substring(1).map { "$it$it" }.joinToString("", prefix = "#") else color
        }
        paint.color = runCatching { Color.parseColor(hex) }.getOrDefault(Color.BLACK)
        paint.alpha = (255 * inkStrokeOpacity(stroke.kind, stroke.w)).toInt()
        val thickness = stroke.pageWidth.takeIf { it > 0f } ?: stroke.w
        paint.strokeWidth = thickness * width / READER_INK_WIDTH
        paint.pathEffect = shapeDashIntervals(stroke.dash, paint.strokeWidth)?.let { android.graphics.DashPathEffect(it, 0f) }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            paint.blendMode = if (inkMultipliesOntoPage(stroke.kind)) android.graphics.BlendMode.MULTIPLY else null
        }
        val x = left + first.first * width / READER_INK_WIDTH
        val y = top + first.second * height / READER_INK_HEIGHT
        when {
            stroke.kind == "textbox" && stroke.text.isNotBlank() -> {
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                paint.textSize = (stroke.w * 1.8f * width / READER_INK_WIDTH).coerceAtLeast(8f)
                val lineStep = paint.textSize * 1.25f
                stroke.text.lines().forEachIndexed { idx, line ->
                    canvas.drawText(line, x, y + idx * lineStep, paint)
                }
            }
            stroke.kind == "fill" && points.size >= 3 -> {
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                val path = Path().apply {
                    moveTo(x, y)
                    for ((px, py) in points.drop(1)) lineTo(left + px * width / READER_INK_WIDTH, top + py * height / READER_INK_HEIGHT)
                    close()
                }
                canvas.drawPath(path, paint)
            }
            points.size == 1 -> {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x, y, paint.strokeWidth / 2f, paint)
            }
            else -> {
                paint.style = Paint.Style.STROKE
                val path = Path().apply {
                    moveTo(x, y)
                    for ((px, py) in points.drop(1)) lineTo(left + px * width / READER_INK_WIDTH, top + py * height / READER_INK_HEIGHT)
                }
                canvas.drawPath(path, paint)
            }
        }
    }
    canvas.restore()
}

/** A book's highlights, notes, notebook text and handwriting as one PDF. */
internal fun writeReaderNotesPdf(
    context: Context,
    book: Book,
    notes: ReaderNotes,
    output: OutputStream,
    options: NotesExportOptions = NotesExportOptions(),
    chapters: List<DocumentChapter> = emptyList(),
) {
    val flow = PdfFlow(output)
    try {
        flow.text(book.title.ifBlank { book.filename }, titlePaint, after = 4f)
        flow.text(listOf(book.author, book.filename).filter { it.isNotBlank() }.joinToString(" · "), captionPaint, after = 14f)

        val selected = options.selectedIds
        val marks = notes.annotations.mapNotNull { (id, raw) -> ReaderAnnotation.decode(id, raw) }
            .filter { selected == null || it.id in selected }
            .sortedBy { it.target.page }
        if (marks.isNotEmpty()) {
            flow.text(context.getString(ReaderResources.string.tools_annotations), headingPaint, after = 8f)
            for (mark in marks) {
                val heading = readerNoteHeading(context, book.format, mark, chapters, options)
                flow.text(heading, subheadingPaint, after = 3f)
                flow.text(mark.target.text, quotePaint, indent = 14f, quoteRule = true, after = 4f)
                if (mark.note.isNotBlank()) flow.text(mark.note, bodyPaint, after = 4f)
                // A note written by hand comes with its handwriting.
                mark.inkStrokes().takeIf { it.isNotEmpty() }?.let { flow.ink(it, null) }
                flow.rule()
            }
        }

        if (selected == null && notes.text.isNotBlank()) {
            flow.space(6f)
            flow.text(context.getString(R.string.tools_notes_export_notebook), headingPaint, after = 8f)
            flow.text(notes.text, bodyPaint, after = 10f)
        }

        if (selected == null) {
            val inkPages = notes.ink.mapNotNull { (slot, raw) ->
                slot.toIntOrNull()?.takeIf { it > 0 }?.let { it to decodeInk(raw) }
            }.filter { it.second.isNotEmpty() }.sortedBy { it.first }
            val notebookInk = notes.ink["notebook"]?.let(::decodeInk).orEmpty()
            if (inkPages.isNotEmpty() || notebookInk.isNotEmpty()) {
                flow.space(6f)
                flow.text(context.getString(R.string.tools_notes_export_ink), headingPaint, after = 8f)
                for ((page, strokes) in inkPages) {
                    val pageHeader = if (options.includePage) context.getString(R.string.tools_notes_export_page, inkSheetPage(page)) else null
                    flow.ink(strokes, pageHeader)
                }
                flow.ink(notebookInk, context.getString(R.string.tools_notes_export_ink_notebook))
            }
        }
        flow.finish()
    } catch (error: Throwable) {
        flow.close()
        throw error
    }
}

/** A study notebook's entries: each quotation with its source, the reader's own text and sketches. */
internal fun writeStudyNotebookPdf(title: String, fallbackTitle: String, entries: List<StudyEntryView>, output: OutputStream) {
    val flow = PdfFlow(output)
    try {
        flow.text(title.ifBlank { fallbackTitle }, titlePaint, after = 14f)
        for (entry in entries) {
            val meta = listOfNotNull(
                entry.bookTitle.takeIf { it.isNotBlank() },
                entry.page.takeIf { it > 0 }?.let { "s. $it" },
            ).joinToString(" · ")
            if (entry.quote.isNotBlank()) flow.text(entry.quote.trim(), quotePaint, indent = 14f, quoteRule = true, after = 3f)
            if (meta.isNotEmpty()) flow.text(meta, captionPaint, after = 6f)
            if (entry.body.isNotBlank()) flow.text(entry.body.trim(), bodyPaint, after = 6f)
            flow.ink(entry.inkStrokes, null)
            flow.rule()
        }
        flow.finish()
    } catch (error: Throwable) {
        flow.close()
        throw error
    }
}
