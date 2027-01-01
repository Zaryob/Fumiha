package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.SliderLine
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.softRaise
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.LocalMotion
import androidx.compose.animation.animateColorAsState
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.runtime.CompositionLocalProvider
import io.github.zaryob.fumiha.core.ui.motionSpec
import io.github.zaryob.fumiha.core.ui.Motion
import androidx.compose.animation.animateContentSize
import io.github.zaryob.fumiha.reader.resources.*

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathEffect
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.LASSO_PATH
import io.github.zaryob.fumiha.state.inkPath
import io.github.zaryob.fumiha.state.lassoCaught
import io.github.zaryob.fumiha.state.lassoCopyAction
import io.github.zaryob.fumiha.state.lassoEraseActions
import io.github.zaryob.fumiha.state.lassoLoop
import io.github.zaryob.fumiha.state.lassoNoteAction
import io.github.zaryob.fumiha.state.buildShapeStrokePoints
import io.github.zaryob.fumiha.state.shapeDashIntervals
import io.github.zaryob.fumiha.state.shapeLineStyles
import io.github.zaryob.fumiha.state.penShapes
import io.github.zaryob.fumiha.core.ui.drawSliderThumb
import io.github.zaryob.fumiha.core.ui.SliderThumbRadius
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.penEraseMode
import io.github.zaryob.fumiha.state.fountainPenNibs
import io.github.zaryob.fumiha.state.PEN_SLOT_MAX
import io.github.zaryob.fumiha.state.PEN_SLOT_MIN
import io.github.zaryob.fumiha.state.PEN_WIDTH_MAX
import io.github.zaryob.fumiha.state.PEN_WIDTH_MIN
import io.github.zaryob.fumiha.state.penPalette16
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.inkMultipliesOntoPage
import io.github.zaryob.fumiha.state.inkStrokeOpacity
import io.github.zaryob.fumiha.state.penShownWidth
import io.github.zaryob.fumiha.state.penWidthAtFraction
import io.github.zaryob.fumiha.state.penWidthFraction
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.FootPanel
import io.github.zaryob.fumiha.core.ui.ridesOnPanel
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.tr
import androidx.compose.ui.geometry.CornerRadius
import io.github.zaryob.fumiha.core.ui.PaperDeep
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.eInkListRow
import io.github.zaryob.fumiha.core.ui.EInkSwitch
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.core.ui.LocalEInk
import kotlin.math.roundToInt
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf

private val BarShape = RoundedCornerShape(18.dp)
// Every button sits the same small gap in from the bar's edge, and its selection is rounded by the
// bar's corner less that gap, so the inner curve follows the outer one instead of a square in a pill.
private val BarItemGap = 4.dp
private val BarItemShape = RoundedCornerShape(18.dp - BarItemGap)
private val BarItem = 64.dp - BarItemGap * 2
/** The bar and its buttons have square corners on e-ink, and a heavier frame. */
private val barShape: androidx.compose.ui.graphics.Shape @Composable get() = if (LocalEInk.current) androidx.compose.ui.graphics.RectangleShape else BarShape
private val barItemShape: androidx.compose.ui.graphics.Shape @Composable get() = if (LocalEInk.current) androidx.compose.ui.graphics.RectangleShape else BarItemShape
private val barFrame: Dp @Composable get() = if (LocalEInk.current) 2.dp else 1.5.dp
private val PanelShape = RoundedCornerShape(14.dp)
private val BarThickness = 64.dp
private val BarEdge = 8.dp
/** What a pen bar lying along an edge takes of the page, its own margins with it. */
internal val PenBarRoom = BarThickness + BarEdge * 2
private val SphereSize = 76.dp
/** The empty edge of a bar's cell beyond its sign, on each side. */
private val BarCellMargin = 12.dp

/**
 * How long a cell is along its bar. Lying across a phone a bar has narrower ones: at their full
 * length only one pen fitted beside the buttons that stay put, and the eraser and undo were hidden.
 */
private val LocalBarCell = compositionLocalOf { BarItem }

/** How high a button is on a bar down the side of a tablet: see [tabletBarButton]. */
private val LocalBarButtonHeight = compositionLocalOf { BarItem }

/** The narrowest a cell is made; below this it is no longer safe to press. */
private val BarCellLeast = 44.dp

/**
 * How many of the tools used most a bar [length] long has room for at the least cell, beside its
 * [pinned] buttons, their divider and the button that brings the rest: five at most.
 */
internal fun frequentCellsThatFit(length: Dp, pinned: Int): Int {
    val cells = ((length - BarItemGap * 2 - 7.dp - 2.dp) / (BarCellLeast + 2.dp)).toInt()
    return (cells - pinned - 1).coerceIn(3, 5)
}

/** The empty edge beside the sign of a cell this long. */
private fun cellMargin(cell: Dp): Dp = minOf(BarCellMargin, (cell - 26.dp) / 2)

/** Scrolls a bar just far enough for the cell of what is in hand, the one [at], to be seen whole. */
@Composable
private fun KeepInSight(scroll: ScrollState, ends: State<List<Int>>, at: Int) {
    val gap = with(LocalDensity.current) { 2.dp.roundToPx() }
    LaunchedEffect(at, ends.value, scroll.viewportSize) {
        barScrollFor(ends.value, at, scroll.value, scroll.viewportSize, gap)?.let { scroll.scrollTo(it) }
    }
}

/**
 * Where a bar scrolled to [now] has to stand for the cell [at] to be whole in its [room], or null
 * where it already is. The bar then begins on a whole cell too. [ends] says where each cell ends.
 */
internal fun barScrollFor(ends: List<Int>, at: Int, now: Int, room: Int, gap: Int): Int? {
    val end = ends.getOrNull(at) ?: return null
    if (room <= 0) return null
    val starts = listOf(0) + ends.dropLast(1).map { it + gap }
    return when {
        starts[at] < now -> starts[at]
        end > now + room -> starts.first { it >= end - room || it == starts[at] }
        else -> null
    }
}

/**
 * A bar's cells one after the other along its length, as a column or a row lays them, telling
 * [ends] where each one ends. A bar too short for its cells scrolls; with this it can end on a
 * whole cell instead of through the middle of a sign (see [endsOnWholeCell]).
 */
@Composable
private fun BarCells(vertical: Boolean, ends: androidx.compose.runtime.MutableState<List<Int>>, content: @Composable () -> Unit) {
    Layout(content) { measurables, _ ->
        val gap = 2.dp.roundToPx()
        val cells = measurables.map { it.measure(androidx.compose.ui.unit.Constraints()) }
        var length = 0
        val found = ArrayList<Int>(cells.size)
        cells.forEachIndexed { index, cell ->
            length += if (vertical) cell.height else cell.width
            found += length
            if (index < cells.lastIndex) length += gap
        }
        if (ends.value != found) ends.value = found
        val across = cells.maxOfOrNull { if (vertical) it.width else it.height } ?: 0
        layout(if (vertical) across else length, if (vertical) length else across) {
            var at = 0
            cells.forEach { cell ->
                if (vertical) cell.placeRelative((across - cell.width) / 2, at)
                else cell.placeRelative(at, (across - cell.height) / 2)
                at += (if (vertical) cell.height else cell.width) + gap
            }
        }
    }
}

/**
 * Cuts the room a scrolling bar is given back to the last of its cells that fits in it whole. A
 * cell is a sign with a margin round it: one that loses only some of that margin still shows its
 * sign whole and is kept.
 */
private fun Modifier.endsOnWholeCell(vertical: Boolean, ends: State<List<Int>>, margin: Dp = BarCellMargin): Modifier =
    layout { measurable, constraints ->
        val room = if (vertical) constraints.maxHeight else constraints.maxWidth
        val all = ends.value.lastOrNull() ?: 0
        val margin = margin.roundToPx()
        val whole = if (room == androidx.compose.ui.unit.Constraints.Infinity || all <= room) room
        else ends.value.lastOrNull { it - margin <= room }?.coerceAtMost(room) ?: room
        val placeable = measurable.measure(
            if (vertical) constraints.copy(minHeight = minOf(constraints.minHeight, whole), maxHeight = whole)
            else constraints.copy(minWidth = minOf(constraints.minWidth, whole), maxWidth = whole),
        )
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
private val NeutralInk = listOf("#000", "#1E1D1B", "#777", "#8C867C")

/**
 * The round pen button and the bar it opens. One touch takes the pen and opens its bar beside the
 * button; the bar stays while the page is written on and goes with its own close button. The
 * button can be dragged along the page and settles on the nearer side edge, where it is remembered.
 * On a page that takes no ink the button opens the reader's shortcuts instead.
 */
@Composable
internal fun BoxScope.FloatingTools(
    state: UiState,
    penAllowed: Boolean,
    penSupported: Boolean,
    bottomInset: Dp,
    viewportWidth: Dp,
    viewportHeight: Dp,
    /** Told where the open pen bar is drawn, in the root's pixels, and null once it is not. */
    onBar: (Rect?) -> Unit = {},
    /** The menu the button stood over, which it comes down with. */
    menu: FootPanel? = null,
    /** The motion of the pen bar, kept by the page. */
    motion: PenBarMotion,
) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val barPlace by rememberUpdatedState(onBar)
    // The pen bar takes the button's place on its edge; the tool bar opens beside the button.
    val penOpen = penAllowed && state.b("r.pen.on") && state.penExpanded() && state.penDock() in listOf("left", "right")
    // Where the page takes ink the button is the pen's, and the shortcuts wait behind the pen bar's "more".
    val open = !penAllowed && state.b("r.quick") && state.b("r.quickOpen")
    val scale = (state.i("r.qbSize", 100) / 100f).coerceIn(.8f, 1.2f)
    val horizontal = state.s("r.qbStyle") == "h"
    val right = state.fabSide() == "right"
    val savedY = state.fabY().toFloat()
    val penOn = state.b("r.pen.on")
    val tool = state.s("r.pen.tool")
    val sphereLabel = stringResource(Res.string.reader_pen_sphere)
    // At rest over a book, on a phone and a tablet, the button is in the book's own colour;
    // with the pen in hand it shows the tool, as it always did.
    val restCloth = if (penOn || open) null else io.github.zaryob.fumiha.core.ui.LocalCloth.current
    val fillModeLabel = if (penOn && tool == "fill") stringResource(Res.string.reader_pen_fill) else null
    val compact = LocalWindowLayout.current.isNarrowScreen
    val eInk = LocalEInk.current
    val upper = savedY < .5f
    // Where the button was last laid out, so a drag starts from it and ends as a saved fraction.
    val geometry = remember { IntArray(4) }
    DisposableEffect(penOpen) {
        if (!penOpen) barPlace(null)
        onDispose { barPlace(null) }
    }
    var drag by remember(right, savedY) { mutableStateOf<Offset?>(null) }
    Layout(
        content = {
            Box(
                Modifier
                    .ridesOnPanel(menu)
                    .penBarButton(motion, menu)
                    // Named apart from the bar it opens: under one name only the one laid out last was
                    // kept from the pen engine, and the pen could not press the other.
                    .registerOverlayBounds("penButton", settled = drag == null)
                    .testTag(if (penOn && tool == "eraser") "reader-eraser" else "reader-pen")
                    .pointerInput(right, savedY) {
                        detectDragGestures(
                            onDragStart = { drag = Offset(geometry[0].toFloat(), geometry[1].toFloat()) },
                            onDragEnd = {
                                val at = drag
                                drag = null
                                if (at != null) {
                                    val travelX = geometry[2].coerceAtLeast(1)
                                    val travelY = geometry[3].coerceAtLeast(1)
                                    val x = (at.x / travelX).coerceIn(0f, 1f)
                                    val y = (at.y / travelY).coerceIn(0f, 1f)
                                    dispatch("fab:$x:$y")
                                }
                            },
                            onDragCancel = { drag = null },
                        ) { change, amount ->
                            change.consume()
                            drag = (drag ?: Offset.Zero) + amount
                        }
                    }
                    .then(if (eInk) Modifier.eInkPenButton(compact, penOn || open) else Modifier
                        .padding(horizontal = if (compact) 4.dp else 14.dp, vertical = if (compact) 10.dp else 14.dp)
                        .size(48.dp)
                        .penButtonShadow(restCloth)
                        .clip(CircleShape)
                        .background(restCloth?.color ?: Paper)
                        .penButtonRing(restCloth, if (penOn || open) 2.dp else 1.5.dp, restCloth?.deep ?: Ink))
                    .semantics {
                        contentDescription = sphereLabel
                        if (fillModeLabel != null) stateDescription = fillModeLabel
                    }
                    .action(if (penAllowed) "penSphere" else "fabTap"),
                contentAlignment = Alignment.Center,
            ) {
                // With the pen on, the button shows the tool in hand.
                val held = if (eInk) Paper else Ink
                val rest = if (eInk) (if (open) Paper else Ink) else restCloth?.words ?: Ink
                when {
                    penOn && tool == "shapes" -> PenShapeGlyph(state.penShape(), held, Modifier.size(26.dp))
                    penOn -> Icon(penToolIcon(tool), Modifier.size(28.dp), held)
                    penAllowed -> Icon("pen", Modifier.size(28.dp), rest)
                    else -> Box(Modifier.size(18.dp).clip(CircleShape).background(rest))
                }
            }
            val area = viewportHeight - bottomInset
            val sphereTop = (area - SphereSize) * savedY
            val room = if (upper) area - sphereTop - SphereSize else sphereTop
            if (penOpen) {
                CompositionLocalProvider(LocalPenBarMotion provides motion) {
                    PenBar(state, Modifier.onGloballyPositioned { barPlace(it.boundsInRoot()) }, maxWidth = viewportWidth, maxHeight = room + BarEdge * 2,
                        anchoredEnd = !upper)
                }
            } else if (open) {
                // The fold button sits where the bar meets the pen button.
                val towardButton = if (horizontal) right else !upper
                QuickToolStrip(state, penSupported, vertical = !horizontal, scale = scale,
                    maxLength = if (horizontal) viewportWidth else room, reversed = towardButton, side = state.fabSide())
            }
        },
        modifier = Modifier.matchParentSize().padding(bottom = bottomInset),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val sphere = measurables[0].measure(loose)
        val travelX = (constraints.maxWidth - sphere.width).coerceAtLeast(0)
        val travelY = (constraints.maxHeight - sphere.height).coerceAtLeast(0)
        val current = drag
        val sx = current?.x?.roundToInt()?.coerceIn(0, travelX) ?: if (right) travelX else 0
        val sy = current?.y?.roundToInt()?.coerceIn(0, travelY) ?: (savedY * travelY).roundToInt()
        geometry[0] = sx; geometry[1] = sy; geometry[2] = travelX; geometry[3] = travelY
        // The bar grows away from the nearer top or bottom edge, so it always has room.
        val upperHalf = sy + sphere.height / 2 < constraints.maxHeight / 2
        val room = if (upperHalf) constraints.maxHeight - sy - sphere.height else sy
        val bar = measurables.getOrNull(1)?.measure(
            when {
                penOpen -> loose
                horizontal -> loose.copy(maxWidth = constraints.maxWidth, maxHeight = room.coerceAtLeast(0))
                else -> loose.copy(maxHeight = room.coerceAtLeast(0))
            },
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            sphere.place(sx, sy)
            if (bar != null && penOpen) {
                // The pen bar lands exactly where the tool bar opens without the pen: centred
                // on the button and touching it. The pen bar's own padding is taken back out.
                val edge = BarEdge.roundToPx()
                val half = (BarThickness / 2).roundToPx()
                val centre = sx + sphere.width / 2
                // On a narrow screen the button stands closer to the edge than half a bar: the bar
                // then keeps wholly on the screen, its outline included, rather than centred and cut.
                val margin = 2.dp.roundToPx()
                val bx = (if (right) centre + half + edge - bar.width else centre - half - edge)
                    .coerceIn(margin - edge, (constraints.maxWidth - bar.width + edge - margin).coerceAtLeast(margin - edge))
                val by = (if (upperHalf) sy + sphere.height - edge else sy - bar.height + edge)
                    .coerceIn(0, (constraints.maxHeight - bar.height).coerceAtLeast(0))
                bar.place(bx, by)
            } else if (bar != null) {
                val centre = sx + sphere.width / 2
                val bx = if (horizontal) {
                    if (right) constraints.maxWidth - bar.width else 0
                } else (centre - bar.width / 2).coerceIn(0, (constraints.maxWidth - bar.width).coerceAtLeast(0))
                val by = if (upperHalf) sy + sphere.height else sy - bar.height
                bar.place(bx, by)
            }
        }
    }
}

/** A bar this long holds every tool a phone keeps folded away on its upright screen. */
private val WHOLE_BAR = 560.dp

/** Whether the reader's pen has a step to take back or to bring forward, and on which page. */
internal class PenSteps(val hasUndo: Boolean, val hasRedo: Boolean, val undoAction: String, val redoAction: String)

internal fun UiState.penSteps(): PenSteps {
    val live = catalog != null
    val inkPath = io.github.zaryob.fumiha.state.inkPath(i("r.book"), inkSheet())
    val pageUndo = if (live) b("r.inkHistory.$inkPath.undo") else (canUndoInk() || hasInk())
    val pageRedo = if (live) b("r.inkHistory.$inkPath.redo") else canRedoInk()
    // With a page of a book beside this one the pen writes on both. Undo starts from the page
    // written on last, and goes on to the other when that one has nothing left to take back.
    val sidePath = sideInkPath()
    val sideShown = live && sideHasPages() && sidePath != inkPath
    val sideUndo = sideShown && b("r.inkHistory.$sidePath.undo")
    val sideRedo = sideShown && b("r.inkHistory.$sidePath.redo")
    val sideLast = s("r.pen.surface") == "side"
    val undoOnSide = sideUndo && (sideLast || !pageUndo)
    val redoOnSide = sideRedo && (sideLast || !pageRedo)
    return PenSteps(
        // With a second book beside this one the same holds: its reader says whether it has a step to take back.
        hasUndo = pageUndo || sideUndo || (besideReader() && b("r.compare.undo")),
        hasRedo = pageRedo || sideRedo || (besideReader() && b("r.compare.redo")),
        undoAction = if (undoOnSide) "side:undo:page" else "undo:page",
        redoAction = if (redoOnSide) "side:redo:page" else "redo:page",
    )
}

/**
 * Floating pen tools: a collapsed pen button, or the bar with its settings panel on the side that
 * faces the page. The bar and the panel register separate overlay bounds, so on BOOX each is
 * excluded from raw pen input on its own and both stay usable with a finger under touch lock.
 */
@Composable
internal fun PenBar(
    state: UiState,
    modifier: Modifier,
    maxWidth: Dp,
    maxHeight: Dp,
    dockOverride: String? = null,
    anchoredEnd: Boolean? = null,
) {
    val steps = state.penSteps()
    val hasInk = state.hasInk()
    val hasUndo = steps.hasUndo
    val hasRedo = steps.hasRedo
    val tool = state.s("r.pen.tool")
    val dock = dockOverride ?: state.penDock()
    val tag = if (tool == "eraser") "reader-eraser" else "reader-pen"
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    // A lasso drawn and kept on the page waits for its answer: its own panel opens to ask, as a
    // phone's row does. With the panel already open there is nothing to do.
    val lassoDrawn = state.lassoLoop().isNotEmpty()
    LaunchedEffect(lassoDrawn) {
        if (lassoDrawn && state.penSub() == "hide" && state.s("r.pen.tool") == "lasso") dispatch("penTool:lasso")
    }

    val panel = state.penPanel()
    val vertical = dock == "left" || dock == "right"
    val root = modifier.padding(BarEdge).testTag(tag)
    val strip: @Composable (Dp) -> Unit = { length ->
        PenStrip(
            state = state,
            vertical = vertical,
            dock = dock,
            maxLength = length,
            reversed = anchoredEnd == true,
            floating = anchoredEnd != null,
            undoAction = steps.undoAction,
            redoAction = steps.redoAction,
            hasUndo = hasUndo,
            hasRedo = hasRedo,
        )
    }
    val settings: @Composable (Dp, Dp, Dp) -> Unit = { width, maxPanelWidth, height ->
        if (panel != null) {
            PenPanel(
                state = state,
                kind = panel,
                width = width,
                maxHeight = height,
                hasInk = hasInk,
                clearAction = "clearink:page",
                dock = dock,
                maxWidth = maxPanelWidth,
            )
        }
    }
    if (vertical) {
        val length = (maxHeight - BarEdge * 2).coerceAtLeast(120.dp)
        val maxPanelWidth = (maxWidth - BarThickness - BarEdge * 3).coerceAtLeast(160.dp)
        val panelWidth = maxPanelWidth.coerceAtMost(304.dp)
        // Anchored to the pen button, the bar and its panel line up with the button's end of the edge.
        val align = when (anchoredEnd) {
            true -> Alignment.Bottom
            false -> Alignment.Top
            null -> Alignment.CenterVertically
        }
        Row(root, horizontalArrangement = Arrangement.spacedBy(BarEdge), verticalAlignment = align) {
            // The bar keeps to the button's end; a settings panel opens level with the top of the
            // bar, where its own buttons are, rather than at the far end of the column.
            val panelAlign = if (anchoredEnd != null) Modifier.align(Alignment.Top) else Modifier
            if (dock == "right") Box(panelAlign) { settings(panelWidth, maxPanelWidth, length) }
            strip(length)
            if (dock == "left") Box(panelAlign) { settings(panelWidth, maxPanelWidth, length) }
        }
    } else {
        val length = (maxWidth - BarEdge * 2).coerceAtLeast(160.dp)
        val panelWidth = length.coerceAtMost(328.dp)
        val panelHeight = (maxHeight - BarThickness - BarEdge * 3).coerceAtLeast(120.dp)
        Column(root, verticalArrangement = Arrangement.spacedBy(BarEdge), horizontalAlignment = Alignment.CenterHorizontally) {
            if (dock == "bottom") settings(panelWidth, length, panelHeight)
            strip(length)
            if (dock != "bottom") settings(panelWidth, length, panelHeight)
        }
    }
}

@Composable
private fun PenStrip(
    state: UiState,
    vertical: Boolean,
    dock: String,
    maxLength: Dp,
    reversed: Boolean,
    /** The bar stands beside the pen button, which folds it when the tool bar is in use. */
    floating: Boolean,
    undoAction: String,
    redoAction: String,
    hasUndo: Boolean,
    hasRedo: Boolean,
) {
    val tool = state.s("r.pen.tool")
    val filling = tool == "fill"
    val shapesSelected = tool == "shapes" || filling
    val sub = state.penSub()
    val container = Modifier
        .registerOverlayBounds("penBar")
        .penBarStretches(barEnd(state, vertical, bottom = reversed))
        .clip(barShape)
        .background(Paper)
        .border(barFrame, Ink, barShape)
        .consumeBackgroundTaps()
    // With the pen in hand its bar takes the tool bar's place, so only one bar stands on the page.
    val slotCount = state.penSlotCount()
    val slotButtons: List<@Composable () -> Unit> = buildList {
        for (index in 0 until slotCount) {
            add { PenSlotButton(state, index) }
        }
        if (slotCount < PEN_SLOT_MAX) {
            add { PenBarButton("plus", stringResource(Res.string.reader_pen_add_slot), "penPresetAdd") }
        }
    }
    // On a tablet the tools a sign alone does not name have their word under it.
    val tablet = tabletLayout()
    val eraser: @Composable () -> Unit = { PenBarButton("eraser", tr("Silgi"), "penTool:eraser", selected = tool == "eraser", tool = "eraser") }
    val undo: @Composable () -> Unit = { PenBarButton("undo", tr("Geri al"), undoAction, disabled = !hasUndo) }
    val redo: @Composable () -> Unit = { PenBarButton("redo", stringResource(Res.string.reader_pen_redo), redoAction, disabled = !hasRedo) }
    val shapes: @Composable () -> Unit = {
        PenBarButton(
            "shapes",
            stringResource(Res.string.reader_pen_shapes),
            // With the fill in hand its own colours open, and the shapes are a touch away in there.
            if (filling) "penTool:fill" else "penTool:shapes",
            selected = shapesSelected,
            modeLabel = if (filling) stringResource(Res.string.reader_pen_fill) else null,
            tool = "shapes",
            word = if (tablet) shapesWord(filling) else null,
        ) {
            val sign = signInk(if (shapesSelected) Paper else Ink)
            val size = if (tablet) NamedSign else 26.dp
            if (filling) Icon("fill", Modifier.size(size), sign)
            else PenShapeGlyph(state.penShape(), sign, Modifier.size(size))
        }
    }
    val textBox: @Composable () -> Unit = {
        PenBarButton("textbox", stringResource(Res.string.reader_pen_textbox), "penTool:textbox", selected = tool == "textbox", tool = "textbox",
            word = if (tablet) stringResource(Res.string.scrap_text) else null)
    }
    val entries: List<@Composable () -> Unit> = slotButtons + listOf(
        { PenBarDivider(vertical) },
        eraser,
        // Undo is used far more than the special tools, so those are what a short bar scrolls away.
        undo,
        redo,
        { PenBarDivider(vertical) },
        shapes,
        textBox,
    )
    val fold: @Composable () -> Unit = { PenBarButton(foldIcon(dock), stringResource(Res.string.reader_pen_collapse), "penSphere") }
    val close: @Composable () -> Unit = { PenBarButton("close", stringResource(Res.string.reader_pen_done), "pendone") }
    val more: @Composable () -> Unit = {
        PenBarButton(
            "more", stringResource(Res.string.reader_pen_more), "penSub:more",
            selected = sub == "more" || sub == "dock" || tool == "underline" || tool == "strike" || tool == "lasso",
            badge = "lock".takeIf { state.penPalmLock() },
            word = if (tablet) stringResource(Res.string.reader_pen_bar_more) else null,
        )
    }
    // These stay put at the pen button's end while the rest scrolls, so a short bar never cuts them.
    val pinned: List<@Composable () -> Unit> = buildList {
        // Beside the round button that button folds the bar; a bar pinned to an edge has its own.
        if (!floating) add(fold)
        add(close)
        add(more)
        add { PenBarDivider(vertical) }
    }
    // On a phone the bar keeps one short column: the two first pens, the eraser, undo and redo, with
    // the rest behind a button of their own.
    // Along the foot of a phone on its side there is room for all of them.
    val compact = LocalWindowLayout.current.isNarrowScreen && (vertical || maxLength < WHOLE_BAR)
    var showAll by remember { mutableStateOf(false) }
    val slot = state.i("r.pen.slot")
    val penInHand = slot in 0 until slotCount && state.penPreset(slot).tool == tool
    val mark = rememberSlidingMark(when {
        penInHand -> slot
        shapesSelected -> "shapes"
        tool == "eraser" || tool == "textbox" -> tool
        else -> null
    })
    if (tablet && vertical) {
        val window = LocalWindowLayout.current
        val button = tabletBarButton(window.widthDp, window.heightDp)
        TabletPenBar(
            container.slidingMarkRow(mark), mark, maxLength, button,
            tabletBarOrder(notebook = false, buttonAbove = !reversed, low = button < BarItem, folds = !floating),
            pens = slotButtons, penAt = if (penInHand) slot else -1,
            toolAt = when {
                tool == "eraser" -> PenBarPart.ERASER
                shapesSelected -> PenBarPart.SHAPES
                tool == "textbox" -> PenBarPart.TEXT
                else -> null
            },
        ) { part ->
            when (part) {
                PenBarPart.ERASER -> eraser()
                PenBarPart.UNDO -> undo()
                PenBarPart.REDO -> redo()
                PenBarPart.SHAPES -> shapes()
                PenBarPart.TEXT -> textBox()
                PenBarPart.MORE -> more()
                PenBarPart.CLOSE -> close()
                PenBarPart.FOLD -> fold()
                else -> Unit
            }
        }
        return
    }
    // The pen in hand is always one of the two, whichever of the slots it is in.
    val firstPens = (0 until slotCount).take(2).let { if (penInHand && slot !in it) it.dropLast(1) + slot else it }
    // Across a narrow phone not even those five fit beside the buttons that stay put: redo goes
    // first, then the second pen, so that the eraser and undo are never the ones out of sight.
    val room = if (vertical) 5 else frequentCellsThatFit(maxLength, pinned.size - 1)
    val pensShown = if (room >= 4) firstPens else firstPens.filter { it == (if (penInHand) slot else firstPens.first()) }
    val frequent = pensShown.map { slotButtons[it] } + listOfNotNull(eraser, undo, redo.takeIf { room >= 5 })
    val restLabel = stringResource(Res.string.reader_pen_more_tools)
    val toggle: @Composable () -> Unit = {
        Box(
            Modifier.size(LocalBarCell.current, BarItem).semantics { contentDescription = restLabel; if (showAll) this.selected = true }
                .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) { showAll = !showAll },
            contentAlignment = Alignment.Center,
        // Its own mark, so it is not taken for the "more" button that stands beside it.
        ) { Icon(if (showAll) "collapse" else "expand", Modifier.settlesOnPenBar().size(BarItem * 26 / 48), Ink) }
    }
    val shown = when {
        !compact -> entries
        showAll -> entries
        else -> frequent
    }
    val inSight = when {
        tool == "eraser" -> if (shown === frequent) pensShown.size else slotButtons.size + 1
        penInHand -> if (shown === frequent) pensShown.indexOf(slot) else slot
        shown === frequent -> -1
        shapesSelected -> slotButtons.size + 5
        tool == "textbox" -> slotButtons.size + 6
        else -> -1
    }
    // The pens keep their order whichever way the bar opens; only the pinned buttons follow the pen button.
    val items: @Composable () -> Unit = { shown.forEach { it() } }
    val ends: @Composable () -> Unit = { (if (reversed) pinned.asReversed() else pinned).forEach { it() } }
    // The button that brings the rest of the tools keeps its place after the last of them, but
    // no longer scrolls with them: scrolled away, there was no way left to fold them again.
    val rest: @Composable () -> Unit = { if (compact) toggle() }
    val cellEnds = remember { mutableStateOf(emptyList<Int>()) }
    val scroll = rememberScrollState()
    KeepInSight(scroll, cellEnds, inSight)
    CompositionLocalProvider(LocalBarMark provides mark) { if (vertical) {
        Column(
            container.slidingMarkRow(mark).width(BarThickness).heightIn(max = maxLength)
                // Opening the rest of the tools grows the bar instead of jumping to its new length.
                .animateContentSize(motionSpec(Motion.SHORT, Motion.Standard))
                .padding(vertical = BarItemGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!reversed) ends()
            Box(Modifier.weight(1f, fill = false).endsOnWholeCell(true, cellEnds).verticalScroll(scroll)) {
                BarCells(true, cellEnds, items)
            }
            rest()
            if (reversed) ends()
        }
    } else {
        // Across a phone: the buttons that stay put, two pens, the eraser, undo, redo and the one
        // that brings the rest, all in sight.
        val cells = (pinned.size - 1) + frequent.size + 1
        val cell = if (!compact) BarItem else ((maxLength - BarItemGap * 2 - 7.dp - 2.dp * (cells + 1)) / cells).coerceIn(BarCellLeast, BarItem)
        CompositionLocalProvider(LocalBarCell provides cell) {
            Row(
                container.slidingMarkRow(mark).height(BarThickness).widthIn(max = maxLength).padding(horizontal = BarItemGap),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!reversed) ends()
                Box(Modifier.weight(1f, fill = false).endsOnWholeCell(false, cellEnds, cellMargin(cell)).horizontalScroll(scroll)) {
                    BarCells(false, cellEnds, items)
                }
                rest()
                if (reversed) ends()
            }
        }
    } }
}

/**
 * The bar down the side of a tablet, the same for a book and a notebook: its parts in [order], each
 * drawn by [part] but the [pens] and the lines. Where it is too short for all of them only the pens
 * scroll, with an arrow after them, so every tool stays in sight (see [tabletBarScroll]). [penAt] is
 * the pen in hand and [toolAt] the tool, which are never left out of sight.
 */
@Composable
private fun TabletPenBar(
    container: Modifier,
    mark: SlidingMark,
    maxLength: Dp,
    button: Dp,
    order: List<PenBarPart>,
    pens: List<@Composable () -> Unit>,
    penAt: Int,
    toolAt: PenBarPart?,
    part: @Composable (PenBarPart) -> Unit,
) {
    val scrolls = tabletBarScroll(order, button, pens.size, maxLength)
    val penEnds = remember { mutableStateOf(emptyList<Int>()) }
    val scroll = rememberScrollState()
    val one: @Composable (PenBarPart) -> Unit = { if (it == PenBarPart.RULE) PenBarDivider(vertical = true) else part(it) }
    CompositionLocalProvider(LocalBarMark provides mark, LocalBarButtonHeight provides button) {
        Column(
            container.width(BarThickness).heightIn(max = maxLength).padding(vertical = PenBarEnd),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PenBarGapBetween),
        ) {
            if (scrolls == PenBarScroll.TOOLS) {
                val from = order.indexOf(PenBarPart.PENS)
                val to = order.indexOf(PenBarPart.TEXT)
                KeepInSight(scroll, penEnds, if (toolAt != null) pens.size + order.indexOf(toolAt) - from - 1 else penAt)
                order.take(from).forEach { one(it) }
                Box(Modifier.weight(1f, fill = false).endsOnWholeCell(true, penEnds, 2.dp).verticalScroll(scroll)) {
                    BarCells(true, penEnds) {
                        pens.forEach { it() }
                        order.subList(from + 1, to + 1).forEach { one(it) }
                    }
                }
                order.drop(to + 1).forEach { one(it) }
            } else {
                KeepInSight(scroll, penEnds, penAt)
                order.forEachIndexed { index, it ->
                    when {
                        it == PenBarPart.PENS ->
                            Box(Modifier.weight(1f, fill = false).endsOnWholeCell(true, penEnds, 2.dp).verticalScroll(scroll)) {
                                BarCells(true, penEnds) { pens.forEach { it() } }
                            }
                        scrolls == PenBarScroll.PENS && order.getOrNull(index - 1) == PenBarPart.PENS -> MorePensMark(up = !scroll.canScrollForward)
                        else -> one(it)
                    }
                }
            }
        }
    }
}

/** Says that there are more pens on this side of the ones in sight. */
@Composable
private fun MorePensMark(up: Boolean) {
    val line = if (LocalEInk.current) Ink else InkTertiary
    Canvas(Modifier.size(28.dp, PenBarMore)) {
        val half = 4.35.dp.toPx()
        val tip = if (up) -half / 2 else half / 2
        val middle = Offset(center.x, center.y + tip)
        drawLine(line, Offset(center.x - half, center.y - tip), middle, 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(line, middle, Offset(center.x + half, center.y - tip), 1.5.dp.toPx(), StrokeCap.Round)
    }
}

/** The word under the button of the shapes, or of the fill picked among them. */
@Composable
private fun shapesWord(filling: Boolean): String =
    stringResource(if (filling) Res.string.reader_phone_pen_fill_short else Res.string.reader_pen_bar_shape)

/** Select and Text at the head of a phone's notebook bar, and Delete while something is picked. */
@Composable
private fun NotebookHead(tools: NotebookTools) {
    PenBarWordButton("select", stringResource(Res.string.scrap_select), tools.selecting, "scrapbook-mode-select", tools.onSelect)
    PenBarWordButton("keyboard", stringResource(Res.string.scrap_text), tools.typing, "scrapbook-mode-text", tools.onText)
    if (tools.picked) PenBarWordButton("trash", stringResource(Res.string.scrap_delete), false, "scrapbook-delete-selection", tools.onDelete)
}

/**
 * The pen bar for writing surfaces beside the page: a notebook page and the live note. It shares
 * the reader's three pens and eraser, so a pen set up once writes the same everywhere, and leaves
 * out the page's own tools (lasso, shortcuts); a notebook has the [shapes] too. Picking a pen here does not put the book's
 * page into pen mode. A second tap on the pen in hand, or on the eraser, opens its options.
 */
@Composable
fun NotePenBar(
    state: UiState,
    vertical: Boolean,
    canUndo: Boolean,
    undoAction: String,
    hasInk: Boolean,
    clearAction: String,
    modifier: Modifier = Modifier,
    panelWidth: Dp = 300.dp,
    panelMaxHeight: Dp = 520.dp,
    /** Changes with each pen touch on the page the bar writes on, which folds its open panel. */
    foldOn: Any? = null,
    /** Told which panel is open, or null once it folds. */
    onPanelChanged: ((String?) -> Unit)? = null,
    canRedo: Boolean = false,
    /** Where the page can take an undone step forward again; the bar has no redo button without it. */
    redoAction: String? = null,
    /** The bar stands at the bottom of its page, so its panel opens upwards. */
    rise: Boolean = false,
    /** A notebook's own tools, Select and Text; on a tablet its bar then has the order a book's has. */
    notebook: NotebookTools? = null,
    /** Closes the bar; a bar that is always there has no such button. */
    onClose: (() -> Unit)? = null,
    /** False while something other than the pen is in hand, so no pen is shown as the one in use. */
    penInHand: Boolean = true,
    /** Called before a pen or the eraser is taken, so the page can go back to writing. */
    onTakePen: () -> Unit = {},
    /** The side the panel opens on, away from the screen's edge the bar stands at. */
    panelFirst: Boolean = false,
    /** Laid on the bar itself, without its panel: for a caller that needs to know where the bar lies. */
    barModifier: Modifier = Modifier,
    /** The page takes shapes and fills, so the bar has their button. */
    shapes: Boolean = false,
    /** The room the bar has beside its round button, on a tablet. */
    maxLength: Dp = Dp.Infinity,
) {
    val head: (@Composable () -> Unit)? = notebook?.let { { NotebookHead(it) } }
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    var panel by remember { mutableStateOf<String?>(null) }
    // A squeeze on the Pencil asks for the same palette a second tap on the pen in hand opens.
    // The request counter is remembered on entry, so an old squeeze cannot open a fresh notebook.
    val paletteRequest = state.i("r.pen.paletteRequest")
    var handledPalette by remember { mutableIntStateOf(paletteRequest) }
    LaunchedEffect(paletteRequest) {
        if (paletteRequest != handledPalette) {
            handledPalette = paletteRequest
            panel = state.s("r.pen.paletteKind", "style")
        }
    }
    // A pen touch on the page folds the open panel, as it folds the pen bars on a book page.
    LaunchedEffect(foldOn) { panel = null }
    // Select or Text taken from the bar's head leaves no pen for an open panel to set.
    LaunchedEffect(penInHand) { if (!penInHand) panel = null }
    LaunchedEffect(panel) { onPanelChanged?.invoke(panel) }
    val tool = state.s("r.pen.tool")
    // The fill picked among the shapes, or the shapes from the fill: the panel goes along and stays open.
    LaunchedEffect(tool) {
        if (panel == "shapes" && tool == "fill") panel = "fill" else if (panel == "fill" && tool != "fill") panel = "shapes".takeIf { tool == "shapes" }
    }
    // On a phone a notebook's page has the bar a book's page has.
    val alone = state.b("r.scrap.full") || state.s("screen") != "reader"
    if (head != null && phoneReader() && (alone || !phoneOnSide())) {
        val take = { slot: Int, settings: Boolean ->
            onTakePen()
            val own = penInHand && slot == state.i("r.pen.slot") && tool == state.penPreset(slot).tool
            if (!own) dispatch("penPick:$slot")
            panel = "style".takeIf { settings || (own && panel != "style") }
        }
        val told: (String) -> Unit = { action ->
            val value = action.substringAfter(':', "")
            when (action.substringBefore(':')) {
                "penPreset" -> take(value.toInt(), false)
                "penTool" -> {
                    onTakePen()
                    val own = penInHand && tool == value
                    if (!own) dispatch("set:r.pen.tool:$value")
                    panel = value.takeIf { own && panel != value }
                }
                "penShape", "penDash" -> {
                    onTakePen()
                    val shape = action.startsWith("penShape")
                    dispatch(if (shape) "set:r.pen.shape:$value" else "set:r.pen.dash:$value")
                    dispatch("set:r.pen.tool:shapes")
                    if (shape) panel = null
                }
                "penSub" -> panel = value
                "penFold" -> panel = null
                "pendone" -> {
                    panel = null
                    onClose?.invoke()
                }
                "penPresetAdd" -> {
                    onTakePen()
                    dispatch(action)
                    panel = "style"
                }
                else -> dispatch(action)
            }
        }
        PhoneNotePenBar(
            PhonePen(state, panel, undoAction, redoAction, canUndo, canRedo, hasInk, clearAction, inHand = penInHand, tool = state.notebookTool(),
                head = head, name = "notePenBar", openPen = { take(it, true) }),
            told, modifier, barModifier,
        )
        return
    }
    // Down the side of a tablet a notebook's bar is the one a book has, with its order.
    val oneOrder = notebook != null && vertical
    val strip: @Composable () -> Unit = strip@{
        // Select and Text stay put at the bar's head while the pens scroll: on a short bar they
        // are the two tools that must never be out of sight.
        val pinnedHead: @Composable () -> Unit = {
            if (head != null) {
                head()
                PenBarDivider(vertical)
            }
        }
        // Down a screen's side there is room to keep undo and redo out of what scrolls: with five
        // pens in the bar redo lay below its edge, and nothing showed that it was there.
        val undo: @Composable () -> Unit = { PenBarButton("undo", tr("Geri al"), undoAction, disabled = !canUndo) }
        val redo: @Composable () -> Unit = {
            if (redoAction != null) PenBarButton("redo", stringResource(Res.string.reader_pen_redo), redoAction, disabled = !canRedo)
        }
        val steps: @Composable () -> Unit = {
            PenBarDivider(vertical)
            undo()
            redo()
        }
        val eraserButton: @Composable () -> Unit = {
            val eraserLabel = tr("Silgi")
            val erasing = penInHand && tool == "eraser"
            Box(
                Modifier
                    .size(LocalBarCell.current, LocalBarButtonHeight.current)
                    .barSelection(erasing, "eraser")
                    .semantics { contentDescription = eraserLabel; if (erasing) selected = true }
                    .clickable(role = Role.Button) {
                        onTakePen()
                        if (erasing) panel = if (panel == "eraser") null else "eraser"
                        else {
                            dispatch("set:r.pen.tool:eraser")
                            panel = null
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon("eraser", Modifier.settlesOnPenBar().size(26.dp), signInk(if (erasing) Paper else Ink)) }
        }
        val shapesButton: @Composable () -> Unit = {
            val filling = penInHand && tool == "fill"
            val drawing = filling || (penInHand && tool == "shapes")
            val label = stringResource(if (filling) Res.string.reader_pen_fill else Res.string.reader_pen_shapes)
            Box(
                Modifier
                    .size(LocalBarCell.current, LocalBarButtonHeight.current)
                    .barSelection(drawing, "shapes")
                    .testTag("note-pen-shapes")
                    .semantics { contentDescription = label; if (drawing) selected = true }
                    .clickable(role = Role.Button) {
                        onTakePen()
                        if (!drawing) dispatch("set:r.pen.tool:shapes")
                        val own = if (filling) "fill" else "shapes"
                        panel = if (panel == own) null else own
                    },
                contentAlignment = Alignment.Center,
            ) {
                val sign = signInk(if (drawing) Paper else Ink)
                val glyph: @Composable (Modifier) -> Unit = {
                    if (filling) Icon("fill", it, sign) else PenShapeGlyph(state.penShape(), sign, it)
                }
                if (oneOrder) NamedBarSign(shapesWord(filling), sign, Modifier.settlesOnPenBar()) { glyph(Modifier.size(NamedSign)) }
                else glyph(Modifier.settlesOnPenBar().size(26.dp))
            }
        }
        val pens: List<@Composable () -> Unit> = buildList {
            val noteSlots = state.penSlotCount()
            for (index in 0 until noteSlots) add {
                PenSlotButton(state, index, inHand = penInHand) {
                    val preset = state.penPreset(index)
                    val inHand = penInHand && index == state.i("r.pen.slot") && tool == preset.tool
                    onTakePen()
                    if (inHand) panel = if (panel == "style") null else "style"
                    else {
                        dispatch("penPick:$index")
                        panel = null
                    }
                }
            }
            if (noteSlots < PEN_SLOT_MAX) add { PenBarButton("plus", stringResource(Res.string.reader_pen_add_slot), "penPresetAdd") }
        }
        val items: @Composable () -> Unit = {
            pens.forEach { it() }
            PenBarDivider(vertical)
            eraserButton()
            if (shapes) shapesButton()
            if (!vertical) steps()
        }
        // The way out stays put at the bar's end while the rest scrolls, so a short bar never hides it.
        val closeButton: @Composable () -> Unit = {
            if (onClose != null) {
                val closeLabel = stringResource(Res.string.reader_pen_done)
                Box(
                    Modifier.size(LocalBarCell.current, LocalBarButtonHeight.current).testTag("note-pen-close").semantics { contentDescription = closeLabel }
                        .clickable(role = Role.Button) { panel = null; onClose() },
                    contentAlignment = Alignment.Center,
                ) { Icon("close", Modifier.settlesOnPenBar().size(BarItem * 26 / 48), Ink) }
            }
        }
        val close: @Composable () -> Unit = {
            if (onClose != null) PenBarDivider(vertical)
            closeButton()
        }
        val slots = state.penSlotCount()
        val slot = state.i("r.pen.slot")
        val mark = rememberSlidingMark(when {
            oneOrder && notebook?.selecting == true -> "select"
            oneOrder && notebook?.typing == true -> "textbox"
            !penInHand -> null
            tool == "eraser" -> tool
            tool == "shapes" || tool == "fill" -> "shapes"
            else -> slot.takeIf { it in 0 until slots && state.penPreset(it).tool == tool }
        })
        val container = barModifier
            .registerOverlayBounds("notePenBar")
            .penBarStretches(barEnd(state, vertical, bottom = rise))
            .clip(barShape)
            .background(Paper)
            .border(barFrame, Ink, barShape)
            .consumeBackgroundTaps()
            .testTag("note-pen-bar")
            .slidingMarkRow(mark)
        if (notebook != null && oneOrder) {
            val window = LocalWindowLayout.current
            val button = tabletBarButton(window.widthDp, window.heightDp)
            TabletPenBar(
                container, mark, maxLength, button,
                tabletBarOrder(notebook = true, buttonAbove = !rise, low = button < BarItem, picked = notebook.picked),
                pens = pens, penAt = if (penInHand && tool !in listOf("eraser", "shapes", "fill")) slot else -1,
                toolAt = when {
                    notebook.typing -> PenBarPart.TEXT
                    !penInHand -> null
                    tool == "eraser" -> PenBarPart.ERASER
                    tool == "shapes" || tool == "fill" -> PenBarPart.SHAPES
                    else -> null
                },
            ) { part ->
                when (part) {
                    PenBarPart.ERASER -> eraserButton()
                    PenBarPart.UNDO -> undo()
                    PenBarPart.REDO -> redo()
                    PenBarPart.SHAPES -> shapesButton()
                    PenBarPart.TEXT -> stringResource(Res.string.scrap_text).let {
                        PenBarButton("textbox", it, "", selected = notebook.typing, tool = "textbox", word = it, tag = "scrapbook-mode-text", onClick = notebook.onText)
                    }
                    PenBarPart.SELECT -> stringResource(Res.string.scrap_select).let {
                        PenBarButton("select", it, "", selected = notebook.selecting, tool = "select", word = it, tag = "scrapbook-mode-select", onClick = notebook.onSelect)
                    }
                    PenBarPart.DELETE -> stringResource(Res.string.scrap_delete).let {
                        PenBarButton("trash", it, "", word = it, tag = "scrapbook-delete-selection", onClick = notebook.onDelete)
                    }
                    PenBarPart.CLOSE -> closeButton()
                    else -> Unit
                }
            }
            return@strip
        }
        val cellEnds = remember { mutableStateOf(emptyList<Int>()) }
        val scroll = rememberScrollState()
        val eraserAt = slots + (if (slots < PEN_SLOT_MAX) 1 else 0) + 1
        KeepInSight(scroll, cellEnds, when {
            !penInHand -> -1
            tool == "eraser" -> eraserAt
            shapes && (tool == "shapes" || tool == "fill") -> eraserAt + 1
            else -> state.i("r.pen.slot")
        })
        // Where the bar is longer than the screen, as on a small phone held sideways, it scrolls:
        // the eraser and the way back are at its far end.
        CompositionLocalProvider(LocalBarMark provides mark) { if (vertical) {
            Column(container.width(BarThickness).padding(vertical = BarItemGap),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                pinnedHead()
                Box(Modifier.weight(1f, fill = false).endsOnWholeCell(true, cellEnds).verticalScroll(scroll)) {
                    BarCells(true, cellEnds, items)
                }
                steps()
                close()
            }
        } else {
            val cell = if (LocalWindowLayout.current.isPhoneWidth) BarCellLeast else BarItem
            CompositionLocalProvider(LocalBarCell provides cell) {
                Row(container.height(BarThickness).padding(horizontal = BarItemGap),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    pinnedHead()
                    Box(Modifier.weight(1f, fill = false).endsOnWholeCell(false, cellEnds, cellMargin(cell)).horizontalScroll(scroll)) {
                        BarCells(false, cellEnds, items)
                    }
                    close()
                }
            }
        } }
    }
    val options: @Composable () -> Unit = {
        panel?.let { kind ->
            if (kind == "shapes") {
                // The panel is the book's; what is picked in it here must not take the book's pen out.
                val pick: (String) -> Unit = { action ->
                    val value = action.substringAfter(':', "")
                    when (action.substringBefore(':')) {
                        "penShape" -> {
                            dispatch("set:r.pen.shape:$value")
                            dispatch("set:r.pen.tool:shapes")
                            panel = null
                        }
                        "penDash" -> {
                            dispatch("set:r.pen.dash:$value")
                            dispatch("set:r.pen.tool:shapes")
                        }
                        "penTool" -> {
                            dispatch("set:r.pen.tool:$value")
                            panel = null
                        }
                        else -> dispatch(action)
                    }
                }
                CompositionLocalProvider(LocalDispatch provides pick) {
                    PenPanel(state, kind, panelWidth, panelMaxHeight, hasInk, clearAction)
                }
            } else if (kind != "eraser" || tool == "eraser") {
                PenPanel(state, kind, panelWidth, panelMaxHeight, hasInk, clearAction)
            }
        }
    }
    if (vertical) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(BarEdge), verticalAlignment = if (rise) Alignment.Bottom else Alignment.Top) {
            if (panelFirst) { options(); strip() } else { strip(); options() }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(BarEdge),
            horizontalAlignment = if (panelFirst) Alignment.End else Alignment.Start) {
            if (panelFirst || rise) { options(); strip() } else { strip(); options() }
        }
    }
}

/**
 * A button at the head of a pen bar that says what it is in a word under its sign: the notebook's
 * Select and Text, which a sign alone would not name.
 */
@Composable
fun PenBarWordButton(icon: String, label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    // On a phone it stands among the tools, or in the row over them, as one of their cells.
    val shut = LocalPhoneToolCells.current
    if (shut != null) return PhoneToolCell(icon, label, Modifier.testTag(tag), selected) {
        onClick()
        shut()
    }
    val fg = if (selected) Paper else Ink
    Column(
        Modifier
            .widthIn(min = LocalBarCell.current, max = BarItem)
            .heightIn(min = BarItem)
            .barSelection(selected)
            .testTag(tag)
            .semantics(mergeDescendants = true) { if (selected) this.selected = true }
            .clickable(role = Role.Button, onClick = onClick)
            .settlesOnPenBar()
            .padding(vertical = 4.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(22.dp), fg)
        Text(label, color = fg, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** The round button a pen bar opens from, the same wherever a page can be written on. */
@Composable
fun PenRoundButton(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    /** False while the button is being dragged: the pen engine is told where it comes to rest. */
    settled: Boolean = true,
    onClick: () -> Unit,
) {
    val compact = LocalWindowLayout.current.isNarrowScreen
    val eInk = LocalEInk.current
    // Over a book, on a phone and a tablet, the button is in the book's own colour.
    val cloth = io.github.zaryob.fumiha.core.ui.LocalCloth.current
    Box(
        modifier
            .registerOverlayBounds("penButton", settled)
            .testTag("reader-pen")
            .then(if (eInk) Modifier.eInkPenButton(compact, active) else Modifier
                .padding(horizontal = if (compact) 4.dp else 14.dp, vertical = if (compact) 10.dp else 14.dp)
                .size(48.dp)
                .penButtonShadow(cloth)
                .clip(CircleShape)
                .background(cloth?.color ?: Paper)
                .penButtonRing(cloth.takeUnless { active }, if (active) 2.dp else 1.5.dp, if (cloth != null && !active) cloth.deep else Ink))
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon("pen", Modifier.size(28.dp), if (eInk) (if (active) Paper else Ink) else cloth?.words ?: Ink) }
}

/** The same button on e-ink: square, filled while the pen is in hand, and larger on a tablet in the same room. */
private fun Modifier.eInkPenButton(compact: Boolean, active: Boolean): Modifier = this
    .padding(horizontal = if (compact) 4.dp else 10.dp, vertical = 10.dp)
    .size(if (compact) 48.dp else 56.dp)
    .background(if (active) Ink else Paper)
    .border(2.dp, Ink)

/** How wide the round pen button stands on the page, its own margin included. */
val PenButtonWidth: Dp @Composable get() = if (LocalWindowLayout.current.isNarrowScreen) 56.dp else 76.dp

/** How much of the page the round pen button takes, its own margin included. */
val PenButtonHeight: Dp @Composable get() = if (LocalWindowLayout.current.isNarrowScreen) 68.dp else 76.dp

/** Both floating bars fold with the same mark, so it is never mistaken for a page arrow. */
@Suppress("UNUSED_PARAMETER")
private fun foldIcon(side: String): String = "collapse"

/** The shortcuts the reader chose that this book and this page have a use for, in their order. */
internal fun UiState.quickToolsShown(penSupported: Boolean, penSection: Boolean = false): List<Tool> {
    if (!b("r.quick")) return emptyList()
    val live = catalog != null
    val activeBookFixed = books.firstOrNull { it.id == i("r.book") }?.fixed == true
    return strings("r.qb").filter { key ->
        when (key) {
            "pen", "eraser" -> penSupported && !penSection
            else -> !live || when (key) {
                "zoomreset" -> activeBookFixed
                "fminus", "fplus" -> !activeBookFixed
                "find" -> b("r.searchSupported")
                "tts" -> b("r.ttsSupported")
                "prevch", "nextch" -> document.chapters.isNotEmpty()
                "backpos" -> b("r.canReturn")
                "refresh", "refreshpanel" -> b("r.epd")
                else -> true
            }
        }
    }.mapNotNull { id -> quickTools.firstOrNull { it.key == id } }
}

/** The shortcuts that are on now, and are drawn so. */
internal fun UiState.quickToolsOn(): Set<String> = setOfNotNull(
    "pen".takeIf { b("r.pen.on") && s("r.pen.tool") != "eraser" },
    "eraser".takeIf { b("r.pen.on") && s("r.pen.tool") == "eraser" },
    "gest".takeIf { b("r.gest") },
    "touchx".takeIf { !b("r.touch") },
    "bm".takeIf { bookmarksHere.isNotEmpty() },
)

/** What a touch on the shortcut [key] does. */
internal fun UiState.quickToolAction(key: String): String = when {
    // With the pen in hand the eraser shortcut is the pen bar's eraser: same tool, same options.
    key == "eraser" && b("r.pen.on") -> "penTool:eraser"
    catalog != null -> "quick:$key"
    else -> "zact:$key"
}

/**
 * What the shortcut [key] asks for, in the words every screen already understands. A bar that is
 * named the same on both systems does the same thing on both: a shortcut that is dead on one of
 * them is a bar that cannot be used. The page the shortcut is on is the screen's to know, so the
 * turn, the chapter and the notebook beside the book are asked for as the screen asks them.
 */
fun quickToolRequest(key: String): String = when (key) {
    "prev" -> "turn:-1"
    "next" -> "turn:1"
    "prevch" -> "ch:-1"
    "nextch" -> "ch:1"
    "notebook" -> "notebookOpen"
    "split" -> "split:text"
    // These ask the screen, which knows the book it holds; the bar's own word reaches it as it is.
    "bm", "find", "backpos", "tts" -> key
    // The rest is the reader's own, and each screen carries it in the same words.
    else -> "zact:$key"
}

/**
 * The reader's own shortcuts, in the order set on the toolbar settings screen. With the pen in
 * hand its own tools follow on the same bar, so the pen and eraser shortcuts step aside for them.
 */
@Composable
internal fun shortcutEntries(state: UiState, penSupported: Boolean, cell: Dp, penSection: Boolean): List<@Composable () -> Unit> {
    val selected = state.quickToolsOn()
    return state.quickToolsShown(penSupported, penSection).map { t ->
        @Composable {
            PenBarButton(t.icon, tr(t.label), state.quickToolAction(t.key), selected = t.key in selected, size = cell)
        }
    }
}

/**
 * The floating tool bar's buttons, in the order the reader set, drawn exactly like the pen bar:
 * same frame, same button size, same selection mark. The fold button sits at the pen button's end.
 */
@Composable
internal fun QuickToolStrip(
    state: UiState,
    penSupported: Boolean,
    vertical: Boolean,
    scale: Float,
    maxLength: Dp,
    reversed: Boolean,
    side: String,
) {
    val cell = (BarItem * scale).coerceAtLeast(48.dp)
    // No fold button: the pen button beside the bar, or a tap on the page, puts it away.
    val entries: List<@Composable () -> Unit> = shortcutEntries(state, penSupported, cell, penSection = false)
    val container = Modifier
        .registerOverlayBounds("quickBar")
        .clip(barShape)
        .background(Paper)
        .border(barFrame, Ink, barShape)
        .consumeBackgroundTaps()
        .testTag("reader-quick-bar")
    val items: @Composable () -> Unit = { (if (reversed) entries.asReversed() else entries).forEach { it() } }
    if (vertical) {
        Column(
            container.width(BarThickness * scale).heightIn(max = maxLength).verticalScroll(barScroll(reversed))
                .padding(vertical = BarItemGap * scale),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) { items() }
    } else {
        Row(
            container.height(BarThickness * scale).widthIn(max = maxLength).horizontalScroll(barScroll(reversed))
                .padding(horizontal = BarItemGap * scale),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { items() }
    }
}

/**
 * A bar longer than its edge scrolls; it opens at the pen button's end, where the fold button
 * sits, so the button that closes it is always in reach.
 */
@Composable
private fun barScroll(foldAtEnd: Boolean): androidx.compose.foundation.ScrollState {
    val scroll = rememberScrollState()
    if (foldAtEnd) androidx.compose.runtime.LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    return scroll
}

@Composable
private fun PenBarDivider(vertical: Boolean) {
    // On e-ink the line goes from one side of the bar to the other, as between any two cells.
    if (LocalEInk.current) return Box((if (vertical) Modifier.padding(vertical = 3.dp).size(BarItem, 1.dp) else Modifier.padding(horizontal = 3.dp).size(1.dp, BarItem)).background(Ink))
    if (vertical) Box(Modifier.padding(vertical = 3.dp).width(28.dp).height(1.dp).background(InkTertiary))
    else Box(Modifier.padding(horizontal = 3.dp).width(1.dp).height(28.dp).background(InkTertiary))
}

/** What is in hand on a bar is black with its mark in white: the one difference no panel can blur. */
@Composable
private fun Modifier.barSelection(selected: Boolean): Modifier = this
    .clip(barItemShape)
    .background(if (selected) Ink else Color.Transparent)

/** The same for the button [tool] of a pen bar, where the black slides on to what is taken next. */
@Composable
private fun Modifier.barSelection(selected: Boolean, tool: Any): Modifier {
    val mark = LocalBarMark.current
    if (mark == null || !LocalMotion.current) return barSelection(selected)
    return slidingMark(mark, tool, selected) { drawRoundRect(Ink, cornerRadius = CornerRadius((18.dp - BarItemGap).toPx())) }.clip(BarItemShape)
}

/** The black of the pen bar's buttons, on its way from one to another. */
private val LocalBarMark = compositionLocalOf<SlidingMark?> { null }

/** The colour of a button's sign, which turns while the black comes and goes under it, so that it is never lost on its own ground. */
@Composable
private fun signInk(ink: Color): Color =
    if (LocalBarMark.current == null || !LocalMotion.current) ink else animateColorAsState(ink, motionSpec(Motion.SHORT, Motion.Standard)).value

/** The end of a tablet's pen bar that is at the round button; a bar across the page has it on the button's side. */
private fun barEnd(state: UiState, vertical: Boolean, bottom: Boolean): PenBarSide = when {
    vertical -> if (bottom) PenBarSide.BOTTOM else PenBarSide.TOP
    else -> if (state.fabSide() == "right") PenBarSide.RIGHT else PenBarSide.LEFT
}

/**
 * In a settings panel a choice keeps its own colours, so it is framed heavily instead. On a colour
 * tablet it lies on pale cloth over a line, as what is chosen does there; an e-ink tablet gives it
 * the app's e-ink cell, with the line under its foot.
 */
@Composable
private fun Modifier.penSelection(selected: Boolean, shape: RoundedCornerShape = ControlShape): Modifier = when {
    penPanelsCells() -> eInkCell(chosen = selected)
    penPanelsRaised() -> clip(shape).then(if (selected) Modifier.chosenCloth(Accent) else Modifier)
    else -> clip(shape).border(if (selected) 2.5.dp else 0.dp, if (selected) Ink else Color.Transparent, shape)
}

@Composable
private fun PenBarButton(
    icon: String,
    label: String,
    action: String,
    selected: Boolean = false,
    disabled: Boolean = false,
    badge: String? = null,
    size: Dp = BarItem,
    length: Dp = if (size == BarItem) LocalBarCell.current else size,
    modeLabel: String? = null,
    /** What the button takes in hand, for the black that slides to it. */
    tool: String? = null,
    /** The word under the sign, for a tool that the sign alone does not name. */
    word: String? = null,
    tag: String? = null,
    /** What a touch does, where it is not the [action]. */
    onClick: (() -> Unit)? = null,
    glyph: (@Composable () -> Unit)? = null,
) {
    val fg = (if (disabled) DisabledInk else if (selected) Paper else Ink).let { if (tool == null) it else signInk(it) }
    Box(
        Modifier
            .size(length, if (size == BarItem) LocalBarButtonHeight.current else size)
            .then(if (tool == null) Modifier.barSelection(selected && !disabled) else Modifier.barSelection(selected && !disabled, tool))
            .semantics {
                contentDescription = label
                if (selected) this.selected = true
                if (modeLabel != null) stateDescription = modeLabel
            }
            .then(if (tag == null) Modifier else Modifier.testTag(tag))
            .then(if (onClick != null) Modifier.clickable(enabled = !disabled, role = Role.Button, onClick = onClick) else Modifier.action(action, enabled = !disabled, role = Role.Button))
            .settlesOnPenBar(),
        contentAlignment = Alignment.Center,
    ) {
        if (word != null) NamedBarSign(word, fg) { if (glyph != null) glyph() else Icon(icon, Modifier.size(NamedSign), fg) }
        else if (glyph != null) glyph() else Icon(icon, Modifier.size(size * 26 / 48), fg)
        if (badge != null) Icon(badge, Modifier.align(Alignment.TopEnd).padding(3.dp).size(14.dp), fg)
    }
}

/** How large a sign is that has its word under it. */
private val NamedSign = 22.dp

/** A sign with its [word] under it. The button itself says what it is, so the word is not read out again. */
@Composable
private fun NamedBarSign(word: String, colour: Color, modifier: Modifier = Modifier, sign: @Composable () -> Unit) {
    val apart = if (LocalBarButtonHeight.current < BarItem) 0.dp else 2.dp
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(apart)) {
        sign()
        Text(word, Modifier.clearAndSetSemantics {}, color = colour, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

internal fun UiState.displayInk(hex: String): Color = if (color || hex in NeutralInk) swatch(hex) else Ink

@Composable
internal fun penTipLabel(tip: String): String = when (tip) {
    "brush" -> tr("Fırça")
    "ballpoint" -> stringResource(Res.string.reader_pen_ballpoint)
    "pencil" -> stringResource(Res.string.reader_pen_pencil)
    "marker" -> stringResource(Res.string.reader_marker_pen)
    "charcoal" -> stringResource(Res.string.reader_charcoal_pen)
    "calligraphy" -> stringResource(Res.string.reader_pen_calligraphy)
    "calligraphyLeft" -> stringResource(Res.string.reader_pen_calligraphy_left)
    else -> stringResource(Res.string.reader_pen_fountain)
}

private fun penToolIcon(tool: String): String = when (tool) {
    "eraser" -> "eraser"
    "fill" -> "fill"
    "lasso" -> "lasso"
    "underline", "strike" -> "highlighter"
    else -> penTipIcon(tool)
}

internal fun penTipIcon(tip: String): String = when (tip) {
    "brush" -> "tipBrush"
    "ballpoint" -> "tipBallpoint"
    "pencil" -> "tipPencil"
    "marker" -> "tipMarker"
    "charcoal" -> "tipCharcoal"
    "calligraphy" -> "tipCalligraphy"
    "calligraphyLeft" -> "tipCalligraphyLeft"
    else -> "tipPen"
}

@Composable
private fun PenSlotButton(state: UiState, index: Int, inHand: Boolean = true, onPick: (() -> Unit)? = null) {
    val preset = state.penPreset(index)
    val selected = inHand && index == state.i("r.pen.slot") && state.s("r.pen.tool") == preset.tool
    val label = stringResource(Res.string.reader_pen_preset, index + 1)
    val detail = stringResource(Res.string.reader_pen_slot_state, penTipLabel(preset.tool), preset.width)
    val lineColor = penMarkColour(preset.tool, preset.color, state.displayInk(preset.color))
    val low = LocalBarButtonHeight.current < BarItem
    Column(
        Modifier
            .width(LocalBarCell.current)
            .heightIn(min = LocalBarButtonHeight.current)
            .barSelection(selected, index)
            .semantics {
                contentDescription = label
                stateDescription = detail
                if (selected) this.selected = true
            }
            .then(if (onPick != null) Modifier.clickable(role = Role.Button, onClick = onPick) else Modifier.action("penPreset:$index", role = Role.Button))
            .settlesOnPenBar()
            .padding(vertical = if (low) 1.dp else 3.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val fg = signInk(if (selected) Paper else Ink)
        Text("${preset.width}", color = fg, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Icon(penTipIcon(preset.tool), Modifier.size(if (low) 21.dp else 24.dp), fg)
        // Invert dark ink on the selected tile and outline pale ink on paper.
        val strokeColor = signInk(if (selected && lineColor.luminance() < 0.045f) Paper else lineColor)
        val outlineWhite = !selected && lineColor.luminance() > 0.82f
        Canvas(Modifier.padding(top = 1.dp).size(width = 34.dp, height = 9.dp)) {
            val outlinePx = if (outlineWhite) 1.5.dp.toPx() else 0f
            val maxStroke = (size.height - outlinePx).coerceAtLeast(1.5.dp.toPx())
            val stroke = penShownWidth(preset.tool, preset.width.toFloat()).dp.toPx().coerceIn(1.5.dp.toPx(), maxStroke)
            val inset = (stroke + outlinePx) / 2f
            val start = Offset(inset, size.height / 2f)
            val end = Offset(size.width - inset, size.height / 2f)
            if (outlineWhite) {
                drawLine(InkTertiary, start, end, strokeWidth = stroke + outlinePx, cap = StrokeCap.Round)
            }
            drawLine(strokeColor, start, end, strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun PenPanel(
    state: UiState,
    kind: String,
    width: Dp,
    maxHeight: Dp,
    hasInk: Boolean,
    clearAction: String,
    dock: String = state.penDock(),
    maxWidth: Dp = width,
) {
    // Only split into two side-by-side columns when horizontal space actually accommodates them.
    val twoColumns = (kind == "style" || kind == "shapes") && maxHeight < PEN_STYLE_HEIGHT && maxWidth >= 420.dp
    // A colour tablet raises the panel over the page by a shadow, an e-ink tablet frames it square in
    // ink as the app draws a button that stands alone, and everything else frames it in ink as it was.
    val ground = when {
        penPanelsCells() -> Modifier.eInkAlone()
        penPanelsRaised() -> Modifier.softRaise(PanelShape).clip(PanelShape).background(Paper)
        else -> Modifier.clip(PanelShape).background(Paper).border(1.5.dp, Ink, PanelShape)
    }
    Column(
        Modifier
            .registerOverlayBounds("penPanel")
            .width(if (twoColumns) (width * 1.9f).coerceAtMost(maxWidth) else width)
            .heightIn(max = maxHeight)
            .then(ground)
            .consumeBackgroundTaps()
            .verticalScroll(rememberScrollState())
            .padding(penPanelInset(kind, tabletLayout()))
            .testTag("reader-pen-panel-$kind"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (kind) {
            "style" -> PenStylePanel(state, twoColumns)
            "eraser" -> PenEraserPanel(state, hasInk, clearAction)
            "shapes" -> PenShapesPanel(state, twoColumns)
            "fill" -> PenFillPanel(state)
            "lasso" -> PenLassoPanel(state)
            "dock" -> PenDockPanel(dock)
            else -> PenMorePanel(state)
        }
    }
}

/**
 * What can be done with a lasso drawn on the page: it goes to the notebook, and the handwriting in
 * it is written once more or taken away. Until one is drawn there is only the note to begin and
 * the way back; the choices are the phone's row's, in the same words.
 */
@Composable
private fun PenLassoPanel(state: UiState) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    PanelTitle(stringResource(Res.string.reader_pen_lasso))
    if (state.lassoLoop().isEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(stringResource(Res.string.reader_pen_lasso_capture), "lassoNote", primary = true, horizontalPadding = 10.dp, inkOnTablet = true)
            T(tr("Vazgeç"), "lassoCancel", horizontalPadding = 10.dp)
        }
        return
    }
    // The strokes are looked up again when touched: the page may have been written on or erased since.
    val holdsInk = remember(state.value(LASSO_PATH), state.list(inkPath(state.i("r.book"), state.inkSheet())), state.list(CARRIED_INK_PATH)) {
        lassoCopyAction(state.lassoCaught(pageTextHangs)) != null
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelButton(stringResource(Res.string.reader_sel_to_notebook), filled = true, tag = "reader-lasso-note",
            modifier = Modifier.weight(1f)) { dispatch(state.lassoNoteAction()) }
        PanelButton(stringResource(Res.string.tools_copy_selection), filled = false, tag = "reader-lasso-copy",
            enabled = holdsInk, modifier = Modifier.weight(1f)) {
            lassoCopyAction(state.lassoCaught(pageTextHangs))?.let(dispatch)
            dispatch("lassoDrop")
        }
        PanelButton(stringResource(Res.string.scrap_delete), filled = false, tag = "reader-lasso-delete",
            enabled = holdsInk, modifier = Modifier.weight(1f)) {
            lassoEraseActions(state.lassoCaught(pageTextHangs)).forEach(dispatch)
            dispatch("lassoDrop")
        }
    }
    T(tr("Vazgeç"), "lassoCancel", horizontalPadding = 10.dp)
}

@Composable
private fun PanelTitle(text: String) {
    Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun PanelLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun PanelRule() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (penPanelsRaised()) SliderLine else Ink))
}

@Composable
private fun PenStylePanel(state: UiState, twoColumns: Boolean) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val slot = state.i("r.pen.slot")
    val tool = state.s("r.pen.tool")
    val committed = state.i("r.pen.w", 3).coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
    // The dragged value lives here until the gesture ends; only the panel redraws while it moves.
    var draft by remember(slot) { mutableStateOf<Int?>(null) }
    val shown = draft ?: committed

    // What the pen writes like stands first and changes under the hand; what it is made of follows.
    val hex = state.s("r.pen.color", "#1E1D1B")
    PenSampleStroke(tool, shown, penMarkColour(tool, hex, state.displayInk(hex)))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${penTipLabel(tool)}, $shown", Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (state.penSlotCount() > PEN_SLOT_MIN) {
            T(tr("Sil"), "penPresetRemove:$slot", horizontalPadding = 10.dp, outlined = false)
        }
    }
    PanelRule()
    val tips: @Composable () -> Unit = { PenTips(tool) }
    val width: @Composable () -> Unit = {
        PenWidthSlider(
            committed = committed,
            shown = shown,
            onPreview = { draft = it },
            onCommit = { dispatch("set:r.pen.w:$it") },
        )
    }
    if (twoColumns) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { tips(); width() }
        Column(Modifier.weight(1f)) { PenColorRow(state) }
    } else {
        tips()
        width()
        PanelRule()
        PenColorRow(state)
    }
}

/** The pen's tips, and under the fountain pen its nibs. */
@Composable
private fun PenTips(tool: String) {
    // A name is never broken inside a word. Where three tips to a row leave too little room for
    // the longest word, as on a phone, the tips stand two to a row; their names are written a
    // little smaller, down to nine points, only as far as that still needs.
    val tips = listOf("pen", "brush", "ballpoint", "pencil", "marker", "charcoal")
    val cells = penPanelsCells()
    val words = (tips + fountainPenNibs).flatMap { penTipLabel(it).split(' ') }
    var room by remember { mutableIntStateOf(0) }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val (perRow, labelSize) = remember(words, room) {
        if (room <= 0) return@remember 3 to 12
        fun fits(columns: Int, size: Int): Boolean {
            val cell = (room - with(density) { ((columns - 1) * 6 + columns * 8).dp.toPx() }) / columns
            return words.all { word ->
                measurer.measure(word, TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold), maxLines = 1).size.width <= cell
            }
        }
        listOf(3, 2, 1).firstNotNullOfOrNull { columns -> (12 downTo 9).firstOrNull { fits(columns, it) }?.let { columns to it } }
            ?: (1 to 9)
    }
    Column(Modifier.fillMaxWidth().onSizeChanged { room = it.width }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tips.chunked(perRow).forEach { rowTips ->
            // An e-ink tablet parts the tips of a row with lines, the row framed square in ink.
            Row(
                Modifier.fillMaxWidth().then(if (cells) Modifier.height(IntrinsicSize.Min).eInkCells() else Modifier),
                horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 6.dp),
            ) {
                rowTips.forEach { tip ->
                    val label = penTipLabel(tip)
                    // The calligraphy nibs are the fountain pen's, picked below it.
                    val active = tool == tip || (tip == "pen" && tool in fountainPenNibs)
                    Column(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            // A name on two lines makes its row taller, and the line under the chosen tip goes down with it.
                            .then(if (cells) Modifier.fillMaxHeight() else Modifier)
                            .penSelection(active)
                            .semantics {
                                contentDescription = label
                                if (active) selected = true
                            }
                            .action("penPresetTip:$tip", role = Role.Button)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Icon(penTipIcon(tip), Modifier.size(22.dp), Ink)
                        Text(label, color = Ink, fontSize = labelSize.sp, lineHeight = (labelSize + 1).sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                // A short last row keeps its tips the width of the others.
                repeat(perRow - rowTips.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (tool in fountainPenNibs) {
        // The fountain pen's nibs, as on the device's own pen bar: round, or square for calligraphy.
        PanelLabel(stringResource(Res.string.reader_pen_nib))
        fountainPenNibs.chunked(perRow).forEach { rowNibs ->
        Row(
            Modifier.fillMaxWidth().then(if (cells) Modifier.eInkCells() else Modifier),
            horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 6.dp),
        ) {
            rowNibs.forEach { nib ->
                val label = penTipLabel(nib)
                val active = tool == nib
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .penSelection(active)
                        .semantics {
                            contentDescription = label
                            if (active) selected = true
                        }
                        .action("penPresetTip:$nib", role = Role.Button)
                        .testTag("pen-nib-$nib")
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Icon(penTipIcon(nib), Modifier.size(22.dp), Ink)
                    Text(label, color = Ink, fontSize = labelSize.sp, lineHeight = (labelSize + 1).sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            repeat(perRow - rowNibs.size) { Spacer(Modifier.weight(1f)) }
        }
        }
    }
}

/**
 * One tapered rail with a round thumb. The whole 48 dp tall rail is the target: a tap jumps to
 * that point, and a drag stays with the slider until the pointer lifts, even outside the rail.
 * [onPreview] follows the finger or pen, [onCommit] fires once on release, and a cancelled
 * gesture drops the preview so the last saved value shows again.
 */
@Composable
internal fun PenWidthSlider(
    committed: Int, shown: Int, onPreview: (Int?) -> Unit, onCommit: (Int) -> Unit, modifier: Modifier = Modifier,
    /** A phone's sliders are an even line filled up to the knob; null draws the tapered rail. */
    flat: Color? = null,
) {
    val label = tr("Kalınlık")
    val valueText = stringResource(Res.string.reader_pen_width_value, shown)
    val saved by rememberUpdatedState(committed)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    var focused by remember { mutableStateOf(false) }
    val thumbRadius = SliderThumbRadius
    fun step(delta: Int): Boolean {
        val next = (saved + delta).coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
        if (next != saved) commit(next)
        return true
    }
    val rest = io.github.zaryob.fumiha.core.ui.Hairline
    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("reader-pen-width")
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(
                    shown.toFloat(), PEN_WIDTH_MIN.toFloat()..PEN_WIDTH_MAX.toFloat(), PEN_WIDTH_MAX - PEN_WIDTH_MIN - 1,
                )
                setProgress { target ->
                    val next = target.roundToInt().coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
                    if (next != saved) commit(next)
                    true
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight, Key.DirectionUp, Key.Plus, Key.Equals -> step(1)
                    Key.DirectionLeft, Key.DirectionDown, Key.Minus -> step(-1)
                    Key.MoveHome -> step(PEN_WIDTH_MIN - saved)
                    Key.MoveEnd -> step(PEN_WIDTH_MAX - saved)
                    else -> false
                }
            }
            .focusable()
            .pointerInput(Unit) {
                val inset = thumbRadius.toPx()
                fun valueAt(x: Float) = penWidthAtFraction((x - inset) / (size.width - inset * 2f))
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var value = valueAt(down.position.x)
                    var finished = false
                    try {
                        preview(value)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // A cancelled gesture arrives as an already-consumed lift.
                                finished = !change.isConsumed
                                break
                            }
                            value = valueAt(change.position.x)
                            preview(value)
                            change.consume()
                        }
                        if (finished && value != saved) commit(value)
                    } finally {
                        preview(null)
                    }
                }
            },
    ) {
        val radius = thumbRadius.toPx()
        val centerY = size.height / 2f
        val start = radius
        val end = size.width - radius
        if (flat != null) {
            val knob = Offset(start + penWidthFraction(shown) * (end - start), centerY)
            val line = 6.dp.toPx()
            drawRect(rest, Offset(start, centerY - line / 2), Size(end - start, line))
            drawRect(flat, Offset(start, centerY - line / 2), Size(knob.x - start, line))
            if (castsShadow) drawCircle(Color(0x3315171C), 13.dp.toPx(), knob + Offset(0f, 1.5.dp.toPx()))
            drawCircle(flat, 12.dp.toPx(), knob)
            drawCircle(Color.White, 5.5.dp.toPx(), knob)
            if (focused) drawCircle(Ink, 16.dp.toPx(), knob, style = Stroke(2.dp.toPx()))
            return@Canvas
        }
        val thin = 1.dp.toPx()
        val thick = 7.dp.toPx()
        val rail = Path().apply {
            moveTo(start, centerY - thin)
            lineTo(end, centerY - thick)
            arcTo(Rect(end - thick, centerY - thick, end + thick, centerY + thick), -90f, 180f, false)
            lineTo(start, centerY + thin)
            close()
        }
        drawPath(rail, Ink)
        val thumb = Offset(start + penWidthFraction(shown) * (end - start), centerY)
        drawSliderThumb(thumb, radius)
        if (focused) drawCircle(Ink, radius + 4.dp.toPx(), thumb, style = Stroke(2.dp.toPx()))
    }
}

/** The colours a pen can write in: the palette, or on a screen without colour its greys. */
internal fun penColours(state: UiState): List<Pair<String, String>> = if (state.color) penPalette16 else listOf(
    "#1E1D1B" to "Siyah", "#555555" to "Koyu gri", "#8C867C" to "Gri", "#F2EFE9" to "Beyaz",
)

@Composable
private fun PenColorRow(state: UiState) {
    val colors = penColours(state)
    val active = state.s("r.pen.color", "#1E1D1B")
    val raised = penPanelsRaised()
    val cells = penPanelsCells()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.chunked(4).forEach { rowColors ->
            Row(
                Modifier.fillMaxWidth().then(if (cells) Modifier.eInkCells() else Modifier),
                horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 2.dp),
            ) {
                rowColors.forEach { (hex, name) ->
                    val selected = active.equals(hex, ignoreCase = true) ||
                        (hex == "#1E1D1B" && active == "#000") || (hex == "#8C867C" && active == "#777")
                    val label = "${tr(name)} $hex"
                    val fill = swatch(hex)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            // On a colour tablet the chosen colour lies on the cloth, which goes to the
                            // cell's corners; on an e-ink tablet the cell says it with the line at its foot.
                            .then(
                                when {
                                    cells -> Modifier.eInkCell(chosen = selected)
                                    !raised -> Modifier.clip(ControlShape)
                                    selected -> Modifier.chosenCloth(Accent)
                                    else -> Modifier
                                }
                            )
                            .semantics {
                                contentDescription = label
                                if (selected) this.selected = true
                            }
                            .action("set:r.pen.color:$hex", role = Role.Button),
                        contentAlignment = Alignment.Center,
                    ) {
                        // The ring and check mark the choice without relying on hue.
                        if (selected && !raised && !cells) Box(Modifier.size(42.dp).border(2.5.dp, Ink, CircleShape))
                        Box(Modifier.size(32.dp).clip(CircleShape).background(fill).then(if (raised) Modifier else Modifier.border(1.dp, Ink, CircleShape)))
                        if (selected) Icon("done", Modifier.size(16.dp), if (fill.luminance() > 0.45f) Ink else Paper)
                    }
                }
                repeat(4 - rowColors.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // Said in words too: on a colour panel neighbouring cloths of ink look alike.
        colors.firstOrNull { (hex, _) ->
            active.equals(hex, ignoreCase = true) || (hex == "#1E1D1B" && active == "#000") || (hex == "#8C867C" && active == "#777")
        }?.let { (_, name) -> Text(tr(name), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
internal fun PenSampleStroke(tool: String, width: Int, color: Color, modifier: Modifier = Modifier.height(60.dp)) {
    val label = stringResource(Res.string.reader_pen_sample)
    val marker = inkMultipliesOntoPage(tool)
    // Without a device pen engine the sample is drawn as the app draws the pen on the page.
    val software = usesSoftwareSampleStroke(tool)
    Box(modifier.fillMaxWidth().semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        // A marker is judged by the words under it; a pen by its own line.
        if (marker) Text(label, color = Ink, fontFamily = FontFamily.Serif, fontSize = 20.sp)
        Canvas(Modifier.matchParentSize()) {
            val stroke = penShownWidth(tool, width.toFloat()).dp.toPx().coerceAtMost(size.height * 0.6f)
            val y = size.height / 2f
            val bend = if (marker) 1.dp.toPx() else 18.dp.toPx()
            val edge = 12.dp.toPx() + stroke / 2f
            val line = Path().apply {
                moveTo(edge, y)
                cubicTo(size.width * 0.35f, y - bend, size.width * 0.65f, y + bend, size.width - edge, y)
            }
            if (software) {
                // The same bend, as the points a pen would report along it.
                val count = 48
                val stride = 5
                val packed = FloatArray(count * stride)
                for (i in 0 until count) {
                    val t = i / (count - 1f)
                    val u = 1f - t
                    val x0 = edge; val x1 = size.width * 0.35f; val x2 = size.width * 0.65f; val x3 = size.width - edge
                    val y1 = y - bend; val y2 = y + bend
                    packed[i * stride] = u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3
                    packed[i * stride + 1] = u * u * u * y + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y
                    packed[i * stride + 2] = -1f
                    packed[i * stride + 3] = Float.NaN
                    packed[i * stride + 4] = Float.NaN
                }
                if (drawSoftwareSampleStroke(tool, packed, stroke, color)) return@Canvas
            }
            drawPath(
                line,
                color.copy(alpha = inkStrokeOpacity(tool, width.toFloat())),
                style = Stroke(stroke, cap = StrokeCap.Round),
                blendMode = if (marker) BlendMode.Multiply else BlendMode.SrcOver,
            )
        }
    }
}

/** The height the pen's settings need one under another; below it they stand in two columns. */
private val PEN_STYLE_HEIGHT = 640.dp

@Composable
private fun PenRow(
    icon: String,
    label: String,
    modifier: Modifier = Modifier,
    framed: Boolean = false,
    selected: Boolean = false,
    disabled: Boolean = false,
    state: String? = null,
    trailing: String? = null,
    switch: Boolean = false,
    /** Whether no row of its kind follows; the line under the last one would only double the rule after it. */
    last: Boolean = true,
) {
    val fg = if (disabled) DisabledInk else Ink
    val chosen = selected && !switch
    val cells = penPanelsCells()
    // On a colour tablet the chosen row lies on the cloth and has no frame; the others keep their
    // thin one. An e-ink tablet draws it as a row of the app's list, a line under each.
    val ground = when {
        cells -> Modifier.eInkListRow(chosen, last)
        penPanelsRaised() -> if (chosen) {
            Modifier.chosenCloth(Accent)
        } else {
            Modifier.border(if (framed) 0.75.dp else 0.dp, if (framed) InkTertiary else Color.Transparent, ControlShape)
        }
        else -> Modifier
            .background(if (chosen) PaperDeep else Color.Transparent)
            .border(
                if (framed && selected) 2.5.dp else if (framed) 0.75.dp else 0.dp,
                if (framed && selected) Ink else if (framed) InkTertiary else Color.Transparent,
                ControlShape,
            )
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (cells) Modifier else Modifier.clip(ControlShape))
            .then(ground)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, Modifier.size(24.dp), fg)
        io.github.zaryob.fumiha.core.ui.WholeWords(
            label, Modifier.weight(1f), fontSize = 16, color = fg,
            fontWeight = if (cells && chosen) FontWeight.Bold else FontWeight.Medium,
        )
        if (state != null) Text(state, color = InkSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (switch) SwitchMark(selected)
        if (trailing != null) Icon(trailing, Modifier.size(20.dp), fg)
    }
}

/** On is a black track with its knob at the end; off is an empty track with the knob at the start. */
@Composable
private fun SwitchMark(on: Boolean) {
    // An e-ink tablet takes the app's square switch.
    if (penPanelsCells()) return EInkSwitch(on)
    if (penPanelsRaised()) {
        // On a colour tablet: the book's colour when on, and off a white track raised a little with the knob in that colour.
        val accent = Accent
        val track = if (on) Modifier.background(accent, PillShape) else Modifier.softRaise(PillShape).background(Paper, PillShape)
        Canvas(Modifier.size(width = 46.dp, height = 26.dp).then(track)) {
            val middle = size.height / 2
            drawCircle(if (on) Paper else accent, middle - 5.dp.toPx(), Offset(if (on) size.width - middle else middle, middle))
        }
        return
    }
    Canvas(Modifier.size(width = 46.dp, height = 26.dp)) {
        val line = 2.dp.toPx()
        val corner = CornerRadius(size.height / 2)
        if (on) drawRoundRect(Ink, cornerRadius = corner)
        else drawRoundRect(Ink, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), corner, style = Stroke(line))
        val middle = size.height / 2
        drawCircle(if (on) Paper else Ink, middle - 5.dp.toPx(), Offset(if (on) size.width - middle else middle, middle))
    }
}

private fun Modifier.choice(selected: Boolean): Modifier = semantics { if (selected) this.selected = true }

@Composable
private fun PenEraserPanel(state: UiState, hasInk: Boolean, clearAction: String) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val mode = penEraseMode(state.s("r.pen.erase"))
    var confirming by remember { mutableStateOf(false) }
    PanelTitle(tr("Silgi"))
    PenRow("eraser", tr("Çizgiyi sil"), Modifier.choice(mode == "stroke").action("set:r.pen.erase:stroke"),
        framed = true, selected = mode == "stroke", trailing = "done".takeIf { mode == "stroke" }, last = false)
    PenRow("eraser", tr("Değdiği yeri sil"), Modifier.choice(mode == "partial").action("set:r.pen.erase:partial"),
        framed = true, selected = mode == "partial", trailing = "done".takeIf { mode == "partial" }, last = false)
    PenRow("lasso", tr("Alanı sil"), Modifier.choice(mode == "area").action("set:r.pen.erase:area"),
        framed = true, selected = mode == "area", trailing = "done".takeIf { mode == "area" })
    PanelRule()
    if (confirming && hasInk) {
        Text(stringResource(Res.string.reader_pen_clear_question), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (state.catalog != null) {
            Text(stringResource(Res.string.reader_pen_clear_undo_hint), color = InkSecondary, fontSize = 13.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton(tr("Vazgeç"), filled = false, tag = "reader-pen-clear-cancel") { confirming = false }
            PanelButton(stringResource(Res.string.reader_pen_clear_confirm), filled = true, tag = "reader-pen-clear-confirm") {
                confirming = false
                dispatch(clearAction)
            }
        }
    } else {
        PenRow(
            "trash", stringResource(Res.string.reader_pen_clear),
            Modifier.testTag("reader-pen-clear").clickable(enabled = hasInk, role = Role.Button) { confirming = true },
            disabled = !hasInk,
        )
    }
}

@Composable
private fun PanelButton(
    label: String,
    filled: Boolean,
    tag: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = if (LocalEInk.current) androidx.compose.ui.graphics.RectangleShape else ControlShape
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (filled && enabled) Ink else Color.Transparent)
            .border(1.dp, if (!enabled) DisabledInk else if (filled) Ink else InkTertiary, shape)
            .eInkAlone(main = filled)
            .testTag(tag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (!enabled) DisabledInk else if (filled) Paper else Ink, fontSize = 15.sp, fontWeight = buttonWeight(FontWeight.SemiBold))
    }
}

/** The shape as it is drawn: the same picture in the list and, once picked, on the bar. */
@Composable
internal fun PenShapeGlyph(shape: String, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val pad = 3.dp.toPx()
        // The glyph is the shape itself, built the same way as the stroke, in a box the glyph's size.
        val from = if (shape == "line" || shape == "wave" || shape == "arrow") pad to size.height - pad else pad to pad
        val to = if (shape == "line" || shape == "wave" || shape == "arrow") size.width - pad to pad else size.width - pad to size.height - pad
        val points = buildShapeStrokePoints(shape, from, to)
        val path = Path().apply {
            points.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x, y) else lineTo(x, y) }
        }
        drawPath(path, color, style = stroke)
    }
}

/** A line style as it looks: a short run of the line drawn in it. */
@Composable
internal fun LineStyleGlyph(style: String, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val width = 2.dp.toPx()
        val y = size.height / 2f
        drawLine(color, Offset(2.dp.toPx(), y), Offset(size.width - 2.dp.toPx(), y), strokeWidth = width, cap = StrokeCap.Round,
            pathEffect = shapeDashIntervals(style, width)?.let { PathEffect.dashPathEffect(it) })
    }
}

@Composable
internal fun penShapeLabel(shape: String): String = stringResource(when (shape) {
    "wave" -> Res.string.reader_pen_shape_wave
    "arrow" -> Res.string.reader_pen_shape_arrow
    "triangle" -> Res.string.reader_pen_shape_triangle
    "circle" -> Res.string.reader_pen_shape_circle
    "rect" -> Res.string.reader_pen_shape_rect
    "trapezoid" -> Res.string.reader_pen_shape_trapezoid
    "pentagon" -> Res.string.reader_pen_shape_pentagon
    "hexagon" -> Res.string.reader_pen_shape_hexagon
    else -> Res.string.reader_pen_shape_line
})

@Composable
internal fun lineStyleLabel(style: String): String = stringResource(when (style) {
    "dot" -> Res.string.reader_pen_line_dot
    "dash" -> Res.string.reader_pen_line_dash
    "longdash" -> Res.string.reader_pen_line_longdash
    "dashdot" -> Res.string.reader_pen_line_dashdot
    "dashdotdot" -> Res.string.reader_pen_line_dashdotdot
    "longshort" -> Res.string.reader_pen_line_longshort
    else -> Res.string.reader_pen_line_solid
})

/** The shapes, their line styles, colour and thickness, as on the device's own shape picker. */
@Composable
private fun PenShapesPanel(state: UiState, twoColumns: Boolean) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val activeShape = state.penShape()
    val activeDash = state.penDash()
    val lineColor = state.displayInk(state.s("r.pen.color", "#1E1D1B"))
    val committed = state.i("r.pen.w", 3).coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
    var draft by remember { mutableStateOf<Int?>(null) }
    val shown = draft ?: committed
    PanelTitle(stringResource(Res.string.reader_pen_shapes))
    val shapes: @Composable () -> Unit = {
        val cells = penPanelsCells()
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            penShapes.chunked(5).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().then(if (cells) Modifier.eInkCells() else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 6.dp),
                ) {
                    row.forEach { key ->
                        val active = activeShape == key
                        val label = penShapeLabel(key)
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .penSelection(active)
                                .semantics { contentDescription = label }
                                .choice(active)
                                .action("penShape:$key", role = Role.Button),
                            contentAlignment = Alignment.Center,
                        ) {
                            PenShapeGlyph(key, lineColor, Modifier.size(30.dp))
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        PanelRule()
        PenRow(
            "fill",
            stringResource(Res.string.reader_pen_fill_area),
            Modifier.action("penTool:fill", role = Role.Button),
        )
    }
    val line: @Composable () -> Unit = {
        val cells = penPanelsCells()
        PanelLabel(stringResource(Res.string.reader_pen_line_style))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shapeLineStyles.chunked(4).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().then(if (cells) Modifier.eInkCells() else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 6.dp),
                ) {
                    row.forEach { style ->
                        val active = activeDash == style
                        val label = lineStyleLabel(style)
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .penSelection(active)
                                .semantics { contentDescription = label }
                                .choice(active)
                                .action("penDash:$style", role = Role.Button),
                            contentAlignment = Alignment.Center,
                        ) {
                            LineStyleGlyph(style, lineColor, Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 8.dp))
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        PanelRule()
        PanelLabel(stringResource(Res.string.reader_pen_color))
        PenColorRow(state)
        PanelRule()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PanelLabel(stringResource(Res.string.reader_pen_line_width), Modifier.weight(1f))
            Text("$shown", color = InkSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        PenWidthSlider(
            committed = committed,
            shown = shown,
            onPreview = { draft = it },
            onCommit = { dispatch("set:r.pen.w:$it") },
        )
    }
    if (twoColumns) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { shapes() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { line() }
    } else {
        shapes()
        PanelRule()
        line()
    }
}

/**
 * The fill's own panel: its colours, open as soon as it is picked and until the page is touched. Among
 * the shapes they were a panel away, and choosing one there gave the fill up.
 */
@Composable
private fun PenFillPanel(state: UiState) {
    PanelTitle(stringResource(Res.string.reader_pen_fill_area))
    Text(stringResource(Res.string.reader_pen_fill_hint), color = InkSecondary, fontSize = 14.sp, lineHeight = 19.sp)
    PanelRule()
    PanelLabel(stringResource(Res.string.reader_pen_color))
    PenColorRow(state)
    PanelRule()
    PenRow("shapes", stringResource(Res.string.reader_pen_shapes), Modifier.action("penTool:shapes", role = Role.Button))
}

@Composable
private fun PenMorePanel(state: UiState) {
    val locked = state.penPalmLock()
    val scribbleErase = state.penScribbleErase()
    val circleHighlight = state.penCircleHighlight()
    PanelTitle(stringResource(Res.string.reader_pen_more))
    // The lasso is picked here, so the bar holds on any screen without scrolling a tool out of sight.
    val lasso = state.b("r.pen.on") && state.s("r.pen.tool") == "lasso"
    PenRow("lasso", stringResource(Res.string.reader_pen_lasso),
        Modifier.semantics { if (lasso) selected = true }.action("penTool:lasso"), selected = lasso)
    PanelRule()
    val lockState = stringResource(if (locked) Res.string.reader_pen_on else Res.string.reader_pen_off)
    PenRow("lock", stringResource(Res.string.reader_pen_palm_lock),
        Modifier.semantics { stateDescription = lockState; if (locked) selected = true }.action("penPalm"),
        selected = locked, state = lockState, switch = true)
    PanelRule()
    PanelLabel(stringResource(Res.string.reader_pen_smart))
    val scribbleState = stringResource(if (scribbleErase) Res.string.reader_pen_on else Res.string.reader_pen_off)
    PenRow("eraser", stringResource(Res.string.reader_pen_scribble_erase),
        Modifier.semantics { stateDescription = scribbleState; if (scribbleErase) selected = true }.action("penScribbleErase"),
        selected = scribbleErase, state = scribbleState, switch = true, last = false)
    val circleState = stringResource(if (circleHighlight) Res.string.reader_pen_on else Res.string.reader_pen_off)
    PenRow("highlighter", stringResource(Res.string.reader_pen_circle_highlight),
        Modifier.semantics { stateDescription = circleState; if (circleHighlight) selected = true }.action("penCircleHighlight"),
        selected = circleHighlight, state = circleState, switch = true)
    PanelRule()
    PenRow("drag", stringResource(Res.string.reader_pen_dock), Modifier.action("penSub:dock"), trailing = "right")
    // The reader's own shortcuts, where the page takes ink and the round button is the pen's.
    val shortcuts = shortcutEntries(state, penSupported = true, cell = 48.dp, penSection = true)
    if (shortcuts.isNotEmpty()) {
        PanelRule()
        PanelLabel(stringResource(Res.string.reader_quick_title))
        shortcuts.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { it() } }
        }
    }
}

@Composable
private fun PenDockPanel(effectiveDock: String) {
    val dock = if (effectiveDock == "left" || effectiveDock == "right") "side" else effectiveDock
    val raised = penPanelsRaised()
    val cells = penPanelsCells()
    PanelTitle(stringResource(Res.string.reader_pen_dock))
    Row(
        Modifier.fillMaxWidth().then(if (cells) Modifier.eInkCells() else Modifier),
        horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else 6.dp),
    ) {
        listOf(
            "side" to stringResource(Res.string.reader_pen_dock_side_short),
            "top" to stringResource(Res.string.reader_pen_dock_top_short),
            "bottom" to stringResource(Res.string.reader_pen_dock_bottom_short),
        ).forEach { (key, label) ->
            val active = dock == key
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .then(
                        if (cells) Modifier.eInkCell(chosen = active)
                        else Modifier
                            .clip(ControlShape)
                            .background(if (active) PaperTint else Color.Transparent)
                            // On a colour tablet the grey plane alone says which one it is.
                            .border(if (active && raised) 0.dp else if (active) 1.5.dp else 0.75.dp, if (active && raised) Color.Transparent else if (active) Ink else InkTertiary, ControlShape)
                    )
                    .semantics {
                        contentDescription = label
                        if (active) selected = true
                    }
                    .action("penDock:$key", role = Role.Button),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = Ink, fontSize = 15.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
