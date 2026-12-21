package io.github.zaryob.fumiha.engine

private val abbreviation = Regex(
    """(?:^|[\s("“])(?:\p{Lu}|(?:\p{Lu}\.)+\p{Lu}|Dr|Prof|Doç|Yrd|Öğr|Gör|Av|Sn|Hz|St|Mr|Mrs|Ms|""" +
        """Arş|Uzm|Yrdm|Müh|Alb|Org|No|Mad|Cad|Sok|Mah|Tel|Bkz|bkz|örn|Örn|s|ss|sf|c|çev|haz|ed)\.$""",
)
private val ordinal = Regex("""(?:^|\s)\d{1,3}\.$""")

/** Whether the period at the end of [left] closes a sentence instead of an abbreviation or an ordinal. */
fun continuesAfterPeriod(left: String, next: Char? = null): Boolean =
    left.endsWith('.') && (abbreviation.containsMatchIn(left.takeLast(32)) ||
        (next?.isLetter() != false && ordinal.containsMatchIn(left.takeLast(8))))
