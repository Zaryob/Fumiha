package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/*
 * The two ways out of a book on a phone held upright, back to the library and to the other open
 * books, as words in the book's own dark colour: what the reader's menu, the library's row and the
 * list of the open books share.
 */

/**
 * Whether the way back and the open books are shown in their thin form. An e-ink phone, a phone on
 * its side and an opened one have forms of their own; this is the one place that tells them apart.
 */
@Composable
fun thinWays(): Boolean = isThinWays(LocalWindowLayout.current, screenKindNow)

/** The rule behind [thinWays]. */
internal fun isThinWays(window: WindowLayout, screen: ScreenKind): Boolean =
    isPhoneLayout(window) && !window.usesSideBar && !window.isOpenedPhone && screen == ScreenKind.Colour

/** The least contrast at which words of this size can be read. */
private const val WAY_CONTRAST = 4.5f

/**
 * What a way out is written in on [ground]: the dark shade of the book's [cloth]. It is [ink] where
 * that shade could not be read, on a dark ground and where there is no book.
 */
fun wayColour(cloth: Cloth?, ground: Color, ink: Color): Color {
    val light = ground.luminance()
    if (cloth == null || light < 0.5f) return ink
    return if ((light + 0.05f) / (cloth.deep.luminance() + 0.05f) >= WAY_CONTRAST) cloth.deep else ink
}

/** Whether two ways as wide as [first] and [second] stand one under the other, since [available] does not hold them side by side with their words whole. */
fun waysStack(available: Float, first: Float, second: Float): Boolean = first + second > available

/** The most covers a pile shows. */
const val COVER_PILE = 3

/** How wide a pile of [count] covers of [width] is, each lying [lap] under the one before it. */
fun coverPileWidth(count: Int, width: Dp, lap: Dp): Dp = count.coerceIn(0, COVER_PILE).let { shown -> if (shown == 0) 0.dp else width * shown - lap * (shown - 1) }

/** Small covers one over the other, the first on top, each parted from the next by a line of the [ground] they lie on. [cover] draws one at the size it is given. */
@Composable
fun <T> CoverPile(books: List<T>, width: Dp, height: Dp, lap: Dp, ground: Color, cover: @Composable (T) -> Unit) =
    Row(horizontalArrangement = Arrangement.spacedBy(-lap)) {
        val shown = books.take(COVER_PILE)
        shown.forEachIndexed { index, book ->
            Box(
                Modifier.zIndex((shown.size - index).toFloat()).size(width, height).drawBehind {
                    if (castsShadow) softShadow(0.dp, 1.dp, 3.dp, 0.4f)
                    val line = 1.5.dp.toPx()
                    drawRect(ground, Offset(-line, -line), Size(size.width + line * 2, size.height + line * 2))
                },
            ) { cover(book) }
        }
    }

/** A line thinner to the eye than [Hairline], between rows that have no plane of their own. */
val ThinRule: Color get() = if (currentLook.dark) Hairline else Color(0xFFE4E6EA)

/** The head of the list of the open books: its name, what shutting one of them means, and the cross that shuts the list. */
@Composable
fun OpenBooksHead(title: String, note: String, close: String, closeTag: String) =
    // The note stands close under the name, in the room the cross takes below it.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((-8).dp)) {
        val shut = tr("Kapat")
        MirroredRow(Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp, end = 6.dp)) {
            Text(title, Modifier.weight(1f), color = Ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(48.dp).testTag(closeTag).semantics { contentDescription = shut }.action(close, role = Role.Button),
                contentAlignment = Alignment.Center) { Icon("close", Modifier.size(22.dp), Ink) }
        }
        Text(note, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp), color = InkSecondary, fontSize = 13.sp,
            lineHeight = 18.sp, fontFamily = UiFont)
    }

/**
 * One open book in that list. [touch] is what a touch on the book does, and the word at its end
 * shuts it. The book being read, [here], has a thin line in its colour along its edge.
 */
@Composable
fun OpenBookRow(
    title: String, place: String, here: Boolean, last: Boolean, touch: Modifier,
    shutLabel: String, shutAction: String, shutTag: String, cover: @Composable () -> Unit,
) {
    val line = Accent
    val rule = ThinRule
    val mirrored = LocalLeftHand.current
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 66.dp).drawBehind {
            val thick = 3.dp.toPx()
            if (here) drawRect(line, Offset(if (mirrored) size.width - thick else 0f, 0f), Size(thick, size.height))
            val inset = 68.dp.toPx()
            if (!last) drawRect(rule, Offset(if (mirrored) 0f else inset, size.height - 1.dp.toPx()), Size(size.width - inset, 1.dp.toPx()))
        }.padding(end = 8.dp),
    ) {
        MirroredRow(Modifier.weight(1f).then(touch).heightIn(min = 66.dp).padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            cover()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(place, color = if (here) wayColour(LocalCloth.current, Paper, Ink) else InkSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                    fontFamily = UiFont, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.heightIn(min = 48.dp).testTag(shutTag).semantics { contentDescription = shutLabel }.action(shutAction, role = Role.Button).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(tr("Kapat"), color = InkSecondary, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont,
                maxLines = 1, softWrap = false)
        }
    }
}
