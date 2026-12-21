package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_split_divider
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The strip a thumb grabs, wider than the mark it draws. */
private val DividerGrabWidth = 32.dp
private val DividerMarkWidth = 3.dp
private val DividerMarkHeight = 44.dp

/**
 * Places the book and the notebook side by side, their divider on the window's fold when the
 * device has one. A separating vertical fold pins the divider to the hinge and keeps the whole
 * hinge, when it occludes, empty; without one the divider can be dragged and settles on a
 * [SplitStop]. [content] receives the geometry and the two pane modifiers, so the caller can
 * place the page, the notebook and anything else that has to stay clear of the hinge.
 */
@Composable
fun SplitPanes(
    bookFirst: Boolean,
    bookShare: Float,
    draggedShare: Float?,
    onDragShare: (Float?) -> Unit,
    onStop: (SplitStop) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(geometry: SplitGeometry, book: Modifier, notebook: Modifier) -> Unit,
) {
    val window = LocalWindowLayout.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val geometry = splitGeometry(maxWidth, window.fold, draggedShare ?: bookShare, bookFirst)
        val anchor = splitGeometry(maxWidth, window.fold, bookShare, bookFirst)
        content(
            geometry,
            Modifier
                .align(if (bookFirst) Alignment.TopStart else Alignment.TopEnd)
                .width(geometry.book)
                .fillMaxHeight(),
            Modifier
                .align(if (bookFirst) Alignment.TopEnd else Alignment.TopStart)
                .width(geometry.notebook)
                .fillMaxHeight(),
        )
        if (!geometry.pinned) {
            SplitDivider(
                anchorX = anchor.divider,
                liveX = geometry.divider,
                windowWidth = maxWidth,
                bookFirst = bookFirst,
                onDragShare = onDragShare,
                onStop = onStop,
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
 * The divider's grip. It stays anchored where the split last settled while the visible mark
 * follows the finger, so the drag never chases the node it started on.
 */
@Composable
private fun SplitDivider(
    anchorX: Dp,
    liveX: Dp,
    windowWidth: Dp,
    bookFirst: Boolean,
    onDragShare: (Float?) -> Unit,
    onStop: (SplitStop) -> Unit,
) {
    val density = LocalDensity.current
    val widthPx = with(density) { windowWidth.toPx() }.coerceAtLeast(1f)
    val anchorPx = with(density) { anchorX.toPx() }
    val livePx = with(density) { liveX.toPx() }
    val grabPx = with(density) { DividerGrabWidth.toPx() }
    val label = stringResource(Res.string.reader_split_divider)
    var nodeLeft by remember { mutableStateOf(0f) }

    Box(
        Modifier
            .fillMaxHeight()
            .width(DividerGrabWidth)
            .offset { IntOffset((anchorPx - grabPx / 2f).roundToInt(), 0) }
            .onGloballyPositioned { nodeLeft = it.positionInParent().x }
            .pointerInput(widthPx, bookFirst) {
                var share = bookShareAt(nodeLeft + grabPx / 2f, widthPx, bookFirst)
                detectDragGestures(
                    onDragStart = { offset -> share = bookShareAt(nodeLeft + offset.x, widthPx, bookFirst) },
                    onDragEnd = {
                        onDragShare(null)
                        onStop(nearestSplitStop(share))
                    },
                    onDragCancel = { onDragShare(null) },
                ) { change, _ ->
                    change.consume()
                    share = bookShareAt(nodeLeft + change.position.x, widthPx, bookFirst)
                        .coerceIn(0.2f, 0.8f)
                    onDragShare(share)
                }
            }
            .semantics {
                contentDescription = label
            }
            .testTag("split-divider"),
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .offset { IntOffset((livePx - anchorPx).roundToInt(), 0) }
                .width(DividerMarkWidth)
                .height(DividerMarkHeight)
                .background(Ink.copy(alpha = 0.55f), RoundedCornerShape(1.5.dp)),
        )
    }
}

/** The book's share of a pointer at [xPx] across a [widthPx] window. */
private fun bookShareAt(xPx: Float, widthPx: Float, bookFirst: Boolean): Float {
    val across = (xPx / widthPx).coerceIn(0f, 1f)
    return if (bookFirst) across else 1f - across
}
