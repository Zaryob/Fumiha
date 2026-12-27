package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.motionSpec
import io.github.zaryob.fumiha.core.ui.Paper
import org.jetbrains.compose.resources.stringResource

/**
 * The book read aloud one sentence at a time: the sentence alone in the middle of the screen, the one
 * before it faded above. A touch on the side the text comes from goes back a sentence, on the other
 * side on, in the middle pauses; a long press stops on the sentence to highlight, note or copy it.
 * A long sentence is set smaller until it fits.
 */
@Composable
fun SingleSentenceView(state: UiState, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val ground = when (state.readingBackground()) {
        "night" -> Color(0xFF121212)
        "sepia" -> Color(0xFFF6EFE2)
        else -> Paper
    }
    // A book read right to left, or in vertical lines, goes back with a touch on the right.
    val backwards = state.b("r.rtl") || state.b("r.ttsVertical")
    val back = stringResource(Res.string.reader_single_previous)
    val pause = stringResource(if (state.b("r.ttsPaused")) Res.string.tools_speech_resume else Res.string.tools_speech_pause)
    val on = stringResource(Res.string.reader_single_next)
    Column(modifier.fillMaxSize().background(ground).testTag("single-sentence")) {
        // Lines from top to bottom keep the page they have; a phone sets the others as a paragraph of the book.
        if (foldSpeechForm() && LocalWindowLayout.current.posture == WindowPosture.Tabletop && !state.b("r.ttsVertical"))
            PhoneFoldSentence(state, TabletopSentence, Modifier.fillMaxSize().padding(horizontal = 70.dp, vertical = 34.dp))
        else if (phoneReader() && !state.b("r.ttsVertical")) PhoneSpokenSentence(state, Modifier.fillMaxSize())
        else SpokenSentence(state, Modifier.fillMaxSize())
    }
    // The three places to touch, over the text, and a long press anywhere on it.
    Row(modifier.fillMaxSize()) {
        val zones = listOf(
            0.3f to (if (backwards) "ttsSkip:1" to on else "ttsSkip:-1" to back),
            0.4f to ("ttsPause" to pause),
            0.3f to (if (backwards) "ttsSkip:-1" to back else "ttsSkip:1" to on),
        )
        for ((weight, zone) in zones) {
            val (action, label) = zone
            Box(
                Modifier.weight(weight).fillMaxHeight()
                    .semantics { contentDescription = label }
                    .pointerInput(action) {
                        detectTapGestures(
                            onTap = { dispatch(action) },
                            onLongPress = { dispatch("ttsHold") },
                        )
                    },
            )
        }
    }
}

/**
 * The sentence being read and the one before it, faded, laid into [modifier] and set as large as
 * that room allows. The one-sentence view covers it with the three touch zones; a flip phone's
 * cover screen puts its two buttons under it instead.
 */
@Composable
internal fun SpokenSentence(state: UiState, modifier: Modifier) {
    val sentence = state.s("r.ttsFull").ifEmpty { state.s("r.ttsSentence") }
    val previous = state.s("r.ttsPrev")
    val night = state.readingBackground() == "night"
    val ink = if (night) Color(0xFFC2C0BA) else Ink
    val eink = state.b("r.epd")
    val vertical = state.b("r.ttsVertical")
    Column(modifier) {
        if (previous.isNotEmpty()) {
            BasicText(
                previous,
                Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
                style = TextStyle(color = ink.copy(alpha = 0.42f), fontSize = 15.sp, fontFamily = FontFamily.Serif,
                    textAlign = TextAlign.Center, lineHeight = 1.4.em),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = if (eink) 40.dp else 26.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (vertical) {
                // One sentence gives way to the next softly; at once on e-ink.
                androidx.compose.animation.Crossfade(sentence, animationSpec = motionSpec(Motion.SHORT, Motion.Standard)) { shown ->
                    VerticalSentence(shown, ink, if (eink) 30f else 26f, maxWidth, maxHeight)
                }
                return@BoxWithConstraints
            }
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val start = if (eink) 32f else 26f
            val size = remember(sentence, maxWidth, maxHeight, eink) {
                var fs = if (sentence.length > 100) start * 0.86f else start
                val limit = with(density) { Constraints(maxWidth = maxWidth.roundToPx(), maxHeight = Int.MAX_VALUE) }
                val room = with(density) { maxHeight.toPx() }
                while (fs > 13f) {
                    val height = measurer.measure(
                        sentence, TextStyle(fontSize = fs.sp, fontFamily = FontFamily.Serif, lineHeight = 1.42.em),
                        constraints = limit,
                    ).size.height
                    if (height <= room) break
                    fs -= 1f
                }
                fs
            }
            androidx.compose.animation.Crossfade(sentence to size, animationSpec = motionSpec(Motion.SHORT, Motion.Standard)) { (shown, shownSize) ->
                BasicText(
                    shown,
                    style = TextStyle(color = ink, fontSize = shownSize.sp, fontFamily = FontFamily.Serif,
                        textAlign = TextAlign.Center, lineHeight = 1.42.em),
                )
            }
        }
    }
}

/**
 * On a phone the sentence is set from the left edge as the book is, with the one before it pale
 * above it, and the two stand together in the middle of the screen.
 */
@Composable
private fun PhoneSpokenSentence(state: UiState, modifier: Modifier) {
    val sentence = state.s("r.ttsFull").ifEmpty { state.s("r.ttsSentence") }
    val previous = state.s("r.ttsPrev")
    val night = state.readingBackground() == "night"
    val ink = if (night) Color(0xFFC2C0BA) else Ink
    val pale = if (night) Color(0xFF8C867C) else Color(0xFF6B675F)
    BoxWithConstraints(modifier.padding(horizontal = 24.dp, vertical = 36.dp), contentAlignment = Alignment.CenterStart) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        // What the pale lines and the space under them may take is left out of the sentence's room.
        val taken = if (previous.isEmpty()) 0f else with(density) { 26.sp.toPx() * 3 + 30.dp.toPx() }
        val size = remember(sentence, maxWidth, maxHeight, taken > 0f) {
            val limit = Constraints(maxWidth = constraints.maxWidth)
            var fs = 29f
            while (fs > 13f && measurer.measure(sentence, spokenStyle(fs), constraints = limit).size.height > constraints.maxHeight - taken) fs -= 1f
            fs
        }
        Column(verticalArrangement = Arrangement.spacedBy(30.dp)) {
            if (previous.isNotEmpty()) BasicText(previous, style = TextStyle(color = pale, fontSize = 17.sp, lineHeight = 26.sp, fontFamily = FontFamily.Serif),
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            androidx.compose.animation.Crossfade(sentence to size, animationSpec = motionSpec(Motion.SHORT, Motion.Standard)) { (shown, shownSize) ->
                BasicText(shown, style = spokenStyle(shownSize).copy(color = ink))
            }
        }
    }
}

private fun spokenStyle(size: Float) = TextStyle(fontSize = size.sp, lineHeight = 1.45.em, fontFamily = FontFamily.Serif,
    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)

/**
 * A sentence in vertical lines, read from the right: one character under another, the columns from
 * right to left, punctuation turned for vertical setting. Smaller type is chosen until all of it fits.
 */
@Composable
private fun VerticalSentence(text: String, ink: Color, start: Float, width: Dp, height: Dp) {
    val density = LocalDensity.current
    val glyphs = remember(text) { text.filterNot { it == '\n' }.map { VERTICAL_FORMS[it] ?: it.toString() } }
    val measurer = rememberTextMeasurer()
    val (size, perColumn) = remember(glyphs, width, height, start) {
        var fs = start
        var cap = 1
        while (true) {
            // What one character really takes, font padding included, so no column runs off the end.
            val cellPx = measurer.measure("国", glyphStyle(fs)).size.height
            val cell = with(density) { cellPx.toDp() }
            cap = maxOf(1, (height / cell).toInt())
            val columns = (glyphs.size + cap - 1) / cap
            val needed = with(density) { (fs * 1.7f).sp.toDp() } * columns
            if (needed <= width || fs <= 13f) break
            fs -= 1f
        }
        fs to cap
    }
    val columns = glyphs.chunked(perColumn)
    val cellWidth = with(density) { (size * 1.7f).sp.toDp() }
    // The first column stands on the right.
    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Top) {
        for (column in columns.asReversed()) {
            Column(Modifier.width(cellWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                for (glyph in column) {
                    BasicText(glyph, style = glyphStyle(size).copy(color = ink))
                }
            }
        }
    }
}

private fun glyphStyle(size: Float) = TextStyle(
    fontSize = size.sp, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, lineHeight = (size * 1.08f).sp,
)

/** Punctuation as it is set in vertical lines. */
private val VERTICAL_FORMS = mapOf(
    '、' to "︑", '。' to "︒", '，' to "︐", '「' to "﹁", '」' to "﹂", '『' to "﹃", '』' to "﹄",
    '（' to "︵", '）' to "︶", '(' to "︵", ')' to "︶", '【' to "︻", '】' to "︼", '〈' to "︿", '〉' to "﹀",
    '《' to "︽", '》' to "︾", 'ー' to "︱", '—' to "︱", '―' to "︱", '…' to "︙", '‥' to "︰", '：' to "︓",
    '；' to "︔", '！' to "︕", '？' to "︖", '〜' to "≀", '～' to "≀",
)
