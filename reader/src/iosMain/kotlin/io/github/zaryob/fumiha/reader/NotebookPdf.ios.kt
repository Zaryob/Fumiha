package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.LayoutDirection
import io.github.zaryob.fumiha.core.ui.paperPrinter
import io.github.zaryob.fumiha.notebook.ScrapPage
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFURLRef
import platform.CoreGraphics.CGPDFContextClose
import platform.CoreGraphics.CGPDFContextCreateWithURL
import platform.CoreGraphics.CGContextBeginPage
import platform.CoreGraphics.CGContextEndPage
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGRectMake
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSURL

/**
 * Writes a notebook as it looks to the file at [path]: one page of the file for each of its [pages],
 * in their order and proportions, on their own paper. [template] is the notebook's paper;
 * [paperPicture] reads the picture of a paper the reader brought in, and is asked for one page at a
 * time. Each page goes to the file as it is finished. False when the file could not be made.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
suspend fun writeNotebookPdf(
    pages: List<ScrapPage>,
    template: String,
    path: String,
    paperPicture: suspend (String) -> ImageBitmap?,
): Boolean {
    val measurer = TextMeasurer(createFontFamilyResolver(), NotebookPrintDensity, LayoutDirection.Ltr, cacheSize = 0)
    val papers = pages.map { it.template ?: template }.toSet()
    val printer = notebookPagePrinter(pages, measurer, paperPrinter(papers, measurer, PdfText), PdfText)
    @Suppress("UNCHECKED_CAST")
    val url = CFBridgingRetain(NSURL.fileURLWithPath(path)) as CFURLRef?
    val context = CGPDFContextCreateWithURL(url, null, null)
    CFRelease(url)
    if (context == null) return false
    try {
        for (page in pages) {
            currentCoroutineContext().ensureActive()
            val picture = paperPicture(page.template ?: template)
            autoreleasepool {
                val (width, height) = notebookPrintPoints(page)
                memScoped {
                    CGContextBeginPage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()).getPointer(this))
                }
                // Core Graphics counts up from the foot of the page, the drawing down from its head.
                val scale = notebookPrintScale(page).toDouble()
                CGContextTranslateCTM(context, 0.0, height.toDouble())
                CGContextScaleCTM(context, scale, -scale)
                PdfCanvas(context).use { canvas ->
                    CanvasDrawScope().draw(NotebookPrintDensity, LayoutDirection.Ltr, canvas, notebookPrintPixels(page)) {
                        drawNotebookPage(page, template, picture, printer)
                    }
                }
                CGContextEndPage(context)
            }
        }
        CGPDFContextClose(context)
    } finally {
        CFRelease(context)
    }
    return true
}
