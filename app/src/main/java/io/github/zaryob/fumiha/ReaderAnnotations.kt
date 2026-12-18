package io.github.zaryob.fumiha

import android.graphics.RectF
import io.github.zaryob.fumiha.prototype.data.DemoStroke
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

internal val ANNOTATION_STYLES = listOf("underline", "highlight", "strike", "wavy")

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
    fun inkStrokes(): List<DemoStroke> = ink.mapNotNull { stroke ->
        val points = stroke["pts"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        DemoStroke(
            (stroke["w"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 3f,
            stroke["c"]?.toString() ?: "#1E1D1B",
            points,
            paperAspect = (stroke["paperAspect"] as? Number)?.toFloat()?.takeIf { it.isFinite() && it > 0f } ?: 0f,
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
        if (ink.isNotEmpty()) put("ink", JSONArray(ink.map { stroke -> JSONObject(stroke.filterValues { it != null }) }))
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
internal fun decodeNoteInk(array: JSONArray?): List<Map<String, Any?>> = List(array?.length() ?: 0) { index ->
    checkNotNull(array).optJSONObject(index)
}.filterNotNull().mapNotNull { stroke ->
    val points = stroke.optString("pts")
    if (points.isBlank()) null else buildMap {
        put("w", stroke.optDouble("w", 3.0))
        put("c", stroke.optString("c", "#1E1D1B"))
        put("pts", points)
        stroke.optDouble("paperAspect").takeIf { it.isFinite() && it > 0 }?.let { put("paperAspect", it) }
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

/**
 * EPUB marks the navigator has no built-in look for. Each is drawn as a box over the text, so the
 * line is painted as that box's background: through the middle for a strike, a wave along the foot.
 */
internal class EpubStrikeStyle() : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = Unit
    override fun equals(other: Any?) = other is EpubStrikeStyle
    override fun hashCode() = 1

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubStrikeStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubStrikeStyle()
            override fun newArray(size: Int) = arrayOfNulls<EpubStrikeStyle>(size)
        }
        const val ELEMENT = "<div class=\"fumiha-strike\"></div>"
        const val STYLESHEET =
            ".fumiha-strike{box-sizing:border-box;background:linear-gradient(transparent 52%,#000 52%,#000 60%,transparent 60%);}" +
                "$EPUB_NIGHT .fumiha-strike{filter:invert(1);}"
    }
}

internal class EpubWavyStyle() : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = Unit
    override fun equals(other: Any?) = other is EpubWavyStyle
    override fun hashCode() = 2

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubWavyStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubWavyStyle()
            override fun newArray(size: Int) = arrayOfNulls<EpubWavyStyle>(size)
        }
        const val ELEMENT = "<div class=\"fumiha-wavy\"></div>"
        const val STYLESHEET = ".fumiha-wavy{box-sizing:border-box;background:url(\"data:image/svg+xml;utf8," +
            "<svg xmlns='http://www.w3.org/2000/svg' width='8' height='4'>" +
            "<path d='M0 3 Q2 0 4 3 T8 3' fill='none' stroke='black' stroke-width='1'/></svg>\") repeat-x left bottom;}" +
            "$EPUB_NIGHT .fumiha-wavy{filter:invert(1);}"
    }
}

/**
 * A highlight in an EPUB, drawn as the reader's marker is on a book page: a solid tint multiplied
 * onto the text, line box by line box. The EPUB engine's own highlight pads each box, rounds its corners
 * and lays a third-strength tint, so neighbouring boxes overlapped into darker seams and the
 * colour came out as an uneven wash on E Ink.
 */
internal class EpubHighlightStyle(val tint: Int) : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = dest.writeInt(tint)
    override fun equals(other: Any?) = other is EpubHighlightStyle && other.tint == tint
    override fun hashCode() = tint

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubHighlightStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubHighlightStyle(source.readInt())
            override fun newArray(size: Int) = arrayOfNulls<EpubHighlightStyle>(size)
        }

        fun element(decoration: org.readium.r2.navigator.Decoration): String {
            val tint = (decoration.style as? EpubHighlightStyle)?.tint ?: GRAY
            // A gradient of one colour: in night colours the EPUB engine makes every background colour see-through.
            return "<div class=\"fumiha-highlight\" style=\"background-image:linear-gradient(#%1$06X,#%1$06X)\"></div>".format(tint and 0xFFFFFF)
        }

        // Multiplied onto a black page every colour is black. There it lights the ground and leaves the letters.
        const val STYLESHEET = ".fumiha-highlight{box-sizing:border-box;mix-blend-mode:multiply;}" +
            "$EPUB_NIGHT .fumiha-highlight{mix-blend-mode:lighten;filter:brightness(.45) saturate(1.6);}"

        /** The swatches as they look laid over white paper; multiplied, the text under them stays black. */
        const val GRAY = 0xFFCFCFCF.toInt()
        const val YELLOW = 0xFFF0D98F.toInt()
        const val BLUE = 0xFFB4C6D9.toInt()
        const val GREEN = 0xFFB9CDBF.toInt()
        const val PINK = 0xFFE0BCCB.toInt()
    }
}

/** An EPUB page in night colours, as the EPUB engine marks it on the page itself. */
private const val EPUB_NIGHT = ":root[style*='readium-night-on']"

/** How a saved mark is shown in an EPUB. */
internal fun ReaderAnnotation.epubStyle(color: Boolean, night: Boolean = false): org.readium.r2.navigator.Decoration.Style = when (style) {
    "strike" -> EpubStrikeStyle()
    "wavy" -> EpubWavyStyle()
    "underline" -> org.readium.r2.navigator.Decoration.Style.Underline(if (night) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
    else -> EpubHighlightStyle(
        if (color && colorIndex in 0..3) when (colorIndex) {
            1 -> EpubHighlightStyle.BLUE
            3 -> EpubHighlightStyle.PINK
            2 -> EpubHighlightStyle.GREEN
            else -> EpubHighlightStyle.YELLOW
        } else EpubHighlightStyle.GRAY,
    )
}
