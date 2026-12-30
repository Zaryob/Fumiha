package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.InkSample
import io.github.zaryob.fumiha.ink.encodeInkSamples
import io.github.zaryob.fumiha.ink.inkStrokesInLoop
import io.github.zaryob.fumiha.ink.parseInkSamples
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The loop drawn with the lasso, while it waits to be told what to do with what is in it: the page
 * it was drawn on and its points. It names no stroke and holds none, so letting it go costs nothing.
 */
const val LASSO_PATH = "r.lasso"

/** How far a copied stroke is set from the one it was made of, in the page's ink units. */
private const val LASSO_COPY_STEP = 24f

/** Two points of a loop nearer than this are one: the loop is only asked what lies in it. */
private const val LASSO_POINT_GAP = 6f

/**
 * What a drawn lasso is sent as. Where the pen's bar is out the loop is kept and the bar asks what
 * to do with it, with the same choices on a phone and a tablet; with the bar folded, or another
 * surface standing beside the page, the note opens with it at once.
 */
fun UiState.lassoAction(points: List<Pair<Float, Float>>): String? {
    val box = boundingBoxOfPoints(points)?.map { it.roundToInt() } ?: return null
    if (!b("r.pen.on") || !penExpanded() || s("r.split").isNotEmpty()) return "lassoRect:${box.joinToString(":")}"
    val loop = mutableListOf<Pair<Float, Float>>()
    for (point in points) {
        val last = loop.lastOrNull()
        if (last == null || max(abs(last.first - point.first), abs(last.second - point.second)) >= LASSO_POINT_GAP) loop += point
    }
    return "lassoKeep:${encodeInkSamples(loop.map { InkSample(it.first, it.second) })}"
}

/** The loop kept on the page in view, or nothing: on another page, or with another tool in hand, it is over. */
fun UiState.lassoLoop(): List<Pair<Float, Float>> =
    if (b("r.pen.on") && s("r.pen.tool") == "lasso" && s("$LASSO_PATH.page") == lassoPage()) parseStrokePoints(s("$LASSO_PATH.pts")) else emptyList()

internal fun UiState.lassoPage(): String = inkPath(i("r.book"), inkSheet())

/** The note the kept loop is taken into, asked for as a lasso always asked: by the box round it. */
fun UiState.lassoNoteAction(): String =
    boundingBoxOfPoints(lassoLoop())?.let { box -> "lassoRect:${box.joinToString(":") { it.roundToInt().toString() }}" } ?: "lassoNote"

/** The strokes the kept loop holds, named as the eraser names them; [textHangs] as in [inkStrokesInLoop]. */
fun UiState.lassoCaught(textHangs: Boolean = false): ErasedInk {
    val loop = lassoLoop()
    val own = list(inkPath(i("r.book"), inkSheet()))
    val carried = if (carriedInk().isEmpty()) emptyList() else list(CARRIED_INK_PATH)
    if (loop.isEmpty()) return ErasedInk(emptyList(), emptyList())
    // Kept one for one with the lists, so a place here is a place there.
    val strokes = (carried + own).map { (it as? Map<*, *>)?.let(::parseDemoStroke) ?: DemoStroke(0f, "", "") }
    return erasedInk(inkStrokesInLoop(strokes, loop, textHangs).sorted(), carried, own, own)
}

/** What takes the strokes of [caught] off the page: what the eraser itself sends, so its undo brings them back. */
fun lassoEraseActions(caught: ErasedInk): List<String> = listOfNotNull(
    caught.carried.takeIf { it.isNotEmpty() }?.let { "eraseInkCarried:page:${it.joinToString(",")}" },
    caught.own.takeIf { it.isNotEmpty() }?.let { "eraseInkBatch:page:${it.joinToString(",")}" },
)

/** What writes the strokes of [caught] once more beside themselves. */
fun lassoCopyAction(caught: ErasedInk): String? =
    (caught.carried.map { "#$it" } + caught.own).takeIf { it.isNotEmpty() }?.let { "inkCopy:page:${it.joinToString(",")}" }

/**
 * Copies of the strokes [picked] names among [carried] and [own], a step down and to the right, or
 * the other way at the page's edge. A copy is a stroke of its own: it has neither the name nor the
 * place in the text of the one it was made of.
 */
internal fun inkCopies(picked: List<String>, carried: List<Any?>, own: List<Any?>): List<Any?> {
    val places = picked.mapNotNull(String::toIntOrNull).toSet()
    val names = picked.filter { it.startsWith("#") }.map { it.drop(1) }.toSet()
    val named = { stroke: Any? -> inkId(stroke)?.let { it in names } == true }
    val chosen = (carried.filter(named) + own.filterIndexed { index, stroke -> index in places || named(stroke) })
        .filterIsInstance<Map<*, *>>().filterNot(::isInkSheetBreak)
    val box = boundingBoxOfPoints(chosen.flatMap { parseStrokePoints(it["pts"]?.toString().orEmpty()) }) ?: return emptyList()
    val right = lassoCopyStep(box[0], box[2], READER_INK_WIDTH.toFloat())
    val down = lassoCopyStep(box[1], box[3], READER_INK_HEIGHT.toFloat()).let { if (it == 0f && right == 0f) LASSO_COPY_STEP else it }
    return chosen.map { stroke ->
        val moved = parseInkSamples(stroke["pts"]?.toString().orEmpty()).map { it.copy(x = it.x + right, y = it.y + down) }
        stroke.filterKeys { it != INK_ID && it != INK_GROUP && it != INK_ANCHOR } + ("pts" to encodeInkSamples(moved))
    }
}

private fun lassoCopyStep(from: Float, to: Float, size: Float): Float = when {
    to + LASSO_COPY_STEP <= size -> LASSO_COPY_STEP
    from - LASSO_COPY_STEP >= 0f -> -LASSO_COPY_STEP
    else -> 0f
}
