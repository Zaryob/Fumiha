package io.github.zaryob.fumiha.pdf

import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument as PdfWriter
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What a phone before Android 15 reads out of a PDF, held against what Android itself reads since. */
class PdfiumTextTest {
    @get:Rule val files = TemporaryFolder()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val paragraphs = listOf(
        "Yaşlı adam, cebinden küçük bir defter çıkardı. Sayfaları sararmış, kenarları kıvrılmıştı. İçinde yıllar boyunca gördüğü rüzgârların adları yazılıydı.",
        "“Her rüzgârın bir huyu vardır,” dedi. “Kimi aceleci, kimi dalgın.” Çocuk başını salladı ama anlamadı.",
        "Ağabeyi ışığı söndürmüş, gölgelerin şekline dalmıştı. İğdelerin kokusu Iğdır'ın dağlarına benzemiyordu; öğle güneşi kızgındı, ılık bir esinti çıktı.",
    )

    @Before fun readWithPdfium() {
        PdfiumText.always = true
    }

    @After fun readAsUsual() {
        PdfiumText.always = false
    }

    private fun book(face: Typeface = Typeface.SERIF, columns: Int = 1): File {
        val file = files.newFile()
        val pdf = PdfWriter()
        val page = pdf.startPage(PdfWriter.PageInfo.Builder(420, 595, 1).create())
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = if (columns > 1) 8f else 11f }
        val width = if (columns > 1) 150 else 340
        repeat(columns) { column ->
            var y = 40f
            for (text in paragraphs) {
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.2f).build()
                page.canvas.save()
                page.canvas.translate(40f + column * 190, y)
                layout.draw(page.canvas)
                page.canvas.restore()
                y += layout.height + 8
            }
        }
        pdf.finishPage(page)
        file.outputStream().use(pdf::writeTo)
        pdf.close()
        return file
    }

    private suspend fun opened(file: File) = PdfDocument.open(
        context,
        Uri.fromFile(file),
        OpenPdf(
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)),
            reopen = { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) },
        ),
    )

    private fun words(text: String) = text.split(Regex("\\s+")).filter(String::isNotEmpty)

    @Test fun everyWordIsReadAsItIsWritten() = runBlocking {
        for (face in listOf(Typeface.SERIF, Typeface.create(Typeface.SERIF, Typeface.ITALIC), Typeface.SANS_SERIF)) {
            opened(book(face)).use { pdf ->
                val layout = checkNotNull(pdf.embeddedLayout(1))
                assertEquals(words(paragraphs.joinToString(" ")), words(layout.lines.joinToString(" ") { it.text }))
            }
        }
    }

    @Test fun wordsStandWhereAndroidFindsThem() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 35)
        val file = book()
        val old = opened(file).use { checkNotNull(it.embeddedLayout(1)) }
        PdfiumText.always = false
        val new = opened(file).use { checkNotNull(it.embeddedLayout(1)) }
        assertEquals(new.width to new.height, old.width to old.height)
        assertEquals(new.lines.map { it.text }, old.lines.map { it.text })
        new.lines.zip(old.lines).forEach { (a, b) ->
            val x = checkNotNull(a.bounds)
            val y = checkNotNull(b.bounds)
            assertTrue("${a.text}: $x and $y", abs(x.left - y.left) < 4 && abs(x.right - y.right) < 4 && abs(x.centerY - y.centerY) < 4)
        }
    }

    @Test fun columnsAreReadOneAfterTheOther() = runBlocking {
        val file = book(columns = 2)
        opened(file).use { pdf ->
            val shelf = io.github.zaryob.fumiha.data.Book("columns", file.name, io.github.zaryob.fumiha.engine.BookFormat.PDF, "Columns", size = file.length())
            val text = PdfPageTextReader(context, files.newFolder()).read(shelf, pdf, 1)
            assertTrue(!text.recognized)
            assertEquals(words(paragraphs.joinToString(" ")).let { it + it }, words(text.text))
        }
    }

    @Test fun wordsAreFoundAndSelected() = runBlocking {
        opened(book()).use { pdf ->
            assertEquals(1, pdf.search("ılık bir").size)
            assertEquals(0, pdf.search("ihk bir").size)
            val word = pdf.search("rüzgârların").single().boxes.single()
            val middle = Point(word.centerX().toInt(), word.centerY().toInt())
            assertEquals("rüzgârların", pdf.wordAt(1, middle)?.text)
            val end = pdf.search("huyu").single().boxes.single()
            val passage = checkNotNull(pdf.select(1, middle, Point(end.centerX().toInt(), end.centerY().toInt())))
            assertEquals("rüzgârların adları yazılıydı. “Her rüzgârın bir huyu", passage.text)
            assertNull(pdf.select(1, Point(200, 580), Point(220, 580)))
        }
    }

    /** A page that is turned and cut keeps its words where they are seen. */
    @Test fun aTurnedAndCutPageKeepsItsWordsInPlace() = runBlocking {
        val file = files.newFile()
        val stream = "BT /F1 20 Tf 120 150 Td (Harbour) Tj ET"
        val parts = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 400 300] /CropBox [100 50 400 300] /Rotate 90 /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
            "<< /Length ${stream.length} >>\nstream\n$stream\nendstream", "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        )
        val pdf = StringBuilder("%PDF-1.4\n")
        val places = parts.mapIndexed { i, part -> pdf.length.also { pdf.append("${i + 1} 0 obj\n$part\nendobj\n") } }
        val table = pdf.length
        pdf.append("xref\n0 6\n0000000000 65535 f \n").append(places.joinToString("") { "%010d 00000 n \n".format(it) })
        pdf.append("trailer << /Size 6 /Root 1 0 R >>\nstartxref\n$table\n%%EOF")
        file.writeText(pdf.toString())
        opened(file).use { turned ->
            val layout = checkNotNull(turned.embeddedLayout(1))
            assertEquals(250 to 300, layout.width to layout.height)
            val box = checkNotNull(layout.lines.single().bounds)
            // The word began 20 in and 100 up from the cut page's corner, and runs downwards once it is turned.
            assertTrue("$box", abs(box.left - 100) < 8 && abs(box.top - 20) < 6 && box.height > box.width)
        }
    }

    @Test fun aFileThatCannotBeOpenedAgainHasNoText() {
        PdfiumText { null }.use { assertNull(it.layout(1)) }
        val junk = files.newFile().apply { writeText("not a pdf") }
        PdfiumText { ParcelFileDescriptor.open(junk, ParcelFileDescriptor.MODE_READ_ONLY) }.use { assertNull(it.layout(1)) }
    }
}
