package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.reader.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The kinds of mark the notes can be narrowed to, in the order they are offered in. */
internal val noteKinds: List<Pair<String, StringResource>> = listOf(
    "all" to Res.string.reader_notes_filter_all,
    "highlight" to Res.string.reader_notes_filter_highlight,
    "underline" to Res.string.reader_notes_filter_underline,
    "strike" to Res.string.reader_notes_filter_strike,
    "wavy" to Res.string.reader_notes_filter_wavy,
    "box" to Res.string.reader_notes_filter_box,
    "ink" to Res.string.reader_notes_filter_ink,
)

/** The highlight colours the notes can be narrowed to, by their number; -2 stands for all of them. */
internal val noteColours: List<Pair<Int, StringResource>> = listOf(
    -2 to Res.string.reader_notes_color_all,
    0 to Res.string.reader_notes_color_yellow,
    1 to Res.string.reader_notes_color_blue,
    2 to Res.string.reader_notes_color_green,
    3 to Res.string.reader_notes_color_pink,
)

/** The column the number of notes stands in, before both rows of filters. */
private val CountColumn = 72.dp
private val ChipGap = 6.dp
private val FilterRowGap = 8.dp

/**
 * A tablet's filters over the notes, all in sight: the kinds of mark in one row, the chapter and the
 * colours in the next, both beginning after the number of notes. [count] is that number in words. A
 * window too narrow for a row carries it on under itself. [extra] stands after the colours.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TabletNoteFilters(
    count: String, kind: String, colour: Int, chapter: String, hasChapters: Boolean, hasColours: Boolean, active: Boolean,
    extra: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FilterRowGap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ChipGap)) {
            Box(Modifier.width(CountColumn).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { Caption(count) }
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(ChipGap), verticalArrangement = Arrangement.spacedBy(FilterRowGap),
            ) {
                noteKinds.forEach { (key, name) ->
                    T(stringResource(name), "set:r.notes.type:$key", selected = kind == key, horizontalPadding = 8.dp, fontSize = 12)
                }
            }
            if (active) T(stringResource(Res.string.reader_notes_reset_filters), "notesFilterReset", horizontalPadding = 8.dp, fontSize = 12)
        }
        if (hasChapters || hasColours || extra != null) FlowRow(
            Modifier.fillMaxWidth().padding(start = CountColumn + ChipGap),
            horizontalArrangement = Arrangement.spacedBy(ChipGap), verticalArrangement = Arrangement.spacedBy(FilterRowGap),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasChapters) {
                val here = chapter == "current"
                T(
                    stringResource(if (here) Res.string.reader_notes_filter_chapter_current else Res.string.reader_notes_filter_chapter_all),
                    if (here) "set:r.notes.chapter:all" else "set:r.notes.chapter:current",
                    // The colours are another choice than the chapter, and stand a little apart from it.
                    Modifier.padding(end = 16.dp),
                    selected = here, horizontalPadding = 8.dp, fontSize = 12,
                )
            }
            if (hasColours) noteColours.forEach { (index, name) ->
                if (index < 0) T(stringResource(name), "set:r.notes.color:$index", selected = colour == index, horizontalPadding = 8.dp, fontSize = 12)
                else NoteColourChip(index, stringResource(name), chosen = colour == index)
            }
            extra?.invoke()
        }
    }
}

/** One highlight colour to narrow the notes to: a square of it and its name. The four greys of black-and-white e-ink have no names, and stand alone in a larger patch. */
@Composable
private fun NoteColourChip(index: Int, name: String, chosen: Boolean) {
    val spoken = highlightSpoken(index, name)
    val eInk = LocalEInk.current
    val patch = highlightSwatch(index, highlightColors[index].second)
    Row(
        Modifier
            .height(eInkTouchSize(44.dp))
            .background(PaperTint)
            .then(if (chosen) Modifier.chosenCloth(Accent, inset = 2.dp) else Modifier)
            .eInkAlone(chosen)
            .action("set:r.notes.color:$index", role = Role.Button)
            .semantics(mergeDescendants = true) { contentDescription = spoken; selected = chosen }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box((if (highlightsInGrey) Modifier.size(32.dp, 24.dp) else Modifier.size(18.dp)).background(patch).then(if (eInk) Modifier.border(1.dp, Ink) else Modifier))
        if (!highlightsInGrey) Text(
            name, color = Ink, fontSize = 13.sp, maxLines = 1, softWrap = false,
            fontWeight = if (chosen) FontWeight.Bold else buttonWeight(FontWeight.Medium),
        )
    }
}
