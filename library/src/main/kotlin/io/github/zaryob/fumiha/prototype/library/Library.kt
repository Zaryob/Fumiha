package io.github.zaryob.fumiha.prototype.library

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.CatalogFolder
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.Chip
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.LocalLabels
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Pager
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.tr
import java.text.Collator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun PrototypeLibrary(state: UiState, modifier: Modifier = Modifier) {
    FumihaRailShell(state, modifier) { contentMod ->
        when (state.s("screen")) {
            "search" -> SearchScreen(state, contentMod)
            "stats" -> StatsScreen(state, contentMod)
            "notes" -> NotesWorkspace(state, contentMod)
            "settings" -> SettingsScreen(state, contentMod)
            else -> LibraryHome(state, contentMod)
        }
    }
}

@Composable
private fun FumihaRailShell(
    state: UiState,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val screen = state.s("screen")
    val source = state.s("lib.source", "all")
    val recent = state.recent
    MirroredRow(modifier.fillMaxSize().background(Paper), verticalAlignment = Alignment.Top) {
        Column(
            Modifier
                .width(78.dp)
                .fillMaxHeight()
                .background(Paper)
                .padding(vertical = 20.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                "FUMIHA",
                style = TextStyle(
                    color = InkSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp,
                ),
            )
            Spacer(Modifier.height(2.dp))
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RailNavItem(
                    icon = "books",
                    label = stringResource(R.string.lib_rail_library),
                    action = "lib",
                    selected = screen == "library" && source == "all",
                )
                RailNavItem(
                    icon = "shelf",
                    label = "Raflar",
                    action = "set:lib.source:shelves",
                    selected = screen == "library" && source == "shelves",
                )
                RailNavItem(
                    icon = "folder",
                    label = stringResource(R.string.lib_rail_folders),
                    action = "set:lib.source:folders",
                    selected = screen == "library" && source == "folders",
                )
                RailNavItem(
                    icon = "notes",
                    label = stringResource(R.string.lib_rail_notes),
                    action = "go:notes",
                    selected = screen == "notes",
                )
                RailNavItem(
                    icon = "stats",
                    label = "İstatistik",
                    action = "go:stats",
                    selected = screen == "stats",
                )
                RailNavItem(
                    icon = "settings",
                    label = "Ayarlar",
                    action = "go:settings",
                    selected = screen == "settings",
                )
            }
            recent.firstOrNull()?.let { latest ->
                RailNavItem(
                    icon = "undo",
                    label = stringResource(R.string.lib_rail_last_book),
                    action = "open:${latest.id}",
                    selected = false,
                )
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Hairline))
        content(Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun RailNavItem(
    icon: String,
    label: String,
    action: String,
    selected: Boolean,
) {
    val display = tr(label)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(ControlShape)
            .semantics {
                contentDescription = display
                if (selected) this.selected = true
            }
            .action(action, role = Role.Button)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier
                .width(42.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) PaperTint else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, Modifier.size(19.dp), if (selected) Ink else InkSecondary)
        }
        BasicText(
            display,
            style = TextStyle(
                color = if (selected) Ink else InkSecondary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

data class CatalogCovers(val revision: Long, val load: suspend (Int) -> Bitmap?)
val LocalCatalogCovers = staticCompositionLocalOf<CatalogCovers?> { null }

internal val turkish = Locale.forLanguageTag("tr")
internal val statuses = linkedMapOf("new" to "Okunmamış", "reading" to "Okunuyor", "done" to "Bitti")
internal val sortLabels = linkedMapOf(
    "recent" to "Son okunan", "added" to "Eklenme tarihi", "title" to "Ad",
    "author" to "Yazar", "size" to "Dosya boyutu", "series" to "Seri sırası",
)
internal val filterGroups = linkedMapOf(
    "status" to "Durum", "fmt" to "Biçim", "tag" to "Etiket", "series" to "Seri", "author" to "Yazar",
)

internal fun DemoBook.status(): String = when (p) {
    0 -> "new"
    100 -> "done"
    else -> "reading"
}

internal fun UiState.filteredBooks(): List<DemoBook> {
    val collator = Collator.getInstance(turkish)
    val sort = s("lib.sort")
    val direction = if (b("lib.asc")) 1 else -1
    return libraryBooks().sortedWith { x, y ->
        val comparison = when (sort) {
            "recent" -> x.openedAt.compareTo(y.openedAt)
            "added" -> x.addedAt.compareTo(y.addedAt)
            "title" -> collator.compare(x.t, y.t)
            "author" -> collator.compare(x.a, y.a)
            "size" -> x.mb.compareTo(y.mb)
            "series" -> collator.compare(x.seriesKey(), y.seriesKey())
            else -> 0
        }
        comparison * direction
    }
}

private fun DemoBook.seriesKey(): String = series.ifEmpty { "\uFFFF" } + sn.toString().padStart(3, '0')

private data class LibraryTile(
    val title: String,
    val count: Int?,
    val icon: String,
    val action: String,
    val translate: Boolean = false,
)

private fun folderSubtreeIds(folders: List<CatalogFolder>, root: String): Set<String> {
    val result = linkedSetOf(root)
    val queue = ArrayDeque(listOf(root))
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        for (folder in folders) {
            if (folder.parent == current && result.add(folder.id)) {
                queue.addLast(folder.id)
            }
        }
    }
    return result
}

private fun UiState.folderBooks(folderId: String): Pair<List<CatalogFolder>, List<DemoBook>> {
    val live = catalog ?: return emptyList<CatalogFolder>() to filteredBooks()
    val subfolders = live.folders.filter { it.parent == folderId }
    val directBooks = filteredBooks()
    if (directBooks.isNotEmpty() || subfolders.isEmpty()) return subfolders to directBooks

    // When a directory only holds subfolders, surface all PDFs/EPUBs in its subtree directly
    // underneath the subfolder row so opening a PDF root directory immediately lists its PDFs.
    val subtree = folderSubtreeIds(live.folders, folderId)
    val formatFilter = strings("lib.f.fmt")
    val nestedBooks = books.filter { book ->
        book.folderIds.any(subtree::contains) &&
            (formatFilter.isEmpty() || book.f in formatFilter) &&
            (!b("lib.favorites") || book.favorite)
    }.let { list ->
        val collator = Collator.getInstance(turkish)
        val sort = s("lib.sort")
        val direction = if (b("lib.asc")) 1 else -1
        list.sortedWith { x, y ->
            val cmp = when (sort) {
                "recent" -> x.openedAt.compareTo(y.openedAt)
                "added" -> x.addedAt.compareTo(y.addedAt)
                "title" -> collator.compare(x.t, y.t)
                "author" -> collator.compare(x.a, y.a)
                "size" -> x.mb.compareTo(y.mb)
                "series" -> collator.compare(x.seriesKey(), y.seriesKey())
                else -> 0
            }
            cmp * direction
        }
    }
    return subfolders to nestedBooks
}

private fun UiState.libraryTiles(addFolderLabel: String): List<LibraryTile>? {
    val live = catalog
    return when {
        s("lib.source") == "folders" && live != null && s("lib.dir").isEmpty() ->
            live.folders.filter { it.parent == null }.map {
                LibraryTile(it.name, it.bookCount, "folder", "dir:${it.id}")
            } + LibraryTile(addFolderLabel, null, "plus", "catalog:import")
        s("lib.source") == "folders" && live == null && s("lib.dir").isEmpty() ->
            books.groupBy { it.dir }.map { (dir, books) -> LibraryTile(dir, books.size, "folder", "dir:$dir") }
        s("lib.source") == "shelves" && i("lib.shelf", -1) < 0 ->
            shelves.mapIndexed { index, shelf -> LibraryTile(shelf.n, shelf.ids.size, "shelf", "shelf:$index") } +
                LibraryTile("Yeni raf", null, "plus", if (catalog == null) "stub:Yeni raf: ad girişi alt kartta açılır" else "sheet:newShelf", translate = true)
        else -> null
    }
}

private data class LibraryDimensions(
    val columns: Int,
    val pad: Dp,
    val gap: Dp,
    val coverHeight: Dp,
    val pageSize: Int,
)

private fun libraryDimensions(width: Dp, height: Dp, hasHero: Boolean, covers: Boolean, footerHeight: Dp): LibraryDimensions {
    val columns = when {
        width < 520.dp -> 3
        width < 960.dp -> 4
        else -> 5
    }
    val compact = height < 820.dp
    val pad = if (compact) 18.dp else 28.dp
    val gap = if (compact) 14.dp else 20.dp
    val hero = if (hasHero) (if (compact) 96.dp else 116.dp) else 0.dp
    val topBar = 52.dp
    val bodyHeight = (height - topBar - hero - footerHeight - 20.dp).coerceAtLeast(220.dp)
    val cellWidth = (width - pad * 2 - gap * (columns - 1)).coerceAtLeast(100.dp) / columns
    var coverHeight = (cellWidth / 0.72f).coerceIn(124.dp, 224.dp)
    var rows = floor((bodyHeight + gap) / (coverHeight + 52.dp + gap)).toInt()
    if (rows < 2) {
        rows = 2
        coverHeight = ((bodyHeight - gap) / 2 - 52.dp).coerceAtLeast(108.dp)
    }
    val pageSize = if (covers) rows * columns else floor(bodyHeight / 76.dp).toInt().coerceAtLeast(1)
    return LibraryDimensions(columns, pad, gap, coverHeight, pageSize)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryHome(state: UiState, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(Paper)) {
        val viewportWidth = maxWidth
        val source = state.s("lib.source", "all")
        val catalog = state.catalog
        val live = catalog != null
        val hasBooks = !live || state.books.isNotEmpty()
        val firstRun = catalog != null && !catalog.hasSources && !hasBooks
        var measuredFooterHeight by remember { mutableIntStateOf(0) }
        val footerHeight = if (measuredFooterHeight > 0) with(LocalDensity.current) { measuredFooterHeight.toDp() } else 56.dp
        val folder = state.s("lib.dir")
        val shelf = state.shelves.getOrNull(state.i("lib.shelf", -1))
        val selection = state.b("lib.select")
        val covers = state.s("lib.view", "cover") == "cover"
        val selected = state.ints("lib.sel")
        val recent = state.recent
        val heroBook = recent.firstOrNull()
        val showHero = source == "all" && !selection && heroBook != null && !firstRun && folder.isEmpty() && shelf == null
        val dimensions = libraryDimensions(maxWidth, maxHeight, showHero, covers, footerHeight)
        val (folderSubfolders, folderEntries) = remember(state, source, folder) {
            if (source == "folders" && folder.isNotEmpty() && live) {
                state.folderBooks(folder)
            } else {
                emptyList<CatalogFolder>() to emptyList()
            }
        }
        val items = remember(state, folderEntries) {
            if (source == "folders" && folder.isNotEmpty() && live) folderEntries else state.filteredBooks()
        }
        val addFolderLabel = stringResource(R.string.catalog_add_folder)
        val tiles = remember(state, items, addFolderLabel) { state.libraryTiles(addFolderLabel) }
        val pageCount = ceil((tiles?.size ?: items.size).toDouble() / dimensions.pageSize).toInt()
        val requestedPage = state.i("lib.page")
        val page = requestedPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        if (page != requestedPage) {
            val dispatch = LocalDispatch.current
            SideEffect { dispatch("set:lib.page:$page") }
        }
        val shown = items.drop(page * dimensions.pageSize).take(dimensions.pageSize)
        val folderTitle = if (folder.isNotEmpty()) catalog?.folders?.firstOrNull { it.id == folder }?.name ?: folder else ""
        val activeTitle = when {
            folder.isNotEmpty() -> folderTitle
            shelf != null -> shelf.n
            source == "folders" -> "Klasörler"
            source == "shelves" -> "Raflar"
            source == "recent" -> "Son okunanlar"
            else -> ""
        }
        val sheet = state.s("sheet")
        val filters = filterGroups.flatMap { (group, label) ->
            state.strings("lib.f.$group").map { value -> Triple(group, label, value) }
        }
        val message = state.s("msg")
        val statusText = when {
            message.isNotEmpty() -> tr(message)
            catalog?.loading == true -> stringResource(R.string.catalog_loading)
            state.b("scan") -> tr("Taranıyor · 132 / 500 dosya")
            else -> ""
        }

        Column(Modifier.fillMaxSize()) {
            heroBook?.takeIf { showHero }?.let { current ->
                HeroContinueCard(
                    now = current,
                    activeNotebook = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }?.title,
                    color = state.color,
                    live = live,
                    pad = dimensions.pad,
                )
            }

            if (activeTitle.isNotEmpty() || selection || filters.isNotEmpty() || statusText.isNotEmpty()) {
                val backAction = when {
                    source == "recent" -> "set:lib.source:all"
                    folder.isNotEmpty() -> {
                        val parentFolder = catalog?.folders?.firstOrNull { it.id == folder }?.parent
                        if (parentFolder != null) "dir:$parentFolder" else "up"
                    }
                    shelf != null -> "up"
                    source != "all" -> "set:lib.source:all"
                    else -> null
                }
                MirroredRow(
                    Modifier.fillMaxWidth().padding(horizontal = dimensions.pad, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (backAction != null) ToolbarIconButton("back", "Geri", backAction)
                    if (activeTitle.isNotEmpty()) LibraryText(tr(activeTitle), size = 20, bold = true, serif = true, color = Ink)
                    if (live && shelf?.catalogId != null && folder.isEmpty()) {
                        ToolbarIconButton("edit", tr("Yeniden adlandır"), "sheet:renameShelf")
                        ToolbarIconButton("trash", tr("Sil"), "sheet:deleteShelf")
                    }
                    if (filters.isNotEmpty()) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            filters.forEach { (group, label, value) ->
                                val valueLabel = if (group == "status") statuses.getValue(value) else value
                                Chip("${tr(label)}: ${tr(valueLabel)}", "sheet:filter", removeAction = "filt:$group:$value")
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (statusText.isNotEmpty()) {
                        LibraryText(statusText, size = 13, color = InkSecondary, maxLines = 1)
                    }
                }
            }

            if (selection) {
                MirroredRow(
                    Modifier.fillMaxWidth().background(PaperLift).bottomLine(1.dp).padding(horizontal = dimensions.pad, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LibraryText(pluralStringResource(R.plurals.lib_selected_count, selected.size, selected.size), Modifier.weight(1f), size = 15, bold = true)
                    B("shelf", "Rafa ekle", "sheet:shelfpick", disabled = selected.isEmpty())
                    if (!live) B("move", "Taşı", "stub:Taşı: hedef klasör seçici açılır", disabled = selected.isEmpty())
                    B("trash", "Sil", "sheet:del", disabled = selected.isEmpty())
                    B("select", "Tümünü seç", "selall")
                    B("close", "Vazgeç", "select")
                }
            } else if (!firstRun) {
                FilterTabBar(
                    state = state,
                    covers = covers,
                    hasBooks = hasBooks,
                    live = live,
                    sheet = sheet,
                    pad = dimensions.pad,
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                when {
                    firstRun -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier
                                .widthIn(max = 480.dp)
                                .clip(CardShape)
                                .background(PaperLift)
                                .border(1.dp, Hairline, CardShape)
                                .padding(horizontal = 28.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon("books", Modifier.size(32.dp), InkSecondary)
                            LibraryText(
                                stringResource(if (catalog?.loading == true) R.string.catalog_loading else R.string.catalog_empty),
                                size = 18,
                                bold = true,
                                serif = true,
                                align = TextAlign.Center,
                            )
                            if (catalog?.loading == false) {
                                LibraryText(stringResource(R.string.catalog_supported_formats), size = 13, align = TextAlign.Center)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    T(stringResource(R.string.catalog_add_folder), "catalog:import", icon = "folder", selected = true)
                                    T(stringResource(R.string.catalog_choose_book_file), "catalog:openFile")
                                }
                                T(stringResource(R.string.catalog_calibre), "openCalibre")
                            }
                        }
                    }
                    tiles != null -> TileGrid(tiles.drop(page * dimensions.pageSize).take(dimensions.pageSize), dimensions)
                    folderSubfolders.isNotEmpty() || items.isNotEmpty() -> Column(Modifier.fillMaxSize()) {
                        if (folderSubfolders.isNotEmpty()) {
                            FlowRow(
                                Modifier.fillMaxWidth().padding(horizontal = dimensions.pad, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                folderSubfolders.forEach { child ->
                                    Row(
                                        Modifier
                                            .clip(CardShape)
                                            .background(PaperLift)
                                            .border(1.dp, HairlineStrong, CardShape)
                                            .action("dir:${child.id}")
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon("folder", Modifier.size(16.dp), InkSecondary)
                                        LibraryText(child.name, size = 13, bold = true, maxLines = 1)
                                        LibraryText(bookCount(child.bookCount), size = 12, color = InkSecondary)
                                    }
                                }
                            }
                        }
                        if (items.isEmpty()) {
                            LibraryEmpty("Bu klasörde gösterilecek dosya yok.", bold = true, clear = filters.isNotEmpty())
                        } else if (covers) {
                            BookGrid(shown, selected, selection, state.color, dimensions)
                        } else {
                            Column(Modifier.padding(horizontal = 8.dp)) {
                                shown.forEach { BookListRow(it, state.color, it.id in selected) }
                            }
                        }
                    }
                    else -> LibraryEmpty("Bu filtrelerle eşleşen kitap yok.", bold = true, clear = filters.isNotEmpty())
                }
            }

            if (!firstRun && !selection) {
                val thumbActions: @Composable () -> Unit = {
                    MirroredRow(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        B("books", "Kaynak", "sheet:source", selected = sheet == "source")
                        B("sort", "Sırala", "sheet:sort", selected = sheet == "sort")
                        B("filter", "Filtrele", "sheet:filter", selected = sheet == "filter")
                        B(
                            if (covers) "list" else "grid",
                            if (live) stringResource(if (covers) R.string.lib_switch_to_list else R.string.lib_switch_to_covers) else "Görünüm",
                            "view",
                        )
                        B("select", "Seç", "select", selected = state.b("lib.select"))
                    }
                }
                Column(Modifier.fillMaxWidth().onSizeChanged { measuredFooterHeight = it.height }) {
                    if (viewportWidth >= 680.dp) {
                        LibraryBar(adaptive = true) {
                            thumbActions()
                            Spacer(Modifier.weight(1f))
                            if (tiles == null) LibraryText(bookCount(items.size), size = 13, color = InkSecondary)
                            if (!live || pageCount > 1) Pager("lpage", page, pageCount)
                        }
                    } else {
                        LibraryBar(adaptive = true) {
                            if (tiles == null) LibraryText(bookCount(items.size), size = 13, color = InkSecondary)
                            Spacer(Modifier.weight(1f))
                            if (!live || pageCount > 1) Pager("lpage", page, pageCount)
                        }
                        LibraryBar(border = 0.dp, adaptive = true) {
                            thumbActions()
                        }
                    }
                }
            }
        }
        LibrarySheet(state, items.size, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
    }
}

@Composable
private fun HeroContinueCard(
    now: DemoBook,
    activeNotebook: String?,
    color: Boolean,
    live: Boolean,
    pad: Dp,
) {
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .background(Paper)
            .bottomLine(1.dp)
            .action("open:${now.id}")
            .padding(horizontal = pad, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        BookCover(now, color, Modifier.width(60.dp).height(88.dp), tiny = true, padding = 6.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val eyebrow = buildString {
                append(tr("Okumaya devam et").uppercase(turkish))
                if (!activeNotebook.isNullOrBlank()) {
                    append(" · ")
                    append(activeNotebook.uppercase(turkish))
                }
            }
            LibraryText(eyebrow, size = 11, bold = true, color = InkSecondary, maxLines = 1)
            LibraryText(now.t, size = 22, bold = true, serif = true, maxLines = 1, color = Ink)
            LibraryText(
                if (live) "${now.a.ifBlank { now.f }} · ${bookProgress(now)}" else stringResource(R.string.lib_continue_meta, now.a, now.p),
                size = 13,
                color = InkSecondary,
                maxLines = 1,
            )
            MirroredRow(Modifier.fillMaxWidth(0.72f).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(2.dp).clip(ControlShape).background(Hairline)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((now.p / 100f).coerceIn(0.03f, 1f)).background(Ink))
                }
                LibraryText(stringResource(R.string.lib_percent, now.p), size = 12, color = InkSecondary)
            }
        }
        Column(
            Modifier
                .widthIn(min = 48.dp)
                .heightIn(min = 48.dp)
                .action("open:${now.id}")
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            LibraryText(stringResource(R.string.lib_hero_resume), size = 14, bold = true, color = Ink)
            Box(Modifier.width(96.dp).height(1.dp).background(Ink))
        }
    }
}

@Composable
private fun FilterTabBar(
    state: UiState,
    covers: Boolean,
    hasBooks: Boolean,
    live: Boolean,
    sheet: String,
    pad: Dp,
) {
    val fmtFilter = state.strings("lib.f.fmt")
    val isAll = fmtFilter.isEmpty()
    val isEpub = fmtFilter == listOf("EPUB")
    val isPdf = fmtFilter == listOf("PDF")

    MirroredRow(
        Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            CollectionTab(stringResource(R.string.lib_tab_all), isAll, "clearf")
            CollectionTab(stringResource(R.string.lib_tab_books), isEpub, "tabFmt:EPUB")
            CollectionTab(stringResource(R.string.lib_tab_papers), isPdf, "tabFmt:PDF")
        }
        MirroredRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (hasBooks) {
                ToolbarIconButton("search", "Ara", "go:search")
            }
            if (live) {
                ToolbarIconButton("refresh", stringResource(R.string.lib_refresh_catalog), "catalog:refresh")
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: String,
    label: String,
    action: String,
    selected: Boolean = false,
) {
    val display = tr(label)
    val showText = LocalLabels.current
    Row(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) PaperTint else Color.Transparent)
            .semantics {
                contentDescription = display
                if (selected) this.selected = true
            }
            .action(action, role = Role.Button)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, Modifier.size(19.dp), if (selected) Ink else InkSecondary)
        if (showText) {
            LibraryText(display, size = 13, bold = selected, color = if (selected) Ink else InkSecondary)
        }
    }
}

@Composable
private fun CollectionTab(label: String, selected: Boolean, action: String) {
    Column(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .action(action)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .semantics { if (selected) this.selected = true },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LibraryText(label, size = 15, bold = selected, color = if (selected) Ink else InkSecondary)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(if (selected) 36.dp else 0.dp)
                .height(2.dp)
                .background(if (selected) Ink else Color.Transparent),
        )
    }
}

@Composable
internal fun LibraryHeader(
    title: String,
    backAction: String? = "back",
    meta: String = "",
    middle: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Spacer(Modifier.weight(1f))
    },
) {
    MirroredRow(
        Modifier.fillMaxWidth().height(64.dp).background(Paper).bottomLine(1.dp).padding(start = 20.dp, end = 20.dp, bottom = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (backAction != null) B("back", "Geri", backAction, io = true)
        LibraryText(tr(title), size = 25, bold = true, serif = true, maxLines = 1, color = Ink)
        middle()
        if (meta.isNotEmpty()) LibraryText(meta, maxLines = 1, color = InkSecondary)
    }
}

@Composable
internal fun LibraryBar(
    border: Dp = 1.dp,
    adaptive: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    MirroredRow(
        Modifier.fillMaxWidth().then(if (adaptive) Modifier.heightIn(min = 72.dp) else Modifier.height(72.dp))
            .background(PaperLift).topLine(border).padding(start = 8.dp, end = 8.dp, top = border),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun TileGrid(tiles: List<LibraryTile>, dimensions: LibraryDimensions) {
    val tileSize = dimensions.columns
    Column(
        Modifier.fillMaxWidth().padding(start = dimensions.pad, end = dimensions.pad, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(dimensions.gap),
    ) {
        tiles.chunked(tileSize).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimensions.gap)) {
                row.forEach { tile ->
                    Column(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1.35f)
                            .clip(CardShape)
                            .background(PaperLift)
                            .border(1.dp, HairlineStrong, CardShape)
                            .action(tile.action)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(tile.icon)
                        LibraryText(if (tile.translate) tr(tile.title) else tile.title, size = 15, bold = true, maxLines = 1)
                        tile.count?.let { LibraryText(bookCount(it), color = InkSecondary) }
                    }
                }
                repeat(tileSize - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BookGrid(
    books: List<DemoBook>,
    selected: List<Int>,
    selecting: Boolean,
    color: Boolean,
    dimensions: LibraryDimensions,
) {
    val dispatch = LocalDispatch.current
    Column(
        Modifier.fillMaxWidth().padding(start = dimensions.pad, end = dimensions.pad, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(dimensions.gap),
    ) {
        books.chunked(dimensions.columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimensions.gap)) {
                row.forEach { book ->
                    val isSelected = book.id in selected
                    Column(
                        Modifier.weight(1f).combinedClickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                            onLongClick = { dispatch("info:${book.id}") },
                            onClick = { dispatch("book:${book.id}") },
                        ).semantics { if (selecting) this.selected = isSelected },
                    ) {
                        Box(Modifier.fillMaxWidth().height(dimensions.coverHeight), contentAlignment = Alignment.TopCenter) {
                            BookCover(
                                book, color,
                                Modifier.width(dimensions.coverHeight * 0.72f).fillMaxHeight().selectionOutline(isSelected),
                                padding = dimensions.coverHeight * 0.052f,
                            )
                            if (selecting) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) Ink else PaperLift)
                                        .border(1.dp, Ink, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) Icon("done", color = Paper)
                                }
                            }
                        }
                        Column(
                            Modifier.fillMaxWidth().height(52.dp).padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            LibraryText(book.t, Modifier.fillMaxWidth(), size = 14, bold = true, maxLines = 1, color = Ink)
                            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                LibraryText(book.a.ifEmpty { book.f }, Modifier.weight(1f), size = 13, color = InkSecondary, maxLines = 1)
                                LibraryText(bookProgress(book), size = 13, color = InkSecondary)
                            }
                            Box(Modifier.fillMaxWidth().height(2.dp).background(Hairline)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth((book.p / 100f).coerceAtLeast(0.02f)).background(InkSecondary))
                            }
                        }
                    }
                }
                repeat(dimensions.columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun BookListRow(book: DemoBook, color: Boolean, selected: Boolean = false, search: Boolean = false) {
    val dispatch = LocalDispatch.current
    val ink = if (selected) Paper else Ink
    val touch = Modifier.combinedClickable(
        interactionSource = null,
        indication = null,
        role = Role.Button,
        onLongClick = if (search) null else { { dispatch("info:${book.id}") } },
        onClick = { dispatch(if (search) "open:${book.id}" else "book:${book.id}") },
    ).semantics { if (selected) this.selected = true }
    MirroredRow(
        Modifier.fillMaxWidth().height(80.dp).background(if (selected) Ink else Paper)
            .bottomLine(1.dp).then(touch).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BookCover(book, color, Modifier.height(64.dp).width(46.dp), tiny = true, padding = 4.dp)
        Column(Modifier.weight(1f)) {
            LibraryText(book.t, size = 17, bold = true, serif = true, maxLines = 1, color = ink)
            val author = if (search || book.series.isEmpty()) book.a else "${book.a} · ${book.series} ${book.sn}"
            LibraryText(author, maxLines = 1, color = ink)
        }
        if (search) {
            LibraryText("${book.f} · ${stringResource(R.string.lib_percent, book.p)}", color = ink)
        } else {
            Column(horizontalAlignment = Alignment.End) {
                LibraryText("${book.f} · ${book.fileSize()}", color = ink)
                val last = if (book.last < 999) pluralStringResource(R.plurals.lib_days_ago, book.last, book.last) else tr("açılmadı")
                LibraryText("${bookProgress(book)} · $last", color = ink)
            }
        }
    }
}

private val coverColors = listOf(
    Color(0xFFE7DFD1), Color(0xFFCED7DF), Color(0xFFCEDBD0),
    Color(0xFFE0CFC9), Color(0xFFDAD5DF), Color(0xFFE4DEC3),
)

private val monoCoverTones = listOf(
    PaperLift,
    PaperTint,
    Color(0xFFE6E1D6),
)

private val CoverShape = RoundedCornerShape(6.dp)

@Composable
internal fun BookCover(book: DemoBook, color: Boolean, modifier: Modifier = Modifier, tiny: Boolean = false, padding: Dp = 8.dp) {
    val covers = LocalCatalogCovers.current
    val bitmap = if (covers == null) null else key(book.id) {
        val cover by produceState<Bitmap?>(null, covers.revision, book.filename) { value = covers.load(book.id) }
        cover
    }
    bitmap?.let { cover ->
        val image = remember(cover) { cover.asImageBitmap() }
        Box(
            modifier
                .clip(CoverShape)
                .background(PaperLift)
                .border(0.5.dp, Hairline, CoverShape)
                .clipToBounds()
                .clearAndSetSemantics { },
        ) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (!tiny) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PaperLift.copy(alpha = 0.88f))
                        .border(0.5.dp, Hairline, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    LibraryText(book.f, size = 10, bold = true, color = InkSecondary)
                }
            }
        }
        return
    }
    val paper = if (color) coverColors[book.id % coverColors.size] else monoCoverTones[book.id % monoCoverTones.size]
    val ink = Ink
    Box(
        modifier
            .clip(CoverShape)
            .background(paper)
            .border(0.5.dp, Hairline, CoverShape)
            .clipToBounds()
            .clearAndSetSemantics { },
    ) {
        // Subtle physical book spine fold on left edge.
        if (!tiny) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(Ink.copy(alpha = 0.08f)))
        }
        // Geometric e-ink editorial motif matching 01-kutuphane concept covers.
        if (!tiny) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 1.2.dp.toPx()
                val motifColor = Ink.copy(alpha = 0.24f)
                val w = size.width
                val h = size.height
                when (book.id % 6) {
                    0 -> {
                        val y1 = h * 0.77f
                        val y2 = h * 0.85f
                        drawPath(Path().apply {
                            moveTo(w * 0.08f, y1)
                            quadraticTo(w * 0.35f, y1 - h * 0.04f, w * 0.62f, y1)
                            quadraticTo(w * 0.80f, y1 + h * 0.03f, w * 0.94f, y1 - h * 0.01f)
                        }, motifColor, style = Stroke(stroke))
                        drawPath(Path().apply {
                            moveTo(w * 0.08f, y2)
                            quadraticTo(w * 0.35f, y2 - h * 0.03f, w * 0.62f, y2)
                            quadraticTo(w * 0.80f, y2 + h * 0.03f, w * 0.94f, y2)
                        }, motifColor, style = Stroke(stroke))
                        drawCircle(motifColor, radius = w * 0.07f, center = Offset(w * 0.74f, h * 0.69f), style = Stroke(stroke))
                    }
                    1 -> {
                        drawRect(motifColor, Offset(w * 0.14f, h * 0.64f), Size(w * 0.72f, h * 0.25f), style = Stroke(stroke * 0.8f))
                        drawCircle(motifColor, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.765f), style = Stroke(stroke))
                        drawLine(motifColor, Offset(w * 0.5f, h * 0.675f), Offset(w * 0.5f, h * 0.855f), strokeWidth = stroke)
                    }
                    2 -> {
                        drawOval(motifColor, Offset(w * 0.22f, h * 0.68f), Size(w * 0.56f, h * 0.17f), style = Stroke(stroke))
                        drawCircle(motifColor, radius = 3.dp.toPx(), center = Offset(w * 0.5f, h * 0.765f))
                        drawCircle(motifColor, radius = 2.dp.toPx(), center = Offset(w * 0.71f, h * 0.70f))
                    }
                    3 -> {
                        drawLine(motifColor, Offset(w * 0.5f, h * 0.88f), Offset(w * 0.5f, h * 0.69f), strokeWidth = stroke)
                        drawLine(motifColor, Offset(w * 0.5f, h * 0.78f), Offset(w * 0.34f, h * 0.68f), strokeWidth = stroke)
                        drawLine(motifColor, Offset(w * 0.5f, h * 0.78f), Offset(w * 0.66f, h * 0.68f), strokeWidth = stroke)
                        drawOval(motifColor, Offset(w * 0.27f, h * 0.64f), Size(w * 0.12f, h * 0.045f), style = Stroke(stroke))
                        drawOval(motifColor, Offset(w * 0.61f, h * 0.64f), Size(w * 0.12f, h * 0.045f), style = Stroke(stroke))
                    }
                    4 -> {
                        val boxW = w * 0.14f
                        val startX = w * 0.22f
                        val y = h * 0.72f
                        repeat(4) { i ->
                            drawRect(motifColor, Offset(startX + i * boxW, y), Size(boxW, boxW), style = Stroke(stroke))
                        }
                        drawLine(motifColor, Offset(w * 0.64f, y - 10.dp.toPx()), Offset(w * 0.64f, y - 2.dp.toPx()), strokeWidth = stroke)
                    }
                    else -> {
                        drawPath(Path().apply {
                            moveTo(w * 0.2f, h * 0.71f)
                            quadraticTo(w * 0.5f, h * 0.82f, w * 0.8f, h * 0.71f)
                        }, motifColor, style = Stroke(stroke))
                        drawCircle(motifColor, radius = w * 0.065f, center = Offset(w * 0.5f, h * 0.69f))
                    }
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (tiny) 1f else 0.58f)
                .clipToBounds()
                .padding(start = if (!tiny) padding + 4.dp else padding, end = padding, top = padding, bottom = if (tiny) padding else 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!tiny) {
                LibraryText(book.f, Modifier.fillMaxWidth(), size = 10, bold = true, color = ink.copy(alpha = 0.65f), maxLines = 1)
            }
            LibraryText(
                book.t,
                Modifier.fillMaxWidth(),
                size = if (tiny) 9 else 14,
                bold = true,
                serif = true,
                color = ink,
                maxLines = if (tiny) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!tiny) {
                LibraryText(book.a, Modifier.fillMaxWidth(), size = 11, bold = false, maxLines = 1, color = ink.copy(alpha = 0.72f))
            }
        }
    }
}

@Composable
internal fun LibraryEmpty(message: String, bold: Boolean = false, clear: Boolean = false) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LibraryText(tr(message), size = 17, bold = bold, align = TextAlign.Center)
        if (clear) T("Filtreleri temizle", "clearf")
    }
}

@Composable
internal fun LibraryText(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 14,
    bold: Boolean = false,
    serif: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
    color: Color = Ink,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text,
        modifier,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            fontFamily = if (serif) FontFamily.Serif else FontFamily.SansSerif,
            lineHeight = (size * if (serif) 1.2 else 1.3).sp,
            textAlign = align,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
        maxLines = maxLines,
        overflow = overflow,
    )
}

internal fun Modifier.topLine(width: Dp): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRect(HairlineStrong, size = Size(size.width, stroke))
}

internal fun Modifier.bottomLine(width: Dp): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRect(Hairline, topLeft = Offset(0f, size.height - stroke), size = Size(size.width, stroke))
}

private fun Modifier.selectionOutline(selected: Boolean): Modifier = if (!selected) this else drawBehind {
    val offset = 3.dp.toPx()
    drawRect(
        Ink,
        topLeft = Offset(-offset, -offset),
        size = Size(size.width + 2 * offset, size.height + 2 * offset),
        style = Stroke(offset),
    )
}

@Composable
internal fun bookCount(count: Int): String = pluralStringResource(R.plurals.lib_book_count, count, count)

@Composable
private fun bookProgress(book: DemoBook): String = when (book.p) {
    0 -> tr("Yeni")
    100 -> tr("Bitti")
    else -> stringResource(R.string.lib_percent, book.p)
}

internal fun DemoBook.fileSize(): String = String.format(Locale.ROOT, "%.1f MB", mb)
