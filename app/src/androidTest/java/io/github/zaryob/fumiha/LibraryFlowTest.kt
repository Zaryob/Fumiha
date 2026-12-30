package io.github.zaryob.fumiha

import android.content.Context
import android.provider.DocumentsContract
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.LibrarySnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class LibraryFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private val device get() = UiDevice.getInstance(instrumentation)
    private val repository get() = LibraryRepository.get(context)
    private val pdfTitle = "A Field Guide to Rain"
    private val epubTitle = "An Evening Atlas"

    /**
     * These walk through the library with the books scripts/make-fixtures.py makes, on a device the
     * screenshot script prepares; elsewhere the books are not there to be found.
     */
    @Before fun preparedByTheScreenshotScript() {
        assumeTrue("Run through scripts/capture-screens.sh", InstrumentationRegistry.getArguments().getString("capture") == "true")
    }

    @Test fun libraryWorkflow() {
        waitFor("Your library is empty")
        capture("01-empty")

        click("Add folder")
        pickFolder("FumihaFixtures")
        waitFor("9 books")
        assertEquals(9, repository.library.value.books.size)
        assertEquals("Lina Stone", repository.library.value.books.first { it.title == epubTitle }.author)
        assertEquals(1, repository.library.value.books.first { it.title == pdfTitle }.pages)
        assertTrue(repository.library.value.books.any { it.filename.length > 100 })
        assertTrue(repository.library.value.books.none { it.filename == "ignore.bin" })
        assertCovers(listOf(pdfTitle, epubTitle, "Coastal Notes", "Garland of Moss", "Under a Low Sky"))
        dismissMessage()
        capture("02-cover-grid")
        click("List")
        capture("03-list")
        click("Details")
        waitFor("$pdfTitle.pdf")
        capture("28-details")
        click("Covers")
        icon("Add to favorites: $pdfTitle")
        waitForState { books.first { it.title == pdfTitle }.favorite }
        icon("Remove from favorites: $pdfTitle")
        waitForState { !books.first { it.title == pdfTitle }.favorite }

        click("Format")
        capture("04-format-menu")
        click("EPUB")
        waitFor("4 books")
        assertTrue(ui.onAllNodesWithText(pdfTitle).fetchSemanticsNodes().isEmpty())
        click("EPUB")
        click("All formats")
        click("Sort")
        capture("05-sort-menu")
        click("Author A–Z")
        waitFor("Lina Stone")
        click("Sort")
        click("Title A–Z")

        icon("Search library")
        ui.onNodeWithText("Title, author, or filename").performTextInput("iris coastal")
        waitFor("Coastal Notes")
        waitFor("1 book")
        ui.onNodeWithText("Title, author, or filename").performImeAction()
        waitFor("1 book")
        capture("06-search")
        icon("Go back")

        click("Folders")
        waitFor("FumihaFixtures")
        capture("07-directory-roots")
        click("FumihaFixtures")
        waitFor("Field notes")
        capture("08-directory-folder")
        click("Field notes")
        waitFor("3 books")
        click("FumihaFixtures")
        waitFor("Field notes")
        click("Scan")

        click("Shelves")
        click("New bookshelf")
        capture("09-create-shelf")
        ui.onNodeWithText("Bookshelf name").performTextInput("Field studies")
        click("Save")
        waitFor("Field studies")
        click("New bookshelf")
        ui.onNodeWithText("Bookshelf name").performTextInput("field studies")
        click("Save")
        waitFor("A bookshelf with this name already exists.")
        icon("Close dialog")
        icon("Options for Field studies")
        click("Rename bookshelf")
        capture("10-rename-shelf")
        ui.onNodeWithText("Bookshelf name").performTextClearance()
        ui.onNodeWithText("Bookshelf name").performTextInput("Research")
        click("Save")
        waitFor("Research")
        capture("11-shelf-grid")

        tab("Library")
        bookMenu(pdfTitle)
        capture("12-book-menu")
        click("Book information")
        waitFor("Pages")
        capture("13-book-information")
        icon("Close dialog")

        bookMenu(pdfTitle)
        click("Add to favorites")
        waitForState { books.first { it.title == pdfTitle }.favorite }
        click("Favorites")
        waitFor(pdfTitle)
        capture("14-favorites")
        bookMenu(pdfTitle)
        click("Add to bookshelf")
        capture("15-move-to-shelf")
        click("Research")
        waitForState { books.first { it.title == pdfTitle }.shelfIds == setOf(shelves.single().id) }

        tab("Library")
        click("Select books")
        click(epubTitle)
        click("Coastal Notes")
        waitFor("2 selected")
        capture("29-selection")
        click("Add to bookshelf")
        click("Research")
        waitForState { books.count { it.shelfIds == setOf(shelves.single().id) } == 3 }
        click("Shelves")
        waitFor("Research")
        click("Research")
        waitFor(pdfTitle)
        bookMenu(pdfTitle)
        click("Set reading progress")
        capture("16-set-progress")
        ui.onNodeWithText("Percent read").performTextInput("42")
        click("Save")
        waitFor("42%")
        capture("17-shelf-contents")
        icon("Bookshelf options")
        click("Delete bookshelf")
        capture("18-delete-shelf")
        click("Delete bookshelf")
        waitFor("No bookshelves")
        waitForState { shelves.isEmpty() && books.first { it.title == pdfTitle }.shelfIds.isEmpty() }

        tab("Library")
        bookMenu(pdfTitle)
        click("Share file")
        openInReader("PDF", sharing = true)
        assertEquals(null, repository.library.value.books.first { it.title == pdfTitle }.opened)
        bookMenu(pdfTitle)
        click("Open with…")
        waitForReaderChooser()
        capture("20-reader-chooser")
        device.pressBack()
        waitFor(pdfTitle)
        assertEquals(null, repository.library.value.books.first { it.title == pdfTitle }.opened)
        bookMenu(pdfTitle)
        click("Open file")
        openInReader("PDF")
        waitForState { books.first { it.title == pdfTitle }.opened != null }

        click("Settings")
        click("Use Android’s reader chooser")
        capture("19-settings")
        icon("Go back")
        bookMenu(epubTitle)
        click("Open file")
        openInReader("EPUB")
        waitForState { books.first { it.title == epubTitle }.opened != null }
        waitFor("Recently opened")
        capture("21-recent-strip")
        click("Recent")
        waitFor("2 books")
        capture("22-recent")
        bookMenu(pdfTitle)
        click("Remove from recent")
        click("Remove from recent")
        waitFor("1 book")
        waitForState {
            books.first { it.title == pdfTitle }.let { it.opened == null && it.progress == 42 }
        }
        click("Clear history")
        capture("30-clear-history")
        click("Clear history")
        waitFor("No recent books")
        waitForState { books.none { it.opened != null } }
        tab("Library")
        bookMenu(epubTitle)
        click("Open file")
        openInReader("EPUB")
        waitForState { books.first { it.title == epubTitle }.opened != null }

        tab("Library")
        bookMenu(pdfTitle)
        click("Remove")
        capture("23-remove-book")
        click("Remove book")
        waitFor("8 books")
        click("Settings")
        click("Refresh folders")
        waitFor("Library refreshed.")
        waitForState { books.size == 8 }
        click("Restore hidden books")
        waitFor("Hidden books restored.")
        waitForState { books.size == 9 }
        dismissMessage()
        icon("Go back")
        click("Add folder")
        pickFolder("Field notes", parent = "FumihaFixtures")
        waitForState { sources.size == 2 && books.size == 9 && books.count { it.locations.size == 2 } == 3 }
        click("Settings")
        icon("Disconnect Field notes")
        capture("24-disconnect-folder")
        click("Disconnect")
        waitFor("Folder disconnected.")
        waitForState { sources.size == 1 && books.size == 9 && books.all { it.locations.size == 1 } }
        dismissMessage()
        icon("Go back")
        click("Add folder")
        pickFolder("FumihaLarge")
        waitFor("65 books")
        dismissMessage()
        icon("Next page")
        waitFor("2 / 5")
        assertCovers((7..21).map { "Working Papers ${it.toString().padStart(2, '0')}" })
        capture("25-large-library")
        icon("Previous page")
        waitFor("1 / 5")

        click("Select books")
        click("Botany of Quiet Places")
        icon("Next page")
        waitFor("2 / 5")
        click("Working Papers 07")
        waitFor("2 selected")
        click("Remove")
        capture("31-bulk-remove")
        click("Remove books")
        waitFor("63 books")
        click("Settings")
        click("Restore hidden books")
        waitFor("Hidden books restored.")
        dismissMessage()
        icon("Go back")
        waitFor("65 books")

        val stored = LibraryDatabase(context).use { it.snapshot() }
        assertEquals(65, stored.books.size)
        assertTrue(stored.books.first { it.title == pdfTitle }.favorite)
        assertEquals(42, stored.books.first { it.title == pdfTitle }.progress)
        assertTrue(stored.books.first { it.title == epubTitle }.opened != null)
        assertEquals(2, context.contentResolver.persistedUriPermissions.count { it.isReadPermission })
        val uri = android.net.Uri.parse(stored.books.first { it.title == pdfTitle }.locations.single().uri)
        assertEquals("primary:Documents/FumihaFixtures/A Field Guide to Rain.pdf", DocumentsContract.getDocumentId(uri))
        assertEquals("%PDF", context.contentResolver.openInputStream(uri)?.use { String(it.readNBytes(4)) })
        ui.activityRule.scenario.recreate()
        waitFor("65 books")
    }

    @Test fun compactPortrait() {
        waitFor("65 books")
        icon("Library settings")
        waitFor("Scanning folders")
        capture("27-compact-settings")
        icon("Go back")
        capture("26-compact-grid")
    }

    private fun pickFolder(name: String, parent: String? = null) {
        val folder = By.res("android:id/title").text(name)
        val documents = By.res(Pattern.compile(".*:id/breadcrumb_text")).text("Documents")
        val root = By.res("android:id/title").text("Documents")
        var target = device.wait(Until.findObject(folder), 2_000)
        if (target == null) {
            val breadcrumb = device.findObject(documents)
            if (breadcrumb != null) breadcrumb.click()
            else device.wait(Until.findObject(root), 5_000)?.click()
            if (parent != null) {
                val parentSelector = By.res("android:id/title").text(parent)
                checkNotNull(device.wait(Until.findObject(parentSelector), 5_000)) { "Missing $parent" }.click()
            }
            target = device.wait(Until.findObject(folder), 8_000)
        }
        checkNotNull(target) { "Missing $name in Android DocumentsUI" }.click()
        val useFolder = By.res("android:id/button1").text(Pattern.compile("(?i)use this folder"))
        checkNotNull(device.wait(Until.findObject(useFolder), 6_000)) { "Missing Use this folder" }.click()
        val allow = By.res("android:id/button1").text(Pattern.compile("(?i)allow"))
        checkNotNull(device.wait(Until.findObject(allow), 6_000)) { "Missing Android folder permission prompt" }.click()
    }

    private fun waitForReaderChooser() {
        val option = By.text("Fumiha Test Reader")
        assertTrue("Reader chooser did not appear", device.wait(Until.hasObject(option), 10_000))
    }

    private fun openInReader(type: String, sharing: Boolean = false) {
        val reader = By.text("${if (sharing) "Share" else "Reader"} received $type")
        if (!device.wait(Until.hasObject(reader), 2_000)) {
            waitForReaderChooser()
            device.findObject(By.text("Fumiha Test Reader")).click()
            device.wait(Until.findObject(By.text(Pattern.compile("(?i)just once"))), 1_000)?.click()
        }
        assertTrue("External reader could not read the $type URI", device.wait(Until.hasObject(reader), 10_000))
        device.pressBack()
        waitFor("Sort")
    }

    private fun bookMenu(title: String) {
        val item = ui.onNode(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        item.performTouchInput { longClick() }
    }

    private fun tab(text: String) = click(text)
    private fun click(text: String) {
        val label = SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString(text)))
        val clickable = label and hasClickAction()
        val insideDialog = ui.onAllNodes(clickable and hasAnyAncestor(isDialog()))
        val buttons = ui.onAllNodes(clickable)
        val target = when {
            insideDialog.fetchSemanticsNodes().isNotEmpty() -> insideDialog
            buttons.fetchSemanticsNodes().isNotEmpty() -> buttons
            else -> ui.onAllNodes(hasText(text) and hasClickAction())
        }
        target.onFirst().assertIsEnabled().performClick()
    }
    private fun icon(description: String) = ui.onNodeWithContentDescription(description).assertIsEnabled().performClick()
    private fun waitFor(text: String) {
        ui.waitUntil(18_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun assertCovers(titles: List<String>) = runBlocking {
        val books = repository.library.value.books.associateBy { it.title }
        for (title in titles) {
            assertTrue("Missing cover for $title", repository.cover(books.getValue(title)) != null)
        }
    }

    private fun waitForState(predicate: LibrarySnapshot.() -> Boolean) {
        ui.waitUntil(18_000) { predicate(repository.library.value) }
    }

    private fun dismissMessage() {
        if (ui.onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription, listOf("Dismiss message")))
                .fetchSemanticsNodes().isNotEmpty()) {
            icon("Dismiss message")
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        ui.waitForIdle()
        device.waitForIdle()
        val folder = requireNotNull(context.getExternalFilesDir("screenshots"))
        assertTrue(device.takeScreenshot(File(folder, "$name.png")))
    }
}
