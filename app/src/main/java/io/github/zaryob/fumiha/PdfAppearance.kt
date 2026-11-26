package io.github.zaryob.fumiha

import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.prototype.data.UiState
import kotlin.math.roundToInt
import org.json.JSONArray

internal class PdfAppearance(private val preferences: SharedPreferences) {
    fun restore(state: UiState, book: String? = null, folder: String? = null): UiState {
        val prefixes = listOfNotNull(book?.let(::bookPrefix), folder?.let(::folderPrefix))
        fun key(field: String) = prefixes.firstNotNullOfOrNull { (it + field).takeIf(preferences::contains) } ?: field
        val rawRegions = preferences.getString(key(REGIONS), null)
        val regions = rawRegions?.let { raw ->
            runCatching { JSONArray(raw).let { arr -> List(arr.length()) { arr.optString(it) }.filter { it.isNotEmpty() } } }.getOrNull()
        } ?: emptyList()
        return state.update(
            LAYOUT to preferences.getString(key(LAYOUT), "page"),
            DIRECTION to preferences.getString(key(DIRECTION), "system"),
            SPREAD to preferences.getBoolean(key(SPREAD), false),
            CONTRAST to preferences.getInt(key(CONTRAST), 0),
            ENH to preferences.getInt(key(ENH), 0),
            BLEACH to preferences.getInt(key(BLEACH), 0),
            CROP_MODE to (preferences.getString(key(CROP_MODE), "auto") ?: "auto"),
            ODD to preferences.getBoolean(key(ODD), false),
            CROP_RECT to preferences.getString(key(CROP_RECT), "").orEmpty(),
            CROP_RECT_ODD to preferences.getString(key(CROP_RECT_ODD), "").orEmpty(),
            REGIONS to regions,
        )
    }

    fun remember(book: String, before: UiState, after: UiState) {
        val fields = FIELDS.filter { before.value(it) != after.value(it) }
        if (fields.isEmpty()) return
        save(bookPrefix(book), after, fields)
    }

    fun saveFolder(folder: String, state: UiState) = save(folderPrefix(folder), state, FIELDS)

    private fun save(prefix: String, state: UiState, fields: List<String>) {
        preferences.edit {
            for (field in fields) when (field) {
                SPREAD, ODD -> putBoolean(prefix + field, state.b(field))
                CONTRAST, ENH, BLEACH -> putInt(prefix + field, state.n(field).roundToInt())
                REGIONS -> putString(prefix + field, JSONArray(state.strings(field)).toString())
                else -> putString(prefix + field, state.s(field))
            }
        }
    }

    fun hasLayout(book: String, folder: String? = null) = preferences.contains(bookPrefix(book) + LAYOUT) || hasFolder(folder)

    fun hasFolder(folder: String?) = folder?.let { preferences.contains(folderPrefix(it) + LAYOUT) } == true

    fun reset(book: String) = resetPrefix(bookPrefix(book))

    fun resetFolder(folder: String) = resetPrefix(folderPrefix(folder))

    private fun resetPrefix(prefix: String) {
        preferences.edit { FIELDS.forEach { remove(prefix + it) } }
    }

    private fun bookPrefix(book: String) = "pdf-appearance:${book.digest()}:"

    private fun folderPrefix(folder: String) = "pdf-folder-appearance:${folder.digest()}:"

    private companion object {
        const val LAYOUT = "r.pdf.layout"
        const val DIRECTION = "r.pdf.direction"
        const val SPREAD = "r.pdf.spread"
        const val CONTRAST = "r.pdf.contrast"
        const val ENH = "r.pdf.enh"
        const val BLEACH = "r.pdf.bleach"
        const val CROP_MODE = "r.pdf.crop"
        const val ODD = "r.pdf.odd"
        const val CROP_RECT = "r.pdf.cropRect"
        const val CROP_RECT_ODD = "r.pdf.cropRectOdd"
        const val REGIONS = "r.pdf.regions"
        val FIELDS = listOf(LAYOUT, DIRECTION, SPREAD, CONTRAST, ENH, BLEACH, CROP_MODE, ODD, CROP_RECT, CROP_RECT_ODD, REGIONS)
    }
}

internal fun buildPdfToneMatrix(contrast: Int, enhanceDark: Int, bleachLight: Int): FloatArray? {
    val c = contrast.coerceIn(0, 100)
    val enh = enhanceDark.coerceIn(0, 100)
    val bleach = bleachLight.coerceIn(0, 100)
    if (c == 0 && enh == 0 && bleach == 0) return null
    val cScale = 1f + c / 100f
    val cOff = (1f - cScale) * 127.5f
    val eScale = 1f + enh * 0.008f
    val eOff = 255f * (1f - eScale)
    val bScale = 1f + bleach * 0.006f
    val bOff = -bleach * 0.08f
    val scale = cScale * eScale * bScale
    val offset = ((cOff * eScale + eOff) * bScale) + bOff
    return floatArrayOf(
        scale, 0f, 0f, 0f, offset,
        0f, scale, 0f, 0f, offset,
        0f, 0f, scale, 0f, offset,
        0f, 0f, 0f, 1f, 0f,
    )
}
