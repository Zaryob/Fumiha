package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.coverDepth
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.learnBookCloth
import io.github.zaryob.fumiha.core.ui.motionSpec
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.wavedCloth
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.chapterHeading
import io.github.zaryob.fumiha.state.screenPages
import org.jetbrains.compose.resources.stringResource

/*
 * Reading aloud on a phone that folds: the two halves of one that lies half folded on a table, and
 * the small screen on the outside of one that is shut.
 */

/** Whether the folding phone's own forms are drawn; an e-ink screen keeps the plain ones. */
@Composable
internal fun foldSpeechForm(): Boolean = currentLook.shadows && !LocalEInk.current

/** The paper and the ink of what is drawn beside a page, dark with a night page. */
private class SpeechTones(night: Boolean) {
    val ground = if (night) Color(0xFF121212) else Paper
    val plane = if (night) Color(0xFF1E1E1E) else PaperTint
    val key = if (night) Color(0xFF2B2B2B) else Paper
    val ink = if (night) Color(0xFFC2C0BA) else Ink
    val pale = if (night) Color(0xFF8C867C) else Color(0xFF767B86)
}

/** The sizes the spoken sentence and the one before it are set in. */
internal class SentenceSizes(val size: Float, val line: Float, val before: Float, val beforeLine: Float, val gap: Dp, val beforeLines: Int)

/** Read from across a table. */
internal val TabletopSentence = SentenceSizes(27f, 41f, 17f, 26f, 18.dp, 2)

/** On the small outer screen. */
internal val CoverSentence = SentenceSizes(20f, 30f, 14f, 20f, 12.dp, 2)

/**
 * The sentence being read, from the left edge as the book is set, with the one before it pale above
 * it. A long one is set smaller until it fits.
 */
@Composable
internal fun PhoneFoldSentence(state: UiState, sizes: SentenceSizes, modifier: Modifier, align: Alignment = Alignment.CenterStart) {
    val sentence = state.s("r.ttsFull").ifEmpty { state.s("r.ttsSentence") }
    val previous = state.s("r.ttsPrev")
    val tones = SpeechTones(state.readingBackground() == "night")
    BoxWithConstraints(modifier, contentAlignment = align) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        fun style(size: Float) = TextStyle(fontSize = size.sp, lineHeight = (sizes.line / sizes.size).em, fontFamily = FontFamily.Serif,
            // Every line is as high as it is asked to be, the first and the last too.
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
        // The pale lines may take this much; the sentence has the rest.
        val taken = if (previous.isEmpty()) 0f else with(density) { sizes.beforeLine.sp.toPx() * sizes.beforeLines + sizes.gap.toPx() }
        val size = remember(sentence, constraints, taken) {
            val room = constraints.maxHeight - taken
            generateSequence(sizes.size) { it - 1f }.takeWhile { it > 13f }
                .firstOrNull { measurer.measure(sentence, style(it), constraints = Constraints(maxWidth = constraints.maxWidth)).size.height <= room } ?: 13f
        }
        Column(verticalArrangement = Arrangement.spacedBy(sizes.gap)) {
            if (previous.isNotEmpty()) BasicText(previous, maxLines = sizes.beforeLines, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = tones.pale, fontSize = sizes.before.sp, lineHeight = sizes.beforeLine.sp, fontFamily = FontFamily.Serif,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)))
            // One sentence gives way to the next softly.
            androidx.compose.animation.Crossfade(sentence to size, animationSpec = motionSpec(Motion.SHORT, Motion.Standard)) { (shown, shownSize) ->
                BasicText(shown, style = style(shownSize).copy(color = tones.ink))
            }
        }
    }
}

/**
 * The lower half of a phone lying half folded on a table: which book is read and where, the way
 * between one sentence and the page, the speed, and the four keys, each large enough to be found
 * without looking. The speech's settings take the half while they are open.
 */
@Composable
internal fun PhoneFoldSpeechKeys(state: UiState, modifier: Modifier) {
    val tones = SpeechTones(state.readingBackground() == "night")
    val book = state.books.firstOrNull { it.id == state.i("r.book") }
    val corner = roundCornerRoom()
    Box(modifier.fillMaxSize().registerOverlayBounds("ttsBar").background(tones.plane).consumeBackgroundTaps()) {
        if (state.b("r.ttsOptions")) {
            Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState()).padding(bottom = corner).testTag("tts-bar")) { PhoneSpeechOptions(state) }
            return@Box
        }
        Column(Modifier.fillMaxSize().padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = maxOf(22.dp, corner)).testTag("tts-bar"),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 62.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (book != null) FoldBookCover(book, Modifier.size(44.dp, 62.dp), 9.sp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(book?.t.orEmpty(), color = tones.ink, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val place = "${readingPlace(state)} / ${state.screenPages}"
                    Text(listOf(chapterName(state), place).filter { it.isNotEmpty() }.joinToString(" · "), color = tones.ink, fontSize = 14.sp, lineHeight = 18.sp,
                        fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val single = state.b("r.ttsSingle")
                val shown = stringResource(if (single) Res.string.tools_speech_page else Res.string.tools_speech_single_short)
                MirroredRow(Modifier.height(52.dp).background(tones.key).action("tog:r.ttsSingle", role = Role.Button).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (single) Icon("page", Modifier.size(20.dp), tones.ink)
                    else Text("Aa", color = tones.ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, maxLines = 1)
                    Text(shown, color = tones.ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
                }
                val speed = speedText(state.n("r.speed", 1.0))
                val options = stringResource(Res.string.tools_speech_options)
                Box(Modifier.height(52.dp).background(tones.key).semantics { contentDescription = "$options, $speed" }
                    .action("tog:r.ttsOptions", role = Role.Button).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(speed, color = tones.ink, fontSize = 17.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, maxLines = 1)
                }
            }
            val paused = state.b("r.ttsPaused")
            MirroredRow(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                FoldKey("prevch", stringResource(Res.string.reader_speech_back), stringResource(Res.string.tools_speech_previous), "ttsSkip:-1", tones, Modifier.weight(1f))
                FoldKey(if (paused) "play" else "pause", speechPauseWord(state), null, "ttsPause", tones, Modifier.weight(1.7f).testTag("tts-play-pause"), main = true)
                FoldKey("nextch", stringResource(Res.string.reader_speech_ahead), stringResource(Res.string.tools_speech_next), "ttsSkip:1", tones, Modifier.weight(1f))
                FoldKey("stop", stringResource(Res.string.tools_speech_finish), null, "tts", tones, Modifier.weight(0.8f))
            }
        }
    }
}

/** What the key that holds the speech says: to go on, to hold, or that the next words are still being made. */
@Composable
private fun speechPauseWord(state: UiState): String = stringResource(
    if (state.b("r.ttsPaused")) Res.string.tools_speech_resume
    else if (state.b("r.ttsWaiting")) Res.string.tools_speech_making
    else Res.string.tools_speech_pause,
)

/** One key of the half on the table: a sign over its word on a plane of its own. */
@Composable
private fun FoldKey(icon: String, word: String, whole: String?, action: String, tones: SpeechTones, modifier: Modifier, main: Boolean = false) {
    val ink = if (main) tones.ground else tones.ink
    Column(
        modifier.fillMaxHeight().background(if (main) tones.ink else tones.key).semantics { contentDescription = whole ?: word }.action(action, role = Role.Button),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(if (main) 44.dp else 32.dp), ink)
        Text(word, color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The chapter being read by its own name, or by its number where it has none. */
@Composable
private fun chapterName(state: UiState): String {
    val chapter = chapterHeading(state.document.chapters, state.i("r.page")) ?: return ""
    return chapter.title.ifEmpty { stringResource(Res.string.reader_chapter_number, chapter.number) }
}

/** The book's cover standing as a book, or its name on its cloth while no picture is kept. */
@Composable
private fun FoldBookCover(book: DemoBook, modifier: Modifier, type: TextUnit) {
    val loader = LocalReaderCover.current
    val cover by produceState<ImageBitmap?>(null, loader, book.id) { value = loader?.load(book.id) }
    LaunchedEffect(cover) { cover?.let { learnBookCloth(book.id, it) } }
    val cloth = bookCloth(book.id)
    Box(modifier.coverDepth().background(if (cover == null) cloth.deep else PaperLift)) {
        cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            ?: Text(book.t.ifBlank { book.filename }, Modifier.padding(8.dp), color = Color.White, fontSize = type, lineHeight = type * 1.2f,
                fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** Where the reader left off, on the outer screen: the book on the cloth of its own cover, and the two ways on. */
@Composable
internal fun PhoneFoldCoverIdle(state: UiState, book: DemoBook, onOpenBook: () -> Unit, modifier: Modifier) {
    val cloth = bookCloth(book.id)
    val button = if (cloth.words == Color.White) cloth.deep else cloth.words
    val progress = if (state.b("r.epub")) state.i("r.progress") else state.i("r.page") * 100 / state.document.pages.coerceAtLeast(1)
    val corner = roundCornerRoom()
    BoxWithConstraints(modifier.fillMaxSize().wavedCloth(cloth.color, cloth.words).testTag("cover-idle")) {
        // The cover gives way on a low screen, so that both buttons stay in sight.
        val tall = (maxHeight - 206.dp - corner).coerceIn(84.dp, 171.dp)
        Column(Modifier.fillMaxSize().padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = maxOf(20.dp, corner))) {
            MirroredRow(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
                FoldBookCover(book, Modifier.size(tall * (122f / 171f), tall).clickable(onClick = onOpenBook), 14.sp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(book.t.ifBlank { book.filename }, Modifier.testTag("cover-title").clickable(onClick = onOpenBook), color = cloth.words, fontSize = 23.sp,
                        lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, letterSpacing = (-0.3).sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val chapter = chapterName(state)
                    if (chapter.isNotEmpty()) Text(chapter, Modifier.testTag("cover-chapter"), color = cloth.words, fontSize = 15.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium, fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(Res.string.reader_cover_read, percent(progress)), Modifier.testTag("cover-percent"), color = cloth.words, fontSize = 15.sp,
                        lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MirroredRow(Modifier.fillMaxWidth().height(60.dp).background(Color.White).testTag("cover-read").action("tts", role = Role.Button).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(11.dp, Alignment.CenterHorizontally)) {
                    Icon("speak", Modifier.size(22.dp), button)
                    Text(stringResource(Res.string.reader_cover_listen), color = button, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold,
                        fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxWidth().height(52.dp).border(1.5.dp, cloth.words).testTag("cover-open-book").clickable(role = Role.Button, onClick = onOpenBook),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.reader_cover_book), color = cloth.words, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                        fontFamily = UiFont, maxLines = 1)
                }
            }
        }
    }
}

/** The outer screen while a book is read aloud: the sentence, the key that holds it and the one to the next, and the way to the page. */
@Composable
internal fun PhoneFoldCoverListening(state: UiState, onOpenBook: () -> Unit, modifier: Modifier) {
    val tones = SpeechTones(state.readingBackground() == "night")
    val paused = state.b("r.ttsPaused")
    // Lines from top to bottom are set by the plain form, which knows them.
    val upright = state.b("r.ttsVertical")
    Column(modifier.fillMaxSize().background(tones.ground).padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = roundCornerRoom()).testTag("cover-listening")) {
        if (upright) SpokenSentence(state, Modifier.weight(1f).fillMaxWidth())
        else PhoneFoldSentence(state, CoverSentence, Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp), Alignment.TopStart)
        MirroredRow(Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoverKey(if (paused) "play" else "pause", speechPauseWord(state), null, "ttsPause", tones.ink, tones.ground, FontWeight.ExtraBold,
                Modifier.weight(1.4f).testTag("cover-play"))
            CoverKey("nextch", stringResource(Res.string.reader_speech_ahead), stringResource(Res.string.reader_single_next), "ttsSkip:1", tones.plane, tones.ink,
                FontWeight.Bold, Modifier.weight(1f).testTag("cover-next"))
        }
        // With its line of text, a target of at least 48 dp.
        Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(48.dp).testTag("cover-open-book").clickable(role = Role.Button, onClick = onOpenBook), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.reader_cover_book), color = tones.ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                textDecoration = TextDecoration.Underline, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
private fun CoverKey(icon: String, word: String, whole: String?, action: String, ground: Color, ink: Color, weight: FontWeight, modifier: Modifier) = Row(
    modifier.fillMaxHeight().background(ground).semantics { contentDescription = whole ?: word }.action(action, role = Role.Button).padding(horizontal = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, Modifier.size(26.dp), ink)
    Text(word, color = ink, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = weight, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
