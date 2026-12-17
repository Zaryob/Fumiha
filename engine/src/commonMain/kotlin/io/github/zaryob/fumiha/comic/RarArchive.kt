package io.github.zaryob.fumiha.comic

class CompressedRarArchiveException(
    message: String = "Compressed RAR entries require non-free UnRAR and are not supported",
) : Exception(message)

interface RarSource {
    val length: Long
    fun readAt(offset: Long, length: Int): ByteArray
    fun close() {}
}

class ByteArrayRarSource(private val bytes: ByteArray) : RarSource {
    override val length: Long get() = bytes.size.toLong()
    override fun readAt(offset: Long, length: Int): ByteArray {
        val start = offset.toInt().coerceIn(0, bytes.size)
        val end = (start + length).coerceIn(start, bytes.size)
        return bytes.copyOfRange(start, end)
    }
}

data class RarEntry(
    val name: String,
    val offset: Long,
    val size: Int,
    val stored: Boolean,
)

/**
 * Pure-Kotlin reader for uncompressed (stored) RAR4 and RAR5 comic archives (.cbr).
 * Compressed RAR entries throw [CompressedRarArchiveException] because UnRAR is proprietary.
 */
class RarArchive private constructor(
    private val source: RarSource,
    private val pages: List<RarEntry>,
    private val comicInfoEntry: RarEntry?,
) : AutoCloseable {

    val pageCount: Int get() = pages.size

    @Throws(CompressedRarArchiveException::class)
    fun readPageBytes(index: Int): ByteArray? {
        val entry = pages.getOrNull(index) ?: return null
        if (!entry.stored) throw CompressedRarArchiveException()
        if (entry.size <= 0 || entry.size > MAX_IMAGE_BYTES) return null
        return source.readAt(entry.offset, entry.size).takeIf { it.size == entry.size }
    }

    fun readComicInfoBytes(): ByteArray? {
        val entry = comicInfoEntry?.takeIf { it.stored && it.size in 1..XML_LIMIT } ?: return null
        return source.readAt(entry.offset, entry.size).takeIf { it.size == entry.size }
    }

    override fun close() {
        source.close()
    }

    companion object {
        private val RAR4_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
        private val RAR5_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        private val COMIC_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024
        private const val XML_LIMIT = 2 * 1024 * 1024

        fun isRarSignature(header: ByteArray): Boolean =
            header.matchesPrefix(RAR4_SIGNATURE) || header.matchesPrefix(RAR5_SIGNATURE)

        @Throws(CompressedRarArchiveException::class, IllegalStateException::class)
        fun open(source: RarSource): RarArchive {
            try {
                val headLen = minOf(8L, source.length).toInt()
                val header = if (headLen > 0) source.readAt(0L, headLen) else ByteArray(0)
                return when {
                    header.matchesPrefix(RAR5_SIGNATURE) -> parseRar5(source)
                    header.matchesPrefix(RAR4_SIGNATURE) -> parseRar4(source)
                    else -> throw IllegalStateException("Unsupported RAR signature")
                }
            } catch (error: Throwable) {
                source.close()
                throw error
            }
        }

        fun compareNaturalPaths(a: String, b: String): Int {
            val pa = a.lowercase()
            val pb = b.lowercase()
            var ia = 0
            var ib = 0
            while (ia < pa.length && ib < pb.length) {
                val ca = pa[ia]
                val cb = pb[ib]
                if (ca.isDigit() && cb.isDigit()) {
                    var ea = ia
                    while (ea < pa.length && pa[ea].isDigit()) ea++
                    var eb = ib
                    while (eb < pb.length && pb[eb].isDigit()) eb++
                    val na = pa.substring(ia, ea).trimStart('0')
                    val nb = pb.substring(ib, eb).trimStart('0')
                    if (na.length != nb.length) return na.length.compareTo(nb.length)
                    val cmp = na.compareTo(nb)
                    if (cmp != 0) return cmp
                    ia = ea
                    ib = eb
                } else {
                    if (ca != cb) return ca.compareTo(cb)
                    ia++
                    ib++
                }
            }
            return pa.length.compareTo(pb.length)
        }

        fun isComicImagePath(path: String): Boolean {
            val clean = path.replace('\\', '/')
            if (clean.startsWith("__MACOSX/", ignoreCase = true)) return false
            val file = clean.substringAfterLast('/')
            if (file.startsWith(".")) return false
            val ext = file.substringAfterLast('.', "").lowercase()
            return ext in COMIC_IMAGE_EXTENSIONS
        }

        private fun parseRar4(source: RarSource): RarArchive {
            val length = source.length
            var pos = 7L
            val entries = mutableListOf<RarEntry>()
            while (pos + 7 <= length) {
                val header = source.readAt(pos, 7)
                if (header.size < 7) break
                val headType = header[2].toInt() and 0xFF
                val flags = le16(header, 3)
                val headSize = le16(header, 5)
                if (headSize < 7 || pos + headSize > length) break
                val hasAddSize = headType == 0x74 || (flags and 0x8000) != 0
                val fullHeader = ByteArray(headSize)
                header.copyInto(fullHeader, 0, 0, 7)
                if (headSize > 7) {
                    val rest = source.readAt(pos + 7, headSize - 7)
                    if (rest.size < headSize - 7) break
                    rest.copyInto(fullHeader, 7)
                }

                val addSizeLow = if (hasAddSize && headSize >= 11) le32(fullHeader, 7) else 0L
                var dataSize = addSizeLow
                if (headType == 0x74 && headSize >= 32) {
                    val isDir = (flags and 0x00E0) == 0x00E0
                    val large = (flags and 0x0100) != 0
                    val method = fullHeader[25].toInt() and 0xFF
                    val nameSize = le16(fullHeader, 26)
                    val nameOffset = if (large) 40 else 32
                    if (large && headSize >= 40) {
                        val high = le32(fullHeader, 32)
                        dataSize = (high shl 32) or addSizeLow
                    }
                    if (!isDir && nameOffset + nameSize <= headSize) {
                        val rawName = decodeRar4Name(fullHeader, nameOffset, nameSize, (flags and 0x0200) != 0)
                        val dataOffset = pos + headSize
                        if (dataSize in 0..MAX_IMAGE_BYTES.toLong() && dataOffset + dataSize <= length) {
                            entries += RarEntry(rawName, dataOffset, dataSize.toInt(), stored = method == 0x30)
                        }
                    }
                }
                val nextPos = pos + headSize + dataSize
                if (nextPos <= pos || headType == 0x7B) break
                pos = nextPos
            }
            return finalizeArchive(source, entries)
        }

        private fun parseRar5(source: RarSource): RarArchive {
            val length = source.length
            var pos = 8L
            val entries = mutableListOf<RarEntry>()
            while (pos + 6 <= length) {
                var cursor = pos + 4 // skip CRC32
                val headerSize = readVint(source, cursor, length)?.also { cursor = it.second }?.first ?: break
                val headerStart = cursor
                if (headerSize <= 0 || headerStart + headerSize > length) break
                val headerType = readVint(source, cursor, headerStart + headerSize)?.also { cursor = it.second }?.first ?: break
                val headerFlags = readVint(source, cursor, headerStart + headerSize)?.also { cursor = it.second }?.first ?: break
                if ((headerFlags and 0x0001L) != 0L) {
                    readVint(source, cursor, headerStart + headerSize)?.also { cursor = it.second } ?: break
                }
                val dataSize = if ((headerFlags and 0x0002L) != 0L) {
                    readVint(source, cursor, headerStart + headerSize)?.also { cursor = it.second }?.first ?: break
                } else {
                    0L
                }
                if (headerType == 2L) {
                    val endOfHeader = headerStart + headerSize
                    val fileFlags = readVint(source, cursor, endOfHeader)?.also { cursor = it.second }?.first ?: break
                    readVint(source, cursor, endOfHeader)?.also { cursor = it.second } ?: break // unpacked size
                    readVint(source, cursor, endOfHeader)?.also { cursor = it.second } ?: break // attributes
                    if ((fileFlags and 0x0002L) != 0L) cursor += 4 // mtime
                    if ((fileFlags and 0x0004L) != 0L) cursor += 4 // crc32
                    val compInfo = readVint(source, cursor, endOfHeader)?.also { cursor = it.second }?.first ?: break
                    val method = ((compInfo ushr 7) and 0x07L).toInt()
                    readVint(source, cursor, endOfHeader)?.also { cursor = it.second } ?: break // host OS
                    val nameLen = (readVint(source, cursor, endOfHeader)?.also { cursor = it.second }?.first ?: break).toInt()
                    val isDir = (fileFlags and 0x0001L) != 0L
                    if (!isDir && nameLen in 1..4096 && cursor + nameLen <= endOfHeader) {
                        val nameBytes = source.readAt(cursor, nameLen)
                        if (nameBytes.size == nameLen) {
                            val name = nameBytes.decodeToString()
                            val dataOffset = headerStart + headerSize
                            if (dataSize in 0..MAX_IMAGE_BYTES.toLong() && dataOffset + dataSize <= length) {
                                entries += RarEntry(name, dataOffset, dataSize.toInt(), stored = method == 0)
                            }
                        }
                    }
                }
                val nextPos = headerStart + headerSize + dataSize
                if (nextPos <= pos || headerType == 5L) break
                pos = nextPos
            }
            return finalizeArchive(source, entries)
        }

        private fun finalizeArchive(source: RarSource, entries: List<RarEntry>): RarArchive {
            val imageEntries = entries
                .filter { isComicImagePath(it.name) }
                .sortedWith { a, b -> compareNaturalPaths(a.name, b.name) }
            if (imageEntries.isNotEmpty() && imageEntries.none { it.stored }) {
                throw CompressedRarArchiveException()
            }
            val comicInfo = entries.firstOrNull {
                it.name.substringAfterLast('/').replace('\\', '/').substringAfterLast('/')
                    .equals("ComicInfo.xml", ignoreCase = true)
            }
            return RarArchive(source, imageEntries, comicInfo)
        }

        private fun readVint(source: RarSource, startOffset: Long, limit: Long): Pair<Long, Long>? {
            val count = minOf(10L, limit - startOffset).toInt()
            if (count <= 0) return null
            val buf = source.readAt(startOffset, count)
            var result = 0L
            var shift = 0
            for (i in buf.indices) {
                val next = buf[i].toInt() and 0xFF
                result = result or ((next.toLong() and 0x7FL) shl shift)
                if ((next and 0x80) == 0) return result to (startOffset + i + 1)
                shift += 7
            }
            return null
        }

        private fun decodeRar4Name(buf: ByteArray, off: Int, len: Int, unicode: Boolean): String {
            if (!unicode) return buf.decodeToString(off, off + len)
            var zero = -1
            for (i in 0 until len) {
                if (buf[off + i] == 0.toByte()) {
                    zero = i
                    break
                }
            }
            val end = if (zero > 0) zero else len
            return buf.decodeToString(off, off + end)
        }

        private fun ByteArray.matchesPrefix(prefix: ByteArray): Boolean =
            size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

        private fun le16(buf: ByteArray, off: Int): Int =
            (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

        private fun le32(buf: ByteArray, off: Int): Long =
            (buf[off].toLong() and 0xFFL) or
                ((buf[off + 1].toLong() and 0xFFL) shl 8) or
                ((buf[off + 2].toLong() and 0xFFL) shl 16) or
                ((buf[off + 3].toLong() and 0xFFL) shl 24)
    }
}
