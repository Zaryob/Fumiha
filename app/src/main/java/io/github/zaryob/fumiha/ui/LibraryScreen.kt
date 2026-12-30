package io.github.zaryob.fumiha.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zaryob.fumiha.LibraryViewModel
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.data.BookLayout
import io.github.zaryob.fumiha.data.LibraryMode
import io.github.zaryob.fumiha.data.matching

private enum class Destination(val label: String, val icon: BooxIcons) {
    LIBRARY("Library", BooxIcons.LIBRARY),
    SHELVES("Shelves", BooxIcons.SHELVES),
    RECENT("Recent", BooxIcons.CLOCK),
    FAVORITES("Favorites", BooxIcons.STAR),
}

@Composable
internal fun LibraryScreen(
    model: LibraryViewModel,
    openBook: (Book, String?, String?, Boolean) -> Unit,
    shareBook: (Book, String?, String?) -> Unit,
) {
    val library by model.library.collectAsStateWithLifecycle()
    val preferences by model.preferences.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) model.addFolder(uri)
    }
    val addFolder = { picker.launch(null) }

    var destination by rememberSaveable { mutableStateOf(Destination.LIBRARY) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf<BookFormat?>(null) }
    var shelfId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var selectedIds by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var dialog by remember { mutableStateOf<LibraryDialog?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current

    val shelf = library.shelves.firstOrNull { it.id == shelfId }
    val folder = library.folders.firstOrNull { it.source == sourceId && it.id == folderId }
    val directoryMode = !searching && destination == Destination.LIBRARY && preferences.mode == LibraryMode.DIRECTORY
    val shelfGrid = !searching && destination == Destination.SHELVES && shelf == null
    val visibleFolders = remember(library.folders, directoryMode, folder) {
        if (!directoryMode) emptyList() else library.folders.filter {
            if (folder == null) it.parent == null else it.source == folder.source && it.parent == folder.id
        }
    }
    val folderPath = remember(folder, library.folders) {
        if (folder == null) emptyList() else buildList {
            val scoped = library.folders.filter { it.source == folder.source }.associateBy { it.id }
            val visited = mutableSetOf(folder.id)
            var current = folder.parent
            while (current != null && visited.add(current)) {
                val ancestor = scoped[current] ?: break
                add(ancestor)
                current = ancestor.parent
            }
        }.asReversed()
    }
    val recent = remember(library.books) {
        library.books.filter { it.opened != null }.sortedByDescending(Book::opened)
    }
    val isRecent = !searching && destination == Destination.RECENT
    val sort = if (isRecent) preferences.recentSort else preferences.sort
    val books = remember(library.books, destination, searching, query, sort, directoryMode, folder, shelf, format) {
        val scope = when {
            searching -> library.books
            directoryMode -> library.books.filter { book ->
                folder != null && book.locations.any { it.source == folder.source && it.folder == folder.id }
            }
            destination == Destination.SHELVES -> if (shelf == null) emptyList() else library.books.filter { shelf.id in it.shelfIds }
            destination == Destination.RECENT -> library.books.filter { it.opened != null }
            destination == Destination.FAVORITES -> library.books.filter(Book::favorite)
            else -> library.books
        }
        scope.matching(if (searching) query else "", format, sort)
    }
    val selecting = selectedIds != null
    val selectedBooks = remember(books, selectedIds) {
        val ids = selectedIds?.toSet().orEmpty()
        if (ids.isEmpty()) emptySet() else books.mapNotNullTo(mutableSetOf()) { it.id.takeIf(ids::contains) }
    }
    fun selectBook(book: Book) {
        val next = ArrayList(selectedBooks)
        if (!next.remove(book.id)) next.add(book.id)
        selectedIds = next
    }
    fun resetPage() { page = 0 }
    fun closeSearch() {
        searching = false
        query = ""
        keyboard?.hide()
        resetPage()
    }
    fun goUp() {
        if (selecting) {
            selectedIds = null
            return
        }
        when {
            searching -> closeSearch()
            settings -> settings = false
            shelf != null -> shelfId = null
            directoryMode && folder != null -> {
                folderId = folder.parent
                if (folder.parent == null) sourceId = null
            }
            destination != Destination.LIBRARY -> destination = Destination.LIBRARY
        }
        resetPage()
    }
    fun navigate(to: Destination) {
        selectedIds = null
        closeSearch()
        settings = false
        destination = to
        shelfId = null
        folderId = null
        sourceId = null
        format = null
    }
    fun launch(book: Book, forceChooser: Boolean = false) {
        keyboard?.hide()
        openBook(
            book, folder?.source.takeIf { directoryMode }, folder?.id.takeIf { directoryMode },
            forceChooser || preferences.alwaysChooseReader,
        )
    }

    BackHandler(selecting || searching || settings || shelf != null || (directoryMode && folder != null) || destination != Destination.LIBRARY) {
        goUp()
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(BooxColors.Ink).statusBarsPadding()
            .background(BooxColors.Paper).systemBarsPadding().imePadding(),
    ) {
        val window = LocalWindowLayout.current
        val wide = if (window.isSpecified) window.isWideWidth else maxWidth >= 700.dp
        val margin = if (wide) BooxDimensions.PageMargin else BooxDimensions.CompactMargin
        val contentWidth = maxWidth.coerceAtMost(1120.dp)
        val effectiveWidth = contentWidth - margin * 2
        val coverColumns = ((effectiveWidth + BooxDimensions.GridGap) / 160.dp).toInt().coerceIn(2, 6)
        val columns = if (preferences.layout != BookLayout.COVERS && !shelfGrid) 1 else coverColumns
        val pageSize = if (columns == 1) 12 else columns * 3
        val total = if (shelfGrid) library.shelves.size else visibleFolders.size + books.size
        val pages = ((total + pageSize - 1) / pageSize).coerceAtLeast(1)
        val visiblePage = page.coerceIn(0, pages - 1)
        LaunchedEffect(visiblePage) { page = visiblePage }
        val offset = visiblePage * pageSize
        val pageFolders = visibleFolders.drop(offset).take(pageSize)
        val pageBooks = books.drop((offset - visibleFolders.size).coerceAtLeast(0)).take(pageSize - pageFolders.size)
        val lastOpened = recent.firstOrNull().takeIf {
            preferences.showRecent && !selecting && !searching && !directoryMode && destination == Destination.LIBRARY && format == null
        }
        val screenTitle = when {
            searching -> "Search"
            settings -> "Library settings"
            shelf != null -> shelf.name
            folder != null && directoryMode -> folder.name
            destination == Destination.LIBRARY -> if (directoryMode) "Folders" else "All books"
            destination == Destination.SHELVES -> "Bookshelves"
            destination == Destination.RECENT -> "Recently opened"
            else -> "Favorite books"
        }
        val showNavigation = !settings && !searching
        val browseActions: @Composable () -> Unit = {
            BooxComponents.IconButton(BooxIcons.SEARCH, "Search library") {
                selectedIds = null
                searching = true
                resetPage()
            }
            if (wide) {
                BooxComponents.Button("Settings", { selectedIds = null; settings = true }, icon = BooxIcons.SETTINGS, quiet = true)
            } else {
                BooxComponents.IconButton(BooxIcons.SETTINGS, "Library settings") { selectedIds = null; settings = true }
            }
        }

        Column(Modifier.widthIn(max = contentWidth).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = margin)) {
            if (wide && showNavigation) {
                TopNavigation(destination, ::navigate, browseActions)
            }
            if (showNavigation && directoryMode && folder != null) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BooxComponents.Button("All folders", {
                        selectedIds = null
                        sourceId = null
                        folderId = null
                        resetPage()
                    }, quiet = true)
                    folderPath.forEach { ancestor ->
                        Glyph(BooxIcons.RIGHT, Modifier.size(14.dp), BooxColors.SoftInk)
                        BooxComponents.Button(ancestor.name, {
                            selectedIds = null
                            folderId = ancestor.id
                            resetPage()
                        }, quiet = true)
                    }
                }
            }
            Header(
                title = screenTitle,
                compact = !wide || settings || searching,
                canGoBack = selecting || searching || settings || shelf != null || (directoryMode && folder != null),
                onBack = ::goUp,
                actions = {
                    if (!wide && showNavigation) browseActions()
                    if (showNavigation && !selecting && destination == Destination.LIBRARY && library.sources.isNotEmpty()) {
                        if (wide) {
                            BooxComponents.Button("Add folder", addFolder, icon = BooxIcons.PLUS, enabled = !busy, filled = true)
                        } else {
                            BooxComponents.IconButton(BooxIcons.PLUS, "Add folder", !busy, onClick = addFolder)
                        }
                    }
                },
            )
            if (message != null || busy) {
                Row(
                    Modifier.fillMaxWidth().background(BooxColors.Wash).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (busy) "Updating library…" else message.orEmpty(),
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                        style = BooxTypography.Body,
                    )
                    if (!busy) BooxComponents.IconButton(BooxIcons.CLOSE, "Dismiss message") { model.report(null) }
                }
            }

            if (settings) {
                SettingsScreen(library.sources, preferences, busy, model, addFolder, showDialog = { dialog = it })
            } else {
                if (searching && !selecting) SearchField(query) { query = it; resetPage() }
                if (selecting) {
                    SelectionControls(
                        count = selectedBooks.size,
                        onMove = { dialog = LibraryDialog.MoveBooks(selectedBooks) },
                        onHide = { dialog = LibraryDialog.HideBooks(selectedBooks) },
                        onDone = { selectedIds = null },
                    )
                } else if (shelfGrid) {
                    BooxComponents.Button("New bookshelf", { dialog = LibraryDialog.ShelfName() }, icon = BooxIcons.PLUS, filled = true)
                } else {
                    CatalogControls(
                        mode = preferences.mode.takeIf { destination == Destination.LIBRARY && !searching },
                        layout = preferences.layout,
                        format = format,
                        onMode = { mode ->
                            model.settings { it.copy(mode = mode) }
                            sourceId = null
                            folderId = null
                            resetPage()
                        },
                        onLayout = { layout -> model.settings { it.copy(layout = layout) }; resetPage() },
                        onFilter = { dialog = LibraryDialog.Filter },
                        onSort = { dialog = LibraryDialog.Sort },
                        onSelect = if (books.isEmpty()) null else {
                            { keyboard?.hide(); selectedIds = arrayListOf() }
                        },
                        onClearRecent = if (isRecent && recent.isNotEmpty()) {
                            { dialog = LibraryDialog.ClearHistory() }
                        } else null,
                        onShelfOptions = shelf?.takeUnless { searching }?.let { current ->
                            { dialog = LibraryDialog.ShelfMenu(current) }
                        },
                    )
                }
                key(destination, folder, shelfId, searching, visiblePage, columns, format, sort) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 10.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(BooxDimensions.GridGap),
                        verticalArrangement = Arrangement.spacedBy(if (columns == 1) 4.dp else 14.dp),
                    ) {
                        if (lastOpened != null && visiblePage == 0) {
                            item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
                                RecentBand(lastOpened, preferences.showCovers, model, { launch(lastOpened) }) {
                                    navigate(Destination.RECENT)
                                }
                            }
                        }
                        if (shelfGrid) {
                            items(library.shelves.drop(offset).take(pageSize), key = { "shelf/${it.id}" }) { item ->
                                ShelfTile(
                                    item, library.books.count { item.id in it.shelfIds },
                                    onOpen = { shelfId = item.id; resetPage() },
                                    onMenu = { dialog = LibraryDialog.ShelfMenu(item) },
                                )
                            }
                        } else {
                            items(
                                pageFolders, key = { "folder/${it.source}/${it.id}" },
                                span = { GridItemSpan(maxLineSpan) },
                            ) { item ->
                                FolderTile(item) {
                                    selectedIds = null
                                    sourceId = item.source
                                    folderId = item.id
                                    resetPage()
                                }
                            }
                            items(pageBooks, key = { "book/${it.id}" }) { book ->
                                BookCard(
                                    book, preferences, model,
                                    selected = (book.id in selectedBooks).takeIf { selecting },
                                    onOpen = { if (selecting) selectBook(book) else launch(book) },
                                    onMenu = {
                                        if (selecting) selectBook(book) else dialog = LibraryDialog.BookMenu(book.id)
                                    },
                                )
                            }
                        }
                        if (total == 0) {
                            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                val (heading, explanation) = when {
                                    searching -> "No results" to "Try another title, author, or filename."
                                    shelfGrid -> "No bookshelves" to "Create a bookshelf to organize your books."
                                    format != null -> "No ${format?.label} books" to "Change the format filter to see more books."
                                    shelf != null -> "This bookshelf is empty" to "Long‑press a book in Library to move it here."
                                    destination == Destination.RECENT -> "No recent books" to "Books appear here after you open them in a reader."
                                    destination == Destination.FAVORITES -> "No favorites" to "Star a book to add it to Favorites."
                                    library.sources.isEmpty() -> "Your library is empty" to "Choose a folder with PDF or EPUB files to begin."
                                    directoryMode && folder != null -> "This folder is empty" to "There are no supported books or subfolders here."
                                    else -> "No books found" to "Add a folder with PDF or EPUB files, or refresh in Library settings."
                                }
                                EmptyCatalog(
                                    heading, explanation, destination.icon,
                                    addFolder.takeIf { library.sources.isEmpty() && !searching && destination == Destination.LIBRARY && !busy },
                                )
                            }
                        }
                    }
                }
                CatalogFooter(
                    when {
                        shelfGrid -> "${library.shelves.size} ${if (library.shelves.size == 1) "shelf" else "shelves"}"
                        visibleFolders.isNotEmpty() -> "${visibleFolders.size} ${if (visibleFolders.size == 1) "folder" else "folders"} · ${bookCount(books.size)}"
                        else -> bookCount(books.size)
                    },
                    visiblePage, pages,
                    onPage = { page = it },
                )
            }
            if (!wide && showNavigation) BottomNavigation(destination, ::navigate)
        }
    }
    LibraryDialogs(
        dialog, library, model,
        selectedFormat = format,
        selectedSort = sort,
        setDialog = { dialog = it },
        onFormat = { format = it; resetPage() },
        onSort = { selected ->
            model.settings { if (isRecent) it.copy(recentSort = selected) else it.copy(sort = selected) }
            resetPage()
        },
        onOpen = { launch(it) },
        onOpenWith = { launch(it, forceChooser = true) },
        onShare = { book -> shareBook(book, folder?.source.takeIf { directoryMode }, folder?.id.takeIf { directoryMode }) },
        onDeleteShelf = { id -> if (shelfId == id) shelfId = null; resetPage() },
        onBookActionApplied = { selectedIds = null },
        isRecent = isRecent,
        showCovers = preferences.showCovers,
    )
}

@Composable
private fun TopNavigation(
    selected: Destination, onNavigate: (Destination) -> Unit, actions: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 62.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(28.dp).background(BooxColors.Ink, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                Glyph(BooxIcons.BOOK, Modifier.size(18.dp), BooxColors.White)
            }
            Text("Fumiha", style = BooxTypography.Heading, color = BooxColors.Ink)
        }
        Row(
            Modifier.weight(1f).padding(horizontal = 12.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Destination.entries.forEach { destination ->
                Option(destination.label, selected == destination, { onNavigate(destination) })
            }
        }
        actions()
    }
    HorizontalDivider(color = BooxColors.Rule)
}

@Composable
private fun BottomNavigation(selected: Destination, onNavigate: (Destination) -> Unit) {
    HorizontalDivider(color = BooxColors.Rule)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Destination.entries.forEach { destination ->
            val active = destination == selected
            val shape = RoundedCornerShape(8.dp)
            Column(
                Modifier.weight(1f).defaultMinSize(minHeight = 54.dp).clip(shape)
                    .background(if (active) BooxColors.Wash else BooxColors.Paper)
                    .semantics { this.selected = active }.clickable(role = Role.Tab) { onNavigate(destination) }
                    .padding(horizontal = 5.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Glyph(destination.icon, Modifier.size(19.dp))
                Text(destination.label, style = BooxTypography.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Header(title: String, compact: Boolean, canGoBack: Boolean, onBack: () -> Unit, actions: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = if (compact) 62.dp else 68.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canGoBack) BooxComponents.IconButton(BooxIcons.BACK, "Go back", onClick = onBack)
        Text(
            title,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() },
            style = if (compact) BooxTypography.Display.copy(fontSize = 31.sp, lineHeight = 38.sp) else BooxTypography.Display,
            color = BooxColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        label = { Text("Title, author, or filename") },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(focus),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        leadingIcon = { Glyph(BooxIcons.SEARCH) },
        trailingIcon = if (query.isEmpty()) null else {
            { BooxComponents.IconButton(BooxIcons.CLOSE, "Clear search") { onQuery("") } }
        },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun CatalogControls(
    mode: LibraryMode?, layout: BookLayout, format: BookFormat?,
    onMode: (LibraryMode) -> Unit, onLayout: (BookLayout) -> Unit,
    onFilter: () -> Unit, onSort: () -> Unit, onSelect: (() -> Unit)?, onClearRecent: (() -> Unit)?,
    onShelfOptions: (() -> Unit)?,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (mode != null) {
            Row(Modifier.background(BooxColors.Wash, RoundedCornerShape(8.dp))) {
                LibraryMode.entries.forEach { Option(it.label, mode == it, { onMode(it) }) }
            }
        }
        Row(Modifier.background(BooxColors.Wash, RoundedCornerShape(8.dp))) {
            BookLayout.entries.forEach { Option(it.label, layout == it, { onLayout(it) }) }
        }
        BooxComponents.Button(format?.label ?: "Format", onFilter, icon = BooxIcons.FILTER, quiet = format == null)
        BooxComponents.Button("Sort", onSort, icon = BooxIcons.SORT, quiet = true)
        if (onSelect != null) BooxComponents.Button("Select books", onSelect, icon = BooxIcons.CHECK, quiet = true)
        if (onClearRecent != null) BooxComponents.Button("Clear history", onClearRecent, icon = BooxIcons.REMOVE, quiet = true)
        if (onShelfOptions != null) {
            BooxComponents.IconButton(BooxIcons.MORE, "Bookshelf options", onClick = onShelfOptions)
        }
    }
}

@Composable
private fun SelectionControls(count: Int, onMove: () -> Unit, onHide: () -> Unit, onDone: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().background(BooxColors.Wash, RoundedCornerShape(10.dp)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.height(BooxDimensions.Touch).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text("$count selected", style = BooxTypography.Label, color = BooxColors.Ink)
        }
        BooxComponents.Button("Add to bookshelf", onMove, icon = BooxIcons.SHELVES, enabled = count > 0, filled = true)
        BooxComponents.Button("Remove", onHide, icon = BooxIcons.REMOVE, enabled = count > 0, quiet = true)
        BooxComponents.Button("Done", onDone, quiet = true)
    }
}

@Composable
internal fun Option(label: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val color = if (active) BooxColors.White else BooxColors.SoftInk
    Row(
        Modifier.defaultMinSize(minWidth = BooxDimensions.Touch, minHeight = BooxDimensions.Touch)
            .clip(shape)
            .then(if (active) Modifier.background(BooxColors.Pine) else Modifier)
            .semantics { selected = active }.clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Text(label, style = BooxTypography.Label, color = color)
    }
}

@Composable
private fun EmptyCatalog(heading: String, explanation: String, icon: BooxIcons, addFolder: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 52.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(62.dp).background(BooxColors.Wash, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Glyph(icon, Modifier.size(30.dp), BooxColors.Ink)
        }
        Text(heading, color = BooxColors.Ink, style = BooxTypography.Heading, textAlign = TextAlign.Center)
        Text(explanation, color = BooxColors.SoftInk, style = BooxTypography.Body, textAlign = TextAlign.Center)
        if (addFolder != null) {
            BooxComponents.Button("Add folder", addFolder, icon = BooxIcons.PLUS, filled = true)
        }
    }
}

@Composable
private fun CatalogFooter(count: String, page: Int, pages: Int, onPage: (Int) -> Unit) {
    HorizontalDivider(color = BooxColors.Rule)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(count, modifier = Modifier.weight(1f).padding(vertical = 6.dp), style = BooxTypography.Label, color = BooxColors.SoftInk)
        if (pages > 1) {
            BooxComponents.IconButton(BooxIcons.LEFT, "Previous page", page > 0) { onPage(page - 1) }
            Text("${page + 1} / $pages", style = BooxTypography.Label, color = BooxColors.Ink)
            BooxComponents.IconButton(BooxIcons.RIGHT, "Next page", page + 1 < pages) { onPage(page + 1) }
        }
    }
}

internal fun bookCount(count: Int): String = "$count ${if (count == 1) "book" else "books"}"
