package io.github.zaryob.fumiha.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.LayoutDirection
import io.github.zaryob.fumiha.core.ui.paperPrinter
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.reader.NotebookPrintDensity
import io.github.zaryob.fumiha.reader.drawNotebookPage
import io.github.zaryob.fumiha.reader.notebookPagePrinter
import io.github.zaryob.fumiha.reader.notebookPrintPixels
import io.github.zaryob.fumiha.reader.notebookPrintPoints
import io.github.zaryob.fumiha.reader.notebookPrintScale
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext

/**
 * Writes a notebook as it looks: one page of the file for each of its [pages], in their order and
 * proportions, on their own paper. [template] is the notebook's paper; [paperPicture] reads the
 * picture of a paper the reader brought in, and is asked for one page at a time.
 */
suspend fun writeNotebookPdf(
    context: Context,
    pages: List<ScrapPage>,
    template: String,
    paperPicture: (String) -> Bitmap?,
    output: OutputStream,
) {
    val measurer = TextMeasurer(createFontFamilyResolver(context), NotebookPrintDensity, LayoutDirection.Ltr, cacheSize = 0)
    val printer = notebookPagePrinter(pages, measurer, paperPrinter(context.resources))
    var joiner: PdfJoiner? = null
    var pdf = PdfDocument()
    // What the document at hand keeps in memory until it is written.
    var sheets = 0
    val pictures = HashSet<Bitmap>()
    try {
        pages.forEachIndexed { index, page ->
            coroutineContext.ensureActive()
            if (sheets >= PART_SHEETS || pictures.sumOf { it.allocationByteCount.toLong() } >= PART_PICTURE_BYTES) {
                val whole = joiner ?: PdfJoiner(output).also { joiner = it }
                whole.add(pdf.bytes())
                pdf.close()
                pdf = PdfDocument()
                sheets = 0
                pictures.clear()
            }
            val (width, height) = notebookPrintPoints(page)
            val sheet = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, index + 1).create())
            sheets++
            try {
                val scale = notebookPrintScale(page)
                sheet.canvas.scale(scale, scale)
                val picture = paperPicture(page.template ?: template)?.also { pictures += it }
                CanvasDrawScope().draw(NotebookPrintDensity, LayoutDirection.Ltr, Canvas(sheet.canvas), notebookPrintPixels(page)) {
                    drawNotebookPage(page, template, picture?.asImageBitmap(), printer)
                }
            } finally {
                pdf.finishPage(sheet)
            }
        }
        joiner?.run {
            add(pdf.bytes())
            finish()
        } ?: pdf.writeTo(output)
    } finally {
        pdf.close()
    }
}

private fun PdfDocument.bytes(): ByteArray = ByteArrayOutputStream().also(::writeTo).toByteArray()

/** A part of a long notebook ends after this many pages, or when its papers' pictures take this much. */
private const val PART_SHEETS = 60
private const val PART_PICTURE_BYTES = 64L * 1024 * 1024
