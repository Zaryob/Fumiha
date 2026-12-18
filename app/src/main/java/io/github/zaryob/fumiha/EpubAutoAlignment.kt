package io.github.zaryob.fumiha

import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.ReadingProgression

/**
 * How an EPUB page decides between justified and left-aligned text. A short line of justified
 * text has to spread its few spaces very wide when its words cannot be broken, and the page then
 * shows rivers of white. So on "automatic" the page is left-aligned unless one of two things
 * keeps the gaps small: words that can be broken at the end of a line, or lines long enough to
 * hold plenty of words.
 *
 * The page's own script takes the decision, because only it knows the real width, the font and
 * whether the web view hyphenates the page's language. [shouldJustify] is the same rule in Kotlin,
 * which the script's copy must be kept in step with.
 */
internal object EpubAutoAlignment {
    /**
     * Characters per line from which justified text stays tidy even with whole words only. Typesetters
     * call 45 to 75 the comfortable line; below it a line holds too few words for the spaces to
     * absorb one long word that does not fit. A 360 dp phone at the default size has about 35.
     */
    const val MIN_CHARS_PER_LINE = 45

    const val AUTO = "auto"
    const val LEFT = "left"
    const val JUSTIFY = "justify"

    /** Whether justified text is tidy: [hyphenating] on and [breakable] words, or long enough lines. */
    fun shouldJustify(hyphenating: Boolean, breakable: Boolean, charsPerLine: Double): Boolean =
        (hyphenating && breakable) || charsPerLine >= MIN_CHARS_PER_LINE

    /** How many average characters fit on a line [lineWidth] wide when a character is [averageChar] wide. */
    fun charsPerLine(lineWidth: Double, averageChar: Double): Double =
        if (lineWidth > 0 && averageChar > 0) lineWidth / averageChar else 0.0

    /**
     * The alignment asked of the EPUB engine for the stored choice [stored]: "left" and "justify" are
     * kept as chosen. Anything else is automatic, which asks for the start edge and lets the page
     * lift it to justified where that looks good. [fixedJustify] is a book the page must not
     * judge, whose script has no word gaps to widen or reads right to left: it stays justified.
     */
    fun textAlign(stored: String?, fixedJustify: Boolean = false): TextAlign = when (stored) {
        LEFT -> TextAlign.LEFT
        JUSTIFY -> TextAlign.JUSTIFY
        else -> if (fixedJustify) TextAlign.JUSTIFY else TextAlign.START
    }
}

/** Whether the automatic alignment leaves this book justified: right to left, Japanese or Chinese. */
internal fun Publication.keepsJustified(): Boolean =
    metadata.readingProgression == ReadingProgression.RTL ||
        metadata.languages.any { it.startsWith("ja", true) || it.startsWith("zh", true) }
