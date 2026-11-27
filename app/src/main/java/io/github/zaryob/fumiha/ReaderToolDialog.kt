package io.github.zaryob.fumiha

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.data.DictionarySource
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.penMarkTools
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.HighlightAmber
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps

@Composable
internal fun ReaderToolDialog(state: UiState, dispatch: (String) -> Unit) {
    val tool = state.s("r.tool.mode")
    val text = state.s("r.tool.text")
    val title = when (tool) {
        "selection" -> R.string.tools_mark_selection
        "annotation" -> R.string.tools_saved_annotation
        "inkMarks" -> R.string.tools_ink_marks
        "inkMark" -> inkMarkLabel(state.s("r.tool.inkKind"))
        "dictionary" -> R.string.tools_dictionary
        "footnote" -> R.string.tools_footnote
        "voices" -> R.string.tools_offline_voices
        "licenses" -> R.string.tools_licenses_title
        "relink" -> R.string.tools_relink_title
        else -> return
    }
    var note by remember(tool, text, state.s("r.tool.id")) {
        mutableStateOf(if (tool == "annotation") state.s("r.tool.note") else "")
    }
    if (tool == "selection") {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            ContextualSelectionBar(state, text, dispatch)
        }
    } else if (tool == "voices" || tool == "licenses" || tool == "relink") {
        Dialog(onDismissRequest = { dispatch("dismissTool") }) {
            ReaderToolCardContent(
                state = state,
                tool = tool,
                text = text,
                title = title,
                note = note,
                onNoteChange = { note = it },
                dispatch = dispatch,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(PaperLift)
                    .border(0.75.dp, HairlineStrong, CardShape)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            )
        }
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val interactionSource = remember { MutableInteractionSource() }
            ReaderToolCardContent(
                state = state,
                tool = tool,
                text = text,
                title = title,
                note = note,
                onNoteChange = { note = it },
                dispatch = dispatch,
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .shadow(8.dp, CardShape)
                    .clip(CardShape)
                    .background(PaperLift)
                    .border(1.dp, Ink, CardShape)
                    .clickable(interactionSource = interactionSource, indication = null) {}
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderToolCardContent(
    state: UiState,
    tool: String,
    text: String,
    title: Int,
    note: String,
    onNoteChange: (String) -> Unit,
    dispatch: (String) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tool != "voices" && tool != "licenses" && tool != "relink") {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(34.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(InkTertiary.copy(alpha = 0.45f)),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(title),
                Modifier.weight(1f),
                color = Ink,
                fontFamily = FontFamily.Serif,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            if (tool != "voices" && tool != "licenses" && tool != "relink" && text.isNotBlank()) {
                T(
                    stringResource(R.string.tools_add_quote),
                    if (tool == "inkMark" || tool == "annotation") "liveOpen" else "liveOpen:$text",
                    selected = true,
                    horizontalPadding = 10.dp,
                    fontSize = 13,
                )
            }
        }
            if (tool == "relink") {
                val missingLabel = text.ifBlank { stringResource(io.github.zaryob.fumiha.prototype.reader.R.string.reader_return_to_study_note) }
                Text(stringResource(R.string.tools_relink_missing, missingLabel), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
                val matches = (state.value("r.tool.relinkMatches") as? List<*>).orEmpty()
                    .filterIsInstance<Pair<*, *>>()
                if (matches.isNotEmpty()) {
                    Text(stringResource(R.string.tools_relink_matches), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    LazyColumn(Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(matches) { (bookId, bookTitle) ->
                            val id = bookId?.toString().orEmpty()
                            val label = bookTitle?.toString().orEmpty()
                            if (id.isNotEmpty() && label.isNotEmpty()) {
                                T(label, "relinkSelect:$id", Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            } else if (tool == "inkMarks") {
                val strokes = state.ink().withIndex().filter { it.value.kind in penMarkTools }
                if (strokes.isEmpty()) Text(stringResource(R.string.tools_no_ink_marks), color = InkSecondary)
                strokes.forEachIndexed { order, stroke ->
                    val label = stringResource(inkMarkLabel(stroke.value.kind))
                    T(stringResource(R.string.tools_ink_mark_item, order + 1, label), "inkMark:${stroke.index}", Modifier.fillMaxWidth())
                }
            } else if (tool == "inkMark" && text.isBlank()) {
                val message = if (state.b("r.tool.inkLoading")) R.string.tools_ink_reading else R.string.tools_ink_empty
                Text(stringResource(message), color = InkSecondary)
            } else if (tool == "licenses") {
                Text(stringResource(R.string.tools_license_fumiha), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
                Text(stringResource(R.string.tools_license_readium), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (text.isNotBlank()) {
                    Text(
                        text,
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(ControlShape)
                            .background(Paper)
                            .border(0.75.dp, HairlineStrong, ControlShape)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        color = InkSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            } else if (tool != "voices") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(2.5.dp).height(34.dp).background(HighlightAmber))
                    Text(
                        text,
                        Modifier.weight(1f).heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                        color = Ink,
                        fontFamily = FontFamily.Serif,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    )
                }
            } else {
                val voices = (state.value("r.tool.voices") as? List<*>)?.filterIsInstance<OfflineVoice>()
                val selected = state.s("r.tool.voice")
                if (voices == null) {
                    Text(stringResource(R.string.tools_voices_loading), color = InkSecondary)
                } else if (voices.isEmpty()) {
                    Text(stringResource(R.string.tools_no_offline_voices), color = InkSecondary)
                } else {
                    val counts = remember(voices) { voices.groupingBy { it.locale }.eachCount() }
                    LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            T(stringResource(R.string.tools_voice_auto), "ttsVoice:", Modifier.fillMaxWidth(),
                                selected = selected.isEmpty())
                        }
                        items(voices, key = { it.id }) { voice ->
                            val label = if (counts.getValue(voice.locale) > 1) "${voice.locale.displayName} · ${voice.id}"
                            else voice.locale.displayName
                            T(label, "ttsVoice:${voice.id}", Modifier.fillMaxWidth(), selected = voice.id == selected)
                        }
                    }
                }
            }
            if (tool == "dictionary") {
                val selected = state.value("r.tool.dictionary") as? Long
                val sources = (state.value("r.tool.sources") as? List<*>)?.filterIsInstance<DictionarySource>().orEmpty()
                if (sources.isEmpty() && !state.b("r.tool.importing")) {
                    Text(stringResource(R.string.tools_stardict_import_help), color = InkSecondary, fontSize = 13.sp)
                }
                if (sources.size == 1) Text(sources.single().name, color = Ink, fontWeight = FontWeight.Bold)
                if (sources.size > 1 && !state.b("r.tool.importing")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sources.forEach { source -> T(source.name, "dictionarySource:${source.id}", selected = source.id == selected) }
                    }
                }
                Text(
                    state.s("r.tool.definition"),
                    Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    color = Ink,
                    lineHeight = 22.sp,
                )
            }
            if (tool == "selection" || tool == "annotation") {
                val label = stringResource(R.string.tools_note_hint)
                Text(label, color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(ControlShape)
                        .background(Paper)
                        .border(0.75.dp, HairlineStrong, ControlShape)
                        .padding(10.dp),
                ) {
                    BasicTextField(
                        note,
                        { onNoteChange(it.take(4_000)) },
                        Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(Ink),
                        minLines = 2,
                        maxLines = 6,
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tool == "dictionary") {
                    if (!state.b("r.tool.importing")) {
                        T(stringResource(R.string.tools_stardict_add), "importStarDict")
                        T(stringResource(R.string.tools_dictionary_file), "importDictionary")
                    }
                } else if (tool == "inkMark") {
                    if (!state.b("r.tool.inkLoading") && !state.b("r.tool.inkOcr")) {
                        T(stringResource(R.string.tools_ink_ocr), "inkMarkOcr:${state.i("r.tool.inkIndex")}")
                    }
                    if (text.isNotBlank()) T(stringResource(R.string.tools_dictionary), "dictionary")
                    T(stringResource(R.string.tools_ink_marks), "inkMarks")
                } else if (tool == "annotation") {
                    T(stringResource(R.string.tools_save_note), "annotationEdit:$note", selected = true)
                    T(stringResource(R.string.tools_open_annotation), "annotationGo:${state.s("r.tool.id")}")
                } else if (tool == "relink") {
                    T(stringResource(R.string.tools_relink_choose_file), "relinkPickFile", selected = true)
                }
                Spacer(Modifier.weight(1f))
                T(stringResource(R.string.tools_close), "dismissTool")
            }
        }
    }

@Composable
private fun ContextualSelectionBar(
    state: UiState,
    text: String,
    dispatch: (String) -> Unit,
) {
    val actions = listOf(
        Triple("saveMark:", stringResource(R.string.tools_mark_selected_text), false),
        Triple("saveUnderline:", stringResource(R.string.tools_underline_selected_text), false),
        Triple("liveOpen", stringResource(R.string.tools_add_quote), true),
        Triple("dictionary", stringResource(R.string.tools_dictionary), false),
        Triple("copySelection", stringResource(R.string.tools_copy_selection), false),
        Triple("findSelection", stringResource(R.string.tools_search_selection), false),
        Triple("shareSelection", stringResource(R.string.tools_share_selection), false),
        Triple("dismissTool", stringResource(R.string.tools_close), false),
    )
    MirroredRow(
        Modifier
            .widthIn(max = 680.dp)
            .heightIn(min = 52.dp)
            .shadow(4.dp, PillShape)
            .clip(PillShape)
            .background(PaperLift)
            .border(0.75.dp, HairlineStrong, PillShape)
            .consumeBackgroundTaps()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        actions.forEachIndexed { idx, (action, label, emphasized) ->
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .clip(PillShape)
                    .clickable(role = Role.Button) { dispatch(action) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (emphasized) Ink else InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            if (idx in listOf(2, 6)) {
                Box(Modifier.padding(horizontal = 2.dp).width(1.dp).height(16.dp).background(HairlineStrong))
            }
        }
        if (state.color) {
            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(16.dp).background(HairlineStrong))
            listOf(Color(0xFFD4A017), Color(0xFF2E5E8E), Color(0xFF3D7051)).forEachIndexed { idx, swatchColor ->
                val active = state.i("r.hlc") == idx
                val desc = "Highlight color ${idx + 1}"
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = desc
                            if (active) selected = true
                        }
                        .clickable(role = Role.Button) { dispatch("set:r.hlc:$idx") },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (active) Ink else Color.Transparent)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(1.dp, if (active) Paper else HairlineStrong, CircleShape),
                    )
                }
            }
        }
    }
}

private fun inkMarkLabel(kind: String): Int = when (kind) {
    "underline" -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_underline_pen
    "strike" -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_strike_pen
    else -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_marker_pen
}
