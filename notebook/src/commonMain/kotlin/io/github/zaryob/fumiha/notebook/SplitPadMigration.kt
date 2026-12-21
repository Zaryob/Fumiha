package io.github.zaryob.fumiha.notebook

import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import io.github.zaryob.fumiha.ink.decodeStudyInk
import io.github.zaryob.fumiha.ink.parseStrokePoints

/**
 * The old drawing split kept its strokes on the book, in the attachment slot "notebook", and its
 * typed note in the "notebook" attachment's "text" slot. Both were shown beside the book but never
 * reached the book's notebook. This moves them there, once, without touching the old records.
 */
const val SPLIT_PAD_SLOT = "notebook"
const val SPLIT_PAD_TEXT_SLOT = "text"

/**
 * The local setting, followed by the book's id, where this device remembers what of the book's old
 * split pad it has copied. It stays on this device: a backup or sync file may hold only the slots
 * every released version reads, and any other one would make the whole file unreadable. Another
 * device knows a copy by the ids of the copied strokes, which reach it on the notebook's pages.
 */
const val SPLIT_PAD_COPIED_KEY = "splitPadCopied."

/** The slot names as Swift sees them: a Kotlin constant is not always a plain property there. */
fun splitPadSlot(): String = SPLIT_PAD_SLOT
fun splitPadTextSlot(): String = SPLIT_PAD_TEXT_SLOT
fun splitPadCopiedKey(bookId: String): String = SPLIT_PAD_COPIED_KEY + bookId

/** One notebook page as the store holds it: its number and its encoded payload. */
data class SplitPadPage(val page: Int, val payload: String)

/** The pages to add and the mark to keep after a copy. */
data class SplitPadCopyPlan(
    val pages: List<SplitPadPage>,
    val marker: String,
    /** How many new strokes went onto a page. */
    val copiedStrokes: Int,
    /** Whether the old typed note was put on a page of its own. */
    val copiedText: Boolean,
)

private data class PadMark(val strokes: Set<String>, val texts: Set<String>)

private data class PadInk(
    val width: Float,
    val color: String,
    val points: List<Pair<Float, Float>>,
    /** The points as the pad stored them, before they were read as numbers. */
    val storedPoints: String,
    val kind: String,
    val aspect: Float,
    val dash: String,
    val text: String,
) {
    /**
     * Built only from text as stored and from numbers in whole thousandths: Android and iOS print a
     * Float differently, and both must give a stroke the same hash.
     */
    val hash: String get() = padStrokeHash(width, color, storedPoints, kind, aspect, dash, text)
    val isText get() = kind == "textbox" && text.isNotBlank()
}

/**
 * Plans the one copy of a book's old split pad into [existing] pages of its notebook. [template] is
 * the notebook's paper. [padStrokesJson] is the pad attachment as it is stored, [padText] the old
 * typed note, and [marker] what a previous copy on this device remembered. [unitsPerDp] turns the pad's pen
 * widths, kept in screen dp, into notebook sheet units: the pad filled the same pane the notebook
 * does, so its 1000-unit sheet is about the same width in dp as the reading area.
 *
 * A page carries the hash of each stroke it was made from in the stroke's id. A page written before
 * a crash therefore still counts as copied when the app opens the book again, and the mark can be
 * written without adding a second page. Strokes that arrive later by sync get a page of their own;
 * the mark keeps every hash it has seen, so none is copied twice.
 */
fun planSplitPadCopy(
    existing: List<SplitPadPage>,
    template: String,
    padStrokesJson: String,
    padText: String,
    marker: String,
    unitsPerDp: Float,
): SplitPadCopyPlan {
    val mark = decodePadMark(marker)
    val pages = existing.map { it.page to (it.payload.takeIf(String::isNotEmpty)?.let(::decodeScrapPage) ?: ScrapPage()) }
    // Ids from both the strokes and the text boxes: either may be all that a crash left behind.
    val existingIds = pages.flatMapTo(HashSet()) { (_, page) ->
        page.strokes.map(ScrapStroke::id) + page.items.map(ScrapItem::id)
    }
    val existingTexts = pages.flatMapTo(HashSet()) { (_, page) ->
        page.items.filter { it.kind == "text" }.map { it.text.trim() }.filter(String::isNotEmpty)
    }

    val pad = parsePadInk(padStrokesJson)
    val known = mark.strokes
    fun recovered(spec: PadInk) = existingIds.any { it.startsWith("inkpad-${spec.hash}-") }
    val fresh = pad.filter { it.hash !in known && !recovered(it) }

    val paper = template.trim().takeIf(::isValidPaperTemplateId)?.takeUnless(::isCoverTemplateId)
    val scale = unitsPerDp.coerceIn(0.2f, 20f)
    val items = fresh.filter(PadInk::isText).map { spec ->
        val (x, y) = spec.points.first()
        val width = (spec.text.length * 20f).coerceIn(160f, SCRAP_CONTENT)
        ScrapItem("inkpad-${spec.hash}-t", "text", x, y, width, spec.text).at(x, y)
    }
    val strokes = fresh.filterNot(PadInk::isText).mapIndexed { index, spec ->
        ScrapStroke(
            id = "inkpad-${spec.hash}-$index",
            width = (spec.width * scale).coerceIn(1.5f, 40f),
            color = spec.color,
            points = spec.points.map { (x, y) -> x.coerceIn(0f, SCRAP_WIDTH) to y.coerceIn(0f, SCRAP_HEIGHT) },
            // Notebook strokes carry no line style; a pad shape comes over as a solid one.
            kind = spec.kind,
        )
    }

    val text = padText.trim()
    val textHash = if (text.isEmpty()) "" else hashOf(text)
    val textCopied = text.isNotEmpty() &&
        textHash !in mark.texts &&
        text !in existingTexts &&
        "inkpad-text-$textHash" !in existingIds

    val added = mutableListOf<ScrapPage>()
    if (items.isNotEmpty() || strokes.isNotEmpty()) {
        added += ScrapPage(items = items, strokes = strokes, template = paper)
    }
    if (textCopied) {
        val item = ScrapItem(
            id = "inkpad-text-$textHash",
            kind = "text",
            x = SCRAP_MARGIN,
            y = SCRAP_MARGIN,
            w = SCRAP_CONTENT,
            text = text,
        ).at(SCRAP_MARGIN, SCRAP_MARGIN)
        added += ScrapPage(items = listOf(item), template = paper)
    }

    // Nothing on the pad and nothing copied before: there is no mark to keep yet, so strokes that
    // arrive later are still copied.
    if (pad.isEmpty() && text.isEmpty() && mark.strokes.isEmpty() && mark.texts.isEmpty()) {
        return SplitPadCopyPlan(emptyList(), marker, 0, false)
    }

    val allStrokes = mark.strokes + pad.map(PadInk::hash)
    val allTexts = mark.texts + listOfNotNull(textHash.takeIf(String::isNotEmpty))
    val nextMarker = encodePadMark(PadMark(allStrokes, allTexts))
    val start = if (pages.isEmpty()) 0 else pages.maxOf { it.first } + 1
    return SplitPadCopyPlan(
        pages = added.mapIndexed { index, page -> SplitPadPage(start + index, page.encode()) },
        marker = nextMarker,
        copiedStrokes = strokes.size,
        copiedText = textCopied,
    )
}

/** The pad as the reader saved it: a JSON array of its stroke fields, or the older pipe form. */
private fun parsePadInk(raw: String): List<PadInk> {
    val text = raw.trim()
    if (text.isEmpty()) return emptyList()
    val array = runCatching { ScrapJson.parseArray(text) }.getOrNull()
    if (array != null) {
        return array.mapNotNull { elem ->
            val source = elem as? Map<*, *> ?: return@mapNotNull null
            val stored = (source["pts"] as? String).orEmpty()
            val points = parseStrokePoints(stored)
            val kind = (source["kind"] as? String).orEmpty()
            val body = (source["text"] as? String).orEmpty()
            if (points.isEmpty()) return@mapNotNull null
            PadInk(
                width = (source["w"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 3f,
                color = (source["c"] as? String)?.trim()?.takeIf { it.startsWith("#") } ?: "#1E1D1B",
                points = points,
                storedPoints = stored,
                kind = kind,
                aspect = (source["paperAspect"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 0f,
                dash = (source["dash"] as? String).orEmpty(),
                text = body,
            )
        }
    }
    // The reader wrote pipe-separated strokes before it wrote JSON.
    return decodeStudyInk(text).mapNotNull { stroke ->
        val points = parseStrokePoints(stroke.pts)
        if (points.isEmpty()) return@mapNotNull null
        PadInk(
            width = stroke.w.takeIf { it.isFinite() && it > 0f } ?: 3f,
            color = stroke.c.trim().takeIf { it.startsWith("#") } ?: "#1E1D1B",
            points = points,
            storedPoints = stroke.pts,
            kind = stroke.kind,
            aspect = stroke.paperAspect.takeIf { it.isFinite() && it > 0f } ?: 0f,
            dash = stroke.dash,
            text = stroke.text,
        )
    }
}

private fun decodePadMark(raw: String): PadMark {
    if (!raw.startsWith("v1|")) return PadMark(emptySet(), emptySet())
    val parts = raw.split('|')
    fun set(index: Int) = parts.getOrNull(index).orEmpty().split(',').filter(String::isNotEmpty).toSet()
    return PadMark(set(1), set(2))
}

private fun encodePadMark(mark: PadMark): String =
    "v1|" + mark.strokes.sorted().joinToString(",") + "|" + mark.texts.sorted().joinToString(",")

/** The hash a pad stroke's copy carries in its id; see [PadInk.hash]. */
internal fun padStrokeHash(
    width: Float,
    color: String,
    storedPoints: String,
    kind: String,
    aspect: Float,
    dash: String,
    text: String,
): String = hashOf(
    listOf(thousandths(width), color, kind, thousandths(aspect), dash, text).joinToString("|") +
        "|" + storedPoints,
)

/** A number as whole thousandths, written the same way by every platform. */
private fun thousandths(value: Float): String = kotlin.math.round(value.toDouble() * 1000.0).toLong().toString()

/** A stable 64-bit hash, the same on every device and in every run. */
internal fun hashOf(text: String): String {
    var hash = -0x340d631b7bdddcdbL // FNV-1a offset basis, 14695981039346656037 as a signed Long
    for (ch in text) {
        hash = hash xor ch.code.toLong()
        hash *= 1099511628211L
    }
    return hash.toULong().toString(16).padStart(16, '0')
}
