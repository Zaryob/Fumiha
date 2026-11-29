package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

internal class CoverCache(
    private val directory: File,
    private val loadCover: suspend (Uri, BookFormat) -> Bitmap?,
) {
    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val memory = object : LruCache<String, Bitmap>(10 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val missing = LruCache<String, Unit>(512)

    /** Drops the covers held in memory; they come back from the files on disk when shown again. */
    fun trimMemory() = memory.evictAll()
    private val revision = MutableStateFlow(0L)
    val updates = revision.asStateFlow()

    suspend fun get(book: Book): Bitmap? = withContext(worker) {
        val documentKey = "${book.id}|${book.format}|${book.modified}|${book.size}|${book.filename}"
        val canPersist = book.modified > 0
        val key = (if (canPersist) documentKey else "$documentKey|${revision.value}").digest()
        memory.get(key)?.let { return@withContext it }
        if (missing.get(key) != null) return@withContext null
        val file = if (canPersist) File(directory, "$key.jpg") else null
        val disk = file?.takeIf(File::exists)?.let { BitmapFactory.decodeFile(it.path) }
        if (disk != null) file.setLastModified(System.currentTimeMillis())
        val bitmap = disk ?: render(book, key) ?: return@withContext null
        memory.put(key, bitmap)
        if (disk == null && file != null) {
            directory.mkdirs()
            val atomic = AtomicFile(file)
            val output = try { atomic.startWrite() } catch (_: Exception) { return@withContext bitmap }
            try {
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) atomic.finishWrite(output)
                else atomic.failWrite(output)
            } catch (_: Exception) {
                atomic.failWrite(output)
            }
            if (++writesSinceTrim == 16) trim()
        }
        bitmap
    }

    suspend fun refresh() = withContext(worker) {
        missing.evictAll()
        trim()
        revision.value += 1
    }

    private var writesSinceTrim = 0

    private fun trim() {
        writesSinceTrim = 0
        val files = directory.listFiles()?.filter { it.extension == "jpg" } ?: return
        var bytes = files.sumOf { it.length() }
        if (bytes <= DISK_LIMIT) return
        for (file in files.sortedBy(File::lastModified)) {
            val size = file.length()
            if (file.delete()) bytes -= size
            if (bytes <= DISK_LIMIT) break
        }
    }

    private suspend fun render(book: Book, key: String): Bitmap? {
        var foundWithoutCover = false
        for (location in book.locations) {
            try {
                val cover = loadCover(Uri.parse(location.uri), book.format)
                if (cover != null) return cover
                foundWithoutCover = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Another granted tree may expose the same document.
            }
        }
        if (foundWithoutCover) missing.put(key, Unit)
        return null
    }

    private companion object {
        const val DISK_LIMIT = 48L * 1024 * 1024
    }
}
