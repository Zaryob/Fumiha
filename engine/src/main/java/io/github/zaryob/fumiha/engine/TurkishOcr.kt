package io.github.zaryob.fumiha.engine

/**
 * Pure-Kotlin Turkish Hunspell word automaton (`tr.dawg`, magic `0x46445731`) shared across
 * Android and iOS to restore dotless `ı`, swapped `ű`/`ő`, digit `1`, and uppercase OCR errors
 * on scanned Turkish pages.
 */
class TurkishWordAutomaton(private val bytes: ByteArray) {
    private val alphabet: String
    private val root: Int
    private val body: Int

    init {
        require(bytes.size >= 12 && readIntAt(0) == MAGIC) { "Not a word automaton" }
        val lettersLen = readIntAt(4)
        require(lettersLen in 0..bytes.size - 12) { "Corrupt automaton header" }
        alphabet = bytes.decodeToString(startIndex = 8, endIndex = 8 + lettersLen, throwOnInvalidSequence = false)
        root = readIntAt(8 + lettersLen)
        body = 12 + lettersLen
    }

    private fun readIntAt(offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)

    /** Whether [word], in Turkish lower case, is a known Turkish word form. */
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
     * Restores a single Turkish word whose dotless `ı` was omitted or misread as `i`, or vice
     * versa, within 1 or 2 edits when unambiguous in the dictionary.
     */
    fun restoreDotlessI(word: String): String? {
        if (word.length < 3 || word.any { !it.isLetter() }) return null
        val lower = word.lowercaseTurkish()
        if (lower.any { alphabet.indexOf(it) < 0 } || has(lower)) return null
        val near = changes(lower)
        val found = near.filter(::has).toSet().ifEmpty { near.flatMap(::changes).filter(::has).toSet() }
        val meant = found.singleOrNull() ?: return null
        return when {
            word.all { !it.isLetter() || it.isUpperCase() } -> meant.uppercaseTurkish()
            word.first().isUpperCase() -> meant.titlecaseFirstTurkish()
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

    private companion object {
        private const val MAGIC = 0x46445731
    }
}

private fun Char.lowercaseTurkish(): Char = when (this) {
    'I' -> 'ı'
    'İ' -> 'i'
    else -> lowercaseChar()
}

private fun Char.uppercaseTurkish(): Char = when (this) {
    'i' -> 'İ'
    'ı' -> 'I'
    else -> uppercaseChar()
}

private fun String.lowercaseTurkish(): String = buildString(length) {
    for (c in this@lowercaseTurkish) append(c.lowercaseTurkish())
}

private fun String.uppercaseTurkish(): String = buildString(length) {
    for (c in this@uppercaseTurkish) append(c.uppercaseTurkish())
}

private fun String.titlecaseFirstTurkish(): String =
    if (isEmpty()) this else first().uppercaseTurkish() + substring(1)

private const val TURKISH_ONLY_CHARS = "şğıİŞĞ"
private val ocrTokenRegex = Regex("""[^\s.,;:!?"'’()\[\]]+""")

fun loadTurkishWordAutomaton(bytes: ByteArray): TurkishWordAutomaton? =
    runCatching { TurkishWordAutomaton(bytes) }.getOrNull()

fun looksLikeTurkishOcrPage(texts: List<String>): Boolean =
    texts.sumOf { line -> line.count { it in TURKISH_ONLY_CHARS } } >= 3

fun restoreTurkishOcrText(text: String, words: TurkishWordAutomaton? = null): String {
    val letters = text.map {
        when (it) {
            'ű' -> 'ü'
            'ő' -> 'ö'
            'Ű' -> 'Ü'
            'Ő' -> 'Ö'
            else -> it
        }
    }.joinToString("")
    return ocrTokenRegex.replace(letters) { found ->
        val word = repairTurkishToken(found.value)
        words?.restoreDotlessI(word) ?: word
    }
}

private fun repairTurkishToken(word: String): String {
    var fixed = word
    val letters = fixed.indices.filter { fixed[it].isLetter() }
    if (letters.size >= 2 && '1' in fixed && fixed.none { it.isDigit() && it != '1' }) {
        fixed = buildString(fixed.length) {
            for (i in fixed.indices) {
                val beside = fixed.getOrNull(i - 1)?.isLowerCase() == true || fixed.getOrNull(i + 1)?.isLowerCase() == true
                append(if (fixed[i] == '1' && beside) 'ı' else fixed[i])
            }
        }
    }
    if (letters.size >= 3 && fixed[letters[0]].isLowerCase() && letters.drop(1).all { fixed[it].isUpperCase() }) {
        val first = letters[0]
        fixed = fixed.substring(0, first) + fixed[first].uppercaseTurkish() + fixed.substring(first + 1)
    }
    return fixed
}
