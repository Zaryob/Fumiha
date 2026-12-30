package io.github.zaryob.fumiha.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.CatalogNoteResult
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The one list a phone searches: books, notes and notebooks together. */
internal const val SEARCH_ALL = "all"

/** Everything that holds the words typed, under the name of what it is. */
@Composable
internal fun PhoneSearch(state: UiState, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val query = state.s("q.text")
    if (state.s("q.tab") != SEARCH_ALL) LaunchedEffect(Unit) { dispatch("set:q.tab:$SEARCH_ALL") }
    val terms = remember(query) { query.trim().split(Regex("\\s+")).filter(String::isNotEmpty) }
    val all = state.books + state.elsewhereShown
    val books = remember(all, terms) {
        if (terms.isEmpty()) emptyList() else all.filter { book ->
            val searchable = "${book.t} ${book.a} ${book.series} ${book.tags.joinToString(" ")} ${book.filename} ${book.f}"
            terms.all { searchable.contains(it, ignoreCase = true) }
        }
    }
    val notebooks = remember(state, terms) {
        if (terms.isEmpty()) emptyList() else state.studyNotebooks().filter { notebook -> terms.all { notebook.title.contains(it, ignoreCase = true) } }
    }
    val byId = remember(all) { all.associateBy { it.id } }
    val notes = if (terms.isEmpty()) emptyList() else state.list("q.notes").filterIsInstance<CatalogNoteResult>().filter { it.book in byId }
    // A notebook found by its name stands there with its cover; these are the words written in one.
    val written = if (terms.isEmpty()) emptyList()
    else state.list("q.notebooks").filterIsInstance<Map<*, *>>().filter { it["itemId"]?.toString().orEmpty().isNotEmpty() }
    val looking = state.s("q.notesStatus") == "busy"
    PhonePage(modifier.imePadding()) {
        val hint = stringResource(Res.string.phone_lib_search_hint)
        // On a phone on its side the keyboard leaves room for little: the box and the cross stand in one low row.
        if (phoneLibraryOnSide()) MirroredRow(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) { PhoneField(query, { dispatch("set:q.text:$it") }, hint, focused = query.isEmpty(), height = 46.dp) }
            PhoneLibIconButton("close", tr("Kapat"), "back", tag = "phone-close")
        } else {
            Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                PhoneLibText(tr("Ara"), 26, 32, FontWeight.ExtraBold, maxLines = 1)
            }
            PhoneField(query, { dispatch("set:q.text:$it") }, hint, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp), focused = query.isEmpty())
        }
        when {
            terms.isEmpty() -> Unit
            books.isEmpty() && notes.isEmpty() && notebooks.isEmpty() && written.isEmpty() -> PhoneSaying(
                if (looking) stringResource(Res.string.lib_note_searching) else stringResource(Res.string.phone_lib_search_none, query.trim()),
                if (looking) "" else stringResource(Res.string.phone_lib_search_none_hint), Modifier.weight(1f).fillMaxWidth(),
            )
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (books.isNotEmpty()) item("books") { PhoneFoundName(stringResource(Res.string.lib_tab_books)) }
                items(books, key = { "book-${it.id}" }) { PhoneBookRow(it, state.color, found = true) }
                if (notes.isNotEmpty()) item("notes") { PhoneFoundName(stringResource(Res.string.phone_lib_search_notes)) }
                items(notes, key = { "note-${it.id}" }) { note ->
                    val title = byId[note.book]?.t.orEmpty()
                    // A highlight is told by its words, with the note on it under them; a note alone by itself.
                    if (note.quote.isBlank()) PhoneFoundWords(note.note, title, "openNote:${note.id}")
                    else PhoneFoundWords(note.quote, listOf(note.note, title).filter { it.isNotBlank() }.joinToString(" · "), "openNote:${note.id}", quote = true)
                }
                if (notebooks.isNotEmpty() || written.isNotEmpty()) item("notebooks") { PhoneFoundName(tr("Defterler")) }
                items(notebooks, key = { "notebook-${it.id}" }) { notebook ->
                    PhoneLibRow(notebook.title, "noteOpen:${notebook.id}", height = 62.dp, leads = false,
                        note = if (notebook.pages > 0) pluralStringResource(Res.plurals.lib_page_count, notebook.pages, notebook.pages)
                        else pluralStringResource(Res.plurals.lib_home_notebook_items, notebook.count, notebook.count)) { PhoneNotebookCover(notebook, 36, 48) }
                }
                items(written, key = { "written-${it["noteId"]}-${it["scrapPage"]}-${it["itemId"]}" }) { hit ->
                    val page = (hit["scrapPage"] as? Number)?.toInt() ?: 0
                    PhoneFoundWords(
                        hit["snippet"]?.toString().orEmpty(), stringResource(Res.string.phone_lib_page_of, hit["title"]?.toString().orEmpty(), page + 1),
                        "scrapToastOpen:${hit["noteId"]}:$page:${hit["itemId"]}", quote = hit["bookTitle"]?.toString().orEmpty().isNotEmpty(),
                    )
                }
            }
        }
    }
}

/** What the rows under it are. */
@Composable
private fun PhoneFoundName(name: String) {
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = 4.dp)) {
        PhoneLibText(name, 14, 18, FontWeight.ExtraBold, color = Accent, maxLines = 1)
    }
}

/** Words found in a note or a notebook, and under them where they are. A book's own words are set in a serif. */
@Composable
private fun PhoneFoundWords(words: String, place: String, action: String, quote: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).bottomRule(1.dp, Hairline).action(action).padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        PhoneLibText(words.trim(), 16, 21, if (quote) FontWeight.Normal else FontWeight.SemiBold, maxLines = 2, quote = quote)
        if (place.isNotEmpty()) PhoneLibText(place, 13, 18, FontWeight.Normal, maxLines = 2)
    }
}
