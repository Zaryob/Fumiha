package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothLook
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.NightLook
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.ruleColour

/** The room the reader's top bar leaves over and under what stands in it. */
internal val TopBarPadding = 4.dp

/** The cloth the open book's tab lies on, on a tablet; null on every other screen, where a line marks the tab. */
@Composable
internal fun openTabCloth(): Cloth? = if (tabletLayout()) LocalCloth.current ?: Cloth(Ink, Ink) else null

/** The open book's tab filled with its [cloth], from the head of the bar down to the foot of the tab. It takes no room. */
internal fun Modifier.clothTab(cloth: Cloth): Modifier = drawBehind {
    val over = TopBarPadding.toPx()
    drawRect(cloth.color, Offset(0f, -over), Size(size.width, size.height + over))
}

/** Where a book's name begins in its tab on a tablet, past the stripe of a closed one, and how wide a closed one's may be before it goes on to a second line. */
internal val TabTitleEdge = 21.dp
internal val StripedTitle = 113.dp

/** The stripe before a closed book's name in its tab, in that book's [colour]. It takes no room. */
internal fun Modifier.tabStripe(colour: Color): Modifier = drawBehind {
    val high = 28.dp.toPx()
    drawRect(colour, Offset(8.dp.toPx(), (size.height - high) / 2f), Size(6.dp.toPx(), high))
}

/** Cuts a scrolled row off at its two ends and not over it, so the open tab reaches the head of the bar. */
internal fun Modifier.clipToSides(): Modifier = drawWithContent {
    clipRect(top = -TopBarPadding.toPx(), bottom = size.height) { this@drawWithContent.drawContent() }
}

/** The line over the speech bar: grey on a tablet, under a night page as dark a grey as the bar's, and the bar's [ink] elsewhere. */
@Composable
internal fun speechRule(ink: Color, night: Boolean): Color =
    if (!tabletLayout()) ink else if (night) NightLook.hairlineStrong else ruleColour()

/** The open page's button in the speech bar, on a tablet: pale cloth hanging from a line of the cloth. */
internal fun Modifier.clothButton(line: Color): Modifier = drawBehind {
    drawRect(paleCloth(line))
    drawRect(line, Offset(size.width * .12f, 0f), Size(size.width * .76f, 4.dp.toPx()))
}

/** The two letters of the look in the interface's heavy type, in the place and the room of the sign they stand for. */
@Composable
internal fun LookLetters(ink: Color, room: Dp) = Box(Modifier.size(room), contentAlignment = Alignment.Center) {
    Text("Aa", color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, maxLines = 1, softWrap = false)
}

/** The shadow of the round pen button resting over a book in the book's own [cloth], on a tablet that is not e-ink; none elsewhere. */
@Composable
internal fun Modifier.penButtonShadow(cloth: Cloth?): Modifier = if (cloth != null && castsShadow && tabletLayout()) drawBehind {
    castRound(7.dp, 17.dp, 0.25f)
    castRound(2.dp, 5.dp, 0.3f)
} else this

/** A round thing's shadow, moved [down] and fading over [blur] on both sides of its edge; straight under it wherever on the screen it stands. */
private fun DrawScope.castRound(down: Dp, blur: Dp, alpha: Float) {
    val radius = size.minDimension / 2
    val reach = radius + blur.toPx()
    val at = Offset(center.x, center.y + down.toPx())
    fun stop(from: Float, share: Float) = ((radius + from * blur.toPx()) / reach).coerceIn(0f, 1f) to ClothLook.ink.copy(alpha = alpha * share)
    drawCircle(Brush.radialGradient(stop(-1f, 1f), stop(-.5f, .84f), stop(0f, .5f), stop(.5f, .16f), stop(1f, 0f), center = at, radius = reach), reach, at)
}

/** The ring round the pen button; where a tablet's button in its [cloth] has a shadow, that stands in its place. */
@Composable
internal fun Modifier.penButtonRing(cloth: Cloth?, line: Dp, colour: Color): Modifier =
    if (cloth != null && castsShadow && tabletLayout()) this else border(line, colour, CircleShape)
