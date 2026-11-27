package io.github.zaryob.fumiha

import android.content.Intent
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test

class ReaderNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun opensPagePreviewFromAnEmptyPdfContentsList() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = context.filesDir.resolve("opened-books").apply { mkdirs() }
        val file = File.createTempFile("navigation-", ".pdf", directory)
        try {
            val pdf = PdfDocument()
            try {
                pdf.finishPage(pdf.startPage(PdfDocument.PageInfo.Builder(600, 800, 1).create()))
                file.outputStream().use(pdf::writeTo)
            } finally {
                pdf.close()
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                .setClass(context, ReadingActivity::class.java)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use {
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasTestTag("rendered-page-1")).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("reader-zone-4").performClick()
                compose.onNode(hasText("Gezin") or hasText("Navigate")).assertIsDisplayed()
                compose.onNode(hasText("İçindekiler") or hasText("Contents")).performClick()
                compose.onNode(hasText("Sayfa önizlemesini aç") or hasText("Open page preview"))
                    .assertIsDisplayed().performClick()
            }
        } finally {
            file.delete()
        }
    }
}
