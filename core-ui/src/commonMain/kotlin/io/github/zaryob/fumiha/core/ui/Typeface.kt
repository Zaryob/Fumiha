package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import io.github.zaryob.fumiha.core.ui.resources.Res
import io.github.zaryob.fumiha.core.ui.resources.schibsted_grotesk
import org.jetbrains.compose.resources.Font

/** The face the app's own words are set in: buttons, lists, labels. */
val LocalUiFont = staticCompositionLocalOf<FontFamily> { FontFamily.SansSerif }

/**
 * The face of a screen's headings and of names set large. On e-ink it is the serif they always had;
 * on a phone and a colour tablet it is the app's own face, heavier.
 */
val LocalTitleFont = staticCompositionLocalOf<FontFamily> { FontFamily.Serif }

val UiFont: FontFamily @Composable get() = LocalUiFont.current
val TitleFont: FontFamily @Composable get() = LocalTitleFont.current

/**
 * The app's own face, in the weights it is used in. It is one file whose weight is set by a number.
 * It has no Japanese, so a Japanese interface keeps the system's face rather than mix two.
 */
@Composable
internal fun ownFontFamily(): FontFamily? {
    if (Locale.current.language == "ja") return null
    return FontFamily(
        listOf(400, 500, 600, 700, 800, 900).map { weight ->
            Font(
                Res.font.schibsted_grotesk,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
            )
        },
    )
}
