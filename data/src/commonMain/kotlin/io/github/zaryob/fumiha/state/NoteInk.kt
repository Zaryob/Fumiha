package io.github.zaryob.fumiha.state

import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The handwriting of a note, and the box it was written in.
 *
 * A stroke's points are shares of its box: 0..1000 across and 0..1333 down, whatever shape the box
 * has; "paperAspect" says that shape, width over height. The pad every version has had is 176 dp
 * high and as wide as its card. A note that keeps inside such a box is saved exactly as it always
 * was. Every stroke of one that needs more room has a box of its own instead, and these two fields;
 * all boxes of a note begin at the same corner. A stroke's points are never written anew when the
 * note grows around it.
 */

/** How much of the note's width a stroke's own box takes, 0..1. Either all strokes of a note have it or none. */
internal const val NOTE_BOX = "box"

/** The shape of the 176 dp pad of the card the note was written on, which older versions show it in. */
internal const val NOTE_PAD = "pad"

/** In a saved stroke: the stroke as it is, beside the smaller one in the known box that older versions read. */
internal const val NOTE_OWN = "own"

/** Boxes whose shapes are this near each other are the same box, rounded to other pixels. */
private const val SAME_SHAPE = 0.005f

/** The paper left under the lowest stroke of a note that grows, as a share of its width. */
private const val NOTE_FOOT = 0.03f

/**
 * Where a note lies on a pad: over [share] of its width, from the top left corner, in a box of the
 * shape [aspect]. [asPad] says that the box is the pad itself. The pen's lines are [ink] times as
 * thick as they were written.
 */
data class NotePlace(val share: Float, val aspect: Float, val ink: Float, val asPad: Boolean)

private fun shape(value: Any?): Float? = (value as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f }

private fun near(a: Float, b: Float) = abs(a / b - 1f) < SAME_SHAPE

private fun boxed(strokes: List<Any?>) = strokes.any { shape((it as? Map<*, *>)?.get(NOTE_BOX)) != null }

private fun share(stroke: Map<*, *>): Float = shape(stroke[NOTE_BOX]) ?: 1f

/** The shape of the box a whole note lies in; null when its strokes do not say. */
private fun noteAspect(strokes: List<Any?>): Float? {
    val maps = strokes.filterIsInstance<Map<*, *>>()
    // Strokes without a box of their own have always been shown in one box, that of the first.
    if (!boxed(strokes)) return maps.firstNotNullOfOrNull { shape(it["paperAspect"]) }
    return maps.mapNotNull { stroke -> shape(stroke["paperAspect"])?.let { share(stroke) / it } }.maxOrNull()?.let { 1f / it }
}

/** Where [strokes] lie on a pad of the shape [pad], on a card whose 176 dp pad has the shape [plain]. */
fun placeNoteInk(strokes: List<Any?>, pad: Float, plain: Float): NotePlace {
    val aspect = noteAspect(strokes) ?: plain
    if (near(aspect, pad)) return NotePlace(1f, pad, 1f, asPad = true)
    val share = minOf(1f, aspect / pad)
    val written = strokes.firstNotNullOfOrNull { shape((it as? Map<*, *>)?.get(NOTE_PAD)) } ?: aspect
    // A note written on a wider card is shown smaller, and its lines are as much thinner.
    val ink = (share * plain / written).let { if (it > 0.99f) 1f else it }
    return NotePlace(share, aspect, ink, asPad = false)
}

/** The shape of the 176 dp pad the note on the pad [prefix] was written on, once it has outgrown one. */
fun UiState.notePadWritten(prefix: String): Float? =
    list(if (prefix == "note") "r.tool.ink" else "r.live.ink").firstNotNullOfOrNull { shape((it as? Map<*, *>)?.get(NOTE_PAD)) }

/** [points] with each place moved by [move], and the pressure and tilt that follow it left alone. */
private fun movePoints(points: String, fine: Boolean, move: (Float, Float) -> Pair<Float, Float>): String =
    points.split(' ').mapNotNull { point ->
        val parts = point.split(',', limit = 3)
        val x = parts.getOrNull(0)?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null
        val y = parts.getOrNull(1)?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null
        val (toX, toY) = move(x, y)
        val rest = parts.getOrNull(2)?.let { ",$it" }.orEmpty()
        if (fine) "${tenths(toX)},${tenths(toY)}$rest" else "${toX.roundToInt()},${toY.roundToInt()}$rest"
    }.joinToString(" ")

private fun tenths(value: Float): String {
    val whole = (value * 10f).roundToInt()
    if (whole % 10 == 0) return "${whole / 10}"
    return "${if (whole < 0) "-" else ""}${abs(whole) / 10}.${abs(whole) % 10}"
}

/**
 * [before] with [stroke] written after it, whose points are shares of the pad it was written on. It
 * goes into the box the note already has, and only a stroke that leaves that box makes the note larger.
 */
internal fun addNoteStroke(before: List<Any?>, stroke: Map<String, Any?>, pad: Float?, plain: Float?): List<Any?> {
    if (pad == null) return before + stroke
    val card = plain ?: pad
    val place = placeNoteInk(before, pad, card)
    val own = boxed(before)
    fun marks(shape: Float) = if (own) mapOf(NOTE_BOX to 1f, NOTE_PAD to shape) else emptyMap()
    val written = before.firstNotNullOfOrNull { shape((it as? Map<*, *>)?.get(NOTE_PAD)) } ?: card
    if (place.asPad) return before + (stroke + ("paperAspect" to pad) + marks(written))
    val points = stroke["pts"].toString()
    val down = place.aspect / (pad * place.share)
    val inBox = parseStrokePoints(points).all { (x, y) ->
        (place.share == 1f || x / place.share <= READER_INK_WIDTH + 0.5f) &&
            (place.aspect <= pad || y * down <= READER_INK_HEIGHT + 0.5f)
    }
    val width = (stroke["w"] as? Number)?.toDouble()
    if (inBox) return before + (stroke + mapOf(
        "w" to if (place.ink == 1f) width else width?.div(place.ink),
        "pts" to movePoints(points, fine = false) { x, y -> x / place.share to y * down },
        "paperAspect" to place.aspect,
    ) + marks(written))
    // The new box is as wide as the pad and reaches down past the lowest stroke, no further than the pad.
    val bottom = (parseStrokePoints(points).maxOfOrNull { it.second } ?: 0f) / READER_INK_HEIGHT / pad + NOTE_FOOT
    val height = minOf(1f / pad, maxOf(bottom, 1f / card, if (before.isEmpty()) 0f else place.share / place.aspect))
    val aspect = 1f / height
    val kept = before.map { item ->
        val old = item as? Map<*, *> ?: return@map item
        old.entries.associate { (key, value) -> key.toString() to value } + mapOf(
            "w" to if (place.ink == 1f) old["w"] else (old["w"] as? Number)?.toDouble()?.times(place.ink),
            "paperAspect" to if (own) old["paperAspect"] else place.aspect,
            NOTE_BOX to share(old) * place.share,
            NOTE_PAD to card,
        )
    }
    return kept + (stroke + mapOf(
        "pts" to movePoints(points, fine = false) { x, y -> x to y * aspect / pad },
        "paperAspect" to aspect, NOTE_BOX to 1f, NOTE_PAD to card,
    ))
}

/** The pad's [points] as shares of the box [stroke] lies in, the note lying at [place] on a pad of the shape [pad]. */
private fun pointsInBox(points: String, stroke: Map<*, *>, place: NotePlace, pad: Float, own: Boolean): String {
    val across = place.share * share(stroke)
    val aspect = if (own) shape(stroke["paperAspect"]) ?: place.aspect else place.aspect
    return movePoints(points, fine = true) { x, y -> x / across to y * aspect / (pad * across) }
}

/** The pad's eraser over a note: [payload] is "<mode>:<radius>:<points>" in shares of the pad. */
internal fun eraseNoteInk(before: List<Any?>, payload: String, mode: String, pad: Float?, plain: Float?): Pair<List<Any?>, Boolean> {
    val place = pad?.let { placeNoteInk(before, it, plain ?: it) }
    val own = boxed(before)
    if (pad == null || place == null || place.asPad && !own) return applyEraseInkAtPayload(before, "live:$payload", mode)
    val parts = payload.split(':')
    val radius = parts.getOrNull(1)?.toFloatOrNull() ?: return before to false
    val points = parts.getOrElse(2) { "" }
    var changed = false
    val left = before.flatMap { item ->
        val stroke = item as? Map<*, *> ?: return@flatMap listOf(item)
        val reach = radius / (place.share * share(stroke))
        val (pieces, cut) = applyEraseInkAtPayload(
            listOf(item), "live:${parts[0]}:$reach:${pointsInBox(points, stroke, place, pad, own)}", mode)
        if (!cut) return@flatMap listOf(item)
        changed = true
        val box = listOf(NOTE_BOX, NOTE_PAD).mapNotNull { key -> stroke[key]?.let { key to it } }
        pieces.map { piece -> (piece as Map<*, *>).entries.associate { (key, value) -> key.toString() to value } + box }
    }
    return if (changed) left to true else before to false
}

/** The strokes of a note that a scribble written on the pad strikes out. */
internal fun scribbledNoteInk(before: List<Any?>, points: String, pad: Float?, plain: Float?): Set<Int> {
    val place = pad?.let { placeNoteInk(before, it, plain ?: it) }
    val own = boxed(before)
    if (pad == null || place == null || place.asPad && !own) {
        return findScribbleErasedIndices(parseInkFieldsList(before), parseStrokePoints(points))
    }
    return before.indices.filterTo(LinkedHashSet()) { index ->
        val stroke = before[index] as? Map<*, *> ?: return@filterTo false
        findScribbleErasedIndices(listOf(parseDemoStroke(stroke)), parseStrokePoints(pointsInBox(points, stroke, place, pad, own))).isNotEmpty()
    }
}

/** A note's strokes in the one box they all lie in, as everything that draws a note takes them. */
fun flatNoteInk(strokes: List<Any?>): List<DemoStroke> {
    val aspect = noteAspect(strokes)
    val own = boxed(strokes)
    return strokes.mapNotNull { item ->
        val stroke = item as? Map<*, *> ?: return@mapNotNull null
        val drawn = DemoStroke(
            (stroke["w"] as? Number)?.toFloat() ?: 3f, stroke["c"].toString(), stroke["pts"].toString(),
            kind = stroke["kind"]?.toString().orEmpty(),
            paperAspect = (stroke["paperAspect"] as? Number)?.toFloat() ?: 0f,
            dash = stroke["dash"]?.toString().orEmpty(),
        )
        if (!own || aspect == null) return@mapNotNull drawn
        val across = share(stroke)
        val down = across * aspect / (shape(stroke["paperAspect"]) ?: aspect)
        if (across == 1f && down == 1f) drawn
        else drawn.copy(pts = movePoints(drawn.pts, fine = true) { x, y -> x * across to y * down }, paperAspect = aspect)
    }
}

/**
 * A note's strokes as they are saved. One that outgrew the known box carries, for versions that know
 * no other, itself made small enough to lie in it whole and in its own proportions; the strokes as
 * they were written go along under [NOTE_OWN].
 */
fun keptNoteInk(strokes: List<Any?>): List<Any?> {
    if (!boxed(strokes)) return strokes
    val maps = strokes.filterIsInstance<Map<*, *>>().map { stroke -> stroke.entries.associate { (key, value) -> key.toString() to value } }
    val aspect = noteAspect(maps) ?: return strokes
    val pad = maps.firstNotNullOfOrNull { shape(it[NOTE_PAD]) } ?: aspect
    val across = minOf(1f, aspect / pad)
    val down = minOf(1f, pad / aspect)
    return maps.zip(flatNoteInk(maps)) { own, flat ->
        own - NOTE_BOX - NOTE_PAD + mapOf(
            "w" to flat.w.toDouble() * across,
            "pts" to movePoints(flat.pts, fine = true) { x, y -> x * across to y * down },
            "paperAspect" to pad,
            NOTE_OWN to own,
        )
    }
}

/** Saved strokes as the pad works with them; the other way round from [keptNoteInk]. */
fun openedNoteInk(saved: List<Any?>): List<Any?> {
    if (saved.none { (it as? Map<*, *>)?.containsKey(NOTE_OWN) == true }) return saved
    val own = saved.map { (it as? Map<*, *>)?.get(NOTE_OWN) as? Map<*, *> }
    // A version that does not know the field added to the note or changed it: what it left is the note now.
    if (own.any { it == null }) return saved.map { stroke -> (stroke as? Map<*, *>)?.filterKeys { it != NOTE_OWN } ?: stroke }
    return own
}

/** The open note's handwriting as an iPhone saves it with its mark. */
fun noteInkFields(state: UiState): List<Any?> {
    val strokes = state.list("r.tool.ink")
    return if (boxed(strokes)) keptNoteInk(strokes) else encodeInkFieldsList(state.noteCardInk())
}

/** A live note's strokes as the notebook takes them: all in one box, and untouched where they already are. */
fun wholeNoteInk(strokes: List<Any?>): List<Any?> = if (boxed(strokes)) encodeInkFieldsList(flatNoteInk(strokes)) else strokes
