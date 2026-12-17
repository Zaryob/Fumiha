package io.github.zaryob.fumiha.engine

/**
 * Pure-Kotlin Turkish Hunspell word automaton (`tr.dawg`, magic `0x46445731`) shared across
 * Android and iOS to restore dotless `ı`, misread `ö`, `ü`, `ş`, `ç` and `ğ`, digit `1`, and
 * uppercase OCR errors on scanned Turkish pages.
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
     * Restores a single Turkish word the recognition misread, where only one dictionary word can
     * have been meant. A dotless `ı` that was not seen, or seen as an `i`, is looked for first, at
     * most twice; only where that finds no word, one other letter read the way Turkish letters are
     * misread, such as `ö` as `o` or `oo`, `ş` as `s`, or `ın` as `m`, with at most one `ı` besides.
     * A word with only its first letter in capitals is more often a name than a misread word, and
     * only its `ı` is looked for.
     */
    fun restoreLetters(word: String): String? {
        if (word.length < 3 || word.any { !it.isLetter() }) return null
        val lower = word.lowercaseTurkish()
        if (lower.any { alphabet.indexOf(it) < 0 } || has(lower)) return null
        val name = word.first().isUpperCase() && word.drop(1).none { it.isUpperCase() }
        val dotless = changes(lower)
        val misread = if (name) emptyList() else misreadings(lower)
        val found = sequenceOf(
            { dotless }, { dotless.flatMap(::changes) }, { misread }, { misread.flatMap(::changes) },
        ).map { tier -> tier().filter(::has).toSet() }.firstOrNull { it.isNotEmpty() }.orEmpty()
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

    private fun misreadings(word: String): List<String> = buildList {
        for (i in word.indices) {
            for (meant in MISREAD_LETTERS[word[i]].orEmpty()) add(word.substring(0, i) + meant + word.substring(i + 1))
            if (word[i] == 'i' || word[i] == 'ı') add(word.removeRange(i, i + 1))
            for ((seen, meant) in MISREAD_PAIRS) if (word.startsWith(seen, i)) add(word.replaceRange(i, i + seen.length, meant))
        }
    }

    private companion object {
        private const val MAGIC = 0x46445731

        /** Letters read without their cedilla, breve or dots, or with the wrong dots. */
        private val MISREAD_LETTERS = mapOf(
            'o' to "ö", 'u' to "ü", 'c' to "ç", 's' to "ş", 'g' to "ğ", 'ü' to "ö", 'ö' to "ü", 'i' to "ü",
        )

        /** Letters seen as two, and two letters seen as one. */
        private val MISREAD_PAIRS = listOf("oo" to "ö", "uu" to "ü", "ii" to "ü", "nn" to "ın", "m" to "ın", "h" to "lı")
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
            'ű', 'ũ', 'ū' -> 'ü'
            'ő', 'õ', 'ō', 'ồ', 'ố' -> 'ö'
            'Ű', 'Ũ', 'Ū' -> 'Ü'
            'Ő', 'Õ', 'Ō' -> 'Ö'
            'ș' -> 'ş'
            'Ș' -> 'Ş'
            else -> it
        }
    }.joinToString("")
    return ocrTokenRegex.replace(letters) { found ->
        val word = repairTurkishToken(found.value)
        words?.restoreLetters(word) ?: word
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

/**
 * Whether [word], which follows [before] on the page, may be a word that opens with a dotless `ı`
 * read as a capital `I`: it goes on in small letters, it does not begin a sentence, and with an `ı`
 * it is a Turkish word. Whether it is can only be told by the height of its first letter.
 */
fun mayOpenWithSmallI(word: String, before: String?, words: TurkishWordAutomaton?): Boolean {
    if (words == null || before == null || word.length < 3 || word[0] != 'I' || !word[1].isLowerCase()) return false
    if (before.trimEnd().lastOrNull { !it.isWhitespace() && it !in "\"'‘’“”«»()" } in setOf('.', '!', '?', '…', ':', null)) return false
    val letters = word.takeWhile { it.isLetter() }
    return letters.length >= 3 && letters.drop(1).all { it.isLowerCase() } && words.has("ı" + letters.substring(1).lowercaseTurkish())
}

/**
 * Whether the first letter of a printed word is no taller than a small letter. Text recognition
 * reads a dotless `ı` that opens a word as a capital `I`, and only its height tells the two apart.
 * [ink] says whether the pixel at x, y is printed. The line runs from [top] to [bottom]; the word
 * from [wordLeft] to [wordRight], and the letters around it it is measured against from [left] to
 * [right], all in pixels.
 */
fun firstLetterIsSmall(
    ink: (x: Int, y: Int) -> Boolean, top: Int, bottom: Int, left: Int, right: Int, wordLeft: Int, wordRight: Int,
): Boolean {
    val height = bottom - top
    if (height < 8 || right - left < height || wordRight - wordLeft < 4) return false
    // Only ink that runs down for a few pixels is a letter's; a speck of dirt is not.
    val printed = Array(right - left) { column ->
        val x = left + column
        val dark = BooleanArray(height) { ink(x, top + it) }
        val kept = BooleanArray(height)
        var start = 0
        while (start < height) {
            if (!dark[start]) { start++; continue }
            var end = start
            while (end < height && dark[end]) end++
            if (end - start >= 3) for (y in start until end) kept[y] = true
            start = end
        }
        kept
    }
    // Most of the ink lies between the top of the small letters and the baseline; above them stand
    // only the capitals and the letters that reach up.
    val rows = IntArray(height) { y -> printed.count { it[y] } }
    val most = rows.max()
    if (most == 0) return false
    val tallest = rows.indexOfFirst { it >= maxOf(2, most / 10) }
    val small = rows.indexOfFirst { it >= most * 2 / 5 }
    if (small - tallest < 3) return false
    val first = (wordLeft until wordRight).firstOrNull { x -> x in left until right && printed[x - left].any { it } } ?: return false
    // The first few columns hold the stem of the first letter and nothing of the next.
    val stem = (first until minOf(right, first + maxOf(2, height / 8)))
    val letterTop = (0 until height).firstOrNull { y -> stem.any { printed[it - left][y] } } ?: return false
    return letterTop > (tallest + small) / 2
}
