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
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Rule
import org.junit.Test

class EpubPositionTest {
    @get:Rule val compose = createEmptyComposeRule()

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
                val button = hasText("Konuma git") or hasText("Go to position")
                // The menu opens as a strip; the position field lives on its Progress panel.
                val navigate = hasText("İlerleme") or hasText("Progress")
                repeat(3) {
                    if (compose.onAllNodes(button).fetchSemanticsNodes().isEmpty()) {
                        if (compose.onAllNodes(navigate).fetchSemanticsNodes().isNotEmpty()) {
                            compose.onNode(navigate).performClick()
                            compose.waitForIdle()
                        } else {
                            device.click(device.displayWidth / 2, device.displayHeight / 2)
                            device.waitForIdle()
                        }
                    }
                }
                // The panel shows the "Go to position" button and the label of the position field.
                compose.onAllNodes(button).onFirst().assertIsDisplayed()
                val input = compose.onNode(hasContentDescription("Konum") or hasContentDescription("Position"))
                input.performTextReplacement("2")
                input.performImeAction()
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasText("2 / 2")).fetchSemanticsNodes().isNotEmpty() &&
                        compose.onAllNodes(hasText("%50", substring = true)).fetchSemanticsNodes().isNotEmpty()
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun writeEpub(file: File) = ZipOutputStream(file.outputStream()).use { output ->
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
            add("$chapter.xhtml", """
                <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Chapter $chapter</title></head>
                <body><p>Text in chapter $chapter.</p></body></html>
            """.trimIndent())
        }
    }
}
