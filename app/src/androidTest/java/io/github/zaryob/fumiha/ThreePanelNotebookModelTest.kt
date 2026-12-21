package io.github.zaryob.fumiha

import android.app.Application
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.LibraryRepository
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The notebook standing in the third panel of a phone folding in three: an action that would open
 * it beside a comparison must leave the comparison and the split where they are. On a flat or
 * one-hinge window the notebook still opens as it always has.
 */
@RunWith(AndroidJUnit4::class)
class ThreePanelNotebookModelTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun aPageAddedBesideAComparisonKeepsTheComparison(): Unit = runBlocking(Dispatchers.Main) {
        val dir = context.filesDir.resolve("opened-books/three-panel-${UUID.randomUUID()}").apply { mkdirs() }
        val pdfFile = dir.resolve("atlas-${UUID.randomUUID()}.pdf")
        val doc = AndroidPdfDocument()
        try {
            val page = doc.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
            page.canvas.drawColor(AndroidColor.WHITE)
            page.canvas.drawText("Üç panel", 60f, 120f, Paint().apply { color = AndroidColor.BLACK; textSize = 32f })
            doc.finishPage(page)
            pdfFile.outputStream().use(doc::writeTo)
        } finally {
            doc.close()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", pdfFile)
        val repository = LibraryRepository.get(context)
        val book = repository.openFile(uri, "application/pdf")
        val model = ReadingModel(context.applicationContext as Application, SavedStateHandle())
        withTimeout(5_000) {
            while (model.state.books.none { it.t == book.title } || !model.scrapbook.loaded) delay(25)
        }
        val uiId = model.state.books.first { it.t == book.title }.id
        model.dispatch("open:$uiId")
        withTimeout(5_000) {
            while (model.document == null || model.state.b("r.loading")) delay(25)
        }
        model.dispatch("compare:choose")
        assertEquals("other", model.state.s("r.split"))

        // Three panels: the notebook is already in the third panel, so the page is added there.
        model.noteWindowLayout(1200, 800, threePanels = true)
        model.dispatch("noteNewPage")
        assertEquals("other", model.state.s("r.split"))

        // A flat or one-hinge window: the notebook opens the split as it always has.
        model.noteWindowLayout(1200, 800, threePanels = false)
        model.dispatch("noteNewPage")
        assertEquals("text", model.state.s("r.split"))
    }
}
