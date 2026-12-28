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
