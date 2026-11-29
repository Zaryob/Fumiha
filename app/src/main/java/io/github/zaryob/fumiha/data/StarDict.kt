package io.github.zaryob.fumiha.data

import android.text.Html
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer

internal const val MAX_STARDICT_DATA = 384L * 1024 * 1024

internal data class StarDictInfo(
    val name: String,
    val words: Int,
    val indexBytes: Long,
    val wideOffsets: Boolean,
    val fields: String,
    val synonyms: Int?,
) {
    val htmlDefinitions get() = fields == "h"

    companion object {
        fun read(input: BufferedReader): StarDictInfo {
            if (input.readLine()?.removePrefix("\uFEFF") != "StarDict's dict ifo file") {
                throw IOException("Invalid StarDict information file")
            }
            val values = input.lineSequence().filter { '=' in it }
                .associate { it.substringBefore('=') to it.substringAfter('=') }
            val version = values["version"]
            if (version != "2.4.2" && version != "3.0.0") throw IOException("Unsupported StarDict version")
            val name = values["bookname"]?.trim()?.take(120)?.takeIf(String::isNotBlank)
                ?: throw IOException("Missing StarDict name")
            val words = values["wordcount"]?.toIntOrNull()?.takeIf { it in 1..1_000_000 }
                ?: throw IOException("Invalid StarDict word count")
            val bytes = values["idxfilesize"]?.toLongOrNull()?.takeIf { it in 1..64L * 1024 * 1024 }
                ?: throw IOException("Invalid StarDict index size")
            val offsetBits = values["idxoffsetbits"] ?: "32"
            if (offsetBits !in listOf("32", "64")) throw IOException("Invalid StarDict offset size")
            val fields = values["sametypesequence"].orEmpty()
            if (fields.length > 32 || fields.any { it !in 'A'..'Z' && it !in 'a'..'z' }) {
                throw IOException("Invalid StarDict field types")
            }
            val synonyms = values["synwordcount"]?.toIntOrNull()?.takeIf { it in 0..1_000_000 }
            return StarDictInfo(name, words, bytes, offsetBits == "64", fields, synonyms)
        }
    }
}

internal fun readStarDictEntries(
    info: StarDictInfo,
    indexStream: InputStream,
    data: RandomAccessFile,
    synonyms: InputStream?,
    checkCancelled: () -> Unit,
    onProgress: (Int) -> Unit,
    add: (String, String) -> Unit,
) {
    synonyms?.use { synonymStream ->
        val input = DataInputStream(synonymStream.limited(64L * 1024 * 1024).buffered())
        val groups = mutableMapOf<Int, MutableList<String>>()
        val count = info.synonyms ?: throw IOException("Missing StarDict synonym count")
        repeat(count) {
            checkCancelled()
            val alias = input.termBytes().toString(Charsets.UTF_8)
            val ordinal = input.readInt()
            if (ordinal !in 0 until info.words) throw IOException("Invalid StarDict synonym index")
            groups.getOrPut(ordinal, ::mutableListOf).add(alias)
        }
        if (input.read() != -1) throw IOException("Unexpected StarDict synonym data")
        readStarDictIndex(info, indexStream, data, groups, checkCancelled, onProgress, add)
    } ?: readStarDictIndex(info, indexStream, data, emptyMap(), checkCancelled, onProgress, add)
}

private fun readStarDictIndex(
    info: StarDictInfo,
    stream: InputStream,
    data: RandomAccessFile,
    synonyms: Map<Int, List<String>>,
    checkCancelled: () -> Unit,
    onProgress: (Int) -> Unit,
    add: (String, String) -> Unit,
) {
    val input = DataInputStream(stream.limited(info.indexBytes).buffered())
    val dataSize = data.length()
    var bytesRead = 0L
    var progress = 0
    repeat(info.words) { ordinal ->
        checkCancelled()
        val word = input.termBytes()
        val offset = if (info.wideOffsets) input.readLong() else input.readInt().toLong() and 0xffffffffL
        val length = input.readInt().toLong() and 0xffffffffL
        bytesRead += word.size + if (info.wideOffsets) 13 else 9
        if (offset < 0 || offset > dataSize || length > dataSize - offset) {
            throw IOException("Invalid StarDict definition range")
        }
        if (length in 1..262_144) {
            data.seek(offset)
            val buffer = ByteArray(length.toInt())
            data.readFully(buffer)
            // Whole HTML entries can be rendered on demand instead of during indexing.
            val definition = if (info.htmlDefinitions) buffer.toString(Charsets.UTF_8).trimEnd('\u0000')
            else decodeStarDictDefinition(buffer, info.fields)
            add(word.toString(Charsets.UTF_8), definition)
            synonyms[ordinal]?.forEach { add(it, definition) }
        }
        val percent = (ordinal + 1) * 100 / info.words
        if (percent in (progress + 1)..99) {
            progress = percent
            onProgress(percent)
        }
    }
    if (bytesRead != info.indexBytes || input.read() != -1) throw IOException("Invalid StarDict index size")
}

private fun DataInputStream.termBytes(): ByteArray {
    val word = ByteArrayOutputStream()
    while (word.size() < 1_024) {
        val next = read()
        if (next < 0) throw EOFException("Truncated StarDict term")
        if (next == 0) return word.toByteArray()
        word.write(next)
    }
    throw IOException("StarDict term exceeds size limit")
}

internal fun decodeStarDictDefinition(bytes: ByteArray, fields: String): String {
    val parts = mutableListOf<String>()
    var position = 0
    var field = 0
    while (position < bytes.size) {
        val type = if (fields.isEmpty()) bytes[position++].toInt().toChar() else fields[field]
        val final = fields.isNotEmpty() && field == fields.lastIndex
        if (type in 'a'..'z') {
            val start = position
            while (position < bytes.size && (final || bytes[position] != 0.toByte())) position++
            val text = String(bytes, start, position - start, Charsets.UTF_8).trimEnd('\u0000')
            if (!final) {
                if (position == bytes.size) throw IOException("Unterminated StarDict field")
                position++
            }
            when (type) {
                'm', 'l', 't', 'y' -> parts.add(text)
                'g', 'h', 'x' -> parts.add(starDictMarkupText(text))
            }
        } else if (type in 'A'..'Z') {
            if (final) break
            if (bytes.size - position < Int.SIZE_BYTES) throw IOException("Truncated StarDict binary field")
            val length = ByteBuffer.wrap(bytes, position, Int.SIZE_BYTES).int
            position += Int.SIZE_BYTES
            if (length !in 0..bytes.size - position) throw IOException("Invalid StarDict binary field")
            position += length
        } else {
            throw IOException("Unknown StarDict field type")
        }
        field++
        if (fields.isNotEmpty() && field == fields.length) break
    }
    return parts.filter(String::isNotBlank).joinToString("\n")
}

internal fun starDictMarkupText(text: String): String = Html.fromHtml(text, Html.FROM_HTML_MODE_COMPACT).toString().trim()
