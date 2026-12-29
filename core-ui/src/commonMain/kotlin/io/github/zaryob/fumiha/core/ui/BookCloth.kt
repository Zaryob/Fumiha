package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * A cloth a book is bound in: its [color], and the [deep] one of its spine. A book takes the cloth
 * nearest to the strongest colour of its cover, and that colour marks the book wherever it is shown.
 * On black-and-white e-ink a grey stands for it, see [greyFor].
 */
data class Cloth(val color: Color, val deep: Color) {
    /** What is written on the cloth: white, or ink on the one cloth that is light. */
    val words: Color get() = if (color.luminance() > 0.4f) ClothLook.ink else Color.White
}

val ClothSea = Cloth(Color(0xFF0B6B75), Color(0xFF084F57))
val ClothTile = Cloth(Color(0xFF1D4F9E), Color(0xFF143A77))
val ClothSaffron = Cloth(Color(0xFFF4B928), Color(0xFFB5891E))
val ClothNight = Cloth(Color(0xFF27304F), Color(0xFF1A2138))
val ClothBrick = Cloth(Color(0xFFB23A2B), Color(0xFF8A2A1E))
val ClothPine = Cloth(Color(0xFF1C6B45), Color(0xFF125033))
val ClothPlum = Cloth(Color(0xFF6E2A5C), Color(0xFF511F44))
/** The cloth of a book without a cover, and of a cover that has no colour to speak of. */
val ClothCoal = Cloth(Color(0xFF33363D), Color(0xFF26282D))

private val colouredCloths = listOf(ClothSea, ClothTile, ClothSaffron, ClothNight, ClothBrick, ClothPine, ClothPlum)

/** Hue in degrees, saturation and value of a colour given as 0xRRGGBB; null where it has no hue. */
internal fun hsv(rgb: Int): FloatArray? {
    val r = (rgb shr 16 and 0xFF) / 255f
    val g = (rgb shr 8 and 0xFF) / 255f
    val b = (rgb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val spread = max - min
    if (max == 0f || spread == 0f) return null
    val hue = when (max) {
        r -> ((g - b) / spread).mod(6f)
        g -> (b - r) / spread + 2f
        else -> (r - g) / spread + 4f
    } * 60f
    return floatArrayOf(hue, spread / max, max)
}

internal fun Color.rgb(): Int = ((red * 255f + 0.5f).toInt() shl 16) or ((green * 255f + 0.5f).toInt() shl 8) or (blue * 255f + 0.5f).toInt()

/**
 * The cloth for a cover whose [pixels] are given as ARGB. Pale, dark and grey pixels have no say;
 * the rest vote by hue, a vivid pixel louder than a dull one, and the hue that wins is matched to
 * the cloth nearest to it. A cover that is nearly all black, white or grey takes [ClothCoal].
 */
fun clothOf(pixels: IntArray): Cloth {
    val parts = 12
    val weight = FloatArray(parts)
    val across = FloatArray(parts)
    val up = FloatArray(parts)
    val value = FloatArray(parts)
    var coloured = 0
    for (pixel in pixels) {
        val seen = hsv(pixel) ?: continue
        if (seen[1] < 0.25f || seen[2] < 0.15f) continue
        coloured++
        val loud = seen[1] * seen[2]
        val part = (seen[0] / (360f / parts)).toInt().coerceIn(0, parts - 1)
        val angle = seen[0] * PI.toFloat() / 180f
        weight[part] += loud
        across[part] += cos(angle) * loud
        up[part] += sin(angle) * loud
        value[part] += seen[2] * loud
    }
    if (coloured == 0 || coloured * 12 < pixels.size) return ClothCoal
    val won = weight.indices.maxBy { weight[it] }
    val hue = (atan2(up[won], across[won]) * 180f / PI.toFloat()).mod(360f)
    val bright = value[won] / weight[won]
    // Two cloths of one hue, the blue ones, are told apart by how dark the cover is.
    return colouredCloths.minBy { cloth ->
        val own = hsv(cloth.color.rgb()) ?: return@minBy Float.MAX_VALUE
        val turn = abs(hue - own[0]).let { if (it > 180f) 360f - it else it }
        turn + 30f * abs(bright - own[2])
    }
}

/** The cloth for a cover, read from a few of its pixels; null where the picture cannot be read. */
fun clothOfCover(cover: ImageBitmap): Cloth? = runCatching {
    val rows = 24
    val columns = 16
    if (cover.width < columns || cover.height < rows) return null
    val row = IntArray(cover.width)
    val sample = IntArray(rows * columns)
    for (y in 0 until rows) {
        cover.readPixels(row, startX = 0, startY = (y * 2 + 1) * cover.height / (rows * 2), width = cover.width, height = 1)
        for (x in 0 until columns) sample[y * columns + x] = row[(x * 2 + 1) * cover.width / (columns * 2)]
    }
    clothOf(sample)
}.getOrNull()

/**
 * The cloth of each book whose cover has been shown, by the book's number. It is worked out again
 * from the cover each time the app runs: the same picture gives the same cloth, so nothing is kept.
 */
private val bookCloths = mutableStateMapOf<Int, Cloth>()

/** Takes the cloth of book [id] from its [cover], or forgets it when the book has none. */
fun learnBookCloth(id: Int, cover: ImageBitmap?) {
    val cloth = cover?.let(::clothOfCover)
    if (cloth == null) bookCloths.remove(id) else if (bookCloths[id] != cloth) bookCloths[id] = cloth
}

/** Binds book [id], one that has no cover to take a cloth from, in [cloth]. */
fun bindBook(id: Int, cloth: Cloth) {
    if (bookCloths[id] != cloth) bookCloths[id] = cloth
}

/**
 * The cloth a notebook's cover of the colour kept as [hex] is drawn in. The colour that is kept is
 * never changed: six of the eight are matched to the cloth of the same name here, as they are
 * drawn, and brown and white, which have no cloth, stay as they are.
 */
fun notebookCloth(hex: String): Cloth = colouredNotebookCloth(hex).onThisScreen()

/**
 * The cloth that marks what is chosen around a notebook with a cover of the colour [hex]. A white
 * cover's own colour would not be seen on the paper, so its darker shade stands for it.
 */
fun notebookMarkCloth(hex: String): Cloth = notebookCloth(hex).let { if (it.color.luminance() > 0.7f) Cloth(it.deep, it.deep) else it }

private fun colouredNotebookCloth(hex: String): Cloth = when (hex.uppercase()) {
    "#2E5E8E" -> ClothTile
    "#9C4434" -> ClothBrick
    "#3D7051" -> ClothPine
    "#B07E1C" -> ClothSaffron
    "#5F4A82" -> ClothPlum
    "#1E1D1B" -> ClothCoal
    else -> parsePaperInkColor(hex).let { own ->
        Cloth(own, Color(own.red * 0.74f, own.green * 0.74f, own.blue * 0.74f))
    }
}

/** The cloth of book [id]: [ClothCoal] until its cover has been seen, and for a book without one. */
fun bookCloth(id: Int): Cloth = (bookCloths[id] ?: ClothCoal).onThisScreen()

/** The cloth of the book this part of the screen belongs to; none where there is no such book. */
val LocalCloth = compositionLocalOf<Cloth?> { null }

/**
 * The colour of what is chosen: the line under a chosen tab, the filled part of a line that says
 * how far a book is read. It is the book's own colour, and plain ink where
 * there are no colours and where no book is.
 */
val Accent: Color
    @Composable get() {
        if (!drawsColour) return Ink
        val cloth = LocalCloth.current?.color ?: return Ink
        // On the night look a dark cloth would be lost on the dark ground: it is shown lighter there.
        if (tabletNight) return nightLine(cloth)
        return if (currentLook.dark) androidx.compose.ui.graphics.lerp(cloth, Color.White, 0.45f) else cloth
    }

/**
 * How thick the line of what is chosen is: 4 dp on a phone, and [otherwise], what it always was,
 * on a tablet.
 */
@Composable
fun chosenLine(otherwise: Dp): Dp =
    if (phoneLayout()) 4.dp else otherwise

/** A soft shadow under a rectangle the size of what is drawn, moved by [x] and [y] and spread by [blur]. */
internal fun DrawScope.softShadow(x: Dp, y: Dp, blur: Dp, alpha: Float) {
    val steps = 6
    for (step in 0 until steps) {
        // Each layer is a little larger and all are equally faint, so the edge fades outwards.
        val grow = blur.toPx() * (step + 0.5f) / steps - blur.toPx() / 2f
        drawRect(
            Color(0xFF15171C).copy(alpha = alpha / steps),
            topLeft = Offset(x.toPx() - grow, y.toPx() - grow),
            size = Size(size.width + 2 * grow, size.height + 2 * grow),
        )
    }
}

/**
 * What makes a cover a thing with thickness on a phone and a tablet: the edge of the pages
 * under it, its shadow on the page, and the light along its spine. It is drawn around and over the
 * cover and takes no room. On e-ink it stands in a thin frame instead. With a [corner], a share of the width, the pages are round at their
 * outer corners, and the spine has no light on it: a notebook's binding is a cloth of its own.
 */
fun Modifier.coverDepth(corner: Float = 0f): Modifier = drawWithContent {
    if (!castsShadow) {
        drawContent()
        return@drawWithContent coverFrame(corner)
    }
    // A cover in a row of a list is too small for the shadow of one on the shelf.
    val small = size.width < 60.dp.toPx()
    val edge = if (small) 1.dp else 2.dp
    softShadow(if (small) 2.dp else 5.dp, if (small) 3.dp else 8.dp, if (small) 4.dp else 10.dp, 0.30f)
    softShadow(edge * 2, edge * 2.5f, 3.dp, 0.22f)
    val half = 0.5.dp.toPx()
    if (corner > 0f) {
        val radius = CornerRadius(corner * size.width)
        fun pages(grow: Float) = Path().apply {
            addRoundRect(RoundRect(edge.toPx() - grow, edge.toPx() - grow, edge.toPx() + size.width + grow, edge.toPx() + size.height + grow,
                topRightCornerRadius = radius, bottomRightCornerRadius = radius))
        }
        drawPath(pages(half), Color(0xFFAEB3BD))
        drawPath(pages(-half), Color.White)
        return@drawWithContent drawContent()
    }
    drawRect(Color(0xFFAEB3BD), Offset(edge.toPx() - half, edge.toPx() - half), Size(size.width + 2 * half, size.height + 2 * half))
    drawRect(Color.White, Offset(edge.toPx() + half, edge.toPx() + half), Size(size.width - 2 * half, size.height - 2 * half))
    drawContent()
    spineLight(if (small) 3.dp else 7.dp)
}

/** The frame of a cover that casts no shadow, just inside its edges, and round where the cover is. */
private fun DrawScope.coverFrame(corner: Float) {
    val thick = 1.dp.toPx()
    val radius = CornerRadius((corner * size.width - thick / 2).coerceAtLeast(0f))
    val edge = RoundRect(thick / 2, thick / 2, size.width - thick / 2, size.height - thick / 2, topRightCornerRadius = radius, bottomRightCornerRadius = radius)
    drawPath(Path().apply { addRoundRect(edge) }, Ink, style = Stroke(thick))
}

private fun ContentDrawScope.spineLight(width: Dp) {
    val wide = width.toPx()
    drawRect(
        Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0.28f), 0.55f to Color.Black.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.26f),
            startX = 0f, endX = wide,
        ),
        size = Size(wide, size.height),
    )
}
