package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.colourTablet
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.printedCloth
import io.github.zaryob.fumiha.core.ui.raisedBox

// What the library looks like on a colour tablet. Everything here is colour and shadow: a part
// keeps the size and the place it has on an e-ink tablet, where it stands in its black frame.

/**
 * The cloth under the book being read and under the last notebook: with the [pattern] of its cover
 * printed on it on a colour tablet, and plain elsewhere.
 */
@Composable
internal fun Modifier.heroCloth(cloth: Cloth?, pattern: String, before: Dp, after: Dp): Modifier =
    if (cloth != null && colourTablet()) printedCloth(cloth, pattern, before, after) else clothField(cloth, before, after)

/** How far the book's cloth goes on under the line between the two cards, so that none shows between the cloths of a colour tablet. */
@Composable
internal fun clothSeam(): Dp = if (colourTablet()) 1.dp else 0.dp

/** The frame of a folder's or a shelf's tile, a grey a little stronger than a rule's on a colour tablet. */
@Composable
internal fun tileFrame(): Color = if (colourTablet()) HairlineStrong.copy(alpha = 0.65f) else Ink

/** The box of an empty library: raised where it offers a way in, and only framed while books are [loading]. */
@Composable
internal fun Modifier.firstRunBox(loading: Boolean): Modifier =
    if (loading) background(Paper).border(1.5.dp, tileFrame()) else raisedBox(1.5.dp)

/** The track a book's progress runs on in its card. */
@Composable
internal fun Modifier.progressTrack(): Modifier =
    if (colourTablet()) background(Hairline) else background(Paper).border(1.dp, Ink)

/** The ground of an answer in the window of a nearby device. */
@Composable
internal fun Modifier.answerFrame(): Modifier = if (colourTablet()) plane() else border(2.dp, Ink)

/** The fields of the catalogue: grey planes on a colour tablet, with a line of cloth round the one being written in. */
@Composable
internal fun catalogFieldColours(): TextFieldColors =
    if (!colourTablet()) OutlinedTextFieldDefaults.colors()
    else OutlinedTextFieldDefaults.colors(
        focusedContainerColor = PaperTint,
        unfocusedContainerColor = PaperTint,
        disabledContainerColor = PaperTint,
        focusedBorderColor = Accent,
        unfocusedBorderColor = Color.Transparent,
        disabledBorderColor = Color.Transparent,
        focusedLabelColor = Ink,
        unfocusedLabelColor = InkSecondary,
        cursorColor = Accent,
    )
