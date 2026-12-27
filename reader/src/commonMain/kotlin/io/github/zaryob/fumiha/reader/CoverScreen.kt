package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState

/**
 * The book's cover, as the library draws it, for the screens that cannot reach it themselves.
 * [revision] lets the caller throw the cached pictures away when a cover changes; [load] reads one
 * by book id. Null where no cover is kept, so the screen falls back to the title on paper.
 */
data class ReaderCoverLoader(val revision: Long = 0, val load: suspend (Int) -> ImageBitmap?)

val LocalReaderCover = staticCompositionLocalOf<ReaderCoverLoader?> { null }

/**
 * The cover screen of a flip phone. While the book is read aloud it is the player and nothing else:
 * the sentence being read, the one before it pale, and Play/Pause with Next. With the reading
 * stopped it is where the reader left off: the book's cover, title, chapter and percent, and one
 * button that starts reading aloud from the saved place. Opening the phone turns the same window
 * into the open reader, and narration never stops, because it lives in the reading model.
 *
 * Either state keeps [onOpenBook] within reach, so a window wrongly taken for a cover — half of a
 * phone in split screen once looked exactly like one — can never keep anyone from the page.
 */
@Composable
fun CoverScreen(
    state: UiState,
    book: DemoBook,
    modifier: Modifier = Modifier,
    onOpenBook: () -> Unit = {},
) {
    if (state.b("r.tts")) PhoneFoldCoverListening(state, onOpenBook, modifier) else PhoneFoldCoverIdle(state, book, onOpenBook, modifier)
}
