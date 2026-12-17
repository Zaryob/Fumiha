package io.github.zaryob.fumiha

import android.content.Context
import io.github.zaryob.fumiha.engine.TurkishWordAutomaton

/**
 * Every Turkish word form the Turkish Data Depository's Hunspell dictionary allows (MPL-2.0), six
 * million of them, as the automaton scripts/TurkishWords.java makes. It is read once, when a scanned
 * Turkish page is first recognised, and takes some seven megabytes.
 */
internal typealias TurkishWords = TurkishWordAutomaton

internal object TurkishDictionary {
    @Volatile private var loaded: TurkishWords? = null

    /** Read from the app's assets once; null where it cannot be. */
    fun get(context: Context): TurkishWords? = loaded ?: synchronized(this) {
        loaded ?: runCatching {
            TurkishWords(context.assets.open("dictionaries/tr.dawg").use { it.readBytes() })
        }.onFailure { android.util.Log.w("Fumiha", "The Turkish words could not be read", it) }.getOrNull()?.also { loaded = it }
    }
}
