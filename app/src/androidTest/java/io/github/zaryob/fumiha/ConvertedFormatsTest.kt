package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.FixedPageDocument
import io.github.zaryob.fumiha.pdf.PdfViewport

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.engine.BookFormat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * Opens MOBI, AZW3, FB2 and DjVu books through the reader's engine. Sample books are optional:
 * copy them into the app's private "samples" folder, e.g.
 * `adb shell "cat /data/local/tmp/book.mobi | run-as <package> sh -c 'mkdir -p files/samples; cat > files/samples/book.mobi'"`.
 */
@RunWith(AndroidJUnit4::class)
class ConvertedFormatsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val files = TemporaryFolder(context.cacheDir)

    private val engine = AndroidDocumentEngine(context) { uri ->
        files.newFile().also { out -> context.contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use(input::copyTo) } }
    }

    @Test fun fb2OpensAsAnEpubWithChaptersSearchAndSpeech() = runBlocking {
        val fb2 = files.newFile("roman.fb2")
        fb2.writeText(
            """<?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
            <description><title-info><author><first-name>Ahmet</first-name><last-name>Hamdi</last-name></author>
            <book-title>Saatleri Ayarlama Enstitüsü</book-title><lang>tr</lang></title-info></description>
            <body><section><title><p>Birinci Kısım</p></title><p>Büyüklerimiz hakikaten enteresan adamlardı<a l:href="#n1" type="note">1</a>.</p></section>
            <section><title><p>İkinci Kısım</p></title><p>Saatçi Nuri Efendi.</p></section></body>
            <body name="notes"><section id="n1"><p>Dipnot.</p></section></body></FictionBook>""",
        )
        engine.open(AndroidBookSource(Uri.fromFile(fb2), null), BookFormat.FB2).use { document ->
            assertTrue("FB2 is read by the EPUB engine", document is EpubDocument)
            val epub = document as EpubDocument
            assertTrue(epub.positions.isNotEmpty())
            assertTrue("chapters ${epub.mapChapters}", epub.mapChapters.map { it.first }.containsAll(listOf("Birinci Kısım", "İkinci Kısım")))
            assertTrue(epub.search("Nuri").isNotEmpty())
            assertTrue(epub.speechIterator() != null)
        }
    }

    /** An iPhone cuts the same book into other chapters and names them its own way. */
    @Test fun aPlaceKeptOnAnIPhoneIsFoundByItsWords() = runBlocking {
        val fb2 = files.newFile("isaretli.fb2")
        val sections = (1..12).joinToString("") { part ->
            "<section><title><p>Kısım $part</p></title>" +
                (1..20).joinToString("") { "<p>Kısım $part, satır $it: deniz fenere vuruyordu.</p>" } + "</section>"
        }
        fb2.writeText("""<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
            <description><title-info><book-title>Fener</book-title><lang>tr</lang></title-info></description><body>$sections</body></FictionBook>""")
        fun place(file: String, share: Double, words: String = "", before: String = "") = org.json.JSONObject()
            .put("href", file).put("type", "application/xhtml+xml")
            .put("locations", org.json.JSONObject().put("progression", 0.2).put("position", 900).put("totalProgression", share))
            .apply { if (words.isNotEmpty()) put("text", org.json.JSONObject().put("highlight", words).put("before", before)) }.toString()
        engine.open(AndroidBookSource(Uri.fromFile(fb2), null), BookFormat.FB2).use { document ->
            val epub = document as EpubDocument
            val mark = place("fumiha/part3", 0.7, "deniz fenere vuruyordu", "Kısım 9, satır 4: ")
            val left = place("fumiha/part3", 0.5)
            epub.learn(listOf(mark, left, null, epub.positions.first().toJSON().toString()))
            val found = checkNotNull(epub.restore(mark))
            assertTrue("${found.href}", found.href in epub.positions.map { it.href })
            val ninth = checkNotNull(epub.mapChapters.firstOrNull { it.first == "Kısım 9" }).second
            org.junit.Assert.assertEquals(ninth.href, found.href)
            org.junit.Assert.assertEquals("deniz fenere vuruyordu", found.text.highlight)
            org.junit.Assert.assertEquals(epub.foreignPosition(mark), found.locations.position)
            org.junit.Assert.assertEquals(50, epub.progress(checkNotNull(epub.restore(left))))
        }
    }

    @Test fun downloadedSamplesOpen() = runBlocking {
        val samples = listOf(File(context.filesDir, "samples"), File(context.getExternalFilesDir(null), "samples"))
            .flatMap { it.listFiles().orEmpty().toList() }
            .mapNotNull { file -> BookFormat.detect(file.name, "")?.let { file to it } }
        assumeTrue("no samples pushed", samples.isNotEmpty())
        for ((file, format) in samples.sortedBy { it.first.name }) {
            val started = System.nanoTime()
            engine.open(AndroidBookSource(Uri.fromFile(file), null), format).use { document ->
                val millis = (System.nanoTime() - started) / 1_000_000
                when (document) {
                    is EpubDocument -> {
                        val hits = document.search(SEARCH)
                        println("SAMPLE ${file.name}: epub positions=${document.positions.size} toc=${document.mapChapters.size} " +
                            "hits=${hits.size} title='${document.publication.metadata.title}' ${millis}ms")
                        assertTrue(file.name, document.positions.size > 10)
                        assertTrue(file.name, document.mapChapters.size > 3)
                        assertTrue(file.name, hits.isNotEmpty())
                        assertTrue(file.name, document.speechIterator() != null)
                    }
                    is FixedPageDocument -> {
                        val frame = document.render(PdfViewport(1, 1080, 1440, "fit", 1f, 0, 0))
                        println("SAMPLE ${file.name}: fixed pages=${document.timeline.pages} chapters=${document.timeline.chapters.size} " +
                            "frame=${frame?.bitmap?.width}x${frame?.bitmap?.height} ${millis}ms")
                        assertTrue(file.name, document.timeline.pages > 0)
                        assertTrue(file.name, frame != null)
                        if (document is DjvuDocument) {
                            val page = (document.timeline.pages / 2).coerceAtLeast(1)
                            val renderStarted = System.nanoTime()
                            document.render(PdfViewport(page, 1080, 1440, "fit", 1f, 0, 0))
                            val hits = document.search("Rabbit")
                            println("SAMPLE ${file.name}: page $page rendered in ${(System.nanoTime() - renderStarted) / 1_000_000}ms " +
                                "(with search), hits=${hits.size} first=${hits.firstOrNull()?.let { "p${it.page} '${it.text}' boxes=${it.boxes.size}" }}")
                            if (document.pageText(page).isNotBlank()) assertTrue(file.name, hits.isNotEmpty())
                        }
                    }
                    else -> throw AssertionError("${file.name} opened as ${document::class.simpleName}")
                }
            }
        }
    }

    private companion object {
        const val SEARCH = "the"
    }
}
