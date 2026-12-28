package io.github.zaryob.fumiha

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import io.github.zaryob.fumiha.core.ui.PageSweeps
import io.github.zaryob.fumiha.core.ui.linePieces
import io.github.zaryob.fumiha.core.ui.markSwept
import io.github.zaryob.fumiha.state.MARK_SWEEP_MS
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A mark made a moment ago, which is still being drawn over its words. It is saved already. */
internal class MadeMark(val id: String) {
    /** How much of it is on the page, from its first word on. */
    var share by mutableFloatStateOf(0f)
}

/** Draws the mark just made in [model]'s book over its words, on the pages the app draws itself. */
@Composable
internal fun DrawMadeMark(model: ReadingModel) {
    val made = model.madeMark ?: return
    LaunchedEffect(made) {
        val page = model.state.i("r.page")
        try {
            coroutineScope {
                val drawing = launch { PageSweeps.run(MARK_SWEEP_MS) { made.share = markSwept(it) } }
                // On a page turned to meanwhile, a mark is simply there.
                val left = launch {
                    snapshotFlow { model.state.i("r.page") }.first { it != page }
                    drawing.cancel()
                }
                drawing.join()
                left.cancel()
            }
        } finally {
            model.markDrawn(made)
        }
    }
}

/** The part of one line of the text that a mark covers. */
internal class LineBox(val rect: Rect, val rightToLeft: Boolean)

/** The lines [range] of the text fills, each as wide as its words there. */
internal fun TextLayoutResult.lineBoxes(range: IntRange): List<LineBox> {
    val length = layoutInput.text.length
    if (range.isEmpty() || range.first < 0 || range.last >= length) return emptyList()
    return (getLineForOffset(range.first)..getLineForOffset(range.last)).mapNotNull { line ->
        val end = getLineEnd(line, visibleEnd = true)
        val first = maxOf(range.first, getLineStart(line))
        val last = minOf(range.last, end - 1)
        if (last < first) return@mapNotNull null
        val a = getBoundingBox(first)
        val b = getBoundingBox(last)
        val rtl = getParagraphDirection(first) == ResolvedTextDirection.Rtl
        // A hyphen the line is broken with belongs to its last word.
        val right = maxOf(a.right, b.right).let { if (last == end - 1 && !rtl) maxOf(it, getLineRight(line)) else it }
        LineBox(Rect(minOf(a.left, b.left), getLineTop(line), right, getLineBottom(line)), rtl)
    }
}

/** Adds the part of [lines] between the shares [from] and [to] of their whole length. */
internal fun Path.addLines(lines: List<LineBox>, from: Float, to: Float) {
    linePieces(lines.map { it.rect.width }, from, to).forEachIndexed { i, piece ->
        if (piece == null) return@forEachIndexed
        val rect = lines[i].rect
        addRect(
            if (lines[i].rightToLeft) Rect(rect.right - piece.endInclusive, rect.top, rect.right - piece.start, rect.bottom)
            else Rect(rect.left + piece.start, rect.top, rect.left + piece.endInclusive, rect.bottom),
        )
    }
}
