package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.ChosenClothLine
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.NightLook
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.colourTablet
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.notebookCover

/** The band of cloth between two pages on a colour tablet. It lies over their edges and takes no room. */
private val TabletBinding = 7.dp

/** The cloth line round the handle of an upright divider. */
private val TabletHandleLine = 3.75.dp

/**
 * The colour of the band between the book and what stands beside it on a colour tablet: the open
 * notebook's own cloth when that is the page [besideNotebook], and otherwise the book's. Of two books
 * it is the one that stands in the book's place, whichever of them was touched last.
 */
@Composable
internal fun splitCloth(state: UiState, besideNotebook: Boolean): Color {
    val cloth = if (besideNotebook) {
        val open = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }
        notebookCloth(open?.let { notebookCover(it.cover, it.id)?.color } ?: "#1E1D1B")
    } else {
        bookCloth(state.i(if (state.readsBeside()) "r.compare.book" else "r.book"))
    }
    return when {
        // A dark cloth would be lost on a dark ground, and a white one on the paper.
        currentLook === NightLook -> lerp(cloth.color, Color.White, 0.45f)
        cloth.color.luminance() > 0.7f -> cloth.deep
        else -> cloth.color
    }
}

/** The band of [cloth] two pages are bound with on a colour tablet, its middle at [at]. */
internal fun DrawScope.tabletBinding(at: Float, stacked: Boolean, cloth: Color) {
    val thick = TabletBinding.toPx()
    if (stacked) drawRect(cloth, Offset(0f, at - thick / 2f), Size(size.width, thick))
    else drawRect(cloth, Offset(at - thick / 2f, 0f), Size(thick, size.height))
}

/** The divider's handle on a colour tablet: a grey one across the page, one ringed with [cloth] down it. */
internal fun Modifier.tabletHandle(stacked: Boolean, cloth: Color): Modifier {
    val shape = RoundedCornerShape(5.dp)
    return if (stacked) background(Hairline, shape) else background(PaperLift, shape).border(TabletHandleLine, cloth, shape)
}

/**
 * The head of a half of the status line, see [paneStatusRule]. On a colour tablet the half the open
 * menu belongs to lies on pale cloth, under a line of it.
 */
@Composable
internal fun Modifier.paneStatusHead(marked: Boolean, ink: Color): Modifier {
    if (!marked || !colourTablet()) return drawBehind { paneStatusRule(marked, ink) }
    val cloth = Accent
    return drawBehind {
        drawRect(paleCloth(cloth))
        drawRect(cloth, Offset.Zero, Size(size.width, ChosenClothLine.toPx()))
    }
}
