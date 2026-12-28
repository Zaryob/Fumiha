package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.EInkHead
import io.github.zaryob.fumiha.core.ui.HeadButton
import io.github.zaryob.fumiha.core.ui.LocalEInk
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.notebookCoverPlace
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.localizedNameComparator
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.slidingFrame
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.data.NOTEBOOK_BIN_DAYS
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.NOTEBOOK_COVER_PAGE
import io.github.zaryob.fumiha.state.NotebookCover
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.notebookCoverColors
import io.github.zaryob.fumiha.state.notebookCoverPatterns
import io.github.zaryob.fumiha.state.notebookSorts
import io.github.zaryob.fumiha.state.sortedAs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A cover about a hundred points wide, and as many of them in a row as the screen takes; never under three. */
private val PHONE_COVER = 101.dp
private val PHONE_COVER_GAP = 10.5.dp

/** The notebooks on a phone: their covers in rows that scroll, and the way to the deleted ones under them. */
@Composable
internal fun PhoneNotebookGrid(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val sort = state.s("notes.sort").takeIf { it in notebookSorts } ?: notebookSorts.first()
    val listed = state.studyNotebooks()
    val comparator = remember { localizedNameComparator() }
    val notebooks = remember(listed, sort) { listed.sortedAs(sort, comparator) }
    val sortLabels = mapOf(
        "recent" to stringResource(Res.string.scrap_sort_recent),
        "title" to stringResource(Res.string.scrap_sort_title),
        "book" to stringResource(Res.string.scrap_sort_book),
    )
    val menuId = state.s("notes.menu")
    val binned = state.deletedNotebooks().size
    val newLabel = stringResource(Res.string.scrap_new_notebook)
    val makeNew = { dispatch("set:notes.view:new") }
    Box(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-index")) {
        if (phoneOnSide() && notebooks.isNotEmpty()) PhoneSideNotebooks(host, state, notebooks, sortLabels.getValue(sort), byBook = sort == "book", binned, dispatch)
        else Column(Modifier.fillMaxSize()) {
            if (LocalEInk.current) EInkHead(
                stringResource(Res.string.scrap_notebooks), TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, fontFamily = TitleFont),
                if (notebooks.isEmpty()) emptyList() else listOf(HeadButton(newLabel, newLabel, "notebook-index-new", plus = true, Modifier.phoneTap(onClick = makeNew))),
                height = 60.dp, start = 18.dp, end = 16.dp,
            ) else Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 18.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.scrap_notebooks), Modifier.weight(1f), color = Ink, fontSize = 26.sp, lineHeight = 32.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (notebooks.isNotEmpty()) Row(
                    Modifier.heightIn(min = 48.dp).testTag("notebook-index-new").phoneTap(onClick = makeNew).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon("plus", Modifier.size(20.dp), Ink)
                    Text(newLabel, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
                }
            }
            if (notebooks.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                    Text(stringResource(Res.string.scrap_shelf_empty), color = Ink, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont)
                    Text(stringResource(Res.string.scrap_shelf_empty_hint), color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont)
                    Spacer(Modifier.height(0.dp))
                    PhoneNotebookButton(newLabel, Modifier.fillMaxWidth().testTag("notebook-index-new"), icon = "plus", filled = true, onClick = makeNew)
                }
                DayHighlightCard(host, state, side = 20.dp, dispatch, last = binned == 0)
                if (binned > 0) PhoneBinRow(binned, dispatch)
                return@Column
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(pluralStringResource(Res.plurals.scrap_notebook_count, notebooks.size, notebooks.size), Modifier.weight(1f), color = Ink,
                    fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
                if (notebooks.size > 1) Row(
                    Modifier.heightIn(min = 48.dp).testTag("notebook-index-sort").semantics { contentDescription = sortLabels.getValue(sort) }
                        .phoneTap { dispatch("set:notes.view:sort") }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(sortLabels.getValue(sort), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 1)
                    Icon("down", Modifier.size(12.dp), Ink)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 18.dp, top = 6.dp, end = 18.dp, bottom = 28.dp)) {
                    val columns = ((maxWidth + PHONE_COVER_GAP) / (PHONE_COVER + PHONE_COVER_GAP)).toInt().coerceAtLeast(3)
                    val cover = (maxWidth - PHONE_COVER_GAP * (columns - 1)) / columns
                    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        notebooks.chunked(columns).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(PHONE_COVER_GAP)) {
                                row.forEach { notebook ->
                                    PhoneNotebookOnShelf(host, state, notebook, cover, byBook = sort == "book", chosen = notebook.id == menuId, dispatch = dispatch)
                                }
                            }
                        }
                    }
                }
                DayHighlightCard(host, state, side = 20.dp, dispatch, last = binned == 0)
                if (binned > 0) PhoneBinRow(binned, dispatch)
                Spacer(Modifier.height(28.dp))
            }
        }
        FootSheet(state.s("notes.view") == "sort") {
            val close = { dispatch("set:notes.view:null") }
            PhoneNotebookSheet("notebook-sort-sheet", close) {
                PhoneSheetHead(stringResource(Res.string.scrap_sort_question), close)
                notebookSorts.forEachIndexed { index, key ->
                    PhoneNotebookRow(sortLabels.getValue(key), chosen = key == sort, last = index == notebookSorts.lastIndex) {
                        dispatch("set:notes.sort:$key")
                        close()
                    }
                }
            }
        }
        FootSheet(notebooks.firstOrNull { it.id == menuId }) { PhoneNotebookActions(host, state, it, dispatch) { dispatch("set:notes.menu:null") } }
    }
}

/** The way to the deleted notebooks, and how many there are. */
@Composable
private fun PhoneBinRow(count: Int, dispatch: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline)) {
        PhoneNotebookRow(stringResource(Res.string.scrap_bin), Modifier.testTag("notebook-index-bin"), icon = "trash", value = "$count", leads = true) {
            dispatch("set:notes.view:bin")
        }
    }
}

@Composable
private fun PhoneNotebookOnShelf(
    host: NotebookHost, state: UiState, notebook: StudyNotebookView, cover: Dp, byBook: Boolean, chosen: Boolean, dispatch: (String) -> Unit,
) {
    val preview = host.notebookPreviews[notebook.id]
    val actionsLabel = stringResource(Res.string.scrap_notebook_actions)
    val openMenu = { dispatch("set:notes.menu:${notebook.id}") }
    Column(
        Modifier.width(cover).testTag("notebook-index-item").semantics { if (chosen) selected = true }.combinedClickable(
            interactionSource = null, indication = eInkPress(), role = Role.Button, onLongClickLabel = actionsLabel, onLongClick = openMenu,
        ) { dispatch("noteOpen:${notebook.id}") },
    ) {
        NotebookFace(host, state, notebook, preview, Modifier.width(cover).height(cover * NOTEBOOK_COVER_RATIO).notebookCoverPlace(notebook.id), soft = true)
        Text(notebook.title, Modifier.padding(top = 7.dp), color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = UiFont, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                notebookFacts(notebook, preview?.pageCount, byBook).forEach { fact ->
                    Text(fact, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                Modifier.size(width = 40.dp, height = 44.dp).testTag("notebook-index-more").semantics { contentDescription = actionsLabel }.phoneTap(onClick = openMenu),
                contentAlignment = Alignment.CenterEnd,
            ) { Text("···", Modifier.padding(end = 5.dp), color = Ink, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

/** How many pages a notebook has and when it was last written in; in a list ordered by book, its book in place of the pages. */
@Composable
internal fun notebookFacts(notebook: StudyNotebookView, pages: Int?, byBook: Boolean = false): List<String> = listOfNotNull(
    notebook.bookTitle.takeIf { byBook && it.isNotBlank() } ?: pages?.let { pluralStringResource(Res.plurals.scrap_page_count, it, it) },
    notebook.updatedAt.takeIf { it > 0 }?.let { formatRelativeDayTime(it) },
)

/** What can be done with one notebook; its new name is typed in the same sheet. */
@Composable
private fun PhoneNotebookActions(host: NotebookHost, state: UiState, notebook: StudyNotebookView, dispatch: (String) -> Unit, close: () -> Unit) {
    var renaming by rememberSaveable(notebook.id) { mutableStateOf(false) }
    var name by rememberSaveable(notebook.id) { mutableStateOf(notebook.title) }
    val preview = host.notebookPreviews[notebook.id]
    PhoneNotebookSheet("notebook-actions", close) {
        if (renaming) {
            fun save() {
                val trimmed = name.trim()
                if (trimmed.isNotEmpty() && trimmed != notebook.title) dispatch("noteRename:${notebook.id}:$trimmed")
                close()
            }
            PhoneSheetHead(stringResource(Res.string.scrap_name_change), close)
            PhoneNameField(name, { name = it }, "notebook-rename-field", Modifier.fillMaxWidth().padding(horizontal = 20.dp), focused = true, onDone = ::save)
            PhoneButtonRow {
                PhoneNotebookButton(stringResource(Res.string.scrap_cancel), Modifier.weight(1f)) { renaming = false }
                PhoneNotebookButton(stringResource(Res.string.scrap_save), Modifier.weight(1f), filled = true, enabled = name.isNotBlank()) { save() }
            }
            return@PhoneNotebookSheet
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 92.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NotebookFace(host, state, notebook, preview, Modifier.width(48.dp).height(64.dp), soft = true, titled = false)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(notebook.title, color = Ink, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(notebookFacts(notebook, preview?.pageCount).joinToString(" · "), color = Ink, fontSize = 14.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PhoneSignButton("close", stringResource(Res.string.scrap_close), onClick = close)
        }
        PhoneNotebookRow(stringResource(Res.string.scrap_open_short), icon = "open") { close(); dispatch("noteOpen:${notebook.id}") }
        PhoneNotebookRow(stringResource(Res.string.scrap_name_change), icon = "edit", leads = true) { renaming = true }
        PhoneNotebookRow(stringResource(Res.string.scrap_cover_change), icon = "palette", leads = true) { dispatch("set:notes.view:cover") }
        PhoneNotebookRow(stringResource(Res.string.scrap_delete), Modifier.testTag("notebook-delete"), icon = "trash",
            note = stringResource(Res.string.scrap_delete_keeps, NOTEBOOK_BIN_DAYS), last = true) { close(); dispatch("noteDelete:${notebook.id}") }
    }
}

/** The patterns on the cloth chosen, and the cloths under them, each across the width of the screen. */
@Composable
internal fun PhoneCoverChoices(pattern: String, color: String, swatch: Dp, onPattern: (String) -> Unit, onColor: (String) -> Unit) {
    val accent = Accent
    val mark = rememberSlidingMark(pattern)
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 11.dp).slidingMarkRow(mark, over = true), horizontalArrangement = Arrangement.SpaceBetween) {
        notebookCoverPatterns.forEach { (id, name) ->
            val chosen = id == pattern
            val label = tr(name)
            Column(
                Modifier.testTag("cover-pattern-$id").semantics { selected = chosen; contentDescription = label }.phoneTap { onPattern(id) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.slidingFrame(mark, id, chosen, accent, 2.5.dp).padding(3.dp)) {
                    NotebookCoverArt("", id, color, Modifier.width(swatch).height(swatch * NOTEBOOK_COVER_RATIO), soft = true)
                }
                Text(label, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = UiFont, maxLines = 1, softWrap = false)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        notebookCoverColors.forEach { (hex, name) ->
            val chosen = hex == color
            val label = tr(name)
            Box(
                Modifier.size(width = 34.dp, height = 48.dp).testTag("cover-color-${hex.drop(1)}").semantics { selected = chosen; contentDescription = label }
                    .phoneTap { onColor(hex) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(34.dp)
                        // The frame of the chosen one stands a little off it, outside its square.
                        .then(if (chosen) Modifier.drawBehind {
                            val out = 2.dp.toPx()
                            drawRect(Ink, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out))
                            drawRect(Paper)
                        }.padding(3.dp) else Modifier)
                        .background(notebookCloth(hex).color).then(if (chosen) Modifier else Modifier.border(1.dp, HairlineStrong)),
                )
            }
        }
    }
}

/** Dresses a notebook: its cover as it will stand on the shelf, the patterns and the cloths, or its last page in place of them. */
@Composable
internal fun PhoneNotebookCover(host: NotebookHost, state: UiState, notebook: StudyNotebookView, modifier: Modifier, dispatch: (String) -> Unit, close: () -> Unit) {
    val start = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
    var pattern by rememberSaveable(notebook.id) { mutableStateOf(start.pattern) }
    var color by rememberSaveable(notebook.id) { mutableStateOf(start.color) }
    var page by rememberSaveable(notebook.id) { mutableStateOf(notebook.cover == NOTEBOOK_COVER_PAGE) }
    val worn = if (page) NOTEBOOK_COVER_PAGE else NotebookCover(pattern, color).encode()
    Column(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-cover-pane")) {
        PhoneNotebookHead(stringResource(Res.string.scrap_cover), back = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().padding(top = 19.dp, bottom = 20.dp), contentAlignment = Alignment.Center) {
                NotebookFace(host, state, notebook.copy(cover = worn), host.notebookPreviews[notebook.id],
                    Modifier.width(210.dp).height(210.dp * NOTEBOOK_COVER_RATIO), soft = true)
            }
            // A pattern or a cloth touched is a cover wished for again.
            PhoneCoverChoices(pattern, color, 52.dp, { pattern = it; page = false }, { color = it; page = false })
            Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline)) {
                PhoneNotebookSwitch(stringResource(Res.string.scrap_cover_page), page, "notebook-cover-page") { page = it }
            }
            Spacer(Modifier.height(20.dp))
        }
        PhoneNotebookFoot {
            PhoneButtonRow {
                PhoneNotebookButton(stringResource(Res.string.scrap_save), Modifier.weight(1f).testTag("notebook-cover-save"), filled = true) {
                    dispatch("noteCover:${notebook.id}:$worn")
                    dispatch("set:notes.menu:null")
                    close()
                }
            }
        }
    }
}

/** Deleted notebooks, the last deleted first; one is brought back at once and thrown away only after a question. */
@Composable
internal fun PhoneNotebookBin(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit, close: () -> Unit) {
    val binned = state.deletedNotebooks()
    var purging by rememberSaveable { mutableStateOf("") }
    Box(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-bin")) {
        Column(Modifier.fillMaxSize()) {
            PhoneNotebookHead(stringResource(Res.string.scrap_bin), back = close)
            Text(if (binned.isEmpty()) stringResource(Res.string.scrap_bin_empty) else stringResource(Res.string.scrap_bin_keeps, NOTEBOOK_BIN_DAYS),
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), color = Ink, fontSize = 15.sp, lineHeight = 22.sp,
                fontWeight = FontWeight.Normal, fontFamily = UiFont)
            if (binned.isNotEmpty()) Column(Modifier.weight(1f).fillMaxWidth().topRule(1.dp, Hairline).verticalScroll(rememberScrollState())) {
                binned.forEach { notebook ->
                    val left = (NOTEBOOK_BIN_DAYS - ((currentEpochMillis() - notebook.deletedAt) / 86_400_000L).toInt()).coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
                        NotebookCoverArt("", cover.pattern, cover.color, Modifier.width(40.dp).height(53.dp), soft = true)
                        Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(notebook.title, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(pluralStringResource(Res.plurals.scrap_bin_left, left, left), color = Ink, fontSize = 13.sp, lineHeight = 18.sp,
                                fontWeight = FontWeight.Normal, fontFamily = UiFont, maxLines = 1)
                        }
                        Box(Modifier.heightIn(min = 48.dp).testTag("notebook-restore").phoneTap { dispatch("noteRestore:${notebook.id}") }.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center) {
                            Text(stringResource(Res.string.scrap_bin_restore), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                                fontFamily = UiFont, maxLines = 1)
                        }
                        PhoneSignButton("trash", stringResource(Res.string.scrap_bin_purge)) { purging = notebook.id }
                    }
                }
            }
        }
        FootSheet(binned.firstOrNull { it.id == purging }) { notebook ->
            val pages = host.notebookPreviews[notebook.id]?.pageCount
            PhoneNotebookQuestion(
                stringResource(Res.string.scrap_bin_purge_named, notebook.title),
                if (pages != null) pluralStringResource(Res.plurals.scrap_bin_purge_pages, pages, pages) else stringResource(Res.string.scrap_bin_purge_final),
                stringResource(Res.string.scrap_bin_purge), "notebook-purge", { purging = "" },
            ) { purging = ""; dispatch("notePurge:${notebook.id}") }
        }
    }
}

/** A question before something that cannot be taken back: what goes, the way out, and the deed. */
@Composable
internal fun PhoneNotebookQuestion(title: String, note: String, deed: String, tag: String, close: () -> Unit, confirm: () -> Unit) {
    PhoneNotebookSheet("$tag-sheet", close) {
        if (phoneOnSide()) return@PhoneNotebookSheet PhoneSideQuestion(title, note, edge = false) {
            PhoneNotebookButton(stringResource(Res.string.scrap_cancel), Modifier.weight(1f), onClick = close)
            PhoneNotebookButton(deed, Modifier.weight(1f).testTag("$tag-confirm"), filled = true, onClick = confirm)
        }
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Ink, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = TitleFont)
            if (note.isNotEmpty()) Text(note, color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont)
        }
        PhoneButtonRow {
            PhoneNotebookButton(stringResource(Res.string.scrap_cancel), Modifier.weight(1f), onClick = close)
            PhoneNotebookButton(deed, Modifier.weight(1f).testTag("$tag-confirm"), filled = true, onClick = confirm)
        }
    }
}
