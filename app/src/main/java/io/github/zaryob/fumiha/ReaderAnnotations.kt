package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.TextTarget

import android.graphics.RectF
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.flatNoteInk
import io.github.zaryob.fumiha.state.keptNoteInk
import io.github.zaryob.fumiha.state.openedNoteInk
import org.json.JSONArray
import org.json.JSONObject

/**
 * Where a selection sits on screen, in root pixels: its outline, the two ends its grips hang from
 * with the height of the text line at each, and the origin of the page surface it was measured on.
 */
internal data class SelectionGeometry(
    val bounds: androidx.compose.ui.geometry.Rect,
    val start: androidx.compose.ui.geometry.Offset,
    val startLine: Float,
    val end: androidx.compose.ui.geometry.Offset,
    val endLine: Float,
    val surface: androidx.compose.ui.geometry.Offset,
    /** False where the page draws its own selection handles, as an EPUB's web view does. */
    val grips: Boolean = true,
)

internal val ANNOTATION_STYLES = listOf("underline", "highlight", "strike", "wavy", "box")

internal data class ReaderAnnotation(
    val id: String,
    val target: TextTarget,
    val note: String,
    val underline: Boolean,
    val colorIndex: Int = -1,
    /** One of [ANNOTATION_STYLES]; older saves only say whether the mark is an underline. */
    val style: String = if (underline) "underline" else "highlight",
    /** Handwriting on the note: strokes as the note card's pad keeps them ("w", "c", "pts", "paperAspect"). */
    val ink: List<Map<String, Any?>> = emptyList(),
    /** Epoch millis when the mark was created; 0 for legacy marks created before timestamps were tracked. */
    val createdAt: Long = 0L,
) {
    /** The note's handwriting as strokes the exports draw, in the pad's ink units. */
    fun inkStrokes(): List<DemoStroke> = flatNoteInk(ink.filter { !it["pts"]?.toString().isNullOrBlank() }).map { stroke ->
        stroke.copy(
            w = stroke.w.takeIf { it.isFinite() && it > 0f } ?: 3f,
            c = stroke.c.takeIf { it != "null" } ?: "#1E1D1B",
            paperAspect = stroke.paperAspect.takeIf { it.isFinite() && it > 0f } ?: 0f,
        )
    }

    fun encode(): String = JSONObject().apply {
        put("v", io.github.zaryob.fumiha.data.READING_RECORD_FORMAT)
        put("page", target.page)
        put("text", target.text)
        put("locator", target.locator)
        put("note", note)
        put("underline", underline)
        put("style", style)
        if (colorIndex >= 0) put("hlc", colorIndex)
        if (ink.isNotEmpty()) put("ink", JSONArray(noteCardInk(keptNoteInk(ink)).map { stroke -> JSONObject(stroke.filterValues { it != null }) }))
        if (createdAt > 0L) put("createdAt", createdAt)
        put("boxes", JSONArray(target.boxes.map { JSONArray(listOf(it.left, it.top, it.right, it.bottom)) }))
    }.toString()

    companion object {
        fun decode(id: String, raw: String): ReaderAnnotation? = runCatching {
            val json = JSONObject(raw)
            val bounds = json.optJSONArray("boxes")
            val boxes = List(bounds?.length() ?: 0) { index ->
                val array = checkNotNull(bounds).getJSONArray(index)
                RectF(array.getDouble(0).toFloat(), array.getDouble(1).toFloat(),
                    array.getDouble(2).toFloat(), array.getDouble(3).toFloat())
            }
            ReaderAnnotation(
                id,
                TextTarget(json.getInt("page"), json.getString("text"), json.optString("locator").ifEmpty { null }, boxes),
                json.optString("note"), json.optBoolean("underline"), json.optInt("hlc", -1),
                json.optString("style").takeIf { it in ANNOTATION_STYLES }
                    ?: if (json.optBoolean("underline")) "underline" else "highlight",
                decodeNoteInk(json.optJSONArray("ink")),
                json.optLong("createdAt", 0L),
            )
        }.getOrNull()
    }
}

/** A note's handwriting, read back into the form the note card's pad keeps it in. */
internal fun decodeNoteInk(array: JSONArray?): List<Map<String, Any?>> = noteCardInk(openedNoteInk(List(array?.length() ?: 0) { index ->
    checkNotNull(array).optJSONObject(index)
}.filterNotNull().mapNotNull { stroke -> decodeNoteStroke(stroke)?.let { drawn ->
    stroke.optJSONObject("own")?.let(::decodeNoteStroke)?.let { drawn + ("own" to it) } ?: drawn
} }))

private fun decodeNoteStroke(stroke: JSONObject): Map<String, Any?>? {
    val points = stroke.optString("pts")
    return if (points.isBlank()) null else buildMap {
        put("w", stroke.optDouble("w", 3.0))
        put("c", stroke.optString("c", "#1E1D1B"))
        put("pts", points)
        // The pen it was written with, so a pencil or a brush comes back as that pen.
        stroke.optString("kind").takeIf { it.isNotEmpty() }?.let { put("kind", it) }
        // The shape of its box, and where that box lies in a note that outgrew the known one.
        for (key in listOf("paperAspect", "box", "pad")) {
            stroke.optDouble(key).takeIf { it.isFinite() && it > 0 }?.let { put(key, it) }
        }
    }
}

/** The note card's handwriting, as the state keeps it. */
internal fun noteCardInk(raw: List<Any?>): List<Map<String, Any?>> =
    raw.filterIsInstance<Map<*, *>>().map { stroke -> stroke.entries.associate { (key, value) -> key.toString() to value } }

internal fun TextTarget.encodeCitation(): String = JSONObject().apply {
    put("page", page)
    put("text", text)
    put("locator", locator)
    put("boxes", JSONArray(boxes.map { JSONArray(listOf(it.left, it.top, it.right, it.bottom)) }))
}.toString()

internal fun decodeCitation(raw: String?, fallbackPage: Int = 1): TextTarget? {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty()) return null
    val json = runCatching { JSONObject(clean) }.getOrNull() ?: return null
    if (json.has("href")) {
        return TextTarget(fallbackPage.coerceAtLeast(1), "", clean)
    }
    if (!json.has("page") && !json.has("locator") && !json.has("boxes")) return null
    val bounds = json.optJSONArray("boxes")
    val boxes = List(bounds?.length() ?: 0) { index ->
        val array = checkNotNull(bounds).getJSONArray(index)
        RectF(
            array.getDouble(0).toFloat(),
            array.getDouble(1).toFloat(),
            array.getDouble(2).toFloat(),
            array.getDouble(3).toFloat(),
        )
    }
    val page = json.optInt("page", fallbackPage).coerceAtLeast(1)
    return TextTarget(
        page = page,
        text = json.optString("text"),
        locator = json.optString("locator").ifEmpty { null },
        boxes = boxes,
    )
}
