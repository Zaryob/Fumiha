package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

class FormatsAndMetadataTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun palmDocDecompressorHandlesLiteralsAndBackreferences() {
        // LITERAL "Merh" (4 bytes), single literal 'a', space+char (' ' + 'b'), space+char (' ' + 'o'),
        // uncompressed = "Merha b o" (length 9); backref dist=9 len=4 -> (9 shl 3) or 1 = 0x0049 -> 0x8049 -> copies "Merh"
        val compressed = byteArrayOf(
            0x04, 'M'.code.toByte(), 'e'.code.toByte(), 'r'.code.toByte(), 'h'.code.toByte(),
            'a'.code.toByte(),
            ('b'.code xor 0x80).toByte(),
            ('o'.code xor 0x80).toByte(),
            0x80.toByte(), 0x49,
        )
        val out = ByteArrayOutputStream()
        decompressPalmDoc(compressed, out)
        assertArrayEquals("Merha b oMerh".toByteArray(Charsets.US_ASCII), out.toByteArray())
    }

    @Test fun pagedLocationRoundTripsCleanly() {
        val encoded = encodePagedLocation(charOffset = 4321, page = 7)
        val decoded = decodePagedOffset(encoded)
        assertEquals(4321 to 7, decoded)
    }

    @Test fun rar4AndRar5StoredArchivesExposePagesWhileCompressedRarThrows() {
        val rar4File = temp.newFile("comic-stored-v4.cbr")
        val payloadA = byteArrayOf(1, 2, 3, 4)
        val payloadB = byteArrayOf(5, 6, 7, 8, 9)
        rar4File.writeBytes(buildRar4Stored(listOf("page10.png" to payloadB, "page2.png" to payloadA)))

        openComicArchive(rar4File).use { archive ->
            assertEquals(2, archive.pageCount)
            assertArrayEquals(payloadA, archive.readPageBytes(0))
            assertArrayEquals(payloadB, archive.readPageBytes(1))
        }

        val compressedFile = temp.newFile("comic-compressed-v4.cbr")
        compressedFile.writeBytes(buildRar4Stored(listOf("page1.jpg" to payloadA), method = 0x33))
        var threwCompressed = false
        try {
            openComicArchive(compressedFile).close()
        } catch (_: CompressedRarUnsupportedException) {
            threwCompressed = true
        }
        assertTrue(threwCompressed)

        val rar5File = temp.newFile("comic-stored-v5.cbr")
        rar5File.writeBytes(buildRar5Stored(listOf("b.jpg" to payloadB, "a.jpg" to payloadA)))
        openComicArchive(rar5File).use { archive ->
            assertEquals(2, archive.pageCount)
            assertArrayEquals(payloadA, archive.readPageBytes(0))
            assertArrayEquals(payloadB, archive.readPageBytes(1))
        }
    }

    @Test fun txtParsesAndReloadsWindows1254Encoding() {
        val turkish = "Şehir dışındaki kitapçıda Türkçe özet bulundu."
        val win1254Bytes = turkish.toByteArray(java.nio.charset.Charset.forName("Windows-1254"))
        val txtFile = temp.newFile("turkce.txt")
        txtFile.writeBytes(win1254Bytes)

        val doc = PagedTextDocument.openFile(txtFile, BookFormat.TXT, encoding = null, deleteOnClose = false)
        assertTrue(doc.fullText.contains("Şehir dışındaki kitapçıda Türkçe özet"))
        val hits = doc.search("kitapçıda")
        assertEquals(1, hits.size)
        doc.close()
    }

    @Test fun txtInAnOlderJapaneseEncodingIsReadWhateverTheSetting() {
        val japanese = "草枕\n夏目漱石\n\n　山路《やまみち》を登りながら、こう考えた。智に働けば角が立つ。\n\n底本：「夏目漱石全集」"
        for (name in listOf("Shift_JIS", "EUC-JP")) {
            val bytes = japanese.toByteArray(java.nio.charset.Charset.forName(name))
            for (setting in listOf("UTF-8", "Windows-1254", null)) {
                assertEquals("$name read as $setting", japanese, decodeTxtBytes(bytes, setting))
            }
            val parsed = parseTxtBytes(bytes, "UTF-8")
            assertEquals("草枕", parsed.metadata.title)
            assertEquals("夏目漱石", parsed.metadata.author)
        }
        assertTrue(isJapaneseText(japanese))
    }

    @Test fun txtKeepsItsEncodingWhenItIsNotJapanese() {
        val turkish = "Şehir dışındaki kitapçıda Türkçe özet bulundu. Çağdaş öykü, şiir ve ağıt."
        val bytes = turkish.toByteArray(java.nio.charset.Charset.forName("Windows-1254"))
        assertEquals(turkish, decodeTxtBytes(bytes, "Windows-1254"))
        assertEquals(turkish, decodeTxtBytes(bytes, null))
        // Sound UTF-8 is read as such even when the reader's setting names another encoding.
        assertEquals(turkish, decodeTxtBytes(turkish.toByteArray(), "Windows-1254"))
        assertFalse(isJapaneseText(turkish))
        assertEquals("", parseTxtBytes(bytes, "Windows-1254").metadata.title)
    }

    @Test fun anOldTurkishTextKeepsItsLettersUnderTheSettingEveryReaderStartsWith() {
        val turkish = "Mara tarihi defterinin kenarına yazdı. Büyükannesi de böyle yapardı."
        val bytes = turkish.toByteArray(java.nio.charset.Charset.forName("Windows-1254"))
        assertEquals(turkish, decodeTxtBytes(bytes, "UTF-8"))
    }

    @Test fun oneBrokenByteDoesNotTurnAUtf8TextIntoAnother() {
        val turkish = "Mara tarihi defterinin kenarına yazdı. Büyükannesi de böyle yapardı."
        val bytes = turkish.toByteArray() + 0xFD.toByte()
        for (setting in listOf("UTF-8", null)) assertEquals("$turkish\uFFFD", decodeTxtBytes(bytes, setting))
    }

    private fun buildRar4Stored(entries: List<Pair<String, ByteArray>>, method: Int = 0x30): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)) // RAR4 sig
        out.write(byteArrayOf(0x00, 0x00, 0x73, 0x00, 0x00, 0x0D, 0x00, 0, 0, 0, 0, 0, 0)) // MAIN_HEAD 13 bytes
        for ((name, data) in entries) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val headSize = 32 + nameBytes.size
            val header = ByteArray(headSize)
            header[2] = 0x74 // FILE_HEAD
            header[5] = (headSize and 0xFF).toByte()
            header[6] = ((headSize ushr 8) and 0xFF).toByte()
            putLe32(header, 7, data.size)
            putLe32(header, 11, data.size)
            header[25] = method.toByte()
            header[26] = (nameBytes.size and 0xFF).toByte()
            header[27] = ((nameBytes.size ushr 8) and 0xFF).toByte()
            System.arraycopy(nameBytes, 0, header, 32, nameBytes.size)
            out.write(header)
            out.write(data)
        }
        return out.toByteArray()
    }

    private fun buildRar5Stored(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)) // RAR5 sig
        for ((name, data) in entries) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val body = ByteArrayOutputStream().apply {
                writeVint(2L) // FILE header type
                writeVint(0x0002L) // DATA flag present
                writeVint(data.size.toLong()) // dataSize
                writeVint(0L) // fileFlags
                writeVint(data.size.toLong()) // unpackedSize
                writeVint(0L) // attrs
                writeVint(0L) // compInfo (method = 0 stored)
                writeVint(0L) // hostOS
                writeVint(nameBytes.size.toLong())
                write(nameBytes)
            }.toByteArray()
            out.write(byteArrayOf(0, 0, 0, 0)) // crc32
            out.writeVintToStream(body.size.toLong())
            out.write(body)
            out.write(data)
        }
        return out.toByteArray()
    }

    private fun putLe32(dst: ByteArray, off: Int, value: Int) {
        dst[off] = (value and 0xFF).toByte()
        dst[off + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[off + 2] = ((value ushr 16) and 0xFF).toByte()
        dst[off + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun ByteArrayOutputStream.writeVint(value: Long) = writeVintToStream(value)

    private fun ByteArrayOutputStream.writeVintToStream(value: Long) {
        var v = value
        while (true) {
            val low = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v == 0L) {
                write(low)
                break
            } else {
                write(low or 0x80)
            }
        }
    }
}
