package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.speechText
import io.github.zaryob.fumiha.pdf.pdfViewport
import io.github.zaryob.fumiha.pdf.selectText
import io.github.zaryob.fumiha.pdf.PdfAppearance
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.PdfOcrOptions
import io.github.zaryob.fumiha.pdf.PdfOcrPage
import io.github.zaryob.fumiha.pdf.PdfPageText
import io.github.zaryob.fumiha.pdf.PdfPageTextReader
import io.github.zaryob.fumiha.pdf.PdfReadingPosition
import io.github.zaryob.fumiha.pdf.PdfViewport
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.pdf.writeReaderNotesPdf
import io.github.zaryob.fumiha.pdf.R as PdfR

import io.github.zaryob.fumiha.reader.PdfOcrMode

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.data.LocalDictionary
import io.github.zaryob.fumiha.data.ReaderNotes
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.LibraryBackup
import io.github.zaryob.fumiha.data.readFrom
import io.github.zaryob.fumiha.data.writeTo
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.Folder
import io.github.zaryob.fumiha.data.FoundBook
import io.github.zaryob.fumiha.data.ScannedSource
import io.github.zaryob.fumiha.data.Source
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.state.initialCatalogState
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.io.StringWriter
import java.util.BitSet
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.publication.services.content.Content

@RunWith(AndroidJUnit4::class)
class ReaderToolsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val files = TemporaryFolder(context.cacheDir)

    @Test fun pdfRasterOmitsViewportMarginsAndKeepsPagePixels() = runBlocking {
        val fixture = files.newFile("render.pdf")
        val output = AndroidPdfDocument()
        try {
            val page = output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
            val paint = Paint().apply { color = Color.BLUE }
            page.canvas.drawRect(5f, 30f, 595f, 800f, paint)
            paint.color = Color.BLACK
            page.canvas.drawCircle(300f, 400f, 100f, paint)
            output.finishPage(page)
            fixture.outputStream().use(output::writeTo)
        } finally {
            output.close()
        }

        openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            val fit = checkNotNull(pdf.render(PdfViewport(1, 1200, 800, "fit", 1f, 0, 0)))
            assertEquals(600, fit.bitmap.width)
            assertEquals(800, fit.bitmap.height)
            assertEquals(0.25f, fit.rasterBounds.left, 0f)
            assertEquals(0.75f, fit.rasterBounds.right, 0f)
            assertEquals(300f, fit.offsetX, 0f)
            assertSame(fit, pdf.render(PdfViewport(1, 1200, 800, "fit", 1f, 0, 0)))

            val reference = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
            val reconstructed = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
            try {
                reference.eraseColor(Color.WHITE)
                reconstructed.eraseColor(Color.WHITE)
                val clip = Rect(300, 0, 900, 800)
                val descriptor = ParcelFileDescriptor.open(fixture, ParcelFileDescriptor.MODE_READ_ONLY)
                PdfRenderer(descriptor).use { renderer ->
                    renderer.openPage(0).use { page ->
                        val transform = Matrix().apply { setTranslate(300f, 0f) }
                        page.render(reference, clip, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
                assertEquals(Bitmap.Config.HARDWARE, fit.bitmap.config)
                val pixels = fit.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                Canvas(reconstructed).drawBitmap(pixels, null, clip, null)
                pixels.recycle()
                assertTrue(reference.sameAs(reconstructed))
                assertTrue(fit.byteCount <= reference.allocationByteCount / 2)
            } finally {
                reference.recycle()
                reconstructed.recycle()
            }

            val panned = checkNotNull(pdf.render(PdfViewport(1, 600, 400, "width", 1f, 0, 220)))
            assertEquals(-220f, panned.offsetY, 0f)
            assertEquals(1f, panned.rasterBounds.bottom, 0f)
            assertEquals(Color.BLACK, panned.bitmap.copy(Bitmap.Config.ARGB_8888, false).getPixel(300, 180))
            val thumbnail = checkNotNull(pdf.thumbnail(1))
            assertEquals(192, thumbnail.width)
            assertEquals(256, thumbnail.height)
        }
    }

    @Test fun pdfAppearanceUsesBookOverridesAndKeepsExistingDefaults() {
        val name = "appearance-test-${java.util.UUID.randomUUID()}"
        val preferences = context.getSharedPreferences(name, android.content.Context.MODE_PRIVATE)
        try {
            preferences.edit().putString("r.pdf.layout", "crop").putInt("r.pdf.contrast", 10).commit()
            val appearance = PdfAppearance(preferences)
            val base = appearance.restore(initialCatalogState(), "first")
            appearance.remember("first", base, base.update("r.pdf.layout" to "columns", "r.pdf.direction" to "landscape",
                "r.pdf.spread" to true, "r.pdf.contrast" to 35.0))
            val first = appearance.restore(initialCatalogState(), "first")
            assertEquals("columns", first.s("r.pdf.layout"))
            assertEquals("landscape", first.s("r.pdf.direction"))
            assertTrue(first.b("r.pdf.spread"))
            assertEquals(35, first.i("r.pdf.contrast"))
            val second = appearance.restore(first, "second")
            assertEquals("crop", second.s("r.pdf.layout"))
            assertEquals("system", second.s("r.pdf.direction"))
            assertFalse(second.b("r.pdf.spread"))
            assertEquals(10, second.i("r.pdf.contrast"))
            appearance.saveFolder("papers", first.update("r.pdf.layout" to "page", "r.pdf.contrast" to 70))
            assertEquals("page", appearance.restore(first, "second", "papers").s("r.pdf.layout"))
            assertEquals(70, appearance.restore(first, "second", "papers").i("r.pdf.contrast"))
            assertEquals("columns", appearance.restore(first, "first", "papers").s("r.pdf.layout"))
            assertEquals(35, appearance.restore(first, "first", "papers").i("r.pdf.contrast"))
            appearance.reset("first")
            assertEquals("page", appearance.restore(first, "first", "papers").s("r.pdf.layout"))
            appearance.resetFolder("papers")
            assertFalse(appearance.hasLayout("first", "papers"))
            assertEquals("crop", appearance.restore(first, "first").s("r.pdf.layout"))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test fun pdfPositionRestoresPanOnlyWhenItsLayoutStillApplies() {
        val baseline = initialCatalogState().update("r.pdf.layout" to "crop")
        val previous = checkNotNull(PdfReadingPosition.decode("pdf1:5:columns:width:120:1:0:420"))
        val modern = checkNotNull(PdfReadingPosition.decode("pdf2:5:columns:width:120:1:0:420"))
        assertFalse(previous.usesAppearance)
        assertTrue(modern.usesAppearance)
        assertEquals(modern, PdfReadingPosition.decode(modern.encode()))
        assertEquals(420, previous.restore(baseline).i("r.pdf.panY"))
        val restored = modern.restore(baseline, preferAppearance = modern.usesAppearance)
        assertEquals("crop", restored.s("r.pdf.layout"))
        assertEquals(0, restored.i("r.pdf.column"))
        assertEquals(0, restored.i("r.pdf.panY"))
        assertEquals(120, restored.i("r.pdf.manual"))
    }

    @SdkSuppress(minSdkVersion = 35)
    @Test fun pdfLayoutSearchAndTextAnchorsUseTheSamePageCoordinates() = runBlocking {
        val fixture = files.newFile("columns.pdf")
        val output = AndroidPdfDocument()
        try {
            val page = output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 32f
            }
            page.canvas.drawText("Rain in the west", 90f, 250f, paint)
            page.canvas.drawText("Wind in the east", 340f, 380f, paint)
            output.finishPage(page)
            fixture.outputStream().use(output::writeTo)
        } finally {
            output.close()
        }

        openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            val viewport = PdfViewport(1, 480, 640, "fit", 1f, 0, 0)
            val whole = checkNotNull(pdf.render(viewport))
            val thumbnail = checkNotNull(pdf.thumbnail(1))
            assertEquals(192, thumbnail.width)
            assertEquals(256, thumbnail.height)
            assertSame(thumbnail, pdf.thumbnail(1))
            assertNotSame(whole.bitmap, thumbnail)
            val cropped = checkNotNull(pdf.render(viewport.copy(layout = "crop")))
            val left = checkNotNull(pdf.render(viewport.copy(layout = "columns", column = 0)))
            val right = checkNotNull(pdf.render(viewport.copy(layout = "columns", column = 1)))
            assertTrue(cropped.region.width() < whole.region.width())
            assertEquals(cropped.region.centerX(), left.region.right, .01f)
            assertEquals(left.region.right, right.region.left, .01f)
            val panned = viewport.copy(layout = "columns", column = 1, height = 100, panY = Int.MAX_VALUE)
            val pannedFrame = checkNotNull(pdf.render(panned))
            val anchor = PdfReadingPosition.from(panned, pannedFrame)
            assertTrue(anchor.panY > 0)
            val restored = checkNotNull(PdfReadingPosition.decode(anchor.encode())).restore(initialCatalogState())
            assertEquals(panned.copy(panY = pannedFrame.maxPanY), restored.pdfViewport(panned.width, panned.height))

            val manualCrop = checkNotNull(pdf.render(viewport.copy(layout = "crop", cropRect = "0.1,0.1,0.6,0.6")))
            assertTrue(manualCrop.region.width() < whole.region.width() * 0.6f)
            assertTrue(manualCrop.region.height() < whole.region.height() * 0.6f)
            val customRegions = listOf("0.0,0.0,0.5,1.0", "0.5,0.0,1.0,1.0")
            val reg0 = checkNotNull(pdf.render(viewport.copy(layout = "custom", column = 0, customRegions = customRegions)))
            val reg1 = checkNotNull(pdf.render(viewport.copy(layout = "custom", column = 1, customRegions = customRegions)))
            assertEquals(0f, reg0.region.left, 1f)
            assertEquals(whole.region.width() / 2f, reg1.region.left, 2f)

            val landscapeSpread = files.newFile("comic-spread.pdf")
            val comicOut = AndroidPdfDocument()
            val comicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 32f
            }
            try {
                comicOut.startPage(AndroidPdfDocument.PageInfo.Builder(800, 400, 1).create()).apply {
                    canvas.drawText("LEFT", 80f, 200f, comicPaint)
                    canvas.drawText("RIGHT", 620f, 200f, comicPaint)
                    comicOut.finishPage(this)
                }
                landscapeSpread.outputStream().use(comicOut::writeTo)
            } finally {
                comicOut.close()
            }
            openPdfDocument(context, Uri.fromFile(landscapeSpread)).use { comicPdf ->
                val rtlRightFirst = checkNotNull(comicPdf.render(viewport.copy(layout = "comic", column = 0)))
                val rtlLeftSecond = checkNotNull(comicPdf.render(viewport.copy(layout = "comic", column = 1)))
                assertTrue(rtlRightFirst.region.left >= rtlLeftSecond.region.right - 2f)
            }
            val hit = pdf.search("Rain").single()
            assertEquals(1, hit.page)
            assertTrue(hit.text.contains("Rain"))
            val location = hit.boxes.first()
            val selected = pdf.select(1, Point(location.left.toInt(), location.centerY().toInt()),
                Point(location.right.toInt(), location.centerY().toInt()))
            assertNotNull(selected)
            val mark = ReaderAnnotation("example", checkNotNull(selected), "Weather note", false)
            assertEquals(mark, ReaderAnnotation.decode(mark.id, mark.encode()))

            val book = Book("columns", fixture.name, BookFormat.PDF, "Columns")
            val text = PdfPageTextReader(context, files.newFolder()).read(book, pdf, 1)
            assertFalse(text.recognized)
            assertTrue(text.text.contains("Wind in the east"))

            val cancelledRender = CompletableDeferred<Throwable?>()
            launch {
                cancel()
                cancelledRender.complete(runCatching { pdf.render(viewport.copy(width = 320)) }.exceptionOrNull())
            }
            assertTrue(cancelledRender.await() is CancellationException)
        }
    }

    @Test fun spreadOcrReadsLeftThenRightWithPageRelativeBounds() = runBlocking {
        val fixture = files.newFile("spread.pdf")
        val scan = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        scan.eraseColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 48f }
        Canvas(scan).apply {
            drawText("LEFT SECTION", 55f, 390f, paint)
            drawText("RIGHT SECTION", 720f, 190f, paint)
        }
        val output = AndroidPdfDocument()
        try {
            val page = output.startPage(AndroidPdfDocument.PageInfo.Builder(1200, 800, 1).create())
            page.canvas.drawBitmap(scan, 0f, 0f, null)
            output.finishPage(page)
            fixture.outputStream().use(output::writeTo)
        } finally {
            output.close()
            scan.recycle()
        }
        val book = Book("spread", fixture.name, BookFormat.PDF, "Spread", size = fixture.length())
        openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            val reader = PdfPageTextReader(context, files.newFolder())
            reader.ocrBatch().use { batch ->
                val options = PdfOcrOptions(PdfOcrMode.SPREAD, divisionPercent = 49, force = true)
                assertEquals(PdfOcrPage.Recognized, reader.prepareOcrPage(book, pdf, 1, batch, options))
            }
            val result = reader.read(book, pdf, 1)
            assertTrue(result.text, result.text.indexOf("LEFT SECTION") in 0 until result.text.indexOf("RIGHT SECTION"))
            val hits = reader.searchCached(book, pdf, "SECTION", emptyList(), 5)
            assertEquals(2, hits.size)
            assertTrue(hits[0].boxes.single().right < 600)
            assertTrue(hits[1].boxes.single().left > 600)
        }
    }

    @Test fun imageOnlyPdfUsesOnDeviceRecognitionAndReusesItsCache() = runBlocking {
        val (fixture, book) = scannedPdf()
        val cache = files.newFolder()
        val result = openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            PdfPageTextReader(context, cache).read(book, pdf, 1)
        }
        assertTrue(result.recognized)
        assertTrue(result.text, result.text.contains("Weather report from the coast", ignoreCase = true))
        val cached = cache.walkTopDown().single { it.extension == "json" }
        assertEquals(result, PdfPageText.decode(cached.readText()))
        assertTrue(result.blocks.first().lines.first().bounds != null)
        openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            val reader = PdfPageTextReader(context, cache)
            assertEquals(result, reader.read(book, pdf, 1))
            assertEquals(listOf(1..1), reader.ocrCoverage(book, pdf))
            reader.ocrBatch().use { assertEquals(PdfOcrPage.Cached, reader.prepareOcrPage(book, pdf, 1, it)) }
            val hit = reader.searchCached(book, pdf, "COAST", emptyList(), 5).single()
            val bounds = hit.boxes.single()
            val point = Point(bounds.centerX().toInt(), bounds.centerY().toInt())
            val selection = checkNotNull(reader.cachedPage(book, pdf, 1)?.selectText(1, point, point))
            val mark = ReaderAnnotation("scan-mark", selection, "", false)
            assertEquals(mark, ReaderAnnotation.decode(mark.id, mark.encode()))

            // Pages an earlier version recognised are recognised again.
            val earlierCache = files.newFolder()
            val earlier = earlierCache.resolve("ocr4:" + "earlier".digest()).apply { mkdirs() }
            cached.copyTo(earlier.resolve("1.json"))
            val legacy = earlierCache.resolve("earlier".digest() + ".txt").apply { writeText(result.text) }
            val earlierReader = PdfPageTextReader(context, earlierCache)
            assertNull(earlierReader.readEmbeddedOrCached(book, pdf, 1))
            assertTrue(earlierReader.searchCached(book, pdf, "coast", emptyList(), 5).isEmpty())
            assertFalse(earlier.exists() || legacy.exists())
            assertEquals(emptyList<IntRange>(), earlierReader.ocrCoverage(book, pdf))
            assertEquals(result, reader.readEmbeddedOrCached(book, pdf, 1))

            reader.ocrBatch().use { batch ->
                assertEquals(PdfOcrPage.Recognized, reader.prepareOcrPage(book, pdf, 2, batch))
                assertEquals(PdfOcrPage.Empty, reader.prepareOcrPage(book, pdf, 3, batch))
                assertEquals(PdfOcrPage.Cached, reader.prepareOcrPage(book, pdf, 3, batch))
            }
            assertEquals(listOf(1..2), reader.ocrCoverage(book, pdf))
            val native = pdf.search("coast")
            val ocr = reader.searchCached(book, pdf, "coast", native, 5)
            assertEquals(listOf(1, 2), ocr.filter { it.text.contains("report", ignoreCase = true) }.map { it.page })
            if (android.os.Build.VERSION.SDK_INT >= 35) {
                assertEquals(2, native.single().page)
                assertEquals(1, ocr.count { it.page == 2 })
            }
        }
    }

    @Test fun scannedPdfSpeechUsesRecognizedTextAndSkipsFailures() = runBlocking {
        val (fixture, book) = scannedPdf()
        val pdf = openPdfDocument(context, Uri.fromFile(fixture))
        try {
            val cache = files.newFolder()
            val reader = PdfPageTextReader(context, cache)
            val first = reader.speechText(book, pdf, 1)
            assertTrue(first, first.contains("report", ignoreCase = true))
            assertEquals(listOf(1..1), reader.ocrCoverage(book, pdf))
            val spoken = PdfPageTextReader(context, files.newFolder())
                .speechPages(book, pdf, 1, java.util.Locale.ENGLISH, null).toList().flatten()
            assertTrue(spoken.first().recognized)
            assertEquals(spoken.toString(), listOf(1, 2), spoken.filter { it.text.contains("report", ignoreCase = true) }.map { it.page })
            assertEquals(1, spoken.count { it.page == 2 && it.text.contains("schedule", ignoreCase = true) })
            assertTrue(spoken.first().boxes.isNotEmpty())
            pdf.close()
            // A closed document cannot be rendered or recognized, so a fresh reader can only answer from disk.
            assertEquals(first, PdfPageTextReader(context, cache).speechText(book, pdf, 1))
            assertEquals("", reader.speechText(book, pdf, 2))
        } finally {
            pdf.close()
        }
    }

    @Test fun narrationSkipsPdfMarginsAndFootnotesAcrossPages() = runBlocking {
        val fixture = files.newFile("margins.pdf")
        val output = AndroidPdfDocument()
        try {
            for ((index, body) in listOf("In 1984 the young reader", "opened the book.").withIndex()) {
                val page = output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, index + 1).create())
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 26f }
                page.canvas.drawText("Seaside stories", 60f, 65f, paint)
                page.canvas.drawText(body, 60f, 215f, paint)
                paint.textSize = 18f
                page.canvas.drawText("1 A reference at the bottom.", 60f, 595f, paint)
                page.canvas.drawText("Another line of the note.", 60f, 621f, paint)
                page.canvas.drawText("Page " + (index + 8), 280f, 735f, paint)
                output.finishPage(page)
            }
            fixture.outputStream().use(output::writeTo)
        } finally {
            output.close()
        }
        val book = Book("margins", fixture.name, BookFormat.PDF, "Example", size = fixture.length())
        openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            val reader = PdfPageTextReader(context, files.newFolder())
            val spoken = reader.speechPages(book, pdf, 1, java.util.Locale.ENGLISH, null).toList().flatten()
            assertEquals(listOf("In 1984 the young reader opened the book."), spoken.map { it.text })
            assertEquals(2, spoken.single().continuations.single().second.page)
            val raw = reader.read(book, pdf, 1)
            assertTrue(raw.text, raw.text.contains("reference"))
            assertTrue(raw.text, raw.text.contains("Seaside"))
        }
    }

    private fun scannedPdf(): Pair<File, Book> {
        val fixture = files.newFile("scanned.pdf")
        val scan = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        scan.eraseColor(Color.WHITE)
        Canvas(scan).drawText("Weather report from the coast", 42f, 145f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 32f
        })
        val output = AndroidPdfDocument()
        try {
            val page = output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
            page.canvas.drawBitmap(scan, 0f, 0f, null)
            output.finishPage(page)
            val mixed = output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 2).create())
            mixed.canvas.save()
            mixed.canvas.rotate(3f, 300f, 400f)
            mixed.canvas.drawBitmap(scan, 0f, 0f, null)
            mixed.canvas.restore()
            mixed.canvas.drawText("Coast schedule", 42f, 580f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 32f
            })
            output.finishPage(mixed)
            output.finishPage(output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 3).create()))
            fixture.outputStream().use(output::writeTo)
        } finally {
            output.close()
            scan.recycle()
        }
        return fixture to Book("scan", fixture.name, BookFormat.PDF, "Scan", size = fixture.length())
    }

    @SdkSuppress(minSdkVersion = 35)
    @Test fun articleReflowKeepsColumnsFigureAndCaption() = runBlocking {
        val fixture = files.newFile("article.pdf")
        val output = AndroidPdfDocument()
        try {
            val page = output.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 18f }
            page.canvas.drawText("Weather records from both sides of the valley", 95f, 80f, paint)
            page.canvas.drawText("Left column starts here.", 35f, 140f, paint)
            page.canvas.drawText("Right column starts here.", 320f, 140f, paint)
            page.canvas.drawText("Left column continues here.", 35f, 163f, paint)
            page.canvas.drawText("Right column continues here.", 320f, 163f, paint)
            page.canvas.drawRect(45f, 195f, 235f, 265f, paint)
            page.canvas.drawText("Figure 1. Rainfall in the valley.", 35f, 291f, paint)
            page.canvas.drawText("Footnote covers the provenance of the rainfall data.", 40f, 725f, paint)
            output.finishPage(page)
            fixture.outputStream().use(output::writeTo)
        } finally {
            output.close()
        }
        openPdfDocument(context, Uri.fromFile(fixture)).use { pdf ->
            val result = PdfPageTextReader(context, files.newFolder()).read(
                Book("article", fixture.name, BookFormat.PDF, "Article"), pdf, 1,
            )
            val figure = result.blocks.indexOfFirst { it.figure != null }
            val caption = result.blocks.indexOfFirst { it.text.contains("Figure 1.") }
            val right = result.blocks.indexOfFirst { it.text.contains("Right column starts") }
            val footnote = result.blocks.indexOfFirst { it.text.contains("Footnote") }
            assertTrue("${result.text}\n${result.blocks}", figure >= 0 && figure < caption && caption < right && right < footnote)
            assertFalse(result.speechText().contains("Footnote"))
            val image = checkNotNull(pdf.renderFigure(1, checkNotNull(result.blocks[figure].figure)))
            assertTrue(image.width > image.height)
        }
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test fun turkishEpubTypographyPreservesLocaleHyphensWeightItalicsAndKerning() = runBlocking {
        val file = files.newFile("turkish-typography.epub")
        ZipOutputStream(file.outputStream()).use { output ->
            fun add(path: String, text: String) {
                output.putNextEntry(ZipEntry(path))
                output.write(text.toByteArray(Charsets.UTF_8))
                output.closeEntry()
            }
            add("mimetype", "application/epub+zip")
            add("META-INF/container.xml", """
                <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
                    <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                </container>
            """.trimIndent())
            add("content.opf", """
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                    <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:identifier id="id">urn:fumiha:tr-typo</dc:identifier>
                        <dc:title>İstanbul Tipografisi</dc:title><dc:language>tr</dc:language>
                    </metadata>
                    <manifest><item id="chapter" href="chapter.xhtml" media-type="application/xhtml+xml"/></manifest>
                    <spine><itemref idref="chapter"/></spine>
                </package>
            """.trimIndent())
            add("chapter.xhtml", """
                <html xmlns="http://www.w3.org/1999/xhtml" xml:lang="tr" lang="tr"><body>
                <h1>Bölüm Bir</h1>
                <p>Türkçe <i>italik</i> ve <b>kalın</b> sözcükler: çağdaş, güçlendirme, İstanbul, öğretmen.</p>
                </body></html>
            """.trimIndent())
        }
        EpubDocument.open(context, Uri.fromFile(file)).use { epub ->
            assertEquals("tr", epub.publication.metadata.languages.firstOrNull())
            assertTrue(epub.search("İstanbul").isNotEmpty())
            assertTrue(epub.search("güçlendirme").isNotEmpty())
            assertTrue(epub.search("italik").isNotEmpty())
            val prefs = epubPreferences(
                initialCatalogState().update(
                    "r.f.family" to "ia_duospace",
                    "r.f.weight" to 700.0,
                    "r.a.hyph" to true,
                    "r.a.letter" to 0.08,
                ),
            )
            assertEquals(FontFamily.IA_WRITER_DUOSPACE, prefs.fontFamily)
            assertEquals(1.75, checkNotNull(prefs.fontWeight), 0.001)
            assertEquals(true, prefs.hyphens)
            assertEquals(0.16, checkNotNull(prefs.letterSpacing), 0.001)

            val colored = ReaderAnnotation("color-mark", TextTarget(1, "İstanbul"), "", underline = false, colorIndex = 2)
            assertEquals(colored, ReaderAnnotation.decode(colored.id, colored.encode()))
            // A note written by hand keeps its strokes; a mark saved before handwriting reads with none.
            val written = colored.copy(id = "ink-note", ink = listOf(
                mapOf("w" to 3.0, "c" to "#1E1D1B", "pts" to "10,20 30,40", "paperAspect" to 4.0),
            ))
            assertEquals(written, ReaderAnnotation.decode(written.id, written.encode()))
            assertEquals(emptyList<Map<String, Any?>>(), ReaderAnnotation.decode("old", colored.encode())?.ink)
        }
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test fun epubSearchAndSpeechReadLocalText() = runBlocking {
        val file = files.newFile("tools.epub")
        ZipOutputStream(file.outputStream()).use { output ->
            fun add(path: String, text: String) {
                output.putNextEntry(ZipEntry(path))
                output.write(text.toByteArray())
                output.closeEntry()
            }
            add("mimetype", "application/epub+zip")
            add("META-INF/container.xml", """
                <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
                    <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                </container>
            """.trimIndent())
            add("content.opf", """
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
                    <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:identifier id="id">urn:fumiha:tools</dc:identifier>
                        <dc:title>Reader tool test</dc:title><dc:language>en</dc:language>
                    </metadata>
                    <manifest><item id="chapter" href="chapter.xhtml" media-type="application/xhtml+xml"/></manifest>
                    <spine><itemref idref="chapter"/></spine>
                </package>
            """.trimIndent())
            add("chapter.xhtml", """
                <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Book</title></head>
                    <body xmlns:epub="http://www.idpf.org/2007/ops">
                      <p role="doc-pageheader">Running title</p>
                      <p>A lantern<span epub:type="pagebreak">12</span> stood on the quiet shore<a role="doc-noteref" href="#n">1</a>.</p>
                      <aside id="n" epub:type="footnote"><p>Unspoken detail.</p><p>Another note line.</p></aside>
                      <p role="doc-pagefooter">12</p>
                      <p>In 1984 the story continued.</p>
                    </body>
                </html>
            """.trimIndent())
        }
        EpubDocument.open(context, Uri.fromFile(file)).use { book ->
            val start = checkNotNull(book.locator(1))
            assertEquals(0, book.progress(start))
            assertEquals(30, book.progress(start.copyWithLocations(progression = .30)))
            assertEquals(100, book.progress(start.copyWithLocations(progression = 1.0)))
            assertEquals(start.href, book.locatorForProgress(70).href)
            assertEquals(.70, checkNotNull(book.locatorForProgress(70).locations.progression), .0001)
            assertEquals(70, book.progress(book.locatorForProgress(70)))
            val hit = book.search("lantern").single()
            assertTrue(hit.text.contains("lantern"))
            assertEquals("chapter.xhtml", book.restore(hit.locator)?.href?.toString())
            val speech = checkNotNull(book.speechIterator())
            val heard = buildList {
                while (true) {
                    val element = speech.nextOrNull() ?: break
                    (element as? Content.TextualElement)?.text?.let { add(it.trim()) }
                }
            }
            assertEquals(listOf("A lantern stood on the quiet shore.", "In 1984 the story continued."), heard)
            assertTrue(book.search("Unspoken").isNotEmpty())
        }
    }

    @Test fun invalidDictionaryImportKeepsIndexedDefinitions() = runBlocking {
        LocalDictionary(context, files.root.resolve("dictionary.db").absolutePath).use { dictionary ->
            val valid = files.newFile("valid.tsv").apply { writeText("INDEX\tAn ordered list of entries.\n") }
            val first = dictionary.importFrom(listOf(Uri.fromFile(valid)))
            val other = files.newFile("other.tsv.gz").apply {
                java.util.zip.GZIPOutputStream(outputStream()).use { it.write("\uFEFFindex\tA reference table.\n".toByteArray()) }
            }
            val second = dictionary.importFrom(listOf(Uri.fromFile(other)))
            assertEquals(listOf(first, second), dictionary.sources().map { it.id })
            assertEquals("An ordered list of entries.", dictionary.definition("Index?", first))
            valid.writeText("invalid dictionary")
            assertTrue(runCatching { dictionary.importFrom(listOf(Uri.fromFile(valid))) }.exceptionOrNull() is IOException)
            assertEquals("An ordered list of entries.", dictionary.definition("index", first))
            assertEquals("A reference table.", dictionary.definition("index", second))
        }
    }

    @Test fun readingBackupRestoresMovedBooksAndKeepsLocalEdits() {
        val original = Book("original", "Rain.pdf", BookFormat.PDF, "Rain", "Iris Calder", size = 1234L)
        val missing = original.copy(id = "missing", filename = "Snow.pdf", title = "Snow")
        val duplicate = original.copy(id = "duplicate", filename = "Fog.pdf", title = "Fog")
        val moved = original.copy(id = "moved")
        fun seed(database: LibraryDatabase, vararg books: Book) {
            val source = Source("test", "Books")
            val folder = Folder(source.uri, "folder", null, "Books")
            database.replaceSource(source, ScannedSource(listOf(folder), books.map {
                FoundBook(it, BookLocation(source.uri, folder.id, "content://test/${it.id}"))
            }), 20L)
        }
        val file = StringWriter()
        LibraryDatabase(context, files.root.resolve("original.db").path).use { database ->
            seed(database, original, missing, duplicate)
            database.saveShelf(null, "School")
            database.saveShelf(null, "Empty shelf")
            val shelf = database.snapshot().shelves.first { it.name == "School" }
            database.updateBook(original.id, android.content.ContentValues().apply { put("shelf_id", shelf.id) })
            database.saveReadingPosition(original.id, "8", 35)
            database.markOpened(original.id, 42L)
            database.saveReaderAttachment(original.id, "annotation", "mark", "highlight")
            database.saveReaderAttachment(original.id, "notebook", "text", "old notes")
            database.saveReaderAttachment(original.id, "ink", "8", "strokes")
            database.saveReadingPosition(missing.id, "1", 10)
            database.saveReadingPosition(duplicate.id, "2", 20)
            val legacy = mapOf("bookmarks:${original.id.digest()}" to """{"8":"8"}""")
            database.migrateBookmarks(legacy)
            database.backup().writeTo(file)
        }
        val backup = LibraryBackup.readFrom(StringReader(file.toString()))
        LibraryDatabase(context, files.root.resolve("moved.db").path).use { database ->
            seed(database, moved, duplicate.copy(id = "fog-one"), duplicate.copy(id = "fog-two"))
            database.saveReaderAttachment(moved.id, "notebook", "text", "local notes")
            val result = database.restoreBackup(backup)
            assertEquals(1, result.matched)
            assertEquals(2, result.unmatched)
            assertEquals("8", database.readingPosition(moved.id))
            val restored = database.snapshot()
            val book = restored.books.first { it.id == moved.id }
            assertEquals(35, book.progress)
            assertEquals(42L, book.opened)
            assertEquals("School", restored.shelves.first { it.id == book.shelfId }.name)
            assertTrue(restored.shelves.any { it.name == "Empty shelf" })
            assertEquals("highlight", database.readerAttachments(moved.id, "annotation")["mark"])
            assertEquals("local notes", database.readerAttachments(moved.id, "notebook")["text"])
            assertEquals("strokes", database.readerAttachments(moved.id, "ink")["8"])
            assertEquals("8", database.readerAttachments(moved.id, "bookmark")["8"])
            database.saveReadingPosition(moved.id, "9", 40)
            database.restoreBackup(backup)
            assertEquals("9", database.readingPosition(moved.id))
            assertEquals(40, database.snapshot().books.first { it.id == moved.id }.progress)
            assertTrue(runCatching { LibraryBackup.readFrom(StringReader(file.toString().dropLast(1))) }.isFailure)
        }
    }

    @Test fun exportedNotesRetainPageLabelsAndRenderInkWithoutExternalAssets() {
        val book = Book("id", "notes.pdf", BookFormat.PDF, "Wind & Rain", "<author>")
        val mark = ReaderAnnotation("mark", TextTarget(2, "<script>test</script>"), "Write again\nTomorrow", true)
        val ink = """[{"w":3,"c":"#777","pts":"6,10 13,45"}]"""
        val written = ReaderAnnotation("written", TextTarget(3, "by hand"), "", false,
            ink = listOf(mapOf("w" to 3.0, "c" to "#1E1D1B", "pts" to "40,50 60,70", "paperAspect" to 4.0)))
        val notes = ReaderNotes(mapOf(mark.id to mark.encode(), written.id to written.encode()),
            mapOf("5" to ink, "notebook" to ink), "Book <note>")
        val html = buildString { writeReaderNotes(context, book, notes) }
        // A highlight's note written by hand is exported with its handwriting, in the HTML and the PDF.
        assertTrue(html.contains("<polyline points=\"40,50 60,70\""))
        val options = NotesExportOptions()
        val pdf = java.io.ByteArrayOutputStream().also {
            writeReaderNotesPdf(
                context,
                book,
                context.getString(io.github.zaryob.fumiha.reader.R.string.tools_annotations),
                pdfNoteEntries(context, book, notes, options, emptyList()),
                notes.text,
                pdfInkSheets(context, notes, options),
                it,
            )
        }.toByteArray()
        assertTrue(pdf.size > 100)

        assertTrue(html.contains("Wind &amp; Rain"))
        assertTrue(html.contains("&lt;author&gt;"))
        assertTrue(html.contains("&lt;script&gt;test&lt;/script&gt;"))
        assertTrue(html.contains("Write again\nTomorrow"))
        assertTrue(html.contains("Book &lt;note&gt;"))
        assertTrue(html.contains(context.getString(PdfR.string.tools_notes_export_page, 2)))
        assertTrue(html.contains(context.getString(PdfR.string.tools_notes_export_page, 5)))
        assertEquals(2, Regex("<polyline points=\"6,10 13,45\"").findAll(html).count())
        assertFalse(html.contains("<script>"))
        assertFalse(html.contains("src="))
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test fun exportsPressureInkWithDifferentStrokeWidths() {
        val raw = """[{"w":6,"c":"#1E1D1B","pts":"25,25,100 75,25,100 125,25,950","kind":"brush"}]"""
        val book = Book(id = "pressure", filename = "Pressure.pdf", format = BookFormat.PDF, title = "Pressure")
        val notes = ReaderNotes(emptyMap(), mapOf("1" to raw), "")
        val html = buildString { writeReaderNotes(context, book, notes) }
        val widths = Regex("stroke-width=\"([0-9.]+)\"").findAll(html).map { it.groupValues[1].toFloat() }.toList()
        assertEquals(2, widths.size)
        assertTrue(widths[1] > widths[0])
        assertEquals("25,25,100 75,25,100 125,25,950", decodeInk(raw).single().pts)
    }

    @Test fun advancedEpubAppearanceMapsToNavigatorUnits() {
        val defaults = initialCatalogState()
        val original = epubPreferences(defaults)
        assertEquals(false, original.publisherStyles)
        // "Automatic" columns follow the book view: one upright, two lying wide.
        assertEquals(ColumnCount.ONE, original.columnCount)
        assertEquals(ColumnCount.TWO, epubPreferences(defaults, landscape = true).columnCount)
        val customized = epubPreferences(defaults.update(
            "r.f.family" to "dyslexic", "r.f.weight" to 600.0, "r.a.cols" to 2,
            "r.a.hyph" to true, "r.a.indent" to true, "r.a.para" to .4,
            "r.a.letter" to .05, "r.a.nopub" to false,
        ))
        assertEquals(FontFamily.OPEN_DYSLEXIC, customized.fontFamily)
        assertEquals(ColumnCount.TWO, customized.columnCount)
        assertEquals(1.5, customized.fontWeight)
        assertEquals(1.0, customized.paragraphIndent)
        assertEquals(.4, customized.paragraphSpacing)
        assertEquals(.1, customized.letterSpacing)
        assertEquals(true, customized.hyphens)
        assertEquals(true, customized.publisherStyles)
    }

    @Test fun readingSessionMigrationKeepsNotesAndSplitsTimeAtDayBoundaries() {
        val databasePath = files.root.resolve("reading-sessions.db").absolutePath
        LibraryDatabase(context, databasePath).use { library ->
            val db = library.writableDatabase
            db.execSQL("INSERT INTO books (id, filename, format, title, author, size, modified, added) VALUES ('id', 'A.pdf', 'PDF', 'A', '', 1, 0, 0)")
            library.saveReaderAttachment("id", "notebook", "text", "Kept note")
            db.execSQL("DROP TABLE reading_sessions")
            db.execSQL("DROP TABLE reading_coverage")
            db.version = 3
        }
        LibraryDatabase(context, databasePath).use { library ->
            assertEquals("Kept note", library.readerAttachments("id", "notebook")["text"])
            library.recordReadingSession("id", 5, 15)
            library.recordReadingSession("id", 25, 10)
            val stats = library.readingSessions(listOf(10, 15, 30))
            assertEquals(listOf(5L, 10L), stats.daysMillis)
            assertEquals(mapOf("id" to 25L), stats.booksMillis)
            // What runs over the edges of the week is cut there, as the days are.
            assertEquals(mapOf("id" to 15L), stats.weekBooksMillis)
            val book = Book("id", "A.pdf", BookFormat.PDF, "A", size = 1)
            library.addReadingCoverage(book, BitSet().apply { set(0) })
            library.addReadingCoverage(book, BitSet().apply { set(8) })
            assertEquals(BitSet().apply { set(0); set(8) }, library.readingCoverage(book))
            assertTrue(library.readingCoverage(book.copy(modified = 1)).isEmpty)
        }
    }

    @Test fun studyNotebookMigrationV5ToV6PreservesExistingDataAndStoresCitations() {
        val databasePath = files.root.resolve("study-notebooks.db").absolutePath
        LibraryDatabase(context, databasePath).use { library ->
            val db = library.writableDatabase
            db.execSQL("INSERT INTO books (id, filename, format, title, author, size, modified, added) VALUES ('book-1', 'Tipografi.pdf', 'PDF', 'Tipografi İlkeleri', 'S. Yazar', 1, 0, 0)")
            library.saveReaderAttachment("book-1", "notebook", "text", "Kept attachment note")
            db.execSQL("DROP TABLE study_entries")
            db.execSQL("DROP TABLE study_notebooks")
            db.version = 5
        }
        LibraryDatabase(context, databasePath).use { library ->
            assertEquals("Kept attachment note", library.readerAttachments("book-1", "notebook")["text"])
            val created = library.createStudyNotebook("nb-typo", "Tipografi Notları", io.github.zaryob.fumiha.data.NotePaperTemplate.GRID, "book-1", 100L)
            library.addStudyEntry(
                io.github.zaryob.fumiha.data.StudyNoteEntry(
                    id = "entry-1",
                    notebookId = created.id,
                    kind = "quote",
                    body = "Altın oran kenar boşluğu notu",
                    quote = "Kenar oranları sayfa dengesini kurar.",
                    bookId = "book-1",
                    bookTitle = "Tipografi İlkeleri",
                    page = 42,
                    inkPayload = null,
                    createdAt = 120L,
                ),
            )
            val notebooks = library.studyNotebooks()
            assertEquals(1, notebooks.size)
            assertEquals(1, notebooks.single().entryCount)
            assertEquals(io.github.zaryob.fumiha.data.NotePaperTemplate.GRID, notebooks.single().template)
            val entries = library.studyEntries("nb-typo")
            assertEquals(42, entries.single().page)
            assertEquals("book-1", entries.single().bookId)

            library.addStudyEntry(
                io.github.zaryob.fumiha.data.StudyNoteEntry(
                    id = "entry-2",
                    notebookId = created.id,
                    kind = "text",
                    body = "İkinci not",
                    bookId = "book-1",
                    bookTitle = "Tipografi İlkeleri",
                    page = 45,
                    createdAt = 130L,
                ),
            )
            assertEquals(listOf("entry-2", "entry-1"), library.studyEntries(created.id).map { it.id })
            library.reorderStudyEntry(created.id, "entry-1", -1)
            assertEquals(listOf("entry-1", "entry-2"), library.studyEntries(created.id).map { it.id })
            library.updateStudyEntry("entry-1", "Güncellenmiş kenar notu", 140L)
            assertEquals("Güncellenmiş kenar notu", library.studyEntries(created.id).first().body)
            library.renameStudyNotebook(created.id, "Güncel Tipografi", 150L)
            assertEquals("Güncel Tipografi", library.studyNotebooks().first().title)

            val backupWriter = StringWriter()
            library.backup().writeTo(backupWriter)
            val parsedBackup = LibraryBackup.readFrom(StringReader(backupWriter.toString()))
            LibraryDatabase(context, files.root.resolve("study-restored.db").absolutePath).use { restored ->
                val movedSource = Source("test", "Books")
                val movedFolder = Folder(movedSource.uri, "folder", null, "Books")
                restored.replaceSource(
                    movedSource,
                    ScannedSource(
                        listOf(movedFolder),
                        listOf(
                            FoundBook(
                                Book("book-moved", "Tipografi.pdf", BookFormat.PDF, "Tipografi İlkeleri", "S. Yazar", size = 1),
                                BookLocation(movedSource.uri, movedFolder.id, "content://test/moved"),
                            ),
                        ),
                    ),
                    200L,
                )
                restored.restoreBackup(parsedBackup)
                val restoredNotebooks = restored.studyNotebooks()
                assertEquals(1, restoredNotebooks.size)
                assertEquals("Güncel Tipografi", restoredNotebooks.single().title)
                val restoredEntries = restored.studyEntries(created.id)
                assertEquals(listOf("entry-1", "entry-2"), restoredEntries.map { it.id })
                assertEquals("book-moved", restoredEntries.first().bookId)
            }

            library.relinkStudyBook(
                oldBookId = "book-1",
                newBookId = "book-relinked",
                newBookTitle = "Tipografi Yeni Baskı",
                oldBookTitle = "Tipografi İlkeleri",
            )
            assertEquals("book-relinked", library.studyNotebooks().single().bookId)
            assertEquals("book-relinked", library.studyEntries(created.id).first().bookId)
            assertEquals("Tipografi Yeni Baskı", library.studyEntries(created.id).first().bookTitle)

            val pdfCitation = TextTarget(
                page = 14,
                text = "Kenar oranları",
                boxes = listOf(android.graphics.RectF(12f, 34f, 120f, 56f)),
            )
            val decodedPdfCitation = decodeCitation(pdfCitation.encodeCitation())
            assertEquals(pdfCitation, decodedPdfCitation)
            val bareLocator = """{"href":"chapter1.xhtml","type":"application/xhtml+xml","locations":{"position":7}}"""
            assertEquals(bareLocator, decodeCitation(bareLocator, fallbackPage = 7)?.locator)

            library.deleteStudyNotebook(created.id)
            assertTrue(library.studyNotebooks().isEmpty())
            assertTrue(library.studyEntries(created.id).isEmpty())
        }
    }

    @Test fun extractsSeriesTagsAndOpensCbzTxtFb2MobiFormats() {
        val dir = files.newFolder("faz-d3")

        // 1. EPUB series + tags extraction (EPUB 2 Calibre + EPUB 3 belongs-to-collection + dc:subject)
        val epubFile = dir.resolve("tagged-series.epub")
        ZipOutputStream(epubFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("mimetype"))
            zip.write("application/epub+zip".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write(
                """
                <?xml version="1.0"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                </container>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zip.write(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>Kayıp Kentler</dc:title>
                    <dc:creator>Zeynep Aras</dc:creator>
                    <dc:subject>Tarih</dc:subject>
                    <dc:subject>Akdeniz</dc:subject>
                    <meta property="belongs-to-collection" id="col1">Doğu Üçlemesi</meta>
                    <meta refines="#col1" property="collection-type">series</meta>
                    <meta refines="#col1" property="group-position">2</meta>
                  </metadata>
                  <manifest><item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/></manifest>
                  <spine><itemref idref="c1"/></spine>
                </package>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()
        }
        java.util.zip.ZipFile(epubFile).use { zip ->
            val pkg = io.github.zaryob.fumiha.data.epubPackage(zip)
            assertEquals("Doğu Üçlemesi", pkg.series)
            assertEquals(2, pkg.seriesIndex)
            assertEquals(listOf("Tarih", "Akdeniz"), pkg.tags)
        }

        // 2. PDF XMP/Info metadata extraction
        val pdfXmp = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns:dc="http://purl.org/dc/elements/1.1/">
                <rdf:Description>
                  <dc:title><rdf:Alt><rdf:li>Ölçü ve Oran</rdf:li></rdf:Alt></dc:title>
                  <dc:creator><rdf:Seq><rdf:li>K. Mimar</rdf:li></rdf:Seq></dc:creator>
                  <dc:subject><rdf:Bag><rdf:li>Tipografi</rdf:li><rdf:li>Baskı</rdf:li></rdf:Bag></dc:subject>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
            /Series (Tasarım Dizisi) /SeriesIndex (4)
        """.trimIndent()
        // The file's bytes, read one character a byte as the library reads a PDF.
        val parsedPdfMeta = io.github.zaryob.fumiha.data.parsePdfMetadataText(
            String(pdfXmp.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1),
        )
        assertEquals("Ölçü ve Oran", parsedPdfMeta.title)
        assertEquals("K. Mimar", parsedPdfMeta.author)
        assertEquals("Tasarım Dizisi", parsedPdfMeta.series)
        assertEquals(4, parsedPdfMeta.seriesIndex)
        assertEquals(listOf("Tipografi", "Baskı"), parsedPdfMeta.tags)

        // A bookmark written ahead of the Info dictionary is not the book's title.
        val outlineFirst = """
            4 0 obj
            << /Title (Preface) /Parent 3 0 R /Dest [5 0 R /Fit] /Next 6 0 R >>
            endobj
            9 0 obj
            << /Title (Harbour Hours) /Author (N. Vale) /Producer (pdfTeX) >>
            endobj
            trailer
            << /Size 10 /Root 1 0 R /Info 9 0 R >>
        """.trimIndent()
        val outlineMeta = io.github.zaryob.fumiha.data.parsePdfMetadataText(outlineFirst)
        assertEquals("Harbour Hours", outlineMeta.title)
        assertEquals("N. Vale", outlineMeta.author)
        // With Info out of reach (past the part of the file that is read), a bookmark still does not pass for it.
        val outlineOnly = outlineFirst.substringBefore("9 0 obj")
        assertEquals("", io.github.zaryob.fumiha.data.parsePdfMetadataText(outlineOnly).title)
        // An Info dictionary without a title leaves the book to be named after its file.
        val untitled = outlineFirst.replace("/Title (Harbour Hours) ", "")
        assertEquals("", io.github.zaryob.fumiha.data.parsePdfMetadataText(untitled).title)

        // 3. DB v8 persists series, seriesIndex, tags
        LibraryDatabase(context, "faz-d3-db.db").use { db ->
            context.deleteDatabase("faz-d3-db.db")
        }
        LibraryDatabase(context, "faz-d3-db.db").use { db ->
            val book = Book(
                id = "b-d3",
                filename = "kentler.epub",
                format = BookFormat.EPUB,
                title = "Kayıp Kentler",
                author = "Zeynep Aras",
                size = 2048L,
                series = "Doğu Üçlemesi",
                seriesIndex = 2,
                tags = listOf("Tarih", "Akdeniz"),
            )
            val source = Source("tree://test", "Kitaplar")
            val scanned = ScannedSource(
                folders = listOf(Folder(source.uri, "root", null, "Kitaplar")),
                books = listOf(FoundBook(book, BookLocation(source.uri, "root", "content://kentler"))),
            )
            db.replaceSource(source, scanned, 100L)
            val stored = db.snapshot().books.single()
            assertEquals("Doğu Üçlemesi", stored.series)
            assertEquals(2, stored.seriesIndex)
            assertEquals(listOf("Tarih", "Akdeniz"), stored.tags)
        }
        context.deleteDatabase("faz-d3-db.db")

        // 4. CBZ open & ComicInfo.xml metadata + render
        val pngBytes = java.io.ByteArrayOutputStream().also { out ->
            val bmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
        }.toByteArray()
        val cbzFile = dir.resolve("comic-01.cbz")
        ZipOutputStream(cbzFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("ComicInfo.xml"))
            zip.write(
                "<ComicInfo><Title>Sayı 1</Title><Writer>Çizer</Writer><Series>Yolculuk</Series><Number>1</Number><Genre>Macera, Bilim</Genre></ComicInfo>".toByteArray(),
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("02.png"))
            zip.write(pngBytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("01.png"))
            zip.write(pngBytes)
            zip.closeEntry()
        }
        io.github.zaryob.fumiha.openComicArchive(cbzFile).use { archive ->
            val meta = archive.readMetadata()
            assertEquals("Sayı 1", meta.title)
            assertEquals("Yolculuk", meta.series)
            assertEquals(1, meta.seriesIndex)
            assertEquals(2, meta.pages)
            assertEquals(listOf("Macera", "Bilim"), meta.tags)
        }
        ComicDocument.openFile(cbzFile, deleteOnClose = false).use { comic ->
            assertEquals(2, comic.timeline.pages)
            val frame = runBlocking { comic.render(PdfViewport(1, 300, 400, "fit", 1f, 0, 0)) }
            assertNotNull(frame)
            assertTrue(frame!!.bitmap.width > 0 && frame.bitmap.height > 0)
        }

        // 5. FB2 parse with cover & sequence
        val fb2File = dir.resolve("roman.fb2")
        val coverB64 = android.util.Base64.encodeToString(pngBytes, android.util.Base64.NO_WRAP)
        fb2File.writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description>
                <title-info>
                  <genre>klasik</genre>
                  <author><first-name>Ahmet</first-name><last-name>Hamdi</last-name></author>
                  <book-title>Saatleri Ayarlama Enstitüsü</book-title>
                  <coverpage><image l:href="#c.png"/></coverpage>
                  <sequence name="Cumhuriyet Klasikleri" number="3"/>
                </title-info>
              </description>
              <body>
                <section><title><p>Birinci Kısım</p></title><p>Büyüklerimiz hakikaten enteresan adamlardı.</p></section>
              </body>
              <binary id="c.png" content-type="image/png">$coverB64</binary>
            </FictionBook>
            """.trimIndent(),
        )
        val fb2Parsed = parseTextDocument(fb2File, BookFormat.FB2)
        assertEquals("Saatleri Ayarlama Enstitüsü", fb2Parsed.metadata.title)
        assertEquals("Ahmet Hamdi", fb2Parsed.metadata.author)
        assertEquals("Cumhuriyet Klasikleri", fb2Parsed.metadata.series)
        assertEquals(3, fb2Parsed.metadata.seriesIndex)
        assertNotNull(fb2Parsed.coverBytes)
        PagedTextDocument.openFile(fb2File, BookFormat.FB2, null, deleteOnClose = false).use { doc ->
            assertEquals(1, doc.timeline.chapters.size)
            assertEquals("Birinci Kısım", doc.timeline.chapters.first().title)
            assertTrue(doc.search("enteresan").isNotEmpty())
        }

        // 6. Uncompressed MOBI parse + EXTH metadata
        val mobiFile = dir.resolve("sample.mobi")
        val htmlText = "<h1>Giriş</h1><p>İstanbul sabahı serin başladı.</p>".toByteArray(Charsets.UTF_8)
        val exthTitleBytes = "İstanbul Notları".toByteArray(Charsets.UTF_8)
        val rec0Out = java.io.ByteArrayOutputStream().apply {
            val header = ByteArray(16 + 232) // PalmDOC 16 + MOBI 232
            fun putBe16(arr: ByteArray, off: Int, v: Int) {
                arr[off] = ((v ushr 8) and 0xFF).toByte()
                arr[off + 1] = (v and 0xFF).toByte()
            }
            fun putBe32(arr: ByteArray, off: Int, v: Int) {
                arr[off] = ((v ushr 24) and 0xFF).toByte()
                arr[off + 1] = ((v ushr 16) and 0xFF).toByte()
                arr[off + 2] = ((v ushr 8) and 0xFF).toByte()
                arr[off + 3] = (v and 0xFF).toByte()
            }
            putBe16(header, 0, 1) // uncompressed
            putBe32(header, 4, htmlText.size)
            putBe16(header, 8, 1) // 1 text record
            putBe16(header, 10, 4096)
            putBe16(header, 12, 0) // no DRM
            System.arraycopy("MOBI".toByteArray(Charsets.US_ASCII), 0, header, 16, 4)
            putBe32(header, 20, 232)
            putBe32(header, 28, 65001) // UTF-8
            putBe32(header, 128, 0x40) // EXTH flag
            write(header)
            // EXTH header
            write("EXTH".toByteArray(Charsets.US_ASCII))
            val recLen = 8 + exthTitleBytes.size
            val exthTotalLen = 12 + recLen
            val exthMeta = ByteArray(8)
            putBe32(exthMeta, 0, exthTotalLen)
            putBe32(exthMeta, 4, 1) // 1 record
            write(exthMeta)
            val recHead = ByteArray(8)
            putBe32(recHead, 0, 503) // title
            putBe32(recHead, 4, recLen)
            write(recHead)
            write(exthTitleBytes)
        }.toByteArray()
        val pdbOut = java.io.ByteArrayOutputStream().apply {
            val pdb = ByteArray(78 + 16)
            fun putBe16(arr: ByteArray, off: Int, v: Int) {
                arr[off] = ((v ushr 8) and 0xFF).toByte()
                arr[off + 1] = (v and 0xFF).toByte()
            }
            fun putBe32(arr: ByteArray, off: Int, v: Int) {
                arr[off] = ((v ushr 24) and 0xFF).toByte()
                arr[off + 1] = ((v ushr 16) and 0xFF).toByte()
                arr[off + 2] = ((v ushr 8) and 0xFF).toByte()
                arr[off + 3] = (v and 0xFF).toByte()
            }
            putBe16(pdb, 76, 2) // 2 records
            val rec0Off = 78 + 16
            val rec1Off = rec0Off + rec0Out.size
            putBe32(pdb, 78, rec0Off)
            putBe32(pdb, 86, rec1Off)
            write(pdb)
            write(rec0Out)
            write(htmlText)
        }.toByteArray()
        mobiFile.writeBytes(pdbOut)
        val mobiParsed = parseTextDocument(mobiFile, BookFormat.MOBI)
        assertEquals("İstanbul Notları", mobiParsed.metadata.title)
        PagedTextDocument.openFile(mobiFile, BookFormat.MOBI, null, deleteOnClose = false).use { mobiDoc ->
            assertTrue(mobiDoc.search("serin").isNotEmpty())
            assertTrue(mobiDoc.timeline.chapters.any { it.title == "Giriş" })
        }
    }
}
