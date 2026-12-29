package io.github.zaryob.fumiha

/**
 * The dictionary words a picked piece of Japanese may stand for, the likeliest first.
 *
 * Japanese is written without spaces, and a verb or an adjective is printed with an ending the
 * dictionary does not list. So the word is looked for from where [picked] starts: the longest run of
 * letters first, each run as it is printed and then with its endings undone. The kana that follow in
 * [after] are read too, since an ending is seldom picked along with its word; the next word, which
 * starts in kanji or katakana, is not reached for.
 *
 * With [whole] only the runs that hold all of [picked] are named, not the shorter words it starts with.
 *
 * Empty when [picked] does not start in Japanese or Chinese writing.
 */
internal fun japaneseTerms(picked: String, after: String = "", whole: Boolean = false): List<String> {
    val word = picked.filterNot(Char::isWhitespace)
    val own = word.takeWhile(::isJapaneseLetter)
    if (own.isEmpty()) return emptyList()
    val ending = if (own.length < word.length) "" else after.filterNot { it == '\n' || it == '\r' || it == '\t' }
        .takeWhile(::isHiragana).take(MAX_ENDING)
    val run = (own + ending).take(MAX_RUN)
    val terms = LinkedHashSet<String>()
    if (whole && own.length < word.length) return emptyList()
    for (length in run.length downTo if (whole) own.length else 1) {
        if (Character.isHighSurrogate(run[length - 1])) continue
        val printed = run.substring(0, length)
        terms += printed
        terms += plainForms(printed)
        if (terms.size >= MAX_TERMS) break
    }
    return terms.take(MAX_TERMS)
}

/** The dictionary forms [printed] may be an inflection of, those reached in the fewest steps first. */
internal fun plainForms(printed: String): List<String> {
    val found = LinkedHashSet<String>()
    var round = listOf(printed)
    repeat(MAX_STEPS) {
        val next = ArrayList<String>()
        for (form in round) {
            for (plain in undone(form)) if (plain != printed && found.add(plain)) next += plain
        }
        if (found.size >= MAX_FORMS) return found.take(MAX_FORMS)
        round = next
    }
    return found.toList()
}

/** [form] with its last ending taken off, in every way the ending can be read. */
private fun undone(form: String): List<String> = buildList {
    for ((ending, plain) in IRREGULAR) {
        if (form.endsWith(ending)) add(form.dropLast(ending.length) + plain)
    }
    for ((ending, plain) in ENDINGS) {
        if (form.length > ending.length && form.endsWith(ending)) {
            val root = form.dropLast(ending.length)
            plain.forEach { add(root + it) }
        }
    }
    for (tail in STEM_TAILS) {
        if (form.length > tail.length && form.endsWith(tail)) addAll(stemForms(form.dropLast(tail.length)))
    }
    addAll(stemForms(form))
}

/** The verbs whose stem, the form that "masu" joins, is [stem]. */
private fun stemForms(stem: String): List<String> {
    if (stem == "し") return listOf("する")
    if (stem == "き") return listOf("くる", "きる")
    val last = stem.lastOrNull() ?: return emptyList()
    val root = stem.dropLast(1)
    return buildList {
        if (last in ONE_STEP_STEMS || isKanji(last)) add(stem + "る")
        FIVE_STEP_STEMS[last]?.let { add(root + it) }
        if (last == 'し') add(root + "する")
        if (last == 'き') add(root + "くる")
    }
}

private fun isHiragana(letter: Char) = letter in 'ぁ'..'ゖ'

private fun isKanji(letter: Char) =
    letter in '\u3400'..'\u4dbf' || letter in '\u4e00'..'\u9fff' || letter in '\uf900'..'\ufaff' ||
        letter in "々〆〇" || letter.isSurrogate()

private fun isJapaneseLetter(letter: Char) =
    isHiragana(letter) || isKanji(letter) || letter in 'ァ'..'ヺ' || letter in "ーヽヾゝゞ" || letter in '\uff66'..'\uff9f'

private fun endings(vararg rules: String) = rules.flatMap { it.trim().split(Regex("\\s+")) }.map { rule ->
    rule.substringBefore('>') to rule.substringAfter('>').split(',')
}.sortedByDescending { it.first.length }

/** Endings that need a root before them, each with what the dictionary form ends in instead. */
private val ENDINGS = endings(
    // Polite forms come down to "masu", which is then taken off its stem.
    "ました>ます ません>ます ませんでした>ます ましょう>ます まして>ます",
    // Past and connective.
    "た>る て>る,つ った>う,つ,る って>う,つ,る いた>く いて>く いだ>ぐ いで>ぐ した>す して>す",
    "んだ>ぬ,ぶ,む んで>ぬ,ぶ,む たら>た たり>た だら>だ だり>だ",
    // Negative.
    "ない>る わない>う かない>く がない>ぐ さない>す たない>つ なない>ぬ ばない>ぶ まない>む らない>る",
    "なかった>ない なくて>ない なければ>ない なきゃ>ない ず>ない ぬ>ない",
    // Adjectives.
    "く>い くて>い くない>い かった>い ければ>い さ>い そう>い すぎる>い 過ぎる>い",
    // Potential, passive and causative.
    "られる>る える>う ける>く げる>ぐ せる>す てる>つ ねる>ぬ べる>ぶ める>む れる>る",
    "われる>う かれる>く がれる>ぐ される>す たれる>つ なれる>ぬ ばれる>ぶ まれる>む",
    "させる>る わせる>う かせる>く がせる>ぐ たせる>つ なせる>ぬ ばせる>ぶ ませる>む らせる>る",
    // Volitional, conditional and imperative.
    "よう>る おう>う こう>く ごう>ぐ そう>す とう>つ のう>ぬ ぼう>ぶ もう>む ろう>る",
    "えば>う けば>く げば>ぐ せば>す てば>つ ねば>ぬ べば>ぶ めば>む れば>る",
    "ろ>る え>う け>く げ>ぐ せ>す ね>ぬ べ>ぶ め>む れ>る",
)

/** Forms of the irregular verbs, which may also be the whole word. */
private val IRREGULAR = listOf(
    "して" to "する", "した" to "する", "しない" to "する", "せず" to "する", "しよう" to "する", "すれば" to "する",
    "しろ" to "する", "せよ" to "する", "される" to "する", "させる" to "する", "できる" to "する",
    "きて" to "くる", "きた" to "くる", "こない" to "くる", "こよう" to "くる", "くれば" to "くる", "こい" to "くる",
    "こられる" to "くる", "こさせる" to "くる",
    "行って" to "行く", "行った" to "行く", "いって" to "いく", "いった" to "いく",
)

/** What joins a verb's stem as "masu" does. */
private val STEM_TAILS = listOf(
    "ます", "たい", "たがる", "ながら", "すぎる", "過ぎる", "やすい", "にくい", "なさい", "そう", "方", "つつ",
    "始める", "はじめる", "続ける", "つづける", "終わる", "おわる", "出す",
).sortedByDescending { it.length }

/** The stem of a one-step verb ends as the verb does without its "ru": in a kana of the i or the e row. */
private const val ONE_STEP_STEMS = "いきぎしじちぢにひびぴみりえけげせぜてでねへべぺめれ"

private val FIVE_STEP_STEMS = mapOf(
    'い' to "う", 'き' to "く", 'ぎ' to "ぐ", 'し' to "す", 'ち' to "つ", 'に' to "ぬ", 'び' to "ぶ", 'み' to "む", 'り' to "る",
)

private const val MAX_RUN = 16
private const val MAX_ENDING = 10
private const val MAX_STEPS = 6
private const val MAX_FORMS = 40
private const val MAX_TERMS = 240
