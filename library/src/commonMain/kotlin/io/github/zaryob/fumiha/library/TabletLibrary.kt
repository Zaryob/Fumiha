package io.github.zaryob.fumiha.library

import androidx.compose.material3.Text
import androidx.compose.foundation.layout.widthIn
import io.github.zaryob.fumiha.core.ui.UiFont
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.EmptyStateWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Path
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.drawsColour
import androidx.compose.ui.layout.Layout
import io.github.zaryob.fumiha.core.ui.EmptyState
import io.github.zaryob.fumiha.core.ui.EmptyStateButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.TrackColour
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.printedCloth
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import org.jetbrains.compose.resources.stringResource

// What the library looks like on a tablet: the size of its covers, and its colours, or shadow where
// the screen has one. A part has the same size and place on every tablet, e-ink or not.

/** The book being read, on the band at the top of a tablet's home. */
internal val TABLET_HERO_BOOK = DpSize(73.dp, 102.5.dp)

/** One of the other open books on that band. */
internal val TABLET_OPEN_BOOK = DpSize(53.9.dp, 75.6.dp)

/** The room between two of them. */
private val OPEN_BOOK_GAP = 8.8.dp

/** How many of them the band shows at most. */
private const val OPEN_BOOKS_MOST = 3

/** The room between the parts of the band: the book's words, the open books, the notebook. */
internal val HERO_GAP = 24.dp

/** How far before the notebook's card its cloth begins while the open books stand before it. */
internal val HERO_SEAM_WITH_OPEN = 15.7.dp

/** The least width the words of the book being read keep beside the open books. */
private val HERO_WORDS_LEAST = 240.dp

/** How wide [count] open books stand side by side. One keeps the room of two, for the words over it. */
internal fun openBooksWidth(count: Int): Dp = maxOf(count, 2).let { TABLET_OPEN_BOOK.width * it + OPEN_BOOK_GAP * (it - 1) }

/**
 * How wide the card of the book being read is on a band [inner] wide that has [open] books after
 * it. What the open books leave is shared with the [notebook]'s card, 1.35 to 1.
 */
internal fun heroBookWidth(inner: Dp, open: Int, notebook: Boolean): Dp {
    val left = inner - openBooksWidth(open) - HERO_GAP
    return if (notebook) (left - HERO_GAP * 2 - 1.dp) * (1.35f / 2.35f) else left
}

/** How many of [open] books the band shows: as many as leave the words of the book being read their room, three at most. */
internal fun openBooksShown(inner: Dp, open: Int, notebook: Boolean): Int =
    (minOf(open, OPEN_BOOKS_MOST) downTo 1).firstOrNull { heroBookWidth(inner, it, notebook) >= HERO_WORDS_LEAST } ?: 0

/**
 * The other open [books] on the band of the book being read: their covers side by side under a
 * word that says what they are. A touch goes to that book, which opens from its cover here, and
 * lands on it again when it is closed while it still stands here.
 */
@Composable
internal fun HeroOpenBooks(books: List<DemoBook>, color: Boolean, spot: String, cloth: Cloth) {
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    val place = "$spot-open"
    Column(Modifier.width(openBooksWidth(books.size)).testTag("home-open-books"), verticalArrangement = Arrangement.spacedBy(5.3.dp)) {
        LibraryText(stringResource(Res.string.phone_lib_open_books), size = 13, color = cloth.words, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(OPEN_BOOK_GAP)) {
            books.forEach { book ->
                val said = stringResource(Res.string.lib_open_book_go, book.t)
                Box(
                    Modifier.size(TABLET_OPEN_BOOK).semantics { contentDescription = said }.clickable(
                        interactionSource = null, indication = pressTone(), role = Role.Button,
                    ) {
                        BookOpening.start(book, color, images, place)
                        dispatch("open:${book.id}")
                    },
                ) {
                    BookCover(book, color, with(BookOpening) { Modifier.fillMaxSize().coverPlace(book.id, place, ground = cloth.color) }, tiny = true, padding = 4.dp)
                }
            }
        }
    }
}

/**
 * How large a book's cover is drawn where [width] by [height] is kept for it: all of it on a phone,
 * and a little less on a tablet, which leaves room round the cover for its shadow.
 */
@Composable
internal fun coverSize(width: Dp, height: Dp): DpSize =
    DpSize(width, height).let { if (tabletLayout()) tabletCover(it) else it }

/** The rule behind [coverSize] on a tablet. */
internal fun tabletCover(room: DpSize): DpSize = DpSize(room.width * 0.87f, room.height * 0.875f)

/**
 * The cloth under the book being read and under the last notebook: with the [pattern] of its cover
 * printed on it on a tablet, and plain elsewhere.
 */
@Composable
internal fun Modifier.heroCloth(cloth: Cloth?, pattern: String, before: Dp, after: Dp): Modifier =
    if (cloth != null && tabletLayout()) printedCloth(cloth, pattern, before, after) else clothField(cloth, before, after)

/** How far the book's cloth goes on under the line between the two cards, so that none shows between the cloths of a tablet. */
@Composable
internal fun clothSeam(): Dp = if (tabletLayout()) 1.dp else 0.dp

/** The frame of a folder's or a shelf's tile, a grey a little stronger than a rule's on a tablet. */
@Composable
internal fun tileFrame(): Color = if (tabletLayout()) HairlineStrong.copy(alpha = 0.65f) else Ink

/** How high the tile of a folder or a shelf is, without the name under it. */
private val TILE_HEIGHT = 149.8.dp

/** A cover on such a tile, and how far the next one stands after it: each lies over a part of the one before. */
private val TILE_COVER = DpSize(66.1.dp, 92.3.dp)
private val TILE_COVER_STEP = 46.1.dp

/**
 * The folders or the shelves of a tablet's library, [columns] to a row: each a grey tile with the
 * covers of its first books and a band of cloth at its foot, and its name and count under the tile.
 * The last of [tiles] makes a new one, and stands in a dashed frame.
 */
@Composable
internal fun TabletTileGrid(tiles: List<LibraryTile>, columns: Int, pad: Dp, gap: Dp, color: Boolean) {
    Column(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 12.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
                row.forEach { tile ->
                    val name = if (tile.translate) tr(tile.title) else tile.title
                    if (tile.count == null) NewTile(name, tile.action, Modifier.weight(1f))
                    else HeldTile(name, tile.count, tile.covers, tile.action, color, Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The tile of a folder or a shelf that is there. */
@Composable
private fun HeldTile(name: String, count: Int, covers: List<DemoBook>, action: String, color: Boolean, modifier: Modifier) {
    Column(modifier.action(action)) {
        Box(Modifier.fillMaxWidth().height(TILE_HEIGHT).background(PaperTint).eInkFrame(1.dp).clipToBounds()) {
            covers.forEachIndexed { index, book ->
                BookCover(book, color, Modifier.offset(16.dp + TILE_COVER_STEP * index, 18.dp).size(TILE_COVER), tiny = true, padding = 5.dp)
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(13.9.dp).background(Accent))
        }
        Spacer(Modifier.height(9.dp))
        LibraryText(name, size = 16, bold = true, maxLines = 1)
        LibraryText(bookCount(count), size = 14, color = InkSecondary, maxLines = 1)
    }
}

/** The tile that makes a new folder or shelf: a plus and the word, in a dashed frame as high as the other tiles. */
@Composable
private fun NewTile(name: String, action: String, modifier: Modifier) {
    val line = if (castsShadow) HairlineStrong else Ink
    Column(
        modifier.height(TILE_HEIGHT).drawBehind {
            val thick = 1.74.dp.toPx()
            drawRect(
                line, Offset(thick / 2, thick / 2), Size(size.width - thick, size.height - thick),
                style = Stroke(thick, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
        }.action(action).padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.9.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon("plus", Modifier.size(26.dp), Ink)
        LibraryText(name, size = 16, bold = true, maxLines = 1)
    }
}

/** The frame of a chosen cover on a tablet: a line of [cloth] round it, a little off its edge, over its shadow. */
internal fun Modifier.chosenFrame(chosen: Boolean, cloth: Color): Modifier = if (!chosen) this else drawWithContent {
    drawContent()
    val thick = 3.dp.toPx()
    val off = 2.1.dp.toPx() + thick / 2
    drawRect(cloth, Offset(-off, -off), Size(size.width + 2 * off, size.height + 2 * off), style = Stroke(thick))
}

/**
 * The mark of a cover while books are being chosen on a tablet: round, empty until its book is
 * [chosen] and then filled with the cloth, a tick in it. E-ink frames it in black either way.
 */
@Composable
internal fun SelectionMark(chosen: Boolean, modifier: Modifier = Modifier) {
    val fill = if (chosen) Accent else Paper
    val frame = if (!castsShadow) Ink else if (chosen) Color.White else InkTertiary
    val tick = if (drawsColour) Color.White else Paper
    Canvas(modifier.size(32.dp).then(if (castsShadow) Modifier.shadow(3.dp, CircleShape) else Modifier)) {
        val line = 2.5.dp.toPx()
        drawCircle(fill)
        drawCircle(frame, size.minDimension / 2 - line / 2, style = Stroke(line))
        if (!chosen) return@Canvas
        // The tick as it is drawn in a square of 18, which stands in the middle of the mark.
        val step = 1.dp.toPx()
        val from = (size.minDimension - 18 * step) / 2
        fun at(x: Float, y: Float) = Offset(from + x * step, from + y * step)
        drawPath(
            Path().apply {
                at(3f, 9.5f).let { moveTo(it.x, it.y) }
                at(7.2f, 13.5f).let { lineTo(it.x, it.y) }
                at(15f, 4.8f).let { lineTo(it.x, it.y) }
            },
            tick, style = Stroke(3 * step),
        )
    }
}

/** How far above the middle of its room an empty library's words stand. */
private val EMPTY_LIFT = 64.dp

/** Where what is [height] high begins in a [room], [lift] above the middle and never above the room's head. */
internal fun emptyStateTop(room: Int, height: Int, lift: Int): Int = ((room - height) / 2 - lift).coerceAtLeast(0)

/**
 * The place of what an empty library says: across the middle, and [lift] above it down the room.
 * What is said [under] it hangs below and moves nothing: the rest stands where it stands without it.
 */
@Composable
internal fun EmptyLibraryPlace(lift: Dp = EMPTY_LIFT, under: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) =
    Layout({
        Box { content() }
        if (under != null) Box { under() }
    }, Modifier.fillMaxSize().padding(horizontal = 24.dp)) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val said = measurables.first().measure(loose)
        val below = measurables.getOrNull(1)?.measure(loose)
        layout(constraints.maxWidth, constraints.maxHeight) {
            val top = emptyStateTop(constraints.maxHeight, said.height, lift.roundToPx())
            said.place((constraints.maxWidth - said.width) / 2, top)
            below?.place((constraints.maxWidth - below.width) / 2, top + said.height + UNDER_EMPTY.roundToPx())
        }
    }

/** The room between what an empty library says and a sentence under it. */
private val UNDER_EMPTY = 18.dp

/**
 * A tablet's library before its first book: while it is [loading] the shelf's picture and a word,
 * and then how to begin and the ways to, [underSky] where the picture of the birds stands over them.
 */
@Composable
internal fun TabletFirstRun(loading: Boolean, underSky: Boolean, supportedFormats: String) =
    EmptyLibraryPlace(
        if (underSky) 0.dp else EMPTY_LIFT,
        // Android alone keeps a folder from being chosen, and says so where the folder is asked for.
        under = if (loading || libraryOnIos) null else ({
            Text(stringResource(Res.string.catalog_downloads_note), Modifier.widthIn(max = EmptyStateWidth), color = InkSecondary,
                fontSize = 14.sp, lineHeight = 20.sp, fontFamily = UiFont, textAlign = TextAlign.Center)
        }),
    ) {
        if (loading) EmptyState(stringResource(Res.string.catalog_loading), picture = { EmptyShelfPicture() }, room = null)
        else EmptyState(
            stringResource(Res.string.catalog_empty), line = supportedFormats, room = null,
            buttons = {
                EmptyStateButton(stringResource(Res.string.catalog_add_folder), "catalog:import", main = true)
                EmptyStateButton(stringResource(Res.string.catalog_choose_book_file), "catalog:openFile")
                // A quiet way in for a new reader; it starts nothing by itself.
                EmptyStateButton(stringResource(Res.string.catalog_tour_button), "tour")
            },
        )
    }

/** Why a tablet's library has no books to show. */
internal enum class NoBooks { Shelves, Favourites, Filter, Shelf, Folder, Library }

/**
 * [names] as they are said in a row: the last joined to the others by [and], and those among
 * themselves by [comma]. Both say where the two parts go with %1$s and %2$s.
 */
internal fun namedInARow(names: List<String>, and: String, comma: String): String {
    fun String.with(first: String, second: String) = replace("%1\$s", first).replace("%2\$s", second)
    if (names.size < 2) return names.firstOrNull().orEmpty()
    return and.with(names.dropLast(1).reduce { said, name -> comma.with(said, name) }, names.last())
}

/** A sentence that stands as a heading: without the stop at its end. */
private fun String.asHeading(): String = trimEnd('.', '。')

/**
 * What a tablet's library says where it has no books to show, and [why]. Where a choice left none,
 * it names what was [chosen]; [newShelf] is what makes the first shelf.
 */
@Composable
internal fun TabletNoBooks(why: NoBooks, chosen: List<String> = emptyList(), newShelf: String = "") = EmptyLibraryPlace {
    when (why) {
        NoBooks.Shelves -> EmptyState(
            stringResource(Res.string.lib_shelves_none), line = stringResource(Res.string.lib_shelves_none_line), room = null,
            picture = { EmptyShelfPicture() },
            buttons = { EmptyStateButton(tr("Yeni raf"), newShelf, main = true) },
        )
        NoBooks.Favourites -> EmptyState(
            stringResource(Res.string.lib_favorites_none), line = stringResource(Res.string.lib_favorites_none_line), room = null,
            picture = { EmptyFavouritesPicture() },
        )
        NoBooks.Filter -> {
            val quoted = chosen.map { stringResource(Res.string.lib_filter_quoted, it) }
            val row = namedInARow(quoted, stringResource(Res.string.lib_filter_and), stringResource(Res.string.lib_filter_comma))
            EmptyState(
                stringResource(Res.string.lib_filter_none), room = null,
                line = if (quoted.isEmpty()) "" else stringResource(if (quoted.size == 1) Res.string.lib_filter_none_one else Res.string.lib_filter_none_many, row),
                picture = { EmptyFilterPicture() },
                buttons = { EmptyStateButton(tr("Filtreleri temizle"), "clearf") },
            )
        }
        NoBooks.Shelf -> EmptyState(stringResource(Res.string.lib_shelf_empty).asHeading(), picture = { EmptyShelfPicture() }, room = null)
        NoBooks.Folder -> EmptyState(tr("Bu klasörde gösterilecek dosya yok.").asHeading(), picture = { EmptyShelfPicture() }, room = null)
        NoBooks.Library -> EmptyState(stringResource(Res.string.lib_empty).asHeading(), picture = { EmptyShelfPicture() }, room = null)
    }
}

/** The box of an empty library where it is not laid out as a tablet's: raised where it offers a way in, and only framed while books are [loading]. */
@Composable
internal fun Modifier.firstRunBox(loading: Boolean): Modifier =
    if (loading) background(Paper).border(1.5.dp, tileFrame()) else raisedBox(1.5.dp)

/** The track a book's progress runs on in its card. */
@Composable
internal fun Modifier.progressTrack(): Modifier =
    if (tabletLayout()) background(TrackColour) else background(Paper).border(1.dp, Ink)

/** The ground of an answer in the window of a nearby device. */
@Composable
internal fun Modifier.answerFrame(): Modifier = if (tabletLayout()) plane() else border(2.dp, Ink)

/** The fields of the catalogue: grey planes on a tablet, with a line of cloth round the one being written in. */
@Composable
internal fun catalogFieldColours(): TextFieldColors =
    if (!tabletLayout()) OutlinedTextFieldDefaults.colors()
    else OutlinedTextFieldDefaults.colors(
        focusedContainerColor = PaperTint,
        unfocusedContainerColor = PaperTint,
        disabledContainerColor = PaperTint,
        focusedBorderColor = Accent,
        unfocusedBorderColor = Color.Transparent,
        disabledBorderColor = Color.Transparent,
        focusedLabelColor = Ink,
        unfocusedLabelColor = InkSecondary,
        cursorColor = Accent,
    )
