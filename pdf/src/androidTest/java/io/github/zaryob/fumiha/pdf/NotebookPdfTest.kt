package io.github.zaryob.fumiha.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import io.github.zaryob.fumiha.core.ui.paperPrinter
import io.github.zaryob.fumiha.notebook.PenFeel
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.notebook.ScrapStroke
import io.github.zaryob.fumiha.reader.NotebookPrintDensity
import io.github.zaryob.fumiha.reader.drawNotebookPage
import io.github.zaryob.fumiha.reader.notebookPagePrinter
import io.github.zaryob.fumiha.reader.notebookPrintPixels
import java.io.File
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookPdfTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun wave(id: String, kind: String, color: String, width: Float, y: Float) = ScrapStroke(
        id, width, color, (0..160).map { 120f + it * 4.6f to y + 34f * sin(it / 13f) }, kind,
    )

    private val tips = listOf("pen", "brush", "pencil", "charcoal", "marker", "calligraphy", "calligraphyLeft", "ballpoint", "")

    private val pages = listOf(
        ScrapPage(
            template = "ruled",
            strokes = tips.mapIndexed { i, kind ->
                wave("s$i", kind, listOf("#1E1D1B", "#2E5E8E", "#D4A017")[i % 3], if (kind == "marker") 40f else 14f, 150f + i * 125f)
            },
        ),
        ScrapPage(
            template = "cornell",
            strokes = listOf(wave("u", "marker", "#D4A017", 60f, 420f)),
            items = listOf(
                ScrapItem("q", "quote", 60f, 200f, 700f, "Gerçek olayların doğal dizgesi, çok sıradışı şartlar altında olmadıkça.",
                    bookTitle = "Dune Mesihi", page = 24),
                ScrapItem("t", "text", 500f, 900f, 400f, "bu da notum"),
            ),
        ),
        ScrapPage(landscape = true),
        ScrapPage(template = "blank"),
        ScrapPage(template = "custom:red", items = listOf(ScrapItem("t2", "text", 100f, 100f, 500f, "日本語のメモ"))),
    )

    private fun red(id: String): Bitmap? =
        if (id != "custom:red") null else Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }

    private fun <T> written(pages: List<ScrapPage>, name: String, look: (File) -> T): T {
        val file = File(context.cacheDir, "$name.pdf")
        try {
            runBlocking { file.outputStream().use { writeNotebookPdf(context, pages, "dot", ::red, it) } }
            return look(file)
        } finally {
            file.delete()
        }
    }

    /** The file's pages as pixels, two to a point. */
    private fun rendered(file: File): List<Bitmap> =
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            (0 until pdf.pageCount).map { index ->
                pdf.openPage(index).use { page ->
                    Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, Matrix().apply { setScale(2f, 2f) }, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    }
                }
            }
        }

    private fun Bitmap.at(sheet: ScrapPage, x: Float, y: Float) =
        getPixel((x / sheet.width * width).toInt().coerceIn(0, width - 1), (y / sheet.height * height).toInt().coerceIn(0, height - 1))

    private fun Bitmap.darkest(sheet: ScrapPage, left: Float, top: Float, right: Float, bottom: Float): Int {
        var least = 255
        for (y in (top / sheet.height * height).toInt()..(bottom / sheet.height * height).toInt()) {
            for (x in (left / sheet.width * width).toInt()..(right / sheet.width * width).toInt()) {
                val pixel = getPixel(x, y)
                least = minOf(least, Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            }
        }
        return least
    }

    private fun assertNear(what: String, expected: Int, seen: Int) = assertTrue(
        "$what: ${Integer.toHexString(seen)} instead of ${Integer.toHexString(expected)}",
        abs(Color.red(expected) - Color.red(seen)) < 5 && abs(Color.green(expected) - Color.green(seen)) < 5 &&
            abs(Color.blue(expected) - Color.blue(seen)) < 5,
    )

    @Test fun eachPageIsOnePageInItsOwnProportionsOnItsOwnPaper() = written(pages, "pages") { file ->
        val seen = rendered(file)
        assertEquals(pages.size, seen.size)
        pages.forEachIndexed { i, page ->
            assertEquals("page ${i + 1}", page.width / page.height, seen[i].width / seen[i].height.toFloat(), 0.002f)
            if (i < 4) assertNear("the ground of page ${i + 1}", 0xFFFAF8F4.toInt(), seen[i].at(page, 4f, 4f))
        }
        val margin = seen[0].at(pages[0], 138f, 1275f)
        assertTrue("no margin line", Color.red(margin) - Color.blue(margin) > 30)
        assertTrue("no rules", seen[0].darkest(pages[0], 300f, 1250f, 304f, 1300f) < 217)
        assertTrue("no dots on the page on its side", seen[2].darkest(pages[2], 100f, 100f, 200f, 200f) < 205)
        assertTrue("blank paper is not blank", seen[3].darkest(pages[3], 100f, 100f, 200f, 200f) > 239)
        assertNear("the reader's own paper", Color.RED, seen[4].at(pages[4], 500f, 900f))
    }

    @Test fun aCardStandsWhereItWasPlacedAndOverTheInk() = written(pages, "card") { file ->
        val seen = rendered(file)[1]
        val page = pages[1]
        assertNear("the card's ground", 0xFFFAF8F4.toInt(), seen.at(page, 740f, 215f))
        assertTrue("no frame on the card's left", seen.darkest(page, 56f, 300f, 66f, 302f) < 217)
        assertTrue("no words on the card", seen.darkest(page, 120f, 220f, 740f, 260f) < 77)
        assertTrue("no words in the text box", seen.darkest(page, 508f, 910f, 700f, 950f) < 77)
    }

    @Test fun theFileLooksAsTheScreensDrawing() = written(pages, "tips") { file ->
        val seen = rendered(file)
        pages.take(3).forEachIndexed { i, page ->
            val size = notebookPrintPixels(page)
            val screen = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
            runBlocking {
                val measurer = TextMeasurer(createFontFamilyResolver(context), NotebookPrintDensity, LayoutDirection.Ltr, 0)
                val printer = notebookPagePrinter(pages, measurer, paperPrinter(context.resources))
                CanvasDrawScope().draw(NotebookPrintDensity, LayoutDirection.Ltr, Canvas(screen.asImageBitmap()), size) {
                    drawNotebookPage(page, "dot", null, printer)
                }
            }
            // Compared in patches, as edges and grains fall on different pixels.
            var worst = 0
            for (row in 0 until (page.height / 20).toInt()) for (column in 0 until (page.width / 20).toInt()) {
                var off = 0
                for (dy in 0 until 20) for (dx in 0 until 20) {
                    val x = column * 20f + dx + .5f
                    val y = row * 20f + dy + .5f
                    val a = screen.at(page, x, y)
                    val b = seen[i].at(page, x, y)
                    off += Color.red(a) + Color.green(a) + Color.blue(a) - Color.red(b) - Color.green(b) - Color.blue(b)
                }
                worst = maxOf(worst, abs(off) / 1200)
            }
            assertTrue("page ${i + 1} differs by $worst of 255", worst < 40)
        }
    }

    @Test fun aPageOfWritingIsASmallFile() {
        val writing = ScrapPage(strokes = (0 until 420).map { i ->
            val left = 60f + (i % 21) * 42f
            val top = 90f + (i / 21) * 60f
            ScrapStroke("w$i", 4f, "#1E1D1B",
                (0 until 60).map { left + it * .55f + 6f * sin(it / 4f + i) to top + 16f * sin(it / 5.3f + i) },
                if (i % 2 == 0) "pen" else "pencil", (0 until 60).map { PenFeel(.5f + .3f * sin(it / 9f)) })
        })
        written(listOf(writing), "writing") { assertTrue("${it.length()} bytes", it.length() < 700_000) }
    }

    /** Long enough to be made in parts: the pages follow each other as in the notebook, each on its own paper. */
    @Test fun aLongNotebookOnItsOwnPapersKeepsItsOrder() {
        val many = (0 until 24).map { ScrapPage(template = "custom:$it", landscape = it % 5 == 4, strokes = listOf(wave("w", "charcoal", "#1E1D1B", 40f, 600f))) }
        fun paper(number: Int) = Color.rgb(250 - number * 10, 100, number * 10)
        val file = File(context.cacheDir, "long.pdf")
        try {
            runBlocking {
                file.outputStream().use { out ->
                    writeNotebookPdf(context, many, "dot", { id ->
                        Bitmap.createBitmap(1500, 2000, Bitmap.Config.ARGB_8888).apply { eraseColor(paper(id.substringAfter(':').toInt())) }
                    }, out)
                }
            }
            val seen = rendered(file)
            assertEquals(many.size, seen.size)
            many.forEachIndexed { i, page ->
                assertEquals(page.width / page.height, seen[i].width / seen[i].height.toFloat(), 0.002f)
                assertNear("the paper of page ${i + 1}", paper(i), seen[i].at(page, page.width / 2, 300f))
                assertTrue("no ink on page ${i + 1}", seen[i].darkest(page, 480f, 560f, 520f, 640f) < 60)
            }
        } finally {
            file.delete()
        }
    }
}
