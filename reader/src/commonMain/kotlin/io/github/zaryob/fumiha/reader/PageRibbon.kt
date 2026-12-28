package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.windowAllowsTwoPages
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.pdfSpread

/** How large a bookmark's ribbon is, and how far it hangs from the page's right edge. */
internal class RibbonSize(val width: Dp, val height: Dp, val end: Dp)

private val PhoneRibbon = RibbonSize(24.dp, 38.dp, 14.dp)
private val TabletRibbon = RibbonSize(28.dp, 44.dp, 34.dp)

/** How far the ribbon goes on above the page's top edge, out of sight. */
private val RibbonHidden = 12.dp

/** How much of the ribbon's height the notch at its foot takes. */
private const val RIBBON_NOTCH = 0.28f

/** Which of the pages on the screen wear a ribbon: the first and the second one as they are read. */
internal data class RibbonPages(val first: Boolean, val second: Boolean = false, /** Two pages stand across. */ val across: Boolean = false)

/**
 * The bookmarked ones of the pages on the screen. [flowAcross] says whether a flowing book stands
 * as two pages, see [flowColumnsAcross].
 */
internal fun UiState.ribbonPages(flowAcross: Boolean): RibbonPages {
    val page = i("r.page")
    if (pdfSpread() && page < document.pages) {
        val kept = ints("r.bms")
        return RibbonPages(page in kept, page + 1 in kept, across = true)
    }
    val here = bookmarksHere
    if (!flowAcross) return RibbonPages(here.isNotEmpty())
    val second = ints("r.pos.far")
    return RibbonPages(here.any { it !in second }, here.any { it in second }, across = true)
}

/**
 * Whether a flowing book set in [columns] stands as two pages in a view of [width] by [height] dp.
 * [smallest] is the window's narrow side: "auto" sets two only on a tablet, and only where the
 * platform does so ([autoSetsTwo]). [uprightMin] is the width from which an upright page takes two.
 */
internal fun flowColumnsAcross(
    columns: String, width: Float, height: Float, smallest: Int, autoSetsTwo: Boolean, uprightMin: Int?,
): Boolean = when (columns) {
    "1" -> false
    "2" -> windowAllowsTwoPages(width.toInt(), height.toInt()) || (uprightMin != null && width >= uprightMin)
    else -> autoSetsTwo && smallest >= 600 && width > height && width >= 700
}

/** The left edge of a ribbon [ribbon] wide on a view [width] wide; [second] is the later of two pages [across]. */
internal fun ribbonLeft(width: Float, ribbon: Float, end: Float, across: Boolean, second: Boolean, rightToLeft: Boolean): Float {
    val onLeftHalf = across && second == rightToLeft
    return (if (onLeftHalf) width / 2 else width) - end - ribbon
}

/** The colour of the ribbon: the book's own, lighter on a dark page, and plain [ink] where there are no colours. */
internal fun ribbonColour(cloth: Color, ink: Color, colours: Boolean, darkPage: Boolean): Color = when {
    !colours -> ink
    darkPage -> lerp(cloth, Color.White, 0.45f)
    else -> cloth
}

/**
 * Hangs a ribbon in the book's colour from the head of a bookmarked page. It is drawn over the page
 * and goes with it when the page is turned; it takes no touch and no room.
 */
@Composable
internal fun Modifier.pageRibbon(state: UiState): Modifier {
    val window = LocalWindowLayout.current
    val flow = state.b("r.epub") && state.i("r.pdf.grid") <= 1
    val columns = state.s("r.a.cols", "auto")
    val smallest = window.smallestWidthDp
    return ribbons(state) { width, height ->
        state.ribbonPages(flow && flowColumnsAcross(columns, width, height, smallest, flowAutoSetsTwoColumns, flowUprightTwoColumnsMinDp))
    }
}

/** The ribbon of the page standing beside the book, where that page has a bookmark. */
@Composable
internal fun Modifier.sidePageRibbon(state: UiState): Modifier {
    val page = state.i("r.compare.page", 1)
    val marked = page in state.ints("r.compare.bookmarks") || (state.sideSameBook() && page in state.ints("r.bms"))
    return ribbons(state, state.i("r.compare.book").takeIf { it > 0 } ?: state.i("r.book")) { _, _ -> RibbonPages(marked) }
}

@Composable
private fun Modifier.ribbons(
    state: UiState,
    book: Int = state.i("r.book"),
    pages: (width: Float, height: Float) -> RibbonPages,
): Modifier {
    val look = if (phoneLayout()) PhoneRibbon else TabletRibbon
    val dark = state.pagePaper().luminance() < 0.3f
    val colour = ribbonColour(bookCloth(book).color, if (dark) state.pageInkColor() else Color.Black, drawsColour, dark)
    val shadow = castsShadow
    val rightToLeft = state.rightToLeft
    return drawWithContent {
        drawContent()
        val shown = pages(size.width / density, size.height / density)
        if (!shown.first && !shown.second) return@drawWithContent
        clipRect {
            for (second in listOf(false, true)) {
                if (if (second) !shown.second else !shown.first) continue
                val left = ribbonLeft(size.width, look.width.toPx(), look.end.toPx(), shown.across, second, rightToLeft)
                drawRibbon(Offset(left, 0f), look, colour, shadow)
            }
        }
    }
}

/** One ribbon, its visible part starting at [at]. */
private fun DrawScope.drawRibbon(at: Offset, look: RibbonSize, colour: Color, shadow: Boolean) {
    val size = Size(look.width.toPx(), look.height.toPx())
    fun shape(down: Float) = Path().apply {
        moveTo(at.x, at.y + down - RibbonHidden.toPx())
        lineTo(at.x + size.width, at.y + down - RibbonHidden.toPx())
        lineTo(at.x + size.width, at.y + down + size.height)
        lineTo(at.x + size.width / 2, at.y + down + size.height * (1 - RIBBON_NOTCH))
        lineTo(at.x, at.y + down + size.height)
        close()
    }
    if (shadow) {
        val under = shape(2.dp.toPx())
        // A soft edge: the same shape a little wider each time, each a thin veil.
        for (spread in 1..4) drawPath(under, RibbonShadow, style = Stroke(spread.dp.toPx() * 1.5f, join = StrokeJoin.Round))
    }
    drawPath(shape(0f), colour)
}

private val RibbonShadow = Color(0x1215171C)
