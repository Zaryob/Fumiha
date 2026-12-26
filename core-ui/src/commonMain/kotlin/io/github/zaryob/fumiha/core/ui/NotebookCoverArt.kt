package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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

/**
 * A notebook closed: cloth in [color] printed with [pattern], sewn along the spine in four
 * stitches, with the [title] on a paper slip. Flat fills and full lines only, so it comes out on
 * E Ink as drawn. The caller gives the size, at [NOTEBOOK_COVER_RATIO].
 */
@Composable
fun NotebookCoverArt(title: String, pattern: String, color: String, modifier: Modifier = Modifier) {
    // On a phone and a colour tablet the cover is bound in the cloth of its colour's name, has a
    // darker spine and an elastic band, and casts a shadow instead of standing in a frame.
    val bound = if (LocalEInk.current) null else notebookCloth(color)
    val cloth = bound?.color ?: parsePaperInkColor(color)
    val thread = if (bound != null) bound.words else if (cloth.luminance() > 0.5f) Ink else Paper
    BoxWithConstraints(
        modifier.then(if (bound == null) Modifier.background(cloth).border(1.5.dp, Ink) else Modifier.coverDepth().background(cloth))
            .clipToBounds().clearAndSetSemantics { },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val spine = size.width * BINDING
            clipRect(left = spine) { coverPattern(pattern, cloth, thread) }
            if (bound != null) {
                drawRect(bound.deep, size = Size(spine, size.height))
                drawRect(bound.deep, Offset(size.width * 0.91f, 0f), Size(size.width * 0.045f, size.height))
            }
            val line = (size.width * 0.012f).coerceAtLeast(1.dp.toPx())
            drawLine(thread, Offset(spine, 0f), Offset(spine, size.height), line)
            // Four holes, as a book is sewn by hand: closer to the ends than to each other.
            for (at in listOf(0.07f, 0.355f, 0.645f, 0.93f)) {
                drawLine(thread, Offset(0f, size.height * at), Offset(spine, size.height * at), line)
            }
        }
        if (title.isNotBlank()) {
            val density = LocalDensity.current
            val text = with(density) { (maxWidth * 0.088f).toSp() }
            val line = with(density) { (maxWidth * 0.112f).toSp() }
            Text(
                title,
                Modifier.offset(maxWidth * 0.22f, maxHeight * 0.1f).width(maxWidth * 0.66f)
                    .background(PaperLift).border((maxWidth * 0.008f).coerceAtLeast(1.dp), Ink)
                    .padding(horizontal = maxWidth * 0.05f, vertical = maxWidth * 0.045f),
                color = Ink, fontSize = text, lineHeight = line, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
                maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun DrawScope.coverPattern(pattern: String, cloth: Color, thread: Color) {
    val line = (size.width * 0.007f).coerceAtLeast(0.75.dp.toPx())
    when (pattern) {
        "waves" -> {
            // Rows of nested circles, each row laid over the one above so only its arcs stay in view.
            val radius = size.width / 7f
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
            val side = size.width / 4f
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
            val step = size.width / 12f
            var x = 0f
            while (x < size.width) {
                drawLine(thread, Offset(x, 0f), Offset(x, size.height), line)
                drawLine(thread, Offset(x + step * 0.28f, 0f), Offset(x + step * 0.28f, size.height), line)
                x += step
            }
        }
        "dots" -> {
            val step = size.width / 11f
            for (row in 0..ceil(size.height / step).toInt()) {
                val shift = if (row % 2 == 0) 0f else step / 2f
                for (column in 0..12) drawCircle(thread, size.width * 0.011f, Offset(column * step + shift, row * step))
            }
        }
    }
}

private fun DrawScope.leafTriangle(a: Offset, b: Offset, c: Offset, color: Color, line: Float) {
    val middle = Offset((a.x + b.x + c.x) / 3f, (a.y + b.y + c.y) / 3f)
    drawLine(color, a, b, line)
    drawLine(color, b, c, line)
    drawLine(color, c, a, line)
    for (corner in listOf(a, b, c)) drawLine(color, middle, corner, line)
}

/** An empty place on the shelf for a notebook not made yet. */
@Composable
fun NotebookCoverBlank(label: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.border(1.5.dp, Ink)) {
        Canvas(Modifier.fillMaxSize()) {
            val arm = size.width * 0.12f
            val center = Offset(size.width / 2f, size.height * 0.42f)
            val line = 2.dp.toPx()
            drawRect(Ink, Offset(center.x - arm, center.y - line / 2f), Size(arm * 2f, line))
            drawRect(Ink, Offset(center.x - line / 2f, center.y - arm), Size(line, arm * 2f))
        }
        Text(label, Modifier.offset(y = maxHeight * 0.58f).width(maxWidth).padding(horizontal = 8.dp), color = Ink,
            fontSize = with(LocalDensity.current) { (maxWidth * 0.095f).toSp() },
            fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
    }
}
