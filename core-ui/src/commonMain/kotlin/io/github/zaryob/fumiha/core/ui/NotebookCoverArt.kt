package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.sqrt

/** How tall a notebook's cover is for its width; the shape of the pages inside. */
const val NOTEBOOK_COVER_RATIO = 1.333f

private const val BINDING = 0.13f

/** How round the outer corners of a phone's cover are, as a share of its width. */
private const val ROUND = 0.05f

/** How far a band that comes off goes towards the cover's edge and past it, as a share of the cover's width. */
private const val BAND_AWAY = 0.34f

/**
 * A notebook closed: cloth in [color] printed with [pattern], sewn along the spine in four
 * stitches, with the [title] on a paper slip. Flat fills and full lines only, so it comes out on
 * E Ink as drawn. The caller gives the size, at [NOTEBOOK_COVER_RATIO]. [soft] is the cover of a
 * phone's own shelf, and every cover on a tablet: round at its outer corners, with short
 * stitches and a slip without a frame. A cover being opened has its elastic band [bandOff], from 0
 * in its place to 1 when it is gone past the edge, and casts no shadow of its own.
 */
@Composable
fun NotebookCoverArt(title: String, pattern: String, color: String, modifier: Modifier = Modifier, soft: Boolean = false, bandOff: (() -> Float)? = null) {
    // On a phone and a tablet the cover is bound in the cloth of its colour's name, has a
    // darker spine and an elastic band, and casts a shadow instead of standing in a frame.
    val bound = notebookCloth(color)
    val cloth = bound?.color ?: parsePaperInkColor(color)
    val thread = if (bound != null) bound.words else if (cloth.luminance() > 0.5f) Ink else Paper
    val round = bound != null && (soft || tabletLayout())
    BoxWithConstraints(
        modifier.then(if (round) (if (bandOff == null) Modifier.coverDepth(ROUND) else Modifier).clip(RoundedCornerShape(topEndPercent = 5, bottomEndPercent = 5)).background(cloth) else if (bound == null) Modifier.background(cloth).border(1.5.dp, Ink) else (if (bandOff == null) Modifier.coverDepth() else Modifier).background(cloth))
            .clipToBounds().clearAndSetSemantics { },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val spine = size.width * BINDING
            clipRect(left = spine) {
                // A soft cover's print begins at its spine and is faint enough for the slip to stand out.
                if (round) translate(left = spine) { coverPattern(pattern, cloth, thread.copy(alpha = 0.46f), soft = true) }
                else coverPattern(pattern, cloth, thread)
            }
            if (bound != null) {
                drawRect(bound.deep, size = Size(spine, size.height))
                val off = bandOff?.invoke() ?: 0f
                drawRect(bound.deep, Offset(size.width * (0.91f + BAND_AWAY * Motion.Exit.transform(off)), 0f), Size(size.width * 0.045f, size.height), alpha = 1f - off)
            }
            if (round) {
                val stitch = Size(size.width * 0.05f, 2.dp.toPx().coerceAtMost(size.height * 0.02f).coerceAtLeast(1.dp.toPx()))
                for (at in listOf(0.12f, 0.38f, 0.62f, 0.88f)) {
                    drawRect(Color.White.copy(alpha = 0.85f), Offset(size.width * 0.045f, size.height * at), stitch)
                }
                return@Canvas
            }
            val line = (size.width * 0.012f).coerceAtLeast(1.dp.toPx())
            drawLine(thread, Offset(spine, 0f), Offset(spine, size.height), line)
            // Four holes, as a book is sewn by hand: closer to the ends than to each other.
            for (at in listOf(0.07f, 0.355f, 0.645f, 0.93f)) {
                drawLine(thread, Offset(0f, size.height * at), Offset(spine, size.height * at), line)
            }
        }
        if (title.isNotBlank()) {
            // A phone's slip is set in larger type; a tablet's shows as much of a long name as it always did.
            val large = soft && bound != null
            val density = LocalDensity.current
            val text = with(density) { (maxWidth * (if (large) 0.098f else 0.088f)).toSp() }
            val line = with(density) { (maxWidth * (if (large) 0.12f else 0.112f)).toSp() }
            Text(
                title,
                Modifier.offset(maxWidth * (if (large) 0.24f else 0.22f), maxHeight * (if (large) 0.13f else 0.1f)).width(maxWidth * (if (large) 0.64f else 0.66f))
                    .background(PaperLift).then(if (round) Modifier else Modifier.border((maxWidth * 0.008f).coerceAtLeast(1.dp), Ink))
                    .padding(horizontal = maxWidth * (if (large) 0.055f else 0.05f), vertical = maxWidth * (if (large) 0.05f else 0.045f)),
                color = Ink, fontSize = text, lineHeight = line, fontWeight = if (large) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = TitleFont,
                maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The print of a cover, the lines finer and set wider apart where it is [soft]. It is as large as on
 * a cover [across] wide, and goes on over the whole of what is drawn.
 */
internal fun DrawScope.coverPattern(pattern: String, cloth: Color, thread: Color, soft: Boolean = false, across: Float = size.width) {
    val line = if (soft) across * (if (pattern == "waves") 0.006f else 0.0084f) else (across * 0.007f).coerceAtLeast(0.75.dp.toPx())
    when (pattern) {
        "waves" -> {
            // Rows of nested circles, each row laid over the one above so only its arcs stay in view.
            val radius = if (soft) across / 10f else across / 7f
            for (row in 0..ceil(size.height / (radius / 2f)).toInt() + 2) {
                val y = row * radius / 2f
                val shift = if (row % 2 == 0) 0f else radius
                for (column in 0..ceil(size.width / (radius * 2f)).toInt() + 1) {
                    val center = Offset(column * radius * 2f - shift, y)
                    drawCircle(cloth, radius, center)
                    for (ring in listOf(1f, 0.66f, 0.32f)) drawCircle(thread, radius * ring - line / 2f, center, style = Stroke(line))
                }
            }
        }
        "leaf" -> {
            // The hemp leaf: a net of triangles, each joined at its middle to its three corners.
            val side = if (soft) across * 0.24f else across / 4f
            val height = side * sqrt(3f) / 2f
            for (row in 0..ceil(size.height / height).toInt()) {
                val shift = if (row % 2 == 0) 0f else side / 2f
                for (column in -1..ceil(size.width / side).toInt() + 1) {
                    val a = Offset(column * side - shift, row * height)
                    val b = Offset(a.x + side, a.y)
                    val down = Offset(a.x + side / 2f, a.y + height)
                    val next = Offset(down.x + side, down.y)
                    leafTriangle(a, b, down, thread, line)
                    leafTriangle(b, down, next, thread, line)
                }
            }
        }
        "stripes" -> {
            val step = if (soft) across * 0.12f else across / 12f
            val pair = if (soft) 0.25f else 0.28f
            var x = if (soft) across * 0.024f else 0f
            while (x < size.width) {
                drawLine(thread, Offset(x, 0f), Offset(x, size.height), line)
                drawLine(thread, Offset(x + step * pair, 0f), Offset(x + step * pair, size.height), line)
                x += step
            }
        }
        "dots" -> {
            val step = if (soft) across * 0.12f else across / 11f
            val rise = if (soft) step / 2f else step
            for (row in 0..ceil(size.height / rise).toInt()) {
                val shift = if (row % 2 == 0) 0f else step / 2f
                for (column in 0..maxOf(12, ceil(size.width / step).toInt())) drawCircle(thread, across * 0.011f, Offset(column * step + shift, row * rise + if (soft) step / 4f else 0f))
            }
        }
    }
}

internal fun DrawScope.leafTriangle(a: Offset, b: Offset, c: Offset, color: Color, line: Float) {
    val middle = Offset((a.x + b.x + c.x) / 3f, (a.y + b.y + c.y) / 3f)
    drawLine(color, a, b, line)
    drawLine(color, b, c, line)
    drawLine(color, c, a, line)
    for (corner in listOf(a, b, c)) drawLine(color, middle, corner, line)
}

/** An empty place on the shelf for a notebook not made yet, framed in [frame] with a plus of the colour [mark]. */
@Composable
fun NotebookCoverBlank(label: String, modifier: Modifier = Modifier, frame: Color = Ink, mark: Color = Ink) {
    BoxWithConstraints(modifier.border(1.5.dp, frame)) {
        Canvas(Modifier.fillMaxSize()) {
            val arm = size.width * 0.12f
            val center = Offset(size.width / 2f, size.height * 0.42f)
            val line = 2.dp.toPx()
            drawRect(mark, Offset(center.x - arm, center.y - line / 2f), Size(arm * 2f, line))
            drawRect(mark, Offset(center.x - line / 2f, center.y - arm), Size(line, arm * 2f))
        }
        Text(label, Modifier.offset(y = maxHeight * 0.58f).width(maxWidth).padding(horizontal = 8.dp), color = Ink,
            fontSize = with(LocalDensity.current) { (maxWidth * 0.095f).toSp() },
            fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
    }
}
