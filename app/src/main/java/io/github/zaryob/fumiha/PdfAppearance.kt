package io.github.zaryob.fumiha

import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.prototype.data.UiState
import kotlin.math.roundToInt

internal class PdfAppearance(private val preferences: SharedPreferences) {
    fun restore(state: UiState, book: String? = null): UiState {
        val prefix = book?.let(::prefix)
        fun key(field: String) = prefix?.let { it + field }?.takeIf(preferences::contains) ?: field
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
        val prefix = prefix(book)
        preferences.edit {
            for (field in fields) when (field) {
                SPREAD -> putBoolean(prefix + field, after.b(field))
                CONTRAST -> putInt(prefix + field, after.n(field).roundToInt())
                else -> putString(prefix + field, after.s(field))
            }
        }
    }

    fun hasLayout(book: String) = preferences.contains(prefix(book) + LAYOUT)

    fun reset(book: String) {
        val prefix = prefix(book)
        preferences.edit { FIELDS.forEach { remove(prefix + it) } }
    }

    private fun prefix(book: String) = "pdf-appearance:${book.digest()}:"

    private companion object {
        const val LAYOUT = "r.pdf.layout"
        const val DIRECTION = "r.pdf.direction"
        const val SPREAD = "r.pdf.spread"
        const val CONTRAST = "r.pdf.contrast"
        val FIELDS = listOf(LAYOUT, DIRECTION, SPREAD, CONTRAST)
    }
}
