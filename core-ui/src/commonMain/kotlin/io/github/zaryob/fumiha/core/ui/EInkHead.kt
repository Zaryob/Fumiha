package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The head of a phone's page on e-ink. Frames take more room than bare words do, and the page's
 * name must stay whole beside them, so it is the buttons that give way.
 */

/** How the buttons of a head stand: the room at each [side] of a word, the [gap] before a button, whether a plus has its word, and whether the words stop growing with the type. */
internal data class HeadForm(val side: Float, val gap: Float, val words: Boolean = true, val small: Boolean = false)

/** The forms in the order they are tried. */
internal val headForms = listOf(
    HeadForm(side = 12f, gap = 8f),
    HeadForm(side = 8f, gap = 8f),
    HeadForm(side = 8f, gap = 4f),
    HeadForm(side = 8f, gap = 4f, words = false),
    HeadForm(side = 8f, gap = 4f, words = false, small = true),
)

/** The first form that leaves a [title] whole in [room], or the last one. [taken] is what the buttons and their gaps take in a form. All in dp. */
internal fun headForm(room: Float, title: Float, taken: (HeadForm) -> Float): HeadForm = headForms.firstOrNull { title + taken(it) <= room } ?: headForms.last()

/** How wide a button with a word of [word] dp and a sign is in [form]; only a [plus] can stand without its word. */
internal fun headButton(form: HeadForm, word: Float, plus: Boolean): Float =
    if (plus && !form.words) EInkTouch.value else form.side * 2 + HEAD_SIGN + HEAD_SIGN_GAP + word

private const val HEAD_SIGN = 20f
private const val HEAD_SIGN_GAP = 8f

/** The largest type size, going down from [from] by halves to [least], at which something fits. */
internal fun fittedType(from: Float, least: Float, fits: (Float) -> Boolean): Float =
    generateSequence(from) { it - 0.5f }.takeWhile { it > least }.firstOrNull(fits) ?: minOf(from, least)

/** A button in such a head: a [plus] before its [word], or a word with the arrow that says it opens a list. */
class HeadButton(val word: String, val spoken: String, val tag: String, val plus: Boolean, val touch: Modifier)

/** The head itself. Without a [title] the buttons stand at its end. */
@Composable
fun EInkHead(title: String?, style: TextStyle, buttons: List<HeadButton>, height: Dp, start: Dp, end: Dp, modifier: Modifier = Modifier) =
    BoxWithConstraints(modifier.fillMaxWidth().padding(start = start, end = end)) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val whole = TextStyle(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
        val small = whole.copy(fontSize = stripTextSize(15), lineHeight = stripTextSize(18))
        // A dp over, for what rounding takes.
        fun wide(text: String, type: TextStyle) = with(density) { measurer.measure(text, type, softWrap = false, maxLines = 1).size.width.toDp().value } + 1f
        val form = headForm(maxWidth.value, if (title == null) 0f else wide(title, style)) { form ->
            buttons.fold(0f) { sum, it -> sum + form.gap + headButton(form, wide(it.word, if (form.small) small else whole), it.plus) }
        }
        MirroredRow(Modifier.fillMaxWidth().heightIn(min = height), horizontalArrangement = Arrangement.spacedBy(form.gap.dp)) {
            if (title == null) Spacer(Modifier.weight(1f)) else WholeTitle(title, style, Modifier.weight(1f))
            buttons.forEach { button ->
                val alone = button.plus && !form.words
                MirroredRow(
                    Modifier.height(EInkTouch).then(if (alone) Modifier.width(EInkTouch) else Modifier).testTag(button.tag)
                        .semantics { contentDescription = button.spoken }.eInkAlone().then(button.touch)
                        .padding(horizontal = if (alone) 0.dp else form.side.dp),
                    horizontalArrangement = Arrangement.spacedBy(HEAD_SIGN_GAP.dp, Alignment.CenterHorizontally),
                ) {
                    if (button.plus) Icon("plus", Modifier.size(HEAD_SIGN.dp), Ink)
                    if (!alone) Text(button.word, color = Ink, style = if (form.small) small else whole, maxLines = 1, softWrap = false)
                    if (!button.plus) Icon("down", Modifier.size(HEAD_SIGN.dp), Ink)
                }
            }
        }
    }

/** A page's name on one line, in smaller type where its own would cut it. */
@Composable
fun WholeTitle(text: String, style: TextStyle, modifier: Modifier = Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val room = constraints.maxWidth
    val size = remember(text, style, room, density) {
        // Never smaller than 14 dp, however large the reader's type is.
        fittedType(style.fontSize.value, 14f / density.fontScale) {
            measurer.measure(text, style.copy(fontSize = it.sp), softWrap = false, maxLines = 1, density = density).size.width <= room
        }
    }
    Text(text, color = Ink, style = style.copy(fontSize = size.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}
