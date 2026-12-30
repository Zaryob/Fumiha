package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.ClothStrip
import io.github.zaryob.fumiha.core.ui.ClothStripWidth
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.picture
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_split_closes
import io.github.zaryob.fumiha.reader.resources.reader_split_divider
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The strip a thumb grabs, wider than the mark it draws. */
private val DividerGrabWidth = 32.dp
private val DividerLine = 1.5.dp
private val DividerHandleWidth = 10.dp
private val DividerHandleLength = 44.dp

/** Dragged this near an edge of the window, the divider closes the page left without room there. */
internal const val SPLIT_CLOSE_SHARE = 0.2f

/** One of the two pages a divider stands between: the book's place, or the one beside it. */
enum class SplitPage { Book, Side }

/** The page a divider let go at [bookShare] closes: the one it was dragged over, or neither. */
fun splitDragCloses(bookShare: Float): SplitPage? = when {
    bookShare <= SPLIT_CLOSE_SHARE -> SplitPage.Book
    bookShare >= 1f - SPLIT_CLOSE_SHARE -> SplitPage.Side
    else -> null
}

/**
 * Places the book and the page beside it, side by side or, when [stacked], one above the other,
 * with one thin divider and its handle between them. A separating vertical fold pins the divider
 * to the hinge and keeps the whole hinge, when it occludes, empty; without one the divider can be
 * dragged, settles on a [SplitStop], and closes the page it was dragged over when it is let go at
 * an edge. The pages keep their size while it is dragged and take the new one once it is let go: a
 * book set anew for every step of the finger lost its lines and its place under it. Where letting
 * go would close a page, that page is covered and says so. [content] receives the geometry and the
 * two pane modifiers, so the caller can place the page, the page beside it and anything else that
 * has to stay clear of the hinge. [sideBinds] says the page beside the book is bound in a cloth of
 * its own down the edge it shares with the book, so no band is laid there. On a tablet the
 * divider is a band of [cloth]; without one it stays a thin line, grey there and [lineColor] elsewhere.
 * A [strip] stands for that band where it shows a cover's print: it is wider, by as much over either
 * page's edge, and like the plain one it takes no room, so the pages are as large as without it. A
 * window with a fold keeps the plain band. [ring] is the colour round the handle of an upright one. With an [arrival] the page beside the
 * book comes and goes with the divider; at rest it lies as it does without one.
 */
@Composable
internal fun SplitPanes(
    bookFirst: Boolean,
    bookShare: Float,
    draggedShare: Float?,
    onDragShare: (Float?) -> Unit,
    onStop: (SplitStop) -> Unit,
    modifier: Modifier = Modifier,
    stacked: Boolean = false,
    onClose: (SplitPage) -> Unit = {},
    lineColor: androidx.compose.ui.graphics.Color = Ink,
    sideBinds: Boolean = false,
    cloth: androidx.compose.ui.graphics.Color? = null,
    strip: ClothStrip? = null,
    ring: androidx.compose.ui.graphics.Color = Accent,
    arrival: NotebookArrival? = null,
    content: @Composable BoxScope.(geometry: SplitGeometry, book: Modifier, notebook: Modifier) -> Unit,
) {
    val window = LocalWindowLayout.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Stacked, the window's height is shared; a fold is a matter of pages standing side by side.
        val extent = if (stacked) maxHeight else maxWidth
        val fold = if (stacked) null else window.fold
        val geometry = splitGeometry(extent, fold, bookShare, bookFirst)
        val live = if (draggedShare == null) geometry else splitGeometry(extent, fold, draggedShare, bookFirst)
        val closing = draggedShare?.takeIf { !geometry.pinned }?.let(::splitDragCloses)
        val first = if (stacked) Alignment.TopCenter else Alignment.TopStart
        val second = if (stacked) Alignment.BottomCenter else Alignment.TopEnd
        // On a phone the two are held by a band of cloth, as two books bound in one: across an upright
        // one, and down a phone on its side, where the band takes its width from the second page. On a
        // phone that is opened out the band lies along the fold, whether or not the fold holds the pages apart.
        val bound = geometry.hinge <= 0.dp && if (stacked) selectionMenuIsSheet() else phoneOpened() || !geometry.pinned && phoneOnSide()
        val ownBand = sideBinds && bound && !stacked && bookFirst
        val bandRoom = if (bound && !stacked && !ownBand) Modifier.padding(start = PhoneBindingUpright) else Modifier
        val tablet = tabletLayout() && !bound
        val print = strip?.takeIf { tablet && geometry.hinge <= 0.dp && window.fold == null && window.folds.isEmpty() }
        val line = if (tablet) Hairline else lineColor
        fun Modifier.comes() = arrival?.side(this) ?: this
        if (arrival != null) with(LocalDensity.current) {
            // What moves with the page beside the book: the divider as thick as it is drawn, and its handle.
            val half = when {
                geometry.hinge > 0.dp || ownBand -> 0.dp
                bound && stacked -> PhoneBindingStacked / 2
                bound -> 0.dp
                print != null -> ClothStripWidth / 2
                tablet && cloth != null -> TabletBinding / 2
                else -> DividerLine / 2
            }
            val edge = if (bookFirst) minOf(geometry.divider - half, extent - geometry.notebook)
                else maxOf(geometry.divider + if (bound && !stacked) PhoneBindingUpright else half, geometry.notebook)
            val grip = when {
                geometry.pinned || (bound && !stacked) -> null
                bound -> Size(60.dp.toPx(), 28.dp.toPx())
                stacked -> Size(DividerHandleLength.toPx(), DividerHandleWidth.toPx())
                else -> Size((if (print != null) StripHandleWidth else DividerHandleWidth).toPx(), DividerHandleLength.toPx())
            }
            arrival.area = arrivalArea(Size(maxWidth.toPx(), maxHeight.toPx()), stacked, bookFirst, edge.toPx(), geometry.divider.toPx(), grip)
        }
        // A page is cut at the band it has: the book scrolled past its edge ran on under the divider and
        // into the notebook beside it.
        fun Modifier.pane(size: Dp) = (if (stacked) height(size).fillMaxWidth() else width(size).fillMaxHeight()).clipToBounds()
        // The two pages take the size the drag has reached, not the one it set out from: the line moved
        // under the finger while the pages stood still until it was let go.
        content(
            live,
            Modifier.align(if (bookFirst) first else second).pane(live.book).then(if (bookFirst) Modifier else bandRoom),
            Modifier.align(if (bookFirst) second else first).pane(live.notebook).then(if (bookFirst) bandRoom else Modifier).comes(),
        )
        if (closing != null) {
            val ofBook = closing == SplitPage.Book
            Box(
                Modifier.align(if (bookFirst == ofBook) first else second)
                    .pane(if (ofBook) live.book else live.notebook)
                    .background(Paper).testTag("split-closes"),
                contentAlignment = Alignment.Center,
            ) {
                Caption(stringResource(Res.string.reader_split_closes), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        if (geometry.hinge <= 0.dp) {
            // The one line between the two pages; an occluding hinge is its own divider.
            val linePx = with(LocalDensity.current) { DividerLine.toPx() }
            val rests = with(LocalDensity.current) { geometry.divider.toPx() }
            val moves = with(LocalDensity.current) { live.divider.toPx() }
            // Painted once and then only moved: neither a drag nor the notebook's coming paints it again.
            val density = LocalDensity.current
            val along = with(density) { (if (stacked) maxWidth else maxHeight).roundToPx() }
            val printed = remember(print, along, stacked, density) { print?.let { lazy(LazyThreadSafetyMode.NONE) { it.picture(along, stacked, density) } } }
            Box(Modifier.fillMaxSize().comes().drawBehind {
                // While it is dragged the line goes with the finger, and the pages' own edge stays in view.
                // A band of cloth is drawn once, where the finger is: with the pages taking the drag's size,
                // the band left at the edge it set out from fell across the words of the page under it.
                for (at in if (bound) setOf(moves) else setOf(rests, moves)) {
                    if (ownBand && at == rests) continue
                    if (bound) { if (stacked) stackedBinding(at) else uprightBinding(at) }
                    else if (printed != null) tabletStrip(at, stacked, printed.value)
                    else if (tablet && cloth != null) tabletBinding(at, stacked, cloth)
                    else if (stacked) drawLine(line, Offset(0f, at), Offset(size.width, at), linePx)
                    else drawLine(line, Offset(at, 0f), Offset(at, size.height), linePx)
                }
            })
        }
        if (!geometry.pinned) {
            SplitDivider(
                anchor = geometry.divider,
                live = live.divider,
                extent = extent,
                bookFirst = bookFirst,
                stacked = stacked,
                lineColor = lineColor,
                bound = bound,
                tablet = tablet,
                handleWidth = if (print != null && !stacked) StripHandleWidth else DividerHandleWidth,
                ring = ring,
                comes = { it.comes() },
                onDragShare = onDragShare,
                onStop = onStop,
                onClose = onClose,
            )
        }
    }
}

/**
 * Places three panels between the two vertical folds of a phone that folds in three, in the order
 * [left], [book], [right]. Each panel sits clear of the hinge strip beside it, so no text or
 * control lies on a hinge, and the two folds themselves are the dividers: there is nothing to
 * drag. A zero-thickness fold draws a hairline where its hinge is; a thick or occluding one keeps
 * its whole strip empty.
 *
 * [modifier] is measured for the width, and the layout comes from the window's two folds; a
 * window that does not have them gets no panels, and the caller keeps its existing layout.
 */
@Composable
fun ThreePanelPanes(
    modifier: Modifier = Modifier,
    left: @Composable (Modifier) -> Unit,
    book: @Composable (Modifier) -> Unit,
    right: @Composable (Modifier) -> Unit,
) {
    val window = LocalWindowLayout.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val geometry = threePanelGeometry(maxWidth, window.folds) ?: return@BoxWithConstraints
        Box(
            Modifier.fillMaxSize().drawBehind {
                val stroke = 1.dp.toPx()
                for (fold in window.folds) {
                    if (fold.occludes || fold.thickness > 0.dp) continue
                    val x = fold.position.toPx()
                    drawLine(Ink.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), stroke)
                }
            },
        ) {
            // Each panel is its own sized box, so its bounds are the panel's and never the hinge's.
            Box(Modifier.offset(x = geometry.leftStart).width(geometry.left).fillMaxHeight().testTag("three-panel-left")) {
                left(Modifier.fillMaxSize())
            }
            Box(Modifier.offset(x = geometry.bookStart).width(geometry.book).fillMaxHeight().testTag("three-panel-book")) {
                book(Modifier.fillMaxSize())
            }
            Box(Modifier.offset(x = geometry.rightStart).width(geometry.right).fillMaxHeight().testTag("three-panel-right")) {
                right(Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * The divider's handle. Its grip stays anchored where the split last settled while the handle
 * follows the finger, so the drag never chases the node it started on.
 */
@Composable
private fun BoxScope.SplitDivider(
    anchor: Dp,
    live: Dp,
    extent: Dp,
    bookFirst: Boolean,
    stacked: Boolean,
    lineColor: androidx.compose.ui.graphics.Color,
    /** The divider is a phone's band of cloth: across the page it has a rounder and larger handle, down the page the band itself is the handle. */
    bound: Boolean,
    /** The divider is a tablet's: its handle is painted in cloth. */
    tablet: Boolean,
    /** How far the handle reaches across the divider. */
    handleWidth: Dp,
    ring: androidx.compose.ui.graphics.Color,
    comes: (Modifier) -> Modifier,
    onDragShare: (Float?) -> Unit,
    onStop: (SplitStop) -> Unit,
    onClose: (SplitPage) -> Unit,
) {
    val density = LocalDensity.current
    val extentPx = with(density) { extent.toPx() }.coerceAtLeast(1f)
    val anchorPx = with(density) { anchor.toPx() }
    val livePx = with(density) { live.toPx() }
    val grabPx = with(density) { DividerGrabWidth.toPx() }
    val label = stringResource(Res.string.reader_split_divider)
    var nodeStart by remember { mutableStateOf(0f) }
    // The gesture below outlives many drawings of the screen. It asks for what is current when the
    // finger lifts: with what stood here when it began, touching the other book first closed the wrong one.
    val dragged by rememberUpdatedState(onDragShare)
    val stopped by rememberUpdatedState(onStop)
    val closed by rememberUpdatedState(onClose)
    val start = (anchorPx - grabPx / 2f).roundToInt()
    val shift = (livePx - anchorPx).roundToInt()

    Box(
        Modifier
            .then(if (stacked) Modifier.fillMaxWidth().height(DividerGrabWidth) else Modifier.fillMaxHeight().width(DividerGrabWidth))
            .offset { if (stacked) IntOffset(0, start) else IntOffset(start, 0) }
            .onGloballyPositioned { nodeStart = if (stacked) it.positionInParent().y else it.positionInParent().x }
            .pointerInput(extentPx, bookFirst, stacked) {
                var share = bookShareAt(nodeStart + grabPx / 2f, extentPx, bookFirst)
                detectDragGestures(
                    onDragStart = { offset -> share = bookShareAt(nodeStart + if (stacked) offset.y else offset.x, extentPx, bookFirst) },
                    onDragEnd = {
                        dragged(null)
                        splitDragCloses(share)?.let { closed(it) } ?: stopped(nearestSplitStop(share))
                    },
                    onDragCancel = { dragged(null) },
                ) { change, _ ->
                    change.consume()
                    share = bookShareAt(nodeStart + if (stacked) change.position.y else change.position.x, extentPx, bookFirst)
                        .coerceIn(0.04f, 0.96f)
                    dragged(share)
                }
            }
            .semantics {
                contentDescription = label
            }
            .testTag("split-divider")
            .then(comes(Modifier)),
    ) {
        if (bound && stacked) {
            val mark = Accent
            Box(
                Modifier.align(Alignment.Center).offset { IntOffset(0, shift) }.size(width = 60.dp, height = 28.dp)
                    .background(Paper, RoundedCornerShape(14.dp)).border(1.dp, Ink, RoundedCornerShape(14.dp))
                    .drawBehind {
                        val bar = Size(26.dp.toPx(), 4.dp.toPx())
                        drawRect(mark, Offset((size.width - bar.width) / 2, (size.height - bar.height) / 2), bar)
                    },
            )
        } else if (!bound) Box(
            Modifier
                .align(Alignment.Center)
                .offset { if (stacked) IntOffset(0, shift) else IntOffset(shift, 0) }
                .then(
                    if (stacked) Modifier.width(DividerHandleLength).height(handleWidth)
                    else Modifier.width(handleWidth).height(DividerHandleLength),
                )
                .then(
                    if (tablet) Modifier.tabletHandle(stacked, ring)
                    else Modifier.background(Paper, RoundedCornerShape(5.dp)).border(DividerLine, lineColor, RoundedCornerShape(5.dp)),
                ),
        )
    }
}

/** The book's share of a pointer at [atPx] along a window [extentPx] long. */
private fun bookShareAt(atPx: Float, extentPx: Float, bookFirst: Boolean): Float {
    val along = (atPx / extentPx).coerceIn(0f, 1f)
    return if (bookFirst) along else 1f - along
}
