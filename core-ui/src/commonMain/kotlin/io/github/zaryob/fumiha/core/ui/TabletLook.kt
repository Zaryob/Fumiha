package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/*
 * What a tablet draws where a phone has its own page. A place and a size are the same on every
 * tablet. What lies on top casts a shadow on a colour screen and stands in a thin frame of ink on
 * e-ink, and there the main button is filled with ink, for a grey plane alone would not single it out.
 */

/** How a screen's main button is drawn. */
internal enum class MainButton { Ink, Plane }

/**
 * Which of them a main button is. A phone fills it with ink. A tablet lays it on the grey plane of
 * the other buttons, unless the button [inkOnTablet] asks for the ink; on [eInk] it is filled too.
 */
internal fun mainButton(tablet: Boolean, inkOnTablet: Boolean, eInk: Boolean): MainButton =
    if (!tablet || inkOnTablet || eInk) MainButton.Ink else MainButton.Plane

/** A frame of ink on e-ink alone, for what neither its colour nor a shadow sets apart there: a notice over the page. */
fun Modifier.eInkFrame(line: Dp = 2.dp, colour: Color = Ink): Modifier = if (castsShadow) this else border(line, colour)

/** How thick the line under what is chosen is, where it lies on the pale cloth. */
val ChosenClothLine = 4.dp

/** How thick the line beside a chosen row of a list is. */
val ChosenRowLine = 3.dp

/** The tone a control takes on for as long as it is pressed. */
internal val PressedTone = Color(0x1415171C)

/** The thin line a slider's ring runs on. */
val SliderLine: Color get() = if (currentLook.dark || !castsShadow) HairlineStrong else Color(0xFFC9CDD5)

/** Whether a tablet that is not e-ink is in its night look now. */
val tabletNight: Boolean get() = currentLook == TabletNightLook

/** The line a tablet's slider runs on: under a night page it is as light as by day. */
internal val RangeLine: Color get() = if (tabletNight) Color(0xFFC9CDD5) else SliderLine

/** The words of a page that has a ground of its own, and that ground: black on white, and the night look's on a tablet under a night page. */
@Composable
fun sheetInk(): Color = if (currentLook.dark && tabletLayout()) Ink else Color.Black

@Composable
fun sheetPaper(): Color = if (currentLook.dark && tabletLayout()) Paper else Color.White

/** The hue of a colour in degrees, its saturation and its lightness from 0 to 1. */
private fun hueSaturationLightness(colour: Color): Triple<Float, Float, Float> {
    val (red, green, blue) = listOf(colour.red, colour.green, colour.blue)
    val high = maxOf(red, green, blue)
    val low = minOf(red, green, blue)
    val span = high - low
    val light = (high + low) / 2f
    if (span < 0.001f) return Triple(0f, 0f, light)
    val sixth = when (high) {
        red -> (green - blue) / span + if (green < blue) 6f else 0f
        green -> (blue - red) / span + 2f
        else -> (red - green) / span + 4f
    }
    return Triple((sixth * 60f).coerceIn(0f, 360f), (span / (1f - abs(2f * light - 1f))).coerceIn(0f, 1f), light)
}

/** The line of a [cloth] on a tablet's night planes: the same hue, light enough to be seen there whichever cloth it is. */
internal fun nightLine(cloth: Color): Color {
    val (hue, saturation, _) = hueSaturationLightness(cloth)
    return Color.hsl(hue, saturation * 0.64f, 0.582f)
}

/** The ground of what is chosen on those planes, for the [line] from [nightLine]: the same hue, dark enough for light words. */
private fun nightCloth(line: Color): Color {
    val (hue, saturation, _) = hueSaturationLightness(line)
    return Color.hsl(hue, (saturation * 1.08f).coerceAtMost(1f), 0.184f)
}

/** What a line that fills up runs on. On e-ink it is lighter than a rule: an empty one must not look full. */
val TrackColour: Color get() = if (castsShadow) Hairline else PaperDeep

/** The pale tint of a cloth that what is chosen lies on, for the cloth's own colour [line]. Colour e-ink is pale itself, and has more of it. */
fun paleCloth(line: Color): Color = if (tabletNight) nightCloth(line) else line.copy(alpha = if (drawsColour && !castsShadow) 0.28f else 0.15f)

/** The side of a chosen thing its cloth line runs along: under a button or a tab, beside a row of a list. */
enum class ClothEdge { Under, Beside }

/**
 * The ground of what is chosen on a tablet: pale cloth with a line of the cloth, usually
 * [Accent], along its [edge]. The line of a button that stands alone keeps [inset] from its edges.
 * It takes no room.
 */
fun Modifier.chosenCloth(line: Color, edge: ClothEdge = ClothEdge.Under, inset: Dp = 0.dp): Modifier = drawBehind { clothGround(line, edge, inset) }

/** The same ground as [chosenCloth] draws, for what draws it itself. */
fun DrawScope.clothGround(line: Color, edge: ClothEdge = ClothEdge.Under, inset: Dp = 0.dp) {
    drawRect(Paper)
    drawRect(paleCloth(line))
    val gap = inset.toPx()
    when (edge) {
        ClothEdge.Under -> {
            val thick = ChosenClothLine.toPx()
            drawRect(line, Offset(gap, size.height - gap - thick), Size((size.width - 2 * gap).coerceAtLeast(0f), thick))
        }
        ClothEdge.Beside -> drawRect(line, Offset(gap, gap), Size(ChosenRowLine.toPx(), (size.height - 2 * gap).coerceAtLeast(0f)))
    }
}

/**
 * The ground of a field, a tile or a box that holds something: a grey plane on a tablet,
 * and elsewhere the paper in the black frame of [line] it always had.
 */
@Composable
fun Modifier.plane(line: Dp = 1.dp): Modifier =
    if (tabletLayout()) background(PaperTint) else background(Paper).border(line, Ink)

/**
 * The ground of what floats over the page, a card or a small window: on a tablet it is
 * raised as [softRaise] does it, and elsewhere it stands in the black frame of [line] it always had.
 */
@Composable
fun Modifier.raisedBox(line: Dp = 1.5.dp, shape: Shape = RectangleShape): Modifier =
    if (tabletLayout()) softRaise(shape).background(PaperLift, shape) else background(Paper, shape).border(line, Ink, shape)

/** The soft shadow of what floats over the page, without a ground of its own; a thin frame on e-ink. */
fun Modifier.softRaise(shape: Shape = RectangleShape): Modifier =
    if (!castsShadow) border(1.5.dp, Ink, shape) else shadow(12.dp, shape, clip = false, ambientColor = ClothLook.ink, spotColor = ClothLook.ink)

/** The colour of a rule between two things: thin grey on a tablet, ink elsewhere. */
@Composable
fun ruleColour(): Color = if (tabletLayout()) Hairline else Ink

/**
 * A field of [cloth] with the [pattern] of a notebook's cover printed on it, "waves" for a book:
 * the cards at the head of the library. The print is faint, since words stand on it, and fainter
 * without colours: one step of the panel's sixteen greys. The field goes on [before] and [after]
 * what it is drawn behind, and takes no room there.
 */
fun Modifier.printedCloth(cloth: Cloth, pattern: String = "waves", before: Dp = 0.dp, after: Dp = 0.dp): Modifier = drawBehind {
    inset(-before.toPx(), 0f, -after.toPx(), 0f) {
        drawRect(cloth.color)
        val across = if (pattern == "waves") 220.dp else 188.dp
        clipRect { coverPattern(pattern, cloth.color, cloth.words.copy(alpha = if (drawsColour) 0.16f else 0.10f), soft = true, across = across.toPx()) }
    }
}

/** How much of its cloth's strength a sign keeps on a dark ground, and how bright it is there. */
private const val DARK_SIGN_SATURATION = 0.455f
private const val DARK_SIGN_VALUE = 0.847f

/**
 * What a sign of [cloth] is written in on [ground]: the cloth's dark shade on a light one (see
 * [wayColour]) and a light shade of the same colour on a dark one. It is [ink] where the screen has
 * no colours and where there is no cloth.
 */
fun signColour(cloth: Cloth?, ground: Color, ink: Color, colours: Boolean = drawsColour): Color = when {
    cloth == null || !colours -> ink
    ground.luminance() >= 0.5f -> wayColour(cloth, ground, ink)
    else -> hsv(cloth.color.rgb()).let { own ->
        Color.hsv(own?.get(0)?.mod(360f) ?: 0f, (own?.get(1) ?: 0f) * DARK_SIGN_SATURATION, DARK_SIGN_VALUE)
    }
}
