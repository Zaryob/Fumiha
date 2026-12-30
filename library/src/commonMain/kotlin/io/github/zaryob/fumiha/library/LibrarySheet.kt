package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.library.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.DemoShelf
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.holds
import io.github.zaryob.fumiha.state.touched
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.eInkListRow
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.Sheet
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.notebookOfBook
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.notebookCoverPlace
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import io.github.zaryob.fumiha.core.ui.localizedNameComparator
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.tr
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.rememberUpdatedState
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.footVeil
import io.github.zaryob.fumiha.core.ui.risesFromFoot

/** The sheets [LibrarySheet] draws, by the names `sheet` keeps them under. */
private val librarySheets = setOf(
    "add", "source", "open", "home", "sort", "filter", "authors", "book", "elsewhere",
    "newShelf", "newShelfWith", "renameShelf", "deleteShelf", "shelfpick", "del",
)

/** Whether one of the library's sheets is open. */
internal fun UiState.librarySheetOpen(): Boolean = s("sheet") in librarySheets

/**
 * The library's sheet along the foot, with the ground beside it. A touch on that ground puts the
 * sheet away and goes no further: it used to open the book that lay under the finger. For a
 * question that is its "Vazgeç", and the list of authors goes back to the filters it came from.
 * [above] stands on the sheet's upper edge, for the library's message.
 */
@Composable
internal fun LibrarySheet(state: UiState, itemCount: Int, modifier: Modifier, above: @Composable () -> Unit = {}) {
    if (!state.librarySheetOpen()) return
    val sheet = state.s("sheet")
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val outside = if (sheet == "authors") "sheet:filter" else "sheet:$sheet"
    // A phone's sheet has an edge and a shadow of its own. A tablet keeps the books as they are, and
    // e-ink never dims.
    val ground = if (LocalWindowLayout.current.isSmallScreen && !phoneLibrary()) Modifier.footVeil() else Modifier
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(ground).outsideTap { dispatch(outside) })
        Column(modifier.risesFromFoot(), horizontalAlignment = Alignment.CenterHorizontally) {
            above()
            val body = Modifier.weight(1f, fill = false).consumeBackgroundTaps()
            if (phoneLibrary()) PhoneSheetBody(state, body) else SheetBody(state, itemCount, body)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetBody(state: UiState, itemCount: Int, modifier: Modifier) {
    val sheet = state.s("sheet")
    val close = "sheet:$sheet"
    val book = state.books.firstOrNull { it.id == state.i("lib.book") }
    val live = state.catalog != null
    when (sheet) {
        "add" -> Sheet(stringResource(Res.string.lib_home_add), close, modifier) {
            SheetListRow(stringResource(Res.string.catalog_add_folder), "catalog:import")
            SheetListRow(stringResource(Res.string.catalog_choose_book_file), "catalog:openFile")
            // The catalogue opens in a window of its own, and this sheet does not stay behind it.
            val dispatch = LocalDispatch.current
            CompositionLocalProvider(LocalDispatch provides { action -> dispatch(close); dispatch(action) }) {
                SheetListRow(stringResource(Res.string.catalog_calibre), "openCalibre", lastRow = true)
            }
        }
        // Only a phone lists the open books here; a window that has grown past a phone's puts the list away.
        "open" -> LocalDispatch.current.let { dispatch -> LaunchedEffect(Unit) { dispatch(close) } }
        "source" -> Sheet(tr("Koleksiyon"), close, modifier) {
            val activeSource = state.s("lib.source", "all")
            SheetRows(listOf(
                Choice(stringResource(Res.string.lib_all_documents), "set:lib.source:all", activeSource == "all"),
                Choice(stringResource(Res.string.lib_rail_folders), "set:lib.source:folders", activeSource == "folders"),
                Choice(tr("Raflar"), "set:lib.source:shelves", activeSource == "shelves"),
                Choice(stringResource(Res.string.lib_source_favorites), "set:lib.source:favorites", activeSource == "favorites"),
                Choice(stringResource(Res.string.lib_filter_ellipsis), "sheet:filter"),
            ))
        }
        "home" -> Sheet(stringResource(Res.string.lib_home_more), close, modifier) {
            val covers = state.s("lib.view", "cover") == "cover"
            val rows = buildList {
                if (state.s("screen") == "library") {
                    add(tr("Sırala") to "sheet:sort")
                    add(tr("Filtrele") to "sheet:filter")
                    add(stringResource(if (covers) Res.string.lib_switch_to_list else Res.string.lib_switch_to_covers) to "view")
                    add(tr("Seç") to "select")
                    if (live) add(stringResource(Res.string.lib_refresh_catalog) to "catalog:refresh")
                }
                add(tr("İstatistik") to "go:stats")
                add(tr("Ayarlar") to "go:settings")
            }
            SheetRows(rows.map { (label, action) -> Choice(label, action) })
        }
        "sort" -> Sheet("Sırala", close, modifier) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sortLabels.forEach { (value, label) ->
                    T(label, "sort:$value", selected = value == state.s("lib.sort"))
                }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LibraryText(tr("Yön"), bold = true)
                Segment(
                    listOf(
                        Choice("Artan ↑", "set:lib.asc:true", state.b("lib.asc")),
                        Choice("Azalan ↓", "set:lib.asc:false", !state.b("lib.asc")),
                    ),
                    Modifier.weight(1f),
                )
            }
        }
        "filter" -> FilterSheet(state, itemCount, close, modifier)
        "authors" -> AuthorsSheet(state, modifier)
        "book" -> if (book != null) BookInfoSheet(book, state.color, close, modifier, live, state.notebookOfBook(book.id),
            openShelf = state.shelves.getOrNull(state.i("lib.shelf", -1))?.takeIf { it.catalogId != null && book.id in it.ids })
        "elsewhere" -> state.elsewhere.firstOrNull { it.id == state.i("lib.book") }?.let { away ->
            Sheet(away.t, close, modifier) {
                if (away.a.isNotBlank()) LibraryText(away.a)
                LibraryText("${stringResource(Res.string.lib_file_row, away.filename)} · ${away.fileSize()}", maxLines = 2)
                LibraryText(stringResource(Res.string.lib_elsewhere_body))
                T(stringResource(Res.string.lib_elsewhere_add), "catalog:openFile", icon = "plus", primary = true)
            }
        }
        // Made from a book's own sheet or a selection, the new shelf takes those books in at once.
        "newShelf", "newShelfWith" -> Sheet("Yeni raf", close, modifier.imePadding()) {
            var name by remember { mutableStateOf("") }
            val existing = remember(state.shelves) {
                state.shelves.mapTo(mutableSetOf()) { it.n.trim().lowercase() }
            }
            val clean = name.trim()
            val label = stringResource(Res.string.catalog_shelf_name)
            LibraryText(label)
            BasicTextField(
                name,
                { name = it.take(80) },
                Modifier.fillMaxWidth().plane(1.dp).padding(12.dp),
                textStyle = TextStyle(color = Ink, fontSize = 18.sp),
                cursorBrush = SolidColor(Ink),
                singleLine = true,
            )
            val used = clean.lowercase() in existing
            // A dimmed button with nothing said left the reader guessing what was wrong with the name.
            if (used) LibraryText(stringResource(Res.string.catalog_shelf_name_used))
            T(
                stringResource(Res.string.catalog_save),
                "catalog:$sheet:$clean",
                disabled = clean.isBlank() || used,
            )
        }
        "renameShelf" -> {
            val shelf = state.shelves.getOrNull(state.i("lib.shelf", -1))
            val catalogId = shelf?.catalogId
            if (shelf != null && catalogId != null) {
                Sheet(stringResource(Res.string.catalog_rename_shelf), close, modifier.imePadding()) {
                    var name by remember(catalogId, shelf.n) { mutableStateOf(shelf.n) }
                    val clean = name.trim()
                    val others = remember(state.shelves, catalogId) {
                        state.shelves.filter { it.catalogId != catalogId }.mapTo(mutableSetOf()) { it.n.trim().lowercase() }
                    }
                    val reason = when {
                        clean == shelf.n -> Res.string.catalog_shelf_name_same
                        clean.lowercase() in others -> Res.string.catalog_shelf_name_used
                        else -> null
                    }
                    LibraryText(stringResource(Res.string.catalog_shelf_name))
                    BasicTextField(
                        name,
                        { name = it.take(80) },
                        Modifier.fillMaxWidth().plane(1.dp).padding(12.dp),
                        textStyle = TextStyle(color = Ink, fontSize = 18.sp),
                        cursorBrush = SolidColor(Ink),
                        singleLine = true,
                    )
                    if (reason != null) LibraryText(stringResource(reason))
                    T(
                        stringResource(Res.string.catalog_save),
                        "catalog:renameShelf:$catalogId:$clean",
                        disabled = clean.isBlank() || reason != null,
                    )
                }
            }
        }
        "deleteShelf" -> {
            val shelf = state.shelves.getOrNull(state.i("lib.shelf", -1))
            val catalogId = shelf?.catalogId
            if (shelf != null && catalogId != null) {
                Sheet(stringResource(Res.string.catalog_delete_shelf), close, modifier) {
                    LibraryText(stringResource(Res.string.catalog_delete_shelf_confirm, shelf.n))
                    MirroredRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("Sil", "catalog:deleteShelf:$catalogId", icon = "trash")
                        T("Vazgeç", close)
                    }
                }
            }
        }
        "shelfpick" -> Sheet("Rafa ekle", close, modifier) {
            val chosen = if (state.b("lib.select")) state.ints("lib.sel") else listOfNotNull(book?.id)
            val before = remember { state.shelves.associate { it.catalogId to it.ids.toSet() } }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.shelves.forEach { shelf ->
                    T("${shelf.n} · ${shelf.ids.size}",
                        if (live) shelf.touched(chosen, before[shelf.catalogId].orEmpty())?.action.orEmpty() else "stub:“${shelf.n}” rafına eklendi",
                        selected = shelf.holds(chosen))
                }
                if (live) T("+ Yeni raf", "sheet:newShelfWith") else T("+ Yeni raf", "stub:Yeni raf: ad girişi alt kartta açılır")
            }
        }
        "del" -> {
            // A library that deletes must say so; one that only hides must not pretend it deletes.
            val deletes = state.catalog?.removeDeletesBook == true
            val count = if (state.b("lib.select")) state.ints("lib.sel").size else 1
            val title = when {
                deletes && count > 1 -> pluralStringResource(Res.plurals.lib_delete_books, count, count)
                deletes -> stringResource(Res.string.lib_delete_one, book?.t.orEmpty())
                count > 1 -> pluralStringResource(Res.plurals.lib_remove_books, count, count)
                else -> stringResource(Res.string.lib_remove_one, book?.t.orEmpty())
            }
            Sheet(title, close, modifier, showClose = !deletes) {
                if (!live) LibraryText(tr("Kitaplıktan kaldırmak dosyaya dokunmaz. Dosyayı silmek geri alınamaz ve klasörde yazma izni ister."))
                if (live) {
                    LibraryText(stringResource(if (deletes) Res.string.lib_delete_body else Res.string.lib_remove_body))
                }
                MirroredRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        !live -> {
                            T("Kitaplıktan kaldır", "stub:Kitap kitaplıktan kaldırıldı", icon = "books")
                            T("Dosyayı sil", "stub:Dosya silindi", icon = "trash")
                        }
                        deletes -> T("Sil", "catalog:delete", icon = "trash")
                        else -> T("Kitaplıktan kaldır", "catalog:hide", icon = "books")
                    }
                    T("Vazgeç", close)
                }
            }
        }
    }
}

/** The rows of a sheet's list, in two columns on a phone on its side, where the last ones stood out of sight. */
@Composable
private fun SheetRows(rows: List<Choice>) {
    val window = LocalWindowLayout.current
    val across = if (window.isShortWindow && window.showsSideBySide) 2 else 1
    rows.chunked(across).forEachIndexed { index, line ->
        val last = index == (rows.size - 1) / across
        if (across == 1) SheetListRow(line[0].label, line[0].action, line[0].selected, last)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            line.forEach { Box(Modifier.weight(1f)) { SheetListRow(it.label, it.action, it.selected, last) } }
            if (line.size < across) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SheetListRow(
    label: String,
    action: String,
    selected: Boolean = false,
    lastRow: Boolean = false,
) {
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .let { if (lastRow) it else it.bottomLine(1.dp) }
            .semantics {
                contentDescription = label
                if (selected) this.selected = true
            }
            .action(action),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        LibraryText(label, size = 15, bold = selected, color = Ink, maxLines = 1)
        LibraryText(if (selected) "✓" else "›", size = 14, bold = selected, color = if (selected) Ink else InkSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(state: UiState, itemCount: Int, close: String, modifier: Modifier) {
    val books = state.books + state.elsewhereShown
    val values = mapOf(
        "status" to statuses.keys.toList(),
        "fmt" to books.map { it.f }.distinct(),
        "tag" to books.flatMap { it.tags }.distinct(),
        "series" to books.map { it.series }.filter { it.isNotEmpty() }.distinct(),
        "author" to (books.map { it.a }.filter(String::isNotBlank).distinct().take(7) + state.strings("lib.f.author")).distinct(),
    )
    val statusLabels = statuses.mapValues { tr(it.value) }
    val activeSummary = filterGroups.keys.mapNotNull { group ->
        val selected = state.strings("lib.f.$group")
        if (selected.isEmpty()) null else selected.joinToString(" veya ") {
            if (group == "status") statusLabels.getValue(it) else it
        }
    }.joinToString(" · ")
    val collectionName = when (state.s("lib.source", "all")) {
        "folders" -> state.catalog?.folders?.firstOrNull { it.id == state.s("lib.dir") }?.name ?: stringResource(Res.string.lib_rail_folders)
        "shelves" -> state.shelves.getOrNull(state.i("lib.shelf", -1))?.n ?: tr("Raflar")
        "favorites" -> stringResource(Res.string.lib_source_favorites)
        else -> stringResource(Res.string.lib_all_documents)
    }
    // The last row stays under the filters while they scroll: "Temizle" and the count are what a
    // long list of tags pushed off the screen.
    Sheet(tr("Filtrele"), close, modifier, foot = {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T(stringResource(Res.string.lib_filter_make_default, collectionName), "tog:lib.pinned", selected = state.b("lib.pinned"), wrapLabel = true)
            if (state.elsewhere.isNotEmpty()) {
                T(stringResource(Res.string.lib_elsewhere_show), "tog:lib.elsewhereHidden", selected = !state.b("lib.elsewhereHidden"))
            }
            T("Temizle", "clearf")
            LibraryText(bookCount(itemCount), Modifier.padding(top = 12.dp), bold = true)
        }
    }) {
        if (activeSummary.isNotEmpty()) {
            LibraryText("$activeSummary · ${bookCount(itemCount)}", bold = true)
        }
        filterGroups.forEach { (group, label) ->
            val groupValues = values.getValue(group)
            if (groupValues.isEmpty()) return@forEach
            val active = state.strings("lib.f.$group")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LibraryText(tr(label), Modifier.width(60.dp).padding(top = 14.dp), bold = true)
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groupValues.forEach { value ->
                        T(
                            if (group == "status") statuses.getValue(value) else value,
                            "filt:$group:$value",
                            selected = value in active,
                        )
                    }
                    if (group == "author") T("Tüm yazarlar…", if (state.catalog != null) "sheet:authors" else "stub:Yazar listesi sayfalı seçicide açılır")
                }
            }
        }
    }
}

@Composable
private fun AuthorsSheet(state: UiState, modifier: Modifier) {
    var query by remember { mutableStateOf("") }
    val label = stringResource(Res.string.lib_find_author)
    val active = state.strings("lib.f.author")
    val authors = remember(state.books) {
        val collator = localizedNameComparator()
        state.books.map { it.a }.filter(String::isNotBlank).distinct().sortedWith(collator)
    }
    val matches = remember(query, authors) { authors.filter { it.contains(query.trim(), ignoreCase = true) } }
    Sheet(tr("Tüm yazarlar…"), "sheet:filter", modifier.imePadding()) {
        BasicTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth().plane(1.dp).padding(12.dp)
                .semantics { contentDescription = label },
            textStyle = TextStyle(color = Ink, fontSize = 17.sp),
            cursorBrush = SolidColor(Ink),
            singleLine = true,
            decorationBox = { field -> Box { if (query.isEmpty()) LibraryText(label); field() } },
        )
        if (matches.isEmpty()) LibraryText(stringResource(Res.string.lib_no_matching_authors))
        // Six rows stand in sight; the rest scroll under them.
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = AuthorRowPitch * 6), verticalArrangement = Arrangement.spacedBy(AuthorRowPitch - AuthorRowHeight)) {
            itemsIndexed(matches, key = { _, author -> author }) { index, author ->
                AuthorRow(author, chosen = author in active, last = index == matches.lastIndex)
            }
        }
    }
}

/** How tall an author's row is, and how far one row's upper edge is from the next one's. */
private val AuthorRowHeight = 49.dp
private val AuthorRowPitch = 53.dp

/** One author in the list of all of them: read from the left, a thin rule under it, and at its end the way on or the mark of a chosen one. */
@Composable
private fun AuthorRow(author: String, chosen: Boolean, last: Boolean) {
    val eInk = LocalEInk.current
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .height(AuthorRowHeight)
            .then(if (eInk) Modifier.eInkListRow(chosen, last) else Modifier.bottomLine(1.dp))
            .semantics {
                contentDescription = author
                if (chosen) selected = true
            }
            .action("filt:author:$author", role = Role.Button)
            // On e-ink a chosen row has a line down its near edge, and its name stands clear of it.
            .padding(start = if (eInk && chosen) 12.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LibraryText(author, Modifier.weight(1f), size = 15, bold = chosen, maxLines = 1)
        LibraryText(if (chosen) "✓" else "›", size = 14, bold = chosen, color = if (chosen) Ink else InkSecondary)
    }
}

@Composable
private fun BookInfoSheet(
    book: DemoBook, colored: Boolean, close: String, modifier: Modifier, live: Boolean, notebook: StudyNotebookView? = null,
    /** The shelf the library stands on, when the book is on it: it can come off it from here. */
    openShelf: DemoShelf? = null,
) {
    Sheet("", close, modifier) {
        MirroredRow(
            Modifier.fillMaxWidth().heightIn(min = 150.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            BookCover(book, colored, Modifier.size(coverSize(108.dp, 150.dp)), padding = 10.dp)
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LibraryText(book.t, Modifier.weight(1f), size = 21, bold = true, serif = true, maxLines = 4)
                    T("Kapat", close)
                }
                LibraryText(if (book.series.isEmpty()) book.a else "${book.a} · ${book.series} #${book.sn}")
                val metaParts = buildList {
                    add(book.f)
                    add(book.fileSize())
                    if (book.pages > 0) add(pluralStringResource(Res.plurals.lib_page_count, book.pages, book.pages))
                    if (book.tags.isNotEmpty()) add(book.tags.joinToString(", "))
                }
                LibraryText(metaParts.joinToString(" · "))
                LibraryText(
                    if (live) stringResource(Res.string.lib_file_row, book.filename)
                    else "/storage/emulated/0/Kitaplar/${book.dir}/${book.t}.${book.f.lowercase()}",
                    maxLines = 2,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).height(8.dp).progressTrack()) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(book.p / 100f).background(if (tabletLayout()) Accent else Ink))
                    }
                    LibraryText("${stringResource(Res.string.lib_percent, book.p)} · ${tr(statuses.getValue(book.status()))}", bold = true)
                }
            }
        }
        // The notebook kept with this book, in its own cover, a tap away from the book itself.
        if (live && notebook != null) {
            MirroredRow(
                Modifier.fillMaxWidth().topLine(1.dp).bottomLine(1.dp).testTag("book-notebook")
                    .action("noteOpen:${notebook.id}", role = Role.Button).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
                NotebookCoverArt("", cover.pattern, cover.color, Modifier.width(42.dp).height(56.dp).notebookCoverPlace(notebook.id))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LibraryText(stringResource(Res.string.lib_book_notebook), size = 13, color = Ink, maxLines = 1)
                    LibraryText(notebook.title, size = 17, bold = true, serif = true, maxLines = 1)
                }
                LibraryText("›", size = 18, color = Ink)
            }
        }
        // Each thing a book can have done to it has a sign of its own. Off the shelf it stands on first,
        // so it is the first thing offered while that shelf is open.
        val actions = listOfNotNull(
            openShelf?.let { InfoAction("close", tr("Bu raftan çıkar"), "catalog:offShelf:${it.catalogId}:${book.id}") },
        ) + if (live) listOf(
            InfoAction("books", "Aç", "open:${book.id}"),
            InfoAction("open", "Birlikte aç", "catalog:external:${book.id}"),
            InfoAction("shelf", "Rafa ekle", "sheet:shelfpick"),
            InfoAction("bookmark", stringResource(if (book.favorite) Res.string.catalog_remove_favorite else Res.string.catalog_favorite), "catalog:favorite:${book.id}"),
            InfoAction("done", if (book.p == 100) "Okunmadı yap" else "Bitti işaretle", "finish:${book.id}"),
            InfoAction("share", "Paylaş", "catalog:share:${book.id}"),
            InfoAction("device", "Yakına gönder", "catalog:nearby:${book.id}"),
            // The bin says where it goes, and the sheet it opens says the file stays.
            InfoAction("trash", "Kaldır", "sheet:del"),
        ) else listOf(
            InfoAction("books", "Aç", "open:${book.id}"),
            InfoAction("open", "Birlikte aç", "stub:Birlikte aç: yüklü okuyucular listelenir"),
            InfoAction("shelf", "Rafa ekle", "sheet:shelfpick"),
            InfoAction("move", "Taşı", "stub:Taşı: hedef klasör seçici açılır"),
            InfoAction("edit", "Yeniden adlandır", "stub:Yeniden adlandır: ad alanı alt kartta açılır"),
            InfoAction("done", if (book.p == 100) "Okunmadı yap" else "Bitti işaretle", "finish:${book.id}"),
            InfoAction("share", "Paylaş", "stub:Paylaş: Android paylaşım sayfası açılır"),
            InfoAction("trash", "Sil", "sheet:del"),
        )
        // On a phone four to a row broke the longer labels mid-word. Three go to a row there,
        // and when the longest word is still wider than its button every label is a little smaller.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val perRow = if (maxWidth < 420.dp) 3 else 4
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val density = androidx.compose.ui.platform.LocalDensity.current
            val words = actions.flatMap { tr(it.label).split(' ') }
            // A button's own padding and border take 22 dp of its width.
            val room = with(density) { ((maxWidth - 8.dp * (perRow - 1)) / perRow - 22.dp).toPx() }
            // What the measure says just fits is still now and then wrapped by a rounding.
            val slack = with(density) { 4.dp.toPx() }
            val style = androidx.compose.material3.LocalTextStyle.current.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            val size = remember(words, room) {
                (14 downTo 11).firstOrNull { size ->
                    words.all { measurer.measure(it, style.copy(fontSize = size.sp), maxLines = 1).size.width <= room - slack }
                } ?: 11
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.chunked(perRow).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { item -> B(item.icon, item.label, item.action, Modifier.weight(1f).fillMaxHeight(), boxed = true, labelSize = size) }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private data class InfoAction(val icon: String, val label: String, val action: String)
