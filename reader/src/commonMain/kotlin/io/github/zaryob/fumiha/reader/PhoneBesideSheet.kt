package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.SPLIT_FORM
import io.github.zaryob.fumiha.state.SPLIT_IN_TABS
import io.github.zaryob.fumiha.state.SPLIT_STACKED
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.packStates
import io.github.zaryob.fumiha.state.splitInTabs
import org.jetbrains.compose.resources.stringResource

/**
 * What stands beside the book, on a phone: a list of what can be opened there, and once something
 * is, what it is with the way to shut it or put another thing in its place.
 */
@Composable
internal fun PhoneBesideSheet(state: UiState, book: DemoBook) {
    val kind = state.sideKind()
    var changing by remember(kind) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = roundCornerRoom()).testTag("beside-sheet")) {
        if (kind.isEmpty() || changing) {
            PhoneSheetHead(stringResource(Res.string.reader_beside_ask), "panel:split")
            BesideChoices(state, book, kind)
        } else {
            PhoneSheetHead(stringResource(Res.string.reader_menu_split_short), "panel:split")
            BesideNow(state, book, kind) { changing = true }
        }
    }
}

/** The things that can stand beside the book. What is chosen opens at once, and the menu makes way for it. */
@Composable
private fun BesideChoices(state: UiState, book: DemoBook, kind: String) {
    val dispatch = LocalDispatch.current
    val same = kind == "doc" && state.sideSameBook()

    @Composable
    fun row(label: String, icon: String, tag: String, here: Boolean, action: String) = MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).topRule(1.dp, Hairline).testTag(tag).clickable(role = Role.Button) {
            // What stands there already is not asked for again: taking it twice would close it.
            if (!here) dispatch(action)
            dispatch("set:r.menu:false")
        }.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, Modifier.size(23.dp), Ink)
        Text(label, Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = UiFont)
        Text("›", color = Ink, fontSize = 17.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
    }
    row(stringResource(Res.string.reader_beside_notebook), "notes", "beside-notebook", kind == "text", "split:text")
    // A flowing book shows its second page as a column of its own page, which a phone has no width for.
    if (book.fixed) row(stringResource(Res.string.reader_beside_other_page), "page", "beside-page", same, "compare:same")
    row(stringResource(Res.string.reader_beside_other_book), "books", "beside-book", kind == "other", "compare:choose")
    row(stringResource(Res.string.reader_beside_page_translation), "translate", "beside-translation", kind == "translate", "split:translate")
    if (splitFormIsAsked()) SplitFormChoice(state)
}

/** How the two pages stand on an upright phone: behind two tabs, or one above the other. */
@Composable
private fun SplitFormChoice(state: UiState) {
    val tabs = state.splitInTabs(LocalEInk.current)
    Column(Modifier.fillMaxWidth().topRule(1.dp, Hairline).padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 14.dp).testTag("beside-form"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.reader_split_form), color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        Segment(listOf(
            Choice(stringResource(Res.string.reader_split_form_tabs), "set:$SPLIT_FORM:$SPLIT_IN_TABS", tabs),
            Choice(stringResource(Res.string.reader_split_form_stack), "set:$SPLIT_FORM:$SPLIT_STACKED", !tabs),
        ), Modifier.fillMaxWidth())
        Text(stringResource(if (tabs) Res.string.reader_split_form_tabs_note else Res.string.reader_split_form_stack_note), color = Ink, fontSize = 14.sp,
            lineHeight = 20.sp, fontFamily = UiFont)
    }
}

/** What stands beside the book now, and what can be done with the two. */
@Composable
private fun BesideNow(state: UiState, book: DemoBook, kind: String, onChange: () -> Unit) {
    val name = when (kind) {
        "text" -> (state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") } ?: state.studyNotebooks().firstOrNull())?.title
            ?: stringResource(Res.string.reader_menu_notebook)
        "translate" -> stringResource(Res.string.reader_beside_page_translation)
        "other" -> stringResource(Res.string.reader_beside_other_book)
        else -> state.s("r.compare.title")
    }
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 70.dp).bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 8.dp)) {
        MirroredRow(Modifier.weight(1f).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            when (kind) {
                "doc" -> PhoneSmallCover(if (state.sideSameBook()) book.id else state.i("r.compare.book"), 36.dp, 50.dp)
                else -> Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(if (kind == "text") "notes" else if (kind == "translate") "translate" else "books", Modifier.size(24.dp), Ink)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(stringResource(Res.string.reader_beside_open_now), color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
            }
        }
        Box(Modifier.height(48.dp).testTag("reader-side-close").action(sideCloseAction(state), role = Role.Button).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(tr("Kapat"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
        }
    }
    val last = kind != "doc" || !state.sideHasPages()
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).bottomRule(1.dp, Hairline).testTag("beside-change").clickable(role = Role.Button, onClick = onChange)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(Res.string.reader_beside_change), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
    }
    // Two pages of one book turn as one; turned apart, each keeps its own place.
    if (kind == "doc" && state.sideSameBook() && state.sideHasPages()) PhoneSheetSwitch(stringResource(Res.string.reader_beside_together),
        stringResource(Res.string.reader_beside_together_note), state.b("r.compare.linked"), "compareLink", Modifier.testTag("reader-side-together"))
    if (!last) PhoneSheetSwitch(stringResource(Res.string.reader_side_bookmark), "", state.i("r.compare.page", 1) in state.ints("r.compare.bookmarks"),
        "compareBookmark")
    // Two pages that turn together keep the order they are read in, and two tabs have no upper and lower one.
    if ((kind == "text" && !notebookTakesTab(state)) || (kind == "doc" && !state.besideReader() && !state.sideAcross())) MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("reader-side-swap").action("tog:r.splitSwap", role = Role.Button).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(Res.string.reader_side_swap), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        Icon("swap", Modifier.size(20.dp), Ink)
    }
    // Another page of this same book always lies under the first: the two are read together.
    if (splitFormIsAsked() && !(kind == "doc" && !state.besideReader())) SplitFormChoice(state)
}

/** The books that can stand beside this one, on a page of the whole screen, with a box to search them by. */
@Composable
internal fun PhoneBesideBooks(state: UiState, book: DemoBook) {
    val dispatch = LocalDispatch.current
    var query by remember { mutableStateOf("") }
    val all = remember(state.books, book.id) { besideCandidates(state.books, book.id, "") }
    val found = remember(all, query) { if (query.isBlank()) all else besideCandidates(all, book.id, query) }
    val hint = stringResource(Res.string.reader_side_search)
    val shut = tr("Kapat")
    Dialog(onDismissRequest = { dispatch("compare:close") }, properties = sheetWindow()) {
        Column(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing).imePadding().testTag("beside-books")) {
            MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 6.dp)) {
                Text(stringResource(Res.string.reader_beside_choose_book), Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp,
                    fontWeight = FontWeight.Black, fontFamily = UiFont, letterSpacing = (-0.4).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.size(48.dp).testTag("page-close").semantics { contentDescription = shut }
                    .eInkAlone().clickable(role = Role.Button) { dispatch("compare:close") }, contentAlignment = Alignment.Center) { Icon("close", Modifier.size(20.dp), Ink) }
            }
            if (all.isEmpty()) {
                BesideWords(stringResource(Res.string.reader_side_no_books))
                return@Column
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp).height(52.dp).background(PaperTint).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon("search", Modifier.size(22.dp), Ink)
                BasicTextField(
                    query, { query = it.take(120) }, Modifier.weight(1f).testTag("side-book-search").semantics { contentDescription = hint }, singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontFamily = UiFont), cursorBrush = SolidColor(Ink),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(hint, color = InkSecondary, fontSize = 17.sp, lineHeight = 24.sp, fontFamily = UiFont, maxLines = 1)
                            inner()
                        }
                    },
                )
            }
            if (found.isEmpty()) BesideWords(stringResource(Res.string.reader_side_no_match))
            LazyColumn(Modifier.weight(1f).fillMaxWidth().topRule(1.dp, Hairline).testTag("comparison-catalog")) {
                items(found, key = { it.id }) { other ->
                    MirroredRow(
                        Modifier.fillMaxWidth().heightIn(min = 74.dp).bottomRule(1.dp, Hairline).semantics(mergeDescendants = true) { }
                            .clickable(role = Role.Button) { dispatch("compare:${other.id}") }.padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PhoneSmallCover(other.id, 36.dp, 50.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(other.t, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont,
                                letterSpacing = (-0.2).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(other.a, other.f).filter { it.isNotBlank() }.joinToString(" · "), color = Ink, fontSize = 13.sp, lineHeight = 18.sp,
                                fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The translation beside the book, with its two languages at its head; [text] is the translation or what it waits for. */
@Composable
internal fun PhoneBesideTranslation(state: UiState, modifier: Modifier, text: @Composable (Modifier) -> Unit) {
    val dispatch = LocalDispatch.current
    val src = state.s("r.translate.src", "en").ifBlank { "en" }
    val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
    var picking by remember { mutableStateOf<String?>(null) }
    Column(modifier) {
        // A language the translator does not know is still the one the page is written in.
        PhoneLanguagePair(state.s("r.translate.unsupportedLang").ifBlank { src }, dst, state.pageInkColor(), onSwap = { dispatch("translateSwap") },
            onAgain = if (state.s("r.translate.text").isBlank() || packStateShown(state.s("r.translate.status"))) null else ({ dispatch("translatePage") })) { picking = it }
        text(Modifier.weight(1f).fillMaxWidth())
    }
    picking?.let { side ->
        PhoneLanguagePage(side, src, dst, state.packStates(), onLook = { dispatch("translatePacks") }, onStop = { dispatch("translatePackStop:$it") },
            onBack = { picking = null }) { code ->
            picking = null
            if (code != (if (side == "src") src else dst)) dispatch("translateLang:$side:$code")
        }
    }
}

@Composable
private fun BesideWords(text: String) = Text(text, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = Ink, fontSize = 15.sp, lineHeight = 22.sp,
    fontFamily = UiFont)
