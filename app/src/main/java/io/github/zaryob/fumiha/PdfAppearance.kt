package io.github.zaryob.fumiha

import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.prototype.data.UiState
import kotlin.math.roundToInt

internal class PdfAppearance(private val preferences: SharedPreferences) {
    fun restore(state: UiState, book: String? = null, folder: String? = null): UiState {
        val prefixes = listOfNotNull(book?.let(::bookPrefix), folder?.let(::folderPrefix))
        fun key(field: String) = prefixes.firstNotNullOfOrNull { (it + field).takeIf(preferences::contains) } ?: field
        return state.update(
            LAYOUT to preferences.getString(key(LAYOUT), "page"),
            DIRECTION to preferences.getString(key(DIRECTION), "system"),
            SPREAD to preferences.getBoolean(key(SPREAD), false),
            CONTRAST to preferences.getInt(key(CONTRAST), 0),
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
                SPREAD -> putBoolean(prefix + field, state.b(field))
                CONTRAST -> putInt(prefix + field, state.n(field).roundToInt())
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
        val FIELDS = listOf(LAYOUT, DIRECTION, SPREAD, CONTRAST)
    }
}
