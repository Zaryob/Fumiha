package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText

/** Puts laid out text at a place. A file that keeps its text as text has a way of its own to do it. */
typealias DrawText = DrawScope.(layout: TextLayoutResult, topLeft: Offset) -> Unit

val ScreenText: DrawText = { layout, topLeft -> drawText(layout, topLeft = topLeft) }

/** The paper of a page drawn away from the screen, by the very drawing the screen has. */
fun interface PaperPrinter {
    /** [image] is the picture of a paper of the reader's own; [tileUnitPx] the pixels to a page unit. */
    fun DrawScope.drawPaper(template: String, image: ImageBitmap?, tileUnitPx: Float)
}

/** One of the app's line icons, [side] wide, where no composable can stand. */
fun DrawScope.drawIcon(name: String, topLeft: Offset, side: Float, color: Color) {
    val path = iconPaths[name]?.let { PathParser().parsePathString(it).toPath() } ?: return
    translate(topLeft.x, topLeft.y) {
        scale(side / ICON_GRID, Offset.Zero) {
            drawPath(path, color, style = Stroke(ICON_LINE, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
