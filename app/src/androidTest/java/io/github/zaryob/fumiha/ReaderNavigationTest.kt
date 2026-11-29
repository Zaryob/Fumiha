package io.github.zaryob.fumiha

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.LibraryRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class ReaderNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun opensPagePreviewFromAnEmptyPdfContentsList() = withPdf {
        compose.onNodeWithTag("reader-zone-4").performClick()
        // The menu opens as a strip; Contents opens the index as a sheet down the left side.
        compose.onNode(hasText("İçindekiler") or hasText("Contents")).assertIsDisplayed().performClick()
        compose.onNode(hasText("Sayfalara bak") or hasText("Browse pages"))
            .assertIsDisplayed().performClick()
    }

    @Test fun searchesOnlyBookmarksAndAnnotationsInMarksScope() = withPdf {
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(hasText("İçindekiler") or hasText("Contents")).performClick()
        compose.onNode(hasContentDescription("Yer imleri") or hasContentDescription("Bookmarks")).performClick()
        compose.onNode(hasContentDescription("Bu sayfaya yer imi ekle") or hasContentDescription("Bookmark this page")).performClick()
        compose.onNode(hasContentDescription("Kitapta ara") or hasContentDescription("Find in book")).performClick()
        compose.onNode(hasText("Yer imleri ve açıklamalar") or hasText("Bookmarks and annotations")).performClick()
        compose.onNode(hasText("Yer imi · sayfa 1") or hasText("Bookmark · page 1"))
            .assertIsDisplayed().performClick()
        compose.onNodeWithTag("rendered-page-1").assertIsDisplayed()
    }

    @Test fun sameDocumentComparisonTurnsPagesIndependently() = withPdf {
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(hasText("Diğer") or hasText("More")).performClick()
        compose.onNode(hasText("Karşılaştır") or hasText("Compare")).performClick()
        compose.onNode(hasText("Aynı belge") or hasText("Same document")).performClick()
        compose.onNodeWithTag("comparison-page-1").assertIsDisplayed()
        compose.onNode(hasContentDescription("Karşılaştırma sonraki sayfa") or hasContentDescription("Next comparison page"))
            .performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasTestTag("comparison-page-2")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("rendered-page-1").assertIsDisplayed()
    }

    @Test fun finishingInkWithPalmLockRestoresReaderTaps() = withPdf {
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(hasText("Kalem") or hasText("Pen"))
            .assertIsDisplayed().performClick()
        // The touch lock lives in the bar's "More tools" panel, which must be closed before drawing.
        val more = hasContentDescription("Diğer araçlar") or hasContentDescription("More tools")
        val palmLock = hasText("Dokunma kilidi") or hasText("Touch lock")
        compose.onNode(more).performClick()
        if (compose.onAllNodes(palmLock and isSelected()).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(palmLock).performClick()
        }
        compose.onNode(more).performClick()
        compose.onNodeWithTag("reader-ink").performTouchInput {
            swipe(Offset(width * .35f, height * .33f), Offset(width * .60f, height * .40f))
        }
        compose.onNode(hasContentDescription("Geri al") or hasContentDescription("Undo")).assertIsEnabled()
        compose.onNode(more).performClick()
        compose.onNode(palmLock).performClick()
        compose.onNode(palmLock and isSelected()).assertIsDisplayed()
        compose.onNode(hasContentDescription("Bitti") or hasContentDescription("Done")).performClick()
        compose.onNodeWithTag("reader-zone-4").assertIsEnabled().performClick()
        compose.onNode(hasText("İlerleme") or hasText("Progress")).assertIsDisplayed()
    }

    @Test fun canSwitchPensAfterMarkingAndFindTheMarkInReaderNotes() = withPdf {
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(hasText("Kalem") or hasText("Pen")).performClick()
        // The touch lock is saved across readers (another test leaves it on); finger strokes need it off.
        val more = hasContentDescription("Diğer araçlar") or hasContentDescription("More tools")
        val palmLock = hasText("Dokunma kilidi") or hasText("Touch lock")
        compose.onNode(more).performClick()
        if (compose.onAllNodes(palmLock and isSelected()).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(palmLock).performClick()
        }
        compose.onNode(more).performClick()
        val markPen = hasContentDescription("Kalem 2") or hasContentDescription("Pen 2")
        val ordinaryPen = hasContentDescription("Kalem 1") or hasContentDescription("Pen 1")
        compose.onNode(markPen).performClick()
        compose.onNode(markPen and isSelected()).assertIsDisplayed()
        compose.onNodeWithTag("reader-ink").performTouchInput {
            swipe(Offset(width * .36f, height * .33f), Offset(width * .58f, height * .35f))
        }
        compose.onNode(hasContentDescription("Geri al") or hasContentDescription("Undo")).assertIsEnabled()
        compose.onNode(ordinaryPen).performClick()
        compose.onNode(ordinaryPen and isSelected()).assertIsDisplayed()
        compose.onNodeWithTag("reader-ink").performTouchInput {
            swipe(Offset(width * .36f, height * .43f), Offset(width * .58f, height * .45f))
        }
        compose.onNode(hasContentDescription("Bitti") or hasContentDescription("Done")).performClick()
        compose.onNodeWithTag("reader-zone-5").performClick()
        waitForPage("rendered-page-2")
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(hasText("Diğer") or hasText("More")).performClick()
        compose.onNode(hasText("Notlar ve vurgular") or hasText("Notes and highlights")).performClick()
        compose.onNode(hasText("Fosforlu kalem") or hasText("Highlighter pen"))
            .assertIsDisplayed().performClick()
        waitForPage("rendered-page-1")
    }

    @Test fun anotherPdfCanTurnAndReturnWithoutMovingThePrimaryDocument() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val second = pdfFixture(context, "comparison-")
        try {
            val book = runBlocking { LibraryRepository.get(context).openFile(bookUri(context, second), "application/pdf") }
            withPdf {
                compose.onNodeWithTag("reader-zone-4").performClick()
                compose.onNode(hasText("Diğer") or hasText("More")).performClick()
                compose.onNode(hasText("Karşılaştır") or hasText("Compare")).performClick()
                compose.onNode(hasText("Başka PDF karşılaştır") or hasText("Compare another PDF")).performClick()
                compose.onNodeWithTag("comparison-catalog").performScrollToNode(hasText(book.title))
                compose.onNode(hasText(book.title)).performClick()
                waitForPage("comparison-page-1")
                compose.onNode(hasContentDescription("Karşılaştırma sonraki sayfa") or hasContentDescription("Next comparison page"))
                    .performClick()
                waitForPage("comparison-page-2")
                // Returning to where the reader was is a button on the Progress panel, not a pill over the page.
                compose.onNodeWithTag("reader-zone-4").performClick()
                compose.onNode(hasText("İlerleme") or hasText("Progress")).performClick()
                compose.onNode(hasContentDescription("Önceki konuma dön") or hasContentDescription("Previous position")).performClick()
                waitForPage("comparison-page-1")
                compose.onNodeWithTag("rendered-page-1").assertIsDisplayed()
            }
        } finally {
            second.delete()
        }
    }

    private fun withPdf(action: () -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = pdfFixture(context, "navigation-")
        try {
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(bookUri(context, file), "application/pdf")
                .setClass(context, ReadingActivity::class.java)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use {
                waitForPage("rendered-page-1", timeout = 10_000)
                action()
            }
        } finally {
            file.delete()
        }
    }

    private fun pdfFixture(context: Context, prefix: String): File {
        val directory = context.filesDir.resolve("opened-books").apply { mkdirs() }
        val file = File.createTempFile(prefix, ".pdf", directory)
        val pdf = PdfDocument()
        try {
            for (page in 1..2) {
                pdf.finishPage(pdf.startPage(PdfDocument.PageInfo.Builder(600, 800, page).create()))
            }
            file.outputStream().use(pdf::writeTo)
            return file
        } finally {
            pdf.close()
        }
    }

    private fun bookUri(context: Context, file: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.opened-books", file)

    private fun waitForPage(tag: String, timeout: Long = 5_000) = compose.waitUntil(timeout) {
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }
}
