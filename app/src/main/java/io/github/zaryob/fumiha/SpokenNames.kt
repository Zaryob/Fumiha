package io.github.zaryob.fumiha

import java.util.Locale

internal class SpokenNames(val own: Map<String, String> = emptyMap()) {
    private val shared = io.github.zaryob.fumiha.engine.SpokenNames(own)

    fun apply(text: String, locale: Locale): String =
        shared.apply(text, locale.toLanguageTag())

    fun reading(name: String, locale: Locale): String? =
        shared.reading(name, locale.toLanguageTag())

    companion object {
        @Volatile
        var current = SpokenNames()

        fun named(selected: String): String =
            io.github.zaryob.fumiha.engine.SpokenNames.named(selected)
    }
}
