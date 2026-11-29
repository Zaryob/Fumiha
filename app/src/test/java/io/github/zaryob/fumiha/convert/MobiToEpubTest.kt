package io.github.zaryob.fumiha.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

class MobiToEpubTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun mobi6WithLinksPagebreaksAndTrailingBytesBecomesAValidEpub() {
        val html = "<html><head><guide></guide></head><body>" +
            "<p><a filepos=0000000XXXXX>Chapter two</a></p><h1>One</h1><p width=\"2em\">First &amp; text<img recindex=\"00001\"></p>" +
            "<mbp:pagebreak/><h1>Two</h1><p>Second <b>bold<p>unclosed</p></body></html>"
        val target = html.indexOf("<mbp:pagebreak/>") + "<mbp:pagebreak/>".length
        val text = html.replace("0000000XXXXX", "%010d".format(target))
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        val book = buildMobi6(text.toByteArray(Charsets.UTF_8), title = "Örnek Kitap", author = "Yazar", images = listOf(png))
        val out = temp.newFile("book.epub")
        val summary = MobiToEpub.convert(book, out)
        assertEquals("Örnek Kitap", summary.metadata.title)
        assertEquals(listOf("Yazar"), summary.metadata.authors)
        val report = validateEpub(out)
        assertEquals(2, report.documents)
        assertTrue(report.text.contains("First & text"))
        assertTrue("link to the second part", report.links.any { it.startsWith("part0002.xhtml#filepos$target") })
        assertTrue(report.images >= 1)
        assertTrue("headings become the table of contents", report.navEntries >= 2)
    }

    @Test fun aBookReadFromItsFileConvertsAsFromItsBytes() {
        val count = 12
        val images = List(count) { i ->
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(64 * 1024) { (it * 31 + i).toByte() }
        }
        val html = "<html><body>" + (1..count).joinToString("") { "<p>Resim $it<img recindex=\"%05d\"></p>".format(it) } + "</body></html>"
        val book = buildMobi6(html.toByteArray(Charsets.UTF_8), title = "Resimli", author = "Yazar", images = images)
        val source = temp.newFile("book.mobi").apply { writeBytes(book) }
        val fromFile = temp.newFile("from-file.epub")
        val fromBytes = temp.newFile("from-bytes.epub")
        MobiToEpub.convert(source, fromFile)
        MobiToEpub.convert(book, fromBytes)
        assertEquals(count, validateEpub(fromFile).images)
        fun entries(file: File) = ZipFile(file).use { zip ->
            zip.entries().toList().associate { it.name to zip.getInputStream(it).readBytes().contentHashCode() }
        }
        assertEquals(entries(fromBytes), entries(fromFile))
        // The archive starts with its uncompressed mimetype, as EPUB readers require.
        assertEquals("mimetype", ZipFile(fromFile).use { it.entries().nextElement().name })
    }

    @Test fun downloadedSamplesConvert() {
        val dir = File(System.getenv("FUMIHA_SAMPLES") ?: System.getProperty("fumiha.samples") ?: "")
        val files = dir.listFiles { f -> f.extension.lowercase() in setOf("mobi", "azw3", "azw", "prc") }.orEmpty()
        assumeTrue("no sample MOBI files", files.isNotEmpty())
        for (file in files.sortedBy { it.name }) {
            val out = File(temp.root, file.nameWithoutExtension + ".epub")
            val started = System.nanoTime()
            val summary = MobiToEpub.convert(file.readBytes(), out)
            val millis = (System.nanoTime() - started) / 1_000_000
            val report = validateEpub(out)
            println("${file.name}: kf8=${summary.kf8} parts=${summary.parts} toc=${summary.tocEntries} images=${summary.images} " +
                "title='${summary.metadata.title}' authors=${summary.metadata.authors} lang=${summary.metadata.language} " +
                "chars=${report.text.length} brokenLinks=${report.brokenLinks.size} ${millis}ms")
            report.brokenLinks.take(5).forEach { println("  broken: $it") }
            assertTrue(file.name, report.documents > 0)
            assertTrue(file.name, report.text.length > 1000)
            assertTrue("${file.name} broken links ${report.brokenLinks.take(5)}", report.brokenLinks.size <= report.links.size / 50)
            File(dir, "converted").mkdirs()
            out.copyTo(File(dir, "converted/" + out.name), overwrite = true)
        }
    }

    /** A MOBI 6 file with uncompressed text, trailing multibyte entries and EXTH metadata. */
    private fun buildMobi6(text: ByteArray, title: String, author: String, images: List<ByteArray>): ByteArray {
        val recordSize = 4096
        val textRecords = text.toList().chunked(recordSize).map { chunk ->
            // Multibyte trailing entry (flag bit 0): one extra byte whose low bits say "1 byte".
            chunk.toByteArray() + byteArrayOf(0x00)
        }
        val exth = ByteArrayOutputStream().apply {
            fun be32(v: Int) { write(v ushr 24); write(v ushr 16); write(v ushr 8); write(v) }
            val entries = listOf(100 to author, 503 to title, 524 to "tr").map { (type, value) -> type to value.toByteArray() }
            write("EXTH".toByteArray())
            be32(12 + entries.sumOf { it.second.size + 8 })
            be32(entries.size)
            for ((type, data) in entries) { be32(type); be32(data.size + 8); write(data) }
            while (size() % 4 != 0) write(0)
        }.toByteArray()
        val mobiLength = 0xE8
        val rec0 = ByteArray(16 + mobiLength + exth.size + title.length + 64)
        fun put16(at: Int, v: Int) { rec0[at] = (v ushr 8).toByte(); rec0[at + 1] = v.toByte() }
        fun put32(at: Int, v: Int) { put16(at, v ushr 16); put16(at + 2, v) }
        put16(0, 1); put32(4, text.size); put16(8, textRecords.size); put16(10, recordSize)
        "MOBI".forEachIndexed { i, c -> rec0[16 + i] = c.code.toByte() }
        put32(20, mobiLength); put32(24, 2); put32(28, 65001); put32(36, 6)
        put32(80, 1 + textRecords.size)
        val nameOffset = 16 + mobiLength + exth.size
        put32(84, nameOffset); put32(88, title.toByteArray().size)
        put32(92, 31)
        put32(108, 1 + textRecords.size)
        put32(112, -1); put32(128, 0x40)
        put32(168, -1); put32(172, 0)
        put16(0xF2, 1)
        put32(0xF4, -1)
        System.arraycopy(exth, 0, rec0, 16 + mobiLength, exth.size)
        System.arraycopy(title.toByteArray(), 0, rec0, nameOffset, title.toByteArray().size)
        val records = listOf(rec0) + textRecords + images
        val header = ByteArray(78 + records.size * 8 + 2)
        "Ornek_Kitap".forEachIndexed { i, c -> header[i] = c.code.toByte() }
        "BOOKMOBI".forEachIndexed { i, c -> header[60 + i] = c.code.toByte() }
        header[76] = (records.size ushr 8).toByte(); header[77] = records.size.toByte()
        var offset = header.size
        records.forEachIndexed { i, r ->
            val at = 78 + i * 8
            header[at] = (offset ushr 24).toByte(); header[at + 1] = (offset ushr 16).toByte()
            header[at + 2] = (offset ushr 8).toByte(); header[at + 3] = offset.toByte()
            offset += r.size
        }
        return ByteArrayOutputStream().apply { write(header); records.forEach(::write) }.toByteArray()
    }
}
