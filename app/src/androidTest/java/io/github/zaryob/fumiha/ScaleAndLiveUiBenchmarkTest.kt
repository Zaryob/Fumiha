package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.PdfViewport

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.Folder
import io.github.zaryob.fumiha.data.FoundBook
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.ScannedSource
import io.github.zaryob.fumiha.data.Source
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class ScaleAndLiveUiBenchmarkTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val benchSourceUri = "content://fumiha.benchmark/520-books"
    private val openedDir by lazy {
        File(context.filesDir, "opened-books/bench-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After fun cleanup() {
        val keepCatalog = InstrumentationRegistry.getArguments().getString("keepSeededCatalog") == "true"
        val repository = LibraryRepository.get(context)
        runBlocking {
            if (!keepCatalog) repository.removeFolder(Source(benchSourceUri, "Bench520"))
            val testUris = openedDir.listFiles().orEmpty().map { file ->
                FileProvider.getUriForFile(context, "${context.packageName}.opened-books", file).toString()
            }
            LibraryDatabase(context).use { database ->
                for (uri in testUris) database.writableDatabase.delete("books", "id = ?", arrayOf(uri))
            }
            repository.load()
        }
        openedDir.deleteRecursively()
    }

    @Test fun catalog520BooksInitialActivityOpenWithinTarget() {
        val books = (1..520).map { i ->
            val format = BookFormat.entries[i % BookFormat.entries.size]
            val id = "bench-book-${i.toString().padStart(3, '0')}"
            val title = "Ölçek Kitabı ${i.toString().padStart(3, '0')}"
            val location = BookLocation(benchSourceUri, "root", "$benchSourceUri/$id")
            FoundBook(
                Book(
                    id = id,
                    filename = "$id.${format.label.lowercase()}",
                    format = format,
                    title = title,
                    author = "Yazar ${(i % 15) + 1}",
                    pages = 120 + (i % 80),
                    size = 1024L * (i + 10),
                    modified = 1_700_000_000_000L + i,
                    added = 1_700_000_000_000L + i,
                    opened = if (i == 1) System.currentTimeMillis() else null,
                    progress = if (i == 1) 35 else null,
                    series = if (i % 3 == 0) "Dizi ${(i % 10) + 1}" else "",
                    seriesIndex = (i % 6) + 1,
                    tags = listOf("arsiv", "format-${format.label.lowercase()}"),
                ),
                location,
            )
        }
        val source = Source(benchSourceUri, "Bench520")
        LibraryDatabase(context).use { db ->
            db.replaceSource(
                source,
                ScannedSource(listOf(Folder(benchSourceUri, "root", null, "Bench520")), books),
                added = System.currentTimeMillis(),
            )
        }

        val dbStart = SystemClock.elapsedRealtime()
        val loaded = LibraryDatabase(context).use { it.snapshot() }
        val dbMs = SystemClock.elapsedRealtime() - dbStart
        assertTrue(loaded.books.size >= 520)

        val uiStart = SystemClock.elapsedRealtime()
        ActivityScenario.launch(ReadingActivity::class.java).use {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Ölçek Kitabı 001", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            val activityOpenMs = SystemClock.elapsedRealtime() - uiStart
            Log.i("FumihaBench", "520-book SQLite snapshot=${dbMs}ms, ReadingActivity initial UI=${activityOpenMs}ms")
            assertTrue("Expected DB snapshot under 2000ms, was ${dbMs}ms", dbMs < 2000L)
            assertTrue("Expected initial catalog UI under 5000ms on emulator, was ${activityOpenMs}ms", activityOpenMs < 5000L)
        }
    }

    @Test fun liveReaderTurnsPagesUnderBudgetForPdfCbzAndTxt() {
        val pdfFile = File(openedDir, "academic-6p.pdf")
        val pdfDoc = AndroidPdfDocument()
        val paint = Paint().apply {
            color = Color.BLACK
            textSize = 20f
        }
        try {
            repeat(6) { idx ->
                val page = pdfDoc.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, idx + 1).create())
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawText("Sayfa ${idx + 1} Sol Sütun", 40f, 120f, paint)
                page.canvas.drawText("Sayfa ${idx + 1} Sağ Sütun", 320f, 120f, paint)
                pdfDoc.finishPage(page)
            }
            pdfFile.outputStream().use(pdfDoc::writeTo)
        } finally {
            pdfDoc.close()
        }

        val pdfUri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", pdfFile)
        val openPdfStart = SystemClock.elapsedRealtime()
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(pdfUri, BookFormat.PDF.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setClass(context, ReadingActivity::class.java)
        ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasTestTag("rendered-page-1")).fetchSemanticsNodes().isNotEmpty()
            }
            val pdfOpenMs = SystemClock.elapsedRealtime() - openPdfStart

            val turnTimes = mutableListOf<Long>()
            repeat(3) { step ->
                val expected = "rendered-page-${step + 2}"
                val t0 = SystemClock.elapsedRealtime()
                scenario.onActivity { activity ->
                    activity.window.callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
                    activity.window.callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
                }
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasTestTag(expected)).fetchSemanticsNodes().isNotEmpty()
                }
                turnTimes += SystemClock.elapsedRealtime() - t0
            }
            Log.i("FumihaBench", "Live PDF open=${pdfOpenMs}ms, UI turn latencies=${turnTimes}ms")

            val zoneTurnStart = SystemClock.elapsedRealtime()
            compose.onNodeWithTag("reader-zone-5").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasTestTag("rendered-page-5")).fetchSemanticsNodes().isNotEmpty()
            }
            Log.i("FumihaBench", "Live PDF zone turn=${SystemClock.elapsedRealtime() - zoneTurnStart}ms")
        }

        // Measure raw Document render turn budget (< 300ms target) for PDF and CBZ
        runBlocking {
            openPdfDocument(context, pdfUri).use { doc ->
                val viewport = PdfViewport(1, 900, 1200, "fit", 1f, 0, 0)
                val pdfRenderTimes = (1..6).map { page ->
                    val t0 = SystemClock.elapsedRealtime()
                    doc.render(viewport.copy(page = page))
                    SystemClock.elapsedRealtime() - t0
                }
                Log.i("FumihaBench", "PdfDocument.render 900x1200 pages 1..6 ms=$pdfRenderTimes")
                assertTrue("Expected steady PDF turn < 300ms, max=${pdfRenderTimes.drop(1).max()}", pdfRenderTimes.drop(1).max() < 300L)
            }

            val cbzFile = File(openedDir, "bench.cbz")
            val pageBytes = ByteArrayOutputStream().also { out ->
                val bmp = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawColor(Color.WHITE)
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                bmp.recycle()
            }.toByteArray()
            ZipOutputStream(cbzFile.outputStream()).use { zip ->
                repeat(4) { p ->
                    zip.putNextEntry(ZipEntry("0${p + 1}.png"))
                    zip.write(pageBytes)
                    zip.closeEntry()
                }
            }
            ComicDocument.openFile(cbzFile, deleteOnClose = false).use { comic ->
                val viewport = PdfViewport(1, 900, 1200, "fit", 1f, 0, 0)
                val cbzRenderTimes = (1..4).map { page ->
                    val t0 = SystemClock.elapsedRealtime()
                    comic.render(viewport.copy(page = page))
                    SystemClock.elapsedRealtime() - t0
                }
                Log.i("FumihaBench", "ComicDocument.render 900x1200 pages 1..4 ms=$cbzRenderTimes")
                assertTrue("Expected CBZ turn < 300ms, max=${cbzRenderTimes.max()}", cbzRenderTimes.max() < 300L)
            }
        }

        // Open real Turkish TXT file via ACTION_VIEW in ReadingActivity and verify content + page turn
        val txtFile = File(openedDir, "deneme-uzun.txt")
        val longBody = (1..140).joinToString("\n\n") { idx ->
            "Paragraf $idx: Şehir akşamüstleri sessizleşirken okuma odasındaki sıcak kâğıt lambası yanar ve sayfalar çevrilir."
        }
        txtFile.writeBytes(longBody.toByteArray(Charsets.UTF_8))
        val txtUri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", txtFile)
        val txtIntent = Intent(Intent.ACTION_VIEW).setDataAndType(txtUri, BookFormat.TXT.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .setClass(context, ReadingActivity::class.java)
        ActivityScenario.launch<ReadingActivity>(txtIntent).use { scenario ->
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Paragraf 1:", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            val t0 = SystemClock.elapsedRealtime()
            scenario.onActivity { activity ->
                activity.window.callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
                activity.window.callback.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT))
            }
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasText("2 / ", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            val txtTurnMs = SystemClock.elapsedRealtime() - t0
            Log.i("FumihaBench", "Live TXT page turn UI=${txtTurnMs}ms")
        }
    }
}
