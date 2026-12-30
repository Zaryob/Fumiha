package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.drawGreyHighlightEdge
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.tabletLayout
import androidx.compose.ui.layout.onSizeChanged
import io.github.zaryob.fumiha.core.ui.drawIntoEdges
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.reader.resources.reader_note_hand
import io.github.zaryob.fumiha.reader.resources.reader_note_keyboard
import io.github.zaryob.fumiha.reader.resources.reader_note_show
import io.github.zaryob.fumiha.reader.resources.reader_page_short
import io.github.zaryob.fumiha.reader.resources.reader_note_done
import io.github.zaryob.fumiha.reader.resources.reader_note_page_title
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.focus.focusRequester
import io.github.zaryob.fumiha.reader.resources.reader_name_hint_short
import io.github.zaryob.fumiha.reader.resources.reader_name_how
import io.github.zaryob.fumiha.reader.resources.reader_translation_title
import io.github.zaryob.fumiha.reader.resources.reader_pack_offline
import io.github.zaryob.fumiha.reader.resources.reader_pack_offline_body
import io.github.zaryob.fumiha.reader.resources.reader_pack_wifi
import io.github.zaryob.fumiha.reader.resources.reader_pack_wifi_body
import io.github.zaryob.fumiha.reader.resources.reader_side_pack_mobile
import io.github.zaryob.fumiha.reader.resources.reader_word_elsewhere
import io.github.zaryob.fumiha.reader.resources.reader_word_fix_reading
import io.github.zaryob.fumiha.reader.resources.reader_word_where
import io.github.zaryob.fumiha.reader.resources.reader_word_where_translate
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.safeDrawing
import io.github.zaryob.fumiha.reader.resources.reader_sel_wavy_short
import io.github.zaryob.fumiha.reader.resources.tools_listen
import io.github.zaryob.fumiha.reader.resources.reader_sel_to_notebook
import io.github.zaryob.fumiha.reader.resources.reader_sel_colour_hint
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.MessageTimeout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.engine.SpokenNames
import io.github.zaryob.fumiha.state.DictionarySource
import io.github.zaryob.fumiha.state.ADD_QUOTE_HERE
import io.github.zaryob.fumiha.state.QUOTE_INTO_ASKED
import io.github.zaryob.fumiha.state.QUOTE_OF_NOTE
import io.github.zaryob.fumiha.state.MARK_TO_NOTEBOOK
import io.github.zaryob.fumiha.state.QUOTE_TOO
import io.github.zaryob.fumiha.state.NEW_NOTE
import io.github.zaryob.fumiha.state.NOTE_KEPT
import io.github.zaryob.fumiha.state.NOTE_READ
import io.github.zaryob.fumiha.state.NOTE_LENGTH
import io.github.zaryob.fumiha.state.TRANSLATION_LANGUAGES
import io.github.zaryob.fumiha.state.TextApp
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.noteDraft
import io.github.zaryob.fumiha.state.otherTarget
import io.github.zaryob.fumiha.state.packStates
import io.github.zaryob.fumiha.state.penMarkTools
import io.github.zaryob.fumiha.state.screenPageOf
import io.github.zaryob.fumiha.state.shownPageOf
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_marker_pen
import io.github.zaryob.fumiha.reader.resources.reader_strike_pen
import io.github.zaryob.fumiha.reader.resources.reader_underline_pen
import io.github.zaryob.fumiha.reader.resources.scrap_add_to_notebook
import io.github.zaryob.fumiha.reader.resources.scrap_more
import io.github.zaryob.fumiha.reader.resources.scrap_source
import io.github.zaryob.fumiha.reader.resources.tools_add_quote
import io.github.zaryob.fumiha.reader.resources.tools_close
import io.github.zaryob.fumiha.reader.resources.tools_copy_selection
import io.github.zaryob.fumiha.reader.resources.tools_dictionary
import io.github.zaryob.fumiha.reader.resources.tools_system_dictionary
import io.github.zaryob.fumiha.reader.resources.tools_dictionary_file
import io.github.zaryob.fumiha.reader.resources.tools_dictionary_import_help
import io.github.zaryob.fumiha.reader.resources.tools_footnote
import io.github.zaryob.fumiha.reader.resources.tools_highlight
import io.github.zaryob.fumiha.reader.resources.tools_license_fumiha
import io.github.zaryob.fumiha.reader.resources.tools_license_third_party
import io.github.zaryob.fumiha.reader.resources.tools_license_title
import io.github.zaryob.fumiha.reader.resources.tools_licenses_title
import io.github.zaryob.fumiha.reader.resources.tools_ink_empty
import io.github.zaryob.fumiha.reader.resources.tools_ink_mark_item
import io.github.zaryob.fumiha.reader.resources.tools_ink_marks
import io.github.zaryob.fumiha.reader.resources.tools_ink_ocr
import io.github.zaryob.fumiha.reader.resources.tools_ink_reading
import io.github.zaryob.fumiha.reader.resources.tools_listen_here
import io.github.zaryob.fumiha.reader.resources.tools_mark_selection
import io.github.zaryob.fumiha.reader.resources.tools_name_fix
import io.github.zaryob.fumiha.reader.resources.tools_name_forget
import io.github.zaryob.fumiha.reader.resources.tools_name_hint
import io.github.zaryob.fumiha.reader.resources.tools_name_reading
import io.github.zaryob.fumiha.reader.resources.tools_name_save
import io.github.zaryob.fumiha.reader.resources.tools_name_try
import io.github.zaryob.fumiha.reader.resources.tools_no_ink_marks
import io.github.zaryob.fumiha.reader.resources.tools_note_hint
import io.github.zaryob.fumiha.reader.resources.tools_open_annotation
import io.github.zaryob.fumiha.reader.resources.tools_relink_choose_file
import io.github.zaryob.fumiha.reader.resources.tools_relink_matches
import io.github.zaryob.fumiha.reader.resources.tools_relink_missing
import io.github.zaryob.fumiha.reader.resources.tools_relink_title
import io.github.zaryob.fumiha.reader.resources.tools_save_note
import io.github.zaryob.fumiha.reader.resources.tools_saved_annotation
import io.github.zaryob.fumiha.reader.resources.tools_search_selection
import io.github.zaryob.fumiha.reader.resources.tools_sel_blue
import io.github.zaryob.fumiha.reader.resources.tools_sel_green
import io.github.zaryob.fumiha.reader.resources.tools_edit_note
import io.github.zaryob.fumiha.reader.resources.tools_sel_note
import io.github.zaryob.fumiha.reader.resources.tools_sel_pink
import io.github.zaryob.fumiha.reader.resources.tools_sel_remove
import io.github.zaryob.fumiha.reader.resources.tools_sel_save_note
import io.github.zaryob.fumiha.reader.resources.tools_sel_box
import io.github.zaryob.fumiha.reader.resources.tools_sel_strike
import io.github.zaryob.fumiha.reader.resources.tools_sel_wavy
import io.github.zaryob.fumiha.reader.resources.tools_sel_yellow
import io.github.zaryob.fumiha.reader.resources.tools_share_selection
import io.github.zaryob.fumiha.reader.resources.tools_translate
import io.github.zaryob.fumiha.reader.resources.tools_translate_copy
import io.github.zaryob.fumiha.reader.resources.tools_translate_download_any
import io.github.zaryob.fumiha.reader.resources.tools_translate_download_wifi
import io.github.zaryob.fumiha.reader.resources.tools_translate_downloading
import io.github.zaryob.fumiha.reader.resources.tools_translate_empty
import io.github.zaryob.fumiha.reader.resources.tools_translate_error
import io.github.zaryob.fumiha.reader.resources.tools_translate_need_model
import io.github.zaryob.fumiha.reader.resources.tools_translate_retry
import io.github.zaryob.fumiha.reader.resources.tools_translate_same_lang
import io.github.zaryob.fumiha.reader.resources.tools_translate_working
import io.github.zaryob.fumiha.reader.resources.tools_underline
import io.github.zaryob.fumiha.reader.resources.tools_voice_sampling
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.HighlightAmber
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.touchSize
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.WholeWords
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkPress
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val brokenLine = Regex("(?<=\\S)\n(?=\\S)")

internal val SHARED_HIGHLIGHT_SWATCHES = listOf(
    Color(0xFFD4A017),
    Color(0xFF2E5E8E),
    Color(0xFF3D7051),
    Color(0xFFB5527A),
)

@Composable
fun SharedReaderToolDialog(
    state: UiState,
    dispatch: (String) -> Unit,
    selectionBottomPx: Float? = null,
    selectionTopPx: Float? = null,
    // A page that answers touches itself (the flowing reader's own selection handles) keeps them:
    // then the tools float over it without a full-screen layer to close them, and offer Close.
    dismissOnBackgroundTap: Boolean = true,
    dragHandle: @Composable (() -> Unit)? = null,
) {
    val mode = state.s("r.tool.mode")
    if (mode.isEmpty()) return
    val tool = when (mode) {
        "selectionNote" -> "selection"
        "annotationNote" -> "annotation"
        else -> mode
    }
    val text = state.s("r.tool.text")
    if (tool == "name") {
        SharedSpokenNameHost(state, dispatch)
        return
    }
    if (tool == "licenses" && phoneReader()) {
        PhoneLicencePage(state, dispatch)
        return
    }
    if (tool == "relink") {
        // On a phone the books to choose from are a page of the whole screen.
        Dialog(onDismissRequest = { dispatch("dismissTool") },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = !selectionMenuIsSheet())) {
            io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
            SharedRelinkDialog(state = state, text = text, dispatch = dispatch)
        }
        return
    }
    val titleRes: StringResource = when (tool) {
        "selection" -> Res.string.tools_mark_selection
        "annotation" -> Res.string.tools_saved_annotation
        "inkMarks" -> Res.string.tools_ink_marks
        "inkMark" -> sharedInkMarkLabel(state.s("r.tool.inkKind"))
        "dictionary" -> Res.string.tools_dictionary
        "translate" -> Res.string.tools_translate
        "footnote" -> Res.string.tools_footnote
        "licenses" -> if (state.s("r.tool.licenseKind") == "fumiha") Res.string.tools_license_title else Res.string.tools_licenses_title
        else -> return
    }
    if (mode == "selection" || mode == "annotation") {
        val scrim = if (dismissOnBackgroundTap) {
            Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { dispatch("dismissTool") }
        } else Modifier
        var inRoot by remember { mutableStateOf<Rect?>(null) }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { inRoot = it.boundsInRoot() }
                .then(scrim)
                .padding(bottom = listeningBarRoom(state))
                // A phone's menu is a sheet that reaches the edges of the screen.
                .then(if (selectionMenuLies()) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 20.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val landscape = maxWidth > maxHeight
            // On whichever side of the words there is more room, and no taller than that room: over
            // them, it left nothing to see of what it was about.
            val inset = with(LocalDensity.current) { 20.dp.toPx() }
            val place = selectionMenuPlace(selectionTopPx, selectionBottomPx, inset, constraints.maxHeight.toFloat())
            val tallest = with(LocalDensity.current) { place.room.toDp() }
            val spokenNameLabel = if (state.b("r.ttsHere") && SpokenNames.named(text).isNotEmpty()) {
                stringResource(Res.string.tools_name_fix)
            } else null
            // The lines the chosen words are on, across the page: a quote sent to the notebook rises from them.
            val words = inRoot?.let { box ->
                if (selectionTopPx == null || selectionBottomPx == null) null
                else Rect(box.left + inset, box.top + selectionTopPx, box.right - inset, box.top + selectionBottomPx)
            }
            SharedSelectionMenu(
                state = state,
                existing = mode == "annotation",
                landscape = landscape,
                dispatch = { action ->
                    quoteLeavesWith(action, words)
                    dispatch(action)
                },
                modifier = Modifier.align(if (place.above) Alignment.TopCenter else Alignment.BottomCenter).heightIn(max = tallest)
                    // A phone's sheet comes in from the edge it lies along.
                    .then(if (selectionMenuLies()) Modifier.toolSheet(fromHead = { place.above }) else Modifier),
                dragHandle = dragHandle,
                spokenNameLabel = spokenNameLabel,
                showClose = !dismissOnBackgroundTap,
            )
        }
        return
    }
    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { dispatch("dismissTool") }
            .imePadding()
            // On a phone the card is a sheet across the foot of the screen, as the menu for chosen words is.
            .then(if (selectionMenuIsSheet()) Modifier else Modifier.padding(horizontal = 24.dp, vertical = 20.dp)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val sheet = selectionMenuIsSheet()
        SharedReaderToolCard(
            state = state,
            tool = tool,
            text = text,
            title = stringResource(titleRes),
            note = state.noteDraft(),
            onNoteChange = { dispatch("noteText:$it") },
            dispatch = dispatch,
            modifier = if (sheet) Modifier
                .fillMaxWidth()
                .toolSheet(written = true)
                .risenEdge()
                .background(Paper)
                .clickable(interactionSource = interactionSource, indication = null) {}
                .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom))
                .padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 16.dp)
            else Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .raisedBox(1.5.dp)
                .clickable(interactionSource = interactionSource, indication = null) {}
                .padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

/** What the listening bar takes at the foot of the page, which the selection's menu leaves free. */
@Composable
fun listeningBarRoom(state: UiState): Dp = when {
    !state.b("r.tts") -> 0.dp
    LocalDensity.current.fontScale > 1.3f -> 84.dp + roundCornerRoom()
    else -> 60.dp + roundCornerRoom()
}

/** Where the selection's menu stands: over or under the words, and how much height it has there. */
internal class SelectionMenuPlace(val above: Boolean, val room: Float)

/**
 * [top] and [bottom] of the words as the window counts, the menu's area beginning [inset] into it and
 * being [height] tall. The words' own handles are left a finger's breadth.
 */
internal fun selectionMenuPlace(top: Float?, bottom: Float?, inset: Float, height: Float): SelectionMenuPlace {
    if (bottom == null || bottom < 0f) return SelectionMenuPlace(above = false, room = height)
    val under = height - (bottom - inset) - inset * 1.4f
    val over = (top ?: bottom).coerceAtLeast(0f) - inset * 2f
    // Room for its two first rows is kept where words fill the page from head to foot.
    val least = minOf(height, inset * 6f)
    return if (under >= over) SelectionMenuPlace(false, under.coerceIn(least, height)) else SelectionMenuPlace(true, over.coerceIn(least, height))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedReaderToolCard(
    state: UiState,
    tool: String,
    text: String,
    title: String,
    note: String,
    onNoteChange: (String) -> Unit,
    dispatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardDispatch: (String) -> Unit = { action ->
        if (action == "saveNoteCard") saveNoteAndOptionalQuote(state, tool, note, dispatch) else dispatch(action)
    }
    CompositionLocalProvider(LocalDispatch provides cardDispatch, LocalCloth provides sheetCloth(state)) {
        // On a phone a note is written on a page of its own, not on a card over the book.
        if (selectionMenuIsSheet() && (tool == "selection" || tool == "annotation")) {
            Box {
                PhoneNotePage(state, tool, text, note, onNoteChange, dispatch, modifier)
                if (state.b(QUOTE_INTO_ASKED)) Box(Modifier.matchParentSize()) { PhoneQuoteIntoSheet(state) }
            }
            return@CompositionLocalProvider
        }
        // A phone's sheet with no dictionary to look in says so, and offers the ways there are instead.
        val noDictionary = selectionMenuIsSheet() && tool == "dictionary" && (state.value("r.tool.sources") as? List<*>)?.isEmpty() == true &&
            state.s("dictionaryImportStatus").isEmpty() && !state.b("r.tool.importing")
        // Outside the app a word is looked up in the system's own dictionary, or in another app that takes it.
        val outside = when {
            state.b("r.tool.sysDictAvailable") -> stringResource(Res.string.tools_system_dictionary) to "systemDictionary:$text"
            state.b("r.tool.elsewhere") -> stringResource(Res.string.reader_word_elsewhere) to "wordElsewhere:$text"
            else -> null
        }
        // Where to look it up is asked with the word itself; a passage is cut to its beginning.
        val where = tool == "elsewhere"
        val whereTitle = if (state.b("r.tool.appsTranslate")) stringResource(Res.string.reader_word_where_translate) else text.replace(Regex("\\s+"), " ").trim().let { if (it.length > 40) it.take(40).trimEnd() + "…" else it }
            .let { stringResource(Res.string.reader_word_where, it) }
        // While the translation waits for a language pack, the sheet speaks of the pack alone.
        val packShown = selectionMenuIsSheet() && tool == "translate" && packStateShown(state.s("r.translate.selectionStatus"))
        // A mark that has a note goes whole into the notebook: its words, what was written and the
        // hand's own lines. While editing a note, the card offers an inline notebook toggle instead
        // of opening a second competing LiveNoteCard.
        val readingSavedNote = tool == "annotation" && state.b(NOTE_READ)
        val marked = tool == "annotation" && (note.isNotBlank() || state.noteCardInk().isNotEmpty())
        val showHeaderQuote = showsToolHeaderQuoteButton(tool, text.isNotBlank(), readingSavedNote, marked)
        val quoteLabel = if (marked) Res.string.scrap_add_to_notebook else Res.string.tools_add_quote
        val quoteAction = if (marked) MARK_TO_NOTEBOOK else if (tool == "inkMark" || tool == "annotation") "liveOpen" else "liveOpen:$text"
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // What is long scrolls between the title and the buttons: on a phone on its side the
            // way to save a note, and the way out, lay under the screen's edge.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val sheet = selectionMenuIsSheet()
            if (sheet) {
                // A sheet's name is in the menu's heavy type, with the cross that shuts it beside it.
                val shut = stringResource(Res.string.tools_close)
                Row(Modifier.toSheetEdges().fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            tool == "translate" -> stringResource(Res.string.reader_translation_title)
                            where -> whereTitle
                            // The dictionary's sheet is named by the word that is looked up.
                            tool == "dictionary" && text.isNotBlank() -> text.replace(Regex("\\s+"), " ").trim().take(48)
                            else -> title
                        }, Modifier.weight(1f), color = Ink,
                        fontFamily = io.github.zaryob.fumiha.core.ui.UiFont, fontSize = 20.sp,
                        lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (text.isNotBlank() && tool != "licenses" && tool != "dictionary" && tool != "footnote" && !where && tool != "translate") {
                        T(stringResource(quoteLabel), quoteAction, primary = true, horizontalPadding = 12.dp, fontSize = 14)
                    }
                    Box(Modifier.size(48.dp).testTag("tool-close").semantics { contentDescription = shut }
                        .eInkAlone().clickable(role = Role.Button) { dispatch("dismissTool") }, contentAlignment = Alignment.Center) {
                        Icon("close", Modifier.size(20.dp), Ink)
                    }
                }
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (where) whereTitle else title,
                    Modifier.weight(1f),
                    color = Ink,
                    fontFamily = if (tabletLayout()) TitleFont else FontFamily.Serif,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = if (tabletLayout()) FontWeight.ExtraBold else FontWeight.Bold,
                )
                if (showHeaderQuote) {
                    T(
                        stringResource(quoteLabel),
                        quoteAction,
                        primary = true,
                        horizontalPadding = 10.dp,
                        fontSize = 13,
                    )
                }
            }

            if (tool == "inkMarks") {
                val strokes = state.ink().withIndex().filter { it.value.kind in penMarkTools }
                if (strokes.isEmpty()) Text(stringResource(Res.string.tools_no_ink_marks), color = InkSecondary)
                strokes.forEachIndexed { order, stroke ->
                    val label = stringResource(sharedInkMarkLabel(stroke.value.kind))
                    T(stringResource(Res.string.tools_ink_mark_item, order + 1, label), "inkMark:${stroke.index}", Modifier.fillMaxWidth())
                }
            } else if (tool == "inkMark" && text.isBlank()) {
                val message = if (state.b("r.tool.inkLoading")) Res.string.tools_ink_reading else Res.string.tools_ink_empty
                Text(stringResource(message), color = InkSecondary)
            } else if (sheet && tool == "footnote") {
                // A footnote is read as the book is: in its face, at its size, with nothing beside it.
                Text(text, Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()), color = Ink,
                    fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 25.sp)
            } else if (tool != "licenses" && !(sheet && (tool == "dictionary" || tool == "translate")) && !where) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(2.5.dp).height(34.dp).background(HighlightAmber.onThisScreen()))
                    Text(
                        text,
                        Modifier.weight(1f).heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                        color = Ink,
                        fontFamily = FontFamily.Serif,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                    )
                }
            }

            if (tool == "translate") {
                val src = state.s("r.translate.src", "en").ifBlank { "en" }
                val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
                val selStatus = state.s("r.translate.selStatus")
                val selResult = state.s("r.translate.selResult")
                val missingModels = state.s("r.translate.selMissing")
                var pickingSide by remember { mutableStateOf<String?>(null) }
                // On a phone's sheet the two languages are named in words, with the turn between them.
                if (sheet) {
                    PhoneLanguagePair(src, dst, Ink, Modifier.toSheetEdges().then(if (packShown) Modifier.nearer() else Modifier), onSwap = { dispatch("translateSwap") }) { pickingSide = it }
                } else Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .languageChip(chosen = pickingSide == "src")
                            .clickable(role = Role.Button) { pickingSide = if (pickingSide == "src") null else "src" }
                            .heightIn(min = touchSize(0.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${src.uppercase()} ▾", color = languageChipInk(pickingSide == "src"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    T("⇄", "translateSwap", horizontalPadding = 10.dp, fontSize = 13)
                    Box(
                        Modifier
                            .languageChip(chosen = pickingSide == "dst")
                            .clickable(role = Role.Button) { pickingSide = if (pickingSide == "dst") null else "dst" }
                            .heightIn(min = touchSize(0.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${dst.uppercase()} ▾", color = languageChipInk(pickingSide == "dst"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (pickingSide != null) {
                    val side = pickingSide!!
                    val activeCode = if (side == "src") src else dst
                    // On a phone the languages are a page of their own.
                    if (sheet) {
                        PhoneLanguagePage(side, src, dst, state.packStates(), onLook = { dispatch("translatePacks") },
                            onStop = { dispatch("translatePackStop:$it") }, onBack = { pickingSide = null }) { code ->
                            pickingSide = null
                            if (code != activeCode) dispatch("translateLang:$side:$code")
                        }
                    } else FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TRANSLATION_LANGUAGES.forEach { lang ->
                            Box(
                                Modifier
                                    .languageChip(chosen = activeCode == lang.code)
                                    .clickable(role = Role.Button) {
                                        pickingSide = null
                                        dispatch("translateLang:$side:${lang.code}")
                                    }
                                    .heightIn(min = touchSize(0.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(lang.label, color = languageChipInk(activeCode == lang.code),
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (sheet) {
                    val watch = rememberPackWatch(selStatus, missingModels, src, dst)
                    val other = otherTarget(src, dst, state.packStates())
                    if (packShown) PhonePackState(selStatus, watch, page = false, Ink, onDownload = { dispatch("translateSelDownload:$it") },
                        onAgain = { dispatch("translateSelection") }, onBack = { dispatch("dismissTool") },
                        onGiveUp = { dispatch("translatePackStop:"); dispatch("dismissTool") },
                        other = other, onOther = { dispatch("translateLang:dst:$other") },
                        onElsewhere = if (state.b("r.tool.elsewhere")) ({ dispatch("wordElsewhereTranslate:$text") }) else null)
                }
                val statusText = if (packShown) "" else when (selStatus) {
                    "need_model" -> stringResource(Res.string.tools_translate_need_model, missingModels.ifBlank { "${src.uppercase()} / ${dst.uppercase()}" })
                    "same_lang" -> stringResource(Res.string.tools_translate_same_lang, src.uppercase())
                    "downloading" -> stringResource(Res.string.tools_translate_downloading)
                    "waiting_wifi" -> stringResource(Res.string.reader_pack_wifi) + ". " + stringResource(Res.string.reader_pack_wifi_body, 30)
                    "offline" -> stringResource(Res.string.reader_pack_offline) + " " + stringResource(Res.string.reader_pack_offline_body)
                    "translating" -> stringResource(Res.string.tools_translate_working)
                    "empty" -> stringResource(Res.string.tools_translate_empty)
                    "error" -> state.s("r.translate.selError").ifBlank { stringResource(Res.string.tools_translate_error) }
                    else -> ""
                }
                if (statusText.isNotEmpty()) {
                    Text(statusText, color = InkSecondary, fontSize = 13.sp)
                }
                if (selStatus == "need_model" && !sheet) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        T(stringResource(Res.string.tools_translate_download_wifi), "translateSelDownload:wifi", primary = true)
                        T(stringResource(Res.string.tools_translate_download_any), "translateSelDownload:any")
                    }
                }
                if (selStatus == "waiting_wifi" && !sheet) T(stringResource(Res.string.reader_side_pack_mobile), "translateSelDownload:any")
                if (selResult.isNotBlank()) {
                    Text(
                        selResult,
                        Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                        color = Ink,
                        // On a phone's sheet the translation is read in the book's own face.
                        fontFamily = if (sheet) FontFamily.Serif else null,
                        fontSize = if (sheet) 17.sp else 16.sp,
                        lineHeight = if (sheet) 26.sp else 24.sp,
                    )
                }
            }

            if (where) TextAppList((state.value("r.tool.apps") as? List<*>)?.filterIsInstance<TextApp>().orEmpty(), sheet) { dispatch("textApp:${it.id}") }

            if (noDictionary) {
                PhoneNoDictionary(outside?.first, onTranslate = { dispatch("translateSelection") },
                    onOutside = { outside?.let { dispatch(it.second) } }, onFile = { dispatch("importDictionary") })
            } else if (tool == "dictionary") {
                val selected = state.value("r.tool.dictionary") as? Long
                val sources = (state.value("r.tool.sources") as? List<*>)?.filterIsInstance<DictionarySource>().orEmpty()
                val importStatus = state.s("dictionaryImportStatus")
                MessageTimeout(importStatus, "dictionaryMessageOver")
                if (importStatus.isNotEmpty()) {
                    Text(importStatus, color = InkSecondary, fontSize = 13.sp)
                } else if (sources.isEmpty() && !sheet) {
                    Text(stringResource(Res.string.tools_dictionary_import_help), color = InkSecondary, fontSize = 13.sp)
                }
                if (sources.size == 1) Text(sources.single().name, color = Ink, fontWeight = FontWeight.Bold)
                if (sources.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sources.forEach { source -> T(source.name, "dictionarySource:${source.id}", selected = source.id == selected) }
                    }
                }
                val meaning = state.s("r.tool.definition")
                Text(
                    remember(meaning, dispatch) {
                        dictionaryMarkup(meaning) { word ->
                            dispatch("set:r.tool.text:$word")
                            dispatch("dictionary")
                        }
                    },
                    Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    color = Ink,
                    lineHeight = 22.sp,
                )
            }

            if (tool == "selection" || tool == "annotation") {
                // A saved mark's note is read first, as it was written; Edit opens the field and the pad.
                if (tool == "annotation" && state.b(NOTE_READ)) {
                    NoteReading(state, note, Modifier.fillMaxWidth())
                } else {
                    Text(stringResource(Res.string.tools_note_hint), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .plane()
                            .padding(10.dp),
                    ) {
                        BasicTextField(
                            note,
                            { onNoteChange(it.take(NOTE_LENGTH)) },
                            Modifier.fillMaxWidth(),
                            textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                            cursorBrush = SolidColor(Ink),
                            minLines = 2,
                            maxLines = 6,
                        )
                    }
                    NoteInkPad(state, "note", state.noteCardInk(), Modifier.fillMaxWidth())
                    if (text.isNotBlank()) TabletNoteQuoteRow(state)
                }
            } else if (tool == "licenses") {
                val kind = state.s("r.tool.licenseKind")
                val intro = if (kind == "fumiha") Res.string.tools_license_fumiha else Res.string.tools_license_third_party
                val licenseText by produceState(text, kind, text) {
                    if (text.isNotBlank()) {
                        value = text
                    } else {
                        val file = if (kind == "fumiha") "licenses/fumiha.txt" else "licenses/third_party.txt"
                        value = runCatching { Res.readBytes("files/$file").decodeToString() }.getOrDefault("")
                    }
                }
                Text(stringResource(intro), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
                if (licenseText.isNotBlank()) {
                    Text(
                        // The licence's own lines are as wide as a typewriter's; on a narrow page each broke
                        // once more. Its paragraphs are laid out anew, its headings and lists stay.
                        remember(licenseText, kind) { if (kind == "fumiha") licenseText.replace(brokenLine, " ") else licenseText },
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .plane()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        color = InkSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }

            }

            // Under a footnote or a translation on a phone's sheet: copy it, or take it into a note.
            val translated = tool == "translate" && !packShown
            if ((tool == "footnote" || translated) && text.isNotBlank() && selectionMenuIsSheet()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                @Composable
                fun way(icon: String?, label: String, tag: String, action: String, main: Boolean = false) = Row(
                    Modifier.weight(1f).height(52.dp).background(if (main) Ink else io.github.zaryob.fumiha.core.ui.PaperTint)
                        .then(if (translated) Modifier.eInkAlone(main = main) else Modifier).testTag(tag)
                        .clickable(role = Role.Button) { dispatch(action) }.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) Icon(icon, Modifier.size(20.dp), Ink)
                    Text(label, color = if (main) Paper else Ink, fontSize = 16.sp, fontWeight = if (main) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = io.github.zaryob.fumiha.core.ui.UiFont, maxLines = 1)
                }
                if (translated) {
                    // There is something to copy once the translation has come.
                    if (state.s("r.translate.selResult").isNotBlank()) way("copy", stringResource(Res.string.tools_copy_selection), "translate-copy", "copyTranslation")
                    way(null, stringResource(Res.string.tools_add_quote), "translate-note", "liveOpen:$text", main = true)
                } else {
                    way("copy", stringResource(Res.string.tools_copy_selection), "footnote-copy", "copySelection")
                    way(null, stringResource(Res.string.tools_add_quote), "footnote-note", "liveOpen:$text")
                }
            }
            // On a phone's sheet the dictionary's other ways are rows of a list, as in the menus.
            if (noDictionary || packShown || ((where || translated) && selectionMenuIsSheet())) Unit
            else if (tool == "dictionary" && selectionMenuIsSheet()) Column(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.padding(bottom = 8.dp).height(52.dp).background(io.github.zaryob.fumiha.core.ui.PaperTint).testTag("dictionary-translate")
                        .clickable(role = Role.Button) { dispatch("translateSelection") }.padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(Res.string.tools_translate), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        fontFamily = io.github.zaryob.fumiha.core.ui.UiFont, maxLines = 1)
                }
                if (outside != null) SharedSelectionListRow(outside.first, outside.second, dispatch,
                    lastRow = state.b("r.tool.importing"))
                if (!state.b("r.tool.importing")) SharedSelectionListRow(stringResource(Res.string.tools_dictionary_file), "importDictionary", dispatch, lastRow = true)
            } else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tool == "dictionary") {
                    if (!state.b("r.tool.importing")) {
                        T(stringResource(Res.string.tools_dictionary_file), "importDictionary")
                    }
                    if (outside != null) T(outside.first, outside.second)
                } else if (tool == "translate") {
                    if (state.s("r.translate.selResult").isNotBlank()) {
                        T(stringResource(Res.string.tools_translate_copy), "copyTranslation", primary = true)
                    }
                    if (state.s("r.translate.selStatus") in listOf("error", "offline") && !selectionMenuIsSheet()) {
                        T(stringResource(Res.string.tools_translate_retry), "translateSelection")
                    }
                } else if (tool == "inkMark") {
                    if (!state.b("r.tool.inkLoading") && !state.b("r.tool.inkOcr")) {
                        T(stringResource(Res.string.tools_ink_ocr), "inkMarkOcr:${state.i("r.tool.inkIndex")}")
                    }
                    if (text.isNotBlank()) {
                        T(stringResource(Res.string.tools_dictionary), "dictionary")
                        T(stringResource(Res.string.tools_translate), "translateSelection")
                    }
                    T(stringResource(Res.string.tools_ink_marks), "inkMarks")
                } else if (tool == "selection") {
                    T(stringResource(Res.string.tools_sel_save_note), "saveNoteCard", primary = true)
                } else if (tool == "annotation") {
                    if (state.b(NOTE_READ)) {
                        T(tr("Düzenle"), "noteEdit", primary = true)
                        // The mark's own menu is a tap away, with its colour and its ways to copy.
                        T(tr("İşaret"), "annotationMenu")
                    } else {
                        T(stringResource(Res.string.tools_save_note), "saveNoteCard", primary = true)
                    }
                    T(stringResource(Res.string.tools_sel_remove), "annotationDelete:${state.s("r.tool.id")}", icon = "trash")
                    T(stringResource(Res.string.tools_open_annotation), "annotationGo:${state.s("r.tool.id")}")
                }
                Spacer(Modifier.weight(1f))
                // A sheet has its cross at the head; the word is for the card.
                if (!selectionMenuIsSheet()) T(stringResource(Res.string.tools_close), "dismissTool")
            }
        }
    }
}

/**
 * A saved mark's note as it was kept: the words as typed and the hand's own lines beneath them,
 * with no field or pad over them until Edit is asked for.
 */
@Composable
private fun NoteReading(state: UiState, note: String, modifier: Modifier) {
    if (note.isNotBlank()) Text(
        note.trim(), modifier, color = Ink, fontSize = 15.sp, lineHeight = 22.sp,
    )
    val ink = state.noteCardInk()
    if (ink.isNotEmpty()) NoteInkPad(state, "note", ink, Modifier.fillMaxWidth(), active = false, editable = false)
}

/** Whether the tool card header offers a quote/notebook button (hidden while editing a note to avoid opening a second editor). */
internal fun showsToolHeaderQuoteButton(tool: String, hasText: Boolean, readingSavedNote: Boolean, hasSavedNote: Boolean): Boolean {
    if (!hasText || tool == "licenses" || tool == "elsewhere") return false
    return when (tool) {
        "selection" -> false
        "annotation" -> readingSavedNote && hasSavedNote
        else -> true
    }
}

/** Saves a note card's text/ink and forwards its quoted passage to the notebook when toggled on. */
internal fun saveNoteAndOptionalQuote(state: UiState, tool: String, note: String, dispatch: (String) -> Unit) {
    val written = note.isNotBlank() || state.noteCardInk().isNotEmpty()
    val mark = if (tool == "annotation") state.s("r.tool.id") else NEW_NOTE
    val quoteToo = state.b(QUOTE_TOO)
    when {
        tool == "annotation" -> dispatch("annotationEdit:$note")
        written -> dispatch("saveMark:$note")
        // Nothing was written to the words: they go to the notebook alone.
        quoteToo -> dispatch(ADD_QUOTE_HERE)
        else -> dispatch("dismissTool")
    }
    // The page of the book says that the note was kept, and offers the way back into it;
    // with the quote it says so once that has its place.
    if (quoteToo && (written || tool == "annotation")) dispatch("$QUOTE_OF_NOTE:$mark")
    else if (written) dispatch("set:$NOTE_KEPT:$mark")
}

/** Whether the selection menu is acting on a saved mark that already carries text or handwriting. */
internal fun UiState.selectionHasSavedNote(): Boolean =
    s("r.tool.mode") == "annotation" && (s("r.tool.note").isNotBlank() || noteCardInk().isNotEmpty())

@Composable
private fun SelectionNotePreview(state: UiState, modifier: Modifier, onOpen: () -> Unit) {
    val note = state.s("r.tool.note").trim()
    val hasInk = state.noteCardInk().isNotEmpty()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .bottomRule(1.dp, ruleColour())
            .testTag("selection-note-preview")
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon("note", Modifier.size(16.dp), InkSecondary)
        Text(
            note.ifEmpty { stringResource(Res.string.reader_note_hand) },
            Modifier.weight(1f),
            color = Ink,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (note.isNotEmpty() && hasInk) Icon("pen", Modifier.size(14.dp), InkSecondary)
    }
}

@Composable
fun SharedSelectionMenu(
    state: UiState,
    existing: Boolean,
    landscape: Boolean,
    dispatch: (String) -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: @Composable (() -> Unit)? = null,
    spokenNameLabel: String? = null,
    showClose: Boolean = false,
) {
    val swatch = if (highlightsInGrey) highlightSwatch(state.i("r.hlc"), Ink) else if (state.color) {
        SHARED_HIGHLIGHT_SWATCHES[state.i("r.hlc").coerceIn(SHARED_HIGHLIGHT_SWATCHES.indices)].copy(alpha = .45f)
    } else Ink.copy(alpha = .18f)
    var more by remember(state.s("r.tool.mode"), state.s("r.tool.id")) { mutableStateOf(false) }
    if (selectionMenuLies()) {
        CompositionLocalProvider(LocalCloth provides sheetCloth(state)) {
            PhoneSelectionSheet(state, existing, landscape, swatch, dispatch, modifier, spokenNameLabel)
        }
        return
    }

    val hasNote = existing && state.selectionHasSavedNote()
    val line = partLine()
    Column(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .raisedBox(1.dp)
            .consumeBackgroundTaps()
            // The words the tools act on, announced with them; the menu itself shows no excerpt.
            .semantics { stateDescription = state.s("r.tool.text").take(200) }
            .testTag("selection-menu")
            .verticalScroll(rememberScrollState()),
    ) {
        if (hasNote) SelectionNotePreview(state, Modifier) { dispatch("noteTool") }
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                "highlight" to Res.string.tools_highlight,
                "underline" to Res.string.tools_underline,
                "strike" to Res.string.tools_sel_strike,
                "wavy" to Res.string.tools_sel_wavy,
                "box" to Res.string.tools_sel_box,
            ).forEachIndexed { index, (style, labelRes) ->
                if (index > 0) SharedStripDivider()
                SharedMarkCell(style, stringResource(labelRes), swatch, Modifier.weight(1f)) {
                    dispatch("markSelection:$style")
                }
            }
        }
        if (state.choosesHighlight()) SharedSelectionColorRow(state, dispatch)
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .drawBehind {
                    val s = 1.dp.toPx()
                    drawLine(line, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SharedStripCell(
                text = stringResource(Res.string.scrap_add_to_notebook),
                tag = "selection-add-notebook",
                modifier = Modifier.weight(1.4f),
            ) { dispatch(if (landscape) "scrapAdd:split" else "scrapAdd:full") }
            SharedStripDivider()
            SharedStripCell(stringResource(if (hasNote) Res.string.tools_edit_note else Res.string.tools_sel_note), "selection-action-noteTool", Modifier.weight(1f)) {
                dispatch("noteTool")
            }
            SharedStripDivider()
            SharedStripCell(stringResource(Res.string.tools_copy_selection), "selection-action-copySelection", Modifier.weight(1f)) {
                dispatch("copySelection")
            }
            if (existing) {
                SharedStripDivider()
                SharedStripCell(
                    text = stringResource(Res.string.tools_sel_remove),
                    tag = "selection-remove",
                    modifier = Modifier.weight(1.1f),
                ) { dispatch("annotationDelete:${state.s("r.tool.id")}") }
            }
            if (!existing && dragHandle != null) {
                SharedStripDivider()
                dragHandle()
            }
            SharedStripDivider()
            SharedStripCell(
                text = "···",
                tag = "selection-more",
                modifier = Modifier.width(54.dp),
                accessibilityLabel = stringResource(Res.string.scrap_more),
                active = more,
            ) { more = !more }
        }
        if (!existing && state.b("r.ttsHere")) {
            val listen = stringResource(Res.string.tools_listen_here)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .drawBehind {
                        val s = 1.dp.toPx()
                        drawLine(line, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                    }
                    .testTag("selection-listen")
                    .semantics { contentDescription = listen }
                    .clickable(interactionSource = null, indication = eInkPress(), role = Role.Button) { dispatch("ttsHere") },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon("speak", Modifier.size(20.dp), Ink)
                Text(listen, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        if (more) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val s = 1.dp.toPx()
                        drawLine(line, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
                    }
                    .padding(horizontal = 16.dp),
            ) {
                SharedSelectionListRow(stringResource(Res.string.tools_dictionary), "dictionary", dispatch)
                SharedSelectionListRow(stringResource(Res.string.tools_translate), "translateSelection", dispatch)
                if (state.b("r.searchSupported")) {
                    SharedSelectionListRow(stringResource(Res.string.tools_search_selection), "findSelection", dispatch)
                }
                if (spokenNameLabel != null) SharedSelectionListRow(spokenNameLabel, "ttsName", dispatch)
                SharedSelectionListRow(stringResource(Res.string.tools_share_selection), "shareSelection", dispatch,
                    lastRow = !showClose)
                // Without a full-screen layer to close the tools, the menu itself offers it.
                if (showClose) SharedSelectionListRow(stringResource(Res.string.tools_close), "dismissTool", dispatch,
                    lastRow = true)
            }
        }
    }
}

@Composable
private fun SharedStripDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(partLine()))
}

@Composable
private fun SharedMarkCell(style: String, label: String, swatch: Color, modifier: Modifier, tight: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .testTag("selection-style-$style")
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            // Five of them share a phone's width.
            .padding(horizontal = if (tight) 2.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            modifier = Modifier.sharedMarkSample(style, swatch),
            color = Ink,
            fontSize = if (tight) 13.sp else 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SharedSelectionColorRow(state: UiState, dispatch: (String) -> Unit) {
    val colorLabels = listOf(
        Res.string.tools_sel_yellow,
        Res.string.tools_sel_blue,
        Res.string.tools_sel_green,
        Res.string.tools_sel_pink,
    )
    val line = partLine()
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .drawBehind {
                val s = 1.dp.toPx()
                drawLine(line, Offset(0f, s / 2f), Offset(size.width, s / 2f), s)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A mark shows the colour it has; words not marked yet show the one they would get.
        val chosen = if (state.s("r.tool.mode") == "annotation") state.i("r.tool.color", -1) else state.i("r.hlc")
        SHARED_HIGHLIGHT_SWATCHES.forEachIndexed { index, color ->
            val active = chosen == index
            val label = highlightSpoken(index, stringResource(colorLabels[index]))
            if (index > 0) SharedStripDivider()
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("selection-color-$index")
                    .semantics(mergeDescendants = true) {
                        if (active) selected = true
                        if (highlightsInGrey) contentDescription = label
                    }
                    .clickable(role = Role.Button) {
                        dispatch("set:r.hlc:$index")
                        dispatch(state.colourMark())
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .then(if (active) Modifier.sampleInUse() else Modifier)
                        .size(width = 22.dp, height = 14.dp)
                        .background(highlightSwatch(index, color))
                        .then(if (highlightsInGrey) Modifier.drawBehind {
                            drawGreyHighlightEdge(index, Ink)
                        } else Modifier)
                        .sampleOutline(),
                )
                if (!highlightsInGrey) Text(
                    label,
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SharedStripCell(
    text: String,
    tag: String,
    modifier: Modifier,
    accessibilityLabel: String = text,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .height(48.dp)
            .testTag(tag)
            .semantics {
                contentDescription = accessibilityLabel
                if (active) selected = true
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        WholeWords(
            text,
            Modifier.fillMaxWidth(),
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            inner = if (active) Modifier.drawBehind {
                val h = 2.dp.toPx()
                drawRect(Ink, Offset(0f, size.height + 2.dp.toPx()), Size(size.width, h))
            } else Modifier,
        )
    }
}

/** What a touch on a colour does once it is chosen: words are highlighted in it, and a frame stays a frame. */
internal fun UiState.colourMark(): String =
    if (s("r.tool.mode") == "annotation" && s("r.tool.style") == "box") "markSelection:box" else "markSelection:highlight"

private fun Modifier.sharedMarkSample(style: String, swatch: Color): Modifier = drawWithContent {
    val stroke = 1.5.dp.toPx()
    when (style) {
        "highlight" -> {
            drawRect(swatch, Offset(0f, size.height * 0.15f), Size(size.width, size.height * 0.78f))
            drawContent()
        }
        "underline" -> {
            drawContent()
            val y = size.height + 1.dp.toPx()
            drawLine(Ink, Offset(0f, y), Offset(size.width, y), stroke)
        }
        "strike" -> {
            drawContent()
            val y = size.height * 0.54f
            drawLine(Ink, Offset(0f, y), Offset(size.width, y), stroke)
        }
        "wavy" -> {
            drawContent()
            val y = size.height + 2.dp.toPx()
            val wave = 2.5.dp.toPx()
            val path = Path().apply {
                moveTo(0f, y)
                var x = 0f
                var up = true
                while (x < size.width) {
                    val next = minOf(x + wave * 2f, size.width)
                    quadraticTo((x + next) / 2f, y + if (up) -wave else wave, next, y)
                    x = next
                    up = !up
                }
            }
            drawPath(path, Ink, style = Stroke(1.3.dp.toPx()))
        }
        "box" -> {
            drawContent()
            val beside = 5.dp.toPx()
            val over = 2.5.dp.toPx()
            drawRect(Ink, Offset(-beside, -over), Size(size.width + beside * 2, size.height + over * 2), style = Stroke(stroke))
        }
        else -> drawContent()
    }
}

@Composable
private fun SharedSelectionListRow(label: String, action: String, dispatch: (String) -> Unit, lastRow: Boolean = false) {
    // On a phone's sheet a row is a little taller and heavier, under a thin grey rule, with a mark that it leads on.
    val sheet = selectionMenuIsSheet()
    val rule = if (sheet) io.github.zaryob.fumiha.core.ui.Hairline else ruleColour()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (sheet) 54.dp else 48.dp)
            .let {
                if (lastRow) it else it.drawBehind {
                    val s = 1.dp.toPx()
                    drawLine(rule, Offset(0f, size.height - s / 2f), Offset(size.width, size.height - s / 2f), s)
                }
            }
            .testTag("selection-action-$action")
            .semantics { contentDescription = label }
            .clickable(role = Role.Button) { dispatch(action) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sheet) {
            Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = io.github.zaryob.fumiha.core.ui.UiFont,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text("›", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        } else Text(label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Normal, maxLines = 1)
    }
}

private fun sharedInkMarkLabel(kind: String): StringResource = when (kind) {
    "underline" -> Res.string.reader_underline_pen
    "strike" -> Res.string.reader_strike_pen
    else -> Res.string.reader_marker_pen
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedSpokenNameCard(state: UiState, dispatch: (String) -> Unit) {
    val name = state.s("r.tool.name")
    var reading by remember(name) { mutableStateOf(state.s("r.tool.reading")) }
    val label = stringResource(Res.string.tools_name_reading)
    Column(
        Modifier.fillMaxWidth().raisedBox(1.5.dp).padding(20.dp).testTag("spoken-name"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(Res.string.tools_name_fix),
            color = Ink,
            fontFamily = TitleFont,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(name, color = Ink, fontSize = 22.sp, fontFamily = TitleFont, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.tools_name_hint), color = InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).plane(1.5.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                reading,
                { reading = it.take(120) },
                Modifier.fillMaxWidth().testTag("spoken-name-field").semantics { contentDescription = label },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 18.sp),
                cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (reading.isNotBlank()) dispatch("ttsNameSave:$reading") }),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T(stringResource(Res.string.tools_name_save), "ttsNameSave:$reading", primary = true, disabled = reading.isBlank())
            T(
                stringResource(if (state.b("r.voice.sampling")) Res.string.tools_voice_sampling else Res.string.tools_name_try),
                "ttsNameTry:$reading",
                disabled = reading.isBlank(),
            )
            if (state.b("r.tool.nameOwn")) T(stringResource(Res.string.tools_name_forget), "ttsNameSave:")
            T(stringResource(Res.string.tools_close), "dismissTool", outlined = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedRelinkDialog(state: UiState, text: String, dispatch: (String) -> Unit) {
    if (selectionMenuIsSheet()) {
        PhoneRelinkPage(state, text, dispatch)
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .raisedBox(1.5.dp)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("relink-dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.tools_relink_title),
            color = Ink,
            fontFamily = TitleFont,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        val missingLabel = text.ifBlank { stringResource(Res.string.scrap_source) }
        Text(stringResource(Res.string.tools_relink_missing, missingLabel), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
        val matches = (state.value("r.tool.relinkMatches") as? List<*>).orEmpty()
            .filterIsInstance<Pair<*, *>>()
        if (matches.isNotEmpty()) {
            Text(stringResource(Res.string.tools_relink_matches), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(stringResource(Res.string.tools_relink_choose_file), "relinkPickFile", primary = true)
            Spacer(Modifier.weight(1f))
            T(stringResource(Res.string.tools_close), "dismissTool")
        }
    }
}

/** The cloth of the book a phone's sheet or a tablet's card stands over: they are drawn beside the reader, not in it. Elsewhere it stays as it is. */
@Composable
private fun sheetCloth(state: UiState): Cloth? = if (selectionMenuLies() || tabletLayout()) bookCloth(state.i("r.book")) else LocalCloth.current

/** Whether what is done with chosen words is a sheet across the foot of the screen: on an upright phone, and on one that is opened out, however it is held. */
@Composable
fun selectionMenuIsSheet(): Boolean {
    val window = io.github.zaryob.fumiha.core.ui.LocalWindowLayout.current
    return window.isOpenedPhone || window.isSmallScreen && window.heightDp > window.widthDp
}

/** Whether the menu for chosen words lies across the foot of the screen: on any phone, on its side too. */
@Composable
fun selectionMenuLies(): Boolean = selectionMenuIsSheet() || phoneOnSide()

/**
 * What is done with chosen words, on a phone: a sheet with the kinds of mark in one row, the
 * colours under them, and everything else as a grid of signs with their names. Nothing is hidden
 * behind a "more".
 */
@Composable
private fun PhoneSelectionSheet(
    state: UiState, existing: Boolean, landscape: Boolean, swatch: Color, dispatch: (String) -> Unit, modifier: Modifier,
    spokenNameLabel: String?,
) {
    val face = io.github.zaryob.fumiha.core.ui.UiFont
    val rule = io.github.zaryob.fumiha.core.ui.Hairline
    val line = io.github.zaryob.fumiha.core.ui.Accent
    val close = stringResource(Res.string.tools_close)
    // Where the sheet lies against the head or the foot of the screen, it keeps clear of the clock
    // and the camera above and of the system's bar below.
    val density = LocalDensity.current
    val safeTop = androidx.compose.foundation.layout.WindowInsets.safeDrawing.getTop(density)
    val safeBottom = androidx.compose.foundation.layout.WindowInsets.safeDrawing.getBottom(density)
    var headRoom by remember { mutableStateOf(0) }
    var footRoom by remember { mutableStateOf(0) }
    var atHead by remember { mutableStateOf(false) }
    var signsHeight by remember { mutableStateOf(0) }
    val signsGround = io.github.zaryob.fumiha.core.ui.PaperTint
    Column(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { at ->
                val top = at.positionInWindow().y
                val whole = at.findRootCoordinates().size.height
                headRoom = if (top < safeTop) safeTop else 0
                atHead = top < 1f && at.size.height < whole
                footRoom = if (top + at.size.height > whole - safeBottom) safeBottom else 0
            }
            // Against the head of the screen it is the sheet's foot that lies over the page.
            .then(if (atHead) Modifier.fallenEdge() else Modifier.risenEdge())
            .background(Paper)
            // The grey the signs stand on goes on behind an iPhone's home bar, and beside its camera.
            .then(if (atHead || io.github.zaryob.fumiha.core.ui.LocalScreenEdges.current.none) Modifier else Modifier.drawIntoEdges { reach ->
                val high = signsHeight + footRoom + reach.bottom
                drawRect(signsGround, Offset(-reach.left, size.height + reach.bottom - high), androidx.compose.ui.geometry.Size(size.width + reach.left + reach.right, high))
            })
            .padding(top = with(density) { headRoom.toDp() }, bottom = with(density) { footRoom.toDp() })
            .consumeBackgroundTaps()
            // The words the tools act on, announced with them; the menu itself shows no excerpt.
            .semantics { stateDescription = state.s("r.tool.text").take(200) }
            .testTag("selection-menu")
            .verticalScroll(rememberScrollState()),
    ) {
        val lying = phoneOnSide()
        val opened = phoneOpened()
        val hasNote = existing && state.selectionHasSavedNote()
        if (hasNote && !lying) SelectionNotePreview(state, Modifier) { dispatch("noteTool") }
        // What a dictionary on the device says of a single chosen word stands under the word itself.
        val meaning = if (existing || lying) "" else state.s("r.tool.meaning.text")
        val headed = if (meaning.isEmpty()) Modifier.bottomRule(1.dp, rule) else Modifier
        // A name whose reading aloud can be mended heads the sheet, with the way to do it beside it.
        if ((spokenNameLabel != null || meaning.isNotEmpty()) && !lying) Row(
            Modifier.fillMaxWidth().height(52.dp).then(headed).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(state.s("r.tool.text").replace(Regex("\\s+"), " ").trim(), Modifier.weight(1f), color = Ink, fontSize = 20.sp, lineHeight = 25.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = face, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (spokenNameLabel != null) Box(Modifier.height(48.dp).testTag("selection-action-ttsName").semantics { contentDescription = spokenNameLabel }
                .clickable(role = Role.Button) { dispatch("ttsName") }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.reader_word_fix_reading), color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                    fontFamily = face, maxLines = 1)
            }
        }
        if (meaning.isNotEmpty()) Column(
            Modifier.fillMaxWidth().bottomRule(1.dp, rule).padding(start = 20.dp, end = 20.dp, bottom = 14.dp).testTag("selection-meaning"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(meaning, color = Ink, fontSize = 16.sp, lineHeight = 23.sp, fontFamily = face, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val source = state.s("r.tool.meaning.source")
            if (source.isNotEmpty()) Text(source, color = InkSecondary, fontSize = 13.sp, lineHeight = 17.sp, fontFamily = face, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val marks = @Composable { place: Modifier -> Row(place, verticalAlignment = Alignment.CenterVertically) {
            listOf(
                "highlight" to Res.string.tools_highlight,
                "underline" to Res.string.tools_underline,
                "strike" to Res.string.tools_sel_strike,
                "wavy" to Res.string.reader_sel_wavy_short,
                "box" to Res.string.tools_sel_box,
            ).forEachIndexed { index, (style, labelRes) ->
                if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(rule))
                SharedMarkCell(style, stringResource(labelRes), swatch, Modifier.weight(1f), tight = true) { dispatch("markSelection:$style") }
            }
        } }
        val colours = @Composable { place: Modifier ->
            val colorLabels = listOf(Res.string.tools_sel_yellow, Res.string.tools_sel_blue, Res.string.tools_sel_green, Res.string.tools_sel_pink)
            // A mark shows the colour it has; words not marked yet show the one they would get.
            val chosen = if (state.s("r.tool.mode") == "annotation") state.i("r.tool.color", -1) else state.i("r.hlc")
            Row(place.padding(start = if (lying) 14.dp else 16.dp, top = if (lying || opened) 0.dp else 6.dp, end = 4.dp, bottom = if (lying || opened) 0.dp else 6.dp),
                horizontalArrangement = Arrangement.spacedBy(if (lying || opened) 10.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SHARED_HIGHLIGHT_SWATCHES.forEachIndexed { index, color ->
                    val active = chosen == index
                    val label = highlightSpoken(index, stringResource(colorLabels[index]))
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp)
                            .testTag("selection-color-$index")
                            .semantics { contentDescription = label; if (active) selected = true }
                            .clickable(role = Role.Button) {
                                dispatch("set:r.hlc:$index")
                                dispatch(state.colourMark())
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            // Shown as the mark it leaves on the page: the colour laid thinly on the paper.
                            Modifier.fillMaxWidth().height(if (lying || opened) 34.dp else 36.dp).background(Paper).background(highlightSwatch(index, color.copy(alpha = .45f)))
                                .then(if (highlightsInGrey) Modifier.drawBehind {
                                    drawGreyHighlightEdge(index, Ink)
                                } else Modifier)
                                .then(if (active) Modifier.border(3.dp, line) else Modifier),
                        )
                    }
                }
                Box(Modifier.size(48.dp).testTag("selection-close").semantics { contentDescription = close }
                    .eInkAlone().clickable(role = Role.Button) { dispatch("dismissTool") }, contentAlignment = Alignment.Center) {
                    Icon("close", Modifier.size(20.dp), Ink)
                }
            }
        }
        // On a phone on its side the marks and their colours share one low row, so the words stay in sight over it.
        if (lying) Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
            marks(Modifier.weight(if (state.choosesHighlight()) .46f else 1f).fillMaxHeight())
            if (state.choosesHighlight()) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(rule))
                colours(Modifier.weight(.54f))
            }
        } else if (opened && state.choosesHighlight()) io.github.zaryob.fumiha.core.ui.FoldHalves(
            // On an opened phone the marks lie before the fold and their colours after it.
            align = Alignment.CenterVertically,
            first = { marks(Modifier.fillMaxWidth().height(58.dp)) },
            second = { colours(Modifier.fillMaxWidth()) },
        ) else {
            marks(Modifier.fillMaxWidth().height(52.dp))
            if (state.choosesHighlight()) {
                if (!existing && !highlightsInGrey) Text(stringResource(Res.string.reader_sel_colour_hint), Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, end = 16.dp),
                    color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = face)
                colours(Modifier.fillMaxWidth())
            }
        }
        // On a phone the quote goes in by itself and the page stays; larger screens have the notebook beside it to place it on.
        val toNotebook = if (phoneReader()) io.github.zaryob.fumiha.state.ADD_QUOTE_HERE else if (landscape) "scrapAdd:split" else "scrapAdd:full"
        val deeds = if (existing) buildList {
            // On a mark that is there already, what is done with the mark itself comes first.
            add(Triple("note", stringResource(if (hasNote) Res.string.tools_edit_note else Res.string.tools_sel_note), "noteTool"))
            add(Triple("notes", stringResource(Res.string.reader_sel_to_notebook), toNotebook))
            add(Triple("copy", stringResource(Res.string.tools_copy_selection), "copySelection"))
            add(Triple("trash", stringResource(Res.string.tools_sel_remove), "annotationDelete:${state.s("r.tool.id")}"))
            add(Triple("dict", stringResource(Res.string.tools_dictionary), "dictionary"))
            add(Triple("translate", stringResource(Res.string.tools_translate), "translateSelection"))
            // Eight in two rows: where the mark can be read aloud from, that takes the place of the search.
            if (state.b("r.ttsHere")) add(Triple("speak", stringResource(Res.string.tools_listen), "ttsHere"))
            else if (state.b("r.searchSupported")) add(Triple("search", stringResource(Res.string.tools_search_selection), "findSelection"))
            add(Triple("share", stringResource(Res.string.tools_share_selection), "shareSelection"))
        } else buildList {
            add(Triple("dict", stringResource(Res.string.tools_dictionary), "dictionary"))
            add(Triple("translate", stringResource(Res.string.tools_translate), "translateSelection"))
            add(Triple("note", stringResource(Res.string.tools_sel_note), "noteTool"))
            add(Triple("notes", stringResource(Res.string.reader_sel_to_notebook), toNotebook))
            add(Triple("copy", stringResource(Res.string.tools_copy_selection), "copySelection"))
            if (state.b("r.ttsHere")) add(Triple("speak", stringResource(Res.string.tools_listen), "ttsHere"))
            if (state.b("r.searchSupported")) add(Triple("search", stringResource(Res.string.tools_search_selection), "findSelection"))
            add(Triple("share", stringResource(Res.string.tools_share_selection), "shareSelection"))
        }
        // On its side the phone has no height for that head: the way to mend the reading stands among the rest.
        val cells = if (lying && spokenNameLabel != null) deeds + Triple("pen", stringResource(Res.string.reader_word_fix_reading), "ttsName") else deeds
        val tags = mapOf("ttsName" to "selection-action-ttsName", "noteTool" to "selection-action-noteTool", "copySelection" to "selection-action-copySelection", "ttsHere" to "selection-listen")
        Column(Modifier.fillMaxWidth().onSizeChanged { signsHeight = it.height }.background(signsGround).padding(vertical = if (lying || opened) 0.dp else 4.dp)) {
            val across = if (lying || opened) cells.size else 4
            cells.chunked(across).forEach { row ->
                Row(Modifier.fillMaxWidth().height(if (lying || opened) 62.dp else 60.dp)) {
                    row.forEach { (icon, label, action) ->
                        val tag = when {
                            action.startsWith("scrapAdd") -> "selection-add-notebook"
                            action.startsWith("annotationDelete") -> "selection-remove"
                            else -> tags[action] ?: "selection-$action"
                        }
                        Column(
                            Modifier.weight(1f).fillMaxHeight().testTag(tag).semantics(mergeDescendants = true) { contentDescription = label }
                                .clickable(role = Role.Button) { dispatch(action) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                        ) {
                            Icon(icon, Modifier.size(22.dp), Ink)
                            Text(label, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = face, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Where the way a name is read aloud is set: a framed card in the middle of the screen, and on an
 * upright phone a sheet across its foot, over the keyboard.
 */
@Composable
fun SharedSpokenNameHost(
    state: UiState, dispatch: (String) -> Unit,
    /** Run inside the sheet's own window: where the platform dims the page behind a window, this is where it is told not to. */
    inWindow: @Composable () -> Unit = {},
) {
    if (!selectionMenuIsSheet()) {
        Dialog(onDismissRequest = { dispatch("dismissTool") }) {
            io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
            SharedSpokenNameCard(state, dispatch)
        }
        return
    }
    Dialog(onDismissRequest = { dispatch("dismissTool") }, properties = sheetWindow()) {
        inWindow()
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dispatch("dismissTool") }
                .imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) { CompositionLocalProvider(LocalCloth provides sheetCloth(state)) { PhoneSpokenNameSheet(state, dispatch) } }
    }
}

/** The sheet that asks how a name is to be read: the name in its question, a box to write it as it sounds, and to hear it or keep it. */
@Composable
private fun PhoneSpokenNameSheet(state: UiState, dispatch: (String) -> Unit) {
    val name = state.s("r.tool.name")
    var reading by remember(name) { mutableStateOf(state.s("r.tool.reading")) }
    val label = stringResource(Res.string.tools_name_reading)
    val shut = stringResource(Res.string.tools_close)
    val face = io.github.zaryob.fumiha.core.ui.UiFont
    val plane = io.github.zaryob.fumiha.core.ui.PaperTint
    val line = io.github.zaryob.fumiha.core.ui.Accent
    // The box is ready to be typed in as the sheet opens.
    val nameBox = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { nameBox.requestFocus() } }
    Column(
        Modifier.fillMaxWidth().risenEdge().background(Paper)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp).testTag("spoken-name"),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.reader_name_how, name), Modifier.weight(1f), color = Ink, fontSize = 20.sp, lineHeight = 25.sp,
                fontWeight = FontWeight.ExtraBold, fontFamily = face, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Box(Modifier.size(48.dp).semantics { contentDescription = shut }.eInkAlone().clickable(role = Role.Button) { dispatch("dismissTool") },
                contentAlignment = Alignment.Center) { Icon("close", Modifier.size(20.dp), Ink) }
        }
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(plane).drawBehind {
                val thick = 4.dp.toPx()
                drawRect(line, Offset(0f, size.height - thick), androidx.compose.ui.geometry.Size(size.width, thick))
            }.padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                reading,
                { reading = it.take(120) },
                Modifier.weight(1f).focusRequester(nameBox).testTag("spoken-name-field").semantics { contentDescription = label },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = face),
                cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (reading.isNotBlank()) dispatch("ttsNameSave:$reading") }),
            )
            if (reading.isNotEmpty()) Box(Modifier.size(48.dp).eInkAlone().clickable(role = Role.Button) { reading = "" }, contentAlignment = Alignment.Center) {
                Icon("close", Modifier.size(18.dp), Ink)
            }
        }
        Text(stringResource(Res.string.reader_name_hint_short), Modifier.padding(top = 8.dp, bottom = 12.dp), color = Ink, fontSize = 13.sp,
            lineHeight = 18.sp, fontFamily = face)
        val ready = reading.isNotBlank()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.weight(1f).height(52.dp).background(plane).testTag("spoken-name-try")
                    .clickable(enabled = ready, role = Role.Button) { dispatch("ttsNameTry:$reading") },
                horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon("speak", Modifier.size(20.dp), if (ready) Ink else InkSecondary)
                Text(stringResource(if (state.b("r.voice.sampling")) Res.string.tools_voice_sampling else Res.string.tools_name_try),
                    color = if (ready) Ink else InkSecondary, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = face, maxLines = 1)
            }
            Box(
                Modifier.weight(1f).height(52.dp).background(if (ready) Ink else plane).testTag("spoken-name-save")
                    .clickable(enabled = ready, role = Role.Button) { dispatch("ttsNameSave:$reading") },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(Res.string.tools_name_save), color = if (ready) Paper else InkSecondary, fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = face, maxLines = 1)
            }
        }
        if (state.b("r.tool.nameOwn")) SharedSelectionListRow(stringResource(Res.string.tools_name_forget), "ttsNameSave:", dispatch, lastRow = true)
    }
}

/**
 * A note to chosen words, on a phone: a whole page with the words at its head, a choice between
 * the keyboard and the hand, and the note itself in all the room that is left.
 */
@Composable
private fun PhoneNotePage(
    state: UiState, tool: String, text: String, note: String, onNoteChange: (String) -> Unit, dispatch: (String) -> Unit, modifier: Modifier,
) {
    val face = io.github.zaryob.fumiha.core.ui.UiFont
    val line = io.github.zaryob.fumiha.core.ui.Accent
    val frame = io.github.zaryob.fumiha.core.ui.HairlineStrong
    // Kept through a turned screen, and through the note being kept while the app is away.
    var byHand by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val box = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(byHand) { if (!byHand) runCatching { box.requestFocus() } }
    val written = note.isNotBlank() || state.noteCardInk().isNotEmpty()
    // A saved mark's note is read first; Edit opens the keyboard and the hand.
    val reading = tool == "annotation" && state.b(NOTE_READ)
    Column(
        modifier.fillMaxHeight().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Top))
            .testTag("note-page"),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.reader_note_page_title), Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp,
                fontWeight = FontWeight.Black, fontFamily = face, maxLines = 1)
            Box(
                Modifier.height(48.dp).testTag(if (reading) "note-close" else "note-done").clickable(role = Role.Button) {
                    if (reading) {
                        dispatch("dismissTool")
                        return@clickable
                    }
                    saveNoteAndOptionalQuote(state, tool, note, dispatch)
                }.padding(start = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (reading) Res.string.tools_close else Res.string.reader_note_done),
                    color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = face,
                )
            }
        }
        if (text.isNotBlank()) Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(2.5.dp).fillMaxHeight().background(Ink))
            Text(text.replace(Regex("\\s+"), " ").trim(), Modifier.weight(1f), color = Ink, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 23.sp,
                maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (tool == "annotation") Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            // Where in the book the words stand.
            val mark = state.list("r.annotations").filterIsInstance<io.github.zaryob.fumiha.state.ReaderResult>().firstOrNull { it.id == state.s("r.tool.id") }
            val place = if (mark == null) "" else listOf(mark.chapter, stringResource(Res.string.reader_page_short, state.screenPageOf(state.shownPageOf(mark, "marks")))).filter { it.isNotBlank() }.joinToString(" · ")
            Text(place, Modifier.weight(1f), color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = face, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.height(44.dp).clickable(role = Role.Button) { dispatch("annotationGo:${state.s("r.tool.id")}") }, contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.reader_note_show) + " ›", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = face)
            }
        } else Spacer(Modifier.height(14.dp))
        if (reading) {
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (note.isNotBlank()) Text(note.trim(), color = Ink, fontSize = 17.sp, lineHeight = 25.sp, fontFamily = face)
                val keptInk = state.noteCardInk()
                if (keptInk.isNotEmpty()) NoteInkGlance(state, "note", keptInk, Modifier.fillMaxWidth().height(180.dp).testTag("note-ink-read"))
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(tr("Düzenle"), "noteEdit", primary = true)
                T(stringResource(Res.string.scrap_add_to_notebook), MARK_TO_NOTEBOOK)
                T(tr("İşaret"), "annotationMenu")
                T(stringResource(Res.string.tools_sel_remove), "annotationDelete:${state.s("r.tool.id")}", icon = "trash")
            }
        } else {
        val mark = rememberSlidingMark(byHand)
        Row(Modifier.fillMaxWidth().height(48.dp).border(1.dp, frame).slidingMarkRow(mark)) {
            @Composable
            fun way(label: String, chosen: Boolean, tag: String, pick: () -> Unit) = Box(
                Modifier.weight(1f).fillMaxHeight().testTag(tag).semantics { selected = chosen }
                    .slidingMark(mark, tag == "note-by-hand", chosen) { footLine(line, 4.dp) }
                    .clickable(role = Role.Tab, onClick = pick),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = Ink, fontSize = 15.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, fontFamily = face, maxLines = 1) }
            way(stringResource(Res.string.reader_note_keyboard), !byHand, "note-by-keyboard") { byHand = false }
            way(stringResource(Res.string.reader_note_hand), byHand, "note-by-hand") { byHand = true }
        }
        val ink = state.noteCardInk()
        if (byHand) {
            NoteInkPad(state, "note", ink, Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp), fill = true)
        } else BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(top = 14.dp)) {
            // The words and the handwriting scroll together, by the keyboard's leaving less room. A
            // pull downwards where there is nothing left to scroll puts the keyboard away.
            val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
            val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            val hideKeyboard = remember(focusManager, keyboard) {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: androidx.compose.ui.geometry.Offset,
                        available: androidx.compose.ui.geometry.Offset,
                        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                    ): androidx.compose.ui.geometry.Offset {
                        if (available.y > 0f) {
                            keyboard?.hide()
                            focusManager.clearFocus()
                        }
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                }
            }
            // The shape the note was written in: the glance is as tall as the writing, never cut.
            val inkShape = ink.firstNotNullOfOrNull { it.paperAspect.takeIf { aspect -> aspect > 0f } }
            val room = maxWidth
            Column(
                Modifier.fillMaxWidth().nestedScroll(hideKeyboard)
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 150.dp)) {
                    if (note.isEmpty()) Text(stringResource(Res.string.tools_note_hint), color = InkSecondary, fontSize = 17.sp, lineHeight = 25.sp, fontFamily = face)
                    BasicTextField(
                        note,
                        { onNoteChange(it.take(NOTE_LENGTH)) },
                        Modifier.fillMaxWidth().defaultMinSize(minHeight = 150.dp).focusRequester(box).testTag("note-text"),
                        textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 25.sp, fontFamily = face),
                        cursorBrush = SolidColor(Ink),
                    )
                }
                if (ink.isNotEmpty()) {
                    val glanceWidth = room * 0.56f
                    // A note of an older version was written on the 176 dp pad, and shows whole at that height.
                    val glanceHeight = inkShape?.let { glanceWidth / it } ?: 176.dp
                    NoteInkGlance(state, "note", ink,
                        Modifier.padding(top = 8.dp).width(glanceWidth).height(glanceHeight).testTag("note-ink-glance")
                            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.reader_note_hand)) { byHand = true })
                }
            }
        }
        if (tool == "annotation") Box(
            Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp).background(io.github.zaryob.fumiha.core.ui.PaperTint).testTag("selection-remove")
                .clickable(role = Role.Button) { dispatch("annotationDelete:${state.s("r.tool.id")}") },
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(Res.string.tools_sel_remove), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = face) }
        if (!byHand && text.isNotBlank()) PhoneNoteQuoteRow(state)
        }
    }
}
