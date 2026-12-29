package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.state.UiState

/** What the bar's place is kept as when it stands along a side of a phone's page. */
internal const val PHONE_QUICK_SIDE = "s"

/** What it is kept as when it lies over the foot of the page. */
internal const val PHONE_QUICK_FOOT = "h"

/** How many buttons lie beside each other across a phone before the bar is pushed along. */
private const val PHONE_QUICK_ACROSS = 7

/** How tall the bar's buttons are at their own size. */
private val PhoneQuickCell = 56.dp

/**
 * Whether a phone's quick bar stands along the side of the page. It lies over the foot unless the
 * side was chosen: what a tablet keeps in the same place, how its own bar runs, says nothing here.
 */
internal fun phoneQuickAtSide(style: String): Boolean = style == PHONE_QUICK_SIDE

/** How much the bar's buttons are grown or shrunk, from the size kept in hundredths. */
internal fun phoneQuickScale(size: Int): Float = ((if (size <= 0) 100 else size) / 100f).coerceIn(.8f, 1.2f)

/** How tall the bar over the foot of the page is. */
internal fun phoneQuickHeight(size: Int): Dp = PhoneQuickCell * phoneQuickScale(size)

/**
 * How wide one button of the bar across the page is: all of them share the width while they are
 * few, and past [PHONE_QUICK_ACROSS] each keeps the width one of that many has, so none is too
 * small to touch.
 */
internal fun phoneQuickCellWidth(width: Dp, count: Int): Dp = width / count.coerceIn(1, PHONE_QUICK_ACROSS)

/**
 * A phone's quick bar while a book is read: the reader's own shortcuts, on the page for as long as
 * nothing else has it. Over the foot they lie across the page, above its foot line; along the side
 * they stand one under the other at the edge of the hand that holds the phone.
 */
@Composable
internal fun PhoneQuickBar(state: UiState, penSupported: Boolean, atSide: Boolean, tallest: Dp, modifier: Modifier = Modifier) {
    val tools = state.quickToolsShown(penSupported)
    if (tools.isEmpty()) return
    val on = state.quickToolsOn()
    val scale = phoneQuickScale(state.i("r.qbSize", 100))
    val eInk = LocalEInk.current
    val rule = if (eInk) Ink else Hairline
    val ground = modifier.registerOverlayBounds("quickBar").testTag("reader-quick-bar")
    if (atSide) {
        Column(
            ground.heightIn(max = tallest).border(1.dp, if (eInk) Ink else HairlineStrong).background(Paper).consumeBackgroundTaps()
                .verticalScroll(rememberScrollState()),
        ) {
            tools.forEachIndexed { index, tool ->
                PhoneQuickButton(state, tool, tool.key in on, Modifier.size(PhoneQuickCell * scale).drawBehind {
                    if (index > 0) drawRect(rule, Offset.Zero, Size(size.width, 1.dp.toPx()))
                })
            }
        }
        return
    }
    BoxWithConstraints(ground.fillMaxWidth().risenEdge().background(Paper).consumeBackgroundTaps()) {
        val cell = phoneQuickCellWidth(maxWidth, tools.size)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            tools.forEachIndexed { index, tool ->
                PhoneQuickButton(state, tool, tool.key in on, Modifier.size(cell, PhoneQuickCell * scale).drawBehind {
                    if (index > 0) drawRect(rule, Offset.Zero, Size(1.dp.toPx(), size.height))
                })
            }
        }
    }
}

/** One button of the bar: its sign alone, black with the sign in white while what it stands for is on. */
@Composable
private fun PhoneQuickButton(state: UiState, tool: Tool, on: Boolean, modifier: Modifier) {
    val label = tr(tool.label)
    Box(
        modifier.then(if (on) Modifier.background(Ink) else Modifier)
            .semantics { contentDescription = label; selected = on }
            .action(state.quickToolAction(tool.key), role = Role.Button),
        contentAlignment = Alignment.Center,
    ) { Icon(tool.icon, Modifier.size(24.dp), if (on) Paper else Ink) }
}
