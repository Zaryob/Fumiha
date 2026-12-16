package io.github.zaryob.fumiha

import android.content.Context
import java.io.DataInputStream
import java.util.Locale

/**
 * Every Turkish word form the Turkish Data Depository's Hunspell dictionary allows (MPL-2.0), six
 * million of them, as the automaton scripts/TurkishWords.java makes. It is read once, when a scanned
 * Turkish page is first recognised, and takes some seven megabytes.
 */
internal class TurkishWords(private val bytes: ByteArray) {
    private val alphabet: String
    private val root: Int
    private val body: Int

    init {
        val input = DataInputStream(bytes.inputStream())
        require(input.readInt() == MAGIC) { "Not a word automaton" }
        val letters = ByteArray(input.readInt()).also(input::readFully)
        alphabet = String(letters, Charsets.UTF_8)
        root = input.readInt()
        body = 12 + letters.size
    }

    /** Whether [word], in lower case, is a Turkish word. */
    fun has(word: String): Boolean {
        var state = root
        var accepts = false
        for (letter in word) {
            val wanted = alphabet.indexOf(letter)
            if (wanted < 0 || state == 0) return false
            var at = body + state
            while (true) {
                val arc = at
                val head = bytes[at++].toInt() and 0xff
                var target = 0
                if (head and 0x80 == 0) {
                    var back = 0
                    var shift = 0
                    do {
                        val part = bytes[at++].toInt() and 0xff
                        back = back or ((part and 0x7f) shl shift)
                        shift += 7
                    } while (part and 0x80 != 0)
                    target = arc - body - back
                }
                if (head and 0x1f == wanted) {
                    state = target
                    accepts = head and 0x40 != 0
                    break
                }
                if (head and 0x20 != 0) return false
            }
        }
        return accepts
    }

    /**
     * The one word [word] was meant to be when a dotless ı was not seen, or seen as a dotted i, or the
     * other way round: within one change, or else two, and only when no other word is as near. Words
     * the dictionary knows, and those it does not that could be more than one, are left as they are.
     */
    fun restoreDotlessI(word: String): String? {
        if (word.length < 3 || word.any { !it.isLetter() }) return null
        val lower = word.lowercase(TURKISH)
        if (lower.any { alphabet.indexOf(it) < 0 } || has(lower)) return null
        val near = changes(lower)
        val found = near.filter(::has).toSet().ifEmpty { near.flatMap(::changes).filter(::has).toSet() }
        val meant = found.singleOrNull() ?: return null
        return when {
            word.all { !it.isLetter() || it.isUpperCase() } -> meant.uppercase(TURKISH)
            word.first().isUpperCase() -> meant.replaceFirstChar { it.titlecase(TURKISH) }
            else -> meant
        }
    }

    private fun changes(word: String): List<String> = buildList {
        for (i in word.indices) when (word[i]) {
            'i' -> add(word.substring(0, i) + 'ı' + word.substring(i + 1))
            'ı' -> add(word.substring(0, i) + 'i' + word.substring(i + 1))
        }
        for (i in 0..word.length) add(word.substring(0, i) + 'ı' + word.substring(i))
    }

    companion object {
        private const val MAGIC = 0x46445731
        private val TURKISH: Locale = Locale.forLanguageTag("tr")
        @Volatile private var loaded: TurkishWords? = null

        /** Read from the app's assets once; null where it cannot be. */
        fun get(context: Context): TurkishWords? = loaded ?: synchronized(this) {
            loaded ?: runCatching {
                TurkishWords(context.assets.open("dictionaries/tr.dawg").use { it.readBytes() })
            }.onFailure { android.util.Log.w("Fumiha", "The Turkish words could not be read", it) }.getOrNull()?.also { loaded = it }
        }
    }
}
