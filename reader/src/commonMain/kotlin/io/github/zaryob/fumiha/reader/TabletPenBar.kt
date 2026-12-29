package io.github.zaryob.fumiha.reader

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What stands on a tablet's pen bar. [PENS] is every pen with the button that adds one. */
internal enum class PenBarPart { PENS, RULE, ERASER, UNDO, REDO, SHAPES, TEXT, MORE, SELECT, DELETE, FOLD, CLOSE }

/** The tools between the pens and the ones that stand at the round button, the same for a book and a notebook. */
private val barTools = listOf(
    PenBarPart.RULE, PenBarPart.ERASER, PenBarPart.UNDO, PenBarPart.REDO, PenBarPart.RULE, PenBarPart.SHAPES, PenBarPart.TEXT,
)

/**
 * The order of a tablet's pen bar from top to bottom, one for a book and for a [notebook], alone or
 * beside a book. A notebook has Select where a book has its other tools. The way out is always at
 * the round button, which is under the bar or, with [buttonAbove], over it; the pens and the tools
 * after them keep their order either way. Delete, there while something is [picked], is added at the
 * end farthest from the button, so nothing else on the bar moves for it. [folds] is for a bar with
 * no round button beside it, and [low] for a tablet held sideways, where Delete has no line of its own.
 */
internal fun tabletBarOrder(notebook: Boolean, buttonAbove: Boolean, low: Boolean, picked: Boolean = false, folds: Boolean = false): List<PenBarPart> {
    val tools = listOf(PenBarPart.PENS) + barTools
    val atButton = listOfNotNull(PenBarPart.RULE, if (notebook) PenBarPart.SELECT else PenBarPart.MORE, PenBarPart.CLOSE, PenBarPart.FOLD.takeIf { folds })
    val far = if (!picked) emptyList() else listOfNotNull(PenBarPart.DELETE, PenBarPart.RULE.takeIf { !low })
    return if (buttonAbove) atButton.asReversed() + tools + far.asReversed() else far + tools + atButton
}

/** How high a button of a tablet's pen bar is: lower on a tablet held sideways, where the bar has less room. */
internal fun tabletBarButton(widthDp: Int, heightDp: Int): Dp = if (widthDp > heightDp) 48.dp else 56.dp

internal val PenBarGapBetween = 2.dp
/** The empty end of a bar beyond its first and its last button. */
internal val PenBarEnd = 4.dp
/** A line between two groups, with its margins. */
internal val PenBarRule = 7.dp
/** The arrow that stands for the line after the pens while some of them are out of sight. */
internal val PenBarMore = 10.4.dp

/** What scrolls on a tablet's pen bar that is shorter than its buttons. */
internal enum class PenBarScroll {
    /** Everything is in sight. */
    NONE,
    /** Only the pens scroll, and every tool is in sight. */
    PENS,
    /** There is not even room for one pen beside the tools: all scrolls but what stands at the bar's ends. */
    TOOLS,
}

/** How long a tablet's bar with [pens] buttons in its row of pens is when all of it is seen. */
internal fun tabletBarLength(order: List<PenBarPart>, button: Dp, pens: Int): Dp {
    val rules = order.count { it == PenBarPart.RULE }
    val buttons = order.size - rules - 1 + pens
    return PenBarEnd * 2 + button * buttons + PenBarRule * rules + PenBarGapBetween * (buttons + rules - 1)
}

/** What scrolls on such a bar with [room] to stand in. */
internal fun tabletBarScroll(order: List<PenBarPart>, button: Dp, pens: Int, room: Dp): PenBarScroll = when {
    tabletBarLength(order, button, pens) <= room -> PenBarScroll.NONE
    tabletBarLength(order, button, 1) + (PenBarMore - PenBarRule) <= room -> PenBarScroll.PENS
    else -> PenBarScroll.TOOLS
}

/** What a notebook's pen bar has besides the pens: Select and Text, and Delete while something is picked. */
class NotebookTools(
    val selecting: Boolean,
    val typing: Boolean,
    val picked: Boolean,
    val onSelect: () -> Unit,
    val onText: () -> Unit,
    val onDelete: () -> Unit,
)

/**
 * Where a bar of [bar] pixels begins in an area [area] high, beside the round button that takes
 * [buttonHeight] from [buttonTop] on, its own margin included. The bar touches that margin, and
 * keeps [edge] from the ends of the area, as the reader's bar does.
 */
internal fun penBarTop(buttonTop: Int, buttonHeight: Int, buttonAbove: Boolean, bar: Int, area: Int, edge: Int): Int =
    (if (buttonAbove) buttonTop + buttonHeight else buttonTop - bar).coerceIn(edge, (area - bar - edge).coerceAtLeast(edge))

/** Stands a notebook's bar at its round button exactly where a book's stands at its own. */
internal fun Modifier.standsAtPenButton(buttonTop: Dp, buttonHeight: Dp, buttonAbove: Boolean): Modifier = layout { measurable, constraints ->
    val area = constraints.maxHeight
    val top = buttonTop.roundToPx()
    val height = buttonHeight.roundToPx()
    val room = (if (buttonAbove) area - top - height else top).coerceAtLeast(0)
    val bar = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = room))
    layout(bar.width, area) { bar.place(0, penBarTop(top, height, buttonAbove, bar.height, area, 8.dp.roundToPx())) }
}
