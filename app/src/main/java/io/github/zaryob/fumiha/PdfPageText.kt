package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.util.AtomicFile
import android.util.LruCache
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.engine.firstLetterIsSmall
import io.github.zaryob.fumiha.engine.letterIsDotless
import io.github.zaryob.fumiha.engine.looksLikeTurkishOcrPage
import io.github.zaryob.fumiha.engine.mayOpenWithSmallI
import io.github.zaryob.fumiha.engine.restoreDotlessI
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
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
    val hasWordBounds: Boolean = false,
) {
    val text by lazy(LazyThreadSafetyMode.PUBLICATION) {
        blocks.filter { it.figure == null }.joinToString("\n\n") { it.text }
    }

    fun encode() = JSONObject().apply {
        put("width", width)
        put("height", height)
        put("hasWordBounds", hasWordBounds)
        put("blocks", JSONArray(blocks.map { block ->
            JSONArray(block.lines.map { line ->
                JSONArray().put(line.text).put(line.bounds?.let {
                    JSONArray(listOf(it.left, it.top, it.right, it.bottom))
                } ?: JSONObject.NULL).put(line.isFigure).put(JSONArray(line.words.map { word ->
                    JSONArray(listOf(word.text, word.bounds.left, word.bounds.top, word.bounds.right, word.bounds.bottom))
                }))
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
                    val words = line.optJSONArray(3)
                    PdfTextLine(line.getString(0), bounds, line.optBoolean(2), List(words?.length() ?: 0) { i ->
                        val word = checkNotNull(words).getJSONArray(i)
                        PdfTextWord(word.getString(0), PageBox(word.getDouble(1).toFloat(), word.getDouble(2).toFloat(),
                            word.getDouble(3).toFloat(), word.getDouble(4).toFloat()))
                    })
                })
            }, recognized = true, hasWordBounds = json.optBoolean("hasWordBounds"))
        }
    }
}

internal enum class PdfOcrPage { Cached, Recognized, Empty }

internal class PdfOcrBatch(private val application: Context) : Closeable {
    private var recognizer: TextRecognizer? = null

    suspend fun process(bitmap: Bitmap): Text {
        val engine = recognizer ?: run {
            initializeRecognition(application)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also { recognizer = it }
        }
        // The callback owns the bitmap until the native task completes, even if the caller cancels.
        return suspendCoroutine { continuation ->
            engine.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                if (task.isSuccessful) continuation.resume(task.result)
                else continuation.resumeWithException(task.exception ?: IllegalStateException("Text recognition was cancelled"))
            }
        }
    }

    override fun close() {
        recognizer?.close()
        recognizer = null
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

/** Recognized pages cost too much to be swept away with the cache when the phone runs short of room. */
internal fun recognizedPages(context: Context): File {
    val kept = context.noBackupFilesDir.resolve("pdf-text")
    if (!kept.exists()) context.cacheDir.resolve("pdf-text").takeIf(File::isDirectory)?.renameTo(kept)
    return kept
}

internal class PdfPageTextReader(context: Context, private val cacheDirectory: File) {
    private val application = context.applicationContext
    private val mutex = Mutex()
    private val pages = LruCache<Int, PdfPageText>(12)
    private var activeDocument: FixedPageDocument? = null
    private var writesSinceTrim = 0

    fun ocrBatch() = PdfOcrBatch(application)

    /** Drops the pages' text kept in memory; what was recognised stays in the files on disk. */
    fun trimMemory() = pages.evictAll()

    /**
     * Fast path for reflow: returns embedded PDF text or already-cached OCR text without running
     * ML Kit on an unrecognized scanned page (returns null instead).
     */
    suspend fun readEmbeddedOrCached(book: Book, document: PdfDocument, page: Int): PdfPageText? = withContext(Dispatchers.IO) {
        mutex.withLock {
            activate(document)
            pages.get(page)?.let { return@withLock it }
            val embedded = document.embeddedLayout(page)
            if (embedded != null && embedded.hasReadableText()) {
                val raster = document.renderForText(page, edge = 384)
                val layout = try {
                    if (raster == null) embedded
                    else document.splitEmbeddedColumns(page, embedded, embedded.columnGaps(raster)).withFigures(raster)
                } finally {
                    raster?.bitmap?.recycle()
                }
                return@withLock PdfPageText(layout.width, layout.height, orderPdfText(layout), recognized = false)
                    .also { pages.put(page, it) }
            }
            val file = bookCache(book, document).resolve("$page.json")
            readCache(file)?.also { pages.put(page, it) }
        }
    }

    suspend fun read(book: Book, document: PdfDocument, page: Int, batch: PdfOcrBatch? = null): PdfPageText = withContext(Dispatchers.IO) {
        mutex.withLock {
            activate(document)
            pages.get(page)?.let { return@withLock it }
            val embedded = document.embeddedLayout(page)
            val result = if (embedded != null && embedded.hasReadableText()) {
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
                val file = bookCache(book, document).resolve("$page.json")
                readCache(file) ?: recognize(document, page, batch).also { text ->
                    writeCache(file, text)
                }
            }
            pages.put(page, result)
            result
        }
    }

    private suspend fun readForSpeech(book: Book, document: PdfDocument, page: Int, batch: PdfOcrBatch? = null): PdfPageText {
        val text = read(book, document, page, batch)
        // A scanned body can have just a selectable heading or footer. Leave ordinary illustrated
        // pages alone, and keep the native text if the scan adds nothing.
        if (text.recognized || text.blocks.none { it.figure != null } || text.text.length > 160) return text
        return try {
            text.withMissingLines(readInkOcr(book, document, page, batch))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.w("Fumiha", "Could not supplement PDF page $page", error)
            text
        }
    }

    /** Preprocess one page ahead, keeping one recognizer for the whole reading. */
    fun speechPages(book: Book, document: PdfDocument, start: Int, locale: Locale, selected: Pair<Float, Float>?) =
        flow {
            if (start !in 1..document.timeline.pages) return@flow
            ocrBatch().use { batch ->
                val pages = PdfSpeechPages()
                suspend fun load(page: Int): Pair<PdfPageText, PdfSpeechMargins>? = try {
                    val text = readForSpeech(book, document, page, batch)
                    text to PdfSpeechMargins(text, book.title, book.author)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    android.util.Log.w("Fumiha", "Could not read PDF page $page for speech", error)
                    null
                }
                // A running head can alternate between the book and the chapter. Remember two pages
                // of labels. Only wait for the next scan if a new candidate needs confirming.
                var previous = emptySet<Pair<String, String>>()
                var earlier = previous
                var current = load(start)
                for (page in start..document.timeline.pages) {
                    val margins = current?.second
                    val neighbours = earlier + previous
                    val more = page < document.timeline.pages
                    val peek = more && margins != null && !neighbours.containsAll(margins.keys)
                    val next = if (peek) load(page + 1) else null
                    val running = margins?.omitted(neighbours + next?.second?.keys.orEmpty()).orEmpty()
                    val selectedPoint = selected.takeIf { page == start }
                    emit(pages.accept(current?.first?.speechSentences(page, locale, selectedPoint, running).orEmpty()))
                    earlier = previous
                    previous = margins?.keys.orEmpty()
                    current = if (more && !peek) load(page + 1) else next
                }
                emit(pages.accept(emptyList()))
            }
        }.flowOn(Dispatchers.IO).buffer(1)

    suspend fun speechText(book: Book, document: PdfDocument, page: Int): String = try {
        readForSpeech(book, document, page).speechText()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        android.util.Log.w("Fumiha", "Could not read PDF page $page for speech", error)
        ""
    }

    suspend fun cachedPage(book: Book, document: PdfDocument, page: Int): PdfPageText? = withContext(Dispatchers.IO) {
        val local = mutex.withLock { pages.get(page).takeIf { activeDocument === document } }
        local?.takeIf { it.recognized } ?: readCache(bookCache(book, document).resolve("$page.json"), touch = false)
    }

    suspend fun readInkOcr(book: Book, document: FixedPageDocument, page: Int, batch: PdfOcrBatch? = null): PdfPageText = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (document is PdfDocument) {
                val file = bookCache(book, document).resolve("$page.json")
                readCache(file)?.takeIf(PdfPageText::hasWordBounds) ?: recognize(document, page, batch).also { result ->
                    writeCache(file, result)
                    if (activeDocument === document && pages.get(page)?.recognized == true) pages.put(page, result)
                }
            } else {
                activate(document)
                pages.get(page) ?: run {
                    // A comic or a DjVu book is known by its entry in the library alone.
                    val file = if (book.modified > 0) keptPages(book, "${document::class.simpleName}").resolve("$page.json") else null
                    file?.let { readCache(it) } ?: recognize(document, page).also { result -> file?.let { writeCache(it, result) } }
                }.also { pages.put(page, it) }
            }
        }
    }

    suspend fun prepareOcrPage(
        book: Book, document: PdfDocument, page: Int, batch: PdfOcrBatch,
        options: PdfOcrOptions = PdfOcrOptions(),
    ): PdfOcrPage = withContext(Dispatchers.IO) {
        require(page in 1..document.timeline.pages)
        mutex.withLock {
            val file = bookCache(book, document).resolve("$page.json")
            if (!options.force && options.mode == PdfOcrMode.AUTO) {
                if (readCache(file) != null) return@withLock PdfOcrPage.Cached
                val legacy = legacyPrefix(book, document)?.let { cacheDirectory.resolve((it + page).digest() + ".txt") }
                if (legacy?.isFile == true && readLegacy(legacy) != null) {
                    legacy.setLastModified(System.currentTimeMillis())
                    return@withLock PdfOcrPage.Cached
                }
            }
            val result = recognize(document, page, batch, options)
            if (!writeCache(file, result)) throw IOException("Could not cache recognized PDF text")
            if (activeDocument === document && pages.get(page)?.recognized == true) pages.put(page, result)
            if (result.text.isBlank()) PdfOcrPage.Empty else PdfOcrPage.Recognized
        }
    }

    suspend fun ocrCoverage(book: Book, document: PdfDocument): List<IntRange> = withContext(Dispatchers.IO) {
        val cache = cacheSnapshot(book, document)
        groupPdfPages(cache.indices.filter { page ->
            coroutineContext.ensureActive()
            cache.content(page)?.text?.isNotBlank() ?: (cache.legacyText(page)?.isNotBlank() == true)
        })
    }

    suspend fun searchCached(
        book: Book, document: PdfDocument, query: String, nativeHits: List<TextTarget>, limit: Int,
    ): List<TextTarget> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val cache = cacheSnapshot(book, document)
        val nativeByPage = nativeHits.groupBy { it.page }
        buildList {
            for (page in cache.indices) {
                coroutineContext.ensureActive()
                if (size == limit) break
                val native = nativeByPage[page].orEmpty()
                val content = cache.content(page)
                if (content != null) {
                    addAll(content.findText(page, query, limit + native.size).asSequence()
                        .filterNot { hit -> native.any { overlapsNativeHit(hit, it) } }
                        .take(limit - size).toList())
                } else if (native.isEmpty()) cache.legacyText(page)?.let { text ->
                    val at = text.indexOf(query, ignoreCase = true)
                    if (at >= 0) add(TextTarget(page,
                        text.substring((at - 42).coerceAtLeast(0), (at + query.length + 48).coerceAtMost(text.length)),
                        needsOcrAnchor = true))
                }
            }
        }
    }

    private fun activate(document: FixedPageDocument) {
        if (activeDocument === document) return
        pages.evictAll()
        activeDocument = document
    }

    private suspend fun cacheSnapshot(book: Book, document: PdfDocument): CacheSnapshot = mutex.withLock {
        val memory = if (activeDocument === document) pages.snapshot().filterValues { it.recognized } else emptyMap()
        val allFiles = earlierCache(book, document, 2).listFiles().orEmpty().asList() +
            bookCache(book, document).listFiles().orEmpty().asList()
        val files = allFiles.mapNotNull { file ->
            val page = file.nameWithoutExtension.toIntOrNull()
            if (file.extension == "json" && page != null) page to file else null
        }.toMap()
        CacheSnapshot(memory, files, legacyPages(book, document, memory.keys + files.keys), document.timeline.pages)
    }

    private inner class CacheSnapshot(
        private val memory: Map<Int, PdfPageText>, private val files: Map<Int, File>,
        private val legacy: Map<Int, File>, pageCount: Int,
    ) {
        val indices = (memory.keys + files.keys + legacy.keys).filter { it in 1..pageCount }.sorted()
        fun content(page: Int) = memory[page] ?: files[page]?.let { readCache(it, touch = false) }
        fun legacyText(page: Int) = legacy[page]?.let(::readLegacy)
    }

    private fun readLegacy(file: File): String? = runCatching { file.readText() }.getOrNull()

    private fun legacyPrefix(book: Book, document: PdfDocument): String? {
        val stamp = document.sourceRevision
        if (stamp == null && book.modified <= 0) return null
        return "ocr1:${book.id}:${book.modified}:${book.size}:$stamp:"
    }

    private suspend fun legacyPages(book: Book, document: PdfDocument, ignored: Set<Int>): Map<Int, File> {
        val prefix = legacyPrefix(book, document) ?: return emptyMap()
        val files = cacheDirectory.listFiles { file -> file.isFile && file.extension == "txt" }.orEmpty()
            .associateBy { it.nameWithoutExtension }
        if (files.isEmpty()) return emptyMap()
        val context = coroutineContext
        return buildMap {
            for (page in 1..document.timeline.pages) {
                context.ensureActive()
                if (page in ignored) continue
                val file = files[(prefix + page).digest()] ?: continue
                put(page, file)
            }
        }
    }

    private fun bookCache(book: Book, document: PdfDocument): File {
        val stamp = document.sourceStamp ?: if (book.modified <= 0) document.sessionCacheKey else null
        val kept = keptPages(book, stamp)
        if (!kept.exists()) earlierCache(book, document, 3).takeIf(File::isDirectory)?.renameTo(kept)
        return kept
    }

    private fun keptPages(book: Book, stamp: String?) =
        cacheDirectory.resolve("ocr4:" + "${book.id}:${book.modified}:${book.size}:$stamp".digest())

    /** Where earlier versions kept a book's pages. */
    private fun earlierCache(book: Book, document: PdfDocument, version: Int): File {
        val stamp = document.sourceRevision ?: if (book.modified <= 0) document.sessionCacheKey else null
        return cacheDirectory.resolve("ocr$version:" + "${book.id}:${book.modified}:${book.size}:$stamp".digest())
    }

    private suspend fun recognize(
        document: FixedPageDocument, page: Int, batch: PdfOcrBatch? = null,
        options: PdfOcrOptions = PdfOcrOptions(),
    ): PdfPageText = recognizeAsIs(document, page, batch, options).withTurkishLetters(turkishWords())

    private fun turkishWords() = TurkishDictionary.get(application)

    private suspend fun recognizeAsIs(
        document: FixedPageDocument, page: Int, batch: PdfOcrBatch?, options: PdfOcrOptions,
    ): PdfPageText {
        val raster = document.renderForText(page) ?: throw IOException("PDF page is unavailable")
        val bitmap = raster.bitmap
        try {
            coroutineContext.ensureActive()
            val division = when (options.mode) {
                PdfOcrMode.AUTO -> if (document is PdfDocument) detectPdfOcrDivision(bitmap) else null
                PdfOcrMode.SINGLE -> null
                PdfOcrMode.SPREAD -> options.divisionPercent.coerceIn(20, 80) / 100f
            }
            val wholePage = if (options.mode == PdfOcrMode.SPREAD && document is PdfDocument) null
            else recognizeLines(bitmap, raster.width, raster.height, 0, batch)
            if (options.mode == PdfOcrMode.AUTO && document is PdfDocument &&
                wholePage != null && raster.width > raster.height * 1.15f) {
                val split = pdfOcrSplitPoint(raster.width, division ?: .5f)
                val ordered = orderSeparatedOcrLines(raster.width, raster.height, split, wholePage)
                if (ordered != null) return PdfPageText(raster.width, raster.height, ordered, recognized = true, hasWordBounds = true)
            }
            if (document is PdfDocument && division != null && raster.width > 1) {
                val split = pdfOcrSplitPoint(raster.width, division)
                val blocks = buildList {
                    for ((left, right) in listOf(0 to split, split to raster.width)) {
                        coroutineContext.ensureActive()
                        val cropped = document.renderOcrRegion(page, left, right)
                            ?: throw IOException("PDF region is unavailable")
                        try {
                            val lines = recognizeLines(cropped, right - left, raster.height, left, batch)
                            addAll(orderPdfText(PdfTextLayout(raster.width, raster.height, lines)))
                        } finally {
                            cropped.recycle()
                        }
                    }
                }
                return PdfPageText(raster.width, raster.height, blocks, recognized = true, hasWordBounds = true)
            }
            val lines = wholePage ?: recognizeLines(bitmap, raster.width, raster.height, 0, batch)
            val layout = PdfTextLayout(raster.width, raster.height, lines)
            val ordered = orderPdfText(if (document is PdfDocument) layout.withFigures(raster) else layout)
            return PdfPageText(layout.width, layout.height, ordered, recognized = true, hasWordBounds = true)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun recognizeLines(
        bitmap: Bitmap, width: Int, height: Int, left: Int, batch: PdfOcrBatch?,
    ): List<PdfTextLine> {
        val result = batch?.process(bitmap) ?: ocrBatch().use { it.process(bitmap) }
        val scaleX = width.toFloat() / bitmap.width
        val scaleY = height.toFloat() / bitmap.height
        fun scaled(bounds: android.graphics.Rect?) = bounds?.let {
            PageBox(left + it.left * scaleX, it.top * scaleY, left + it.right * scaleX, it.bottom * scaleY)
        }
        val dictionary = if (looksLikeTurkishOcrPage(result.textBlocks.flatMap { it.lines }.map { it.text })) turkishWords() else null
        return result.textBlocks.flatMap { block ->
            // A block begins a paragraph, and so a sentence.
            var before: String? = null
            if (block.lines.isEmpty()) listOf(PdfTextLine(block.text.trim(), scaled(block.boundingBox)))
            else block.lines.map { line ->
                var text = line.text
                var from = 0
                val words = line.elements.mapNotNull { word ->
                    var seen = word.text
                    val at = text.indexOf(seen, from)
                    val previous = before
                    before = seen
                    if (at >= 0 && mayOpenWithSmallI(seen, previous, dictionary) && bitmap.firstLetterIsSmall(line.boundingBox, word.boundingBox)) {
                        seen = "ı" + seen.substring(1)
                        text = text.substring(0, at) + seen + text.substring(at + seen.length)
                    }
                    val letters = word.symbols
                    if (at >= 0 && dictionary != null && letters.joinToString("") { it.text } == seen) {
                        val read = restoreDotlessI(seen, dictionary) { bitmap.letterIsDotless(line.boundingBox, word.boundingBox, letters[it].boundingBox) }
                        if (read != seen) {
                            seen = read
                            text = text.substring(0, at) + seen + text.substring(at + seen.length)
                        }
                    }
                    if (at >= 0) from = at + seen.length
                    scaled(word.boundingBox)?.let { PdfTextWord(seen, it) }
                }
                PdfTextLine(text.trim(), scaled(line.boundingBox), words = words)
            }
        }
    }

    private fun readCache(file: File, touch: Boolean = true): PdfPageText? = runCatching {
        if (!file.isFile) return null
        // What was recognised before the letters were looked over is looked over as it is read.
        PdfPageText.decode(AtomicFile(file).readFully().toString(Charsets.UTF_8)).withTurkishLetters(turkishWords())
            .also { if (touch) file.setLastModified(System.currentTimeMillis()) }
    }.getOrNull()

    private fun writeCache(file: File, text: PdfPageText): Boolean {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = runCatching { atomic.startWrite() }.getOrNull() ?: return false
        try {
            stream.write(text.encode().toByteArray())
            atomic.finishWrite(stream)
        } catch (_: Exception) {
            atomic.failWrite(stream)
            return false
        }
        if (writesSinceTrim++ % 64 != 0) return true
        val files = cacheDirectory.walkTopDown().filter { it.isFile && it.extension in setOf("txt", "json") }.toList()
        var size = files.sumOf { it.length() }
        for (old in files.sortedBy { it.lastModified() }) {
            if (size <= KEPT_BYTES) break
            val bytes = old.length()
            if (old.delete()) size -= bytes
        }
        return true
    }

}

/** Recognizing a page takes seconds, and its text some tens of kilobytes: room for a few thousand pages. */
private const val KEPT_BYTES = 128L * 1024 * 1024

private fun overlapsNativeHit(recognized: TextTarget, native: TextTarget): Boolean =
    recognized.boxes.isNotEmpty() && recognized.boxes.all { line ->
        native.boxes.any { box -> RectF.intersects(line, box) }
    }

internal fun groupPdfPages(sortedPages: List<Int>): List<IntRange> = buildList {
    for (page in sortedPages) {
        val previous = lastOrNull()
        if (previous != null && page == previous.last + 1) set(lastIndex, previous.first..page)
        else add(page..page)
    }
}

/** Whether a word's first letter is as low as a small letter, measured in the scan's pixels. */
internal fun Bitmap.firstLetterIsSmall(line: android.graphics.Rect?, word: android.graphics.Rect?): Boolean =
    word != null && measureLetters(line, word) { ink, top, bottom, left, right ->
        firstLetterIsSmall(ink, top, bottom, left, right, word.left.coerceIn(left, right), word.right.coerceIn(left, right))
    }

internal fun Bitmap.letterIsDotless(line: android.graphics.Rect?, word: android.graphics.Rect?, letter: android.graphics.Rect?): Boolean =
    letter != null && measureLetters(line, word) { ink, top, bottom, left, right ->
        letterIsDotless(ink, top, bottom, left, right, letter.left.coerceIn(left, right), letter.right.coerceIn(left, right))
    }

private fun Bitmap.measureLetters(
    line: android.graphics.Rect?, word: android.graphics.Rect?,
    measure: (ink: (Int, Int) -> Boolean, top: Int, bottom: Int, left: Int, right: Int) -> Boolean,
): Boolean {
    if (line == null || word == null) return false
    val top = line.top.coerceIn(0, height)
    val bottom = line.bottom.coerceIn(top, height)
    // Close to the word, so that a page scanned a little askew still has its letters level.
    val reach = (bottom - top) * 3
    val left = maxOf(line.left, word.left - reach).coerceIn(0, width)
    val right = minOf(line.right, word.right + reach).coerceIn(left, width)
    val span = right - left
    if (span <= 0 || bottom <= top) return false
    val pixels = IntArray(span * (bottom - top))
    getPixels(pixels, 0, span, left, top, span, bottom - top)
    val light = IntArray(pixels.size) { val c = pixels[it]; (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 }
    val cut = (light.min() + light.max()) / 2
    return measure({ x, y -> light[(y - top) * span + x - left] < cut }, top, bottom, left, right)
}
