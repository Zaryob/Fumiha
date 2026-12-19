package io.github.zaryob.fumiha.prototype.reader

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.reader.resources.*
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.Paper
import org.jetbrains.compose.resources.stringResource

/**
 * The book read aloud one sentence at a time: the sentence alone in the middle of the screen, the one
 * before it faded above. A touch on the side the text comes from goes back a sentence, on the other
 * side on, in the middle pauses; a long press stops on the sentence to highlight, note or copy it.
 * A long sentence is set smaller until it fits.
 */
@Composable
internal fun SingleSentenceView(state: UiState, modifier: Modifier) {
    val sentence = state.s("r.ttsFull").ifEmpty { state.s("r.ttsSentence") }
    val previous = state.s("r.ttsPrev")
    val dispatch = LocalDispatch.current
    val night = state.readingBackground() == "night"
    val ground = when (state.readingBackground()) {
        "night" -> Color(0xFF121212)
        "sepia" -> Color(0xFFF6EFE2)
        else -> Paper
    }
    val ink = if (night) Color(0xFFC2C0BA) else Ink
    val eink = state.b("r.epd")
    // A book read right to left goes back with a touch on the right.
    val backwards = state.b("r.rtl")
    val back = stringResource(Res.string.reader_single_previous)
    val pause = stringResource(if (state.b("r.ttsPaused")) Res.string.tools_speech_resume else Res.string.tools_speech_pause)
    val on = stringResource(Res.string.reader_single_next)
    Column(modifier.fillMaxSize().background(ground).testTag("single-sentence")) {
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
            BasicText(
                sentence,
                style = TextStyle(color = ink, fontSize = size.sp, fontFamily = FontFamily.Serif,
                    textAlign = TextAlign.Center, lineHeight = 1.42.em),
            )
        }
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
