package io.github.zaryob.fumiha.pdf

import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.core.content.edit
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.roundToInt
import org.json.JSONArray

class PdfAppearance(private val preferences: SharedPreferences) {
    fun restore(state: UiState, book: String? = null, folder: String? = null, defaultLayout: String = "page"): UiState {
        val prefixes = listOfNotNull(book?.let(::bookPrefix), folder?.let(::folderPrefix))
        fun key(field: String) = prefixes.firstNotNullOfOrNull { (it + field).takeIf(preferences::contains) } ?: field
        val rawRegions = preferences.getString(key(REGIONS), null)
        val regions = rawRegions?.let { raw ->
            runCatching { JSONArray(raw).let { arr -> List(arr.length()) { arr.optString(it) }.filter { it.isNotEmpty() } } }.getOrNull()
        } ?: emptyList()
        return state.update(
            LAYOUT to preferences.getString(key(LAYOUT), defaultLayout),
            DIRECTION to preferences.getString(key(DIRECTION), "system"),
            TURN to preferences.getString(key(TURN), "auto"),
            SPREAD to preferences.getBoolean(key(SPREAD), false),
            CONTRAST to preferences.getInt(key(CONTRAST), 0),
            ENH to preferences.getInt(key(ENH), 0),
            BLEACH to preferences.getInt(key(BLEACH), 0),
            SHARPEN to preferences.getInt(key(SHARPEN), 0),
            WATERMARK to preferences.getInt(key(WATERMARK), 0),
            CROP_MODE to (preferences.getString(key(CROP_MODE), "auto") ?: "auto"),
            ODD to preferences.getBoolean(key(ODD), false),
            SPLIT_RTL to preferences.getBoolean(key(SPLIT_RTL), false),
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
                SPREAD, ODD, SPLIT_RTL -> putBoolean(prefix + field, state.b(field))
                CONTRAST, ENH, BLEACH, SHARPEN, WATERMARK -> putInt(prefix + field, state.n(field).roundToInt())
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
        const val TURN = "r.pdf.turn"
        const val SPREAD = "r.pdf.spread"
        const val CONTRAST = "r.pdf.contrast"
        const val ENH = "r.pdf.enh"
        const val BLEACH = "r.pdf.bleach"
        const val SHARPEN = "r.pdf.sharpen"
        const val WATERMARK = "r.pdf.watermark"
        const val CROP_MODE = "r.pdf.crop"
        const val ODD = "r.pdf.odd"
        const val SPLIT_RTL = "r.pdf.splitRtl"
        const val CROP_RECT = "r.pdf.cropRect"
        const val CROP_RECT_ODD = "r.pdf.cropRectOdd"
        const val REGIONS = "r.pdf.regions"
        val FIELDS = listOf(LAYOUT, DIRECTION, TURN, SPREAD, CONTRAST, ENH, BLEACH, SHARPEN, WATERMARK, CROP_MODE, ODD, SPLIT_RTL, CROP_RECT, CROP_RECT_ODD, REGIONS)
    }
}

fun buildPdfToneMatrix(
    contrast: Int,
    enhanceDark: Int,
    bleachLight: Int,
    watermarkFade: Int = 0,
    invert: Boolean = false,
    sepia: Boolean = false,
): FloatArray? {
    val c = contrast.coerceIn(0, 100)
    val enh = enhanceDark.coerceIn(0, 100)
    val bleach = bleachLight.coerceIn(0, 100)
    val wm = watermarkFade.coerceIn(0, 100)
    if (c == 0 && enh == 0 && bleach == 0 && wm == 0 && !invert && !sepia) return null
    val cScale = 1f + c / 100f
    val cOff = (1f - cScale) * 127.5f
    val eScale = 1f + enh * 0.008f
    val eOff = 255f * (1f - eScale)
    val bScale = 1f + bleach * 0.006f
    val bOff = -bleach * 0.08f
    // Watermark fade maps faint light greys above threshold to pure white while keeping dark text black.
    val wThreshold = (255f - wm * 1.15f).coerceAtLeast(110f)
    val wScale = if (wm > 0) 255f / wThreshold else 1f
    val baseScale = cScale * eScale * bScale * wScale
    val baseOffset = (((cOff * eScale + eOff) * bScale) + bOff) * wScale
    val scale = if (invert) -baseScale else baseScale
    val offset = if (invert) 255f - baseOffset else baseOffset
    // The page is washed to the app's own sepia paper (#F6EFE2), so that it stands on the sheet as if
    // printed there and the white of a scanned page no longer shows through.
    val rMul = if (!invert && sepia) 0.965f else 1.0f
    val gMul = if (!invert && sepia) 0.937f else 1.0f
    val bMul = if (!invert && sepia) 0.886f else 1.0f
    return floatArrayOf(
        scale * rMul, 0f, 0f, 0f, offset * rMul,
        0f, scale * gMul, 0f, 0f, offset * gMul,
        0f, 0f, scale * bMul, 0f, offset * bMul,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** Fast 4-neighbour unsharp mask on ARGB pixels for scanned PDF clarity. */
internal fun sharpenArgbPixels(pixels: IntArray, width: Int, height: Int, amount: Int): IntArray {
    val clamped = amount.coerceIn(0, 100)
    if (clamped == 0 || width < 3 || height < 3 || pixels.size < width * height) return pixels
    val k = clamped / 100f * 1.2f
    val out = pixels.copyOf()
    for (y in 1 until height - 1) {
        val row = y * width
        for (x in 1 until width - 1) {
            val idx = row + x
            val c = pixels[idx]
            val l = pixels[idx - 1]
            val r = pixels[idx + 1]
            val u = pixels[idx - width]
            val d = pixels[idx + width]

            val cr = (c shr 16) and 0xFF
            val cg = (c shr 8) and 0xFF
            val cb = c and 0xFF

            val br = (((l shr 16) and 0xFF) + ((r shr 16) and 0xFF) + ((u shr 16) and 0xFF) + ((d shr 16) and 0xFF)) ushr 2
            val bg = (((l shr 8) and 0xFF) + ((r shr 8) and 0xFF) + ((u shr 8) and 0xFF) + ((d shr 8) and 0xFF)) ushr 2
            val bb = ((l and 0xFF) + (r and 0xFF) + (u and 0xFF) + (d and 0xFF)) ushr 2

            val nr = (cr + ((cr - br) * k).roundToInt()).coerceIn(0, 255)
            val ng = (cg + ((cg - bg) * k).roundToInt()).coerceIn(0, 255)
            val nb = (cb + ((cb - bb) * k).roundToInt()).coerceIn(0, 255)
            out[idx] = (c and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
        }
    }
    return out
}

fun sharpenPdfBitmap(source: Bitmap, amount: Int): Bitmap {
    val clamped = amount.coerceIn(0, 100)
    if (clamped == 0 || source.isRecycled || source.width < 3 || source.height < 3) return source
    return try {
        val readable = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: return source
        } else {
            source
        }
        try {
            val w = readable.width
            val h = readable.height
            val pixels = IntArray(w * h)
            readable.getPixels(pixels, 0, w, 0, 0, w, h)
            val sharpened = sharpenArgbPixels(pixels, w, h, clamped)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(sharpened, 0, w, 0, 0, w, h)
            }
        } finally {
            if (readable !== source && !readable.isRecycled) readable.recycle()
        }
    } catch (_: Throwable) {
        source
    }
}
