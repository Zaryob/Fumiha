package io.github.zaryob.fumiha

import android.graphics.Point
import android.graphics.RectF
import java.util.Locale

/** Some scans expose only drawing symbols or a broken font mapping as embedded text. */
internal fun PdfTextLayout.hasReadableText(): Boolean {
    var letters = 0
    var missing = 0
    for (line in lines) {
        if (line.isMarginNumber(height)) continue
        for (c in line.text) {
            if (c.isLetterOrDigit()) letters++
            else if (c == '\ufffd' || c.category == CharCategory.PRIVATE_USE) missing++
        }
    }
    return letters > 0 && letters > missing
}

internal fun PdfPageText.findText(page: Int, query: String, limit: Int): List<TextTarget> = buildList {
    val needle = query.trim().replace(whitespace, " ")
    if (needle.isEmpty() || limit <= 0) return@buildList
    for (block in blocks) {
        if (block.figure != null) continue
        val lines = block.lines.map { it.text.trim().replace(whitespace, " ") }
        val wraps = if (recognized) lines.zipWithNext().mapIndexedNotNull { index, (line, next) ->
            (index + 1).takeIf { wrapsWord(line, next) }
        }.toSet() else emptySet()
        val remaining = limit - size
        val ordinary = block.findInParagraph(page, needle, lines, emptySet()).take(remaining)
        val wrapped = if (wraps.isEmpty()) emptySequence()
        else block.findInParagraph(page, needle, lines, wraps).take(remaining)
        addAll((ordinary + wrapped).sortedBy { it.first }.take(remaining).map { it.second })
        if (size == limit) break
    }
}

internal fun wrapsWord(line: String, next: String): Boolean =
    line.length >= 2 && line.last() in "-‐\u00ad" && line[line.lastIndex - 1].isLetter() &&
        next.firstOrNull()?.isLowerCase() == true

internal fun PdfPageText.speechText(): String = speechBlocks().joinToString("\n\n") { it.text }

/** Merge OCR lines by position. A native heading wins even if OCR spelled it differently. */
internal fun PdfPageText.withMissingLines(scan: PdfPageText): PdfPageText {
    val native = blocks.flatMap { it.lines }.filterNot { it.isFigure }
    val boxes = native.mapNotNull { it.bounds }
    if (boxes.isEmpty()) return this
    val missing = scan.blocks.flatMap { it.lines }.filter { line ->
        val box = line.bounds ?: return@filter false
        !line.isFigure && line.text.any(Char::isLetterOrDigit) && boxes.none {
            box.centerY in it.top..it.bottom && box.left < it.right && box.right > it.left
        }
    }
    if (missing.isEmpty()) return this
    return copy(blocks = orderPdfText(PdfTextLayout(width, height, native + missing)), recognized = true)
}

/** A paragraph as it is read aloud, with the lines of the page its characters came from. */
internal class PdfSpeechBlock(val text: String, private val lines: List<Pair<IntRange, PdfTextLine>>) {
    /**
     * Where the characters from [start] until [end] of [text] lie: the whole of the lines between,
     * and of the first and last line only the part the sentence covers. Taken whole, those two
     * marked the end of the sentence before and the start of the one after as well.
     */
    fun boxes(start: Int, end: Int): List<PageBox> = lines.mapNotNull { (range, line) ->
        if (range.isEmpty() || range.first >= end || range.last < start) return@mapNotNull null
        val shown = text.substring(range.first, range.last + 1)
        line.part(shown, (start - range.first).coerceAtLeast(0), (end - range.first).coerceAtMost(shown.length), rightToLeft)
    }

    private val rightToLeft = text.count { Character.getDirectionality(it) in RIGHT_TO_LEFT } > text.length / 3

    private companion object {
        val RIGHT_TO_LEFT = setOf(Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC)
    }
}

/**
 * Where the letters of [shown], this line's text as it is read, from [start] until [end] lie: from
 * word to word where the place of each is known, and else by their share of the line.
 */
internal fun PdfTextLine.part(shown: String, start: Int, end: Int, rightToLeft: Boolean = false): PageBox? {
    val box = bounds ?: return null
    if (start >= end || shown.isEmpty()) return null
    if (!rightToLeft && words.isNotEmpty()) {
        fun Char.counts() = !isWhitespace() && this != '\u00ad' && this != '\u200b' && this != '\ufeff'
        val sizes = words.map { word -> word.text.count { it.counts() } }
        val total = shown.count { it.counts() }
        // The hyphen of a word that goes on in the next line is left out of what is read.
        if (sizes.sum() - total in 0..1) {
            val from = shown.take(start).count { it.counts() }
            val to = from + shown.substring(start, end).count { it.counts() }
            var at = 0
            val parts = words.mapIndexedNotNull { index, word ->
                val first = at
                at += sizes[index]
                if (sizes[index] == 0 || first >= to || at <= from) return@mapIndexedNotNull null
                val left = (from - first).coerceAtLeast(0).toFloat() / sizes[index]
                val right = (to - first).coerceAtMost(sizes[index]).toFloat() / sizes[index]
                word.bounds.copy(left = word.bounds.left + word.bounds.width * left, right = word.bounds.left + word.bounds.width * right)
            }
            // As high as the line, so that a mark under it does not step up and down with the letters.
            return parts.reduceOrNull(PageBox::union)?.copy(top = box.top, bottom = box.bottom)
        }
    }
    val from = start.toFloat() / shown.length
    val to = end.toFloat() / shown.length
    return if (rightToLeft) box.copy(left = box.right - box.width * to, right = box.right - box.width * from)
    else box.copy(left = box.left + box.width * from, right = box.left + box.width * to)
}

/** A change of indentation can split a single sentence into several OCR blocks. */
private fun continuesSpeech(left: String, right: String): Boolean {
    if (left.isEmpty() || right.isEmpty()) return false
    if (left.endsWith('.')) return continuesAfterPeriod(left, right.first())
    if (left.last() in "!?…。！？") return false
    return right.first().isLowerCase() || left.last() in ",;:'’"
}

private val pageNumber = Regex("""[-–—]?\s*\d{1,4}\s*[-–—]?""")
private val softHyphens = Regex("""\u00ad(?!$)|[\u200b\ufeff]""")
private val ocrSpacing = Regex("""[\s\p{Z}]+""")
private val spaceBeforeStop = Regex(""" +(?=[.,;:!?])""")

private fun PdfTextLine.isMarginNumber(height: Int): Boolean {
    val y = bounds?.centerY ?: return false
    return (y < height * .08f || y > height * .92f) && pageNumber.matches(text.trim())
}

/** Keep the original line boxes even when a word spans two lines or blocks. */
internal fun PdfPageText.speechBlocks(running: Set<PdfTextLine> = emptySet()): List<PdfSpeechBlock> = buildList {
    val notes = footnoteLines()
    val lines = mutableListOf<Pair<String, PdfTextLine>>()
    fun flush() {
        if (lines.isEmpty()) return
        val text = StringBuilder()
        val ranges = lines.mapIndexed { index, (line, source) ->
            val next = lines.getOrNull(index + 1)?.first
            val wraps = next != null && wrapsWord(line, next)
            val start = text.length
            text.append(if (wraps) line.dropLast(1) else line)
            val range = start until text.length
            if (!wraps && next != null && line.last() !in "'’" && next.first() !in ".,;:!?") text.append(' ')
            range to source
        }
        add(PdfSpeechBlock(text.toString(), ranges))
        lines.clear()
    }
    for (block in blocks) {
        if (block.figure != null) {
            flush()
            continue
        }
        for ((index, line) in block.lines.withIndex()) {
            val clean = line.text.trim().replace(softHyphens, "").replace(ocrSpacing, " ").replace(spaceBeforeStop, "")
            if (clean.isEmpty()) continue
            val box = line.bounds
            if (line.isSpeechPageLabel(height) || line in notes || line in running) continue
            val previous = lines.lastOrNull()
            if (index == 0 && previous != null && !wrapsWord(previous.first, clean)) {
                val prior = previous.second.bounds
                val adjacent = prior == null || box == null ||
                    (box.top >= prior.top && box.top - prior.bottom < maxOf(prior.height, box.height) * 1.6f &&
                        box.left < prior.right && box.right > prior.left)
                if (!adjacent || !continuesSpeech(previous.first, clean)) flush()
            }
            lines += clean to line
        }
    }
    flush()
}

internal data class PdfSpeechSentence(
    val page: Int, val recognized: Boolean, val text: String, val boxes: List<PageBox>, val before: Boolean,
    val continuations: List<Pair<Int, PdfSpeechSentence>> = emptyList(),
)

internal fun PdfPageText.speechSentences(
    page: Int, locale: Locale, selected: Pair<Float, Float>? = null, running: Set<PdfTextLine> = emptySet(),
): List<PdfSpeechSentence> {
    val sentences = speechBlocks(running).flatMap { block ->
        speechSegments(block.text, locale).map { segment ->
            PdfSpeechSentence(page, recognized, segment.text, block.boxes(segment.start, segment.end), before = false)
        }
    }
    if (selected == null) return sentences
    val (x, y) = selected
    val chosen = sentences.indexOfFirst { sentence ->
        sentence.boxes.any { x >= it.left && x < it.right && y >= it.top && y < it.bottom }
    }
    return if (chosen <= 0) sentences else sentences.mapIndexed { i, sentence -> sentence.copy(before = i < chosen) }
}

/** Keep just the unfinished last sentence until the following page becomes available. */
internal class PdfSpeechPages {
    private var tail: PdfSpeechSentence? = null

    fun accept(page: List<PdfSpeechSentence>): List<PdfSpeechSentence> = buildList {
        val previous = tail
        tail = null
        val first = page.firstOrNull()
        if (previous != null && first != null &&
            (wrapsWord(previous.text, first.text) || continuesSpeech(previous.text, first.text))
        ) {
            val left = when {
                wrapsWord(previous.text, first.text) -> previous.text.dropLast(1)
                previous.text.last() in "'’" -> previous.text
                else -> previous.text + " "
            }
            add(previous.copy(
                text = left + first.text,
                continuations = previous.continuations + (left.length to first),
            ))
            addAll(page.subList(1, page.size))
        } else {
            if (previous != null) add(previous)
            addAll(page)
        }
        if (page.isNotEmpty()) {
            val last = last().text
            if (last.length < 700 && (last.last() !in ".!?…。！？" || continuesAfterPeriod(last))) {
                tail = removeAt(lastIndex)
            }
        }
    }
}

private fun PdfTextBlock.findInParagraph(
    page: Int,
    needle: String,
    lines: List<String>,
    wraps: Set<Int>,
): Sequence<Pair<Int, TextTarget>> = sequence {
    val text = StringBuilder()
    val joins = mutableListOf<Int>()
    val ranges = lines.mapIndexed { index, line ->
        val start = text.length
        text.append(if (index + 1 in wraps) line.dropLast(1) else line)
        val range = start until text.length
        if (index + 1 in wraps) joins.add(text.length) else text.append(' ')
        range
    }
    val paragraph = text.toString().trimEnd()
    var match = paragraph.indexOf(needle, ignoreCase = true)
    while (match >= 0) {
        val end = match + needle.length
        if (joins.isEmpty() || joins.any { it > match && it < end }) {
            val matchingLines = ranges.indices.filter { !ranges[it].isEmpty() && ranges[it].first < end && ranges[it].last >= match }
            val bounds = matchingLines.mapNotNull { index ->
                val line = this@findInParagraph.lines[index]
                // Without the place of each word the whole line is shown rather than a guess at a part of it.
                if (line.words.isEmpty()) line.bounds?.rect()
                else line.part(lines[index], (match - ranges[index].first).coerceAtLeast(0), (end - ranges[index].first).coerceAtMost(lines[index].length))?.rect()
            }
            val excerpt = paragraph.substring((match - 42).coerceAtLeast(0), (end + 48).coerceAtMost(paragraph.length))
            yield((matchingLines.firstOrNull() ?: 0) to TextTarget(page, excerpt, boxes = bounds))
        }
        match = paragraph.indexOf(needle, startIndex = end, ignoreCase = true)
    }
}

internal fun PdfPageText.selectText(page: Int, from: Point, to: Point): TextTarget? {
    val point = from == to
    val area = RectF(minOf(from.x, to.x) - 4f, minOf(from.y, to.y) - 4f,
        maxOf(from.x, to.x) + 4f, maxOf(from.y, to.y) + 4f)
    val textLines = blocks.asSequence().filter { it.figure == null }.flatMap { it.lines.asSequence() }
    val words = textLines.flatMap { it.words.asSequence() }.filter { RectF.intersects(area, it.bounds.rect()) }.toList()
    if (words.isNotEmpty()) {
        val selection = if (point) listOf(words.minBy { word ->
            val box = word.bounds
            val dx = ((box.left + box.right) / 2 - from.x)
            val dy = box.centerY - from.y
            dx * dx + dy * dy
        }) else words
        return TextTarget(page, selection.joinToString(" ") { it.text }, boxes = selection.map { it.bounds.rect() })
    }
    val lines = textLines.mapNotNull { line -> line.bounds?.rect()?.let { line.text to it } }
        .filter { (_, box) -> RectF.intersects(area, box) }
        .toList()
    val selection = if (point) listOfNotNull(lines.minByOrNull { (_, box) -> kotlin.math.abs(box.centerY() - from.y) })
    else lines
    if (selection.isEmpty()) return null
    return TextTarget(page, selection.joinToString(" ") { it.first }, boxes = selection.map { it.second })
}

private val whitespace = Regex("\\s+")

/** Letters only Turkish writes among the Latin alphabets; a recognised page with a few of them is Turkish. */
private const val TURKISH_ONLY = "şğıİŞĞ"
private val ocrToken = Regex("""[^\s.,;:!?"'’()\[\]]+""")

/**
 * The page as a Turkish reader wrote it, where the recognition, which knows the alphabet but not the
 * language, misread one of its letters: a dotless ı taken for the digit 1, a Hungarian ű or ő for ü
 * or ö, a capital Ş or Ç read small at the head of a word in capitals. With the Turkish [words] at
 * hand a dotless ı that was not seen at all, or seen as an i, is restored where only one word can have
 * been meant. A word changes in its line as it does by itself, so every word keeps its place.
 */
internal fun PdfPageText.withTurkishLetters(words: TurkishWords? = null): PdfPageText {
    if (!recognized) return this
    val lines = blocks.flatMap { it.lines }
    if (lines.sumOf { line -> line.text.count { it in TURKISH_ONLY } } < 3) return this
    return copy(blocks = blocks.map { block ->
        PdfTextBlock(block.lines.map { line ->
            line.copy(text = turkishOcrFixes(line.text, words), words = line.words.map { it.copy(text = turkishOcrFixes(it.text, words)) })
        })
    })
}

internal fun turkishOcrFixes(text: String, words: TurkishWords? = null): String {
    val letters = text.map { when (it) { 'ű' -> 'ü'; 'ő' -> 'ö'; 'Ű' -> 'Ü'; 'Ő' -> 'Ö'; else -> it } }.joinToString("")
    return ocrToken.replace(letters) { found ->
        val word = turkishWord(found.value)
        words?.restoreDotlessI(word) ?: word
    }
}

private fun turkishWord(word: String): String {
    var fixed = word
    val letters = fixed.indices.filter { fixed[it].isLetter() }
    // A word of letters with a 1 beside a small one: no number is written so.
    if (letters.size >= 2 && '1' in fixed && fixed.none { it.isDigit() && it != '1' }) {
        fixed = String(CharArray(fixed.length) { i ->
            val beside = fixed.getOrNull(i - 1)?.isLowerCase() == true || fixed.getOrNull(i + 1)?.isLowerCase() == true
            if (fixed[i] == '1' && beside) 'ı' else fixed[i]
        })
    }
    if (letters.size >= 3 && fixed[letters[0]].isLowerCase() && letters.drop(1).all { fixed[it].isUpperCase() }) {
        val first = letters[0]
        val capital = if (fixed[first] == 'i') 'İ' else fixed[first].uppercaseChar()
        fixed = fixed.substring(0, first) + capital + fixed.substring(first + 1)
    }
    return fixed
}
