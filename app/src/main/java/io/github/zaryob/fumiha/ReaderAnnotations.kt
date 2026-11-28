package io.github.zaryob.fumiha

import android.graphics.RectF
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
)

internal val ANNOTATION_STYLES = listOf("underline", "highlight", "strike", "wavy")

internal data class ReaderAnnotation(
    val id: String,
    val target: TextTarget,
    val note: String,
    val underline: Boolean,
    val colorIndex: Int = -1,
    /** One of [ANNOTATION_STYLES]; older saves only say whether the mark is an underline. */
    val style: String = if (underline) "underline" else "highlight",
) {
    fun encode(): String = JSONObject().apply {
        put("page", target.page)
        put("text", target.text)
        put("locator", target.locator)
        put("note", note)
        put("underline", underline)
        put("style", style)
        if (colorIndex >= 0) put("hlc", colorIndex)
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
            )
        }.getOrNull()
    }
}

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
