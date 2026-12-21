package io.github.zaryob.fumiha.pdf

import android.graphics.PointF
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.annotation.VisibleForTesting
import io.legere.pdfiumandroid.PdfDocument as PdfiumDocument
import io.legere.pdfiumandroid.PdfPage
import io.legere.pdfiumandroid.PdfTextPage
import io.legere.pdfiumandroid.PdfiumCore
import java.io.Closeable

/**
 * The text a PDF carries in itself, on the Android versions whose own PDF renderer draws a page but
 * does not give its words, which is all before 15. There every page was recognized from its picture,
 * and an undotted ı or an italic line came out as other words. Pages are still drawn by Android.
 */
internal class PdfiumText(private val file: () -> ParcelFileDescriptor?) : Closeable {
    private var document: PdfiumDocument? = null
    private var failed = false
    private var closed = false
    private val layouts = LruCache<Int, PdfTextLayout>(8)

    /** The page's lines and words where they stand on it, or null when the file does not give them. */
    @Synchronized
    fun layout(page: Int): PdfTextLayout? {
        layouts.get(page)?.let { return it }
        return read(page) { shown, text ->
            val count = text.textPageCountChars().coerceIn(0, MAX_LETTERS)
            val place = shown.place()
            val letters = CharArray(count) { text.textPageGetUnicode(it) }
            val boxes = Array(count) { at ->
                if (letters[at].isWhitespace()) null else text.textPageGetCharBox(at)?.let { place(it.left, it.top, it.right, it.bottom) }
            }
            PdfTextLayout(shown.getPageWidthPoint(), shown.getPageHeightPoint(), linesOf(letters, boxes))
        }?.also { layouts.put(page, it) }
    }

    /** Whether [words] may stand on the page; far quicker than its [layout]. */
    @Synchronized
    fun mayHold(page: Int, words: String): Boolean {
        val plain = read(page) { _, text -> text.textPageGetText(0, text.textPageCountChars().coerceIn(0, MAX_LETTERS)) } ?: return false
        fun packed(value: String) = value.filterNot { it.isWhitespace() || it in HYPHENS }
        return packed(plain).contains(packed(words), ignoreCase = true)
    }

    private fun <T> read(page: Int, block: (PdfPage, PdfTextPage) -> T?): T? {
        if (closed || failed) return null
        return try {
            val open = document ?: file()?.let { descriptor ->
                try {
                    PdfiumCore().newDocument(descriptor)
                } catch (error: Throwable) {
                    descriptor.close()
                    throw error
                }
            }?.also { document = it }
            if (open == null) {
                failed = true
                return null
            }
            open.openPage(page - 1)?.use { shown -> shown.openTextPage().use { block(shown, it) } }
        } catch (error: LinkageError) {
            // No library for this processor: the pages are recognized, as they were.
            failed = true
            null
        } catch (error: Exception) {
            android.util.Log.w("Fumiha", "Could not read the text of PDF page $page", error)
            if (document == null) failed = true
            null
        }
    }

    /** From the page's own measure, which counts upwards and may be turned or cut, to the page as it is shown. */
    private fun PdfPage.place(): (Float, Float, Float, Float) -> PageBox {
        val width = getPageWidthPoint() * FINE
        val height = getPageHeightPoint() * FINE
        fun at(x: Double, y: Double) = mapPageCoordsToDevice(0, 0, width, height, 0, x, y).let { PointF(it.x / FINE.toFloat(), it.y / FINE.toFloat()) }
        val zero = at(0.0, 0.0)
        val right = at(SPAN, 0.0)
        val up = at(0.0, SPAN)
        fun x(a: Float, b: Float) = zero.x + ((right.x - zero.x) * a + (up.x - zero.x) * b) / SPAN.toFloat()
        fun y(a: Float, b: Float) = zero.y + ((right.y - zero.y) * a + (up.y - zero.y) * b) / SPAN.toFloat()
        return { a, b, c, d ->
            val xs = listOf(x(a, b), x(c, d))
            val ys = listOf(y(a, b), y(c, d))
            PageBox(xs.min(), ys.min(), xs.max(), ys.max())
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        layouts.evictAll()
        document?.close()
        document = null
    }

    companion object {
        /** Reads with Pdfium where Android could do it itself, to try what older versions get. */
        @VisibleForTesting @Volatile var always = false

        val needed get() = always || Build.VERSION.SDK_INT < 35

        private const val MAX_LETTERS = 60_000
        private const val FINE = 16
        private const val SPAN = 1_000.0
    }
}

/** Pdfium writes the hyphen of a word broken at a line's end in signs of its own. */
private val BROKEN = setOf('\u0002', '￾')
private val HYPHENS = BROKEN + setOf('-', '‐', '­')
private val LIGATURES = mapOf('ﬀ' to "ff", 'ﬁ' to "fi", 'ﬂ' to "fl", 'ﬃ' to "ffi", 'ﬄ' to "ffl", 'ﬅ' to "st", 'ﬆ' to "st")

/**
 * The lines of a page from its letters and the place of each. A line ends where the file says so,
 * and where the next letter stands on another height: after a broken word no end is given.
 */
internal fun linesOf(letters: CharArray, boxes: Array<PageBox?>): List<PdfTextLine> {
    val heights = boxes.mapNotNull { it?.height?.takeIf { height -> height > 0f } }.sorted()
    val usual = heights.getOrNull(heights.size / 2) ?: return emptyList()
    val lines = ArrayList<PdfTextLine>()
    val words = ArrayList<PdfTextWord>()
    val word = StringBuilder()
    var around: PageBox? = null
    var middle: Float? = null
    var before: PageBox? = null
    fun endWord() {
        around?.let { box -> if (word.isNotEmpty()) words += PdfTextWord(word.toString(), box) }
        word.clear()
        around = null
    }
    fun endLine() {
        endWord()
        if (words.isNotEmpty()) {
            lines += PdfTextLine(words.joinToString(" ") { it.text }, words.map { it.bounds }.reduce(PageBox::union), words = words.toList())
        }
        words.clear()
        middle = null
        before = null
    }
    for (at in letters.indices) {
        val letter = letters[at]
        if (letter == '\n' || letter == '\r') {
            endLine()
            continue
        }
        if (letter.isWhitespace() || letter == '\u0000') {
            endWord()
            continue
        }
        val box = boxes[at]
        if (box != null && box.height > 0f) {
            val known = middle
            if (known != null && kotlin.math.abs(box.centerY - known) > usual * LINE_STEP) {
                // Letters one under another are a line that is turned, as beside a table.
                val turned = before?.let { kotlin.math.abs((it.left + it.right) - (box.left + box.right)) / 2 < usual } == true
                if (turned) middle = box.centerY else endLine()
            }
            // A quotation mark or a full stop stands off the middle; the letters after it set it right.
            middle = middle?.let { (it * 3 + box.centerY) / 4 } ?: box.centerY
            before = box
            around = around?.union(box) ?: box
        }
        if (letter in BROKEN) word.append('-') else word.append(LIGATURES[letter] ?: letter)
    }
    endLine()
    return lines
}

private const val LINE_STEP = 1.6f

/** Splits lines that run across the gap between two columns, where [gaps] were seen on the page. */
internal fun PdfTextLayout.splitAtGaps(gaps: Map<Int, PdfRowGap>): PdfTextLayout = if (gaps.isEmpty()) this else copy(
    lines = lines.flatMapIndexed { index, line ->
        val gap = gaps[index] ?: return@flatMapIndexed listOf(line)
        val (left, right) = line.words.partition { it.bounds.right <= gap.left + 5f }
        if (left.isEmpty() || right.isEmpty() || right.any { it.bounds.left < gap.right - 5f }) return@flatMapIndexed listOf(line)
        listOf(left, right).map { part -> PdfTextLine(part.joinToString(" ") { it.text }, part.map { it.bounds }.reduce(PageBox::union), words = part) }
    },
)

/**
 * The words from the one nearest [from] until the one nearest [to], in the order they are read, as
 * a selection runs on through lines. Null when neither end is near a word.
 */
internal fun PdfTextLayout.passage(from: Pair<Float, Float>, to: Pair<Float, Float>): List<PdfTextWord>? {
    val words = orderPdfText(this).flatMap { block -> block.lines.flatMap { it.words } }
    fun PageBox.away(point: Pair<Float, Float>): Float {
        val dx = maxOf(left - point.first, 0f, point.first - right)
        val dy = maxOf(top - point.second, 0f, point.second - bottom)
        // The line comes before the place in it: a finger beside a line means that line.
        return dx + dy * 4
    }
    fun nearest(point: Pair<Float, Float>) = words.indices.minByOrNull { words[it].bounds.away(point) }?.takeIf { words[it].bounds.away(point) < REACH }
    val first = nearest(from)
    val last = nearest(to)
    if (first == null && last == null) return null
    val a = first ?: checkNotNull(last)
    val b = last ?: a
    return words.subList(minOf(a, b), maxOf(a, b) + 1)
}

private const val REACH = 48f
