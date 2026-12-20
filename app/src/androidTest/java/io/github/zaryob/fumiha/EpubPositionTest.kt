package io.github.zaryob.fumiha

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class EpubPositionTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun speechTurnsIntoTheNextChapter() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Reading aloud asks for notifications; the dialog would pause the reader and the page would not follow.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!NeuralVoiceStore(context).installed) {
            assumeTrue(runBlocking { OfflineSpeech(context).use { it.prepare(Locale.US, "") } })
        }
        val file = File.createTempFile("speak-", ".epub", context.filesDir.resolve("opened-books").apply { mkdirs() })
        try {
            writeEpub(file, splitFirst = true)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/epub+zip")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                compose.waitUntil(15_000) { model.epubNavigator != null && (model.document as? EpubDocument)?.current != null }
                scenario.onActivity { model.dispatch("tts") }
                compose.waitUntil(15_000) { model.state.s("r.ttsSentence").contains("chapter one") }
                val first = model.state.s("r.ttsSentence")
                check(first.contains("two screens") && "123" !in first) { first }
                compose.waitUntil(15_000) {
                    val position = (model.document as? EpubDocument)?.current
                    position?.href.toString().endsWith("one.xhtml") && (position?.locations?.progression ?: 0.0) > 0.0 &&
                        model.state.s("r.ttsSentence") == first
                }
                compose.waitUntil(15_000) {
                    model.state.s("r.ttsSentence").contains("chapter two") &&
                        (model.document as? EpubDocument)?.current?.href.toString().endsWith("two.xhtml")
                }
                scenario.onActivity { model.dispatch("tts") }
            }
        } finally {
            file.delete()
        }
    }

    @Test fun opensAnEpubLocationByNumber() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = context.filesDir.resolve("opened-books").apply { mkdirs() }
        val file = File.createTempFile("location-", ".epub", directory)
        try {
            writeEpub(file)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/epub+zip")
                .setClass(context, ReadingActivity::class.java)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use {
                val device = UiDevice.getInstance(instrumentation)
                // The menu opens with the book's progress, and the position field in it.
                val button = hasContentDescription("Konum") or hasContentDescription("Position")
                repeat(3) {
                    if (compose.onAllNodes(button).fetchSemanticsNodes().isEmpty()) {
                        device.click(device.displayWidth / 2, device.displayHeight / 2)
                        device.waitForIdle()
                    }
                }
                compose.onAllNodes(button).onFirst().assertIsDisplayed()
                val input = compose.onNode(hasContentDescription("Konum") or hasContentDescription("Position"))
                input.performTextReplacement("2")
                input.performImeAction()
                // The field keeps the position, the count stands beside it, and the half read is told in the device's own way.
                val half = hasText("%50", substring = true) or hasText("50%", substring = true)
                compose.waitUntil(5_000) {
                    compose.onAllNodes(button and hasText("2")).fetchSemanticsNodes().isNotEmpty() &&
                        compose.onAllNodes(hasText("/ 2")).fetchSemanticsNodes().isNotEmpty() &&
                        compose.onAllNodes(half).fetchSemanticsNodes().isNotEmpty()
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun writeEpub(file: File, splitFirst: Boolean = false) = ZipOutputStream(file.outputStream()).use { output ->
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
                    <dc:identifier id="id">urn:fumiha:location</dc:identifier>
                    <dc:title>Position Test</dc:title><dc:language>en</dc:language>
                </metadata>
                <manifest>
                    <item id="one" href="one.xhtml" media-type="application/xhtml+xml"/>
                    <item id="two" href="two.xhtml" media-type="application/xhtml+xml"/>
                </manifest>
                <spine><itemref idref="one"/><itemref idref="two"/></spine>
            </package>
        """.trimIndent())
        for (chapter in listOf("one", "two")) {
            val continuation = if (splitFirst && chapter == "one") {
                """<span role="doc-pagebreak">123</span> <span style="display:block;break-before:column;-webkit-column-break-before:always">continues across two screens without interrupting the voice</span>"""
            } else ""
            add("$chapter.xhtml", """
                <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter $chapter</title></head>
                <body><p>Text in chapter $chapter$continuation.</p></body></html>
            """.trimIndent())
        }
    }
}
