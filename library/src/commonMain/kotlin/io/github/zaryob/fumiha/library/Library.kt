package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.pictureFilter
import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.library.resources.*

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.zaryob.fumiha.core.ui.prototypeBodyTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.github.zaryob.fumiha.state.BOOK_FINISHED
import io.github.zaryob.fumiha.state.continueMinutesLeft
import io.github.zaryob.fumiha.state.openBooks
import io.github.zaryob.fumiha.state.CatalogFolder
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.shelfUndo
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.Chip
import io.github.zaryob.fumiha.core.ui.Accent
import androidx.compose.runtime.CompositionLocalProvider
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothCoal
import io.github.zaryob.fumiha.core.ui.ClothEdge
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.notebookMarkCloth
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.chosenLine
import io.github.zaryob.fumiha.core.ui.coverDepth
import io.github.zaryob.fumiha.core.ui.learnBookCloth
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.touchSize
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalLabels
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Pager
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.formatOneDecimal
import io.github.zaryob.fumiha.core.ui.localizedNameComparator
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.uppercaseLocalized
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookAreaColour
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.removedNotebook
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.MessageTimeout
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.notebookCoverPlace
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.rotate
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.EInkCellLine
import io.github.zaryob.fumiha.core.ui.EInkFrameLine
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The cloth that marks what is chosen in the library: that of the book being read, and on the
 * screens of the notebooks that of the notebook opened last, where it has a colour.
 */
fun libraryCloth(state: UiState): Cloth? =
    state.notebookAreaColour()?.takeIf { state.s("screen") == "notes" }?.let(::notebookMarkCloth)
        ?: state.recent.firstOrNull()?.let { bookCloth(it.id) }

@Composable
fun PrototypeLibrary(
    state: UiState,
    modifier: Modifier = Modifier,
    supportedFormats: String = stringResource(Res.string.catalog_supported_formats),
) {
    WatchEmptyLibrary(state)
    BookClosing.images = LocalCatalogCovers.current
    CompositionLocalProvider(LocalCloth provides libraryMarks(state)) {
    val touched = modifier.endsCoverMotion()
    Box(if (state.notebookSpot().notebook != null) touched.keptForClosing() else touched.keptForOpening()) {
    MessageTimeout(state.s("msg"))
    MessageTimeout(state.s("dictionaryImportStatus"), "dictionaryMessageOver")
    LibraryBackStage(state, Modifier.fillMaxSize()) { LibraryScreen(it, supportedFormats) }
    NearbyShareDialog(state)
    if (phoneLibrary()) PhoneFolderQuestion(state) else FolderScanOffer(state)
    }
    }
}

/** The one screen [state] names, with the bars that go with it. */
@Composable
internal fun LibraryScreen(state: UiState, supportedFormats: String) {
    FumihaRailShell(state, Modifier.fillMaxSize()) { contentMod ->
        when (state.s("screen")) {
            "search" -> Box(contentMod) {
                if (phoneLibrary()) PhoneSearch(state, Modifier.fillMaxSize()) else SearchScreen(state, Modifier.fillMaxSize())
                FootSheet(state.s("sheet") == "elsewhere") { LibrarySheet(state, itemCount = 0, modifier = Modifier.align(Alignment.BottomCenter)) }
            }
            "stats" -> StatsScreen(state, contentMod)
            "profile" -> ProfileScreen(state, contentMod)
            "notes" -> Box(contentMod) {
                val notebook = LocalNotebookPane.current
                val live = state.catalog != null
                if (notebook != null && live) notebook(Modifier.fillMaxSize(), "full")
                else NotesWorkspace(state, Modifier.fillMaxSize())
                FootSheet((!live || state.b("notes.browse")) && state.s("sheet") in setOf("add", "home", "source")) {
                    LibrarySheet(state, itemCount = 0, modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
            "settings" -> SettingsScreen(state, contentMod)
            else -> ShelfKeeper { if (phoneLibrary()) PhoneLibrary(state, contentMod, supportedFormats) else LibraryHome(state, contentMod, supportedFormats) }
        }
    }
}

/**
 * The app's top level: two entries, the library and the notebooks, with search, adding books and a
 * menu for everything used less often. Screens reached from the menu bring their own header.
 */
@Composable
private fun FumihaRailShell(
    state: UiState,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val screen = state.s("screen")
    Column(modifier.fillMaxSize().background(Paper)) {
        // An open notebook has its own header, with the way back to all notebooks and from there to
        // the library; the home bar above it made two bars stacked on top of the page.
        // So do the shelf's own screens: a new notebook, its cover, the deleted ones.
        val notebookOpen = screen == "notes" && state.catalog != null &&
            (!state.b("notes.browse") || state.s("notes.view") in setOf("new", "cover", "bin"))
        // On a phone each of these pages has a head of its own, and the ways between them are along the foot.
        val phone = phoneLibrary()
        if (!phone && (screen == "library" || (screen == "notes" && !notebookOpen))) HomeTopBar(state, screen)
        // The ways along the foot stay while something is typed: they rise with the keyboard, so that
        // a search is left, or gone on with in another place, without putting the keyboard away first.
        val tab = if (!phone) null
        else if (screen == "notes") "notes".takeUnless { notebookOpen } else state.phoneTab(opened = phoneLibraryOpened())
        // A phone on its side has the same ways down one edge, where the height is left to the page.
        val beside = tab != null && phoneLibraryOnSide()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content(Modifier.fillMaxSize().then(if (beside) Modifier.besideHomeBar() else Modifier))
            // The library's own pages have a place for it; on the others it stands over the bar just the same,
            // where a notebook deleted since does not have that place.
            if (tab != null && screen != "library" && (screen != "notes" || state.removedNotebook() == null)) PhoneRemovedNotice(
                state, Modifier.align(Alignment.BottomCenter).then(if (beside) Modifier.besideHomeBar() else Modifier).padding(bottom = 8.dp))
            if (tab != null && beside) PhoneSideHomeBar(tab, Modifier.align(homeBarEdge()))
        }
        // The bar rises by the keyboard's own height, measured here: an insets node in this place threw in
        // Compose. The room is taken above the bar, so that the bar itself sits at the foot, over the keys.
        val keyboard = with(androidx.compose.ui.platform.LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
        // While a search is being typed the keys take the foot: the ways along it stand aside rather
        // than ride over them, and the page keeps their room for what is found.
        val typingSearch = screen == "search" && keyboard > 0.dp
        if (tab != null && !beside && !typingSearch) PhoneHomeBar(tab, Modifier.padding(top = keyboard))
    }
}

@Composable
private fun HomeTopBar(state: UiState, screen: String) {
    val live = state.catalog != null
    // On a phone the app's name would push the notebooks off the bar, so the two entries stand there alone.
    val phone = LocalWindowLayout.current.isPhoneWidth
    val iconsOnly = phone && !homeWordsFit(state, screen)
    // On e-ink the bar's names and words are cells from its head to the line at its foot.
    val cells = LocalEInk.current && !phone
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .then(if (cells) Modifier.height(56.dp) else Modifier.heightIn(min = 52.dp))
            .background(Paper)
            .bottomLine(1.5.dp)
            .then(if (cells) Modifier.padding(bottom = EInkFrameLine) else Modifier.padding(horizontal = if (phone) 14.dp else 22.dp))
            .testTag("home-top-bar"),
        horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else if (phone) 2.dp else 16.dp),
    ) {
        if (!phone) LibraryText("Fumiha", if (cells) Modifier.padding(horizontal = 22.dp) else Modifier, size = 21, bold = true, serif = true, color = Ink, maxLines = 1, softWrap = false)
        val mark = rememberSlidingMark(screen)
        Row(
            Modifier.weight(1f).then(if (cells) Modifier.fillMaxHeight().eInkCell() else Modifier).horizontalScroll(rememberScrollState()).slidingMarkRow(mark),
            horizontalArrangement = Arrangement.spacedBy(if (cells) 0.dp else if (iconsOnly) 6.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (cells) {
                HomeCell(stringResource(Res.string.lib_rail_library), "lib", chosen = screen == "library")
                HomeCell(stringResource(Res.string.lib_home_notebooks), "notesIndex", chosen = screen == "notes")
                // The line after the last of the two.
                Box(Modifier.width(EInkCellLine).fillMaxHeight().background(Ink))
                return@Row
            }
            CollectionTab(stringResource(Res.string.lib_rail_library), screen == "library", "lib", mark, "library")
            CollectionTab(stringResource(Res.string.lib_home_notebooks), screen == "notes", "notesIndex", mark, "notes")
        }
        if (cells) {
            if (!live || state.books.isNotEmpty()) HomeCell(tr("Ara"), "go:search")
            if (!live || screen == "library") HomeCell(stringResource(Res.string.lib_home_add), if (live) "sheet:add" else "sheet:source")
            val more = stringResource(Res.string.lib_home_more)
            HomeCell(if (LocalLabels.current) more else "···", "sheet:home", chosen = state.s("sheet") == "home", said = more)
            if (screen == "library") Box(Modifier.fillMaxHeight().eInkCell().padding(horizontal = 9.dp), contentAlignment = Alignment.Center) { ProfileAvatarButton(state) }
            return@MirroredRow
        }
        if (!live || state.books.isNotEmpty()) {
            HomeWordAction("Ara", "go:search", icon = "search", asIcon = iconsOnly)
        }
        // On the notebooks' shelf the first place makes a new one; adding books belongs to the library.
        if (!live || screen == "library") HomeWordAction(stringResource(Res.string.lib_home_add), if (live) "sheet:add" else "sheet:source", icon = "plus", asIcon = iconsOnly)
        HomeMoreAction(stringResource(Res.string.lib_home_more), "sheet:home", selected = state.s("sheet") == "home")
        // The reader's own profile sits at the end of the library bar, as a round avatar.
        if (screen == "library") ProfileAvatarButton(state)
    }
}

/** One name or word of the library's bar as e-ink has it: a cell as high as the bar. */
@Composable
private fun HomeCell(label: String, action: String, chosen: Boolean = false, said: String = label) = Box(
    Modifier.fillMaxHeight().widthIn(min = 56.dp).eInkCell(chosen).action(action, role = Role.Button)
        .semantics { contentDescription = said; if (chosen) selected = true }.padding(horizontal = 17.dp),
    contentAlignment = Alignment.Center,
) { LibraryText(label, size = 15, bold = true, color = Ink, maxLines = 1, softWrap = false) }

/**
 * Whether the bar's words stand beside each other on this phone, in this language and type size.
 * Where they do not, searching and adding are shown by their icons: the last letters of the
 * notebooks' name went under them.
 */
@Composable
private fun homeWordsFit(state: UiState, screen: String): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = TextStyle(fontFamily = UiFont, fontWeight = FontWeight.Bold)
    val tabs = listOf(stringResource(Res.string.lib_rail_library), stringResource(Res.string.lib_home_notebooks))
    val words = listOfNotNull(
        tr("Ara").takeIf { state.catalog == null || state.books.isNotEmpty() },
        stringResource(Res.string.lib_home_add).takeIf { state.catalog == null || screen == "library" },
    )
    val width = LocalWindowLayout.current.widthDp
    return remember(tabs, words, width, density, screen) {
        fun wide(text: String, size: Int) = with(density) { measurer.measure(text, style.copy(fontSize = size.sp), maxLines = 1).size.width.toDp() }
        // The tabs with their gap, the words with their room, the dots, the profile and the bar's own edges.
        val taken = tabs.fold(18.dp) { sum, tab -> sum + wide(tab, 15) + 4.dp } +
            words.fold(0.dp) { sum, word -> sum + maxOf(48.dp, wide(word, 14) + 12.dp) + 2.dp } +
            50.dp + (if (screen == "library") 50.dp else 0.dp) + 28.dp
        taken <= width.dp
    }
}

data class CatalogCovers(val revision: Long, val load: suspend (Int) -> ImageBitmap?)
val LocalCatalogCovers = staticCompositionLocalOf<CatalogCovers?> { null }

/**
 * The reader's photo, keyed by its file name and the revision the profile keeps beside it. One
 * image is remembered, so the two avatars on screen do not decode the same file twice.
 */
class ProfilePhotoLoader(private val decode: suspend (String) -> ImageBitmap?) {
    private val mutex = Mutex()
    private var cachedKey: Pair<String, Int>? = null
    private var cached: ImageBitmap? = null

    suspend fun load(name: String, revision: Int): ImageBitmap? = mutex.withLock {
        // An empty name means the photo was removed; drop the image so a later one cannot reuse it.
        if (name.isEmpty()) {
            cachedKey = null
            cached = null
            return@withLock null
        }
        val key = name to revision
        if (cachedKey != key) {
            cached = decode(name)
            cachedKey = key
        }
        cached
    }
}

val LocalProfilePhoto = staticCompositionLocalOf<ProfilePhotoLoader?> { null }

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
    val collator = localizedNameComparator()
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

internal data class LibraryTile(
    val title: String,
    val count: Int?,
    val icon: String,
    val action: String,
    val translate: Boolean = false,
    /** The first books it holds, whose covers a tablet shows on it. */
    val covers: List<DemoBook> = emptyList(),
)

/** How many covers a folder's or a shelf's tile shows. */
private const val TILE_COVERS = 3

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

internal fun UiState.folderBooks(folderId: String): Pair<List<CatalogFolder>, List<DemoBook>> {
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
        val collator = localizedNameComparator()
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
                val within = folderSubtreeIds(live.folders, it.id)
                LibraryTile(it.name, it.bookCount, "folder", "dir:${it.id}", covers = books.filter { book -> book.folderIds.any(within::contains) }.take(TILE_COVERS))
            } + LibraryTile(addFolderLabel, null, "plus", "catalog:import")
        s("lib.source") == "folders" && live == null && s("lib.dir").isEmpty() ->
            books.groupBy { it.dir }.map { (dir, books) -> LibraryTile(dir, books.size, "folder", "dir:$dir", covers = books.take(TILE_COVERS)) }
        s("lib.source") == "shelves" && i("lib.shelf", -1) < 0 ->
            shelves.mapIndexed { index, shelf ->
                LibraryTile(shelf.n, shelf.ids.size, "shelf", "shelf:$index", covers = shelf.ids.asSequence().mapNotNull { id -> books.firstOrNull { it.id == id } }.take(TILE_COVERS).toList())
            } +
                LibraryTile("Yeni raf", null, "plus", if (catalog == null) "stub:Yeni raf: ad girişi alt kartta açılır" else "sheet:newShelf", translate = true)
        else -> null
    }
}

private data class LibraryDimensions(
    val columns: Int,
    val pad: Dp,
    val gap: Dp,
    val coverHeight: Dp,
    val captionHeight: Dp,
    val pageSize: Int,
    val narrow: Boolean,
)

private fun libraryDimensions(
    width: Dp, height: Dp, heroRows: Int, covers: Boolean, footerHeight: Dp, fontScale: Float, headHeight: Dp? = null,
): LibraryDimensions {
    // Under each cover: 7 dp, a two-line 14 sp title, 3 dp, and one 13 sp line, at 1.3 line height.
    // Measured from the type rather than guessed, so every row fits and the last one is not cut off.
    val caption = (10f + (2 * 14 * 1.3f + 13 * 1.3f) * fontScale + 2f).dp
    val columns = when {
        width < 520.dp -> 3
        width < 960.dp -> 4
        else -> 5
    }
    val compact = height < 820.dp
    val pad = if (compact) 18.dp else 24.dp
    val gap = if (compact) 14.dp else 18.dp
    // The book being read and the last notebook, beside each other or one under the other.
    val hero = when {
        heroRows == 0 -> 0.dp
        width >= 560.dp -> 146.dp
        else -> 93.dp * heroRows
    }
    val topBar = 60.dp
    // Once the rows above the grid have been laid out their real height is used, less the grid's
    // own 8 dp top padding; until then, an estimate.
    val bodyHeight = (height - (headHeight?.plus(8.dp) ?: (topBar + hero + 20.dp)) - footerHeight).coerceAtLeast(120.dp)
    val cellWidth = (width - pad * 2 - gap * (columns - 1)).coerceAtLeast(100.dp) / columns
    var coverHeight = (cellWidth / 0.72f).coerceIn(124.dp, 224.dp)
    var rows = floor((bodyHeight + gap) / (coverHeight + caption + gap)).toInt()
    // A leftover strip nearly a row tall is better spent on one more row of slightly smaller covers.
    val tighter = (bodyHeight + gap) / (rows + 1) - gap - caption
    if (rows >= 1 && tighter >= coverHeight * 0.75f) {
        rows += 1
        coverHeight = tighter
    }
    if (rows < 2) {
        // Two rows of smaller covers where they can still be told apart; a phone on its side has room for one.
        val two = (bodyHeight - gap) / 2 - caption
        rows = if (two >= 96.dp) 2 else 1
        coverHeight = (if (rows == 2) two else bodyHeight - caption).coerceIn(84.dp, maxOf(cellWidth / 0.72f, 84.dp))
    }
    val pageSize = if (covers) rows * columns else floor(bodyHeight / 76.dp).toInt().coerceAtLeast(1)
    return LibraryDimensions(columns, pad, gap, coverHeight, caption, pageSize, narrow = cellWidth < 150.dp)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryHome(state: UiState, modifier: Modifier, supportedFormats: String) {
    BoxWithConstraints(modifier.fillMaxSize().background(Paper)) {
        val viewportWidth = maxWidth
        val window = LocalWindowLayout.current
        // A phone on its side is too low for anything above the covers: what is being read stands beside them.
        val beside = window.isShortWindow && window.showsSideBySide
        val source = state.s("lib.source", "all")
        val catalog = state.catalog
        val live = catalog != null
        val hasBooks = !live || state.books.isNotEmpty() || state.elsewhereShown.isNotEmpty()
        val firstRun = catalog != null && !catalog.hasSources && !hasBooks
        var measuredFooterHeight by remember { mutableIntStateOf(0) }
        val footerHeight = if (measuredFooterHeight > 0) with(LocalDensity.current) { measuredFooterHeight.toDp() } else 56.dp
        val folder = state.s("lib.dir")
        val shelf = state.shelves.getOrNull(state.i("lib.shelf", -1))
        // The shelf the library stands on, when it can be written to: chosen books come off it by one action.
        val openShelf = shelf?.takeIf { it.catalogId != null }
        val selection = state.b("lib.select")
        val covers = state.s("lib.view", "cover") == "cover"
        val selected = state.ints("lib.sel")
        val recent = state.recent
        val heroBook = recent.firstOrNull()
        val showHero = source == "all" && !selection && heroBook != null && !firstRun && folder.isEmpty() && shelf == null
        // On a small phone the last notebook stays on its own shelf, a word away, and its place goes to a row of books.
        val bookOnly = !window.showsSideBySide && window.isLowWindow
        val heroRows = if (!showHero) 0 else if (bookOnly || state.studyNotebooks().isEmpty()) 1 else 2
        var measuredHeadHeight by remember { mutableIntStateOf(0) }
        val headHeight = if (measuredHeadHeight > 0) with(LocalDensity.current) { measuredHeadHeight.toDp() } else null
        val (folderSubfolders, folderEntries) = remember(state, source, folder) {
            if (source == "folders" && folder.isNotEmpty() && live) {
                state.folderBooks(folder)
            } else {
                emptyList<CatalogFolder>() to emptyList()
            }
        }
        // A folder's subfolder chips sit inside the grid's own box and wrap freely, so there the estimate is kept.
        val dimensions = libraryDimensions(
            if (beside && showHero) maxWidth - HERO_SIDE else maxWidth, maxHeight, if (beside) 0 else heroRows, covers, footerHeight, LocalDensity.current.fontScale,
            headHeight.takeIf { folderSubfolders.isEmpty() },
        )
        val items = remember(state, folderEntries) {
            if (source == "folders" && folder.isNotEmpty() && live) folderEntries else state.filteredBooks()
        }
        val addFolderLabel = stringResource(Res.string.catalog_add_folder)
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
            catalog?.loading == true -> stringResource(Res.string.catalog_loading)
            state.b("scan") -> tr("Taranıyor · 132 / 500 dosya")
            else -> ""
        }

        val notebooks = state.studyNotebooks()
        val lastNotebook = notebooks.firstOrNull { it.id == state.s("notes.active") } ?: notebooks.firstOrNull()
        Row(Modifier.fillMaxSize()) {
        if (beside && showHero && heroBook != null) {
            Column(Modifier.width(HERO_SIDE).fillMaxHeight().padding(horizontal = dimensions.pad)) {
                HeroContinueBand(state, heroBook, Modifier.fillMaxWidth(), compact = true,
                    before = dimensions.pad, after = dimensions.pad)
                if (lastNotebook != null) {
                    Spacer(Modifier.fillMaxWidth().height(1.dp))
                    HeroNotebookCard(lastNotebook, Modifier.fillMaxWidth(), compact = true, before = dimensions.pad, after = dimensions.pad)
                }
            }
            Spacer(Modifier.width(1.dp).fillMaxHeight())
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxWidth().onSizeChanged { measuredHeadHeight = it.height }) {
            heroBook?.takeIf { showHero && !beside }?.let { current ->
                // Side by side where there is room, the book and the notebook as they lie on a desk;
                // on a narrow screen one under the other.
                if (window.showsSideBySide) Row(
                    Modifier.fillMaxWidth().bottomLine(1.5.dp)
                        .padding(horizontal = dimensions.pad),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // A tablet has the other open books beside the one being read, where they leave its words their room.
                    val inner = viewportWidth - dimensions.pad * 2
                    val open = if (!tabletLayout()) emptyList() else state.openBooks().filter { it.id != current.id && it.p < BOOK_FINISHED }
                        .let { it.take(openBooksShown(inner, it.size, lastNotebook != null)) }
                    // With them the two cloths meet nearer the notebook than half way between the cards.
                    val seam = if (open.isEmpty()) 24.dp else HERO_SEAM_WITH_OPEN
                    HeroContinueBand(
                        state, current,
                        when {
                            lastNotebook == null -> Modifier.weight(1f)
                            open.isEmpty() -> Modifier.weight(1.25f)
                            else -> Modifier.width(heroBookWidth(inner, open.size, notebook = true) + HERO_GAP + openBooksWidth(open.size))
                        },
                        before = dimensions.pad, after = if (lastNotebook == null) dimensions.pad else 48.dp - seam + clothSeam(), open = open,
                    )
                    if (lastNotebook != null) {
                        Spacer(Modifier.width(1.dp).height(HERO_COVER))
                        HeroNotebookCard(lastNotebook, Modifier.weight(1f), before = seam, after = dimensions.pad)
                    }
                } else Column(Modifier.fillMaxWidth().bottomLine(1.5.dp).padding(horizontal = dimensions.pad)) {
                    HeroContinueBand(state, current, Modifier.fillMaxWidth(), compact = true, before = dimensions.pad, after = dimensions.pad)
                    if (lastNotebook != null && !bookOnly) {
                        Spacer(Modifier.fillMaxWidth().height(1.dp))
                        HeroNotebookCard(lastNotebook, Modifier.fillMaxWidth(), compact = true, before = dimensions.pad, after = dimensions.pad)
                    }
                }
            }

            // With no book chosen the count gives way to why two of the buttons beside it are dimmed.
            val selectedCount = if (selected.isEmpty()) stringResource(Res.string.lib_select_first)
            else pluralStringResource(Res.plurals.lib_selected_count, selected.size, selected.size)
            if (selection && window.isPhoneWidth) {
                // A phone has no room for the count beside four actions; it was stacked letter by letter.
                Column(Modifier.fillMaxWidth().background(Paper).bottomLine(1.5.dp).padding(horizontal = dimensions.pad, vertical = 6.dp)) {
                    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibraryText(selectedCount, Modifier.weight(1f), size = 15, bold = true)
                        T("Vazgeç", "select", outlined = false)
                    }
                    Row(Modifier.fillMaxWidth()) {
                        if (openShelf != null) B("close", "Raftan çıkar", "catalog:offShelf:${openShelf.catalogId}:${selected.joinToString(",")}", Modifier.weight(1f), disabled = selected.isEmpty())
                        B("shelf", "Rafa ekle", "sheet:shelfpick", Modifier.weight(1f), disabled = selected.isEmpty())
                        B("trash", "Kaldır", "sheet:del", Modifier.weight(1f), disabled = selected.isEmpty())
                        B("select", "Tümünü seç", "selall", Modifier.weight(1f))
                    }
                }
            } else if (selection) {
                MirroredRow(
                    Modifier.fillMaxWidth().background(Paper).bottomLine(1.5.dp).padding(horizontal = dimensions.pad, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LibraryText(selectedCount, Modifier.weight(1f), size = 15, bold = true)
                    if (openShelf != null) B("close", "Raftan çıkar", "catalog:offShelf:${openShelf.catalogId}:${selected.joinToString(",")}", disabled = selected.isEmpty())
                    B("shelf", "Rafa ekle", "sheet:shelfpick", disabled = selected.isEmpty())
                    if (!live) B("move", "Taşı", "stub:Taşı: hedef klasör seçici açılır", disabled = selected.isEmpty())
                    B("trash", "Kaldır", "sheet:del", disabled = selected.isEmpty())
                    B("select", "Tümünü seç", "selall")
                    B("close", "Vazgeç", "select")
                }
            } else if (!firstRun) {
                val backAction = when {
                    source == "recent" -> "set:lib.source:all"
                    folder.isNotEmpty() -> {
                        val parentFolder = catalog?.folders?.firstOrNull { it.id == folder }?.parent
                        if (parentFolder != null) "dir:$parentFolder" else "up"
                    }
                    shelf != null -> "up"
                    else -> null
                }
                val sectionTitle = when {
                    activeTitle.isNotEmpty() -> tr(activeTitle)
                    source == "favorites" -> stringResource(Res.string.lib_source_favorites)
                    else -> stringResource(Res.string.lib_tab_books)
                }
                CollectionHeadingRow(
                    state = state,
                    title = sectionTitle,
                    backAction = backAction,
                    canManageShelf = live && shelf?.catalogId != null && folder.isEmpty(),
                    statusText = statusText,
                    pad = dimensions.pad,
                )
                if (filters.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = dimensions.pad, vertical = 4.dp).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        filters.forEach { (group, label, value) ->
                            val valueLabel = if (group == "status") statuses.getValue(value) else value
                            Chip("${tr(label)}: ${tr(valueLabel)}", "sheet:filter", removeAction = "filt:$group:$value")
                        }
                    }
                }
            }
            }

            if (firstRun && catalog?.loading == false) EmptyLibrarySky(this@BoxWithConstraints.maxHeight)
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                val tablet = tabletLayout()
                // What was chosen to leave only some of the books, as its chips name it.
                val chosen = filters.map { (group, _, value) -> tr(if (group == "status") statuses.getValue(value) else value) }
                when {
                    firstRun && tablet -> TabletFirstRun(
                        loading = catalog?.loading == true,
                        underSky = catalog?.loading == false && emptyLibrarySkyHeight(this@BoxWithConstraints.maxHeight) != null,
                        supportedFormats,
                    )
                    firstRun -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier
                                .widthIn(max = 480.dp)
                                .firstRunBox(loading = catalog?.loading == true)
                                .padding(horizontal = 28.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            LibraryText(
                                stringResource(if (catalog?.loading == true) Res.string.catalog_loading else Res.string.catalog_empty),
                                size = 18,
                                bold = true,
                                serif = true,
                                align = TextAlign.Center,
                            )
                            if (catalog?.loading == false) {
                                LibraryText(supportedFormats, size = 13, align = TextAlign.Center)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    T(stringResource(Res.string.catalog_add_folder), "catalog:import", primary = true, inkOnTablet = true)
                                    T(stringResource(Res.string.catalog_choose_book_file), "catalog:openFile")
                                    // A quiet way in for a new reader; it starts nothing by itself.
                                    T(stringResource(Res.string.catalog_tour_button), "tour", outlined = false)
                                }
                                if (!libraryOnIos) LibraryText(stringResource(Res.string.catalog_downloads_note), size = 13, align = TextAlign.Center)
                            }
                        }
                    }
                    source == "shelves" && shelf == null && state.shelves.isEmpty() && tablet ->
                        TabletNoBooks(NoBooks.Shelves, newShelf = if (live) "sheet:newShelf" else "stub:Yeni raf")
                    source == "shelves" && shelf == null && state.shelves.isEmpty() -> Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LibraryText(stringResource(Res.string.lib_shelves_empty), size = 16, bold = true, align = TextAlign.Center)
                        T(tr("Yeni raf"), if (live) "sheet:newShelf" else "stub:Yeni raf", primary = true, inkOnTablet = true)
                    }
                    tiles != null -> tiles.drop(page * dimensions.pageSize).take(dimensions.pageSize).let {
                        if (tabletLayout()) TabletTileGrid(it, dimensions.columns, dimensions.pad, dimensions.gap, state.color) else TileGrid(it, dimensions)
                    }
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
                                            .plane(1.dp)
                                            .action("dir:${child.id}")
                                            .heightIn(min = touchSize(0.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LibraryText(child.name, size = 13, bold = true, maxLines = 1)
                                        LibraryText(bookCount(child.bookCount), size = 12, color = InkSecondary)
                                    }
                                }
                            }
                        }
                        if (items.isEmpty() && tablet) {
                            TabletNoBooks(if (filters.isEmpty()) NoBooks.Folder else NoBooks.Filter, chosen)
                        } else if (items.isEmpty()) {
                            LibraryEmpty("Bu klasörde gösterilecek dosya yok.", bold = true, clear = filters.isNotEmpty())
                        } else Shelf(state, items, if (covers) dimensions.columns else 1, {
                            if (covers) BookGridCell(it, it.id in selected, selection, state.color, dimensions, Modifier)
                            else BookListRow(it, state.color, it.id in selected, selecting = selection)
                        }) {
                            if (covers) BookGrid(shown, selected, selection, state.color, dimensions)
                            else Column(Modifier.padding(horizontal = 8.dp)) {
                                shown.forEach { Box(Modifier.onShelf(it)) { BookListRow(it, state.color, it.id in selected, selecting = selection) } }
                            }
                        }
                    }
                    tablet -> TabletNoBooks(
                        when {
                            filters.isNotEmpty() -> NoBooks.Filter
                            source == "favorites" -> NoBooks.Favourites
                            shelf != null -> NoBooks.Shelf
                            else -> NoBooks.Library
                        },
                        chosen,
                    )
                    source == "favorites" && filters.isEmpty() -> LibraryEmpty("Henüz favori kitap yok.", bold = true)
                    shelf != null && filters.isEmpty() -> LibraryEmpty(stringResource(Res.string.lib_shelf_empty), bold = true)
                    // With no filter set nothing was filtered away: there are simply no books here.
                    filters.isEmpty() -> LibraryEmpty(stringResource(Res.string.lib_empty), bold = true)
                    else -> LibraryEmpty("Bu filtrelerle eşleşen kitap yok.", bold = true, clear = true)
                }
            }

            if (!firstRun && !selection) {
                if (!live || pageCount > 1 || tiles == null) {
                    MirroredRow(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .background(Paper)
                            .onSizeChanged { measuredFooterHeight = it.height }
                            .padding(horizontal = dimensions.pad),
                    ) {
                        // A voice being fetched says how far it is here, where it is seen without opening anything.
                        val status = listOfNotNull(
                            bookCount(items.size).takeIf { tiles == null },
                            state.s("lib.voiceStatus").takeIf { it.isNotEmpty() },
                        ).joinToString(" · ")
                        if (status.isNotEmpty()) LibraryText(status, size = 13, color = InkSecondary)
                        Spacer(Modifier.weight(1f))
                        if (!live || pageCount > 1) Pager("lpage", page, pageCount)
                    }
                }
            }
        }
        }
        // What just happened, or did not, stands in a row of its own at the foot, above the page
        // line, and on the upper edge of a sheet that is open: at the top it lay over the heading.
        val said: @Composable () -> Unit = { LibraryMessage(state.s("msg")) }
        val open = state.librarySheetOpen()
        FootSheet(open) { LibrarySheet(state, items.size, Modifier.align(Alignment.BottomCenter), above = said) }
        if (!open) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = if (firstRun || selection) 0.dp else footerHeight)) {
            // A shelf that has just let books go says so, with the way to put them back, over the message.
            if (state.shelfUndo() != null) PhoneRemovedNotice(state) else said()
        }
    }
}

/** The library's message, framed, in full; nothing is drawn while there is none. */
@Composable
private fun LibraryMessage(message: String) {
    if (message.isEmpty()) return
    LibraryText(
        tr(message),
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 560.dp)
            .raisedBox(1.5.dp).padding(horizontal = 18.dp, vertical = 12.dp).testTag("library-message"),
        size = 15, bold = true, color = Ink, align = TextAlign.Center,
    )
}

private val HERO_COVER = 116.dp

/** The width the book being read and the last notebook take beside the covers. */
private val HERO_SIDE = 264.dp
private val HERO_COVER_COMPACT = 64.dp

/**
 * The field of cloth a book or a notebook lies on, on a phone and a tablet. It is drawn
 * [before] and [after] the card's own sides, into the room around it, so that nothing is moved.
 */
internal fun Modifier.clothField(cloth: Cloth?, before: Dp, after: Dp): Modifier = if (cloth == null) this else drawBehind {
    drawRect(cloth.color, Offset(-before.toPx(), 0f), Size(size.width + before.toPx() + after.toPx(), size.height))
}

/** The card of the book being read in its place, where another book's card spreads out over it. */
@Composable
private fun HeroContinueBand(
    state: UiState, now: DemoBook, modifier: Modifier, compact: Boolean = false, before: Dp = 0.dp, after: Dp = 0.dp,
    /** The other open books, which stand on the same cloth after the book's words. */
    open: List<DemoBook> = emptyList(),
) = BandSpread(state, listOf(now) + open, modifier, spot = "hero", begin = 60.dp) { held, _, spot ->
    val book = held.first()
    val others = held.drop(1)
    val cloth = bookCloth(book.id)
    val ground = Modifier.heroCloth(cloth, "waves", before, after)
    val minutes = state.continueMinutesLeft(book.id)
    if (others.isEmpty()) HeroContinueCard(book, state.color, minutes, state.b("lib.leftGuess"), Modifier.fillMaxWidth().then(ground), compact, spot)
    else MirroredRow(Modifier.fillMaxWidth().then(ground), horizontalArrangement = Arrangement.spacedBy(HERO_GAP)) {
        HeroContinueCard(book, state.color, minutes, state.b("lib.leftGuess"), Modifier.weight(1f), compact, spot)
        HeroOpenBooks(others, state.color, spot, cloth)
    }
}

/**
 * The book being read: its cover, how far it is, and how long the rest takes. It lies on the
 * book's own cloth, which the [modifier] brings.
 */
@Composable
private fun HeroContinueCard(
    now: DemoBook, color: Boolean, minutesLeft: Int?, guess: Boolean, modifier: Modifier, compact: Boolean = false, spot: String,
) {
    val room = if (compact) HERO_COVER_COMPACT else HERO_COVER
    val cover = if (!compact && tabletLayout()) TABLET_HERO_BOOK else coverSize(room * 0.72f, room)
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    val cloth = bookCloth(now.id)
    val words = cloth.words
    MirroredRow(
        modifier.padding(vertical = 14.dp).testTag("home-continue").clickable(
            interactionSource = null, indication = pressTone(), role = Role.Button,
        ) {
            BookOpening.start(now, color, images, spot)
            dispatch("open:${now.id}")
        }.heightIn(min = room),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(now, color, with(BookOpening) { Modifier.size(cover).coverPlace(now.id, spot, ground = cloth.color) }, tiny = compact, padding = 6.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
            LibraryText(tr("Okumaya devam et"), size = 13, color = words, maxLines = 1)
            LibraryText(now.t, size = if (compact) 17 else 20, bold = true, serif = true, maxLines = if (compact) 1 else 2, color = words)
            Box(Modifier.fillMaxWidth().height(6.dp).background(words.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(now.p.coerceIn(0, 100) / 100f).background(words))
            }
            val position = now.positionLabel.ifBlank { bookProgress(now) }
            LibraryText(
                if (minutesLeft == null) position else stringResource(
                    Res.string.lib_continue_left, position,
                    // A guess is told in round hours; the reader's own pace to the minute.
                    if (minutesLeft < 60) stringResource(Res.string.lib_time_minutes, minutesLeft)
                    else if (guess) stringResource(Res.string.lib_time_whole_hours, (minutesLeft + 30) / 60)
                    else stringResource(Res.string.lib_time_hours, minutesLeft / 60, minutesLeft % 60),
                ),
                size = 14, color = words, maxLines = 1,
            )
        }
    }
}

/** The notebook last written in, in its own cover, beside the book being read. */
@Composable
private fun HeroNotebookCard(notebook: StudyNotebookView, modifier: Modifier, compact: Boolean = false, before: Dp = 0.dp, after: Dp = 0.dp) {
    val height = if (compact) HERO_COVER_COMPACT else HERO_COVER
    val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
    val cloth = notebookCloth(cover.color)
    val words = cloth.words
    MirroredRow(
        modifier.heroCloth(cloth, cover.pattern, before, after).padding(vertical = 14.dp).testTag("home-last-notebook").action("noteOpen:${notebook.id}"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotebookCoverArt(if (compact) "" else notebook.title, cover.pattern, cover.color,
            Modifier.height(height).width(height / NOTEBOOK_COVER_RATIO).notebookCoverPlace(notebook.id, ground = cloth.color))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
            LibraryText(stringResource(Res.string.lib_home_last_notebook), size = 13, color = words, maxLines = 1)
            LibraryText(notebook.title, size = if (compact) 17 else 20, bold = true, serif = true, maxLines = if (compact) 1 else 2, color = words)
            if (notebook.bookTitle.isNotBlank()) LibraryText(notebook.bookTitle, size = 14, color = words, maxLines = 1)
        }
    }
}

@Composable
private fun CollectionHeadingRow(
    state: UiState,
    title: String,
    backAction: String?,
    canManageShelf: Boolean,
    statusText: String,
    pad: Dp,
) {
    val activeSource = state.s("lib.source", "all")
    val selectorLabel = when (activeSource) {
        "folders" -> stringResource(Res.string.lib_rail_folders)
        "shelves" -> tr("Raflar")
        "favorites" -> stringResource(Res.string.lib_source_favorites)
        else -> stringResource(Res.string.lib_tab_all)
    }
    MirroredRow(
        Modifier.fillMaxWidth().padding(start = pad, end = pad, top = if (LocalWindowLayout.current.isShortWindow) 4.dp else 14.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // The name keeps what its own buttons leave it, and the choice of collection stays at the end.
        MirroredRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(if (canManageShelf) 2.dp else 10.dp)) {
            if (backAction != null) {
                HomeWordAction("‹", backAction, accessibilityLabel = tr("Geri"))
            }
            // A shelf's name shares a phone's width with its own buttons, so it is set smaller and on two lines.
            val tight = canManageShelf && LocalWindowLayout.current.isPhoneWidth
            LibraryText(title, Modifier.weight(1f, fill = false), size = if (tight) 17 else 22, bold = true, serif = true, color = Ink, maxLines = if (tight) 2 else 1)
            if (canManageShelf) {
                // The two words pushed the choice of collection off a phone's screen.
                val phone = LocalWindowLayout.current.isPhoneWidth
                HomeWordAction(tr("Yeniden adlandır"), "sheet:renameShelf", icon = "edit", asIcon = phone)
                HomeWordAction(tr("Sil"), "sheet:deleteShelf", icon = "trash", asIcon = phone)
            }
        }
        if (statusText.isNotEmpty()) {
            LibraryText(statusText, size = 13, color = InkSecondary, maxLines = 1)
        }
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .testTag("home-source")
                .semantics { contentDescription = selectorLabel }
                .eInkAlone()
                .action("sheet:source", role = Role.Button)
                .padding(horizontal = if (LocalEInk.current) 16.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (LocalEInk.current) 8.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LibraryText(if (LocalEInk.current) selectorLabel else "$selectorLabel ⌄", size = 14, bold = true, color = Ink, maxLines = 1, softWrap = false)
            if (LocalEInk.current) io.github.zaryob.fumiha.core.ui.Icon("down", Modifier.size(20.dp), Ink)
        }
    }
}

@Composable
private fun HomeWordAction(
    label: String,
    action: String,
    accessibilityLabel: String = tr(label),
    /** Shown in the word's place where large type leaves no room for it on a phone. */
    icon: String? = null,
    asIcon: Boolean = false,
) {
    val display = tr(label)
    // With type enlarged on a phone the words would push the two collections off the bar.
    if (icon != null && (asIcon || LocalDensity.current.fontScale > 1.25f && LocalWindowLayout.current.isPhoneWidth)) {
        Box(
            Modifier.size(48.dp).semantics { contentDescription = accessibilityLabel }.action(action, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, Modifier.size(24.dp), Ink) }
        return
    }
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = accessibilityLabel }
            .action(action, role = Role.Button)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        LibraryText(display, size = 14, bold = true, color = Ink, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun HomeMoreAction(
    label: String,
    action: String,
    selected: Boolean,
) {
    val display = tr(label)
    val visibleText = if (LocalLabels.current) display else "···"
    val line = if (tabletLayout()) Accent else Ink
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = display
                if (selected) this.selected = true
            }
            .action(action, role = Role.Button)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        LibraryText(
            visibleText,
            modifier = if (selected) Modifier.drawBehind {
                val h = 2.dp.toPx()
                drawRect(line, Offset(0f, size.height + 3.dp.toPx()), Size(size.width, h))
            } else Modifier,
            size = 15,
            bold = true,
            color = Ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun CollectionTab(label: String, selected: Boolean, action: String, mark: SlidingMark, key: String) {
    Box(
        Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .action(action)
            .padding(horizontal = 2.dp)
            .semantics { if (selected) this.selected = true },
        contentAlignment = Alignment.Center,
    ) {
        val line = Accent
        val thick = chosenLine(2.dp)
        LibraryText(
            label,
            modifier = Modifier.slidingMark(mark, key, selected) {
                drawRect(line, Offset(0f, size.height + 5.dp.toPx()), Size(size.width, thick.toPx()))
            },
            // Large type on a phone is held at a third more than usual here, so both names fit the bar.
            size = if (LocalDensity.current.fontScale > 1.3f && LocalWindowLayout.current.isPhoneWidth) (15 * 1.3f / LocalDensity.current.fontScale).toInt().coerceAtLeast(9) else 15,
            bold = selected,
            color = Ink,
            maxLines = 1,
            softWrap = false,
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
        Modifier.fillMaxWidth().then(if (adaptive) Modifier.heightIn(min = 56.dp) else Modifier.height(56.dp))
            .background(Paper).topLine(border).padding(start = 8.dp, end = 8.dp, top = border),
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
                            .background(Paper)
                            .border(1.5.dp, tileFrame())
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
    Column(
        Modifier.fillMaxWidth().padding(start = dimensions.pad, end = dimensions.pad, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(dimensions.gap),
    ) {
        books.chunked(dimensions.columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimensions.gap)) {
                row.forEach { book ->
                    BookGridCell(book, book.id in selected, selecting, color, dimensions, Modifier.weight(1f).onShelf(book))
                }
                repeat(dimensions.columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A book in the grid: its cover with its tag, its name and author, and how far it is read. */
@Composable
private fun BookGridCell(book: DemoBook, isSelected: Boolean, selecting: Boolean, color: Boolean, dimensions: LibraryDimensions, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    val cover = coverSize(dimensions.coverHeight * 0.72f, dimensions.coverHeight)
    val tablet = tabletLayout()
    val chosen = Accent
    Column(
        modifier.combinedClickable(
            interactionSource = null,
            indication = pressTone(),
            role = Role.Button,
            onLongClick = { dispatch(if (book.elsewhere) "elsewhere:${book.id}" else "info:${book.id}") },
            onClick = {
                if (book.elsewhere) return@combinedClickable dispatch("elsewhere:${book.id}")
                if (!selecting) BookOpening.start(book, color, images)
                dispatch("book:${book.id}")
            },
        ).semantics { if (selecting) this.selected = isSelected },
    ) {
        Box(Modifier.fillMaxWidth().height(dimensions.coverHeight), contentAlignment = Alignment.TopStart) {
            BookCover(
                book, color,
                with(BookOpening) {
                    Modifier.size(cover).then(if (tablet) Modifier.chosenFrame(isSelected, chosen) else Modifier.selectionOutline(isSelected))
                        .coverPlace(book.id).fadedIf(book.elsewhere)
                },
                padding = cover.height * 0.052f,
            )
            if (!selecting) {
                // On another device's book it stands low: the cover drawn for it has its title at the top.
                ReadingStateTag(book, Modifier.size(cover))
            }
            // A tablet's mark hangs over the cover's lower corner, where it hides nothing of the cover's name.
            if (selecting && tablet) SelectionMark(isSelected, Modifier.offset(cover.width - 20.dp, cover.height - 13.dp))
            else if (selecting) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(6.dp).size(28.dp)
                        .plane(if (isSelected) 2.dp else 1.dp).eInkFrame(1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) Icon("done", color = Ink)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().height(dimensions.captionHeight).padding(top = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            // The author follows the title at once; the caption's own height keeps the rows level.
            LibraryText(book.t, Modifier.fillMaxWidth(), size = 14, bold = true, maxLines = 2, color = Ink)
            // The tag on the cover already says new or finished; the line under it need not repeat it.
            val tagged = !selecting && !book.elsewhere && book.positionLabel.isBlank() && (book.p == 0 || book.p == 100)
            val reached = book.positionLabel.ifBlank { bookProgress(book) }
            // Under a phone's narrow cover there is room for the author or the format, not for both.
            val progressMeta = when {
                tagged && dimensions.narrow && book.a.isNotBlank() -> ""
                tagged -> book.f
                dimensions.narrow && book.a.isNotBlank() -> reached
                else -> "${book.f} · $reached"
            }
            // Under a phone's narrow cover the title keeps both its lines: the author is the one cut short.
            if (book.a.isNotBlank()) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LibraryText(book.a, Modifier.weight(1f), size = 13, color = InkSecondary, maxLines = 1)
                    if (progressMeta.isNotEmpty()) LibraryText(progressMeta, size = 13, color = InkSecondary, maxLines = 1, softWrap = false)
                }
            } else {
                LibraryText(progressMeta, size = 13, color = InkSecondary, maxLines = 1)
            }
        }
    }
}

/**
 * A tag on the cover's edge for a book not yet opened, read to its end, or kept on another device,
 * so any of these shows at a glance among the covers.
 */
@Composable
internal fun ReadingStateTag(book: DemoBook, modifier: Modifier) {
    if (book.elsewhere) {
        // Written dark on light, so it is told at a glance from what the other tags say of reading.
        Box(modifier, contentAlignment = Alignment.BottomStart) {
            Box(Modifier.labelOnShelf(book.id).background(Paper).border(1.dp, tileFrame()).padding(horizontal = 5.dp, vertical = 2.dp)) {
                LibraryText(stringResource(Res.string.lib_elsewhere_tag), size = 10, bold = true, maxLines = 2)
            }
        }
        return
    }
    val label = when (book.p) {
        0 -> tr("Yeni")
        100 -> tr("Bitti")
        else -> return
    }
    // A small tag held in the cover's corner, as on the device's own shelf: it takes no more of the
    // cover than it must, so a small cover's own title stays readable.
    Box(modifier, contentAlignment = Alignment.TopStart) {
        Box(Modifier.labelOnShelf(book.id).background(Ink).eInkFrame(1.dp, Paper).padding(horizontal = 5.dp, vertical = 1.dp)) {
            LibraryText(uppercaseLocalized(label), size = 10, bold = true, color = Paper, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun BookListRow(book: DemoBook, color: Boolean, selected: Boolean = false, search: Boolean = false, selecting: Boolean = false) {
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    val touch = Modifier.combinedClickable(
        interactionSource = null,
        indication = pressTone(),
        role = Role.Button,
        onLongClick = if (search) null else { { dispatch(if (book.elsewhere) "elsewhere:${book.id}" else "info:${book.id}") } },
        onClick = {
            if (book.elsewhere) return@combinedClickable dispatch("elsewhere:${book.id}")
            if (!selecting) BookOpening.start(book, color, images)
            dispatch(if (search) "open:${book.id}" else "book:${book.id}")
        },
    ).semantics { if (selected) this.selected = true }
    val chosen = Accent
    val tablet = tabletLayout()
    val cover = coverSize(46.dp, 64.dp)
    MirroredRow(
        Modifier
            .appearOnShelf(book.id, rise = 8.dp)
            .fillMaxWidth()
            .height(80.dp)
            .background(Paper)
            .then(
                if (selected && tablet) Modifier.chosenCloth(chosen, ClothEdge.Beside)
                else if (selected) Modifier.drawBehind {
                    drawRect(chosen, Offset.Zero, Size(3.dp.toPx(), size.height))
                } else Modifier
            )
            .bottomLine(1.dp)
            .then(touch)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BookCover(book, color, with(BookOpening) { Modifier.size(cover).coverPlace(book.id).fadedIf(book.elsewhere) }, tiny = true, padding = 4.dp)
        Column(Modifier.weight(1f)) {
            LibraryText(book.t, size = 17, bold = true, serif = true, maxLines = if (search) 2 else 1, color = Ink)
            val author = if (search || book.series.isEmpty()) book.a else "${book.a} · ${book.series} ${book.sn}"
            LibraryText(author, maxLines = 1, color = InkSecondary)
            // In search the file name goes under the title: beside it, a long name took the row's
            // width and left the title a few letters.
            if (book.elsewhere) {
                LibraryText(stringResource(Res.string.lib_elsewhere_tag), size = 12, bold = true, maxLines = 1)
            } else if (search && book.filename.isNotBlank()) {
                LibraryText(book.filename, size = 12, color = InkSecondary, maxLines = 1)
            }
        }
        if (search) {
            Column(horizontalAlignment = Alignment.End) {
                LibraryText("${book.f} · ${book.positionLabel.ifBlank { stringResource(Res.string.lib_percent, book.p) }}", color = Ink, maxLines = 1)
            }
        } else {
            Column(horizontalAlignment = Alignment.End) {
                LibraryText("${book.f} · ${book.fileSize()}", color = Ink)
                val last = when {
                    book.last >= 999 -> tr("açılmadı")
                    book.last <= 0 -> tr("Bugün")
                    else -> pluralStringResource(Res.plurals.lib_days_ago, book.last, book.last)
                }
                LibraryText(if (book.elsewhere) bookProgress(book) else "${bookProgress(book)} · $last", color = InkSecondary)
            }
        }
    }
}

/** A cover that stands for a book kept on another device, paler than those that open. */
internal fun Modifier.fadedIf(elsewhere: Boolean): Modifier = if (elsewhere) alpha(0.5f) else this

@Composable
internal fun BookCover(
    book: DemoBook, color: Boolean, modifier: Modifier = Modifier, tiny: Boolean = false, padding: Dp = 8.dp,
    /** The cover alone, without the pages and the shadow under it. */
    bare: Boolean = false,
    /** Its picture where that is already at hand, shown until it is loaded. */
    picture: ImageBitmap? = null,
) {
    val covers = LocalCatalogCovers.current
    val shelf = LocalShelfMemory.current
    val image = if (covers == null) null else key(book.id) {
        val cover by produceState(picture ?: shelf?.picture(book.id) ?: CoverPictures.of(book.id), covers.revision, book.filename) {
            val read = covers.load(book.id)
            value = read
            // The book's colour is taken from its cover as soon as the cover is there.
            learnBookCloth(book.id, read)
            CoverPictures.keep(book.id, read)
        }
        cover
    }
    val depth = if (bare) Modifier else Modifier.coverDepth()
    image?.let { img ->
        DisposableEffect(book.id, img) {
            BookOpening.pictures[book.id] = img
            shelf?.keepPicture(book.id, img)
            onDispose { if (BookOpening.pictures[book.id] === img) BookOpening.pictures.remove(book.id) }
        }
        Box(
            modifier
                .then(depth).background(PaperLift)
                .clipToBounds()
                .clearAndSetSemantics { },
        ) {
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit, colorFilter = pictureFilter)
        }
        return
    }
    // A book without a cover is bound in plain dark cloth, with its name written on it.
    Column(
        modifier.then(depth).background(ClothCoal.onThisScreen().color).clipToBounds().clearAndSetSemantics { }
            .padding(start = if (tiny) padding else padding + 4.dp, end = padding, top = padding, bottom = padding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!tiny) LibraryText(book.f, Modifier.fillMaxWidth(), size = 10, bold = true, color = ClothCoal.words.copy(alpha = 0.72f), maxLines = 1)
        LibraryText(book.t, Modifier.fillMaxWidth(), size = if (tiny) 9 else 14, bold = true, color = ClothCoal.words, maxLines = if (tiny) 3 else 4)
        if (!tiny) LibraryText(book.a, Modifier.fillMaxWidth(), size = 11, maxLines = 1, color = ClothCoal.words.copy(alpha = 0.8f))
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
    /** A book's own words, set in a serif on every screen. */
    quote: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    align: TextAlign = TextAlign.Start,
    color: Color = Ink,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    minLines: Int = 1,
) {
    BasicText(
        text,
        modifier,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            fontFamily = if (quote) FontFamily.Serif else if (serif) TitleFont else UiFont,
            lineHeight = (size * if (serif || quote) 1.2 else 1.3).sp,
            textAlign = align,
            platformStyle = prototypeBodyTextStyle().platformStyle,
        ),
        maxLines = maxLines,
        minLines = minLines,
        softWrap = softWrap,
        overflow = overflow,
    )
}

/** A rule along the upper edge: ink, and thin grey on a tablet. */
@Composable
internal fun Modifier.topLine(width: Dp, color: Color = ruleColour()): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRect(color, size = Size(size.width, stroke))
}

/** A rule along the lower edge: ink, and thin grey on a tablet. */
@Composable
internal fun Modifier.bottomLine(width: Dp, color: Color = ruleColour()): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRect(color, topLeft = Offset(0f, size.height - stroke), size = Size(size.width, stroke))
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
internal fun bookCount(count: Int): String = pluralStringResource(Res.plurals.lib_book_count, count, count)

@Composable
internal fun bookProgress(book: DemoBook): String = when (book.p) {
    0 -> tr("Yeni")
    100 -> tr("Bitti")
    else -> stringResource(Res.string.lib_percent, book.p)
}

/** A small file in whole KB, so that it never reads as 0.0 MB. */
internal fun DemoBook.fileSize(): String =
    if (mb < 0.1) "${(mb * 1024).toInt().coerceAtLeast(1)} KB" else "${formatOneDecimal(mb)} MB"
