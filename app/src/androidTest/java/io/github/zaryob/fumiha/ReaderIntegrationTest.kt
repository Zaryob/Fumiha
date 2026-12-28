package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.selectText
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.PdfInkMark
import io.github.zaryob.fumiha.pdf.PdfPageTextReader
import io.github.zaryob.fumiha.pdf.pageBox
import io.github.zaryob.fumiha.pdf.wordsUnder

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.CalibreCatalog
import io.github.zaryob.fumiha.data.FoundBook
import io.github.zaryob.fumiha.data.Folder
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.LocalDictionary
import io.github.zaryob.fumiha.data.ScannedSource
import io.github.zaryob.fumiha.data.Source
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.StudyNoteEntry
import io.github.zaryob.fumiha.data.calibreRoot
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.state.DemoStroke
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

@RunWith(AndroidJUnit4::class)
class ReaderIntegrationTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun starDictImportsCompressedIndexDataAndSynonyms() = runBlocking {
        val root = context.cacheDir.resolve("stardict-test-${UUID.randomUUID()}").apply { mkdirs() }
        val database = "${root.name}.db"
        try {
            val definitions = listOf(
                "kara bulut" to "<i>Koyu renkli bulut.</i>".toByteArray(),
                "yağmur" to "<p>Bir <b>yağış</b> türü.</p>".toByteArray(),
            )
            val index = ByteArrayOutputStream().also { buffer ->
                DataOutputStream(buffer).use { result ->
                    var offset = 0
                    for ((word, definition) in definitions) {
                        result.write(word.toByteArray())
                        result.writeByte(0)
                        result.writeInt(offset)
                        result.writeInt(definition.size)
                        offset += definition.size
                    }
                }
            }.toByteArray()
            val info = root.resolve("weather.ifo").apply {
                writeText("StarDict's dict ifo file\nversion=2.4.2\nbookname=Hava\nwordcount=${definitions.size}\n" +
                    "idxfilesize=${index.size}\nsynwordcount=1\nsametypesequence=h\n")
            }
            val words = root.resolve("weather.idx.gz").apply { GZIPOutputStream(outputStream()).use { it.write(index) } }
            val data = root.resolve("weather.dict.dz").apply {
                GZIPOutputStream(outputStream()).use { output ->
                    for ((_, definition) in definitions) output.write(definition)
                }
            }
            val synonyms = root.resolve("weather.syn").apply {
                DataOutputStream(outputStream()).use { result ->
                    result.write("rain".toByteArray())
                    result.writeByte(0)
                    result.writeInt(1)
                }
            }
            LocalDictionary(context, database).use { dictionary ->
                val files = listOf(info, words, data, synonyms)
                val inputs = files.map(Uri::fromFile)
                val progress = mutableListOf<Int>()
                val id = dictionary.importFrom(inputs) { progress.add(it) }
                assertEquals(listOf(50), progress)
                assertEquals("Hava", dictionary.sources().single().name)
                assertEquals(id, dictionary.importFrom(listOf(Uri.fromFile(info))))
                assertEquals("Bir yağış türü.", dictionary.definition("YAĞMUR", id))
                assertEquals("Bir yağış türü.", dictionary.definition("rain", id))
                assertEquals("Koyu renkli bulut.", dictionary.definition("Kara bulut.", id))

                val archive = root.resolve("weather.zip")
                ZipOutputStream(archive.outputStream()).use { zip ->
                    for (file in files) {
                        zip.putNextEntry(ZipEntry("nested/${file.name}"))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                val archiveInputs = listOf(Uri.fromFile(archive))
                val archived = dictionary.importFrom(archiveInputs)
                assertEquals("Bir yağış türü.", dictionary.definition("rain", archived))
                assertEquals(archived, dictionary.importFrom(archiveInputs))
                data.writeBytes(byteArrayOf(1, 2, 3))
                assertTrue(runCatching { dictionary.importFrom(inputs) }.isFailure)
                assertEquals("Bir yağış türü.", dictionary.definition("rain", id))
            }
        } finally {
            context.deleteDatabase(database)
            root.deleteRecursively()
        }
    }

    @Test fun dictionaryUpgradePreservesImportedPlainText() {
        val name = "dictionary-v2-${UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                db.execSQL("CREATE TABLE dictionaries (id INTEGER PRIMARY KEY, name TEXT NOT NULL, source TEXT UNIQUE)")
                db.execSQL("CREATE TABLE definitions (dictionary INTEGER, term TEXT, definition TEXT, PRIMARY KEY (dictionary, term)) WITHOUT ROWID")
                db.execSQL("INSERT INTO dictionaries VALUES (1, 'Existing dictionary', 'file:///existing.ifo')")
                db.execSQL("INSERT INTO definitions VALUES (1, 'distance', 'A distance < 2 m.')")
                db.version = 2
            }
            LocalDictionary(context, name).use { dictionary ->
                assertEquals(1L, dictionary.sources().single().id)
                assertEquals("A distance < 2 m.", dictionary.definition("Distance?", 1L))
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun gcideImportsFromTarXzWithContinuationDefinitions() = runBlocking {
        val database = "gcide-test-${UUID.randomUUID()}.db"
        val archive = java.io.File.createTempFile("gcide-test-", ".tar.xz", context.cacheDir)
        try {
            val volume = """
                <p><ent>Penguin</ent><br/
                <hw>Pen"guin</hw> <def>A flightless
                <it>seabird</it>.</def></p>
                <p><def>A West Indian fruit.</def></p>
                <p><ent>Pencil</ent><def>A tool for writing.</def></p>
            """.trimIndent().toByteArray()
            // The lightest preset: the usual one asks for more memory than a test device with a
            // 16 MB heap has left, and the test is about reading the archive, not packing it.
            TarArchiveOutputStream(XZOutputStream(archive.outputStream(), LZMA2Options(0))).use { tar ->
                tar.putArchiveEntry(TarArchiveEntry("gcide/CIDE.P").apply { size = volume.size.toLong() })
                tar.write(volume)
                tar.closeArchiveEntry()
            }
            LocalDictionary(context, database).use { dictionary ->
                val id = dictionary.importFrom(listOf(Uri.fromFile(archive)))
                assertEquals("GCIDE", dictionary.sources().single().name)
                assertEquals("A flightless seabird.\nA West Indian fruit.", dictionary.definition("penguin", id))
                assertEquals("A tool for writing.", dictionary.definition("pencil", id))
            }
        } finally {
            context.deleteDatabase(database)
            archive.delete()
        }
    }

    @Test fun savesOneStudyEntryAndOnlyClearsTheSubmittedDraft() {
        val name = "study-regression-${UUID.randomUUID()}.db"
        try {
            LibraryDatabase(context, name).use { database ->
                val key = "regression:pdf"
                val source = Source("regression:root", "Regression")
                val book = Book(key, "check.pdf", BookFormat.PDF, "Check", "", 1, 0, 0, 0)
                val folder = Folder(source.uri, "root", null, "Regression")
                database.replaceSource(source, ScannedSource(listOf(folder),
                    listOf(FoundBook(book, BookLocation(source.uri, folder.id, "content://example/check.pdf")))), 1)
                val notebook = database.ensureDefaultStudyNotebook("Notebook", 1)
                val entry = StudyNoteEntry("entry-test", notebook.id, "text", body = "Draft", bookId = key, createdAt = 1)
                database.saveReaderAttachment(key, "notebook", "text", "Draft")
                database.addStudyEntry(entry, "Draft")
                assertEquals(1, database.studyEntries(notebook.id).size)
                assertNull(database.readerAttachments(key, "notebook")["text"])
                database.saveReaderAttachment(key, "notebook", "text", "New edits")
                database.addStudyEntry(entry, "Draft")
                assertEquals("New edits", database.readerAttachments(key, "notebook")["text"])

                database.saveReadingPosition(key, "1", 99)
                assertEquals(99, database.snapshot().books.single().progress)
                database.updateBook(key, android.content.ContentValues().apply { put("progress", 100) })
                database.saveReadingPosition(key, "1", 99)
                assertEquals(100, database.snapshot().books.single().progress)
                assertEquals("1", database.readingPosition(key))
                // The library is given the place itself, not only how far it is.
                database.saveReadingPosition(key, "pdf2:4:page:fit:100:0:0:0", 1)
                assertEquals("pdf2:4:page:fit:100:0:0:0", database.snapshot().books.single().position)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun penMarksReadOnlyCoveredWordsInEmbeddedAndScannedPdf() = runBlocking(Dispatchers.IO) {
        val folder = context.filesDir.resolve("opened-books/ink-test-${UUID.randomUUID()}").apply { mkdirs() }
        val pdfFile = folder.resolve("sample.pdf")
        val ocrCache = context.cacheDir.resolve(folder.name)
        try {
            val raster = android.graphics.Bitmap.createBitmap(600, 800, android.graphics.Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 35f }
            android.graphics.Canvas(raster).apply {
                drawColor(Color.WHITE)
                drawText("ALPHA", 40f, 105f, paint)
                drawText("BRAVO", 202f, 105f, paint)
                drawText("CHARLIE", 375f, 105f, paint)
            }
            val document = AndroidPdfDocument()
            try {
                for (number in 1..2) {
                    val page = document.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, number).create())
                    page.canvas.drawColor(Color.WHITE)
                    if (number == 1) {
                        page.canvas.drawText("ALPHA", 40f, 105f, paint)
                        page.canvas.drawText("BRAVO", 202f, 105f, paint)
                        page.canvas.drawText("CHARLIE", 375f, 105f, paint)
                    } else {
                        page.canvas.drawBitmap(raster, 0f, 0f, null)
                    }
                    document.finishPage(page)
                }
                pdfFile.outputStream().use(document::writeTo)
            } finally {
                document.close()
            }
            val comicFile = folder.resolve("sample.cbz")
            java.util.zip.ZipOutputStream(comicFile.outputStream()).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("01.png"))
                raster.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, zip)
                zip.closeEntry()
            }
            raster.recycle()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", pdfFile)
            val book = Book(uri.toString(), pdfFile.name, BookFormat.PDF, "Ink", "", 2, pdfFile.length(),
                pdfFile.lastModified(), 0)
            val highlight = PdfInkMark(DemoStroke(12f, "#E4C680", "334,149 505,149", "marker", 20f), 600f, 800f)
            val underline = PdfInkMark(DemoStroke(2f, "#000", "334,184 505,184", "underline", 4f), 600f, 800f)
            openPdfDocument(context, uri).use { pdf ->
                if (android.os.Build.VERSION.SDK_INT >= 35) {
                    val native = pdf.search("BRAVO").single().boxes.single().pageBox()
                    assertTrue("Native bounds $native should intersect the pen mark", highlight.covers(native))
                    assertEquals(listOf("BRAVO"), pdf.wordsUnder(1, highlight).map { it.text })
                    assertEquals("BRAVO", pdf.wordAt(1, android.graphics.Point(255, 90))?.text)
                    assertEquals(listOf("BRAVO"), pdf.wordsUnder(1, underline).map { it.text })
                    assertTrue(pdf.wordsUnder(2, highlight).isEmpty())
                }
                val reader = PdfPageTextReader(context, ocrCache)
                assertEquals(listOf("BRAVO"), reader.readInkOcr(book, pdf, 2).wordsUnder(highlight).map { it.text })
                assertEquals(listOf("BRAVO"), reader.readInkOcr(book, pdf, 2).wordsUnder(underline).map { it.text })
                assertEquals("BRAVO", reader.cachedPage(book, pdf, 2)?.selectText(
                    2, android.graphics.Point(255, 90), android.graphics.Point(255, 90),
                )?.text)
            }
            ComicDocument.openFile(comicFile, deleteOnClose = false).use { comic ->
                val reader = PdfPageTextReader(context, ocrCache)
                assertEquals(listOf("BRAVO"), reader.readInkOcr(book, comic, 1).wordsUnder(highlight).map { it.text })
            }
        } finally {
            ocrCache.deleteRecursively()
            folder.deleteRecursively()
        }
    }

    @Test fun calibreBrowsesAndDownloadsThroughDigestProtectedOpds() = runBlocking(Dispatchers.IO) {
        val requests = mutableListOf<String>()
        val name = "OPDS test ${UUID.randomUUID()}"
        val pdf = ByteArrayOutputStream().also { out ->
            val document = AndroidPdfDocument()
            try {
                val page = document.startPage(AndroidPdfDocument.PageInfo.Builder(300, 400, 1).create())
                document.finishPage(page)
                document.writeTo(out)
            } finally {
                document.close()
            }
        }.toByteArray()
        ServerSocket(0, 10, InetAddress.getByName("127.0.0.1")).use { server ->
            val serverThread = thread(isDaemon = true, name = "test-opds") {
                while (!server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    socket.use {
                        val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        val path = input.readLine()?.split(' ')?.getOrNull(1) ?: return@use
                        val headers = generateSequence(input::readLine).takeWhile(String::isNotBlank).toList()
                        val auth = headers.firstOrNull { line -> line.startsWith("Authorization:", ignoreCase = true) }
                        val output = socket.getOutputStream()
                        if (auth == null) {
                            output.write(("HTTP/1.1 401 Unauthorized\r\n" +
                                "WWW-Authenticate: Digest realm=\"calibre\", nonce=\"testnonce\", algorithm=\"MD5\", qop=\"auth\"\r\n" +
                                "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray())
                        } else {
                            val fields = Regex("([a-z]+)=\\\"?([^,\\\"]+)\\\"?").findAll(auth.substringAfter("Digest "))
                                .associate { it.groupValues[1] to it.groupValues[2] }
                            fun md5(value: String) = java.security.MessageDigest.getInstance("MD5")
                                .digest(value.toByteArray()).joinToString("") { b -> "%02x".format(Locale.ROOT, b.toInt() and 255) }
                            val ha1 = md5("reader:calibre:pass")
                            val ha2 = md5("GET:$path")
                            val expected = md5("$ha1:testnonce:00000001:${fields["cnonce"]}:auth:$ha2")
                            if (fields["response"] != expected || fields["uri"] != path) {
                                output.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                return@use
                            }
                            synchronized(requests) { requests.add(path) }
                            val book = path == "/files/test.pdf"
                            val body = when {
                                book -> pdf
                                path == "/opds" -> feed("Calibre", """
                                    <link rel="search" href="/books?q={searchTerms}" />
                                    <entry><title>All books</title><link type="application/atom+xml;type=feed" href="/books" /></entry>
                                    <entry><title>External</title><link type="application/atom+xml" href="https://example.invalid/opds" /></entry>
                                """)
                                else -> feed("All books", """
                                    <link rel="next" href="?offset=2" />
                                    <entry><title>$name</title><author><name>Fumiha</name></author>
                                      <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/files/test.pdf" />
                                    </entry>
                                """)
                            }
                            val type = if (book) "application/pdf" else "application/atom+xml"
                            output.write(("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray())
                            output.write(body)
                        }
                    }
                }
            }
            val client = CalibreCatalog(calibreRoot("http://127.0.0.1:${server.localPort}"), "reader", "pass")
            val start = client.feed(client.root)
            assertEquals(1, start.entries.size)
            assertTrue(client.search(start, "a b")!!.rawQuery.endsWith("a+b"))
            val catalog = client.feed(start.entries.single().catalog!!)
            assertEquals("/books", catalog.next!!.path)
            assertEquals("offset=2", catalog.next!!.query)
            val entry = catalog.entries.single()
            val item = entry.downloads.single()
            val library = LibraryRepository.get(context)
            val imported = library.importCalibreBook(entry, item) { client.download(item, it) }
            try {
                assertEquals(name, imported.title)
                assertEquals("Fumiha", imported.author)
                val source = bookUri(context, imported, null, null)
                assertNotNull(source)
                openPdfDocument(context, source!!).use { assertEquals(1, it.timeline.pages) }
                assertEquals(imported.id, library.importCalibreBook(entry, item) { error("Duplicate download") }.id)
                assertEquals(listOf("/opds", "/books", "/files/test.pdf"), synchronized(requests) { requests.toList() })
            } finally {
                library.hide(setOf(imported.id))
            }
            server.close()
            serverThread.join(1_000)
        }
    }

    private fun feed(title: String, entries: String): ByteArray =
        "<feed xmlns=\"http://www.w3.org/2005/Atom\"><title>$title</title>$entries</feed>".toByteArray()
}
