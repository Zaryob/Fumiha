@file:OptIn(ExperimentalForeignApi::class)

package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.LayoutDirection
import io.github.zaryob.fumiha.core.ui.ScreenText
import io.github.zaryob.fumiha.core.ui.paperPrinter
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.notebook.ScrapStroke
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.runBlocking
import platform.CoreFoundation.CFURLRef
import platform.CoreGraphics.*
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.PDFKit.PDFDocument
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotebookPdfTest {
    private fun wave(id: String, kind: String, color: String, width: Float, y: Float) = ScrapStroke(
        id, width, color, (0..160).map { 120f + it * 4.6f to y + 34f * sin(it / 13f) }, kind,
    )

    private val tips = listOf("pen", "brush", "pencil", "charcoal", "marker", "calligraphy", "calligraphyLeft", "ballpoint", "")

    private val pages = listOf(
        ScrapPage(
            template = "ruled",
            strokes = tips.mapIndexed { i, kind -> wave("s$i", kind, listOf("#1E1D1B", "#2E5E8E", "#D4A017")[i % 3], if (kind == "marker") 40f else 14f, 150f + i * 125f) },
        ),
        ScrapPage(
            template = "cornell",
            strokes = listOf(wave("u", "marker", "#D4A017", 60f, 420f)),
            items = listOf(
                ScrapItem("q", "quote", 60f, 200f, 700f, "Gerçek olayların doğal dizgesi, çok sıradışı şartlar altında olmadıkça.",
                    bookTitle = "Dune Mesihi", page = 24),
                ScrapItem("long", "quote", 330f, 560f, 600f, "Olsa olsa.", page = 4,
                    bookTitle = "Göçmen Kuşların Yolu ve çok uzun adıyla iki satıra sığmayan başka bir kitabın tam adı"),
                ScrapItem("t", "text", 500f, 900f, 400f, "bu da notum"),
            ),
        ),
        ScrapPage(landscape = true),
        ScrapPage(template = "blank"),
        ScrapPage(template = "custom:red", items = listOf(ScrapItem("t2", "text", 100f, 100f, 500f, "日本語のメモ"))),
    )

    private fun red() = ImageBitmap(100, 100).also { image ->
        CanvasDrawScope().draw(NotebookPrintDensity, LayoutDirection.Ltr, Canvas(image), androidx.compose.ui.geometry.Size(100f, 100f)) {
            drawRect(Color.Red)
        }
    }

    private fun write(pages: List<ScrapPage>, name: String = "notebook"): String {
        val path = NSTemporaryDirectory() + "$name-" + NSUUID().UUIDString + ".pdf"
        assertTrue(runBlocking { writeNotebookPdf(pages, "dot", path) { id -> if (id == "custom:red") red() else null } })
        return path
    }

    /** A page of the file as pixels, two to a point; asked for in sheet units. */
    private class Seen(document: CGPDFDocumentRef?, number: Int, val sheet: ScrapPage) {
        val page = CGPDFDocumentGetPage(document, number.toULong())
        val points = CGPDFPageGetBoxRect(page, kCGPDFMediaBox).useContents { size.width to size.height }
        private val width = (points.first * 2).toInt()
        private val height = (points.second * 2).toInt()
        private val bytes = UByteArray(width * height * 4) { 255u }

        init {
            bytes.usePinned {
                val space = CGColorSpaceCreateDeviceRGB()
                val context = CGBitmapContextCreate(it.addressOf(0), width.toULong(), height.toULong(), 8u, (width * 4).toULong(), space,
                    CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value)
                CGContextScaleCTM(context, 2.0, 2.0)
                CGContextDrawPDFPage(context, page)
                CGContextRelease(context)
                CGColorSpaceRelease(space)
            }
        }

        fun at(x: Float, y: Float): Color {
            val px = (x / sheet.width * width).toInt().coerceIn(0, width - 1)
            val py = (y / sheet.height * height).toInt().coerceIn(0, height - 1)
            val i = (py * width + px) * 4
            return Color(bytes[i].toInt(), bytes[i + 1].toInt(), bytes[i + 2].toInt())
        }

        fun darkest(left: Float, top: Float, right: Float, bottom: Float): Float {
            var least = 1f
            var y = top
            while (y < bottom) {
                var x = left
                while (x < right) {
                    at(x, y).let { least = minOf(least, it.red, it.green, it.blue) }
                    x += 0.8f
                }
                y += 0.8f
            }
            return least
        }
    }

    private fun open(path: String): CGPDFDocumentRef? {
        @Suppress("UNCHECKED_CAST")
        return CGPDFDocumentCreateWithURL(CFBridgingRetain(NSURL.fileURLWithPath(path)) as CFURLRef?)
    }

    private fun assertNear(expected: Color, seen: Color, what: String) = assertTrue(
        abs(expected.red - seen.red) < .02f && abs(expected.green - seen.green) < .02f && abs(expected.blue - seen.blue) < .02f,
        "$what: $seen instead of $expected",
    )

    @Test
    fun eachPageOfTheNotebookIsOnePageInItsOwnProportions() {
        val file = open(write(pages))
        assertEquals(pages.size.toULong(), CGPDFDocumentGetNumberOfPages(file))
        pages.forEachIndexed { i, page ->
            val (width, height) = Seen(file, i + 1, page).points
            assertTrue(abs(width / height - page.width / page.height) < 0.002, "page ${i + 1} is $width by $height")
        }
    }

    @Test
    fun thePaperIsUnderEveryPage() {
        val file = open(write(pages))
        val lift = io.github.zaryob.fumiha.core.ui.lightLook.lift
        pages.forEachIndexed { i, page ->
            if (i < 4) assertNear(lift, Seen(file, i + 1, page).at(4f, 4f), "the ground of page ${i + 1}")
        }
        // The margin line of ruled paper, a rule of it, the dots of the notebook's own paper on an empty page.
        val ruled = Seen(file, 1, pages[0])
        assertTrue(ruled.at(138f, 1275f).let { it.red - it.blue > .15f }, "no margin line: ${ruled.at(138f, 1275f)}")
        assertTrue(ruled.darkest(300f, 1250f, 304f, 1300f) < .85f, "no rules")
        assertTrue(Seen(file, 3, pages[2]).darkest(100f, 100f, 200f, 200f) < .8f, "no dots on the page on its side")
        assertTrue(Seen(file, 4, pages[3]).darkest(100f, 100f, 200f, 200f) > .94f, "blank paper is not blank")
        assertNear(Color.Red, Seen(file, 5, pages[4]).at(500f, 900f), "the reader's own paper")
    }

    @Test
    fun aCardStandsWhereItWasPlacedAndOverTheInk() {
        val seen = Seen(open(write(pages)), 2, pages[1])
        assertNear(io.github.zaryob.fumiha.core.ui.lightLook.lift, seen.at(740f, 215f), "the card's ground over the paper's margin column")
        assertTrue(seen.darkest(56f, 300f, 66f, 302f) < .85f, "no frame on the card's left")
        assertTrue(seen.darkest(120f, 220f, 740f, 260f) < .3f, "no words on the card")
        assertTrue(seen.darkest(508f, 910f, 700f, 950f) < .3f, "no words in the text box")
    }

    @Test
    fun wordsStayText() {
        val document = PDFDocument(NSURL.fileURLWithPath(write(pages)))
        val card = document.pageAtIndex(1u)?.string.orEmpty()
        listOf("Gerçek olayların", "Dune Mesihi", "24", "bu da notum", "Göçmen Kuşların Yolu", "…").forEach { assertTrue(it in card, "\"$it\" is not in: $card") }
        assertTrue("日本語のメモ" in document.pageAtIndex(4u)?.string.orEmpty())
    }

    @Test
    fun theFileLooksAsTheScreensDrawing() {
        val file = open(write(pages))
        pages.take(3).forEachIndexed { i, page ->
            val size = notebookPrintPixels(page)
            val image = ImageBitmap(size.width.toInt(), size.height.toInt())
            val measurer = TextMeasurer(createFontFamilyResolver(), NotebookPrintDensity, LayoutDirection.Ltr, 0)
            runBlocking {
                val printer = notebookPagePrinter(pages, measurer, paperPrinter(emptySet(), measurer, ScreenText))
                CanvasDrawScope().draw(NotebookPrintDensity, LayoutDirection.Ltr, Canvas(image), size) { drawNotebookPage(page, "dot", null, printer) }
            }
            val screen = image.toPixelMap()
            val seen = Seen(file, i + 1, page)
            // Compared in patches, as edges and grains fall on different pixels.
            var worst = 0f
            for (row in 0 until (page.height / 20).toInt()) for (column in 0 until (page.width / 20).toInt()) {
                var a = 0f
                var b = 0f
                for (dy in 0 until 20) for (dx in 0 until 20) {
                    val x = column * 20f + dx + .5f
                    val y = row * 20f + dy + .5f
                    a += screen[(x * 1.2f).toInt(), (y * 1.2f).toInt()].let { it.red + it.green + it.blue }
                    b += seen.at(x, y).let { it.red + it.green + it.blue }
                }
                worst = maxOf(worst, abs(a - b) / 1200f)
            }
            assertTrue(worst < .16f, "page ${i + 1} differs by $worst")
        }
    }

    @Test
    fun aPageOfWritingIsASmallFile() {
        val writing = ScrapPage(strokes = (0 until 420).map { i ->
            val left = 60f + (i % 21) * 42f
            val top = 90f + (i / 21) * 60f
            ScrapStroke("w$i", 4f, "#1E1D1B",
                (0 until 60).map { left + it * .55f + 6f * sin(it / 4f + i) to top + 16f * sin(it / 5.3f + i) }, if (i % 2 == 0) "pen" else "pencil",
                (0 until 60).map { io.github.zaryob.fumiha.notebook.PenFeel(.5f + .3f * sin(it / 9f)) })
        })
        val bytes = NSFileManager.defaultManager.contentsAtPath(write(listOf(writing), "writing"))!!.length
        assertTrue(bytes < 700_000uL, "$bytes bytes")
    }
}
