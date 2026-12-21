package io.github.zaryob.fumiha.pdf

import io.github.zaryob.fumiha.engine.DocumentChapter
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfOutlineTest {
    /** A four-page book: one top bookmark holding three chapters, reached in every way a PDF names a page. */
    private val book = sortedMapOf(
        1 to "<< /Type /Catalog /Pages 2 0 R /Outlines 10 0 R /Names << /Dests 20 0 R >> /Dests 21 0 R >>",
        2 to "<< /Type /Pages /Count 4 /Kids [3 0 R 4 0 R] >>",
        3 to "<< /Type /Page /Parent 2 0 R >>",
        4 to "<< /Type /Pages /Parent 2 0 R /Count 3 /Kids [5 0 R 6 0 R 7 0 R] >>",
        5 to "<< /Type /Page /Parent 4 0 R >>",
        6 to "<< /Type /Page /Parent 4 0 R >>",
        7 to "<< /Type /Page /Parent 4 0 R >>",
        10 to "<< /Type /Outlines /First 11 0 R /Last 11 0 R /Count 1 >>",
        11 to "<< /Title (Whole Book) /Parent 10 0 R /Dest [3 0 R /Fit] /First 12 0 R /Last 16 0 R >>",
        // A destination named by a string, found in the name tree.
        12 to "<< /Title (One \\(first\\)) /Parent 11 0 R /Dest (ch1) /First 13 0 R /Last 13 0 R /Next 14 0 R >>",
        13 to "<< /Title (Deep) /Parent 12 0 R /Dest [6 0 R /XYZ 0 700 null] >>",
        // A go-to action whose destination is a name in the catalog's own dictionary.
        14 to "<< /Title (Two) /Parent 11 0 R /A << /S /GoTo /D /ch2 >> /Prev 12 0 R /Next 15 0 R >>",
        // A title in UTF-16, as any title outside Latin is written.
        15 to "<< /Title <FEFF00DC00E7> /Parent 11 0 R /Dest [7 0 R /Fit] /Prev 14 0 R /Next 16 0 R >>",
        16 to "<< /Title (Site) /Parent 11 0 R /A << /S /URI /URI (https://example.org) >> /Prev 15 0 R >>",
        20 to "<< /Kids [22 0 R] >>",
        21 to "<< /ch2 << /D [6 0 R /Fit] >> >>",
        22 to "<< /Limits [(ch1) (ch1)] /Names [(ch1) [5 0 R /XYZ 0 700 0]] >>",
    )

    private val expected = listOf(
        PdfOutlineEntry("Whole Book", 1, 0),
        PdfOutlineEntry("One (first)", 2, 1),
        PdfOutlineEntry("Deep", 3, 2),
        PdfOutlineEntry("Two", 3, 1),
        PdfOutlineEntry("Üç", 4, 1),
        PdfOutlineEntry("Site", 0, 1),
    )

    private fun outline(file: ByteArray) = readPdfOutline(file.size.toLong(), { position, length ->
        val from = position.toInt().coerceIn(0, file.size)
        file.copyOfRange(from, (from + length).coerceAtMost(file.size))
    })

    private fun classic(objects: Map<Int, String>, trailerExtra: String = ""): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n%âã\n".toByteArray(Charsets.ISO_8859_1))
        val offsets = HashMap<Int, Int>()
        for ((number, body) in objects) {
            offsets[number] = out.size()
            out.write("$number 0 obj\n$body\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }
        val start = out.size()
        val size = objects.keys.max() + 1
        val table = StringBuilder("xref\n0 $size\n")
        for (number in 0 until size) {
            val offset = offsets[number]
            table.append(if (offset == null) "0000000000 65535 f \n" else "%010d 00000 n \n".format(offset))
        }
        table.append("trailer\n<< /Size $size /Root 1 0 R $trailerExtra >>\nstartxref\n$start\n%%EOF\n")
        out.write(table.toString().toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(4096)
        while (!deflater.finished()) out.write(chunk, 0, deflater.deflate(chunk))
        deflater.end()
        return out.toByteArray()
    }

    /** The same objects as PDF 1.5 writes them: packed in an object stream, found through a cross-reference stream. */
    private fun packed(objects: Map<Int, String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.5\n".toByteArray())
        val streamNumber = objects.keys.max() + 1
        val tableNumber = streamNumber + 1
        val header = StringBuilder()
        val bodies = StringBuilder()
        for ((number, body) in objects) {
            header.append("$number ${bodies.length} ")
            bodies.append(body).append('\n')
        }
        val packedData = deflate((header.toString() + bodies).toByteArray(Charsets.ISO_8859_1))
        val streamOffset = out.size()
        out.write(("$streamNumber 0 obj\n<< /Type /ObjStm /N ${objects.size} /First ${header.length} " +
            "/Filter /FlateDecode /Length ${packedData.size} >>\nstream\n").toByteArray())
        out.write(packedData)
        out.write("\nendstream\nendobj\n".toByteArray())

        val tableOffset = out.size()
        // Rows of one type byte, a four-byte field and a two-byte field, each row written against the one above it.
        val rows = ArrayList<ByteArray>()
        fun row(type: Int, second: Int, third: Int) = rows.add(byteArrayOf(
            type.toByte(), (second ushr 24).toByte(), (second ushr 16).toByte(), (second ushr 8).toByte(), second.toByte(),
            (third ushr 8).toByte(), third.toByte(),
        ))
        val order = objects.keys.toList()
        for (number in 0..tableNumber) when {
            number in objects -> row(2, streamNumber, order.indexOf(number))
            number == streamNumber -> row(1, streamOffset, 0)
            number == tableNumber -> row(1, tableOffset, 0)
            else -> row(0, 0, 0)
        }
        val predicted = ByteArrayOutputStream()
        var above = ByteArray(7)
        for (current in rows) {
            predicted.write(2)
            for (index in current.indices) predicted.write(current[index] - above[index])
            above = current
        }
        val tableData = deflate(predicted.toByteArray())
        out.write(("$tableNumber 0 obj\n<< /Type /XRef /Size ${tableNumber + 1} /W [1 4 2] /Root 1 0 R " +
            "/Filter /FlateDecode /DecodeParms << /Predictor 12 /Columns 7 >> /Length ${tableData.size} >>\nstream\n").toByteArray())
        out.write(tableData)
        out.write("\nendstream\nendobj\nstartxref\n$tableOffset\n%%EOF\n".toByteArray())
        return out.toByteArray()
    }

    @Test fun readsBookmarksFromAClassicFile() {
        assertEquals(expected, outline(classic(book)))
    }

    @Test fun readsBookmarksPackedInObjectStreams() {
        assertEquals(expected, outline(packed(book)))
    }

    @Test fun readsAnOutlineAddedByALaterSave() {
        // The first save has no bookmarks; a second one appended to the file replaces the catalog and adds them.
        val first = classic(book.filterKeys { it < 10 } + (1 to "<< /Type /Catalog /Pages 2 0 R >>"))
        val firstTable = String(first, Charsets.ISO_8859_1).lastIndexOf("\nxref\n") + 1
        val out = ByteArrayOutputStream()
        out.write(first)
        val offsets = HashMap<Int, Int>()
        for ((number, body) in book.filterKeys { it == 1 || it >= 10 }) {
            offsets[number] = out.size()
            out.write("$number 0 obj\n$body\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }
        val start = out.size()
        val table = StringBuilder("xref\n")
        for ((number, offset) in offsets.toSortedMap()) table.append("$number 1\n%010d 00000 n \n".format(offset))
        table.append("trailer\n<< /Size 23 /Root 1 0 R /Prev $firstTable >>\nstartxref\n$start\n%%EOF\n")
        out.write(table.toString().toByteArray(Charsets.ISO_8859_1))
        assertEquals(expected, outline(out.toByteArray()))
    }

    @Test fun givesNoBookmarksRatherThanWrongOnes() {
        assertTrue(outline(classic(book.filterKeys { it < 10 } + (1 to "<< /Type /Catalog /Pages 2 0 R >>"))).isEmpty())
        // An encrypted file's titles are ciphertext.
        assertTrue(outline(classic(book, trailerExtra = "/Encrypt 30 0 R")).isEmpty())
        assertTrue(outline("not a pdf at all".toByteArray()).isEmpty())
        assertTrue(outline(classic(book).copyOf(400)).isEmpty())
        // Bookmarks that point at each other in a ring end.
        val ring = book + (16 to "<< /Title (Site) /Parent 11 0 R /Dest [3 0 R /Fit] /Next 12 0 R >>")
        assertEquals(6, outline(classic(ring)).size)
    }

    @Test fun readsTheDirectionABookIsReadIn() {
        fun structure(file: ByteArray) = readPdfStructure(file.size.toLong(), { position, length ->
            val from = position.toInt().coerceIn(0, file.size)
            file.copyOfRange(from, (from + length).coerceAtMost(file.size))
        })
        val manga = book + (1 to "<< /Type /Catalog /Pages 2 0 R /Outlines 10 0 R /Names << /Dests 20 0 R >> " +
            "/Dests 21 0 R /ViewerPreferences 30 0 R >>") + (30 to "<< /Direction /R2L >>")
        for (file in listOf(classic(manga), packed(manga))) {
            assertTrue(structure(file).rightToLeft)
            // The bookmarks are read as before.
            assertEquals(expected, structure(file).outline)
        }
        assertFalse(structure(classic(book)).rightToLeft)
        assertFalse(structure(classic(manga + (30 to "<< /Direction /L2R >>"))).rightToLeft)
        assertFalse(structure(ByteArray(64)).rightToLeft)
    }

    @Test fun chaptersComeFromTheTopOfTheTree() {
        // A single top entry is the book itself, so its children are the chapters; deeper ones stay out.
        assertEquals(
            listOf(DocumentChapter("Whole Book", 1), DocumentChapter("One (first)", 2), DocumentChapter("Two", 3), DocumentChapter("Üç", 4)),
            pdfChapters(expected, pages = 4),
        )
        // With several top entries, only those.
        val flat = listOf(
            PdfOutlineEntry("Preface", 1, 0), PdfOutlineEntry("Part  One", 3, 0), PdfOutlineEntry("Section", 4, 1),
            PdfOutlineEntry("Beyond the book", 90, 0), PdfOutlineEntry("", 5, 0),
        )
        assertEquals(listOf(DocumentChapter("Preface", 1), DocumentChapter("Part One", 3)), pdfChapters(flat, pages = 10))
        assertTrue(pdfChapters(listOf(PdfOutlineEntry("Link", 0, 0)), pages = 10).isEmpty())
    }

    @Test fun sectionsListTheHeadingsUnderTheChapters() {
        val tree = listOf(
            PdfOutlineEntry("Book", 1, 0),
            PdfOutlineEntry("One", 2, 1), PdfOutlineEntry("1.1  Start", 2, 2), PdfOutlineEntry("1.1.1 Detail", 3, 3),
            PdfOutlineEntry("Too deep", 3, 4), PdfOutlineEntry("Off the end", 40, 2),
            PdfOutlineEntry("Two", 5, 1),
        )
        // The book's own title and its chapters sit at the margin; headings step in under them, in file order.
        assertEquals(
            listOf(
                DocumentChapter("Book", 1), DocumentChapter("One", 2), DocumentChapter("1.1 Start", 2, 1),
                DocumentChapter("1.1.1 Detail", 3, 2), DocumentChapter("Two", 5),
            ),
            pdfSections(tree, pages = 10),
        )
        // Nothing below the chapters: the chapter list is already the whole table of contents.
        assertTrue(pdfSections(listOf(PdfOutlineEntry("A", 1, 0), PdfOutlineEntry("B", 2, 0)), pages = 10).isEmpty())
        assertTrue(pdfSections(emptyList(), pages = 10).isEmpty())
    }

    @Test fun aPageIndexOutlineMakesNoChapters() {
        // A scanning tool's outline: one entry per page, titled with one prefix and its page.
        val scan = (1..192).map {
            PdfOutlineEntry("Frederic Gros - Yurumenin Felsefesi h - ${it.toString().padStart(4, '0')}", it, 0)
        }
        assertTrue(pdfChapters(scan, pages = 192).isEmpty())
        assertTrue(pdfSections(scan, pages = 192).isEmpty())
    }
}
