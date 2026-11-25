package io.github.zaryob.fumiha.prototype.library

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Pager
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.tr
import java.text.Collator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun PrototypeLibrary(state: UiState, modifier: Modifier = Modifier) {
    when (state.s("screen")) {
        "search" -> SearchScreen(state, modifier)
        "stats" -> StatsScreen(state, modifier)
        "notes" -> NotesWorkspace(state, modifier)
        "settings" -> SettingsScreen(state, modifier)
        else -> LibraryHome(state, modifier)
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

private data class LibraryTile(val title: String, val count: Int?, val icon: String, val action: String)

private fun UiState.libraryTiles(items: List<DemoBook>): List<LibraryTile>? {
    val live = catalog
    return when {
    s("lib.source") == "folders" && live != null -> {
        val parent = s("lib.dir").ifEmpty { null }
        live.folders.filter { it.parent == parent }.map {
            LibraryTile(it.name, it.bookCount, "folder", "dir:${it.id}")
        }.takeIf { it.isNotEmpty() || parent == null }?.plus(
            if (parent == null) emptyList() else items.map { LibraryTile(it.t, null, "books", "book:${it.id}") },
        )
    }
    s("lib.source") == "folders" && s("lib.dir").isEmpty() ->
        books.groupBy { it.dir }.map { (dir, books) -> LibraryTile(dir, books.size, "folder", "dir:$dir") }
    s("lib.source") == "shelves" && i("lib.shelf", -1) < 0 ->
        shelves.mapIndexed { index, shelf -> LibraryTile(shelf.n, shelf.ids.size, "shelf", "shelf:$index") } +
            LibraryTile("Yeni raf", null, "plus", if (catalog == null) "stub:Yeni raf: ad girişi alt kartta açılır" else "sheet:newShelf")
    else -> null
    }
}

private data class LibraryDimensions(
    val columns: Int,
    val pad: Dp,
    val gap: Dp,
    val coverHeight: Dp,
    val recentHeight: Dp,
    val pageSize: Int,
)

private fun libraryDimensions(width: Dp, height: Dp, recent: Boolean, covers: Boolean, footerHeight: Dp): LibraryDimensions {
    val columns = when {
        width < 660.dp -> 3
        width < 800.dp -> 4
        width < 1100.dp -> 5
        else -> 6
    }
    val compact = height < 900.dp
    val pad = if (compact) 16.dp else 32.dp
    val gap = if (compact) 12.dp else 20.dp
    val strip = when {
        !recent -> 0.dp
        compact -> 80.dp
        else -> 128.dp
    }
    val bodyHeight = height - 64.dp - strip - footerHeight - 16.dp
    val cellWidth = (width - pad * 2 - gap * (columns - 1)) / columns
    var coverHeight = cellWidth / 0.72f
    var rows = floor((bodyHeight + gap) / (coverHeight + 54.dp + gap)).toInt()
    if (rows < 2) {
        rows = 2
        coverHeight = ((bodyHeight - gap) / 2 - 54.dp).coerceAtLeast(56.dp)
    }
    val pageSize = if (covers) rows * columns else floor(bodyHeight / 80.dp).toInt().coerceAtLeast(1)
    return LibraryDimensions(columns, pad, gap, coverHeight, strip, pageSize)
}

@Composable
private fun LibraryHome(state: UiState, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val source = state.s("lib.source", "all")
        val catalog = state.catalog
        val live = catalog != null
        val hasBooks = !live || state.books.isNotEmpty()
        val firstRun = catalog != null && !catalog.hasSources && !hasBooks
        val separatePager = live && maxWidth < 670.dp
        var measuredFooterHeight by remember { mutableIntStateOf(0) }
        val footerHeight = if (live && measuredFooterHeight > 0) with(LocalDensity.current) { measuredFooterHeight.toDp() } else 144.dp
        val folder = state.s("lib.dir")
        val shelf = state.shelves.getOrNull(state.i("lib.shelf", -1))
        val selection = state.b("lib.select")
        val covers = state.s("lib.view", "cover") == "cover"
        val selected = state.ints("lib.sel")
        val recent = state.recent
        val showRecent = source == "all" && !selection && recent.isNotEmpty()
        val dimensions = libraryDimensions(maxWidth, maxHeight, showRecent, covers, footerHeight)
        val items = remember(state) { state.filteredBooks() }
        val tiles = remember(state, items) { state.libraryTiles(items) }
        val pageCount = ceil((tiles?.size ?: items.size).toDouble() / dimensions.pageSize).toInt()
        val requestedPage = state.i("lib.page")
        val page = requestedPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        if (page != requestedPage) {
            val dispatch = LocalDispatch.current
            SideEffect { dispatch("set:lib.page:$page") }
        }
        val shown = items.drop(page * dimensions.pageSize).take(dimensions.pageSize)
        val title = when {
            folder.isNotEmpty() -> catalog?.folders?.firstOrNull { it.id == folder }?.name ?: folder
            shelf != null -> shelf.n
            source == "folders" -> "Klasörler"
            source == "shelves" -> "Raflar"
            source == "recent" -> "Son okunanlar"
            else -> "Kütüphane"
        }
        val sheet = state.s("sheet")
        val filters = filterGroups.flatMap { (group, label) ->
            state.strings("lib.f.$group").map { value -> Triple(group, label, value) }
        }
        val message = state.s("msg")
        val tally = when {
            message.isNotEmpty() -> tr(message)
            catalog?.loading == true -> stringResource(R.string.catalog_loading)
            firstRun -> ""
            state.b("scan") -> tr("Taranıyor · 132 / 500 dosya")
            tiles != null -> ""
            else -> bookCount(items.size)
        }
        Column(Modifier.fillMaxSize()) {
            val back = when {
                source == "recent" -> "set:lib.source:all"
                folder.isNotEmpty() || shelf != null -> "up"
                else -> null
            }
            LibraryHeader(title, back, tally) {
                Row(Modifier.weight(1f).clipToBounds(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEach { (group, label, value) ->
                        val valueLabel = if (group == "status") statuses.getValue(value) else value
                        Chip("${tr(label)}: ${tr(valueLabel)}", "sheet:filter", removeAction = "filt:$group:$value")
                    }
                }
            }
            if (showRecent) RecentStrip(recent, state.color, dimensions, catalog != null)
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                when {
                    firstRun -> Column(
                        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    ) {
                        LibraryText(stringResource(if (catalog?.loading == true) R.string.catalog_loading else R.string.catalog_empty),
                            Modifier.padding(horizontal = 24.dp), align = TextAlign.Center)
                        if (catalog?.loading == false) T(stringResource(R.string.catalog_add_folder), "catalog:import", icon = "folder")
                    }
                    tiles != null -> TileGrid(tiles.drop(page * dimensions.pageSize).take(dimensions.pageSize), dimensions)
                    items.isEmpty() -> LibraryEmpty("Bu filtrelerle eşleşen kitap yok.", bold = true, clear = true)
                    covers -> BookGrid(shown, selected, selection, state.color, dimensions)
                    else -> Column { shown.forEach { BookListRow(it, state.color, it.id in selected) } }
                }
            }
            Column(Modifier.onSizeChanged { if (live) measuredFooterHeight = it.height }) {
                if (!firstRun) LibraryBar(adaptive = live) {
                    if (selection) {
                        LibraryText(pluralStringResource(R.plurals.lib_selected_count, selected.size, selected.size), Modifier.padding(horizontal = 12.dp), size = 16, bold = true)
                        B("shelf", "Rafa ekle", "sheet:shelfpick", Modifier.weight(1f), disabled = selected.isEmpty())
                        if (catalog == null) B("move", "Taşı", "stub:Taşı: hedef klasör seçici açılır", Modifier.weight(1f), disabled = selected.isEmpty())
                        B("trash", "Sil", "sheet:del", Modifier.weight(1f), disabled = selected.isEmpty())
                        B("select", "Tümünü seç", "selall", Modifier.weight(1f))
                        B("close", "Vazgeç", "select", Modifier.weight(1f))
                    } else {
                        val sourceLabel = when (source) {
                            "folders" -> "Klasörler"
                            "shelves" -> "Raflar"
                            "recent" -> "Son okunanlar"
                            else -> "Tüm kitaplar"
                        }
                        val sort = tr(sortLabels[state.s("lib.sort")] ?: "Son okunan")
                        val filterLabel = if (filters.isEmpty()) tr("Filtre yok") else {
                            val count = pluralStringResource(R.plurals.lib_filter_count, filters.size, filters.size)
                            if (state.b("lib.pinned")) stringResource(R.string.lib_pinned_count, count) else count
                        }
                        val button = Modifier.weight(1f).heightIn(min = 70.dp)
                        B("books", "Kaynak", "sheet:source", button, io = true, selected = sheet == "source", sub = tr(sourceLabel))
                        if (hasBooks) {
                            if (live) B(if (covers) "list" else "grid", stringResource(if (covers) R.string.lib_switch_to_list else R.string.lib_switch_to_covers), "view", button)
                            else B(if (covers) "grid" else "list", "Görünüm", "view", button, io = true, sub = tr(if (covers) "Kapak" else "Liste"))
                            B("sort", "Sırala", "sheet:sort", button, io = true, selected = sheet == "sort", sub = "$sort ${if (state.b("lib.asc")) "↑" else "↓"}")
                            B("filter", "Filtrele", "sheet:filter", button, io = true, selected = sheet == "filter", sub = filterLabel)
                        }
                    }
                }
                LibraryBar(border = 1.dp, adaptive = live) {
                    val button = Modifier.weight(1f).heightIn(min = 70.dp)
                    if (hasBooks) {
                        B("search", "Ara", "go:search", button, io = true)
                        B("notes", stringResource(R.string.lib_notes_workspace), "go:notes", button, io = true)
                        B("select", "Seç", "select", button, io = !live, selected = selection, disabled = items.isEmpty())
                        B("stats", "İstatistik", "go:stats", button, io = !live)
                    } else {
                        B("notes", stringResource(R.string.lib_notes_workspace), "go:notes", button, io = true)
                    }
                    if (live && !firstRun) B("folder", stringResource(R.string.catalog_add_folder), "catalog:import", button)
                    B("settings", "Ayarlar", "go:settings", button, io = !firstRun)
                    if (!live || (pageCount > 1 && !separatePager)) Pager("lpage", page, pageCount)
                }
                if (separatePager && pageCount > 1) LibraryBar(border = 1.dp, adaptive = true) {
                    Spacer(Modifier.weight(1f))
                    Pager("lpage", page, pageCount)
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        LibrarySheet(state, items.size, Modifier.align(Alignment.BottomCenter).padding(bottom = footerHeight))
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
private fun RecentStrip(recent: List<DemoBook>, color: Boolean, dimensions: LibraryDimensions, live: Boolean) {
    val now = recent.first()
    MirroredRow(
        Modifier.fillMaxWidth().height(dimensions.recentHeight).background(Paper).bottomLine(1.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val coverHeight = dimensions.recentHeight - 25.dp
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(CardShape)
                .background(PaperLift)
                .border(1.dp, HairlineStrong, CardShape)
                .action("open:${now.id}")
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val coverInset = (maxWidth * 0.06f).coerceAtMost(coverHeight * 0.25f)
            val heroCoverHeight = (coverHeight - 16.dp).coerceAtLeast(48.dp)
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BookCover(now, color, Modifier.width(heroCoverHeight * 0.72f).height(heroCoverHeight), padding = coverInset)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LibraryText(tr("Okumaya devam et"), color = InkSecondary, bold = true)
                    LibraryText(now.t, size = 19, bold = true, serif = true, maxLines = 1, color = Ink)
                    LibraryText(
                        if (live) "${now.a} · ${bookProgress(now)}" else stringResource(R.string.lib_continue_meta, now.a, now.p),
                        maxLines = 2,
                        color = InkSecondary,
                    )
                    Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(ControlShape).background(PaperTint)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((now.p / 100f).coerceIn(0.02f, 1f)).background(Ink))
                    }
                }
            }
        }
        if (dimensions.recentHeight > 80.dp) {
            val height = coverHeight - 20.dp
            val density = LocalDensity.current
            val measure = rememberTextMeasurer()
            recent.drop(1).take(dimensions.columns - 1).forEach { book ->
                val measured = measure.measure(
                    book.t,
                    TextStyle(fontSize = 9.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false,
                )
                val width = with(density) { measured.size.width.toDp() + 8.dp }.coerceIn(48.dp, 160.dp)
                Column(
                    Modifier.fillMaxHeight().width(width).action("open:${book.id}")
                        .semantics { contentDescription = book.t },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BookCover(
                        book, color,
                        Modifier.requiredWidth(height * 0.72f).height(height),
                        tiny = true,
                        padding = width * 0.08f,
                    )
                    Spacer(Modifier.height(2.dp))
                    LibraryText(stringResource(R.string.lib_percent, book.p), bold = true)
                }
            }
        }
        B(
            "clock", "Son okunanlar", if (live) "set:lib.source:recent" else "stub:Son okunan 12 kitap sayfalı listede açılır",
            io = true, sub = bookCount(recent.size),
        )
    }
}

@Composable
private fun TileGrid(tiles: List<LibraryTile>, dimensions: LibraryDimensions) {
    val tileSize = dimensions.columns
    Column(
        Modifier.fillMaxWidth().padding(start = dimensions.pad, end = dimensions.pad, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(dimensions.gap),
    ) {
        tiles.chunked(tileSize).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimensions.gap)) {
                row.forEach { tile ->
                    BoxWithConstraints(Modifier.weight(1f)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .height(maxWidth / 1.3f)
                                .clip(CardShape)
                                .background(PaperLift)
                                .border(1.dp, HairlineStrong, CardShape)
                                .action(tile.action)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(tile.icon)
                            LibraryText(tr(tile.title), size = 15, bold = true, maxLines = 1)
                            tile.count?.let { LibraryText(bookCount(it), bold = true) }
                        }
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
        Modifier.fillMaxWidth().padding(start = dimensions.pad, end = dimensions.pad, top = 16.dp),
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
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.fillMaxWidth().height(dimensions.coverHeight), contentAlignment = Alignment.TopCenter) {
                            BookCover(
                                book, color,
                                Modifier.width(dimensions.coverHeight * 0.72f).fillMaxHeight().selectionOutline(isSelected),
                                padding = dimensions.coverHeight * 0.0576f,
                            )
                            if (selecting) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(32.dp)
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
                            Modifier.fillMaxWidth().height(54.dp).padding(top = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LibraryText(book.t, bold = true, maxLines = 1)
                            LibraryText("${book.f} · ${bookProgress(book)}", maxLines = 1)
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
    Color(0xFFEDE6D8), Color(0xFFD5E1E8), Color(0xFFD9E3D3),
    Color(0xFFEAD4CF), Color(0xFFDFD9E8), Color(0xFFEFE4C4),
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
        Image(image, contentDescription = null,
            modifier.clip(CoverShape).background(PaperLift).border(1.dp, HairlineStrong, CoverShape).clipToBounds(), contentScale = ContentScale.Fit)
        return
    }
    val inverted = !color && book.id % 3 == 1
    val paper = when {
        color -> coverColors[book.id % coverColors.size]
        inverted -> Ink
        else -> PaperLift
    }
    val ink = if (inverted) Paper else Ink
    Row(
        modifier
            .clip(CoverShape)
            .background(paper)
            .border(1.dp, if (inverted) Ink else HairlineStrong, CoverShape)
            .clipToBounds()
            .clearAndSetSemantics { },
    ) {
        if (!tiny) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(if (inverted) Paper.copy(alpha = 0.14f) else Ink.copy(alpha = 0.08f)))
        }
        Column(
            Modifier.fillMaxSize().padding(if (covers == null) padding + 2.dp else minOf(8.dp, padding)),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            LibraryText(book.t, size = if (tiny) 9 else 15, bold = true, serif = true, color = ink,
                maxLines = if (covers != null && tiny) 3 else Int.MAX_VALUE, overflow = if (covers == null) TextOverflow.Clip else TextOverflow.Ellipsis)
            if (!tiny) LibraryText(book.a, size = 11, bold = true, maxLines = 1, color = ink.copy(alpha = 0.78f))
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
