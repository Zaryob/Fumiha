package io.github.zaryob.fumiha

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomPaperTemplateStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var tempDir: File
    private lateinit var store: CustomPaperTemplateStore

    @Before fun setUp() {
        tempDir = File(context.cacheDir, "tpl-test-${System.nanoTime()}").apply { mkdirs() }
        store = CustomPaperTemplateStore(context, rootDir = File(tempDir, "templates"))
    }

    @After fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun writeImageFile(name: String): File = File(tempDir, name).also { file ->
        val bmp = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun writePdfFile(name: String, pages: Int): File = File(tempDir, name).also { file ->
        val pdf = PdfDocument()
        repeat(pages) { idx ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(300, 400, idx + 1).create())
            page.canvas.drawColor(if (idx == 0) Color.LTGRAY else Color.BLACK)
            page.canvas.drawRect(20f, 20f, 100f, 100f, Paint().apply { color = Color.RED })
            pdf.finishPage(page)
        }
        file.outputStream().use(pdf::writeTo)
        pdf.close()
    }

    @Test fun singleImageAndSinglePagePdfImportDirectlyTo1500x2000Box() = runBlocking {
        val imgRes = store.inspectOrImport(writeImageFile("plan.png").toUri())
        assertTrue(imgRes is CustomTemplateImportResult.Imported)
        val importedImg = (imgRes as CustomTemplateImportResult.Imported).template
        assertEquals("plan", importedImg.name)
        val bmp = store.bitmap(importedImg.id)
        assertNotNull(bmp)
        assertEquals(1500, bmp!!.width)
        assertEquals(2000, bmp.height)

        val pdfRes = store.inspectOrImport(writePdfFile("single.pdf", pages = 1).toUri())
        assertTrue(pdfRes is CustomTemplateImportResult.Imported)
        assertEquals(2, store.list().size)
    }

    @Test fun multiPagePdfRequestsPageChoiceAndImportsChosenPage() = runBlocking {
        val pdfFile = writePdfFile("multi.pdf", pages = 3)
        val res = store.inspectOrImport(pdfFile.toUri())
        assertTrue(res is CustomTemplateImportResult.NeedsPdfPageChoice)
        val choice = res as CustomTemplateImportResult.NeedsPdfPageChoice
        assertEquals(3, choice.pageCount)

        val thumb = store.renderPdfPageThumbnail(pdfFile.toUri(), pageIndex = 1, maxWidth = 150)
        assertNotNull(thumb)

        val saved = store.importPdfPage(choice.uri, choice.displayName, pageIndex = 1)
        assertNotNull(saved)
        val savedBmp = store.bitmap(saved!!.id)!!
        assertEquals(Color.BLACK, savedBmp.getPixel(750, 1000))
    }

    @Test fun corruptImportLeavesStoreCleanAndDeleteRemovesFileAndCache() = runBlocking {
        val corrupt = File(tempDir, "broken.pdf").apply { writeText("not a pdf or image") }
        assertEquals(CustomTemplateImportResult.Failed, store.inspectOrImport(corrupt.toUri()))
        assertTrue(store.list().isEmpty())

        val ok = (store.inspectOrImport(writeImageFile("silinecek.png").toUri()) as CustomTemplateImportResult.Imported).template
        assertNotNull(store.bitmap(ok.id))
        store.delete(ok.id)
        assertTrue(store.list().isEmpty())
        assertNull(store.bitmap(ok.id))
    }

    @Test fun exifRotatedImageIsOrientedCenteredAndReloadsFromColdStore() = runBlocking {
        val jpegFile = File(tempDir, "rotated.jpg")
        val raw = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
        Canvas(raw).apply {
            drawRect(0f, 0f, 400f, 400f, Paint().apply { color = Color.BLACK })
            drawRect(400f, 0f, 800f, 400f, Paint().apply { color = Color.WHITE })
        }
        jpegFile.outputStream().use { raw.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        ExifInterface(jpegFile.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val res = store.inspectOrImport(jpegFile.toUri())
        assertTrue(res is CustomTemplateImportResult.Imported)
        val tpl = (res as CustomTemplateImportResult.Imported).template

        val coldStore = CustomPaperTemplateStore(context, rootDir = File(tempDir, "templates"))
        assertEquals(listOf(tpl), coldStore.list())
        val reloaded = coldStore.bitmap(tpl.id)
        assertNotNull(reloaded)
        assertEquals(0xFFFAF8F4.toInt(), reloaded!!.getPixel(50, 1000))
        assertTrue(Color.red(reloaded.getPixel(750, 400)) < 30)
        assertTrue(Color.red(reloaded.getPixel(750, 1600)) > 225)
    }

    @Test fun readingModelCreatesCoveredNotebookAppliesTemplatesAndManagesCustomTemplates() = runBlocking {
        val app = context.applicationContext as Application
        val model = withContext(Dispatchers.Main) {
            ReadingModel(app, SavedStateHandle()).also { m ->
                withTimeout(5_000) {
                    while (!m.scrapbook.loaded) delay(25)
                }
            }
        }
        val title = "ŞablonTest-${UUID.randomUUID()}"
        var createdNotebookId: String? = null
        val importedIds = mutableListOf<String>()
        try {
            withContext(Dispatchers.Main) {
                model.createNotebook(title, paperTemplate = "cornell", coverTemplate = "cover-minimal")
                withTimeout(5_000) {
                    while (true) {
                        val nb = model.state.studyNotebooks().firstOrNull { it.title == title }
                        if (nb != null && model.scrapbook.notebookId == nb.id && model.scrapbook.loaded &&
                            model.scrapbook.pages.isNotEmpty()) {
                            createdNotebookId = nb.id
                            break
                        }
                        delay(25)
                    }
                }
                assertFalse(model.state.b("notes.browse"))
                assertEquals(0, model.scrapbook.pageIndex)
                assertEquals("cover-minimal", model.scrapbook.page.template)
                assertEquals("cornell", model.state.noteTemplate())
                assertEquals("cornell", model.recentTemplates.firstOrNull())

                model.applyTemplateToCurrentPage("grid")
                assertEquals("grid", model.scrapbook.page.template)
                assertEquals("grid", model.recentTemplates.firstOrNull())

                model.applyTemplateToCurrentPage(null)
                assertNull(model.scrapbook.page.template)

                val nineTemplates = listOf(
                    "blank", "dot", "dot-tight", "ruled", "ruled-wide",
                    "ruled-narrow", "grid", "grid-small", "todo",
                )
                nineTemplates.forEach(model::applyTemplateToNotebook)
                assertEquals("todo", model.state.noteTemplate())
                assertEquals(8, model.recentTemplates.size)
                assertEquals("todo", model.recentTemplates.first())

                var callbackTemplateId: String? = null
                model.importCustomTemplate(writeImageFile("model-custom.png").toUri()) { id ->
                    callbackTemplateId = id
                }
                withTimeout(5_000) {
                    while (callbackTemplateId == null) delay(25)
                }
                val imgId = checkNotNull(callbackTemplateId)
                importedIds += imgId
                assertTrue(model.customTemplates.any { it.id == imgId })
                assertNotNull(model.customTemplateBitmap(imgId))

                val multiPdf = writePdfFile("model-multi.pdf", pages = 2)
                var pdfCallbackId: String? = null
                model.importCustomTemplate(multiPdf.toUri()) { id -> pdfCallbackId = id }
                withTimeout(5_000) {
                    while (model.pendingPdfTemplate == null) delay(25)
                }
                assertEquals(2, model.pendingPdfTemplate?.pageCount)
                assertNotNull(model.renderPdfTemplateThumb(multiPdf.toUri(), pageIndex = 1))

                model.confirmPdfTemplatePage(pageIndex = 1)
                withTimeout(5_000) {
                    while (pdfCallbackId == null) delay(25)
                }
                val pdfId = checkNotNull(pdfCallbackId)
                importedIds += pdfId
                assertNull(model.pendingPdfTemplate)
                assertTrue(model.customTemplates.any { it.id == pdfId })

                model.importCustomTemplate(multiPdf.toUri())
                withTimeout(5_000) {
                    while (model.pendingPdfTemplate == null) delay(25)
                }
                model.dismissPdfTemplateChoice()
                assertNull(model.pendingPdfTemplate)

                for (id in importedIds.toList()) {
                    model.deleteCustomTemplate(id)
                    withTimeout(5_000) {
                        while (model.customTemplates.any { it.id == id }) delay(25)
                    }
                    assertNull(model.customTemplateBitmap(id))
                    importedIds.remove(id)
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                importedIds.forEach(model::deleteCustomTemplate)
                createdNotebookId?.let { model.dispatch("noteDelete:$it") }
            }
        }
    }

    @Test fun lookupsNeverDecodeAndThumbnailsAreSmallAndCachedApart() = runBlocking {
        val imported = store.inspectOrImport(writeImageFile("lazy.png").toUri()) as CustomTemplateImportResult.Imported
        val id = imported.template.id
        val cold = CustomPaperTemplateStore(context, rootDir = File(tempDir, "templates"))

        assertNull(cold.cached(id))
        assertNull(cold.cached(id, thumbnail = true))

        val thumb = checkNotNull(cold.load(id, thumbnail = true))
        assertTrue("thumbnail ${thumb.width}x${thumb.height}", thumb.width <= 400 && thumb.height <= 520)
        assertNotNull(cold.cached(id, thumbnail = true))
        assertNull(cold.cached(id))

        assertEquals(1500, checkNotNull(cold.load(id)).width)
        cold.delete(id)
        assertNull(cold.cached(id))
        assertNull(cold.cached(id, thumbnail = true))
    }
}
