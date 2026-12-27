package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

/*
 * What a screen asks before it draws. There are three questions, and each has its own answer:
 *
 *  - which arrangement is drawn: [phoneLayout] for a phone's, whatever its screen is made of, and
 *    [wearsCloth] for the parts that do not ask how large the window is;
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
fun phoneLayout(): Boolean = isPhoneLayout(currentLook, LocalWindowLayout.current)

/** The rule behind [phoneLayout]. A window that has not been measured yet is not a phone's. */
internal fun isPhoneLayout(look: Look, window: WindowLayout): Boolean = look.clothed && window.isSpecified && window.isSmallScreen

/** Whether the app wears its own face, covers and cloths here; an e-ink tablet does not yet. */
val wearsCloth: Boolean get() = currentLook.clothed

/** Whether a colour is drawn as it is; on black-and-white e-ink something stands for it. */
val drawsColour: Boolean get() = currentLook.colours

/** Whether what lies on top casts a shadow; on e-ink a thin line parts the two. */
val castsShadow: Boolean get() = currentLook.shadows

/** The lines a cloth is told by on a screen without colours, beside its grey. */
enum class Weave { Plain, Level, Upright, Rising, Falling, Crossed, Dotted }

private fun grey(tone: Int, deep: Int, weave: Weave) = Cloth(Color(tone, tone, tone), Color(deep, deep, deep), weave)

/** The greys that stand for the cloths. White words can be read on all of them but the lightest, as on the cloths. */
private val greyCloths = mapOf(
    ClothCoal to grey(0x26, 0x16, Weave.Plain),
    ClothNight to grey(0x38, 0x22, Weave.Upright),
    ClothTile to grey(0x48, 0x2C, Weave.Rising),
    ClothPlum to grey(0x50, 0x34, Weave.Crossed),
    ClothSea to grey(0x5C, 0x3A, Weave.Level),
    ClothPine to grey(0x64, 0x40, Weave.Falling),
    ClothBrick to grey(0x70, 0x48, Weave.Dotted),
    ClothSaffron to grey(0xC8, 0x8C, Weave.Plain),
)

/** The grey as light as this colour is to the eye, as see-through as it was. */
fun greyFor(color: Color): Color = (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue).let { Color(it, it, it, color.alpha) }

/** The grey and the lines that stand for this cloth on black-and-white e-ink. */
fun greyFor(cloth: Cloth): Cloth = greyCloths[cloth] ?: Cloth(greyFor(cloth.color), greyFor(cloth.deep), cloth.weave)

/** Whether greys stand for the colours here. An e-ink tablet, which does not wear the cloths yet, draws what it always did. */
private val takesGreys: Boolean get() = !drawsColour && wearsCloth

/** This colour as the screen in use shows it. */
fun Color.onThisScreen(): Color = if (!takesGreys) this else greyFor(this)

/** This cloth as the screen in use shows it. */
fun Cloth.onThisScreen(): Cloth = if (!takesGreys) this else greyFor(this)

/** A plain field of [cloth], such as one to choose a colour by: with its lines where there is no colour to tell it by. */
fun Modifier.clothSample(cloth: Cloth): Modifier = drawBehind {
    drawRect(cloth.color)
    weave(cloth)
}

private fun DrawScope.weave(cloth: Cloth) {
    val apart = 6.dp.toPx()
    val thick = 1.25.dp.toPx()
    val thread = cloth.words
    fun level() { var y = apart / 2; while (y < size.height) { drawRect(thread, Offset(0f, y), Size(size.width, thick)); y += apart } }
    fun upright() { var x = apart / 2; while (x < size.width) { drawRect(thread, Offset(x, 0f), Size(thick, size.height)); x += apart } }
    fun slanted(rising: Boolean) {
        var x = -size.height
        while (x < size.width) {
            drawLine(thread, Offset(x, if (rising) size.height else 0f), Offset(x + size.height, if (rising) 0f else size.height), thick)
            x += apart * 1.4f
        }
    }
    clipRect {
        when (cloth.weave) {
            Weave.Plain -> Unit
            Weave.Level -> level()
            Weave.Upright -> upright()
            Weave.Crossed -> { level(); upright() }
            Weave.Rising -> slanted(true)
            Weave.Falling -> slanted(false)
            Weave.Dotted -> {
                var y = apart / 2
                while (y < size.height) {
                    var x = apart / 2
                    while (x < size.width) { drawCircle(thread, thick, Offset(x, y)); x += apart }
                    y += apart
                }
            }
        }
    }
}

/**
 * Whether the four highlight colours are four greys here: on every black-and-white e-ink screen, a
 * tablet's too. They have no names there, only their order from the lightest to the darkest.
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

/** What to lay thinly over a page, black on a light one and white on a dark one, for its ground to take that grey while its words stay. */
fun highlightVeil(index: Int, night: Boolean): Color = highlightGrey(index, night).let { if (night) Color.White.copy(alpha = it.red) else Color.Black.copy(alpha = 1f - it.red) }
