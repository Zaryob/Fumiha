package io.github.zaryob.fumiha.reader

/**
 * The ending that says "to" after a number in Turkish, as in "1’e" and "6’ya". It follows the sound
 * of the last word the number is read with. Other languages leave it out of their texts.
 */
internal fun turkishTowards(number: Int): String = when {
    number % 10 != 0 -> when (number % 10) {
        2, 7 -> "ye"
        6 -> "ya"
        9 -> "a"
        else -> "e"
    }
    number % 100 != 0 -> when (number % 100) {
        20, 50 -> "ye"
        70, 80 -> "e"
        else -> "a"
    }
    number == 0 -> "a"
    // Hundred and thousand; a million is not a page.
    else -> "e"
}
