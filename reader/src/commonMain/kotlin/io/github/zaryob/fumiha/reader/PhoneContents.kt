package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.WholeTitle
import io.github.zaryob.fumiha.core.ui.LocalEInk
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.boxMarkColour
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.DELETE_NOTES_AND_QUOTES
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.screenPageOf
import io.github.zaryob.fumiha.state.shownPageOf
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How long the search waits after the last letter before it looks the words up. */
private const val SEARCH_TYPING_PAUSE_MS = 350L

/** The page of the notes' list on which it is narrowed. */
internal const val NOTE_FILTER_PAGE = "filter"

/**
 * The chapters that have notes, each with how many: what the notes can be narrowed to. A chapter
 * is named by its place in the book's list of chapters, as the filter keeps it.
 */
internal fun notesByChapter(chapters: List<Int>): List<Pair<Int, Int>> =
    chapters.filter { it >= 0 }.groupingBy { it }.eachCount().toList().sortedBy { it.first }

/** How much of the line stands ahead of a word that was found, so the word is in sight. */
private const val PHONE_MATCH_LEAD = 28

/** The face a book's own words are shown in on these pages. */
private val BookWords = FontFamily.Serif

/**
 * The bookmark taken out of the list last: the chapter it stood in and the bookmarks that were
 * [left]. Its name is said only while those are still the ones there are, so that the name is never
 * put to another bookmark that was deleted from the page itself.
 */
internal class RemovedPlace(val chapter: String, val left: List<Int>) {
    fun chapterFor(bookmarks: List<Int>): String? = chapter.takeIf { it.isNotBlank() && bookmarks == left }
}

/** The kinds of mark the notes are narrowed to: none of them is every kind. */
internal fun noteKinds(type: String): List<String> = type.split(',').filter { it.isNotEmpty() && it != "all" }

/**
 * A book's contents, bookmarks, notes and search on a phone: a page that takes the whole screen,
 * under its own name and a cross. Plain tabs choose the list, and a book of fixed pages has its
 * pages as small pictures on the first of them; the search and the notes' filter are pages of
 * their own. Every list is made by the same code as the other forms of the
 * contents; only the rows are the phone's.
 */
@Composable
internal fun ColumnScope.PhoneIndexPage(
    state: UiState, book: DemoBook,
    /** The list stands beside the book on a phone that folds in three, and has no cross to shut it. */
    standing: Boolean = false,
) {
    val toc = indexTab(state.s("r.toc"), book.fixed)
    if (toc == "find") {
        PhoneSearch(state, book, close = if (standing) "set:r.toc:toc" else "panel:toc")
        return
    }
    val lists = indexLists(state, book, toc, phone = true)
    val lying = phoneOnSide()
    if (toc == "notes" && state.s("r.more") == NOTE_FILTER_PAGE) {
        PhoneNoteFilter(state, lists)
        return
    }
    if (lists.selectMode) {
        PhoneIndexHead(stringResource(Res.string.reader_notes_selected, lists.selectedIds.size), close = "notesSelectToggle", heavy = true) {
            if (lists.selectableIds.isNotEmpty()) PhoneHeadWord(stringResource(Res.string.reader_notes_select_all),
                "notesSelectAll:${lists.selectableIds.joinToString(",")}")
        }
    } else {
        val mark = rememberSlidingMark(if (toc == "bm" || toc == "notes" || toc == PAGES_TAB) "index-tab-$toc" else "index-tab-toc")
        val tabs: @Composable () -> Unit = {
            if (book.fixed) PhoneIndexTab(stringResource(Res.string.reader_pages_tab), "set:r.toc:$PAGES_TAB", toc == PAGES_TAB, "index-tab-$PAGES_TAB", mark, lying)
            PhoneIndexTab(stringResource(Res.string.reader_frame_chapters), "set:r.toc:toc", toc !in listOf("bm", "notes", PAGES_TAB), "index-tab-toc", mark, lying)
            PhoneIndexTab(tr("Yer imleri"), "set:r.toc:bm", toc == "bm", "index-tab-bm", mark, lying)
            PhoneIndexTab(stringResource(Res.string.reader_index_notes), "set:r.toc:notes", toc == "notes", "index-tab-notes", mark, lying)
        }
        // The page is named for a book's pages while they are what it shows.
        val title = if (toc == PAGES_TAB) stringResource(Res.string.reader_pages_tab) else tr("İçindekiler")
        if (lying) PhoneSideIndexHead(title, close = "panel:toc", mark, tabs)
        else {
            PhoneIndexHead(title, close = "panel:toc".takeUnless { standing }) {
                if (standing && state.b("r.searchSupported")) PhoneHeadWord(tr("Ara"), "set:r.toc:find", "index-search")
            }
            PhoneIndexTabs(gap = if (standing) 20 else 22, height = if (standing) 46 else 48, mark) { tabs() }
        }
    }
    if (toc == PAGES_TAB) {
        val dispatch = LocalDispatch.current
        // The page chosen is what one came for: the list gives way to it, unless it stands beside the book.
        val go: (Int) -> Unit = { page ->
            dispatch("jump:$page")
            if (!standing) { dispatch("set:r.menu:false"); dispatch("set:r.panel:null") }
        }
        PhonePagesGrid(state, book.id, columns = if (lying) 4 else 2, Modifier.weight(1f).fillMaxWidth(), go)
        Box(Modifier.fillMaxWidth()) { PhonePagesFoot(state, go) }
        return
    }
    Column(Modifier.fillMaxWidth()) { if (toc == "notes" && !lists.selectMode) PhoneNotesBar(state, lists) }
    var place by remember(book.id) { mutableStateOf<RemovedPlace?>(null) }
    // One bookmark alone is named by its chapter; notes that wait as well are what is told of first.
    val chapter = place?.chapterFor(state.ints("r.bms"))?.takeIf { state.i("r.removed.bookmarks") == 1 && state.i("r.removed.marks") == 0 }
    val removed = when {
        toc != "notes" && toc != "bm" -> null
        chapter != null -> stringResource(Res.string.reader_removed_bookmark_of, chapter)
        else -> removedSummary(state)
    }
    val scroll = key(toc) { rememberScrollState() }
    if (toc !in listOf("bm", "notes")) {
        // The list of chapters opens on the one being read, with the one before it still in sight.
        val here = lists.entries.indexOfFirst { it.selected }
        val row = with(LocalDensity.current) { (if (lying) 64.dp else 60.dp).roundToPx() }
        val line = if (lying && here >= 0) here % sideRows(lists.entries.size) else here
        LaunchedEffect(book.id) { if (line > 1) scroll.scrollTo((line - 1) * row) }
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).testTag("index-list")) {
            if (lists.entries.isEmpty()) PhoneIndexEmpty(toc, book, lists)
            if (lying && toc !in listOf("bm", "notes")) PhoneSideChapters(lists.entries)
            else lists.entries.forEach { entry ->
                when {
                    toc == "bm" -> PhoneBookmarkRow(entry) { place = RemovedPlace(entry.title, lists.bookmarks - entry.page) }
                    toc == "notes" && entry.snippet != null -> EntryRow(entry.label, entry.detail, entry.action ?: "jump:${entry.page}", entry.icon,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp), handwriting = entry.snippet)
                    toc == "notes" -> PhoneNoteRow(state, entry, lists.selectMode)
                    else -> PhoneChapterRow(entry, standing)
                }
            }
            // What was deleted is said on a card over the foot of the list; the last row is not left under it.
            if (removed != null) Spacer(Modifier.height(72.dp))
        }
        // The card keeps one place whether it is shown or not: a row put in beside a list whose own
        // rows changed in the same pass was given a place that did not exist, and the app stopped.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) { if (removed != null) PhoneRemovedCard(removed) }
    }
    // The foot is held the same way, and stands empty where a list has nothing to offer.
    Box(Modifier.fillMaxWidth()) { PhoneIndexFoot(state, book, toc, lists) }
}

/** The page's name in heavy type, what is done with the whole list beside it, and the cross that shuts it. */
@Composable
private fun PhoneIndexHead(title: String, close: String?, heavy: Boolean = false, actions: @Composable () -> Unit = {}) {
    val shut = tr("Kapat")
    // The page goes down the way it came up: held by its head and pulled down, it is put away.
    val dispatch = LocalDispatch.current
    var pulled by remember { mutableStateOf(0f) }
    MirroredRow(
        Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 6.dp).testTag("index-head")
            .pointerInput(close) {
                if (close == null) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (pulled > 96.dp.toPx()) dispatch(close) },
                ) { change, by -> change.consume(); pulled += by }
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val weight = if (heavy) FontWeight.Black else FontWeight.ExtraBold
        val spacing = if (heavy) (-0.4).sp else 0.sp
        if (LocalEInk.current) WholeTitle(title, TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontFamily = UiFont, fontWeight = weight, letterSpacing = spacing), Modifier.weight(1f))
        else Text(title, Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp, fontFamily = UiFont,
            fontWeight = weight, letterSpacing = spacing,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
        if (close != null) Box(
            Modifier.size(48.dp).testTag("index-close").semantics { contentDescription = shut }.eInkAlone().action(close, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon("close", Modifier.size(22.dp), Ink) }
    }
}

/** A word in the head of a page that does one thing to the whole list. */
@Composable
private fun PhoneHeadWord(label: String, action: String, tag: String = "") {
    Box(Modifier.height(48.dp).then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag)).eInkAlone().action(action, role = Role.Button).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
    }
}

/** The row the plain tabs stand in, over a thin rule. */
@Composable
private fun PhoneIndexTabs(gap: Int, height: Int, mark: SlidingMark, tabs: @Composable RowScope.() -> Unit) {
    MirroredRow(Modifier.fillMaxWidth().height(height.dp).bottomRule(1.dp, Hairline).padding(horizontal = 20.dp).slidingMarkRow(mark),
        horizontalArrangement = Arrangement.spacedBy(gap.dp), content = tabs)
}

/** One plain tab: a word as wide as itself, heavier over a line in the book's colour while its list is the open one. */
@Composable
private fun PhoneIndexTab(
    label: String, action: String, chosen: Boolean, tag: String, mark: SlidingMark,
    /** Beside the page's name, on a phone on its side, the words are a step heavier. */
    heavy: Boolean = false,
) {
    val line = Accent
    Box(
        Modifier.fillMaxHeight().testTag(tag)
            .semantics { selected = chosen }
            .action(action, role = Role.Tab)
            .slidingMark(mark, tag, chosen) { footLine(line, 4.dp) },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont,
            fontWeight = if (heavy) (if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold) else if (chosen) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, softWrap = false)
    }
}

/** How many rows the chapters take on a phone on its side, where they stand in two columns. */
internal fun sideRows(entries: Int): Int = ((entries + 1) / 2).coerceAtLeast(1)

/** The head of the contents on a phone on its side: the page's name, its tabs and its cross share one low row. */
@Composable
private fun PhoneSideIndexHead(title: String, close: String, mark: SlidingMark, tabs: @Composable () -> Unit) {
    val shut = tr("Kapat")
    MirroredRow(
        Modifier.fillMaxWidth().height(56.dp).bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 6.dp).slidingMarkRow(mark).testTag("index-head"),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(title, color = Ink, fontSize = 21.sp, lineHeight = 28.sp, fontFamily = UiFont, fontWeight = FontWeight.Black, letterSpacing = (-0.3).sp,
            maxLines = 1, softWrap = false)
        tabs()
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(48.dp).testTag("index-close").semantics { contentDescription = shut }.eInkAlone().action(close, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

/** The chapters in two columns, read down the first and then down the second, with a rule between the two. */
@Composable
private fun PhoneSideChapters(entries: List<Entry>) {
    val rows = sideRows(entries.size)
    val rule = Hairline
    repeat(rows) { row ->
        // The two of a row are as tall as the taller of them, so the rules under them meet.
        MirroredRow(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            PhoneSideChapter(entries.getOrNull(row), Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(if (entries.size > 1) rule else Color.Transparent))
            PhoneSideChapter(entries.getOrNull(row + rows), Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** One chapter of the two columns; the one being read lies on a wash of the book's colour. */
@Composable
private fun PhoneSideChapter(entry: Entry?, modifier: Modifier) {
    if (entry == null) return Spacer(modifier)
    val line = Accent
    MirroredRow(
        modifier.heightIn(min = 64.dp).bottomRule(1.dp, Hairline)
            .then(if (entry.selected) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, Offset.Zero, Size(5.dp.toPx(), size.height)) } else Modifier)
            .semantics { selected = entry.selected }
            .action(entry.action ?: "jump:${entry.page}")
            .padding(start = 20.dp + 16.dp * entry.indent, end = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.title.ifBlank { entry.label }, color = Ink, fontSize = 17.sp, lineHeight = 22.sp,
                fontFamily = if (entry.selected) UiFont else BookWords,
                fontWeight = if (entry.selected) FontWeight.ExtraBold else FontWeight.Medium,
                maxLines = if (entry.selected) 1 else 2, overflow = TextOverflow.Ellipsis)
            if (entry.selected) Text(stringResource(Res.string.reader_here_now), color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontFamily = UiFont)
        }
        Text(entry.pageText.ifEmpty { entry.detail }, color = InkSecondary, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
            fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}

/** A chapter: its own name in the book's face, the one being read in heavy type with a word under it, and its page at the end. */
@Composable
private fun PhoneChapterRow(
    entry: Entry,
    /** In the list standing beside the book the one being read lies on a wash of the book's colour, and needs no words for it. */
    standing: Boolean = false,
) {
    val line = Accent
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = if (standing) 58.dp else 60.dp).bottomRule(1.dp, Hairline)
            .then(if (standing && entry.selected) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, Offset.Zero, Size(5.dp.toPx(), size.height)) } else Modifier)
            .semantics { selected = entry.selected }
            .action(entry.action ?: "jump:${entry.page}")
            .padding(start = 20.dp + 16.dp * entry.indent, end = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.title.ifBlank { entry.label }, color = Ink, fontSize = 17.sp, lineHeight = 22.sp,
                fontFamily = if (entry.selected) UiFont else BookWords,
                fontWeight = if (entry.selected) FontWeight.ExtraBold else FontWeight.Medium,
                letterSpacing = if (entry.selected) (-0.2).sp else 0.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.selected && !standing) Text(stringResource(Res.string.reader_here_now), color = Ink, fontSize = 13.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.Medium, fontFamily = UiFont)
        }
        Text(entry.pageText.ifEmpty { entry.detail }, color = InkSecondary, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
            fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}

/** A bookmark: the chapter it stands in with the first words of its page, the page's number, and the bin that takes it away without asking. */
@Composable
private fun PhoneBookmarkRow(entry: Entry, onRemove: () -> Unit) {
    val remove = tr("Yer imini sil")
    val dispatch = LocalDispatch.current
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 58.dp).bottomRule(1.dp, Hairline).padding(end = 8.dp)) {
        MirroredRow(
            Modifier.weight(1f).heightIn(min = 58.dp).action(entry.action ?: "bookmarkGo:${entry.page}").padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon("bookmark", Modifier.size(22.dp), Ink)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.title.ifBlank { entry.label }, color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
                    fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, letterSpacing = (-0.2).sp,
                    maxLines = if (entry.note.isEmpty()) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (entry.note.isNotEmpty()) Text(entry.note, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(entry.pageText.ifEmpty { entry.detail }, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1, softWrap = false)
        }
        if (entry.deleteAction != null) CompositionLocalProvider(LocalDispatch provides { action -> onRemove(); dispatch(action) }) {
            Box(
                Modifier.size(44.dp, 48.dp).semantics { contentDescription = remove }.action(entry.deleteAction, role = Role.Button),
                contentAlignment = Alignment.Center,
            ) { Icon("trash", Modifier.size(22.dp), Ink) }
        }
    }
}

/**
 * A note: the words it was put on, as they are marked in the book, what was written to them, and
 * where they stand. While notes are being chosen a box at its head says whether this one is.
 */
@Composable
private fun PhoneNoteRow(state: UiState, entry: Entry, choosing: Boolean) {
    // What was written stands on a line of its own, so the marked words are not led by it here.
    val marked = remember(entry.label, entry.quote) { entry.quote.ifBlank { entry.label }.replace(Regex("\\s+"), " ").trim() }
    val fill = if (entry.noteType != "highlight" || entry.icon == "notes") Color.Transparent else highlightBehindWords(entry.colorIndex, state.color)
    val words = buildAnnotatedString {
        append(marked)
        addStyle(SpanStyle(
            background = fill,
            textDecoration = when (entry.noteType) {
                "underline", "wavy" -> TextDecoration.Underline
                "strike" -> TextDecoration.LineThrough
                else -> null
            },
        ), 0, marked.length)
    }
    MirroredRow(
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)
            .semantics { if (choosing) selected = entry.selected }
            .action(entry.action ?: "jump:${entry.page}")
            .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top,
    ) {
        if (choosing && entry.annotationId != null) Box(
            Modifier.size(26.dp).then(if (entry.selected) Modifier.background(Accent) else Modifier.background(Paper).border(1.5.dp, InkSecondary)),
            contentAlignment = Alignment.Center,
        ) { if (entry.selected) Icon("done", Modifier.size(18.dp), Paper) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(words, if (entry.noteType == "box") Modifier.border(1.5.dp, boxMarkColour(entry.colorIndex, state.color, currentLook.dark)).padding(horizontal = 5.dp, vertical = 2.dp) else Modifier, color = Ink, fontSize = 16.sp, lineHeight = 23.sp, fontFamily = BookWords, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (entry.note.isNotEmpty()) Text(entry.note, color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                fontFamily = UiFont, maxLines = 3, overflow = TextOverflow.Ellipsis)
            // The hand's own lines, where the note was written by hand.
            entry.noteSnippet?.let { InkSnippetView(it) }
            // Where the words stand: the chapter by its own name, then the page.
            val place = if (entry.title.isNotBlank() && entry.title !in entry.detail) "${entry.title} · ${entry.detail}" else entry.detail
            if (place.isNotEmpty()) Text(place, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * What was deleted, on a card that lies over the foot of the list, with the way to put it back. The
 * list ends above it, so it covers no row and stays for as long as the list is open.
 */
@Composable
private fun PhoneRemovedCard(text: String) {
    val line = Accent
    MirroredRow(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 12.dp).risenEdge().background(Paper).border(1.dp, Hairline)
            .heightIn(min = 56.dp).drawBehind { drawRect(line, Offset.Zero, Size(6.dp.toPx(), size.height)) }
            .padding(start = 16.dp, end = 4.dp).testTag("removed-row"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text, Modifier.weight(1f), color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.height(48.dp).action("removedRestore", role = Role.Button).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(tr("Geri al"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                textDecoration = TextDecoration.Underline, maxLines = 1)
        }
    }
}

/**
 * A box to type in that lies on the grey plane, with a glass at its head and, once something is
 * typed, a cross that empties it.
 */
@Composable
private fun PhonePlaneField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, height: Int = 48,
    weight: FontWeight = FontWeight.Normal, onDone: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val clear = tr("Temizle")
    val style = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = weight, fontFamily = UiFont)
    var input by remember { mutableStateOf(TextFieldValue(value)) }
    if (input.text != value) SideEffect { input = input.copy(text = value) }
    BasicTextField(
        input,
        { next ->
            val changed = next.text != input.text
            input = next
            if (changed) onChange(next.text)
        },
        modifier.height(height.dp).background(PaperTint).semantics { contentDescription = label },
        textStyle = style,
        cursorBrush = SolidColor(Ink),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone(); focus.clearFocus() }),
        decorationBox = { inner ->
            MirroredRow(Modifier.fillMaxSize().padding(start = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon("search", Modifier.size(20.dp), Ink)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(label, style = style.copy(color = InkSecondary, fontWeight = FontWeight.Normal), maxLines = 1)
                    inner()
                }
                if (value.isNotEmpty()) Box(
                    Modifier.size(44.dp, height.dp).semantics { contentDescription = clear }.action("", role = Role.Button),
                    contentAlignment = Alignment.Center,
                ) { Icon("close", Modifier.size(18.dp), Ink) }
                else Spacer(Modifier.size(4.dp))
            }
        },
    )
}

/** Over the notes: the box that looks through them, the way to the filter, and what the filter leaves while it is set. */
@Composable
private fun PhoneNotesBar(state: UiState, lists: IndexLists) {
    val dispatch = LocalDispatch.current
    val narrowed = lists.filter.copy(query = "").active
    val line = Accent
    MirroredRow(Modifier.fillMaxWidth().height(64.dp).bottomRule(1.dp, Hairline).padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CompositionLocalProvider(LocalDispatch provides { action -> if (action.isEmpty()) dispatch("set:r.notes.q:") else dispatch(action) }) {
            PhonePlaneField(state.s("r.notes.q"), { dispatch("set:r.notes.q:$it") }, stringResource(Res.string.reader_notes_search_short),
                Modifier.weight(1f))
        }
        MirroredRow(
            Modifier.height(48.dp).testTag("notes-filter").semantics { selected = narrowed }
                .border(if (narrowed) 3.dp else 1.dp, if (narrowed) line else HairlineStrong)
                .action("set:r.more:$NOTE_FILTER_PAGE", role = Role.Button).padding(horizontal = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon("sort", Modifier.size(18.dp), Ink)
            Text(stringResource(Res.string.reader_notes_filter), color = Ink, fontSize = 15.sp, lineHeight = 18.sp,
                fontWeight = if (narrowed) FontWeight.Bold else FontWeight.SemiBold, fontFamily = UiFont, maxLines = 1)
        }
    }
    if (lists.filter.active) MirroredRow(Modifier.fillMaxWidth().heightIn(min = 44.dp).bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 8.dp)) {
        Text(stringResource(Res.string.reader_notes_filtered_count, lists.shownNotes.size, lists.allNotes.size), Modifier.weight(1f),
            color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
        PhoneHeadWord(stringResource(Res.string.reader_notes_reset_filters), "notesFilterReset")
    }
}

/** What an empty list says, in the middle of the page: what it would hold, and how something comes to be in it. */
@Composable
private fun PhoneIndexEmpty(toc: String, book: DemoBook, lists: IndexLists) {
    val kind = indexEmptyKind(toc, book.fixed, lists.allNotes.isNotEmpty(), lists.filter.active)
    val (title, hint) = when (kind) {
        IndexEmptyKind.BOOKMARKS -> stringResource(Res.string.reader_bookmarks_none) to stringResource(Res.string.reader_bookmarks_none_hint)
        IndexEmptyKind.NOTES_FILTERED -> stringResource(Res.string.reader_notes_none_match) to ""
        IndexEmptyKind.NOTES_EMPTY -> stringResource(Res.string.reader_notes_none) to stringResource(Res.string.reader_notes_none_hint)
        IndexEmptyKind.FIXED_NO_TOC -> stringResource(Res.string.reader_empty_toc_explanation) to ""
        IndexEmptyKind.GENERIC -> tr("Henüz kayıt yok.") to ""
    }
    PhoneSaying(title, hint, Modifier.fillMaxWidth().padding(top = if (phoneOnSide()) 28.dp else 96.dp)) {
        when (kind) {
            IndexEmptyKind.NOTES_FILTERED -> PhoneFootButton(stringResource(Res.string.reader_notes_reset_filters), "notesFilterReset",
                Modifier.fillMaxWidth().padding(top = 8.dp), filled = true)
            IndexEmptyKind.FIXED_NO_TOC -> PhoneFootButton(stringResource(Res.string.reader_browse_pages), "set:r.toc:$PAGES_TAB",
                Modifier.fillMaxWidth().padding(top = 8.dp), icon = "grid", filled = true)
            else -> Unit
        }
    }
}

/** A plain sentence in large type and one under it: what a page says when it has nothing to list. */
@Composable
private fun PhoneSaying(title: String, hint: String, modifier: Modifier = Modifier, more: @Composable () -> Unit = {}) {
    Column(modifier.padding(horizontal = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Ink, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
        if (hint.isNotEmpty()) Text(hint, color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
        more()
    }
}

/** A button at the foot of a page: on the grey plane, or filled where it is the one thing to do. */
@Composable
private fun PhoneFootButton(
    label: String, action: String, modifier: Modifier = Modifier, icon: String? = null, filled: Boolean = false, disabled: Boolean = false,
) {
    val ink = when {
        disabled -> InkSecondary
        filled -> Paper
        else -> Ink
    }
    MirroredRow(
        modifier.height(52.dp).background(if (filled && !disabled) Ink else PaperTint).eInkAlone(disabled = disabled, main = filled).action(action, enabled = !disabled, role = Role.Button)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), ink)
        Text(label, color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = if (filled) FontWeight.ExtraBold else FontWeight.Bold,
            fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The foot of a page lies over the list, with the list's last rows going under its edge. */
@Composable
private fun PhoneFootRow(buttons: @Composable RowScope.() -> Unit) {
    MirroredRow(Modifier.fillMaxWidth().risenEdge().background(Paper).padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
}

/** What is done from the foot of a list: a bookmark put on this page, the notes chosen or sent out, a book's pages looked through. */
@Composable
private fun PhoneIndexFoot(state: UiState, book: DemoBook, toc: String, lists: IndexLists) {
    when {
        toc == "bm" -> {
            val marked = state.bookmarksHere.isNotEmpty()
            PhoneFootRow {
                PhoneFootButton(if (marked) tr("Yer imini sil") else stringResource(Res.string.reader_bookmark_put), "bm",
                    Modifier.weight(1f).testTag("index-bookmark"), icon = "bookmark", filled = lists.bookmarks.isEmpty())
            }
        }
        toc == "notes" && lists.selectMode -> PhoneFootRow {
            val chosen = lists.selectedIds.size
            // What is deleted can be put back from the card over the list, so nothing is asked first.
            // How many they are stands at the head of the page.
            PhoneFootButton(tr("Sil"), DELETE_NOTES_AND_QUOTES, Modifier.weight(1f).testTag("notes-delete"), icon = "trash", disabled = chosen == 0)
            PhoneFootButton(stringResource(Res.string.reader_export_short), "exportSelectedNotes", Modifier.weight(1f),
                filled = true, disabled = chosen == 0)
        }
        toc == "notes" && (lists.marks > 0 || lists.allNotes.isNotEmpty() || book.fixed) -> PhoneFootRow {
            if (lists.marks > 0 || lists.selectableIds.isNotEmpty()) PhoneFootButton(stringResource(Res.string.reader_notes_select_short), "notesSelectToggle",
                Modifier.weight(1f).testTag("notes-select"))
            PhoneFootButton(stringResource(Res.string.reader_export_short), "exportNotes", Modifier.weight(1f))
            if (book.fixed) PhoneFootButton(stringResource(Res.string.reader_pen_marks), "inkMarks", Modifier.weight(1f))
        }
    }
}

/** The foot of a book's pages: a touch turns it into the box a page's number is typed in. */
@Composable
private fun PhonePagesFoot(state: UiState, go: (Int) -> Unit) {
    val count = state.document.pages.coerceAtLeast(1)
    var typing by remember(state.i("r.book")) { mutableStateOf(false) }
    PhoneFootRow {
        if (typing) InlinePageBox(page = state.i("r.page").coerceIn(1, count), maxPage = count, epub = false, label = tr("Sayfa"), go = go, onDone = { typing = false })
        else CompositionLocalProvider(LocalDispatch provides { typing = true }) {
            PhoneFootButton(stringResource(Res.string.reader_pages_type), "type", Modifier.weight(1f).testTag("index-page-type"))
        }
    }
}

/**
 * The notes' filter: kinds of mark, a colour and a chapter, each one touch, and at the foot how
 * many notes are left and the way back to them. Only the chapters that have notes are offered.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.PhoneNoteFilter(state: UiState, lists: IndexLists) {
    val filter = lists.filter
    val kinds = noteKinds(filter.type)
    PhoneIndexHead(stringResource(Res.string.reader_notes_filter_title), close = "set:r.more:null", heavy = true) {
        if (filter.active) PhoneHeadWord(stringResource(Res.string.reader_notes_filter_clear), "notesFilterReset", "notes-filter-clear")
    }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("notes-filter-page")) {
        PhoneFilterHeading(stringResource(Res.string.reader_notes_filter_kind))
        FlowRow(Modifier.fillMaxWidth().padding(start = 20.dp, top = 2.dp, end = 20.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "highlight" to Res.string.reader_notes_filter_highlight,
                "underline" to Res.string.reader_notes_filter_underline,
                "strike" to Res.string.reader_notes_filter_strike,
                "wavy" to Res.string.reader_notes_filter_wavy,
                "box" to Res.string.reader_notes_filter_box,
                "note" to Res.string.reader_notes_filter_note,
                "ink" to Res.string.reader_notes_filter_ink,
            ).forEach { (kind, name) ->
                val chosen = kind in kinds
                val next = (if (chosen) kinds - kind else kinds + kind).joinToString(",").ifEmpty { "all" }
                PhoneFilterChip(stringResource(name), "set:r.notes.type:$next", chosen)
            }
        }
        if (state.choosesHighlight()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            // Greys are not called a colour: the four stand alone.
            if (!highlightsInGrey) PhoneFilterHeading(stringResource(Res.string.reader_notes_filter_colour))
            MirroredRow(Modifier.fillMaxWidth().padding(start = 20.dp, top = if (highlightsInGrey) 16.dp else 4.dp, end = 20.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                highlightColors.forEachIndexed { index, (name, fill, _) ->
                    val chosen = filter.color == index
                    val label = highlightSpoken(index, tr(name))
                    Box(Modifier.weight(1f).height(44.dp).background(highlightSwatch(index, fill)).border(if (chosen) 3.dp else 1.dp, if (chosen) Accent else HairlineStrong)
                        .semantics { contentDescription = label; selected = chosen }
                        .action("set:r.notes.color:${if (chosen) -2 else index}", role = Role.Checkbox))
                }
            }
        }
        val chapters = state.document.chapters
        val counts = remember(lists.allNotes) { notesByChapter(lists.allNotes.map(Entry::chapterIndex)) }
        if (chapters.isNotEmpty() && counts.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            PhoneFilterHeading(stringResource(Res.string.reader_notes_filter_chapter))
            PhoneFilterChapter(stringResource(Res.string.reader_notes_every_chapter), "", "set:r.notes.chapter:all", filter.chapter == null)
            counts.forEach { (index, count) ->
                val chapter = chapters.getOrNull(index) ?: return@forEach
                PhoneFilterChapter(
                    chapter.title.ifBlank { chapterLabel(state, chapter.page) },
                    pluralStringResource(Res.plurals.reader_notes_in_chapter, count, count),
                    "set:r.notes.chapter:ch:$index", filter.chapter == index,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    val left = lists.shownNotes.size
    PhoneFootRow {
        PhoneFootButton(pluralStringResource(Res.plurals.reader_notes_show, left, left), "set:r.more:null",
            Modifier.weight(1f).testTag("notes-filter-show"), filled = true)
    }
}

/** The name over one part of the filter, in the book's colour. */
@Composable
private fun PhoneFilterHeading(label: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 4.dp), contentAlignment = Alignment.CenterStart) {
        Text(label, color = Accent, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont)
    }
}

/** A kind of mark to narrow the notes to: a framed word, in a heavy frame of the book's colour while it is chosen. */
@Composable
private fun PhoneFilterChip(label: String, action: String, chosen: Boolean) {
    Box(
        Modifier.height(eInkTouchSize(44.dp)).border(if (chosen) 3.dp else 1.dp, if (chosen) Accent else HairlineStrong).eInkAlone(chosen)
            .semantics { selected = chosen }.action(action, role = Role.Checkbox).padding(horizontal = if (chosen) 10.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = if (chosen) FontWeight.Bold else buttonWeight(FontWeight.Medium),
            fontFamily = UiFont, maxLines = 1)
    }
}

/** A chapter the notes can be narrowed to: its name and how many notes it has; the chosen one lies on a wash of the book's colour, with a tick. */
@Composable
private fun PhoneFilterChapter(label: String, count: String, action: String, chosen: Boolean) {
    val line = Accent
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).bottomRule(1.dp, Hairline)
            .then(if (chosen) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, Offset.Zero, Size(5.dp.toPx(), size.height)) } else Modifier)
            .semantics { selected = chosen }.action(action, role = Role.RadioButton)
            .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontFamily = UiFont,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (count.isNotEmpty()) Text(count, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1, softWrap = false)
        if (chosen) Icon("done", Modifier.size(20.dp), Ink)
    }
}

/** How many places the words of [query] were found in, in the book's [text] and in the reader's [marks]; null where they were not looked up yet. */
internal data class SearchCounts(val query: String = "", val text: Int? = null, val marks: Int? = null) {
    /** With what a finished search of one of the two has [found]; other words begin anew. */
    fun with(query: String, marks: Boolean, found: Int?): SearchCounts {
        val same = if (query == this.query) this else SearchCounts(query)
        return when {
            found == null -> same
            marks -> same.copy(marks = found)
            else -> same.copy(text = found)
        }
    }
}

/**
 * The search through the book: a box that is ready to be typed in, and under it what was found,
 * looked up again a moment after each letter. Two plain tabs choose between the book's words and
 * the reader's own marks.
 */
@Composable
private fun ColumnScope.PhoneSearch(state: UiState, book: DemoBook, close: String) {
    val dispatch = LocalDispatch.current
    val focus = LocalFocusManager.current
    val query = state.s("r.find")
    val marks = state.s("r.search.scope") == "marks"
    val status = state.s("r.search.status")
    val items = state.list("r.search.results").filterIsInstance<ReaderResult>()
    val box = remember { FocusRequester() }
    // The keyboard comes with the page, unless it opens on words that were already looked up.
    LaunchedEffect(Unit) { if (query.isBlank()) runCatching { box.requestFocus() } }
    // The words are looked up once the typing rests, so a long word is not searched letter by letter.
    LaunchedEffect(query.trim(), marks) {
        if (query.trim() == state.s("r.search.query") && (status.isNotEmpty() || query.isBlank() && !marks)) return@LaunchedEffect
        delay(SEARCH_TYPING_PAUSE_MS)
        dispatch("searchBook")
    }
    val lying = phoneOnSide()
    val field: @Composable (Modifier, Int) -> Unit = { modifier, height ->
        CompositionLocalProvider(LocalDispatch provides { action -> if (action.isEmpty()) dispatch("set:r.find:") else dispatch(action) }) {
            PhonePlaneField(query, { dispatch("set:r.find:$it") }, tr("Kitapta ara"), modifier.focusRequester(box).testTag("search-box"),
                height = height, weight = FontWeight.SemiBold, onDone = { dispatch("searchBook") })
        }
    }
    if (lying) PhoneSideSearchHead(close = close) { field(Modifier.weight(1f).typingLine(), 46) }
    else {
        PhoneIndexHead(tr("Kitapta ara"), close = close, heavy = true)
        Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 4.dp)) { field(Modifier.fillMaxWidth(), 52) }
    }
    // A touch on anything under the box puts the keyboard away first, so what was found is in sight.
    // The other tab looks the same words up in its own place at once: there is no button to ask it with.
    CompositionLocalProvider(LocalDispatch provides { action ->
        focus.clearFocus()
        dispatch(action)
        if (action.startsWith("set:r.search.scope:")) dispatch("searchBook")
    }) {
        // A tab keeps its number while the other one is open, as long as the same words are looked for.
        var seen by remember { mutableStateOf(SearchCounts()) }
        val counts = seen.with(state.s("r.search.query"), marks, items.size.takeIf { status == "ready" })
        SideEffect { seen = counts }
        val number = { count: Int? -> if (count == null || lying) "" else " $count" }
        val mark = rememberSlidingMark(if (marks) "search-tab-marks" else "search-tab-text")
        val tabs: @Composable () -> Unit = {
            PhoneIndexTab(stringResource(Res.string.reader_search_in_text) + number(counts.text), "set:r.search.scope:content", !marks, "search-tab-text", mark)
            PhoneIndexTab(stringResource(Res.string.reader_search_in_notes) + number(counts.marks), "set:r.search.scope:marks", marks, "search-tab-marks", mark)
        }
        if (lying) PhoneSideFound(items.size.takeIf { status == "ready" }, mark) { tabs() }
        else PhoneIndexTabs(gap = 18, height = 56, mark) { tabs() }
        val note = when (status) {
            "busy" -> stringResource(Res.string.tools_searching) to ""
            "empty" -> stringResource(Res.string.reader_search_none, state.s("r.search.query")) to stringResource(Res.string.reader_search_none_hint)
            "error" -> stringResource(Res.string.tools_search_error) to ""
            else -> null
        }
        if (note != null) Column(Modifier.weight(1f).fillMaxWidth().testTag("search-note"), verticalArrangement = Arrangement.Center) {
            PhoneSaying(note.first, note.second, Modifier.fillMaxWidth().padding(bottom = if (phoneOnSide()) 0.dp else 90.dp)) {
                if (book.f == "PDF" && !marks && status == "empty") PhoneFootButton(stringResource(Res.string.tools_pdf_ocr), "pdfOcr",
                    Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("search-results")) {
            items(items) { result ->
                // Uses the shared flowing/fixed place formatter; unknown hits show no guessed page or raw format name.
                val place = searchPlaceLabel(state, result, marks)
                PhoneSearchRow(result.text, place, "searchHit:${result.id}", state.s("r.search.query"))
            }
        }
    }
}

/** One place the words were found: the line they stand in, in the book's face with the words heavy, and its location. */
@Composable
private fun PhoneSearchRow(text: String, place: String, action: String, match: String) {
    val line = remember(text, match) {
        val whole = text.replace(Regex("\\s+"), " ").trim()
        val found = if (match.isEmpty()) -1 else whole.indexOf(match, ignoreCase = true)
        // The line begins at a word, a little ahead of the one that was looked for.
        val from = if (found > PHONE_MATCH_LEAD) whole.indexOf(' ', found - PHONE_MATCH_LEAD).let { if (it in 0 until found) it + 1 else found - PHONE_MATCH_LEAD } else 0
        val shown = if (from > 0) "… " + whole.substring(from) else whole
        buildAnnotatedString {
            append(shown)
            val position = if (match.isEmpty()) -1 else shown.indexOf(match, ignoreCase = true)
            if (position >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), position, position + match.length)
        }
    }
    if (phoneOnSide()) return PhoneSideSearchRow(line, place, action)
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).bottomRule(1.dp, Hairline).action(action)
            .padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(line, Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 23.sp, fontFamily = BookWords, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        if (place.isNotEmpty()) Text(place, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}
