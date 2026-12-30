package io.github.zaryob.fumiha.data

/*
 * A bookmark's record is the place it was put on, written as each kind of book writes a place. The
 * first words of its page go into the same record, where a version that does not know them reads
 * the place as before: as one more field of a place that is a JSON object, after the others in a
 * place that is a line of parts.
 */

private const val WORDS_FIELD = "firstWords"
private const val WORDS_PART = ":words="

/** More than a phone's row holds; the row cuts it off itself. */
private const val WORDS_LENGTH = 120

/** The words a page's [text] begins with, on one line. */
fun firstWords(text: String): String {
    val line = StringBuilder()
    var gap = false
    for (letter in text) {
        when {
            // What only tells where a word may be broken, and a file's own marks, are no letters.
            letter == '\u00AD' || letter == '\u200B' || letter == '\uFEFF' || letter == '\uFFFC' -> Unit
            letter.isWhitespace() || letter.isISOControl() -> gap = line.isNotEmpty()
            else -> {
                if (gap) line.append(' ')
                gap = false
                line.append(letter)
            }
        }
        if (line.length > WORDS_LENGTH) break
    }
    if (line.length <= WORDS_LENGTH) return line.toString()
    val cut = line.substring(0, WORDS_LENGTH)
    // Japanese is written without spaces and is cut where it is; half of a letter pair is not left.
    val whole = cut.substringBeforeLast(' ', cut)
    return if (whole.last().isHighSurrogate()) whole.dropLast(1) else whole
}

/** The words kept with a bookmark at [place]; empty for one that has none. */
fun wordsOfBookmark(place: String?): String = when {
    place == null -> ""
    place.startsWith("{") -> (parseRecord(place) as? Map<*, *>)?.get(WORDS_FIELD) as? String ?: ""
    else -> place.substringAfter(WORDS_PART, "")
}

/** [place] with the first [words] of its page; one that has its words, or a page without any, leaves it as it is. */
fun bookmarkWithWords(place: String, words: String): String = when {
    words.isEmpty() || wordsOfBookmark(place).isNotEmpty() -> place
    !place.startsWith("{") -> place + WORDS_PART + words
    (parseRecord(place) as? Map<*, *>).isNullOrEmpty() -> place
    else -> place.trimEnd().dropLast(1) + ",\"$WORDS_FIELD\":\"${escaped(words)}\"}"
}

/** The [words] as they stand under the chapter's [title]: a page that begins with that title is told by what follows it. */
fun wordsUnderTitle(words: String, title: String): String {
    val named = firstWords(title)
    if (named.isEmpty() || !words.startsWith(named, ignoreCase = true)) return words
    val rest = words.drop(named.length)
    // "Bir" is no title of a page that begins with "Birkaç".
    if (rest.firstOrNull()?.isLetterOrDigit() == true) return words
    return rest.trimStart { !it.isLetterOrDigit() && it !in "“\"‘'«「『(—" }
}

private fun escaped(words: String): String = buildString {
    for (letter in words) {
        if (letter == '"' || letter == '\\') append('\\')
        append(letter)
    }
}
