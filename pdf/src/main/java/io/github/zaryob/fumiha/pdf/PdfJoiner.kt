package io.github.zaryob.fumiha.pdf

import java.io.IOException
import java.io.OutputStream

/**
 * Puts PDFs made by the system one after another into a single file. The system keeps every page of a
 * document, with its pictures unpacked, until the document is written; a long notebook on papers of
 * its own is therefore made in parts, and only one part is in memory at a time.
 *
 * It reads the plain files the system writes: numbered objects and one table of where they start.
 */
internal class PdfJoiner(private val output: OutputStream) {
    /** Where each object starts, by its number; nought for a number not in use. */
    private val starts = arrayListOf(0L, 0L, 0L)
    private val parts = ArrayList<Pair<Int, Int>>()
    private var written = 0L

    init {
        // Objects one and two are kept for the catalog and the root of the pages, which are known last.
        write("%PDF-1.4\n%\u00d3\u00eb\u00e9\u00e1\n".toByteArray(Charsets.ISO_8859_1))
    }

    fun add(file: ByteArray) {
        // One character for each byte, so places in the text are places in the file.
        val text = String(file, Charsets.ISO_8859_1)
        val table = lastNumber.find(text, text.lastIndexOf("startxref").orFail())?.groupValues?.get(1)?.toInt().orFail()
        val trailer = text.indexOf("trailer", table).orFail()
        val head = tableHead.find(text, table)?.takeIf { it.range.first == table } ?: broken()
        val count = head.groupValues[1].toInt()
        val places = sortedMapOf<Int, Int>()
        for (number in 1 until count) {
            val entry = head.range.last + 1 + number * TABLE_LINE
            if (text[entry + TABLE_KIND] == 'n') places[text.substring(entry, entry + 10).toInt()] = number
        }
        val byNumber = places.entries.associate { (at, number) -> number to at }
        fun objectAt(number: Int): Int = byNumber[number] ?: broken()
        val catalog = root.find(text, trailer)?.groupValues?.get(1)?.toInt().orFail()
        val pages = pagesRoot.find(text, objectAt(catalog))?.groupValues?.get(1)?.toInt().orFail()
        val shift = starts.size - 1
        repeat(count - 1) { starts += 0L }

        val ends = places.keys.drop(1) + table
        places.entries.zip(ends) { (at, number), end ->
            // The part's own catalog has no use in the whole.
            if (number == catalog) return@zip
            val opening = text.indexOf("obj", at).orFail() + 3
            val stream = text.indexOf("stream", opening).takeIf { it in 0 until end && !text.startsWith("endstream", it - 3) } ?: end
            var words = reference.replace(text.substring(opening, stream)) { "${it.groupValues[1].toInt() + shift} 0 R" }
            if (number == pages) {
                val total = pageCount.find(words)?.groupValues?.get(1)?.toInt().orFail()
                parts += number + shift to total
                words = words.replaceFirst("<<", "<</Parent $PAGES 0 R\n")
            }
            starts[number + shift] = written
            write("${number + shift} 0 obj".toByteArray(Charsets.ISO_8859_1))
            write(words.toByteArray(Charsets.ISO_8859_1))
            write(file, stream, end - stream)
        }
    }

    fun finish() {
        starts[CATALOG] = written
        write("$CATALOG 0 obj\n<</Type /Catalog\n/Pages $PAGES 0 R>>\nendobj\n".toByteArray())
        starts[PAGES] = written
        write("$PAGES 0 obj\n<</Type /Pages\n/Count ${parts.sumOf { it.second }}\n/Kids [${parts.joinToString(" ") { "${it.first} 0 R" }}]>>\nendobj\n".toByteArray())
        val table = written
        val lines = StringBuilder("xref\n0 ${starts.size}\n")
        starts.forEach {
            lines.append(if (it == 0L) "0000000000 65535 f \n" else it.toString().padStart(10, '0') + " 00000 n \n")
        }
        write(lines.toString().toByteArray())
        write("trailer\n<</Size ${starts.size}\n/Root $CATALOG 0 R>>\nstartxref\n$table\n%%EOF\n".toByteArray())
    }

    private fun write(bytes: ByteArray, from: Int = 0, length: Int = bytes.size) {
        output.write(bytes, from, length)
        written += length
    }

    private fun Int?.orFail(): Int = this?.takeIf { it >= 0 } ?: broken()
    private fun broken(): Nothing = throw IOException("A part of the PDF cannot be read")

    private companion object {
        const val CATALOG = 1
        const val PAGES = 2
        const val TABLE_LINE = 20
        const val TABLE_KIND = 17
        val lastNumber = Regex("""startxref\s+(\d+)""")
        val tableHead = Regex("""xref\s+0 (\d+)[ \r]*\n""")
        val root = Regex("""/Root (\d+) 0 R""")
        val pagesRoot = Regex("""/Pages (\d+) 0 R""")
        val pageCount = Regex("""/Count (\d+)""")
        val reference = Regex("""\b(\d+) 0 R\b""")
    }
}
