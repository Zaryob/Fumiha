package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.ChosenClothLine
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothStrip
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.clothStrip
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.notebookCover
import kotlin.math.roundToInt

/** The band of cloth between two pages on a tablet. It lies over their edges and takes no room. */
internal val TabletBinding = 7.dp

/** How far the shadow of a band that shows its cover's print falls on the pages beside it. */
private val StripShadow = 7.8.dp

/** How wide the handle of an upright divider is on a band that shows its cover's print. */
internal val StripHandleWidth = 15.5.dp

/** The cloth line round the handle of an upright divider. */
private val TabletHandleLine = 3.75.dp

/**
 * The colour of the band between the book and what stands beside it on a tablet: the open
 * notebook's own cloth when that is the page [besideNotebook], and otherwise the book's. Of two books
 * it is the one that stands in the book's place, whichever of them was touched last.
 */
@Composable
internal fun splitCloth(state: UiState, besideNotebook: Boolean): Color {
    val cloth = if (besideNotebook) openNotebookCover(state).second else bookCloth(state.i(if (state.readsBeside()) "r.compare.book" else "r.book"))
    return when {
        // A dark cloth would be lost on a dark ground, and a white one on the paper.
        currentLook.dark && castsShadow -> lerp(cloth.color, Color.White, 0.45f)
        cloth.color.luminance() > 0.7f -> cloth.deep
        else -> cloth.color
    }
}

/** The print and the cloth of the notebook that is open; one whose cover is a page of its own is bound in plain black. */
private fun openNotebookCover(state: UiState): Pair<String, Cloth> {
    val cover = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }?.let { notebookCover(it.cover, it.id) }
    return (cover?.pattern ?: "plain") to notebookCloth(cover?.color ?: "#1E1D1B")
}

/**
 * The band between the book and what stands beside it, drawn as the cover it is of: the open
 * notebook's print and stitches when that is the page [besideNotebook], otherwise the waves a book is
 * bound in. Of two books it is the cover of the one on the left, or above, so with [sideFirst]
 * the one in the side page's place. None on e-ink, where the band is plain.
 */
internal fun splitStrip(state: UiState, besideNotebook: Boolean, sideFirst: Boolean): ClothStrip? {
    if (!castsShadow) return null
    val night = currentLook.dark
    if (besideNotebook) return openNotebookCover(state).let { (pattern, cloth) -> clothStrip(cloth, pattern, sewn = true, night = night) }
    val book = state.i(if (state.readsBeside() != sideFirst) "r.compare.book" else "r.book")
    return clothStrip(bookCloth(book), "waves", sewn = false, night = night)
}

/**
 * Whether the page of [book] keeps enough room beside its text for the band that shows a print. It
 * lies further over the pages' edges than the plain one, and at the narrowest margin it would come
 * up to the words. A page that is no flowing text has no margin to choose.
 */
internal fun UiState.marginHoldsStrip(book: Int): Boolean =
    books.firstOrNull { it.id == book }?.let(::flow) != true || n("r.f.margin", MARGIN_PRESETS[1].toDouble()) > MARGIN_PRESETS[0]

/**
 * The [picture] of a band with its middle at [at], and on a light page its shadow on both sides, or
 * on the lower page alone where the two are [stacked].
 */
internal fun DrawScope.tabletStrip(at: Float, stacked: Boolean, picture: ImageBitmap) {
    val thick = if (stacked) picture.height else picture.width
    val start = (at - thick / 2f).roundToInt().toFloat()
    if (!currentLook.dark) {
        val far = StripShadow.toPx()
        val end = start + thick
        val after = listOf(StripShade.copy(alpha = 0.16f), StripShade.copy(alpha = 0f))
        if (stacked) drawRect(Brush.verticalGradient(after, end, end + far), Offset(0f, end), Size(size.width, far))
        else {
            drawRect(Brush.horizontalGradient(after, end, end + far), Offset(end, 0f), Size(far, size.height))
            val before = listOf(StripShade.copy(alpha = 0f), StripShade.copy(alpha = 0.13f))
            drawRect(Brush.horizontalGradient(before, start - far, start), Offset(start - far, 0f), Size(far, size.height))
        }
    }
    drawImage(picture, if (stacked) Offset(0f, start) else Offset(start, 0f))
}

private val StripShade = Color(0xFF15171C)

/** The band of [cloth] two pages are bound with on a tablet, its middle at [at]. */
internal fun DrawScope.tabletBinding(at: Float, stacked: Boolean, cloth: Color) {
    val thick = TabletBinding.toPx()
    if (stacked) drawRect(cloth, Offset(0f, at - thick / 2f), Size(size.width, thick))
    else drawRect(cloth, Offset(at - thick / 2f, 0f), Size(thick, size.height))
}

/** The divider's handle on a tablet: a grey one across the page, one ringed with [cloth] down it. */
internal fun Modifier.tabletHandle(stacked: Boolean, cloth: Color): Modifier {
    val shape = RoundedCornerShape(5.dp)
    return if (stacked) background(Hairline, shape) else background(PaperLift, shape).border(TabletHandleLine, cloth, shape)
}

/**
 * The head of a half of the status line, see [paneStatusRule]. On a tablet the half the open
 * menu belongs to lies on pale cloth, under a line of it.
 */
@Composable
internal fun Modifier.paneStatusHead(marked: Boolean, ink: Color): Modifier {
    if (!marked || !tabletLayout()) return drawBehind { paneStatusRule(marked, ink) }
    val cloth = Accent
    return drawBehind {
        drawRect(paleCloth(cloth))
        drawRect(cloth, Offset.Zero, Size(size.width, ChosenClothLine.toPx()))
    }
}
