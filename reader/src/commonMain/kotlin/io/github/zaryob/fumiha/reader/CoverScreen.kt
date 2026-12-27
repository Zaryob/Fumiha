package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_cover_open
import io.github.zaryob.fumiha.reader.resources.reader_cover_start
import io.github.zaryob.fumiha.reader.resources.reader_single_next
import io.github.zaryob.fumiha.reader.resources.tools_speech_making
import io.github.zaryob.fumiha.reader.resources.tools_speech_pause
import io.github.zaryob.fumiha.reader.resources.tools_speech_resume
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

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
    if (foldSpeechForm()) {
        if (state.b("r.tts")) PhoneFoldCoverListening(state, onOpenBook, modifier) else PhoneFoldCoverIdle(state, book, onOpenBook, modifier)
        return
    }
    val ground = coverGround(state)
    val ink = coverInk(state)
    Column(modifier.fillMaxSize().background(ground)) {
        if (state.b("r.tts")) {
            CoverListening(state, Modifier.weight(1f).fillMaxWidth().testTag("cover-listening"))
        } else {
            CoverWhereLeftOff(
                state, book, onOpenBook,
                Modifier.weight(1f).fillMaxWidth().testTag("cover-idle"),
            )
        }
        Text(
            stringResource(Res.string.reader_cover_open),
            color = ink.copy(alpha = 0.55f),
            fontSize = 13.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .clickable(onClick = onOpenBook)
                // With its line of text, a target of at least 48 dp.
                .padding(vertical = 16.dp)
                .testTag("cover-open-book"),
        )
    }
}

@Composable
private fun CoverListening(state: UiState, modifier: Modifier) {
    val ink = coverInk(state)
    val paused = state.b("r.ttsPaused")
    // A larger system font gets a taller row, as the speech bar does, so its labels stay whole.
    val controlsHeight = if (LocalDensity.current.fontScale > 1.3f) 84.dp else 64.dp
    Column(modifier) {
        SpokenSentence(state, Modifier.weight(1f).fillMaxWidth())
        Row(
            Modifier.fillMaxWidth().height(controlsHeight).padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpeechButton(
                icon = if (paused) "play" else "pause",
                label = stringResource(
                    if (paused) Res.string.tools_speech_resume
                    else if (state.b("r.ttsWaiting")) Res.string.tools_speech_making
                    else Res.string.tools_speech_pause,
                ),
                action = "ttsPause",
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("cover-play"),
                main = true,
                ink = ink,
            )
            SpeechButton(
                icon = "nextch",
                label = stringResource(Res.string.reader_single_next),
                action = "ttsSkip:1",
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("cover-next"),
                ink = ink,
            )
        }
    }
}

@Composable
private fun CoverWhereLeftOff(
    state: UiState,
    book: DemoBook,
    onOpenBook: () -> Unit,
    modifier: Modifier,
) {
    val ink = coverInk(state)
    val card = if (state.readingBackground() == "night") Color(0xFF1E1E1E) else Paper
    val loader = LocalReaderCover.current
    val cover by produceState<ImageBitmap?>(null, loader, book.id) { value = loader?.load(book.id) }
    val title = book.t.ifBlank { book.filename }
    val page = state.i("r.page")
    val count = state.document.pages.coerceAtLeast(1)
    val progress = if (state.b("r.epub")) state.i("r.progress") else (page * 100f / count).roundToInt()
    val chapter = chapterLabel(state, page)
    BoxWithConstraints(modifier) {
        // The cover keeps the smaller share of a short window, so the title and the button stay in view.
        val artHeight = (maxHeight * 0.42f).coerceAtMost(maxWidth * 1.2f)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The cover and the title are the other way to the page: a tap opens the book.
            CoverArt(
                title, cover, ink, card,
                Modifier.height(artHeight).aspectRatio(2f / 3f).clickable(onClick = onOpenBook),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                title,
                color = ink,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = TitleFont,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("cover-title").clickable(onClick = onOpenBook),
            )
            if (chapter.isNotEmpty()) {
                Text(
                    chapter,
                    color = ink.copy(alpha = 0.62f),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("cover-chapter"),
                )
            }
            Text(
                percent(progress),
                color = ink.copy(alpha = 0.62f),
                fontSize = 14.sp,
                modifier = Modifier.testTag("cover-percent"),
            )
            Spacer(Modifier.height(4.dp))
            SpeechButton(
                icon = "speak",
                label = stringResource(Res.string.reader_cover_start),
                action = "tts",
                // A larger system font gets a taller button, as the speech bar does.
                modifier = Modifier.fillMaxWidth()
                    .height(if (LocalDensity.current.fontScale > 1.3f) 76.dp else 56.dp)
                    .testTag("cover-read"),
                main = true,
                ink = ink,
            )
        }
    }
}

/** The cover picture in a thin frame, or the title set on paper while no picture is kept. */
@Composable
private fun CoverArt(title: String, cover: ImageBitmap?, ink: Color, card: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier.clip(shape).background(card).border(1.dp, ink.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(cover, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            Column(
                Modifier.fillMaxSize().padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.width(1.dp).height(28.dp).background(ink.copy(alpha = 0.35f)))
                Text(
                    title,
                    color = ink,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontFamily = TitleFont,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

private fun coverGround(state: UiState): Color = when (state.readingBackground()) {
    "night" -> Color(0xFF121212)
    "sepia" -> Color(0xFFF6EFE2)
    else -> Paper
}

private fun coverInk(state: UiState): Color =
    if (state.readingBackground() == "night") Color(0xFFC2C0BA) else Ink
