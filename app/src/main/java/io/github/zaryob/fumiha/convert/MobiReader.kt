package io.github.zaryob.fumiha.convert

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.Charset

internal class MobiDrmException : IOException("DRM-protected documents are not supported")
internal class MobiFormatException(message: String) : IOException(message)

/**
 * Palm database records of a MOBI, PRC, AZW or AZW3 file. A file is read through a memory map
 * ([map]), so its pages come from storage as records are read and the system can drop them again,
 * instead of the whole book sitting in the app's memory while it is converted.
 */
internal class PalmDatabase private constructor(private val data: ByteBuffer) {
    constructor(bytes: ByteArray) : this(ByteBuffer.wrap(bytes))

    private val size = data.capacity()
    val name: String
    val type: String
    private val offsets: IntArray

    init {
        if (size < 86) throw MobiFormatException("Invalid PDB header")
        name = String(read(0, 32), Charsets.ISO_8859_1).substringBefore('\u0000').replace('_', ' ').trim()
        type = String(read(60, 8), Charsets.ISO_8859_1)
        val count = data.getShort(76).toInt() and 0xFFFF
        if (count <= 0 || 78 + count * 8 > size) throw MobiFormatException("Invalid PDB record table")
        // Offsets are clamped and kept ascending so a truncated or damaged file cannot index past its end.
        offsets = IntArray(count + 1) { index ->
            if (index == count) size
            else (data.getInt(78 + index * 8).toLong() and 0xFFFFFFFFL).coerceIn(0L, size.toLong()).toInt()
        }
        for (i in 1..count) if (offsets[i] < offsets[i - 1]) offsets[i] = offsets[i - 1]
    }

    val recordCount get() = offsets.size - 1

    fun record(index: Int): ByteArray {
        if (index !in 0 until recordCount) return ByteArray(0)
        val start = offsets[index].coerceIn(0, size)
        val end = offsets[index + 1].coerceIn(start, size)
        return read(start, end - start)
    }

    fun recordStartsWith(index: Int, tag: String): Boolean {
        if (index !in 0 until recordCount) return false
        val start = offsets[index]
        if (offsets[index + 1] - start < tag.length) return false
        return tag.indices.all { data.get(start + it) == tag[it].code.toByte() }
    }

    private fun read(start: Int, length: Int): ByteArray =
        ByteArray(length).also { data.duplicate().apply { position(start) }.get(it) }

    companion object {
        fun map(file: File): PalmDatabase = RandomAccessFile(file, "r").use { access ->
            PalmDatabase(access.channel.map(FileChannel.MapMode.READ_ONLY, 0, access.length()))
        }
    }
}

/** The PalmDOC, MOBI and EXTH headers stored in a book's first record (or in a KF8 section's). */
internal class MobiHeader(val db: PalmDatabase, val start: Int) {
    private val rec0 = db.record(start)
    val compression = u16(rec0, 0)
    val textLength = u32(rec0, 4).toInt()
    val textRecordCount = u16(rec0, 8)
    val encryption = u16(rec0, 12)
    val hasMobi = rec0.size >= 24 && String(rec0, 16, 4, Charsets.ISO_8859_1) == "MOBI"
    val headerLength = if (hasMobi) u32(rec0, 20).toInt() else 0
    val encoding = if (hasMobi) u32(rec0, 28).toInt() else 1252
    val version = if (hasMobi && rec0.size >= 40) u32(rec0, 36).toInt() else 0
    val charset: Charset = if (encoding == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
    val locale = field(92)
    val extraFlags = if (hasMobi && headerLength >= 0xE4 && rec0.size >= 0xF4) u16(rec0, 0xF2) else 0
    val isKf8 = version >= 8
    val exth: Map<Int, List<ByteArray>>

    // Indices are relative to the section's first record; the "absolute" helpers add it.
    val firstResource = relative(108)
    val huffRecord = relative(112)
    val huffCount = field(116)
    val ncxIndex = relative(0xF4)
    val fragmentIndex = if (isKf8) relative(0xF8) else NONE
    val skeletonIndex = if (isKf8) relative(0xFC) else NONE
    val fdstIndex = if (isKf8) relative(0xC0) else NONE
    val title: String

    init {
        if (encryption != 0) throw MobiDrmException()
        if (hasMobi && rec0.size >= 184) {
            val drmOffset = u32(rec0, 168)
            val drmCount = u32(rec0, 172)
            if (drmOffset != 0xFFFFFFFFL && drmCount > 0L && drmCount != 0xFFFFFFFFL) throw MobiDrmException()
        }
        val records = linkedMapOf<Int, MutableList<ByteArray>>()
        val exthFlags = field(128)
        val exthAt = 16 + headerLength
        if (hasMobi && exthFlags != NONE && (exthFlags and 0x40) != 0 && exthAt + 12 <= rec0.size &&
            String(rec0, exthAt, 4, Charsets.ISO_8859_1) == "EXTH"
        ) {
            val count = u32(rec0, exthAt + 8).toInt().coerceIn(0, 4096)
            var cursor = exthAt + 12
            for (i in 0 until count) {
                if (cursor + 8 > rec0.size) break
                val type = u32(rec0, cursor).toInt()
                val length = u32(rec0, cursor + 4).toInt()
                if (length < 8 || cursor + length > rec0.size) break
                records.getOrPut(type) { mutableListOf() } += rec0.copyOfRange(cursor + 8, cursor + length)
                cursor += length
            }
        }
        exth = records
        val nameOffset = field(84)
        val nameLength = field(88)
        title = if (hasMobi && nameOffset != NONE && nameLength in 1..4096 && nameOffset + nameLength <= rec0.size) {
            String(rec0, nameOffset, nameLength, charset).trim()
        } else ""
    }

    fun exthString(type: Int): String? = exth[type]?.firstOrNull()?.let { String(it, charset).trim() }?.takeIf(String::isNotEmpty)
    fun exthStrings(type: Int): List<String> = exth[type].orEmpty().map { String(it, charset).trim() }.filter(String::isNotEmpty)
    fun exthInt(type: Int): Int? = exth[type]?.firstOrNull()?.takeIf { it.size >= 4 }?.let { u32(it, 0).toInt() }

    fun absolute(index: Int) = if (index == NONE) NONE else start + index

    private fun field(offset: Int): Int =
        if (hasMobi && offset + 4 <= rec0.size && offset + 4 <= 16 + headerLength) u32(rec0, offset).toInt() else NONE

    private fun relative(offset: Int): Int {
        val value = field(offset)
        return if (value == NONE || value < 0) NONE else value
    }

    /** Decompresses the text records into the raw markup ("rawML"). */
    fun rawText(): ByteArray {
        val out = ByteArrayOutputStream(textLength.coerceIn(0, 64 shl 20))
        val huff = if (compression == 17480) HuffCdic(db, absolute(huffRecord), huffCount) else null
        for (i in 1..textRecordCount) {
            val index = start + i
            if (index >= db.recordCount) break
            val record = db.record(index)
            val data = record.copyOf((record.size - trailingSize(record)).coerceAtLeast(0))
            when (compression) {
                1 -> out.write(data)
                2 -> decompressPalmDoc(data, out)
                17480 -> out.write(huff!!.unpack(data))
                else -> throw MobiFormatException("Unsupported MOBI compression $compression")
            }
            if (out.size() > MAX_RAW_TEXT) throw MobiFormatException("MOBI text is too large")
        }
        return out.toByteArray()
    }

    private fun trailingSize(record: ByteArray): Int {
        var size = 0
        var flags = extraFlags ushr 1
        while (flags != 0) {
            if (flags and 1 != 0) size += trailingEntry(record, record.size - size)
            flags = flags ushr 1
        }
        if (extraFlags and 1 != 0) {
            val at = record.size - size - 1
            if (at >= 0) size += (record[at].toInt() and 0x3) + 1
        }
        return size.coerceAtMost(record.size)
    }

    private fun trailingEntry(record: ByteArray, end: Int): Int {
        var result = 0
        var shift = 0
        var size = end
        while (size > 0) {
            val value = record[size - 1].toInt() and 0xFF
            result = result or ((value and 0x7F) shl shift)
            shift += 7
            size--
            if (value and 0x80 != 0 || shift >= 28) break
        }
        return result
    }

    companion object {
        const val NONE = -1
        private const val MAX_RAW_TEXT = 96 shl 20
    }
}

/** Opens the MOBI 6 header and, for KF8 or hybrid files, the KF8 header. */
internal class MobiFile(val db: PalmDatabase) {
    constructor(bytes: ByteArray) : this(PalmDatabase(bytes))

    val mobi6: MobiHeader
    val kf8: MobiHeader?

    /**
     * The record where images and fonts begin. In a hybrid file (MOBI 6 and KF8 together) they are
     * stored once, in the MOBI 6 part, and the KF8 header's own index does not point at them.
     */
    val firstResource: Int
        get() {
            val hybrid = kf8 != null && kf8.start > 0
            val header = if (hybrid) mobi6 else kf8 ?: mobi6
            return header.absolute(header.firstResource)
        }

    init {
        if (db.type != "BOOKMOBI" && db.type != "TEXtREAd") {
            if (db.type.startsWith("PDF")) throw MobiFormatException("Topaz/AZW4 is not supported")
        }
        if (db.recordStartsWith(0, "TPZ")) throw MobiFormatException("Topaz books are not supported")
        val first = MobiHeader(db, 0)
        if (first.isKf8) {
            mobi6 = first
            kf8 = first
        } else {
            mobi6 = first
            val boundary = first.exthInt(121)
            kf8 = boundary?.let { b ->
                val candidates = listOf(b, b + 1)
                candidates.firstOrNull { it in 1 until db.recordCount && db.recordStartsWith(it - 1, "BOUNDARY") }
                    ?.let { runCatching { MobiHeader(db, it) }.getOrNull() }?.takeIf { it.hasMobi && it.isKf8 }
            }
        }
    }
}

/** Huffman/CDIC decompression used by Mobipocket "high compression" books. */
internal class HuffCdic(db: PalmDatabase, first: Int, count: Int) {
    private val dict1Len = IntArray(256)
    private val dict1Term = BooleanArray(256)
    private val dict1Max = LongArray(256)
    private val minCode = LongArray(33)
    private val maxCode = LongArray(33)
    private val slices = ArrayList<ByteArray?>()
    private val resolved = ArrayList<Boolean>()

    init {
        if (first < 0 || count < 2) throw MobiFormatException("Missing HUFF records")
        val huff = db.record(first)
        if (huff.size < 24 || String(huff, 0, 4, Charsets.ISO_8859_1) != "HUFF") throw MobiFormatException("Invalid HUFF record")
        val off1 = u32(huff, 8).toInt()
        val off2 = u32(huff, 12).toInt()
        for (i in 0 until 256) {
            val v = u32(huff, off1 + i * 4)
            val codeLen = (v and 0x1F).toInt()
            dict1Len[i] = codeLen
            dict1Term[i] = v and 0x80 != 0L
            dict1Max[i] = (((v ushr 8) + 1) shl (32 - codeLen)) - 1
        }
        minCode[0] = 0
        maxCode[0] = (1L shl 32) - 1
        for (codeLen in 1..32) {
            val min = u32(huff, off2 + (codeLen - 1) * 8)
            val max = u32(huff, off2 + (codeLen - 1) * 8 + 4)
            minCode[codeLen] = min shl (32 - codeLen)
            maxCode[codeLen] = ((max + 1) shl (32 - codeLen)) - 1
        }
        for (i in 1 until count) {
            val cdic = db.record(first + i)
            if (cdic.size < 16 || String(cdic, 0, 4, Charsets.ISO_8859_1) != "CDIC") continue
            val phrases = u32(cdic, 8).toInt()
            val bits = u32(cdic, 12).toInt()
            val n = minOf(1 shl bits, phrases - slices.size)
            for (j in 0 until n) {
                val off = u16(cdic, 16 + j * 2)
                val length = u16(cdic, 16 + off)
                val begin = 18 + off
                val end = (begin + (length and 0x7FFF)).coerceAtMost(cdic.size)
                slices += cdic.copyOfRange(begin.coerceAtMost(end), end)
                resolved += length and 0x8000 != 0
            }
        }
    }

    fun unpack(data: ByteArray, depth: Int = 0): ByteArray {
        if (depth > 32) throw MobiFormatException("HUFF recursion too deep")
        val out = ByteArrayOutputStream(data.size * 3)
        val padded = data.copyOf(data.size + 8)
        var bitsLeft = data.size.toLong() * 8
        var pos = 0
        var x = u64(padded, 0)
        var n = 32
        while (true) {
            if (n <= 0) {
                pos += 4
                x = u64(padded, pos)
                n += 32
            }
            val code = (x ushr n) and 0xFFFFFFFFL
            val top = (code ushr 24).toInt()
            var codeLen = dict1Len[top]
            var max = dict1Max[top]
            if (!dict1Term[top]) {
                while (codeLen < 32 && code < minCode[codeLen]) codeLen++
                max = maxCode[codeLen]
            }
            if (codeLen == 0) break
            n -= codeLen
            bitsLeft -= codeLen
            if (bitsLeft < 0) break
            val r = ((max - code) ushr (32 - codeLen)).toInt()
            if (r !in slices.indices) break
            var slice = slices[r] ?: break
            if (!resolved[r]) {
                slices[r] = null
                slice = unpack(slice, depth + 1)
                slices[r] = slice
                resolved[r] = true
            }
            out.write(slice)
        }
        return out.toByteArray()
    }

    private fun u64(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }

    // Kotlin shifts by (n and 63); shifting a Long right by 64 must yield 0 but n never exceeds 32 here.
}

/** PalmDOC LZ77 decompression. */
internal fun decompressPalmDoc(input: ByteArray, out: ByteArrayOutputStream) {
    var buffer = ByteArray(maxOf(input.size * 2, 4096))
    var size = 0
    fun ensure(extra: Int) {
        if (size + extra > buffer.size) buffer = buffer.copyOf(maxOf(buffer.size * 2, size + extra))
    }
    var i = 0
    while (i < input.size) {
        val c = input[i++].toInt() and 0xFF
        when {
            c == 0 || c in 0x09..0x7F -> { ensure(1); buffer[size++] = c.toByte() }
            c in 1..8 -> {
                val count = c.coerceAtMost(input.size - i)
                ensure(count)
                System.arraycopy(input, i, buffer, size, count)
                size += count
                i += count
            }
            c in 0x80..0xBF -> {
                if (i >= input.size) break
                val pair = (c shl 8) or (input[i++].toInt() and 0xFF)
                val distance = (pair shr 3) and 0x07FF
                val length = (pair and 0x07) + 3
                if (distance in 1..size) {
                    ensure(length)
                    val from = size - distance
                    for (k in 0 until length) buffer[size + k] = buffer[from + k]
                    size += length
                }
            }
            else -> {
                ensure(2)
                buffer[size++] = ' '.code.toByte()
                buffer[size++] = (c xor 0x80).toByte()
            }
        }
    }
    out.write(buffer, 0, size)
}

/** One INDX table entry: its label and tag values. */
internal class IndexEntry(val label: ByteArray, val tags: Map<Int, List<Int>>) {
    val text get() = String(label, Charsets.ISO_8859_1)
    fun tag(id: Int, position: Int = 0): Int? = tags[id]?.getOrNull(position)
}

internal class MobiIndex(val entries: List<IndexEntry>, private val cncx: Map<Int, ByteArray>) {
    fun cncxString(offset: Int?, charset: Charset): String? = offset?.let { cncx[it] }?.let { String(it, charset) }

    companion object {
        fun read(db: PalmDatabase, index: Int): MobiIndex? {
            if (index < 0 || index >= db.recordCount || !db.recordStartsWith(index, "INDX")) return null
            val main = db.record(index)
            val header = indxHeader(main)
            val count = header.getValue("count")
            val cncx = hashMapOf<Int, ByteArray>()
            var recordOffset = 0
            for (j in 0 until header.getValue("nctoc")) {
                val data = db.record(index + count + 1 + j)
                var offset = 0
                while (offset < data.size && data[offset] != 0.toByte()) {
                    val start = offset
                    val (consumed, length) = forwardVwi(data, offset)
                    offset += consumed
                    val end = (offset + length).coerceAtMost(data.size)
                    cncx[start + recordOffset] = data.copyOfRange(offset, end)
                    offset = end
                }
                recordOffset += 0x10000
            }
            val tagStart = header.getValue("len")
            if (tagStart + 12 > main.size || String(main, tagStart, 4, Charsets.ISO_8859_1) != "TAGX") return null
            val firstEntry = u32(main, tagStart + 4).toInt()
            val controlBytes = u32(main, tagStart + 8).toInt()
            val table = (12 until firstEntry step 4).map { i ->
                val p = tagStart + i
                intArrayOf(main[p].toInt() and 0xFF, main[p + 1].toInt() and 0xFF, main[p + 2].toInt() and 0xFF, main[p + 3].toInt() and 0xFF)
            }
            val entries = mutableListOf<IndexEntry>()
            for (r in index + 1..index + count) {
                val data = db.record(r)
                if (data.size < 4 || String(data, 0, 4, Charsets.ISO_8859_1) != "INDX") continue
                val h = indxHeader(data)
                val idxt = h.getValue("start")
                val n = h.getValue("count")
                val positions = IntArray(n + 1) { j -> if (j == n) idxt else u16(data, idxt + 4 + 2 * j) }
                for (j in 0 until n) {
                    val start = positions[j]
                    val end = positions[j + 1]
                    if (start >= data.size || end > data.size || start >= end) continue
                    val labelLength = data[start].toInt() and 0xFF
                    val label = data.copyOfRange(start + 1, (start + 1 + labelLength).coerceAtMost(data.size))
                    entries += IndexEntry(label, tagMap(controlBytes, table, data, start + 1 + labelLength, end))
                }
            }
            return MobiIndex(entries, cncx)
        }

        private fun indxHeader(data: ByteArray): Map<String, Int> {
            val words = listOf("len", "nul1", "type", "gen", "start", "count", "code", "lng", "total", "ordt", "ligt", "nligt", "nctoc")
            return words.withIndex().associate { (i, w) -> w to if (8 + i * 4 <= data.size) u32(data, 4 + i * 4).toInt() else 0 }
        }

        private fun tagMap(controlByteCount: Int, table: List<IntArray>, data: ByteArray, start: Int, end: Int): Map<Int, List<Int>> {
            class Pending(val tag: Int, val count: Int?, val bytes: Int?, val perEntry: Int)
            val pending = mutableListOf<Pending>()
            var controlIndex = 0
            var dataStart = start + controlByteCount
            for ((tag, perEntry, mask0, endFlag) in table.map { listOf(it[0], it[1], it[2], it[3]) }) {
                if (endFlag == 1) { controlIndex++; continue }
                if (start + controlIndex >= data.size) break
                var mask = mask0
                var value = (data[start + controlIndex].toInt() and 0xFF) and mask
                if (value == 0) continue
                if (value == mask) {
                    if (Integer.bitCount(mask) > 1) {
                        val (consumed, length) = forwardVwi(data, dataStart)
                        dataStart += consumed
                        pending += Pending(tag, null, length, perEntry)
                    } else pending += Pending(tag, 1, null, perEntry)
                } else {
                    while (mask and 1 == 0 && mask != 0) { mask = mask ushr 1; value = value ushr 1 }
                    pending += Pending(tag, value, null, perEntry)
                }
            }
            val result = linkedMapOf<Int, List<Int>>()
            for (p in pending) {
                val values = mutableListOf<Int>()
                if (p.count != null) {
                    repeat(p.count * p.perEntry) {
                        if (dataStart >= end) return@repeat
                        val (consumed, v) = forwardVwi(data, dataStart)
                        dataStart += consumed
                        values += v
                    }
                } else {
                    var total = 0
                    while (total < p.bytes!! && dataStart < end) {
                        val (consumed, v) = forwardVwi(data, dataStart)
                        dataStart += consumed
                        total += consumed
                        values += v
                    }
                }
                result[p.tag] = values
            }
            return result
        }
    }
}

private fun forwardVwi(data: ByteArray, offset: Int): Pair<Int, Int> {
    var value = 0
    var consumed = 0
    while (offset + consumed < data.size) {
        val v = data[offset + consumed].toInt() and 0xFF
        consumed++
        value = (value shl 7) or (v and 0x7F)
        if (v and 0x80 != 0 || consumed >= 5) break
    }
    return consumed.coerceAtLeast(1) to value
}

internal fun u16(b: ByteArray, off: Int): Int =
    if (off < 0 || off + 2 > b.size) 0 else ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

internal fun u32(b: ByteArray, off: Int): Long =
    if (off < 0 || off + 4 > b.size) 0xFFFFFFFFL else ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
        ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

internal fun fromBase32(text: String): Int {
    var value = 0
    for (c in text.uppercase()) {
        val digit = when (c) {
            in '0'..'9' -> c - '0'
            in 'A'..'V' -> c - 'A' + 10
            else -> return -1
        }
        value = value * 32 + digit
    }
    return value
}
