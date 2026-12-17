package io.github.zaryob.fumiha

/**
 * Where a Turkish word may be broken at the end of a line. Android's web view has no Turkish
 * hyphenation dictionary, so a justified Turkish page kept every word whole and spread the spaces
 * between them instead. Turkish breaks by plain syllable rules, so the page is given soft hyphens
 * from these instead.
 */
internal object TurkishHyphens {
    const val SOFT_HYPHEN = '\u00ad'
    const val VOWELS = "aeıioöuüâîûAEIİOÖUÜÂÎÛ"
    const val MIN_WORD = 5
    const val MIN_SIDE = 2

    val URL_LIKE = Regex("""://|@|www\.|[\p{L}\p{N}][./\\_:][\p{L}\p{N}]""")

    /** Whether [code] is a Turkish language tag: "tr", "tr-TR", "tr_TR". */
    fun isTurkish(code: String?): Boolean {
        val tag = code?.trim()?.lowercase(java.util.Locale.ROOT) ?: return false
        return tag == "tr" || tag.startsWith("tr-") || tag.startsWith("tr_")
    }

    /**
     * The indexes in [word], one run of letters, before which a line may break. A break leaves two
     * letters or more on both sides.
     */
    fun breaks(word: String): List<Int> {
        if (word.length < MIN_WORD || !word.all { it.isLetter() && isLatin(it) }) return emptyList()
        val vowels = word.indices.filter { word[it] in VOWELS }
        val found = ArrayList<Int>()
        for (i in 0 until vowels.size - 1) {
            val between = vowels[i + 1] - vowels[i] - 1
            found += when (between) {
                0 -> vowels[i + 1]
                1 -> vowels[i] + 1
                2 -> vowels[i] + 2
                else -> vowels[i + 1] - 1
            }
        }
        return found.filter { it >= MIN_SIDE && word.length - it >= MIN_SIDE }
    }

    /**
     * [token], a run of text between spaces, with a soft hyphen put into each of its words where a
     * line may break. Numbers, addresses, words with digits or other scripts and words that already
     * carry a soft hyphen are left whole, and no break comes beside an apostrophe or a hyphen.
     */
    fun hyphenate(token: String): String {
        if (token.length < MIN_WORD || SOFT_HYPHEN in token || URL_LIKE.containsMatchIn(token)) return token
        val out = StringBuilder(token.length + 8)
        var i = 0
        while (i < token.length) {
            if (!token[i].isLetterOrDigit()) {
                out.append(token[i++])
                continue
            }
            var end = i
            while (end < token.length && (token[end].isLetterOrDigit() || Character.getType(token[end]) == Character.NON_SPACING_MARK.toInt())) end++
            val word = token.substring(i, end)
            val at = breaks(word)
            for (k in word.indices) {
                if (k in at) out.append(SOFT_HYPHEN)
                out.append(word[k])
            }
            i = end
        }
        return out.toString()
    }

    private fun isLatin(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.LATIN
}
