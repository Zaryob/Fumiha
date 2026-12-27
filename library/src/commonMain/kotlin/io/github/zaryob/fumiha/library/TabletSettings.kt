package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.colourTablet

/*
 * The grounds of the settings, search, statistics and profile pages, which a colour tablet shares
 * with an e-ink tablet. Each is grey or cloth on a colour tablet and black on white elsewhere, and
 * takes the same room on both.
 */

/** A card that holds figures: in a grey frame on a colour tablet, in one of ink elsewhere. */
@Composable
internal fun Modifier.figureCard(): Modifier =
    background(PaperLift).border(1.5.dp, if (colourTablet()) lerp(Hairline, HairlineStrong, 0.35f) else Ink)

/**
 * The ground of a field to write in. On a colour tablet it is a grey plane, and one of several
 * lines ([tall]) is paper in a grey frame; the coloured cursor tells which field is written in.
 * Elsewhere the frame does, and is thicker while the field is [focused].
 */
@Composable
internal fun Modifier.writingField(focused: Boolean, tall: Boolean = false): Modifier = when {
    !colourTablet() -> background(PaperLift).border(if (focused) 2.dp else 1.dp, Ink)
    tall -> background(PaperLift).border(1.5.dp, lerp(Hairline, HairlineStrong, 0.35f))
    else -> background(PaperTint)
}

/** The colour of the cursor in a [writingField]. */
@Composable
internal fun cursorColour(): Color = if (colourTablet()) Accent else Ink

/** A small word on a ground of its own: a grey plane on a colour tablet, a frame of ink elsewhere. */
@Composable
internal fun Modifier.wordTag(): Modifier =
    if (colourTablet()) background(PaperTint) else background(PaperLift).border(1.dp, Ink)

/** The ground of a − or + button. One that can go no further keeps its grey frame everywhere. */
@Composable
internal fun Modifier.stepButton(enabled: Boolean, line: Dp = 1.5.dp): Modifier = when {
    !enabled -> border(line, InkTertiary)
    colourTablet() -> background(PaperTint)
    else -> border(line, Ink)
}

/** The ground of a line that fills up, such as the day's reading against its goal. */
@Composable
internal fun Modifier.measureGround(): Modifier =
    if (colourTablet()) background(Hairline) else border(1.dp, Ink)

/** What fills a [measureGround], and a column of the week's chart. */
@Composable
internal fun measureColour(): Color = if (colourTablet()) Accent else Ink
