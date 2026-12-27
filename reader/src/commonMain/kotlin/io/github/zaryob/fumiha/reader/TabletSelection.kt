package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.SliderLine
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.state.UiState

/**
 * The cloth of the open book for what a tablet draws beside the reader and not in it, as the
 * page for scanning a PDF is. Everywhere else [content] keeps the cloth it already has.
 */
@Composable
fun TabletBookCloth(state: UiState, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCloth provides if (tabletLayout()) bookCloth(state.i("r.book")) else LocalCloth.current, content = content)
}

/**
 * The ground of a language in the translation's card: on a tablet a grey plane, pale cloth
 * once it is [chosen]; elsewhere a frame, filled with ink once it is chosen.
 */
@Composable
internal fun Modifier.languageChip(chosen: Boolean): Modifier = when {
    !tabletLayout() -> border(if (chosen) 1.5.dp else 1.dp, Ink, CardShape).background(if (chosen) Ink else Paper, CardShape)
    chosen -> background(Paper, CardShape).background(paleCloth(Accent), CardShape)
    else -> background(PaperTint, CardShape)
}

/** The colour of the words on a [languageChip]. */
@Composable
internal fun languageChipInk(chosen: Boolean): Color = if (chosen && !tabletLayout()) Paper else Ink

/** What marks the colour in use around its sample: a grey ring on a tablet that is not e-ink, an ink one elsewhere. Both take the same room. */
@Composable
internal fun Modifier.sampleInUse(): Modifier =
    if (castsShadow && tabletLayout()) background(PaperTint).padding(3.dp) else border(2.dp, Ink).padding(3.dp)

/** The thin outline of a colour's sample, which a tablet leaves out where it is a colour: the lightest grey needs one. */
@Composable
internal fun Modifier.sampleOutline(): Modifier = if (drawsColour && tabletLayout()) this else border(1.dp, Ink)

/** The line between the parts of the menu over chosen words: a little paler on a tablet. */
@Composable
internal fun partLine(): Color = if (tabletLayout()) SliderLine else HairlineStrong
