package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.UiState
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi

internal const val PHONE_MARGIN_DEFAULT = 24.0
internal const val TABLET_MARGIN_DEFAULT = 56.0

/** Default EPUB typography values; phones start with narrower margins so lines stay comfortable. */
internal fun epubAppearanceDefaults(phone: Boolean = false): Map<String, Any> = mapOf(
    "r.theme" to "Varsayılan",
    "r.f.size" to 19.0,
    "r.f.family" to "serif",
    "r.f.weight" to 400.0,
    "r.f.line" to 1.55,
    "r.f.margin" to if (phone) PHONE_MARGIN_DEFAULT else TABLET_MARGIN_DEFAULT,
    "r.a.align" to EpubAutoAlignment.AUTO,
    "r.a.cols" to "auto",
    "r.a.hyph" to true,
    "r.a.indent" to false,
    "r.a.para" to 0.0,
    "r.a.letter" to 0.0,
    "r.a.nopub" to true,
)

internal val epubAppearanceDefaults = epubAppearanceDefaults(phone = false)

/** Whether automatic EPUB columns should split into two columns at this view size. */
internal fun shouldUseTwoColumns(
    widthPx: Int,
    heightPx: Int,
    density: Float,
    smallestScreenWidthDp: Int,
    minTwoColumnDp: Int = 700,
): Boolean = smallestScreenWidthDp >= 600 &&
    widthPx > heightPx &&
    widthPx >= minTwoColumnDp * density

internal fun epubThemeKey(state: UiState): String? = when (state.readingBackground()) {
    "night" -> "dark"
    "sepia" -> "sepia"
    "light" -> "light"
    else -> null
}

@OptIn(ExperimentalReadiumApi::class)
/**
 * The EPUB look the reader's settings ask for. [landscape] is whether the book view is wider than
 * it is tall: there "auto" lays the text in two columns, and upright in one. Readium's own "auto"
 * went by width alone and set two columns upright on a large E Ink screen. [vertical] lays a
 * Japanese or Chinese book in vertical lines. [keepJustified] is a book whose "automatic" alignment
 * stays justified, see [EpubAutoAlignment.textAlign].
 */
internal fun epubPreferences(
    state: UiState,
    landscape: Boolean = false,
    vertical: Boolean = false,
    keepJustified: Boolean = vertical,
) = EpubPreferences(
    fontFamily = when (state.s("r.f.family")) {
        "sans" -> FontFamily.SANS_SERIF
        "mono" -> FontFamily.MONOSPACE
        "dyslexic" -> FontFamily.OPEN_DYSLEXIC
        "accessible_dfa" -> FontFamily.ACCESSIBLE_DFA
        "ia_duospace" -> FontFamily.IA_WRITER_DUOSPACE
        "newsreader" -> FontFamily("Newsreader")
        "bookerly" -> FontFamily("Bookerly")
        "custom" -> state.s("r.f.customName").takeIf { it.isNotEmpty() }?.let(::FontFamily) ?: FontFamily.SERIF
        else -> FontFamily.SERIF
    },
    fontSize = state.n("r.f.size", 19.0) / 19,
    fontWeight = state.n("r.f.weight", 400.0).takeUnless { it == 400.0 }?.div(400.0),
    lineHeight = state.n("r.f.line", 1.55),
    pageMargins = state.n("r.f.margin", 56.0) / 56,
    textAlign = EpubAutoAlignment.textAlign(state.s("r.a.align"), keepJustified),
    columnCount = when (state.s("r.a.cols")) {
        "1" -> ColumnCount.ONE
        "2" -> ColumnCount.TWO
        else -> if (landscape) ColumnCount.TWO else ColumnCount.ONE
    },
    hyphens = state.b("r.a.hyph"),
    paragraphIndent = 1.0.takeIf { state.b("r.a.indent") },
    paragraphSpacing = state.n("r.a.para").takeIf { it > 0 },
    // Readium halves the preference when converting it to CSS rem units.
    letterSpacing = state.n("r.a.letter").takeIf { it > 0 }?.times(2),
    publisherStyles = !state.b("r.a.nopub", true),
    scroll = false,
    theme = when (epubThemeKey(state)) {
        "dark" -> Theme.DARK
        "sepia" -> Theme.SEPIA
        "light" -> Theme.LIGHT
        else -> null
    },
    verticalText = true.takeIf { vertical },
)

/** Whether [this] is read from right to left, so that its next page lies to the left. */
internal fun org.readium.r2.shared.publication.Publication.isRightToLeft(): Boolean =
    metadata.readingProgression == org.readium.r2.shared.publication.ReadingProgression.RTL

/** Whether Readium lays [this] out in vertical lines: a right-to-left Japanese or Chinese book. */
internal fun org.readium.r2.shared.publication.Publication.isVerticalCjk(): Boolean =
    isRightToLeft() && metadata.languages.any { it.startsWith("ja") || it.startsWith("zh") }

/** Script that lifts Readium's line-length cap from a vertical page's column; safe to run twice. */
internal const val FILL_VERTICAL_PAGE = """(function () {
  if (document.getElementById('fumiha-vertical')) return;
  var style = document.createElement('style');
  style.id = 'fumiha-vertical';
  style.textContent = 'html body { max-height: none !important; height: 100vh !important; }';
  document.head.appendChild(style);
})();"""
