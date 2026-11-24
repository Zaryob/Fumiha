package io.github.zaryob.fumiha

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.data.DictionarySource
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.T

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderToolDialog(state: UiState, dispatch: (String) -> Unit) {
    val tool = state.s("r.tool.mode")
    val text = state.s("r.tool.text")
    val title = when (tool) {
        "selection" -> R.string.tools_mark_selection
        "annotation" -> R.string.tools_saved_annotation
        "dictionary" -> R.string.tools_dictionary
        "footnote" -> R.string.tools_footnote
        "voices" -> R.string.tools_offline_voices
        else -> return
    }
    var note by remember(tool, text, state.s("r.tool.id")) {
        mutableStateOf(if (tool == "annotation") state.s("r.tool.note") else "")
    }
    Dialog(onDismissRequest = { dispatch("dismissTool") }) {
        Column(
            Modifier.fillMaxWidth().background(Color.White).border(2.dp, Color.Black)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(title), color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (tool != "voices") {
                Text(text, Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), color = Color.Black, fontSize = 16.sp)
            } else {
                val voices = (state.value("r.tool.voices") as? List<*>)?.filterIsInstance<OfflineVoice>()
                val selected = state.s("r.tool.voice")
                if (voices == null) {
                    Text(stringResource(R.string.tools_voices_loading), color = Color.Black)
                } else if (voices.isEmpty()) {
                    Text(stringResource(R.string.tools_no_offline_voices), color = Color.Black)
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
                if (sources.size == 1) Text(sources.single().name, color = Color.Black, fontWeight = FontWeight.Bold)
                if (sources.size > 1 && !state.b("r.tool.importing")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sources.forEach { source -> T(source.name, "dictionarySource:${source.id}", selected = source.id == selected) }
                    }
                }
                Text(state.s("r.tool.definition"), Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), color = Color.Black)
            }
            if (tool == "selection" || tool == "annotation") {
                val label = stringResource(R.string.tools_note_hint)
                Text(label, color = Color.Black)
                Box(Modifier.fillMaxWidth().border(1.dp, Color.Black).padding(8.dp)) {
                    BasicTextField(note, { note = it.take(4_000) }, Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = Color.Black, fontSize = 16.sp), minLines = 2, maxLines = 6)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tool == "selection") {
                    T(stringResource(R.string.tools_highlight), "saveMark:$note")
                    T(stringResource(R.string.tools_underline), "saveUnderline:$note")
                    T(stringResource(R.string.tools_dictionary), "dictionary")
                    T(stringResource(R.string.tools_copy_selection), "copySelection")
                    T(stringResource(R.string.tools_share_selection), "shareSelection")
                } else if (tool == "dictionary") {
                    if (!state.b("r.tool.importing")) T(stringResource(R.string.tools_dictionary_file), "importDictionary")
                } else if (tool == "annotation") {
                    T(stringResource(R.string.tools_save_note), "annotationEdit:$note")
                    T(stringResource(R.string.tools_open_annotation), "annotationGo:${state.s("r.tool.id")}")
                }
                T(stringResource(R.string.tools_close), "dismissTool")
            }
        }
    }
}
