package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/*
 * What a screen asks before it draws. There are three questions, and each has its own answer:
 *
 *  - which arrangement is drawn: [phoneLayout] for a phone's and [tabletLayout] for a tablet's,
 *    whatever the screen is made of;
 *  - whether a colour is drawn as that colour, [drawsColour], or as what stands for it on black and
 *    white: [onThisScreen] and [greyFor] give that, so no screen makes up its own;
 *  - whether things cast a shadow, [castsShadow], and move, [LocalMotion]: never on e-ink, where a
 *    thin line parts what a shadow would.
 */

/** What the screen is made of, as far as drawing on it goes. */
enum class ScreenKind { Colour, ColourEInk, MonoEInk }

/** The kind of a screen that is or is not e-ink, and shows or does not show colour. */
fun screenKind(eInk: Boolean, colour: Boolean): ScreenKind = when {
    !eInk -> ScreenKind.Colour
    colour -> ScreenKind.ColourEInk
    else -> ScreenKind.MonoEInk
}

/** Whether this part of the screen is laid out as a phone's: any phone, e-ink or not, held either way or opened out. */
@Composable
fun phoneLayout(): Boolean = isPhoneLayout(LocalWindowLayout.current)

/** The rule behind [phoneLayout]. A window that has not been measured yet is not a phone's. */
internal fun isPhoneLayout(window: WindowLayout): Boolean = window.isSpecified && window.isSmallScreen

/** Whether this part of the screen is laid out as a tablet's, e-ink or not. An opened folding phone is a phone. */
@Composable
fun tabletLayout(): Boolean = isTabletLayout(LocalWindowLayout.current)

/** The rule behind [tabletLayout]. A window that has not been measured yet is not a tablet's. */
internal fun isTabletLayout(window: WindowLayout): Boolean = window.isSpecified && !window.isSmallScreen

/** Whether a colour is drawn as it is; on black-and-white e-ink something stands for it. */
val drawsColour: Boolean get() = currentLook.colours

/** Whether what lies on top casts a shadow; on e-ink a thin line parts the two. */
val castsShadow: Boolean get() = currentLook.shadows

private fun grey(tone: Int, deep: Int) = Cloth(Color(tone, tone, tone), Color(deep, deep, deep))

/**
 * The greys that stand for the cloths, each a tone a panel of sixteen greys has. White words can be
 * read on all of them but the lightest, as on the cloths.
 */
private val greyCloths = mapOf(
    ClothCoal to grey(0x11, 0x00),
    ClothNight to grey(0x22, 0x11),
    ClothTile to grey(0x33, 0x22),
    ClothPlum to grey(0x44, 0x22),
    ClothSea to grey(0x55, 0x33),
    ClothPine to grey(0x66, 0x44),
    ClothBrick to grey(0x74, 0x55),
    ClothSaffron to grey(0xCC, 0x88),
)

/** The grey as light as this colour is to the eye, as see-through as it was. */
fun greyFor(color: Color): Color = (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue).let { Color(it, it, it, color.alpha) }

/** The grey that stands for this cloth on black-and-white e-ink. */
fun greyFor(cloth: Cloth): Cloth = greyCloths[cloth] ?: Cloth(greyFor(cloth.color), greyFor(cloth.deep))

/** This colour as the screen in use shows it. */
fun Color.onThisScreen(): Color = if (drawsColour) this else greyFor(this)

/** This cloth as the screen in use shows it. */
fun Cloth.onThisScreen(): Cloth = if (drawsColour) this else greyFor(this)

private val noColourPicture = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * The filter a picture — a cover, a figure in a book — is drawn through: on black-and-white e-ink
 * its colours become the greys of its own light, and on any other screen it is left as it is.
 */
val pictureFilter: ColorFilter? get() = if (drawsColour) null else noColourPicture

/**
 * Whether the four highlight colours are four greys here: on every black-and-white e-ink screen. They have no names there, only their order from the lightest to the darkest.
 */
val highlightsInGrey: Boolean get() = screenKindNow == ScreenKind.MonoEInk

/**
 * The greys of the highlights on a light page, from the lightest. Each is a tone a panel of sixteen
 * greys has, so none is dithered. The darkest is as dark as the ink of the lists can be read on.
 */
val HighlightGreys = listOf(Color(0xFFDDDDDD), Color(0xFFCCCCCC), Color(0xFFAAAAAA), Color(0xFF888888))

/** The same on a night page, where the words are light: again from the lightest, and none too light for them. */
val HighlightNightGreys = listOf(Color(0xFF666666), Color(0xFF555555), Color(0xFF444444), Color(0xFF333333))

/** The grey of highlight colour [index]; a mark kept without a colour takes the first. */
fun highlightGrey(index: Int, night: Boolean = false): Color = (if (night) HighlightNightGreys else HighlightGreys).let { it.getOrElse(index) { _ -> it[0] } }

/**
 * The line of a frame round words in highlight colour [index]. On black-and-white e-ink it is that highlight's
 * grey; with colours off ([colours]) or none kept it is as dark as the words. The highlights' own thin
 * tints would be lost in a line, so it takes the full colour they are laid from.
 */
fun boxMarkColour(index: Int, colours: Boolean, night: Boolean = false): Color = when {
    highlightsInGrey -> highlightGrey(index, night)
    !colours || index !in BoxMarkColours.indices -> if (night) Color.White else Color.Black
    else -> BoxMarkColours[index]
}

private val BoxMarkColours = listOf(Color(0xFFD4A017), Color(0xFF2E5E8E), Color(0xFF3D7051), Color(0xFFB5527A))

/** What to lay thinly over a page, black on a light one and white on a dark one, for its ground to take that grey while its words stay. */
fun highlightVeil(index: Int, night: Boolean): Color = highlightGrey(index, night).let { if (night) Color.White.copy(alpha = it.red) else Color.Black.copy(alpha = 1f - it.red) }

/**
 * How each of the four monochrome e-ink highlight tones tells itself apart beyond its grey fill:
 * neighbouring greys look close on a 16-level panel, so each tone also carries a distinct bottom mark.
 */
enum class GreyHighlightEdge { THIN, DASHED, SOLID, HEAVY }

fun greyHighlightEdge(index: Int): GreyHighlightEdge = when (index) {
    1 -> GreyHighlightEdge.DASHED
    2 -> GreyHighlightEdge.SOLID
    3 -> GreyHighlightEdge.HEAVY
    else -> GreyHighlightEdge.THIN
}

/** Draws the distinguishing bottom edge for grey highlight tone [index] in [color]. */
fun DrawScope.drawGreyHighlightEdge(index: Int, color: Color) {
    val edge = greyHighlightEdge(index)
    val stroke = when (edge) {
        GreyHighlightEdge.THIN -> 1.dp.toPx()
        GreyHighlightEdge.DASHED -> 1.5.dp.toPx()
        GreyHighlightEdge.SOLID -> 2.dp.toPx()
        GreyHighlightEdge.HEAVY -> 3.dp.toPx()
    }
    val y = size.height - stroke / 2f
    val effect = if (edge == GreyHighlightEdge.DASHED) {
        PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 2.5.dp.toPx()))
    } else null
    drawLine(
        color = color,
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = stroke,
        pathEffect = effect,
    )
}
