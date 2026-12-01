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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.zaryob.fumiha.prototype.reader.NoteInkPad
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import io.github.zaryob.fumiha.prototype.data.DictionarySource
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
internal fun ReaderToolDialog(
    state: UiState, selection: SelectionGeometry?, dragHandle: @Composable (() -> Unit)? = null, dispatch: (String) -> Unit,
) {
    val mode = state.s("r.tool.mode")
    // Writing a note for a selection or a saved mark opens the card the menu's note action leads to.
    val tool = when (mode) {
        "selectionNote" -> "selection"
        "annotationNote" -> "annotation"
        else -> mode
    }
    val text = state.s("r.tool.text")
    val title = when (tool) {
        "selection" -> R.string.tools_mark_selection
        "annotation" -> R.string.tools_saved_annotation
        "inkMarks" -> R.string.tools_ink_marks
        "inkMark" -> inkMarkLabel(state.s("r.tool.inkKind"))
        "dictionary" -> R.string.tools_dictionary
        "translate" -> R.string.tools_translate
        "footnote" -> R.string.tools_footnote
        "voices" -> R.string.tools_offline_voices
        "licenses" -> if (state.s("r.tool.licenseKind") == "fumiha") R.string.tools_license_title else R.string.tools_licenses_title
        "relink" -> R.string.tools_relink_title
        else -> return
    }
    var note by remember(tool, text, state.s("r.tool.id")) {
        mutableStateOf(if (tool == "annotation") state.s("r.tool.note") else "")
    }
    if (mode == "selection" || mode == "annotation") {
        SelectionLayer(state, selection, existing = mode == "annotation", dragHandle = dragHandle, dispatch = dispatch)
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
                    .background(Paper)
                    .border(1.5.dp, Ink)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            )
        }
    } else {
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        // Where the card sits within the touch layer, so a touch on it is left to the card.
        val layout = remember { arrayOfNulls<LayoutCoordinates>(2) }
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { layout[0] = it }
                // A touch on the page around the card, by hand or by pen, puts the card and the
                // keyboard away instead of reaching the page.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val layer = layout[0]
                        val card = layout[1]
                        val onCard = layer != null && card != null && layer.isAttached && card.isAttached &&
                            layer.localBoundingBoxOf(card).contains(down.position)
                        if (onCard) return@awaitEachGesture
                        down.consume()
                        focus.clearFocus(force = true)
                        keyboard?.hide()
                        dispatch("dismissTool")
                    }
                }
                // The reader draws under the keyboard, so the card lifts itself above it to keep
                // the note being typed in sight.
                .imePadding()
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
                    .onGloballyPositioned { layout[1] = it }
                    .background(Paper)
                    .border(1.5.dp, Ink)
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
                val missingLabel = text.ifBlank { stringResource(R.string.scrap_source) }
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
                val intro = if (state.s("r.tool.licenseKind") == "fumiha") R.string.tools_license_fumiha else R.string.tools_license_third_party
                Text(stringResource(intro), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
                if (text.isNotBlank()) {
                    Text(
                        text,
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 560.dp)
                            .background(Paper)
                            .border(1.dp, Ink)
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
            if (tool == "translate") {
                val src = state.s("r.translate.src", "en").ifBlank { "en" }
                val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
                val selStatus = state.s("r.translate.selStatus")
                val selResult = state.s("r.translate.selResult")
                val missingModels = state.s("r.translate.selMissing")
                var pickingSide by remember { mutableStateOf<String?>(null) }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .border(if (pickingSide == "src") 1.5.dp else 1.dp, Ink, CardShape)
                            .background(if (pickingSide == "src") Ink else Paper, CardShape)
                            .clickable(role = Role.Button) { pickingSide = if (pickingSide == "src") null else "src" }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("${src.uppercase()} ▾", color = if (pickingSide == "src") Paper else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    T("⇄", "translateSwap", horizontalPadding = 10.dp, fontSize = 13)
                    Box(
                        Modifier
                            .border(if (pickingSide == "dst") 1.5.dp else 1.dp, Ink, CardShape)
                            .background(if (pickingSide == "dst") Ink else Paper, CardShape)
                            .clickable(role = Role.Button) { pickingSide = if (pickingSide == "dst") null else "dst" }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("${dst.uppercase()} ▾", color = if (pickingSide == "dst") Paper else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (pickingSide != null) {
                    val side = pickingSide!!
                    val activeCode = if (side == "src") src else dst
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TRANSLATION_LANGUAGES.forEach { lang ->
                            Box(
                                Modifier
                                    .border(if (activeCode == lang.code) 1.5.dp else 1.dp, Ink, CardShape)
                                    .background(if (activeCode == lang.code) Ink else Paper, CardShape)
                                    .clickable(role = Role.Button) {
                                        pickingSide = null
                                        dispatch("translateLang:$side:${lang.code}")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(lang.label, color = if (activeCode == lang.code) Paper else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                val statusText = when (selStatus) {
                    "need_model" -> stringResource(R.string.tools_translate_need_model, missingModels.ifBlank { "${src.uppercase()} / ${dst.uppercase()}" })
                    "same_lang" -> stringResource(R.string.tools_translate_same_lang, src.uppercase())
                    "downloading" -> stringResource(R.string.tools_translate_downloading)
                    "translating" -> stringResource(R.string.tools_translate_working)
                    "empty" -> stringResource(R.string.tools_translate_empty)
                    "error" -> state.s("r.translate.selError").ifBlank { stringResource(R.string.tools_translate_error) }
                    else -> ""
                }
                if (statusText.isNotEmpty()) {
                    Text(statusText, color = InkSecondary, fontSize = 13.sp)
                }
                if (selStatus == "need_model") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        T(stringResource(R.string.tools_translate_download_wifi), "translateSelDownload:wifi", selected = true)
                        T(stringResource(R.string.tools_translate_download_any), "translateSelDownload:any")
                    }
                }
                if (selResult.isNotBlank()) {
                    Text(
                        selResult,
                        Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                        color = Ink,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                    )
                }
            }
            if (tool == "dictionary") {
                val selected = state.value("r.tool.dictionary") as? Long
                val sources = (state.value("r.tool.sources") as? List<*>)?.filterIsInstance<DictionarySource>().orEmpty()
                val importStatus = state.s("dictionaryImportStatus")
                if (importStatus.isNotEmpty()) {
                    Text(importStatus, color = InkSecondary, fontSize = 13.sp)
                } else if (sources.isEmpty()) {
                    Text(stringResource(R.string.tools_dictionary_import_help), color = InkSecondary, fontSize = 13.sp)
                }
                if (sources.size == 1) Text(sources.single().name, color = Ink, fontWeight = FontWeight.Bold)
                if (sources.size > 1) {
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
                        .background(Paper)
                        .border(1.dp, Ink)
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
                // The note can be written by hand too, with the same pens and pad as the lasso's note.
                CompositionLocalProvider(LocalDispatch provides dispatch) {
                    NoteInkPad(state, "note", state.noteCardInk(), Modifier.fillMaxWidth())
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tool == "dictionary") {
                    if (!state.b("r.tool.importing")) {
                        T(stringResource(R.string.tools_dictionary_file), "importDictionary")
                    }
                } else if (tool == "translate") {
                    if (state.s("r.translate.selResult").isNotBlank()) {
                        T(stringResource(R.string.tools_translate_copy), "copyTranslation", selected = true)
                    }
                    if (state.s("r.translate.selStatus") == "error") {
                        T(stringResource(R.string.tools_translate_retry), "translateSelection")
                    }
                } else if (tool == "inkMark") {
                    if (!state.b("r.tool.inkLoading") && !state.b("r.tool.inkOcr")) {
                        T(stringResource(R.string.tools_ink_ocr), "inkMarkOcr:${state.i("r.tool.inkIndex")}")
                    }
                    if (text.isNotBlank()) {
                        T(stringResource(R.string.tools_dictionary), "dictionary")
                        T(stringResource(R.string.tools_translate), "translateSelection")
                    }
                    T(stringResource(R.string.tools_ink_marks), "inkMarks")
                } else if (tool == "selection") {
                    T(stringResource(R.string.tools_sel_save_note), "saveMark:$note", selected = true)
                } else if (tool == "annotation") {
                    T(stringResource(R.string.tools_save_note), "annotationEdit:$note", selected = true)
                    T(stringResource(R.string.tools_sel_remove), "annotationDelete:${state.s("r.tool.id")}", icon = "trash")
                    T(stringResource(R.string.tools_open_annotation), "annotationGo:${state.s("r.tool.id")}")
                } else if (tool == "relink") {
                    T(stringResource(R.string.tools_relink_choose_file), "relinkPickFile", selected = true)
                }
                Spacer(Modifier.weight(1f))
                T(stringResource(R.string.tools_close), "dismissTool")
            }
        }
    }

private fun inkMarkLabel(kind: String): Int = when (kind) {
    "underline" -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_underline_pen
    "strike" -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_strike_pen
    else -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_marker_pen
}
