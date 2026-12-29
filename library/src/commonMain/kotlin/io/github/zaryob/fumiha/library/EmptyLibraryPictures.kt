package io.github.zaryob.fumiha.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothBrick
import io.github.zaryob.fumiha.core.ui.ClothNight
import io.github.zaryob.fumiha.core.ui.ClothPine
import io.github.zaryob.fumiha.core.ui.ClothPlum
import io.github.zaryob.fumiha.core.ui.ClothSaffron
import io.github.zaryob.fumiha.core.ui.ClothSea
import io.github.zaryob.fumiha.core.ui.ClothTile
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.onThisScreen

/*
 * The pictures over what an empty library says. Each is drawn 150 high in its own measure and
 * shown 130.4 dp high: a few books on a shelf, in the cloths of the covers, and grey on a screen
 * without colours.
 */

/** How many dp one step of a picture's own measure is. */
private const val PICTURE_STEP = 130.4f / 150f

/** Where the shelf under the books begins, in a picture's own measure. */
private const val SHELF_TOP = 145f

/** A picture [width] wide in its own measure. It says nothing to a screen reader: the words under it do. */
@Composable
private fun EmptyPicture(width: Float, draw: DrawScope.() -> Unit) {
    val shelf = if (castsShadow) Hairline else Ink
    Canvas(Modifier.size((width * PICTURE_STEP).dp, (150f * PICTURE_STEP).dp).clearAndSetSemantics { }) {
        scale(size.height / 150f, Offset.Zero) {
            draw()
            drawRect(shelf, Offset(0f, SHELF_TOP), Size(width, 5f))
        }
    }
}

/** A book on the shelf seen from its back, from [left] and [top], [width] wide, with its two bands. */
private fun DrawScope.spine(left: Float, top: Float, width: Float, cloth: Cloth, bands: Color = Color.White) {
    drawRect(cloth.onThisScreen().color, Offset(left, top), Size(width, SHELF_TOP - top))
    drawRect(bands.copy(alpha = 0.75f), Offset(left, top + 14f), Size(width, 5f))
    drawRect(bands.copy(alpha = 0.5f), Offset(left, 125f), Size(width, 3f))
}

/** Three books and the places of three more: the library before its first book, and a library without shelves. */
@Composable
internal fun EmptyShelfPicture() {
    val missing = if (castsShadow) HairlineStrong else Ink
    EmptyPicture(260f) {
        spine(24f, 41f, 30f, ClothSea)
        spine(58f, 23f, 24f, ClothSaffron, bands = Color(0xFF15171C))
        spine(86f, 53f, 34f, ClothBrick)
        val dashed = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f)))
        drawRect(missing, Offset(136f, 34f), Size(28f, 110f), style = dashed)
        drawRect(missing, Offset(172f, 52f), Size(32f, 92f), style = dashed)
        drawRect(missing, Offset(212f, 24f), Size(26f, 120f), style = dashed)
    }
}

/** A book with a ribbon in it: no favourite book yet. */
@Composable
internal fun EmptyFavouritesPicture() = EmptyPicture(180f) {
    spine(50f, 21f, 84f, ClothTile)
    drawPath(
        Path().apply {
            moveTo(104f, 21f)
            lineTo(104f, 76f)
            lineTo(117f, 64f)
            lineTo(130f, 76f)
            lineTo(130f, 21f)
            close()
        },
        ClothSaffron.onThisScreen().color,
    )
}

/** Three books and a glass held up to them: no book is left by what was chosen. */
@Composable
internal fun EmptyFilterPicture() {
    val ink = Ink
    val paper = Paper
    EmptyPicture(240f) {
        spine(26f, 45f, 32f, ClothNight)
        spine(62f, 27f, 26f, ClothPine)
        spine(92f, 57f, 34f, ClothPlum)
        drawCircle(paper, 38f, Offset(164f, 70f))
        drawCircle(ink, 38f, Offset(164f, 70f), style = Stroke(8f))
        drawLine(ink, Offset(192f, 98f), Offset(222f, 130f), strokeWidth = 12f, cap = StrokeCap.Round)
    }
}
