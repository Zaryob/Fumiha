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
            val wanted = alphabet.indexOf(letter.withoutCircumflex())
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
     * The recognition puts a dot on an `ı` far more often than it loses the dot of an `i`, so an `ı`
     * read as an `i` comes first. A word with only its first letter in capitals is more often a name
     * than a misread word: its `ı` is looked for, and the strokes of an `ı` or an `l` misread, but no
     * letter is given marks it was printed without.
     */
    fun restoreLetters(word: String): String? {
        if (word.length < 3 || word.any { !it.isLetter() }) return null
        val lower = word.lowercaseTurkish()
        if (lower.any { alphabet.indexOf(it.withoutCircumflex()) < 0 } || has(lower)) return null
        val name = word.first().isUpperCase() && word.drop(1).none { it.isUpperCase() }
        val undotted = changes(lower, dotted = false)
        val dotless = undotted + changes(lower, dotted = true)
        val misread = misreadings(lower, name)
        // An `h` is more often an `l` and an `ı` run together than an `ı` alone.
        val joined = lower.indices.filter { lower[it] == 'h' }.map { lower.replaceRange(it, it + 1, "ı") }
        val found = sequenceOf(
            { undotted }, { dotless }, { dotless.flatMap(::changes) }, { misread }, { joined }, { misread.flatMap(::changes) },
        ).map { tier ->
            // The dictionary keeps names in small letters with an `i` for their capital I as well as
            // their İ, so it cannot tell which of the two opens a word.
            tier().filter { it.length >= 3 && has(it) && !(word[0] == 'I' && it[0] == 'i') }.toSet()
        }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val meant = found.singleOrNull() ?: return null
        return when {
            word.all { !it.isLetter() || it.isUpperCase() } -> meant.uppercaseTurkish()
            word.first().isUpperCase() -> meant.titlecaseFirstTurkish()
            else -> meant
        }
    }

    private fun changes(word: String): List<String> = changes(word, dotted = false) + changes(word, dotted = true)

    /** [word] with one `i` read as `ı`, or an `ı` that was not seen; or, if [dotted], one `ı` read as `i`. */
    private fun changes(word: String, dotted: Boolean): List<String> = buildList {
        val seen = if (dotted) 'ı' else 'i'
        for (i in word.indices) if (word[i] == seen) add(word.substring(0, i) + (if (dotted) 'i' else 'ı') + word.substring(i + 1))
        if (!dotted) for (i in 0..word.length) add(word.substring(0, i) + 'ı' + word.substring(i))
    }

    private fun misreadings(word: String, name: Boolean): List<String> = buildList {
        for (i in word.indices) {
            val letters = if (name) STROKES_MISREAD[word[i]] else MISREAD_LETTERS[word[i]]
            for (meant in letters.orEmpty()) add(word.substring(0, i) + meant + word.substring(i + 1))
            if (word[i] == 'i' || word[i] == 'ı') add(word.removeRange(i, i + 1))
            for ((seen, meant) in if (name) STROKE_PAIRS else MISREAD_PAIRS) {
                if (word.startsWith(seen, i)) add(word.replaceRange(i, i + seen.length, meant))
            }
        }
    }

    private companion object {
        private const val MAGIC = 0x46445731

        /** Letters read without their cedilla, breve or dots, or with the wrong dots. */
        private val MISREAD_LETTERS = mapOf(
            'o' to "ö", 'u' to "üı", 'c' to "ç", 's' to "ş", 'g' to "ğ", 'ü' to "ö", 'ö' to "ü", 'i' to "ül",
        )

        /** Only the strokes of an `l` read as an `i`. */
        private val STROKES_MISREAD = mapOf('i' to "l")

        /** Strokes of an `ı` or an `l` read as another letter. */
        private val STROKE_PAIRS = listOf("nn" to "ın", "m" to "ın", "h" to "lı")

        /** Letters seen as two, and two letters seen as one. */
        private val MISREAD_PAIRS = listOf("oo" to "ö", "uu" to "ü", "ii" to "ü") + STROKE_PAIRS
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

private fun Char.withoutCircumflex(): Char = when (this) {
    'â' -> 'a'
    'î' -> 'i'
    'û' -> 'u'
    else -> this
}

private const val BACK_VOWELS = "aıouâû"
private const val FRONT_VOWELS = "eiöüî"

/** Whether every `i` and `ı` in [this], a word in small letters, follows a vowel of its own kind. */
private fun String.inHarmony(): Boolean {
    var back: Boolean? = null
    for (letter in this) {
        val isBack = when (letter) {
            in BACK_VOWELS -> true
            in FRONT_VOWELS -> false
            else -> continue
        }
        if ((letter == 'i' || letter == 'ı') && back != null && back != isBack) return false
        back = isBack
    }
    return true
}

private const val TURKISH_ONLY_CHARS = "şğıİŞĞ"
/** A word an apostrophe parts from its ending, as only a name is: it opens with a capital. */
private val nameBeforeEndingRegex = Regex("""(?<!\p{L})\p{Ll}\p{L}*(?=['’]\p{Ll})""")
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
            'í', 'ì' -> 'i'
            'Í', 'Ì' -> 'İ'
            else -> it
        }
    }.joinToString("").replace(nameBeforeEndingRegex) { found ->
        // An `l` before a consonant is a capital I or İ misread, which is told below.
        val misreadI = found.value[0] == 'l' && found.value.getOrNull(1)?.let { it !in BACK_VOWELS && it !in FRONT_VOWELS } == true
        if (misreadI) found.value else found.value.titlecaseFirstTurkish()
    }
    return ocrTokenRegex.replace(letters) { found ->
        var word = repairTurkishToken(found.value)
        if (words != null) word = restoreCapitalI(word, words)
        words?.restoreLetters(word) ?: word
    }
}

/**
 * A word that opens with an `l` and a consonant, as no Turkish word does, opened with a capital `I`
 * or `İ` read as an `l`. Which of the two a word with an `ı` in the dictionary tells, or else the
 * vowel that follows.
 */
private fun restoreCapitalI(word: String, words: TurkishWordAutomaton): String {
    if (!opensWithMisreadL(word, words)) return word
    val rest = word.takeWhile { it.isLetter() }.substring(1)
    val front = rest.firstOrNull { it in BACK_VOWELS || it in FRONT_VOWELS }?.let { it in FRONT_VOWELS } == true
    return (if (!words.has("ı$rest") && front) 'İ' else 'I') + word.substring(1)
}

private fun opensWithMisreadL(word: String, words: TurkishWordAutomaton): Boolean {
    if (word.length < 3 || word[0] != 'l' || !word[1].isLowerCase() || word[1] in BACK_VOWELS || word[1] in FRONT_VOWELS) return false
    val letters = word.takeWhile { it.isLetter() }
    return letters.length >= 3 && letters.none { it.isUpperCase() } && !words.has(letters)
}

/**
 * [word] with each `i` that [dotless] says was printed without a dot read as the `ı` it is. The
 * recognition puts a dot on an `ı` where the word around it suits an `i` better, so a word it read
 * that is not a Turkish word, or not one in vowel harmony, is looked at letter by letter. A word
 * read right is left alone, and so is a word that would not become one. A capital `I` read as an
 * `İ`, or as an `l` before a consonant, is told from an `İ` by its dot as well.
 */
fun restoreDotlessI(word: String, words: TurkishWordAutomaton?, dotless: (index: Int) -> Boolean): String {
    if (words == null) return word
    val start = word.indexOfFirst { it.isLetter() }
    if (start < 0) return word
    // Only the word itself: after an apostrophe comes its ending, and with it a name's.
    val end = (start until word.length).firstOrNull { !word[it].isLetter() } ?: word.length
    val core = word.substring(start, end)
    if (core.length < 2 || core.drop(1).any { it.isUpperCase() }) return word
    val capital = when {
        core[0] == 'İ' -> if (dotless(start)) 'I' else null
        opensWithMisreadL(core, words) -> if (dotless(start)) 'I' else 'İ'
        else -> null
    }
    if (capital != null) return restoreDotlessI(word.substring(0, start) + capital + word.substring(start + 1), words, dotless)
    val lower = core.lowercaseTurkish()
    if ('i' !in core || words.has(lower) && lower.inHarmony()) return word
    val flips = (start until end).filter { word[it] == 'i' && dotless(it) }
    if (flips.isEmpty()) return word
    val read = word.toCharArray().also { for (i in flips) it[i] = 'ı' }.concatToString()
    val readCore = read.substring(start, end)
    val restored = words.has(readCore.lowercaseTurkish()) || words.restoreLetters(readCore).let { it != null && it != core }
    return if (restored) read else word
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
    if (letters.size >= 2 && fixed[letters[0]] == 'Î' && fixed[letters[1]].isLowerCase()) {
        fixed = fixed.substring(0, letters[0]) + 'İ' + fixed.substring(letters[0] + 1)
    }
    // Among capitals a small `i` is an İ that lost its size; among small letters a capital I is an ı.
    if (letters.size >= 3) {
        val small = letters.filter { fixed[it].isLowerCase() }
        val capitals = letters.filter { fixed[it].isUpperCase() }
        val at = when {
            small.size == 1 && fixed[small[0]] in "iî" -> small[0]
            capitals.size == 1 && capitals[0] != letters[0] && fixed[capitals[0]] == 'I' -> capitals[0]
            else -> -1
        }
        if (at >= 0) fixed = fixed.substring(0, at) + (if (fixed[at] == 'I') 'ı' else 'İ') + fixed.substring(at + 1)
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
    if (wordRight - wordLeft < 4) return false
    val line = PrintedLine.of(ink, top, bottom, left, right) ?: return false
    val first = (wordLeft until wordRight).firstOrNull { x -> x in left until right && line.printed[x - left].any { it } } ?: return false
    // The first few columns hold the stem of the first letter and nothing of the next.
    val stem = (first until minOf(right, first + maxOf(2, line.height / 8)))
    val letterTop = (0 until line.height).firstOrNull { y -> stem.any { line.printed[it - left][y] } } ?: return false
    return letterTop > (line.tallest + line.small) / 2
}

/**
 * Whether a small letter printed between [letterLeft] and [letterRight] has no dot over it, as an
 * `ı` has and an `i` does not. The rest is as for [firstLetterIsSmall].
 */
fun letterIsDotless(
    ink: (x: Int, y: Int) -> Boolean, top: Int, bottom: Int, left: Int, right: Int, letterLeft: Int, letterRight: Int,
): Boolean {
    val line = PrintedLine.of(ink, top, bottom, left, right) ?: return false
    // The box the recognition gives a letter reaches into the letters beside it.
    val inset = (letterRight - letterLeft) / 4
    val columns = (letterLeft + inset until letterRight - inset).filter { it in left until right }
    if (columns.isEmpty() || columns.none { x -> (line.small until line.height).any { line.printed[x - left][it] } }) return false
    // A dot stands above the small letters, apart from the stroke below it.
    return columns.none { x ->
        (0 until line.small - 1).any { y ->
            ink(x, top + y) && ink(x, top + y + 1) && (y + 2..line.small).any { !ink(x, top + it) }
        }
    }
}

private class PrintedLine(val printed: Array<BooleanArray>, val height: Int, val tallest: Int, val small: Int) {
    companion object {
        fun of(ink: (x: Int, y: Int) -> Boolean, top: Int, bottom: Int, left: Int, right: Int): PrintedLine? {
            val height = bottom - top
            if (height < 8 || right - left < height) return null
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
            // Most of the ink lies between the top of the small letters and the baseline; above them
            // stand only the capitals and the letters that reach up.
            val rows = IntArray(height) { y -> printed.count { it[y] } }
            val most = rows.max()
            if (most == 0) return null
            val tallest = rows.indexOfFirst { it >= maxOf(2, most / 10) }
            val small = rows.indexOfFirst { it >= most * 2 / 5 }
            if (small - tallest < 3) return null
            return PrintedLine(printed, height, tallest, small)
        }
    }
}
