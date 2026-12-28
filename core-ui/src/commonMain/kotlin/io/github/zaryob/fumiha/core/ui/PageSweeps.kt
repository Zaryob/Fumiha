package io.github.zaryob.fumiha.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The marks now being drawn onto a page, whoever draws them. A picture taken of the page must not
 * keep one half drawn, so whoever takes one has them all [finish] first.
 */
object PageSweeps {
    private val running = mutableListOf<() -> Unit>()

    /** Ends what is drawn outside this app's shared code, as the pages of the iPhone's books are. */
    var finishElsewhere: (() -> Unit)? = null

    val moving: Boolean get() = running.isNotEmpty()

    /** Every mark on its way is whole at once. */
    fun finish() {
        running.toList().forEach { it() }
        finishElsewhere?.invoke()
    }

    /** Leads [step] from 0 to 1 in [ms], evenly; however it ends, the last step is 1. */
    suspend fun run(ms: Int, step: (Float) -> Unit) {
        val over = CompletableDeferred<Unit>()
        val end: () -> Unit = {
            if (over.complete(Unit)) step(1f)
        }
        running += end
        try {
            coroutineScope {
                val moves = launch {
                    animate(0f, 1f, animationSpec = tween(ms, easing = LinearEasing)) { at, _ -> if (!over.isCompleted) step(at) }
                    end()
                }
                over.await()
                moves.cancel()
            }
        } finally {
            running -= end
            end()
        }
    }

    /** Stands for a mark a book's own web page draws in [ms]; [finish] tells that page to end it. */
    suspend fun away(ms: Long, finish: () -> Unit) {
        val over = CompletableDeferred<Unit>()
        val end: () -> Unit = {
            if (over.complete(Unit)) finish()
        }
        running += end
        try {
            withTimeoutOrNull(ms) { over.await() }
        } finally {
            running -= end
        }
    }
}

/** How much of a new mark is on the page once [at] of its time has passed. */
fun markSwept(at: Float): Float = Motion.Standard.transform(at.coerceIn(0f, 1f))

/**
 * The line under the sentence read aloud as it passes from one to the next: which share of the line
 * under the sentence before ([old]) and of the one under this sentence ([now]) is there.
 */
class LineFlow(val old: ClosedFloatingPointRange<Float>, val now: ClosedFloatingPointRange<Float>)

/**
 * The line once [at] of its time has passed. It leaves the sentence before towards this one and is
 * stretched from this one's start, or the other way round where the reading goes back and is not
 * [ahead]. After a page has turned there is no sentence before it on the page, and [both] is false.
 */
fun lineFlow(at: Float, both: Boolean, ahead: Boolean): LineFlow {
    fun eased(from: Float, to: Float) = Motion.Standard.transform(((at - from) / (to - from)).coerceIn(0f, 1f))
    val gathered = if (both) eased(0f, LINE_LEAVES) else 1f
    val stretched = if (both) eased(LINE_COMES, 1f) else eased(0f, 1f)
    return if (ahead) LineFlow(gathered..1f, 0f..stretched) else LineFlow(0f..1f - gathered, 1f - stretched..1f)
}

private const val LINE_LEAVES = .7f
private const val LINE_COMES = .3f

/**
 * Which part of each line lies between the shares [from] and [to] of all the lines laid end to end:
 * where it begins and ends on the line, in the measure of [lengths]. Null for a line with no part in it.
 */
fun linePieces(lengths: List<Float>, from: Float, to: Float): List<ClosedFloatingPointRange<Float>?> {
    val whole = lengths.sumOf { it.coerceAtLeast(0f).toDouble() }.toFloat()
    val first = whole * from.coerceIn(0f, 1f)
    // The sum may fall a hair short of the last line's end.
    val last = if (to >= 1f) Float.MAX_VALUE else whole * to.coerceAtLeast(0f)
    var before = 0f
    return lengths.map { length ->
        val start = (first - before).coerceAtLeast(0f)
        val end = (last - before).coerceAtMost(length)
        before += length.coerceAtLeast(0f)
        if (end > start) start..end else null
    }
}
