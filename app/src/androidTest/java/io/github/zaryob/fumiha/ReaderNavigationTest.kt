package io.github.zaryob.fumiha

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.LibraryRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class ReaderNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun listenIsOnTheReadingStripOnlyOnce() = withPdf {
        val listen = hasText("Dinle") or hasContentDescription("Dinle") or hasText("Listen") or hasContentDescription("Listen")
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(listen).assertIsDisplayed()
        compose.onNode(hasText("Diğer") or hasText("More")).performClick()
        compose.onNode(listen or hasText("Sesli oku") or hasText("Read aloud")).assertDoesNotExist()
    }

    /** Some phones forget that the bars are to be hidden, and the keys then lay over the reader's menu. */
    @Test fun systemBarsThatCameBackForGoodAreHiddenAgain() = withPdf { scenario ->
        fun shown(): Boolean {
            var shown = true
            scenario.onActivity { activity ->
                shown = androidx.core.view.ViewCompat.getRootWindowInsets(activity.window.decorView)!!
                    .isVisible(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
            return shown
        }
        compose.waitUntil(5_000) { !shown() }
        scenario.onActivity { activity ->
            androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        Thread.sleep(300)
        compose.waitUntil(5_000) { !shown() }
        Thread.sleep(1_000)
        assertFalse(shown())
    }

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
        if (compose.onAllNodesWithTag("index-head").fetchSemanticsNodes().isNotEmpty()) {
            // A phone's contents fill the screen, and its search is reached from the menu.
            compose.onNodeWithTag("index-tab-bm").performClick()
            compose.onNodeWithTag("index-bookmark").performClick()
            compose.onNodeWithTag("index-close").performClick()
            compose.onNodeWithTag("reader-menu-find").performClick()
            compose.onNodeWithTag("search-tab-marks").performClick()
        } else {
            compose.onNode(hasContentDescription("Yer imleri") or hasContentDescription("Bookmarks")).performClick()
            compose.onNode(hasContentDescription("Bu sayfaya yer imi ekle") or hasContentDescription("Bookmark this page")).performClick()
            compose.onNode(hasContentDescription("Kitapta ara") or hasContentDescription("Find in book")).performClick()
            compose.onNode(hasText("Yer imleri ve açıklamalar") or hasText("Bookmarks and annotations")).performClick()
        }
        val found = hasText("Yer imi · sayfa 1") or hasText("Bookmark · page 1")
        compose.waitUntil(5_000) { compose.onAllNodes(found).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(found).assertIsDisplayed().performClick()
        compose.onNodeWithTag("rendered-page-1").assertIsDisplayed()
    }

    @Test fun sameDocumentComparisonTurnsPagesIndependently() = withPdf {
        compose.onNodeWithTag("reader-zone-4").performClick()
        // Comparison is one of the split views now.
        compose.onNode(hasText("Yan yana") or hasText("Side by side")).performClick()
        compose.onNode(hasText("Bu kitabın başka sayfası") or hasText("Another page of this book")).performClick()
        waitForPage("comparison-page-1")
        nextComparisonPage()
        waitForPage("comparison-page-2")
        compose.onNodeWithTag("rendered-page-1").assertIsDisplayed()
    }

    @Test fun finishingInkWithPalmLockRestoresReaderTaps() = withPdf {
        openPen()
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
        closePen()
        compose.onNodeWithTag("reader-zone-4").assertIsEnabled().performClick()
        compose.onNodeWithTag("reader-menu").assertIsDisplayed()
    }

    @Test fun canSwitchPensAfterMarkingAndFindTheMarkInReaderNotes() = withPdf {
        openPen()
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
        closePen()
        compose.onNodeWithTag("reader-zone-5").performClick()
        waitForPage("rendered-page-2")
        compose.onNodeWithTag("reader-zone-4").performClick()
        compose.onNode(hasText("Diğer") or hasText("More")).performClick()
        compose.onNode(hasText("Notlar ve vurgular") or hasText("Notes and highlights")).performClick()
        compose.onNode(hasText("Fosforlu kalem") or hasText("Highlighter pen"))
            .assertIsDisplayed().performClick()
        waitForPage("rendered-page-1")
    }

    @Test fun fillsClosedAreaFromShapesPanel() = withPdf {
        openPen()
        val more = hasContentDescription("Diğer araçlar") or hasContentDescription("More tools")
        val palmLock = hasText("Dokunma kilidi") or hasText("Touch lock")
        compose.onNode(more).performClick()
        if (compose.onAllNodes(palmLock and isSelected()).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(palmLock).performClick()
        }
        compose.onNode(more).performClick()

        val shapes = compose.onNode(hasContentDescription("Şekiller") or hasContentDescription("Shapes"))
        val fill = compose.onNode(hasText("Kapalı alanı doldur") or hasText("Fill closed area"))
        val ink = compose.onNodeWithTag("reader-ink")
        compose.onNode(hasContentDescription("Doldur") or hasContentDescription("Fill")).assertDoesNotExist()
        shapes.performScrollTo().performClick()
        compose.onNode(hasContentDescription("Dikdörtgen") or hasContentDescription("Rectangle")).performClick()
        ink.performTouchInput {
            swipe(Offset(width * .35f, height * .38f), Offset(width * .63f, height * .63f))
        }
        fun centerPixel() = ink.captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }
        val empty = centerPixel()

        shapes.performScrollTo().performClick()
        fill.performScrollTo().performClick()
        fill.assertDoesNotExist()
        val fillMode = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Fill") or
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Doldur")
        shapes.assert(isSelected() and fillMode)
        compose.onNode(hasText("Doldurmak için kapalı alanın içine dokun") or
            hasText("Tap inside a closed area to fill it")).assertIsDisplayed()
        ink.performTouchInput { click(Offset(width * .27f, height * .32f)) }
        val miss = compose.onNode(hasText("Doldurulacak kapalı şekil bulunamadı") or
            hasText("No closed shape found here to fill"))
        miss.assertIsDisplayed()
        ink.performTouchInput { click(center) }
        miss.assertDoesNotExist()
        assertNotEquals(empty, centerPixel())
        shapes.performScrollTo().performClick()
        fill.performScrollTo().assertIsDisplayed()
    }

    @Test fun anotherPdfCanTurnAndReturnWithoutMovingThePrimaryDocument() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val second = pdfFixture(context, "comparison-")
        try {
            val book = runBlocking { LibraryRepository.get(context).openFile(bookUri(context, second), "application/pdf") }
            withPdf {
                compose.onNodeWithTag("reader-zone-4").performClick()
                compose.onNode(hasText("Yan yana") or hasText("Side by side")).performClick()
                compose.onNode(hasText("Başka bir kitap") or hasText("Another book")).performClick()
                compose.onNodeWithTag("comparison-catalog").performScrollToNode(hasText(book.title))
                compose.onNode(hasText(book.title)).performClick()
                waitForPage("comparison-page-1")
                nextComparisonPage()
                waitForPage("comparison-page-2")
                // The comparison pane returns to its own earlier page with the button in its header.
                compose.onNode(hasText("Önceki konuma dön") or hasText("Previous position")).performClick()
                waitForPage("comparison-page-1")
                compose.onNodeWithTag("rendered-page-1").assertIsDisplayed()
            }
        } finally {
            second.delete()
        }
    }

    /** The pen is no longer a menu entry: the folded button on the page's edge opens its bar. */
    private fun openPen() {
        compose.onNode(hasContentDescription("Kalem araç çubuğu") or hasContentDescription("Stylus toolbar")).performClick()
        compose.onNode(hasContentDescription("El yazısı") or hasContentDescription("Handwriting")).performScrollTo().performClick()
    }

    /** The pane's page count arrives after its first page is drawn; until then Next is disabled and a click is lost. */
    private fun nextComparisonPage() {
        val next = hasContentDescription("Karşılaştırma sonraki sayfa") or hasContentDescription("Next comparison page")
        compose.waitUntil(5_000) {
            compose.onAllNodes(next and androidx.compose.ui.test.isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(next).performClick()
    }

    /** Done puts the pen away; the tool bar it was picked from stays until its button folds it. */
    private fun closePen() {
        compose.onNode(hasContentDescription("Bitti") or hasContentDescription("Done")).performClick()
        compose.onNode(hasContentDescription("Kalem araç çubuğu") or hasContentDescription("Stylus toolbar")).performClick()
        compose.onNodeWithTag("reader-quick-bar").assertDoesNotExist()
    }

    private fun withPdf(action: (ActivityScenario<ReadingActivity>) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = pdfFixture(context, "navigation-")
        try {
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(bookUri(context, file), "application/pdf")
                .setClass(context, ReadingActivity::class.java)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use {
                waitForPage("rendered-page-1", timeout = 10_000)
                action(it)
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
