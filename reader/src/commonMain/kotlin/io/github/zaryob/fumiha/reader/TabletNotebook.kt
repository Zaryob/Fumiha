package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothLook
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.SliderLine
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.notebookCover

/** The line round a page or a cover shown small, and round the one that is open: grey on a tablet, ink elsewhere. */
@Composable
internal fun frameColour(): Color = if (tabletLayout()) SliderLine else Ink

/**
 * The cloth the parts of a notebook's page are marked in on a tablet: its own cover's. Beside
 * a book, and wherever the screen is no tablet, it stays the one already in force.
 */
@Composable
internal fun notebookPageCloth(host: NotebookHost, state: UiState, own: Boolean): Cloth? {
    if (!own || !tabletLayout()) return LocalCloth.current
    val notebooks = state.studyNotebooks()
    val open = notebooks.firstOrNull { it.id == host.scrapbook.notebookId } ?: notebooks.firstOrNull { it.id == state.s("notes.active") }
    val cloth = notebookCloth(open?.let { notebookCover(it.cover, it.id)?.color } ?: "#1E1D1B")
    // A white cover's own colour would not be seen on the paper, so its darker shade marks what is chosen.
    return if (cloth.color.luminance() > 0.7f) Cloth(cloth.deep, cloth.deep) else cloth
}

/** What is written on a small field of [Accent]: white, or ink where the cloth is light. */
internal fun onAccent(accent: Color): Color = Cloth(accent, accent).words

/** The ground of a word that is a button of weight: a grey plane on a tablet, on e-ink in a frame too, and a frame of [tint] alone elsewhere. */
@Composable
internal fun Modifier.strongWord(tint: Color = Ink): Modifier =
    if (tabletLayout()) background(PaperTint).eInkFrame(1.5.dp) else border(1.5.dp, tint)

/** The ground of one of several choices in a row: on a tablet a grey plane, and pale cloth under the [chosen] one. */
@Composable
internal fun Modifier.choiceGround(chosen: Boolean): Modifier = when {
    !tabletLayout() -> background(Paper).border(if (chosen) 2.dp else 1.dp, Ink)
    chosen -> chosenCloth(Accent)
    else -> background(PaperTint)
}

/** The frame of the thing [chosen] among small pictures, drawn in [line]; none round the others. */
@Composable
internal fun Modifier.chosenFrame(chosen: Boolean, line: Dp): Modifier = if (chosen) border(line, frameColour()) else this

/**
 * The ground of a small window of its own, a list over the page or a question: the frame of [line] it
 * always had, and on a tablet that is not e-ink a shadow. The system cuts off what is drawn far outside such a
 * window, so the shadow is a low one that ends before the cut.
 */
@Composable
internal fun Modifier.raisedWindow(line: Dp): Modifier =
    if (castsShadow && tabletLayout()) shadow(5.dp, clip = false, ambientColor = ClothLook.ink, spotColor = ClothLook.ink).background(PaperLift)
    else background(Paper).border(line, Ink)
