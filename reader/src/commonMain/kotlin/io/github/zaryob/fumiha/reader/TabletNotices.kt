package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.state.UiState

/** The clear strip between a tablet's notice and what stands under it. */
private val NoticeGap = 12.dp

/** How tall a notice of one line and its buttons is. */
private val NoticeHeight = 58.7.dp

/** Room kept at both sides of a notice for the pen button and the bar that opens from it. */
private val NoticeSide = 76.dp

/** The foot of the notice of a saved file: over the menu's strip, and over the status line when the menu is shut. */
internal val ExportedNoticeFoot = 76.dp

/** How tall the notice of a saved file is. */
private val ExportedNoticeHeight = 54.7.dp

/** What stands along the foot of the page now, the pen bar, the speech bar or a card, by the pixels each takes from the foot up. */
@Stable
internal class FootTaken {
    private val heights = mutableStateMapOf<String, Int>()
    val tallest: Int get() = heights.values.maxOrNull() ?: 0

    fun take(name: String, height: Int?) {
        if (height == null) heights.remove(name) else heights[name] = height
    }
}

@Composable
internal fun rememberFootTaken(): FootTaken = remember { FootTaken() }

/** Tells [foot] how much of the page's foot this takes for as long as it is on the screen; what is padded under it counts too. */
internal fun Modifier.takesFoot(foot: FootTaken, name: String): Modifier = composed {
    DisposableEffect(foot, name) { onDispose { foot.take(name, null) } }
    onSizeChanged { foot.take(name, it.height) }
}

/**
 * How high over the window's foot a tablet's notice stands: clear of the status [line] and of what
 * is [taken] there, and never off the top of a window [room] high. A [saved] file's own notice
 * stands under it.
 */
internal fun tabletNoticeFoot(line: Dp, taken: Dp, room: Dp, saved: Boolean = false): Dp =
    (maxOf(line, taken, if (saved) ExportedNoticeFoot + ExportedNoticeHeight else 0.dp) + NoticeGap)
        .coerceAtMost(room - NoticeHeight - NoticeGap).coerceAtLeast(0.dp)

/**
 * The place and the ground of a notice at the foot of a tablet's page. The pen is kept off it only
 * while it shows, so that its buttons can be pressed with the pen in hand.
 */
@Composable
internal fun Modifier.tabletNotice(foot: Dp, name: String): Modifier =
    padding(bottom = foot, start = NoticeSide, end = NoticeSide)
        .widthIn(max = 560.dp)
        .registerOverlayBounds(name)
        .plane(1.5.dp).eInkFrame(1.5.dp)
        .consumeBackgroundTaps()
        .padding(horizontal = 13.4.dp, vertical = 5.35.dp)

/** How high the notice of a saved file stands in a tablet's reader: over the pen bar when that lies along the foot. */
internal fun exportedNoticeFoot(state: UiState): Dp {
    val penAtFoot = !state.b("r.menu") && state.b("r.pen.on") && state.penExpanded() && state.penDock() == "bottom"
    return if (penAtFoot) PaneStatusHeight + NoticeGap + PenBarRoom + NoticeGap else ExportedNoticeFoot
}

/** Whether the notice of a saved file has the place it has over a tablet's book, at the foot's far end. */
@Composable
fun exportedNoticeOnTablet(state: UiState): Boolean = tabletLayout() && state.s("screen") == "reader"

/** Says where a file made from the book went, and offers to open it. Over a tablet's book it has a place of its own. */
@Composable
fun BoxScope.ExportedFileNotice(state: UiState, fileName: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val onTablet = exportedNoticeOnTablet(state)
    SharedExportedFileBanner(fileName, onOpen, onDismiss, Modifier.align(if (onTablet) Alignment.BottomEnd else Alignment.BottomCenter),
        tabletFoot = if (onTablet) exportedNoticeFoot(state) else null)
}
