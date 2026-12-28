package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Indication
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * The form of a button on e-ink, where a grey plane can hardly be told from the paper and a thin
 * sign is hard to see: a black frame with square corners round a button that stands alone, cells
 * parted by a line for those side by side. Everything here asks [LocalEInk] and does nothing on any
 * other screen, so a control names its e-ink form after the ground it has elsewhere and keeps that
 * ground there. None of it takes room.
 */

/** The frame of a button that stands alone, and of a row of choices. */
val EInkFrameLine = 1.5.dp

/** The line between two buttons side by side, and the dashes round one that cannot be pressed. */
val EInkCellLine = 1.dp

/** The line under what is chosen. */
val EInkChosenLine = 5.dp

/** The least a button is high or wide where its place lets it be. A large tablet enlarges it with everything else, to 55. */
val EInkTouch = 48.dp

/** The least side of a button's sign, and how thick its line is on the icons' grid: 2 dp at that size. */
internal const val EINK_MARK = 22f
internal const val EINK_ICON_LINE = 2.2f

/** The least side of the small arrow that says a list opens under a word. */
private const val EINK_ARROW = 18f

/** What is taller than this is a cover, a page or the ground behind a sheet, not a button: it does not turn black under a finger. */
private const val EINK_TALLEST_PRESS = 96f

internal enum class EInkGround { Paper, Chosen, Ink }
internal enum class EInkEdge { None, Solid, Dashed }

/** What an e-ink button is drawn with. */
internal data class EInkForm(val ground: EInkGround, val edge: EInkEdge, val foot: Boolean = false)

/** The form of a button in its state. A [cell] has no frame of its own; the [main] button of a screen is filled. */
internal fun eInkForm(chosen: Boolean = false, disabled: Boolean = false, main: Boolean = false, cell: Boolean = false): EInkForm = when {
    disabled -> EInkForm(EInkGround.Paper, if (cell) EInkEdge.None else EInkEdge.Dashed)
    main -> EInkForm(EInkGround.Ink, EInkEdge.None)
    else -> EInkForm(if (chosen) EInkGround.Chosen else EInkGround.Paper, if (cell) EInkEdge.None else EInkEdge.Solid, foot = chosen)
}

/** How large the sign [name] is drawn, in dp, where its place is [side] dp: a button's own is never under 22, and a badge keeps its size. */
internal fun eInkMark(name: String, side: Float): Float = when {
    side >= EINK_MARK -> side
    name == "down" && side < EINK_ARROW -> EINK_ARROW
    side >= 18f -> EINK_MARK
    else -> side
}

/** Whether something [height] dp high turns black while it is pressed. */
internal fun eInkPressShows(height: Float): Boolean = height <= EINK_TALLEST_PRESS

/** A button that stands alone. [ink] and [paper] are for one that lies on a ground of its own; without [paper] that ground shows. */
@Composable
fun Modifier.eInkAlone(
    chosen: Boolean = false, disabled: Boolean = false, main: Boolean = false, ink: Color = Ink, paper: Color? = Paper,
): Modifier {
    if (!LocalEInk.current) return this
    val line = Accent
    val form = eInkForm(chosen, disabled, main)
    return drawBehind { drawForm(form, ink, paper, line) }
}

/**
 * One of several buttons side by side, or one under the other: a line parts it from the one before
 * it, on whichever side that stands. [ruled] is false where the row has lines of its own.
 */
@Composable
fun Modifier.eInkCell(
    chosen: Boolean = false, disabled: Boolean = false, ruled: Boolean = true, ink: Color = Ink, paper: Color? = Paper,
): Modifier {
    if (!LocalEInk.current) return this
    val line = Accent
    val form = eInkForm(chosen, disabled, cell = true)
    var at by remember { mutableStateOf(Offset.Zero) }
    return onPlaced { at = it.positionInParent() }.drawBehind {
        drawForm(form, ink, paper, line)
        if (!ruled) return@drawBehind
        val thick = EInkCellLine.toPx()
        if (at.x >= 1f) drawRect(ink, size = Size(thick, size.height))
        if (at.y >= 1f) drawRect(ink, size = Size(size.width, thick))
    }
}

/** What stands round a row of cells: a frame, a line over and under one that goes from edge to edge, or a line over the strip at the foot. */
enum class EInkRow { Framed, Ruled, Strip }

/** The row or the column those cells stand in. */
@Composable
fun Modifier.eInkCells(round: EInkRow = EInkRow.Framed, ink: Color = Ink, paper: Color? = Paper): Modifier {
    if (!LocalEInk.current) return this
    return drawWithContent {
        if (paper != null) drawRect(paper)
        drawContent()
        if (round == EInkRow.Framed) return@drawWithContent innerFrame(ink, EInkFrameLine)
        val thick = EInkCellLine.toPx()
        drawRect(ink, size = Size(size.width, thick))
        if (round == EInkRow.Ruled) drawRect(ink, Offset(0f, size.height - thick), Size(size.width, thick))
    }
}

/** A row of a list with buttons of its own at its end, on the pale ground beside a line where it is the [chosen] one. */
@Composable
fun Modifier.eInkListRow(chosen: Boolean, last: Boolean): Modifier {
    if (!LocalEInk.current) return this
    val line = Accent
    return drawBehind {
        drawRect(Paper)
        if (chosen) {
            drawRect(paleCloth(line))
            drawRect(line, size = Size(4.dp.toPx(), size.height))
        }
        val thick = EInkCellLine.toPx()
        if (!last) drawRect(Ink, Offset(0f, size.height - thick), Size(size.width, thick))
    }
}

private fun DrawScope.drawForm(form: EInkForm, ink: Color, paper: Color?, line: Color) {
    when (form.ground) {
        EInkGround.Ink -> drawRect(ink)
        EInkGround.Paper -> if (paper != null) drawRect(paper)
        EInkGround.Chosen -> {
            if (paper != null) drawRect(paper)
            drawRect(paleCloth(line))
        }
    }
    when (form.edge) {
        EInkEdge.None -> Unit
        EInkEdge.Solid -> innerFrame(ink, EInkFrameLine)
        EInkEdge.Dashed -> {
            val thick = EInkCellLine.toPx()
            drawRect(
                InkSecondary, Offset(thick / 2, thick / 2), Size(size.width - thick, size.height - thick),
                style = Stroke(thick, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
        }
    }
    if (form.foot) footLine(line, EInkChosenLine)
}

/** The weight of a button's word: bold on e-ink, where thinner type breaks up, and [otherwise] elsewhere. */
@Composable
fun buttonWeight(otherwise: FontWeight): FontWeight = if (LocalEInk.current && otherwise < FontWeight.Bold) FontWeight.Bold else otherwise

/** The height or width of a button that is [otherwise] a little under what a finger needs. */
@Composable
fun eInkTouchSize(otherwise: Dp): Dp = if (LocalEInk.current) maxOf(otherwise, EInkTouch) else otherwise

/** The gap between two buttons that stand alone, [otherwise] what it is on other screens. */
@Composable
fun buttonGap(otherwise: Dp): Dp = if (LocalEInk.current) maxOf(otherwise, 8.dp) else otherwise

/** How faint something that cannot be pressed is; e-ink has a dashed frame for it, and loses what is as faint as [otherwise]. */
@Composable
fun disabledAlpha(otherwise: Float): Float = if (LocalEInk.current) maxOf(otherwise, .6f) else otherwise

/** What is on or off, as e-ink shows it: filled or empty, with a square in it on the one side or the other. */
@Composable
fun EInkSwitch(on: Boolean, modifier: Modifier = Modifier) = Canvas(modifier.size(width = 54.dp, height = 32.dp)) {
    drawRect(if (on) Ink else Paper)
    innerFrame(Ink, 2.dp)
    val side = 20.dp.toPx()
    val gap = (size.height - side) / 2
    drawRect(if (on) Paper else Ink, Offset(if (on) size.width - gap - side else gap, gap), Size(side, side))
}

/** The mark at the end of a row that leads on: a drawn arrow on e-ink, and [otherwise] the sign it is elsewhere. */
@Composable
fun LeadsOn(otherwise: @Composable () -> Unit) = if (LocalEInk.current) Icon("right", Modifier.size(22.dp), Ink) else otherwise()

/** What a button that shows nothing while it is pressed shows on e-ink: it turns black. Null, as before, on every other screen. */
@Composable
fun eInkPress(): Indication? = if (LocalEInk.current) EInkPress else null

/** The answer to a press for the whole of an e-ink app, for what asks for none of its own. */
val EInkPressIndication: Indication get() = EInkPress

/** Black becomes white and white black on what is drawn so far; a colour is first made grey, so that it does not turn into another. */
internal fun DrawScope.drawEInkPress() {
    if (!eInkPressShows(size.height / density)) return
    if (BlendMode.Difference.isSupported()) {
        if (drawsColour) drawRect(Color.Gray, blendMode = BlendMode.Saturation)
        drawRect(Color.White, blendMode = BlendMode.Difference)
    } else drawRect(Ink.copy(alpha = .4f))
}

/** Draws a sign at its e-ink size in the middle of its place, which stays as large as it was. */
internal fun Modifier.eInkMarkSize(name: String): Modifier = layout { measurable, constraints ->
    val wide = constraints.maxWidth
    val high = constraints.maxHeight
    fun side(room: Int) = (eInkMark(name, room / density) * density).roundToInt()
    val mark = measurable.measure(Constraints.fixed(side(wide), side(high)))
    layout(wide, high) { mark.place((wide - mark.width) / 2, (high - mark.height) / 2) }
}
