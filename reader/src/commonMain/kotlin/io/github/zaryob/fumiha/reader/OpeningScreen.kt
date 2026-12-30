package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.clothWaves
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.ClothLook
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.coverDepth
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_opening
import io.github.zaryob.fumiha.reader.resources.reader_opening_short
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/**
 * What stands on the screen while a book is being opened: which book it is, and the way to give it
 * up, which leads back to the library without asking. The book's cover lies on its own
 * cloth, and on paper on e-ink.
 */
@Composable
fun OpeningScreen(state: UiState, modifier: Modifier = Modifier) {
    val book = state.books.firstOrNull { it.id == state.i("r.book") }
    val title = book?.t.orEmpty()
    val author = book?.a.orEmpty()
    val opening = stringResource(Res.string.reader_opening)
    val giveUp = tr("Vazgeç")
    if (book == null) {
        Column(
            modifier.fillMaxSize().padding(24.dp).testTag("reader-opening"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            if (title.isNotEmpty()) Text(title, color = Ink, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold,
                fontFamily = TitleFont, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (author.isNotEmpty()) Text(author, color = Ink, fontSize = 15.sp, textAlign = TextAlign.Center, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text(opening, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            T(giveUp, "libDirect", Modifier.testTag("reader-opening-cancel"))
        }
        return
    }
    // A dark field over the whole screen, gone a moment later, stays behind the first page of an e-ink panel: there the same is on paper.
    val cloth = if (castsShadow) bookCloth(book.id) else Cloth(Paper, Ink)
    val loader = LocalReaderCover.current
    val cover by produceState<ImageBitmap?>(null, loader, book.id) { value = loader?.load(book.id) }
    if (phoneReader()) {
        // On a phone the way out is a wide button at the foot, where the thumb is.
        BoxWithConstraints(modifier.fillMaxSize().intoEdges(cloth.color).background(cloth.color).then(if (castsShadow) Modifier.clothWaves(cloth.words) else Modifier).testTag("reader-opening")) {
            val artHeight = (maxHeight * 0.4f).coerceAtMost(238.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
                    cover?.let { picture ->
                        Image(picture, null, contentScale = ContentScale.Fit, colorFilter = io.github.zaryob.fumiha.core.ui.pictureFilter,
                            modifier = Modifier.height(artHeight).aspectRatio(picture.width.toFloat() / picture.height.coerceAtLeast(1)).coverDepth())
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (title.isNotEmpty()) Text(title, color = cloth.words, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = UiFont, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (author.isNotEmpty()) Text(author, color = cloth.words, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont,
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(stringResource(Res.string.reader_opening_short), color = cloth.words, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
                }
                val dispatch = LocalDispatch.current
                PhoneFootRow { PhoneFootButton(giveUp, main = false, tag = "reader-opening-cancel") { dispatch("libDirect") } }
            }
        }
        return
    }
    val tablet = tabletLayout()
    BoxWithConstraints(modifier.fillMaxSize().intoEdges(cloth.color).background(cloth.color).then(if (tablet) Modifier.clothWaves(cloth.words) else Modifier).testTag("reader-opening")) {
        if (tablet && maxHeight >= OpeningDrawnFrom * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            TabletOpening(title, author, opening, giveUp, cover, openingCoverHeight(maxHeight), cloth)
            return@BoxWithConstraints
        }
        // The cover keeps the smaller share of a short window, so the name and the way out stay in view.
        val artHeight = (maxHeight * 0.4f).coerceAtMost(238.dp)
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            cover?.let { picture ->
                Image(picture, null, contentScale = ContentScale.Fit, colorFilter = io.github.zaryob.fumiha.core.ui.pictureFilter,
                    modifier = Modifier.height(artHeight).aspectRatio(picture.width.toFloat() / picture.height.coerceAtLeast(1)).coverDepth())
                Spacer(Modifier.height(12.dp))
            }
            if (title.isNotEmpty()) Text(title, color = cloth.words, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = TitleFont, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (author.isNotEmpty()) Text(author, color = cloth.words, fontSize = 15.sp, fontFamily = UiFont, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Text(opening, color = cloth.words, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.heightIn(min = 48.dp).background(Color.White).testTag("reader-opening-cancel")
                    .action("libDirect", role = Role.Button).padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) { Text(giveUp, color = if (tablet && cloth.words == Color.White) cloth.deep else ClothLook.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont) }
        }
    }
}

/**
 * The opening page of a tablet. The words and the button take the room they need first and the cover
 * what is left of it, up to [coverHeight], so nothing is cut in a low window or in large type.
 */
@Composable
private fun TabletOpening(title: String, author: String, opening: String, giveUp: String, cover: ImageBitmap?, coverHeight: Dp, cloth: Cloth) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = AboveTheMiddle,
    ) {
        cover?.let { picture ->
            Image(picture, null, contentScale = ContentScale.Fit, colorFilter = io.github.zaryob.fumiha.core.ui.pictureFilter,
                modifier = Modifier.weight(1f, fill = false).heightIn(max = coverHeight)
                    .aspectRatio(picture.width.coerceAtLeast(1).toFloat() / picture.height.coerceAtLeast(1)).coverDepth())
            Spacer(Modifier.height(38.3.dp))
        }
        if (title.isNotEmpty()) Text(title, color = cloth.words, fontSize = 31.3.sp, lineHeight = 38.3.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = TitleFont, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (title.isNotEmpty() && author.isNotEmpty()) Spacer(Modifier.height(3.5.dp))
        if (author.isNotEmpty()) Text(author, color = cloth.words, fontSize = 18.3.sp, lineHeight = 26.1.sp, fontFamily = UiFont,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(22.6.dp))
        Text(opening, color = cloth.words, fontSize = 18.3.sp, lineHeight = 26.1.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(29.6.dp))
        Box(
            Modifier.widthIn(min = 191.dp).heightIn(min = 52.dp).background(Color.White).testTag("reader-opening-cancel")
                .action("libDirect", role = Role.Button).padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) { Text(giveUp, color = if (cloth.words == Color.White) cloth.deep else ClothLook.ink, fontSize = 16.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont) }
    }
}

/** The lowest window the tablet's opening page is laid out in, at the usual size of type; a lower one keeps the smaller type and cover. */
internal val OpeningDrawnFrom = 480.dp

/** How high the cover on a tablet's opening page may be in a window [window] high: as drawn upright, and the drawn share of a tablet on its side. */
internal fun openingCoverHeight(window: Dp): Dp = (window * 0.367f).coerceAtMost(390.dp)

/** Where a tablet's opening page starts when [free] is left over: its middle lies [lift] above the window's, and never past the top. */
internal fun openingTop(free: Int, lift: Int): Int = (free / 2 - lift).coerceAtLeast(0)

/** Stacks its parts with their middle a little above the middle of the window, as far as there is room. */
private object AboveTheMiddle : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var y = openingTop(totalSize - sizes.sum(), 60.dp.roundToPx())
        sizes.forEachIndexed { index, size ->
            outPositions[index] = y
            y += size
        }
    }
}
