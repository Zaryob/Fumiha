package io.github.zaryob.fumiha

import java.util.Locale

private val notLetters = Regex("""[^\p{L}]+""")

/** Languages written in letters of their own, told by those alone. */
private val scripts = listOf<Pair<String, (Char) -> Boolean>>(
    "ja" to { it in '぀'..'ヿ' },
    "ko" to { it in '가'..'힯' },
    "ru" to { it in 'Ѐ'..'ӿ' },
    "ar" to { it in '؀'..'ۿ' },
    "el" to { it in 'Ͱ'..'Ͽ' },
    "hi" to { it in 'ऀ'..'ॿ' },
)

/**
 * The language to read a book aloud in, judged by its [text]. A PDF does not say what it is written
 * in, and an EPUB sometimes says it wrongly; the phone's language, which stood in for it, made an
 * English voice of every Turkish page on an English phone. The small words every sentence needs
 * decide. Where they do not, what the book has [declared] holds, and only then the [phone].
 */
internal fun spokenLanguage(text: String, declared: String?, phone: Locale): Locale {
    val stated = declared?.let(Locale::forLanguageTag)?.takeIf { it.language.isNotEmpty() && it.language != "und" }
    fun locale(language: String) = when (language) {
        // Said with the land's own accent where the book or the phone names one.
        stated?.language -> stated
        phone.language -> phone
        else -> Locale.forLanguageTag(language)
    }
    val letters = text.count(Char::isLetter)
    if (letters == 0) return stated ?: phone
    for ((language, belongs) in scripts) if (text.count(belongs) > letters * .2f) {
        // Several languages share these letters; the book knows better which of them it is.
        return stated?.takeIf { language in setOf("ru", "ar", "hi") && it.language !in stopwordSets } ?: locale(language)
    }
    val words = text.lowercase(Locale.ROOT).split(notLetters).filter { it.length >= 2 }
    if (words.size >= ENOUGH_WORDS) {
        val shares = stopwordSets.mapValues { (_, small) -> words.count { it in small }.toFloat() / words.size }
        val best = shares.maxBy { it.value }
        val claimed = stated?.let { shares[it.language] } ?: 0f
        if (best.value >= SMALL_WORDS && best.value > claimed * 1.5f) return locale(best.key)
    }
    if (stated != null) return stated
    // A page of few words may still be plainly Turkish.
    return if (text.count { it in "ğĞşŞıİ" } > letters * .02f) locale("tr") else phone
}

private const val ENOUGH_WORDS = 25

/** The share of small words below which a text is no prose in any of the languages known here. */
private const val SMALL_WORDS = .035f
