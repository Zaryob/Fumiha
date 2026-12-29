package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.PlayingEffects
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.windowAllowsTwoPages
import io.github.zaryob.fumiha.state.PAGE_MARGIN_TOP_DEFAULT
import io.github.zaryob.fumiha.state.PHONE_MARGIN_DEFAULT
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.pdfSpread
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** How large a bookmark's ribbon is, and how far it hangs from the page's right edge. */
internal data class RibbonSize(val width: Dp, val height: Dp, val end: Dp)

private val PhoneRibbon = RibbonSize(24.dp, 38.dp, 14.dp)
private val TabletRibbon = RibbonSize(28.dp, 44.dp, 34.dp)

/**
 * The narrowest a ribbon gets. A narrower one is a line with no room for the notch at its foot, and
 * the notch is what tells a ribbon from a stray mark; this wide it fits a phone's narrow margin.
 */
private val SmallestRibbon = 7.dp

/** What stays free between a ribbon in a narrow margin and the text beside it. */
private val RibbonGap = 0.75.dp

/** The room round a flowing page's text, in dp; [top] is null where no top margin was chosen and the text starts at the edge. */
internal data class RibbonMargins(val side: Float, val top: Float?)

/** The EPUB engine's own side margin, in dp, and the setting that stands for it. */
private const val ENGINE_SIDE = 20f
private const val ENGINE_SIDE_SETTING = 56f

/**
 * The margins the page's text keeps where the reader has set them narrow, and null where the ribbon
 * has its full size: at the normal and wide settings, and on a page that is no flowing text and so
 * has no such margin. [engine] says that the page is set by the EPUB engine, whose side margin is a
 * part of the setting; other text takes the setting as it is and never starts at the very top.
 */
internal fun UiState.narrowMargins(book: Int, engine: Boolean): RibbonMargins? {
    if (books.firstOrNull { it.id == book }?.let(::flow) != true) return null
    val setting = n("r.f.margin", PHONE_MARGIN_DEFAULT).coerceIn(8.0, 140.0).toFloat()
    // From here on the setting is shown as the normal one.
    if (setting >= MARGIN_PRESETS[1] - 10) return null
    val top = n("r.f.marginTop", PAGE_MARGIN_TOP_DEFAULT).toFloat().takeIf { it > 0f }
    return if (engine) RibbonMargins(setting * ENGINE_SIDE / ENGINE_SIDE_SETTING, top)
    else RibbonMargins(setting, top ?: maxOf(22f, setting * 0.55f))
}

/**
 * The ribbon of a phone's page with [margins]: as wide as the side margin holds and no longer than
 * the top margin where there is one, in the shape it always has. It is never narrower than
 * [SmallestRibbon]; that one is so short that it ends beside the first line.
 */
internal fun phoneRibbon(margins: RibbonMargins?): RibbonSize {
    if (margins == null) return PhoneRibbon
    val shape = PhoneRibbon.height / PhoneRibbon.width
    val beside = margins.side.dp - RibbonGap * 2
    val above = margins.top?.let { it.dp / shape } ?: PhoneRibbon.width
    val width = minOf(beside, above).coerceIn(SmallestRibbon, PhoneRibbon.width)
    val end = (margins.side.dp - RibbonGap - width).coerceIn(0.dp, PhoneRibbon.end)
    return RibbonSize(width, width * shape, end)
}

/** How far the ribbon goes on above the page's top edge, out of sight. */
private val RibbonHidden = 12.dp

/** How much of the ribbon's height the notch at its foot takes. */
private const val RIBBON_NOTCH = 0.28f

/** Which of the pages on the screen wear a ribbon: the first and the second one as they are read. */
internal data class RibbonPages(val first: Boolean, val second: Boolean = false, /** Two pages stand across. */ val across: Boolean = false)

/**
 * The bookmarked ones of the pages on the screen. [flowAcross] says whether a flowing book stands
 * as two pages, see [flowColumnsAcross]. Where "r.pos.lone" says that the last column of a chapter
 * stands by itself in the middle of the screen, that screen is one page, with its ribbon at the corner.
 */
internal fun UiState.ribbonPages(flowAcross: Boolean): RibbonPages {
    val page = i("r.page")
    if (pdfSpread() && page < document.pages) {
        val kept = ints("r.bms")
        return RibbonPages(page in kept, page + 1 in kept, across = true)
    }
    val here = bookmarksHere
    if (!flowAcross || b("r.pos.lone")) return RibbonPages(here.isNotEmpty())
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

/**
 * Where the paper of a fixed page lies in its view, in pixels, as the platform that draws the page
 * says it; null where nothing has said so and the page is taken to fill its view.
 */
class PagePaper {
    var bounds: Rect? by mutableStateOf(null)
}

/** The paper of the page being drawn, for what draws that page to say where it lies. */
val LocalPagePaper = staticCompositionLocalOf<PagePaper?> { null }

/**
 * The right and the top edge a ribbon hangs from in a view [width] wide: those of the [paper] where it
 * is narrower or lower than the view, and the view's own where the paper reaches past them.
 */
internal fun ribbonCorner(width: Float, paper: Rect?): Offset =
    if (paper == null) Offset(width, 0f) else Offset(paper.right.coerceIn(0f, width), paper.top.coerceAtLeast(0f))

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

/** How far above its place a ribbon that is not there waits, in dp: clear of the page with its shadow. */
internal const val RIBBON_AWAY = -60f

/** How far past its place a ribbon comes down before it settles, in dp. */
private const val RIBBON_PAST = 6f

private const val RIBBON_DOWN_MS = 280
private const val RIBBON_UP_MS = 120

/**
 * How long a page must have been shown before a ribbon moves on it. A bookmark that turns up sooner
 * was read with the page and not put on by hand.
 */
private val RibbonRest = 250.milliseconds

/** The way of a ribbon, in dp from its place: down past it and back when it is [put] on, straight up when taken off. */
internal fun ribbonWay(put: Boolean): FiniteAnimationSpec<Float> =
    if (put) keyframes {
        durationMillis = RIBBON_DOWN_MS
        RIBBON_AWAY at 0 using Motion.Enter
        RIBBON_PAST at RIBBON_DOWN_MS * 7 / 10 using Motion.Standard
    } else tween(RIBBON_UP_MS, easing = Motion.Exit)

/** Where a ribbon hangs on one page as long as that page is shown; see [ribbonWay]. */
private class RibbonDrop(marked: Boolean) {
    val at = Animatable(place(marked))
    private val since = TimeSource.Monotonic.markNow()

    suspend fun go(marked: Boolean) {
        val target = place(marked)
        when {
            at.value == target -> at.snapTo(target)
            since.elapsedNow() < RibbonRest -> at.snapTo(target)
            // Put back on while it was still leaving, it comes down from where it had got to.
            // A touch hangs it in its place, or has it gone, at once.
            marked && at.value > RIBBON_AWAY -> if (PlayingEffects.orTouch { at.animateTo(target, tween(RIBBON_DOWN_MS, easing = Motion.Enter)) }) at.snapTo(target)
            else -> if (PlayingEffects.orTouch { at.animateTo(target, ribbonWay(marked)) }) at.snapTo(target)
        }
    }

    private fun place(marked: Boolean) = if (marked) 0f else RIBBON_AWAY
}

/**
 * How far from its place the ribbon of a page is, in dp. It moves only while the same [place] of
 * the book is shown: another page has its ribbon, or none, from its first frame on.
 */
@Composable
private fun ribbonDrop(marked: Boolean, place: Any): () -> Float {
    if (!LocalMotion.current) return { if (marked) 0f else RIBBON_AWAY }
    val drop = remember(place) { RibbonDrop(marked) }
    LaunchedEffect(drop, marked) { drop.go(marked) }
    return { drop.at.value }
}

/** What tells one page shown from another; a bookmark put on or taken off changes none of it. */
internal fun UiState.ribbonPlace(): List<Any?> = listOf(
    i("r.book"), b("r.loading"), i("r.page"), i("r.turned"), i("r.turns"), i("r.part"), i("r.parts"), i("r.pos.at"),
    pdfSpread(), s("r.a.cols", "auto"),
)

/**
 * Hangs a ribbon in the book's colour from the head of a bookmarked page. It is drawn over the page
 * and goes with it when the page is turned; it takes no touch and no room.
 */
@Composable
internal fun Modifier.pageRibbon(state: UiState, paper: PagePaper? = null): Modifier {
    val flow = state.b("r.epub") && state.i("r.pdf.grid") <= 1
    val columns = state.s("r.a.cols", "auto")
    val smallest = LocalWindowLayout.current.smallestWidthDp
    return ribbons(state, state.i("r.book"), state.ribbonPlace(), state.ribbonPages(flow), engine = state.b("r.epub"), paper = paper) { width, height ->
        !flow || flowColumnsAcross(columns, width, height, smallest, flowAutoSetsTwoColumns, flowUprightTwoColumnsMinDp)
    }
}

/** The ribbon of the page standing beside the book, where that page has a bookmark. */
@Composable
internal fun Modifier.sidePageRibbon(state: UiState): Modifier {
    val page = state.i("r.compare.page", 1)
    val book = state.i("r.compare.book").takeIf { it > 0 } ?: state.i("r.book")
    val marked = page in state.ints("r.compare.bookmarks") || (state.sideSameBook() && page in state.ints("r.bms"))
    return ribbons(state, book, listOf(book, page), RibbonPages(marked), engine = true) { _, _ -> false }
}

/**
 * Draws the ribbons of [pages], told apart as two pages. Whether these do stand [across] depends on
 * the size of the view; where they do not, both are the one page there is.
 */
@Composable
private fun Modifier.ribbons(
    state: UiState,
    book: Int,
    place: Any,
    pages: RibbonPages,
    /** The EPUB engine sets the text of [book], see [narrowMargins]. */
    engine: Boolean,
    /** Where the one page shown lies in the view, where it does not fill it. */
    paper: PagePaper? = null,
    across: (width: Float, height: Float) -> Boolean,
): Modifier {
    val look = if (phoneLayout()) phoneRibbon(state.narrowMargins(book, engine)) else TabletRibbon
    val dark = state.pagePaper().luminance() < 0.3f
    val colour = ribbonColour(bookCloth(book).color, if (dark) state.pageInkColor() else Color.Black, drawsColour, dark)
    val shadow = castsShadow
    val rightToLeft = state.rightToLeft
    val first = ribbonDrop(pages.first, place)
    val second = ribbonDrop(pages.second, place)
    return drawWithContent {
        drawContent()
        val two = pages.across && across(size.width / density, size.height / density)
        // One page narrower than its view wears the ribbon on its own corner.
        val corner = ribbonCorner(size.width, paper?.bounds.takeIf { !two })
        fun ribbon(drop: Float, later: Boolean) {
            if (drop <= RIBBON_AWAY) return
            val left = ribbonLeft(corner.x, look.width.toPx(), look.end.toPx(), two, later, rightToLeft)
            clipRect(top = corner.y) { drawRibbon(Offset(left, corner.y + drop.dp.toPx()), look, colour, shadow) }
        }
        if (two) {
            ribbon(first(), later = false)
            ribbon(second(), later = true)
        } else ribbon(maxOf(first(), second()), later = false)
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
        // On a ribbon in a narrow margin it is as much smaller, so that it does not lie on the text.
        val soft = (look.width / PhoneRibbon.width).coerceAtMost(1f) * 1.5f
        for (spread in 1..4) drawPath(under, RibbonShadow, style = Stroke(spread.dp.toPx() * soft, join = StrokeJoin.Round))
    }
    drawPath(shape(0f), colour)
}

private val RibbonShadow = Color(0x1215171C)
