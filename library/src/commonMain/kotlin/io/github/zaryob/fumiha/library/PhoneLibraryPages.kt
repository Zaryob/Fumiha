package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.localizedNameComparator
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.thinWays
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.CatalogReadingStats
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.holds
import io.github.zaryob.fumiha.state.touched
import io.github.zaryob.fumiha.state.notebookOfBook
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The whole minutes read today; null while they are not known, and before the first of them. */
internal fun minutesReadToday(stats: CatalogReadingStats?): Int? =
    stats?.let { (it.todayMillis / 60_000L).toInt() }?.takeIf { it > 0 }

/** Everything used less often: the reader, the statistics, the folders, sync and the settings. */
@Composable
internal fun PhoneMorePage(state: UiState) {
    val dispatch = LocalDispatch.current
    PhonePage {
        MirroredRow(Modifier.fillMaxWidth().height(60.dp).bottomRule(1.dp, Hairline).padding(horizontal = 18.dp)) {
            PhoneLibText(tr("Diğer"), 26, 32, FontWeight.ExtraBold, maxLines = 1)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            PhoneLibRow(
                state.s("profile.name").ifBlank { stringResource(Res.string.lib_profile_reader) }, "go:profile", Modifier.testTag("more-profile"),
                // Before anything was read today the line says what the page holds.
                note = minutesReadToday(state.value("readingStats") as? CatalogReadingStats)?.let { pluralStringResource(Res.plurals.phone_lib_read_today, it, it) }
                    ?: stringResource(Res.string.lib_profile_settings_help), height = 76.dp,
            ) { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { ProfileAvatarButton(state) } }
            PhoneLibRow(stringResource(Res.string.phone_lib_stats), "go:stats", icon = "stats", height = 58.dp)
            if (state.catalog != null) PhoneLibRow(stringResource(Res.string.phone_lib_rescan), "", icon = "refresh", height = 58.dp, leads = false, onClick = {
                // What the scan finds is told of on the shelf, so the reader is taken there.
                dispatch("sheet:home")
                dispatch("catalog:refresh")
            })
            if (state.b("sync.available") || state.b("sync.icloud.available")) PhoneLibRow(
                stringResource(Res.string.catalog_sync_category), "", icon = "swap", height = 58.dp,
                value = stringResource(if (state.b("sync.connected") || state.b("sync.icloud.on")) Res.string.catalog_sync_status_connected
                else Res.string.catalog_sync_status_disconnected),
                onClick = {
                    dispatch("go:settings")
                    dispatch("set:set.page:sync")
                },
            )
            PhoneLibRow(tr("Ayarlar"), "go:settings", icon = "settings", height = 58.dp)
        }
    }
}

/** One book: how far it is read and the way into it, and everything that can be done with it. */
@Composable
internal fun PhoneBookPage(state: UiState, book: DemoBook) {
    if (phoneLibraryOnSide()) return PhoneSideBookPage(state, book)
    PhoneHandOver(book) { handOver -> PhonePage {
        PhoneCloseHead(stringResource(Res.string.phone_lib_book), "sheet:book")
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            PhoneNow(book, state.color, phoneBookPlace(book), phoneBookOpen(book))
            // The notebook kept with this book, a tap away from the book itself.
            state.notebookOfBook(book.id)?.let { PhoneNotebookRow(it, stringResource(Res.string.lib_book_notebook), "book-notebook", side = 20) }
            PhoneBookDeeds(state, book, handOver)
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PhoneLibText(stringResource(Res.string.lib_file_row, book.filename), 13, 18, FontWeight.Normal)
                val about = phoneBookAbout(book)
                if (about.isNotEmpty()) PhoneLibText(about, 13, 18, FontWeight.Normal)
            }
        }
    } }
}

/**
 * A book's [page] with the two ways to give the book out of the app: one row of the page leads to
 * both, on a sheet over its foot. An iPhone has one sheet of its own for the two, so there the row
 * goes straight to it.
 */
@Composable
internal fun PhoneHandOver(book: DemoBook, page: @Composable (handOver: () -> Unit) -> Unit) {
    val dispatch = LocalDispatch.current
    var open by remember(book.id) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        page { if (libraryOnIos) dispatch("catalog:share:${book.id}") else open = true }
        if (open) SheetBack { open = false }
        FootSheet(open) {
            Box(Modifier.fillMaxSize().outsideTap { open = false }.testTag("book-hand-over"), contentAlignment = Alignment.BottomCenter) {
                // Whatever is chosen, and the cross too, puts the sheet away first.
                CompositionLocalProvider(LocalDispatch provides { action -> open = false; if (action != HAND_OVER_SHUT) dispatch(action) }) {
                    PhoneSheet(book.t, HAND_OVER_SHUT, Modifier.risesFromFoot().consumeBackgroundTaps()) {
                        PhoneLibRow(stringResource(Res.string.phone_lib_share), "catalog:share:${book.id}", icon = "share", height = 58.dp)
                        PhoneLibRow(stringResource(Res.string.phone_lib_open_with), "catalog:external:${book.id}", icon = "open", height = 58.dp, last = true)
                    }
                }
            }
        }
    }
}

private const val HAND_OVER_SHUT = "handOver:shut"

/** How far a book is read, what kind of file it is and how large. */
@Composable
internal fun phoneBookPlace(book: DemoBook): String {
    val read = if (book.p in 1..99) stringResource(Res.string.phone_lib_read_part, stringResource(Res.string.lib_percent, book.p)) else bookProgress(book)
    return "$read · ${book.f} · ${book.fileSize()}"
}

/** The word on the button that opens a book: a book half read is gone on with. */
@Composable
internal fun phoneBookOpen(book: DemoBook): String = tr(if (book.p in 1..99) "Okumaya devam et" else "Aç")

/** The series, the pages and the tags a book is known to have. */
@Composable
internal fun phoneBookAbout(book: DemoBook): String = buildList {
    if (book.series.isNotEmpty()) add("${book.series} ${book.sn}")
    if (book.pages > 0) add(pluralStringResource(Res.plurals.lib_page_count, book.pages, book.pages))
    if (book.tags.isNotEmpty()) add(book.tags.joinToString(", "))
}.joinToString(" · ")

/** Everything that can be done with one book, a row each. */
@Composable
internal fun PhoneBookDeeds(state: UiState, book: DemoBook, handOver: () -> Unit, height: Dp = 54.dp) {
    val kept = state.catalog?.removeDeletesBook != true
    // Off the shelf it stands on first, while that shelf is the one the library shows.
    state.shelves.getOrNull(state.i("lib.shelf", -1))?.takeIf { it.catalogId != null && book.id in it.ids }?.let { shelf ->
        PhoneLibRow(tr("Bu raftan çıkar"), "catalog:offShelf:${shelf.catalogId}:${book.id}", icon = "close", height = height)
    }
    PhoneLibRow(stringResource(Res.string.catalog_favorite), "catalog:favorite:${book.id}", icon = "bookmark", height = height, on = book.favorite)
    PhoneLibRow(stringResource(Res.string.phone_lib_finished), "finish:${book.id}", icon = "done", height = height, on = book.p == 100)
    PhoneLibRow(tr("Rafa ekle"), "sheet:shelfpick", icon = "shelf", height = height, value = shelvesOf(state, book.id))
    PhoneLibRow(stringResource(Res.string.phone_lib_nearby), "catalog:nearby:${book.id}", icon = "share", height = height)
    PhoneLibRow(stringResource(Res.string.phone_lib_hand_over), "", Modifier.testTag("book-hand-over-row"), icon = "open", height = height, onClick = handOver)
    PhoneLibRow(stringResource(if (kept) Res.string.phone_lib_remove else Res.string.phone_lib_delete), removeAction(state), icon = "trash", height = height, leads = false)
}

/** The shelf a book stands on, or how many where it stands on several. */
@Composable
private fun shelvesOf(state: UiState, book: Int): String {
    val on = state.shelves.filter { book in it.ids }
    return if (on.size < 2) on.firstOrNull()?.n.orEmpty() else pluralStringResource(Res.plurals.phone_lib_shelf_count, on.size, on.size)
}

/** One part of the filter: its name, and the choices under it. */
@Composable
private fun PhoneChoicePart(label: String, choices: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PhoneLibText(label, 16, 18, FontWeight.SemiBold)
        choices()
    }
}

/** A few choices side by side of which one is lit; choosing it puts out whatever was lit before. */
@Composable
private fun PhoneOneOf(state: UiState, group: String, choices: List<Pair<String, String>>) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val lit = state.strings("lib.f.$group")
    val any = stringResource(Res.string.phone_lib_any)
    val choose: (String) -> Unit = { value ->
        lit.filter { it != value }.forEach { dispatch("filt:$group:$it") }
        if (value.isNotEmpty() && value !in lit) dispatch("filt:$group:$value")
    }
    CompositionLocalProvider(LocalDispatch provides choose) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf("" to any) + choices).chunked(4).forEach { row ->
                Segment(row.map { (value, name) -> Choice(name, value, if (value.isEmpty()) lit.isEmpty() else value in lit) }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Words of which any number can be lit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneSeveralOf(state: UiState, group: String, values: List<String>) {
    val lit = state.strings("lib.f.$group")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { PhoneFilterWord(it, "filt:$group:$it", it in lit) }
    }
}

/** How the books are ordered and which of them are shown, with their number at the foot. */
@Composable
internal fun PhoneFilterPage(state: UiState) {
    val books = state.books + state.elsewhereShown
    PhonePage {
        PhoneCloseHead(stringResource(Res.string.phone_lib_sort_filter), "sheet:filter") { PhoneLibHeadWord(tr("Temizle"), "clearf") }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            PhoneLibRow(stringResource(Res.string.phone_lib_order), "sheet:sort", Modifier.testTag("filter-sort"), height = 58.dp,
                value = tr(sortLabels[state.s("lib.sort")].orEmpty()))
            PhoneChoicePart(tr("Yön")) {
                Segment(listOf(
                    Choice(stringResource(Res.string.phone_lib_rising), "set:lib.asc:true", state.b("lib.asc")),
                    Choice(stringResource(Res.string.phone_lib_falling), "set:lib.asc:false", !state.b("lib.asc")),
                ), Modifier.fillMaxWidth())
            }
            PhoneChoicePart(tr("Durum")) { PhoneOneOf(state, "status", listOf("new" to tr("Yeni"), "reading" to tr("Okunuyor"), "done" to tr("Bitti"))) }
            val formats = remember(books) { books.map { it.f }.distinct().sorted() }
            if (formats.size > 1) PhoneChoicePart(tr("Biçim")) { PhoneOneOf(state, "fmt", formats.map { it to it }) }
            val authors = state.strings("lib.f.author")
            PhoneLibRow(tr("Yazar"), "sheet:authors", Modifier.testTag("filter-author"), height = 58.dp, value = when (authors.size) {
                0 -> stringResource(Res.string.phone_lib_any)
                1 -> authors.first().let { if (it.length > 24) it.take(23) + "…" else it }
                else -> "${authors.size}"
            })
            val tags = remember(books) { books.flatMap { it.tags }.distinct() }
            if (tags.isNotEmpty()) PhoneChoicePart(tr("Etiket")) { PhoneSeveralOf(state, "tag", tags) }
            val series = remember(books) { books.map { it.series }.filter { it.isNotEmpty() }.distinct() }
            if (series.isNotEmpty()) PhoneChoicePart(tr("Seri")) { PhoneSeveralOf(state, "series", series) }
            PhoneLibRow(stringResource(Res.string.phone_lib_keep), "tog:lib.pinned", height = 58.dp, on = state.b("lib.pinned"))
        }
        val count = remember(state) {
            if (state.s("lib.source") == "folders" && state.s("lib.dir").isNotEmpty()) state.folderBooks(state.s("lib.dir")).second.size
            else state.filteredBooks().size
        }
        PhoneFoot {
            PhoneButton(pluralStringResource(Res.plurals.phone_lib_show_count, count, count), "sheet:filter", Modifier.weight(1f).testTag("filter-show"), filled = true)
        }
    }
}

/** A word among several that can each be lit: on the grey plane, and on the book's colour over its line while lit. */
@Composable
private fun PhoneFilterWord(label: String, action: String, chosen: Boolean) {
    val line = Accent
    Box(
        Modifier.height(eInkTouchSize(46.dp)).background(PaperTint).then(if (chosen) Modifier.drawBehind {
            drawRect(paleCloth(line))
            drawRect(line, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx()))
        } else Modifier).eInkAlone(chosen).semantics { selected = chosen }.action(action).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { PhoneLibText(label, 15, 18, if (chosen) FontWeight.ExtraBold else buttonWeight(FontWeight.Medium), maxLines = 1) }
}

/** What the books are ordered by. */
@Composable
internal fun PhoneSortPage(state: UiState) {
    val dispatch = LocalDispatch.current
    PhonePage {
        PhoneBackHead(stringResource(Res.string.phone_lib_sort_by), "sheet:filter", heavy = true, size = 20.5)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            sortLabels.forEach { (value, label) ->
                val chosen = value == state.s("lib.sort")
                PhoneLibRow(tr(label), "", height = 58.dp, chosen = chosen, leads = false, weight = FontWeight.Medium, onClick = {
                    // The same order asked for again would turn it round, which has its own choice on the page before.
                    if (!chosen) dispatch("sort:$value")
                    dispatch("sheet:filter")
                })
            }
        }
    }
}

/** Every author in the library with the number of their books; any number of them can be chosen. */
@Composable
internal fun PhoneAuthorsPage(state: UiState) {
    var query by remember { mutableStateOf("") }
    val active = state.strings("lib.f.author")
    val authors = remember(state.books) {
        val collator = localizedNameComparator()
        state.books.filter { it.a.isNotBlank() }.groupingBy { it.a }.eachCount().toList().sortedWith { x, y -> collator.compare(x.first, y.first) }
    }
    val found = remember(query, authors) { authors.filter { it.first.contains(query.trim(), ignoreCase = true) } }
    PhonePage(Modifier.imePadding()) {
        PhoneBackHead(tr("Yazar"), "sheet:filter", heavy = true)
        Box(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 20.dp, bottom = 13.dp)) {
            PhoneField(query, { query = it }, stringResource(Res.string.phone_lib_find_author))
        }
        if (found.isEmpty()) PhoneSaying(stringResource(Res.string.lib_no_matching_authors), "", Modifier.weight(1f).fillMaxWidth(), lift = 90.dp)
        else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(found, key = { it.first }) { (author, count) ->
                PhoneLibRow(author, "filt:author:$author", height = 56.dp, value = bookCount(count), chosen = author in active, leads = false)
            }
        }
    }
}

/** What rises from a phone's foot: its name, the cross that shuts it, and its rows. */
@Composable
private fun PhoneSheet(title: String, close: String, modifier: Modifier, foot: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    // A long sheet on a phone on its side leaves a strip of the page over it, to be touched to put it away.
    val high = if (phoneLibraryOnSide()) Modifier.heightIn(max = 300.dp) else Modifier
    Column(modifier.then(high).fillMaxWidth().risenEdge().background(Paper).clearOfHomeBar().testTag("phone-sheet")) {
        MirroredRow(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp)) {
            PhoneLibText(title, 20, 25, FontWeight.ExtraBold, Modifier.weight(1f).padding(vertical = 6.dp), maxLines = 2, spacing = -0.2)
            Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) { PhoneLibIconButton("close", tr("Kapat"), close, tag = "phone-close") }
        }
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
        foot?.invoke()
    }
}

/** A question from a phone's foot: what is asked, what follows from it, and its two answers. */
@Composable
private fun PhoneLibQuestion(title: String, body: String, modifier: Modifier, answers: @Composable RowScope.() -> Unit) {
    if (phoneLibraryOnSide()) return PhoneSideQuestion(title, body, modifier, answers)
    Column(modifier.fillMaxWidth().risenEdge().background(Paper).clearOfHomeBar().testTag("phone-question")) {
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneLibText(title, 21, 26, FontWeight.ExtraBold)
            PhoneLibText(body, 15, 22, FontWeight.Normal)
        }
        PhoneButtonRow(buttons = answers)
    }
}

/** The library's sheets as a phone shows them; the rest are pages of their own. */
@Composable
internal fun PhoneSheetBody(state: UiState, modifier: Modifier) {
    val sheet = state.s("sheet")
    val close = "sheet:$sheet"
    val dispatch = LocalDispatch.current
    val book = state.books.firstOrNull { it.id == state.i("lib.book") }
    when (sheet) {
        "add" -> PhoneSheet(stringResource(Res.string.phone_lib_add_book), close, modifier) {
            PhoneLibRow(stringResource(Res.string.phone_lib_pick_book), "catalog:openFile", icon = "page", height = 66.dp,
                note = stringResource(Res.string.phone_lib_pick_book_note))
            PhoneLibRow(stringResource(Res.string.catalog_add_folder), "catalog:import", icon = "folder", height = 66.dp,
                note = stringResource(if (libraryOnIos) Res.string.phone_lib_folder_note_ios else Res.string.phone_lib_folder_note))
            PhoneLibRow(stringResource(Res.string.phone_lib_calibre), "openCalibre", icon = "books", height = 66.dp,
                note = stringResource(Res.string.phone_lib_calibre_note), last = true)
        }
        "source" -> PhoneShowSheet(state, close, modifier)
        "open" -> if (thinWays()) PhoneThinOpenSheet(state, close, modifier) else PhoneSheet(stringResource(Res.string.phone_lib_open_books), close, modifier) { PhoneOpenRows(state) }
        "elsewhere" -> state.elsewhere.firstOrNull { it.id == state.i("lib.book") }?.let { away ->
            PhoneSheet(away.t, close, modifier, foot = {
                PhoneButtonRow {
                    PhoneButton(stringResource(Res.string.lib_elsewhere_add), "catalog:openFile", Modifier.weight(1f), icon = "plus", filled = true)
                }
            }) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneLibText(listOf(away.a, away.filename).filter { it.isNotBlank() }.joinToString(" · "), 14, 18, FontWeight.Normal)
                    PhoneLibText(stringResource(Res.string.lib_elsewhere_body), 15, 22, FontWeight.Normal)
                }
            }
        }
        // Made from a book's own page or from a choice of books, the new shelf takes those books in at once.
        "newShelf", "newShelfWith" -> PhoneNameSheet(tr("Yeni raf"), close, "", state.shelves.map { it.n }, "catalog:$sheet:", modifier)
        "renameShelf" -> state.shelves.getOrNull(state.i("lib.shelf", -1))?.let { shelf ->
            shelf.catalogId?.let { id ->
                PhoneNameSheet(stringResource(Res.string.phone_lib_rename_shelf), close, shelf.n, state.shelves.filter { it.catalogId != id }.map { it.n },
                    "catalog:renameShelf:$id:", modifier)
            }
        }
        "deleteShelf" -> state.shelves.getOrNull(state.i("lib.shelf", -1))?.let { shelf ->
            shelf.catalogId?.let { id ->
                PhoneLibQuestion(stringResource(Res.string.phone_lib_delete_shelf_ask, shelf.n),
                    pluralStringResource(Res.plurals.phone_lib_shelf_books_stay, shelf.ids.size, shelf.ids.size), modifier) {
                    PhoneButton(tr("Vazgeç"), close, Modifier.weight(1f))
                    PhoneButton(stringResource(Res.string.phone_lib_delete_shelf), "catalog:deleteShelf:$id", Modifier.weight(1f), filled = true)
                }
            }
        }
        "shelfpick" -> {
            val chosen = if (state.b("lib.select")) state.ints("lib.sel") else listOfNotNull(book?.id)
            // A book can stand on several shelves: each is ticked by itself, at once, and the list stays until it is put away.
            val before = remember { state.shelves.associate { it.catalogId to it.ids.toSet() } }
            val name = state.books.firstOrNull { it.id == chosen.singleOrNull() }?.t
            PhoneSheet(if (name != null) stringResource(Res.string.phone_lib_which_shelf, name) else tr("Rafa ekle"), close, modifier, foot = {
                PhoneButtonRow {
                    PhoneButton(tr("Bitti"), "", Modifier.weight(1f).testTag("shelfpick-done"), filled = true, onClick = {
                        dispatch(close)
                        if (state.b("lib.select")) dispatch("select")
                    })
                }
            }) {
                state.shelves.forEach { shelf ->
                    PhoneLibRow(shelf.n, "", height = 58.dp, value = bookCount(shelf.ids.size), chosen = shelf.holds(chosen), leads = false, onClick = {
                        shelf.touched(chosen, before[shelf.catalogId].orEmpty())?.let { dispatch(it.action) }
                    })
                }
                PhoneLibRow(tr("Yeni raf"), "sheet:newShelfWith", icon = "plus", height = 58.dp, last = true)
            }
        }
        "del" -> {
            // A library that deletes must say so; one that only hides must not pretend it deletes.
            val deletes = state.catalog?.removeDeletesBook == true
            val count = if (state.b("lib.select")) state.ints("lib.sel").size else 1
            val one = if (state.b("lib.select")) state.books.firstOrNull { it.id == state.ints("lib.sel").firstOrNull() } else book
            PhoneLibQuestion(
                when {
                    deletes && count > 1 -> pluralStringResource(Res.plurals.lib_delete_books, count, count)
                    deletes -> stringResource(Res.string.lib_delete_one, one?.t.orEmpty())
                    count > 1 -> pluralStringResource(Res.plurals.lib_remove_books, count, count)
                    else -> stringResource(Res.string.lib_remove_one, one?.t.orEmpty())
                },
                stringResource(if (deletes) Res.string.lib_delete_body else Res.string.lib_remove_body), modifier,
            ) {
                PhoneButton(tr("Vazgeç"), close, Modifier.weight(1f))
                PhoneButton(tr(if (deletes) "Sil" else "Kaldır"), if (deletes) "catalog:delete" else "catalog:hide", Modifier.weight(1f), filled = true)
            }
        }
    }
}

/** What the library shows: all of it, a shelf, a folder; and how it shows them. */
@Composable
private fun PhoneShowSheet(state: UiState, close: String, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val tall = 50.dp
    // On an opened phone the places are in the list before the fold, and the sheet holds only the rest.
    val opened = phoneLibraryOpened()
    PhoneSheet(stringResource(Res.string.phone_lib_show_what), close, modifier) {
        if (!opened) PhoneLibRow(stringResource(Res.string.phone_lib_all_books), "set:lib.source:all", height = tall, value = "${state.books.size + state.elsewhereShown.size}",
            chosen = state.s("lib.source", "all") == "all")
        if (!opened) PhoneLibRow(stringResource(Res.string.lib_source_favorites), "set:lib.source:favorites", height = tall, icon = "bookmark",
            value = "${state.books.count { it.favorite }}")
        if (!opened) state.shelves.forEachIndexed { index, shelf ->
            PhoneLibRow(shelf.n, "", height = tall, icon = "shelf", value = "${shelf.ids.size}", onClick = {
                dispatch("set:lib.source:shelves")
                dispatch("shelf:$index")
            })
        }
        if (!opened) PhoneLibRow(tr("Yeni raf"), "sheet:newShelf", height = tall, icon = "plus")
        if (!opened) state.catalog?.folders.orEmpty().filter { it.parent == null }.forEach { folder ->
            PhoneLibRow(stringResource(Res.string.phone_lib_folder_name, folder.name), "", height = tall, icon = "folder", value = "${folder.bookCount}", onClick = {
                dispatch("set:lib.source:folders")
                dispatch("dir:${folder.id}")
            })
        }
        if (!opened) PhoneLibRow(stringResource(Res.string.catalog_add_folder), "catalog:import", height = tall, icon = "plus")
        PhoneLibRow(stringResource(Res.string.phone_lib_choose_books), "select", height = tall, icon = "select")
        PhoneLibRow(stringResource(Res.string.phone_lib_sort_filter), "sheet:filter", height = tall, icon = "sort")
        val away = state.elsewhere.isNotEmpty()
        PhoneLibRow(stringResource(Res.string.phone_lib_list_view), "view", height = tall, icon = "list", on = state.s("lib.view", "cover") != "cover", last = !away)
        if (away) PhoneLibRow(stringResource(Res.string.phone_lib_elsewhere_too), "tog:lib.elsewhereHidden", height = tall, icon = "swap",
            on = !state.b("lib.elsewhereHidden"), last = true)
    }
}

/** A shelf's name being typed; what is wrong with it is said under the box. */
@Composable
private fun PhoneNameSheet(title: String, close: String, before: String, taken: List<String>, save: String, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    var name by remember { mutableStateOf(before) }
    val clean = name.trim()
    val used = taken.any { it.trim().equals(clean, ignoreCase = true) }
    val ready = clean.isNotEmpty() && !used && clean != before
    val keep = { if (ready) dispatch(save + clean) }
    PhoneSheet(title, close, modifier.imePadding()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneField(name, { name = it.take(80) }, stringResource(Res.string.catalog_shelf_name), icon = null, focused = true, ime = ImeAction.Done, onDone = keep)
            if (used && clean.isNotEmpty()) PhoneLibText(stringResource(Res.string.catalog_shelf_name_used), 14, 18, FontWeight.Medium)
        }
        PhoneButtonRow { PhoneButton(stringResource(Res.string.catalog_save), "", Modifier.weight(1f), filled = true, disabled = !ready, onClick = keep) }
    }
}

/** Asked once, with the first folder added: whether books put in it later come by themselves. */
@Composable
internal fun PhoneFolderQuestion(state: UiState) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    // A touch beside the question is its "no": the folder is not watched unless that is asked for.
    FootSheet(state.b("folders.askScan")) { Box(Modifier.fillMaxSize().testTag("folder-scan-offer")) {
        Box(Modifier.fillMaxSize().outsideTap { dispatch("set:folders.askScan:false") })
        PhoneLibQuestion(stringResource(Res.string.catalog_folder_scan_title), stringResource(Res.string.catalog_folder_scan_help),
            Modifier.align(Alignment.BottomCenter).risesFromFoot().consumeBackgroundTaps()) {
            PhoneButton(stringResource(Res.string.catalog_folder_scan_no), "set:folders.askScan:false", Modifier.weight(1f))
            PhoneButton(stringResource(Res.string.catalog_folder_scan_yes), "", Modifier.weight(1f), filled = true, onClick = {
                dispatch("set:opt.autoScan:true")
                dispatch("set:folders.askScan:false")
            })
        }
    } }
}
