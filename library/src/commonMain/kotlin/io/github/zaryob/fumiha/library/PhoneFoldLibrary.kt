package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.EInkHead
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldHalves
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.openBooks
import io.github.zaryob.fumiha.state.stripBooks
import org.jetbrains.compose.resources.stringResource

/** The library's own pages on a phone that is opened out: what there is on one side of the fold, the books on the other. */
@Composable
internal fun phoneLibraryOpened(): Boolean = phoneLibrary() && LocalWindowLayout.current.isOpenedPhone

/** A thin rule down the edge of the half that lies before the fold. */
internal fun Modifier.foldRule(): Modifier {
    val rule = Hairline
    return drawBehind {
        val thin = 1.dp.toPx()
        drawRect(rule, Offset(if (layoutDirection == LayoutDirection.Rtl) 0f else size.width - thin, 0f), Size(thin, size.height))
    }
}

/**
 * The library on an opened phone. Before the fold stand the book being read, the last notebook and
 * every place books are kept in; after it the books of the place that is chosen, so a shelf is
 * looked into without the list of them going away.
 */
@Composable
internal fun PhoneFoldLibrary(state: UiState, supportedFormats: String, part: @Composable () -> Unit) {
    val shelf = phoneShelf(state)
    if (shelf.first) return PhoneSideFirstBook(supportedFormats)
    val open = state.openBooks()
    val strip = state.stripBooks()
    val place = rememberStripPlace(strip)
    RememberReading(state, strip.firstOrNull()?.id)
    FoldHalves(
        Modifier.fillMaxSize(),
        first = {
            Column(Modifier.fillMaxSize().foldRule().testTag("fold-places")) {
                if (LocalEInk.current) EInkHead(
                    tr("Kitaplık"), phoneTitle(26, 32, FontWeight.Black, -0.4), listOfNotNull(openButton(open.size).takeIf { open.size > 1 && !shelf.loading }),
                    height = 60.dp, start = 18.dp, end = if (open.size > 1) 8.dp else 18.dp,
                ) else MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 18.dp, end = if (open.size > 1) 8.dp else 18.dp)) {
                    PhoneLibText(tr("Kitaplık"), 26, 32, FontWeight.Black, Modifier.weight(1f), maxLines = 1, spacing = -0.4)
                    if (open.size > 1 && !shelf.loading) PhoneOpenWord(open.size)
                }
                Column(Modifier.weight(1f).fillMaxWidth().padding(end = 1.dp).verticalScroll(rememberScrollState())) {
                    if (strip.isNotEmpty()) BandSpread(state, strip, Modifier.fillMaxWidth().height(296.dp), place) { held, at, spot ->
                        PhoneOpenStrip(held, at, Modifier.fillMaxSize()) {
                            PhoneSideNow(it, state.color, if (held.size > 1) openWords(state, it) else continueWords(state, it), stringResource(Res.string.phone_lib_continue), 112, 157, 23,
                                Modifier.fillMaxSize(), menu = true, side = 20, spot = spot)
                        }
                    }
                    PhoneLastNotebook(state)
                    Spacer(Modifier.height(8.dp))
                    PhoneFoldPlaces(state)
                }
            }
        },
        second = { if (state.inPart()) part() else PhoneFoldBooks(state, shelf) },
    )
}

/** Where the library's books are kept, each with how many; the one whose books are in view is marked. */
@Composable
private fun PhoneFoldPlaces(state: UiState) {
    val dispatch = LocalDispatch.current
    val source = state.s("lib.source", "all")
    val high = 52.dp
    PhoneLibRow(stringResource(Res.string.phone_lib_all_books), "set:lib.source:all", height = high, value = "${state.books.size + state.elsewhereShown.size}",
        chosen = !state.inPart())
    PhoneLibRow(stringResource(Res.string.lib_source_favorites), "set:lib.source:favorites", height = high, icon = "bookmark",
        value = "${state.books.count { it.favorite }}", chosen = source == "favorites")
    state.shelves.forEachIndexed { index, shelf ->
        PhoneLibRow(shelf.n, "", height = high, icon = "shelf", value = "${shelf.ids.size}", chosen = source == "shelves" && state.i("lib.shelf", -1) == index, onClick = {
            dispatch("set:lib.source:shelves")
            dispatch("shelf:$index")
        })
    }
    state.catalog?.folders.orEmpty().filter { it.parent == null }.forEach { folder ->
        PhoneLibRow(stringResource(Res.string.phone_lib_folder_name, folder.name), "", height = high, icon = "folder", value = "${folder.bookCount}",
            chosen = source == "folders" && state.s("lib.dir") == folder.id, onClick = {
                dispatch("set:lib.source:folders")
                dispatch("dir:${folder.id}")
            })
    }
    PhoneLibRow(tr("Yeni raf"), "sheet:newShelf", height = high, icon = "plus", last = true)
}

/** All the books, after the fold: how they are shown, the way to add one, and their covers. */
@Composable
private fun PhoneFoldBooks(state: UiState, shelf: PhoneShelfContents) {
    val now = state.stripBooks().firstOrNull()
    // The book being read stands before the fold and is not shown a second time among the covers.
    val narrowed = shelf.filtered.isNotEmpty()
    val shown = if (now == null || !shelf.covers || narrowed) shelf.books else shelf.books.filter { it.id != now.id }
    Column(Modifier.fillMaxSize()) {
        if (LocalEInk.current) EInkHead(
            stringResource(Res.string.lib_tab_books), phoneTitle(18, 22, FontWeight.ExtraBold),
            if (shelf.loading) emptyList() else listOf(sourceButton(tr("Sırala")), addButton(stringResource(Res.string.lib_home_add))),
            height = 60.dp, start = 18.dp, end = 10.dp, Modifier.testTag("home-top-bar"),
        ) else MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 18.dp, end = 10.dp).testTag("home-top-bar")) {
            PhoneLibText(stringResource(Res.string.lib_tab_books), 18, 22, FontWeight.ExtraBold, Modifier.weight(1f), maxLines = 1)
            if (!shelf.loading) {
                // The places themselves are before the fold, so this word is for how the books are shown.
                Box(Modifier.height(48.dp).testTag("home-source").action("sheet:source", role = Role.Button).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center) { PhoneLibText(tr("Sırala") + " ⌄", 15, 18, FontWeight.SemiBold, maxLines = 1) }
                MirroredRow(Modifier.height(48.dp).testTag("home-add").action("sheet:add", role = Role.Button).padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon("plus", Modifier.size(20.dp), Ink)
                    PhoneLibText(stringResource(Res.string.lib_home_add), 15, 18, FontWeight.Bold, maxLines = 1)
                }
            }
        }
        when {
            shelf.loading -> PhoneLoading()
            shelf.nothingLeft -> PhoneNoMatch(shelf.filtered, Modifier.fillMaxSize())
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val across = foldCoversAcross(maxWidth.value)
                Shelf(state, shown, if (shelf.covers) across else 1, { if (shelf.covers) PhoneCoverCell(it, state.color, Modifier, low = true) else PhoneBookRow(it, state.color) }) {
                    LazyColumn(Modifier.fillMaxSize(), state = shelfPlace(if (shelf.covers) "all" else "list"), contentPadding = PaddingValues(bottom = 16.dp)) {
                        item("notes") { PhoneShelfNotes(state, shelf.filtered) }
                        if (!shelf.covers) item("rule") { Spacer(Modifier.fillMaxWidth().height(1.dp).background(Hairline)) }
                        if (shelf.books.isEmpty()) item("none") {
                            PhoneLibText(stringResource(Res.string.lib_empty), 15, 22, FontWeight.Normal, Modifier.padding(horizontal = 18.dp, vertical = 16.dp))
                        }
                        if (shelf.covers) items(shown.chunked(across), key = { "row-${it.first().id}" }) { row ->
                            PhoneCoverRow(row, across, 16, end = 18, between = 11f) { PhoneCoverCell(it, state.color, Modifier.weight(1f).onShelf(it), low = true) }
                        } else items(shown, key = { it.id }) { Box(Modifier.onShelf(it)) { PhoneBookRow(it, state.color) } }
                    }
                }
            }
        }
    }
}

/** How many covers stand in a row of [width] after the fold: three on half of an opened phone, as many more as there is room for. */
internal fun foldCoversAcross(width: Float): Int = ((width - 36f + 11f + 4f) / (93f + 11f)).toInt().coerceAtLeast(2)

/** The settings on an opened phone: the list of pages before the fold, under its search, and the open page after it. */
@Composable
internal fun PhoneFoldSettings(pages: @Composable () -> Unit, head: @Composable () -> Unit, page: @Composable () -> Unit) = FoldHalves(
    Modifier.fillMaxSize(),
    first = { Column(Modifier.fillMaxSize().foldRule().padding(end = 1.dp)) { pages() } },
    second = {
        Column(Modifier.fillMaxHeight().fillMaxWidth()) {
            head()
            page()
        }
    },
)
