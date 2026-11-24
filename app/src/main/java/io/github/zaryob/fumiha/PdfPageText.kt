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
import org.json.JSONArray
import org.json.JSONObject

internal data class PdfPageText(
    val width: Int,
    val height: Int,
    val blocks: List<PdfTextBlock>,
    val recognized: Boolean,
) {
    val text by lazy(LazyThreadSafetyMode.PUBLICATION) {
        blocks.filter { it.figure == null }.joinToString("\n\n") { it.text }
    }

    fun encode() = JSONObject().apply {
        put("width", width)
        put("height", height)
        put("blocks", JSONArray(blocks.map { block ->
            JSONArray(block.lines.map { line ->
                JSONArray().put(line.text).put(line.bounds?.let {
                    JSONArray(listOf(it.left, it.top, it.right, it.bottom))
                } ?: JSONObject.NULL).put(line.isFigure)
            })
        }))
    }.toString()

    companion object {
        fun decode(raw: String): PdfPageText {
            val json = JSONObject(raw)
            val blocks = json.getJSONArray("blocks")
            return PdfPageText(json.getInt("width"), json.getInt("height"), List(blocks.length()) { index ->
                val lines = blocks.getJSONArray(index)
                PdfTextBlock(List(lines.length()) { offset ->
                    val line = lines.getJSONArray(offset)
                    val bounds = line.optJSONArray(1)?.let {
                        PageBox(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(),
                            it.getDouble(2).toFloat(), it.getDouble(3).toFloat())
                    }
                    PdfTextLine(line.getString(0), bounds, line.optBoolean(2))
                })
            }, recognized = true)
        }
    }
}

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
            val embedded = if (Build.VERSION.SDK_INT >= 35) document.embeddedLayout(page) else null
            val result = if (Build.VERSION.SDK_INT >= 35 && embedded != null && embedded.lines.isNotEmpty()) {
                val raster = document.renderForText(page, edge = 384)
                val layout = try {
                    if (raster == null) embedded
                    else document.splitEmbeddedColumns(page, embedded, embedded.columnGaps(raster)).withFigures(raster)
                } finally {
                    raster?.bitmap?.recycle()
                }
                PdfPageText(layout.width, layout.height, orderPdfText(layout), recognized = false)
            }
            else {
                val file = bookCache(book, document)?.resolve("$page.json")
                file?.let(::readCache) ?: recognize(document, page).also { text ->
                    if (file != null) writeCache(file, text)
                }
            }
            pages.put(page, result)
            result
        }
    }

    private fun bookCache(book: Book, document: PdfDocument): File? {
        val stamp = document.sourceRevision
        if (stamp == null && book.modified <= 0) return null
        return cacheDirectory.resolve("ocr2:" + "${book.id}:${book.modified}:${book.size}:$stamp".digest())
    }

    private suspend fun recognize(document: PdfDocument, page: Int): PdfPageText {
        val raster = document.renderForText(page) ?: return PdfPageText(0, 0, emptyList(), recognized = true)
        val bitmap = raster.bitmap
        try {
            kotlin.coroutines.coroutineContext.ensureActive()
            initializeRecognition(application)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                // The native task can still read the bitmap after the text window closes.
                // Keep both resources alive until its completion callback runs.
                val result = suspendCoroutine { continuation ->
                    recognizer.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                        if (task.isSuccessful) {
                            continuation.resume(task.result)
                        } else {
                            continuation.resumeWithException(task.exception ?: IllegalStateException("Text recognition was cancelled"))
                        }
                    }
                }
                val scaleX = raster.width.toFloat() / bitmap.width
                val scaleY = raster.height.toFloat() / bitmap.height
                fun line(text: String, bounds: android.graphics.Rect?): PdfTextLine = PdfTextLine(
                    text.trim(),
                    bounds?.let { PageBox(it.left * scaleX, it.top * scaleY, it.right * scaleX, it.bottom * scaleY) },
                )
                val lines = result.textBlocks.flatMap { block ->
                    if (block.lines.isEmpty()) listOf(line(block.text, block.boundingBox))
                    else block.lines.map { line(it.text, it.boundingBox) }
                }
                val layout = PdfTextLayout(raster.width, raster.height, lines).withFigures(raster)
                return PdfPageText(layout.width, layout.height, orderPdfText(layout), recognized = true)
            } finally {
                recognizer.close()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun readCache(file: File): PdfPageText? = runCatching {
        PdfPageText.decode(AtomicFile(file).readFully().toString(Charsets.UTF_8))
            .also { file.setLastModified(System.currentTimeMillis()) }
    }.getOrNull()

    private fun writeCache(file: File, text: PdfPageText) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = runCatching { atomic.startWrite() }.getOrNull() ?: return
        try {
            stream.write(text.encode().toByteArray())
            atomic.finishWrite(stream)
        } catch (_: Exception) {
            atomic.failWrite(stream)
        }
        if (writesSinceTrim++ % 16 != 0) return
        val files = cacheDirectory.walkTopDown().filter { it.isFile && it.extension in setOf("txt", "json") }.toList()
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
