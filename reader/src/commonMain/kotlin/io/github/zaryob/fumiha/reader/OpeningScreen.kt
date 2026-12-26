package io.github.zaryob.fumiha.reader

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.ClothLook
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.coverDepth
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_opening
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/**
 * What stands on the screen while a book is being opened: which book it is, and the way to give it
 * up, which leads back to the library without asking. On a phone and a colour tablet the book's
 * cover lies on its own cloth; e-ink has the words alone, in ink on paper.
 */
@Composable
internal fun OpeningScreen(state: UiState, modifier: Modifier = Modifier) {
    val book = state.books.firstOrNull { it.id == state.i("r.book") }
    val title = book?.t.orEmpty()
    val author = book?.a.orEmpty()
    val opening = stringResource(Res.string.reader_opening)
    val giveUp = tr("Vazgeç")
    if (book == null || LocalEInk.current) {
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
    val cloth = bookCloth(book.id)
    val loader = LocalReaderCover.current
    val cover by produceState<ImageBitmap?>(null, loader, book.id) { value = loader?.load(book.id) }
    BoxWithConstraints(modifier.fillMaxSize().background(cloth.color).testTag("reader-opening")) {
        // The cover keeps the smaller share of a short window, so the name and the way out stay in view.
        val artHeight = (maxHeight * 0.4f).coerceAtMost(238.dp)
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            cover?.let { picture ->
                Image(picture, null, contentScale = ContentScale.Fit,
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
            ) { Text(giveUp, color = ClothLook.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont) }
        }
    }
}
