package io.github.zaryob.fumiha

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import android.util.LruCache
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.digest
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class PdfPageText(val text: String, val recognized: Boolean)

internal class PdfPageTextReader(context: Context, private val cacheDirectory: File) {
    private val application = context.applicationContext
    private val mutex = Mutex()
    private val pages = LruCache<Int, PdfPageText>(12)
    private var activeDocument: PdfDocument? = null
    private var writesSinceTrim = 0

    suspend fun read(book: Book, document: PdfDocument, page: Int): PdfPageText = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (activeDocument !== document) {
                pages.evictAll()
                activeDocument = document
            }
            pages.get(page)?.let { return@withLock it }
            val embedded = if (Build.VERSION.SDK_INT >= 35) document.pageText(page).trim().let(::reflow) else ""
            val result = if (embedded.isNotEmpty()) PdfPageText(embedded, recognized = false)
            else {
                val stamp = document.sourceRevision
                val file = if (stamp != null || book.modified > 0) {
                    cacheDirectory.resolve("ocr1:${book.id}:${book.modified}:${book.size}:$stamp:$page".digest() + ".txt")
                } else {
                    null
                }
                val cached = file?.let(::readCache)
                val recognized = cached ?: recognize(document, page).also { text ->
                    if (file != null) writeCache(file, text)
                }
                PdfPageText(recognized, recognized = true)
            }
            pages.put(page, result)
            result
        }
    }

    private suspend fun recognize(document: PdfDocument, page: Int): String {
        val bitmap = document.renderForText(page) ?: return ""
        try {
            kotlin.coroutines.coroutineContext.ensureActive()
            initializeRecognition(application)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                // The native task can still read the bitmap after the text window closes.
                // Keep both resources alive until its completion callback runs.
                return suspendCoroutine { continuation ->
                    recognizer.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            continuation.resume(task.result.textBlocks.joinToString("\n\n") { reflow(it.text) }.trim())
                        } else {
                            continuation.resumeWithException(task.exception ?: IllegalStateException("Text recognition was cancelled"))
                        }
                    }
                }
            } finally {
                recognizer.close()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun readCache(file: File): String? = runCatching {
        AtomicFile(file).readFully().toString(Charsets.UTF_8).also { file.setLastModified(System.currentTimeMillis()) }
    }.getOrNull()

    private fun writeCache(file: File, text: String) {
        cacheDirectory.mkdirs()
        val atomic = AtomicFile(file)
        val stream = runCatching { atomic.startWrite() }.getOrNull() ?: return
        try {
            stream.write(text.toByteArray())
            atomic.finishWrite(stream)
        } catch (_: Exception) {
            atomic.failWrite(stream)
        }
        if (writesSinceTrim++ % 16 != 0) return
        val files = cacheDirectory.listFiles { entry -> entry.extension == "txt" }.orEmpty()
        var size = files.sumOf { it.length() }
        for (old in files.sortedBy { it.lastModified() }) {
            if (size <= 8 * 1024 * 1024) break
            val bytes = old.length()
            if (old.delete()) size -= bytes
        }
    }

    private companion object {
        private var initialized = false

        @Synchronized
        fun initializeRecognition(context: Context) {
            if (!initialized) {
                MlKit.initialize(context)
                initialized = true
            }
        }
    }
}

private val paragraphBreak = Regex("\\R[ \\t]*\\R")
private val wrappedLine = Regex("[ \\t]*\\R[ \\t]*")

private fun reflow(text: String) = text.split(paragraphBreak)
    .joinToString("\n\n") { paragraph -> paragraph.replace(wrappedLine, " ").trim() }
