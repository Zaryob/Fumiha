package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The least height that still has room for the picture; lower than this only the words and buttons are shown. */
private val PictureRoom = 300.dp

/** How wide the words of an empty place run before they go on to a second line. */
val EmptyStateWidth = 440.dp

/** The room kept free around what a page beside a book says. */
private val EmptyStateRoom = PaddingValues(start = 26.dp, end = 26.dp, bottom = 10.dp)

/**
 * What a tablet's page says while it has nothing to show: a [picture], what is the matter as a
 * [heading], what can be done about it as a [line], and the [buttons] for it side by side. [ink] and
 * [lineColour] are given where the page is not the app's own paper.
 *
 * It stands in the middle of the room its [modifier] gives it, keeping [room] free around itself: a
 * larger part of it under the words lifts them above the middle. A room too low for the picture
 * shows the words and buttons alone, and one too low for those scrolls. With no [room] it is only
 * as large as its parts and no wider than [EmptyStateWidth], and the caller lays it where it belongs.
 * The heading breaks where it is [headingWidth] wide, and where its room ends.
 */
@Composable
fun EmptyState(
    heading: String,
    modifier: Modifier = Modifier,
    line: String = "",
    ink: Color = Ink,
    lineColour: Color = InkSecondary,
    headingWidth: Dp = Dp.Unspecified,
    room: PaddingValues? = EmptyStateRoom,
    picture: (@Composable () -> Unit)? = null,
    buttons: (@Composable () -> Unit)? = null,
) {
    if (room == null) {
        EmptyStateParts(heading, modifier.widthIn(max = EmptyStateWidth), line, ink, lineColour, headingWidth, 0.dp, picture, buttons)
        return
    }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        EmptyStateParts(
            heading, Modifier.verticalScroll(rememberScrollState()).padding(room), line, ink, lineColour, headingWidth, 10.dp,
            picture.takeIf { maxHeight >= PictureRoom }, buttons,
        )
    }
}

/** The parts of an empty place under one another; [bareTop] is the room over the heading where no picture stands above it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyStateParts(
    heading: String, modifier: Modifier, line: String, ink: Color, lineColour: Color, headingWidth: Dp, bareTop: Dp,
    picture: (@Composable () -> Unit)?, buttons: (@Composable () -> Unit)?,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        picture?.invoke()
        Text(heading, Modifier.padding(top = if (picture != null) 32.dp else bareTop).widthIn(max = headingWidth).semantics { heading() },
            color = ink, fontSize = 22.sp, lineHeight = 27.8.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, textAlign = TextAlign.Center)
        if (line.isNotEmpty()) Text(line, Modifier.padding(top = 12.dp).widthIn(max = EmptyStateWidth), color = lineColour, fontSize = 16.sp,
            lineHeight = 23.2.sp, fontFamily = UiFont, textAlign = TextAlign.Center)
        if (buttons != null) FlowRow(
            Modifier.padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { buttons() }
    }
}

/** A button of an empty place. The [main] one, the way on from there, is filled with ink; the others lie on a tablet's grey plane. */
@Composable
fun EmptyStateButton(label: String, action: String, main: Boolean = false) =
    T(label, action, primary = main, inkOnTablet = main, fontSize = 16, horizontalPadding = if (main) 20.dp else 18.dp)

/** How large a picture drawn on a ground of [wide] by [high] units stands on the screen. */
private const val PICTURE_UNIT = 0.8696f

@Composable
private fun StatePicture(wide: Int, high: Int, draw: DrawScope.() -> Unit) =
    Canvas(Modifier.size((wide * PICTURE_UNIT).dp, (high * PICTURE_UNIT).dp)) {
        scale(density * PICTURE_UNIT, density * PICTURE_UNIT, Offset.Zero) { draw() }
    }

/** A colour of a picture as it can be told from [paper]: a dark one is lightened on a night page. */
internal fun pictureColour(colour: Color, paper: Color): Color =
    if (paper.luminance() < .2f && colour.luminance() < .2f) lerp(colour, Color.White, .45f) else colour

/** Two speech bubbles with lines of writing, one in the book's colour: a text and its translation. */
@Composable
fun BubblesPicture(ink: Color = Ink, paper: Color = Paper) {
    val full = pictureColour(Accent, paper)
    StatePicture(210, 120) {
        drawRect(full, Offset(8f, 8f), Size(112f, 74f))
        drawPath(Path().apply { moveTo(30f, 82f); lineTo(30f, 104f); lineTo(52f, 82f); close() }, full)
        for ((y, end) in listOf(32f to 102f, 48f to 84f, 64f to 94f)) drawLine(paper, Offset(26f, y), Offset(end, y), 6f)
        drawRect(paper, Offset(106f, 44f), Size(96f, 68f))
        drawRect(ink, Offset(106f, 44f), Size(96f, 68f), style = Stroke(5f))
        for ((y, end) in listOf(64f to 186f, 80f to 170f, 96f to 180f)) drawLine(ink, Offset(122f, y), Offset(end, y), 5f)
    }
}

/**
 * Three books on a shelf and a lens over them: nothing was found. The [shelf] they stand on and the
 * [bands] across their spines are given where a page draws them in colours of its own.
 */
@Composable
fun BooksAndLensPicture(ink: Color = Ink, paper: Color = Paper, shelf: Color = lerp(paper, ink, .16f), bands: Color = paper) {
    val cloths = listOf(ClothNight, ClothPine, ClothPlum).map { pictureColour(it.onThisScreen().color, paper) }
    StatePicture(240, 150) {
        val books = listOf(Rect(26f, 45f, 58f, 145f), Rect(62f, 27f, 88f, 145f), Rect(92f, 57f, 126f, 145f))
        books.forEachIndexed { index, book ->
            drawRect(cloths[index], book.topLeft, book.size)
            drawRect(bands.copy(alpha = .75f), Offset(book.left, book.top + 14f), Size(book.width, 5f))
            drawRect(bands.copy(alpha = .5f), Offset(book.left, 125f), Size(book.width, 3f))
        }
        drawCircle(paper, 38f, Offset(164f, 70f))
        drawCircle(ink, 38f, Offset(164f, 70f), style = Stroke(8f))
        drawLine(ink, Offset(192f, 98f), Offset(222f, 130f), 12f, StrokeCap.Round)
        drawRect(shelf, Offset(0f, 145f), Size(240f, 5f))
    }
}

/** A cloud with an exclamation mark: what was asked for did not come. Its [line] is given where a page draws it in a grey of its own. */
@Composable
fun CloudPicture(ink: Color = Ink, paper: Color = Paper, line: Color = lerp(paper, ink, .37f)) {
    val mark = pictureColour(Accent, paper)
    StatePicture(200, 150) {
        val cloud = Path().apply {
            moveTo(58f, 118f)
            // Three round heaps, each an arc between two points of the cloud's edge.
            arcBetween(Offset(58f, 118f), Offset(60f, 54f), 32f)
            arcBetween(Offset(60f, 54f), Offset(144f, 62f), 44f)
            arcBetween(Offset(144f, 62f), Offset(146f, 118f), 29f)
            close()
        }
        drawPath(cloud, line, style = Stroke(6f))
        drawLine(mark, Offset(100f, 70f), Offset(100f, 94f), 9f, StrokeCap.Round)
        drawCircle(mark, 5.5f, Offset(100f, 109f))
    }
}

/** The middle of the circle of [radius] whose shorter arc runs clockwise on the screen from [from] to [to]. */
internal fun arcMiddle(from: Offset, to: Offset, radius: Float): Offset {
    val half = (to - from) / 2f
    val reach = half.getDistance()
    // Points further apart than the circle is wide are joined by half a circle.
    val away = kotlin.math.sqrt((radius * radius - reach * reach).coerceAtLeast(0f))
    return from + half + Offset(-half.y, half.x) / reach * away
}

private fun Path.arcBetween(from: Offset, to: Offset, radius: Float) {
    val middle = arcMiddle(from, to, radius)
    fun angle(point: Offset) = kotlin.math.atan2(point.y - middle.y, point.x - middle.x) * 180f / kotlin.math.PI.toFloat()
    val begin = angle(from)
    val sweep = (angle(to) - begin + 360f) % 360f
    arcTo(Rect(middle, (from - middle).getDistance()), begin, sweep, forceMoveTo = false)
}
