package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.notebook.NotebookHost
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.showsDayHighlight
import org.jetbrains.compose.resources.stringResource

/** Longer than this a mark is a passage to be read in its book, not a line to be met again. */
private const val DAY_HIGHLIGHT_LONGEST = 600

/** The words of a mark on one run, as the card shows them: a PDF's lines are broken where the page breaks them. */
internal fun dayHighlightText(text: String): String = text.trim().replace(Regex("\\s+"), " ")

/** A single word looked up or a slip of the pen says nothing by itself: three words, or eight signs where words are not spaced. */
private fun saysSomething(text: String): Boolean =
    text.count { it == ' ' } >= 2 || text.count { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FFF' } >= 8

/** The same on every device and every run, unlike a hash of the platform's own. */
private fun dayScore(day: String, id: String): ULong {
    var hash = 14695981039346656037uL
    for (sign in "$day/$id") hash = (hash xor sign.code.toULong()) * 1099511628211uL
    // The last signs alone barely reach the high bits, and those decide which is greater.
    hash = (hash xor (hash shr 33)) * 0xff51afd7ed558ccduL
    return hash xor (hash shr 33)
}

/**
 * The mark shown on [day]. Every mark draws a number for the day and the highest is shown, so the
 * order the marks are read in does not matter. [kept] is what [dayHighlightKey] gave when today's was
 * chosen: that one stays all day, whatever is marked meanwhile, unless it is removed.
 */
internal fun dayHighlight(day: String, marks: List<ScrapItem>, kept: String = ""): ScrapItem? {
    val fit = marks.filter { mark ->
        val text = dayHighlightText(mark.text)
        mark.bookTitle.isNotBlank() && text.length <= DAY_HIGHLIGHT_LONGEST && saysSomething(text)
    }
    return fit.firstOrNull { dayHighlightKey(day, it) == kept }
        ?: fit.maxWithOrNull(compareBy<ScrapItem> { dayScore(day, it.id) }.thenBy { it.id })
}

/** What is kept of the day's choice. */
internal fun dayHighlightKey(day: String, mark: ScrapItem): String = "$day/${mark.id}"

/**
 * One sentence marked in some book, another each day, on the screen of the notebooks. A touch opens the rest of
 * it, and its button goes to its place in the book. Nothing at all while it is off or no mark fits.
 */
@Composable
internal fun DayHighlightCard(host: NotebookHost, state: UiState, side: Dp, dispatch: (String) -> Unit, last: Boolean = false) {
    if (!state.showsDayHighlight(phone = phoneReader(), eInk = LocalEInk.current)) return
    var marks by remember { mutableStateOf(emptyList<ScrapItem>()) }
    // The sample book of the guided tour says nothing of what the reader has read.
    val sample = state.books.firstOrNull { it.sample }?.t
    LaunchedEffect(host, sample) { marks = host.libraryScrapHighlights().filter { it.bookTitle != sample } }
    val day = currentCalendarDate().toString()
    val kept = state.s("notes.day")
    val mark = remember(day, marks, kept) { dayHighlight(day, marks, kept) } ?: return
    val key = dayHighlightKey(day, mark)
    LaunchedEffect(key) { if (kept != key) dispatch("set:notes.day:$key") }
    var open by rememberSaveable(key) { mutableStateOf(false) }
    val touch = stringResource(if (open) Res.string.scrap_day_less else Res.string.scrap_day_more)
    Column(
        Modifier.fillMaxWidth().background(Paper).topRule(1.dp, Hairline).then(if (last) Modifier.bottomRule(1.dp, Hairline) else Modifier)
            .testTag("day-highlight")
            .clickable(interactionSource = null, indication = null, onClickLabel = touch, role = Role.Button) { open = !open }
            .padding(start = side, top = 14.dp, end = side, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(Res.string.scrap_day_title), color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
        Text(dayHighlightText(mark.text), color = Ink, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont,
            maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(mark.bookTitle, Modifier.weight(1f), color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(
                Modifier.heightIn(min = 48.dp).testTag("day-highlight-open").phoneTap {
                    // It came from no notebook page, so the reader has none to offer the way back to.
                    dispatch("set:r.returnNote:null")
                    host.openHighlight(mark)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.scrap_open_in_book), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                    fontFamily = UiFont, maxLines = 1)
            }
        }
    }
}
