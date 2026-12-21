package io.github.zaryob.fumiha

import android.content.ContentResolver
import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontStyle
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

internal data class CustomReaderFontFace(val path: String, val weight: Int, val italic: Boolean)

internal data class CustomReaderFontFamily(val name: String, val faces: List<CustomReaderFontFace>) {
    val regular: CustomReaderFontFace get() = faces.minBy { abs(it.weight - 400) + if (it.italic) 1000 else 0 }

    fun encode(): String = JSONArray(faces.map { face ->
        JSONObject().put("path", face.path).put("weight", face.weight).put("italic", face.italic)
    }).toString()
}

/** The typeface a reflowed PDF page draws its text with, from the reader's font settings. */
internal fun reflowTypeface(context: Context, fontKey: String, customPath: String, encodedFaces: String, weight: Int): Typeface {
    val base = when (fontKey) {
        "sans" -> Typeface.SANS_SERIF
        "mono" -> Typeface.MONOSPACE
        "accessible_dfa" -> runCatching {
            Typeface.createFromAsset(context.assets, "readium/readium-css/fonts/AccessibleDfA.otf")
        }.getOrElse { Typeface.SANS_SERIF }
        "ia_duospace" -> runCatching {
            Typeface.createFromAsset(context.assets, "readium/readium-css/fonts/iAWriterDuospace-Regular.ttf")
        }.getOrElse { Typeface.MONOSPACE }
        "dyslexic" -> runCatching {
            Typeface.createFromAsset(context.assets, "readium/fonts/OpenDyslexic-Regular.otf")
        }.getOrElse { Typeface.SANS_SERIF }
        "custom" -> readCustomFontFaces(encodedFaces, customPath)
            .filterNot { it.italic }
            .minByOrNull { abs(it.weight - weight) }
            ?.let { runCatching { Typeface.createFromFile(it.path) }.getOrNull() } ?: Typeface.SERIF
        else -> Typeface.SERIF
    }
    return if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, weight, false) else base
}

internal fun readCustomFontFaces(raw: String, legacyPath: String): List<CustomReaderFontFace> {
    val faces = runCatching { JSONArray(raw) }.getOrNull()
    return (0 until (faces?.length() ?: 0)).mapNotNull { index ->
        val face = faces?.optJSONObject(index) ?: return@mapNotNull null
        val weight = face.optInt("weight")
        val path = face.optString("path")
        if (weight in 1..1000 && File(path).isFile) CustomReaderFontFace(path, weight, face.optBoolean("italic")) else null
    }.ifEmpty { listOfNotNull(legacyPath.takeIf { File(it).isFile }?.let { CustomReaderFontFace(it, 400, false) }) }
}

internal fun importCustomFontFamily(resolver: ContentResolver, root: File, files: List<Uri>): CustomReaderFontFamily {
    require(files.isNotEmpty())
    root.mkdirs()
    val directory = Files.createTempDirectory(root.toPath(), "family-").toFile()
    try {
        val imported = files.distinct().mapIndexed { index, uri ->
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Fumiha Font"
            val extension = if (name.endsWith(".otf", ignoreCase = true)) "otf" else "ttf"
            val file = directory.resolve("face-$index.$extension")
            resolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { input.copyTo(it) }
            } ?: throw IOException("Font stream unavailable")
            val face = readFontFace(file)
            name.substringBeforeLast('.') to face
        }
        val faces = imported.map { it.second }.distinctBy { it.weight to it.italic }
        val regular = CustomReaderFontFamily("", faces).regular
        val name = imported.first { it.second == regular }.first
            .replace(Regex("(?i)[ _-](regular|normal|book|bold|italic|bolditalic)$"), "")
            .replace(Regex("[^\\p{L}\\p{N}. _-]"), " ").trim().take(36)
            .ifEmpty { "Fumiha Font" }
        return CustomReaderFontFamily(name, faces)
    } catch (error: Exception) {
        directory.deleteRecursively()
        throw error
    }
}

private fun readFontFace(file: File): CustomReaderFontFace {
    val magic = file.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
    if (file.length() < 32 || (!magic.contentEquals(byteArrayOf(0, 1, 0, 0)) &&
            magic.decodeToString() !in setOf("OTTO", "true", "ttcf"))) {
        throw IOException("Unsupported font format")
    }
    if (Build.VERSION.SDK_INT >= 29) {
        val style = Font.Builder(file).build().style
        return CustomReaderFontFace(file.absolutePath, style.weight, style.slant == FontStyle.FONT_SLANT_ITALIC)
    }
    val typeface = Typeface.createFromFile(file)
    val weight = if (Build.VERSION.SDK_INT >= 28) typeface.weight else if (typeface.isBold) 700 else 400
    return CustomReaderFontFace(file.absolutePath, weight, typeface.isItalic)
}
