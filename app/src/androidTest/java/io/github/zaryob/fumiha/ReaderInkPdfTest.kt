package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderInkPdfTest {
    @Test fun writesPageInkInOrderAndKeepsNotebookGeometry() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val output = File.createTempFile("handwriting", ".pdf", context.cacheDir)
        try {
            val ink = mapOf(
                "12" to """[{"w":18,"c":"#0000FF","kind":"pen","pts":"200,200 800,200"}]""",
                "notebook" to """[{"w":14,"c":"#000000","paperAspect":2,"kind":"pen","pts":"200,200 800,200"}]""",
                "2" to """[{"w":18,"c":"#FF0000","kind":"pen","pts":"200,200 800,200"}]""",
            )
            output.outputStream().use { writeInkPdf(context, "Fumiha", ink, it) }
            PdfRenderer(ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                assertEquals(3, pdf.pageCount)
                pdf.openPage(0).use { page ->
                    val pixel = renderInkPixel(page, 297, 197)
                    assertTrue(Color.red(pixel) > 200 && Color.blue(pixel) < 50)
                }
                pdf.openPage(1).use { page ->
                    val pixel = renderInkPixel(page, 297, 197)
                    assertTrue(Color.blue(pixel) > 200 && Color.red(pixel) < 50)
                }
                pdf.openPage(2).use { page ->
                    assertTrue(Color.red(renderInkPixel(page, 297, 350)) < 50)
                }
            }
        } finally {
            output.delete()
        }
    }

    private fun renderInkPixel(page: PdfRenderer.Page, x: Int, y: Int): Int {
        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        return try {
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap.getPixel(x, y)
        } finally {
            bitmap.recycle()
        }
    }
}
