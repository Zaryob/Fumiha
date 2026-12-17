package io.github.zaryob.fumiha.convert

import io.github.zaryob.fumiha.engine.BookFormat
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Keeps the EPUB made from each MOBI, FB2 or Japanese text book. The name comes from the book's bytes
 * and the converter version, so a changed file or a newer converter makes a new copy, while reading
 * positions (which point into the EPUB) stay valid as long as both are unchanged.
 */
internal class ConvertedBooks(private val directory: File, private val keep: Int = 12) {
    private val locks = hashMapOf<String, Any>()

    /** The EPUB of [source]. A text book is made from its [text], the letters already read from it. */
    suspend fun epub(source: File, format: BookFormat, text: String? = null): File {
        val key = digest(source) + "-" + format.name.lowercase() + "-v" + VERSION
        val target = File(directory, "$key.epub")
        val lock = synchronized(locks) { locks.getOrPut(key) { Any() } }
        coroutineContext.ensureActive()
        synchronized(lock) {
            if (target.isFile && target.length() > 0) {
                target.setLastModified(System.currentTimeMillis())
                return target
            }
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create the conversion cache")
            when (format) {
                BookFormat.MOBI -> {
                    if (source.length() > MAX_SOURCE) throw IOException("Book is too large to convert")
                    MobiToEpub.convert(source, target)
                }
                BookFormat.FB2 -> Fb2ToEpub.convert(source, target)
                BookFormat.TXT -> AozoraToEpub.convert(text ?: throw IOException("No text to convert"), target)
                else -> throw IOException("No converter for $format")
            }
        }
        prune(target)
        return target
    }

    private fun prune(current: File) {
        val files = directory.listFiles { f -> f.name.endsWith(".epub") }.orEmpty().sortedByDescending { it.lastModified() }
        files.drop(keep).filter { it != current }.forEach { it.delete() }
        directory.listFiles { f -> f.name.endsWith(".part") && System.currentTimeMillis() - f.lastModified() > 3_600_000 }
            ?.forEach { it.delete() }
    }

    private suspend fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                sha.update(buffer, 0, n)
            }
        }
        return sha.digest().take(16).joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Raise when the converters' output changes in a way old copies should not be reused. */
        const val VERSION = 2
        private const val MAX_SOURCE = 96L shl 20
    }
}
