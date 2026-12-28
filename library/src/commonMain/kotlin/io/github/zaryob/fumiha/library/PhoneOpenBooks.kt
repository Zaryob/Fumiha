package io.github.zaryob.fumiha.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.openBooks
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The books kept open, in a phone's library: the strip they stand on side by side, the word that
 * says how many there are, and the list that word opens.
 */

/** How much of the next open book shows beside the one in front. */
private val StripPeek = 44.dp

/** Which open book stands in front. The strip begins again at the book read last whenever that is another one. */
@Composable
internal fun rememberStripPlace(books: List<DemoBook>): PagerState {
    val place = rememberPagerState { books.size }
    val first = books.firstOrNull()?.id
    LaunchedEffect(first) { if (place.currentPage != 0) place.scrollToPage(0) }
    return place
}

/** The book a sideways stroke of [moved] brings to the front, where the strip does not follow the finger; the one in [front] stays when it is short. */
internal fun stripStep(front: Int, count: Int, moved: Float, least: Float, rightToLeft: Boolean): Int {
    if (moved > -least && moved < least) return front
    val onward = (moved < 0) != rightToLeft
    return (front + if (onward) 1 else -1).coerceIn(0, (count - 1).coerceAtLeast(0))
}

/**
 * The open books side by side, each on its own cloth, with the edge of the next one showing. A
 * touch on what shows of another brings it to the front; [card] draws one book. On e-ink the strip
 * goes from book to book at once, without following the finger.
 */
@Composable
internal fun PhoneOpenStrip(books: List<DemoBook>, place: PagerState, modifier: Modifier, peek: Dp = StripPeek, card: @Composable (DemoBook) -> Unit) {
    val only = books.singleOrNull()
    if (only != null) return Box(modifier) { card(only) }
    val front = place.currentPage.coerceIn(books.indices)
    val scope = rememberCoroutineScope()
    val moves = LocalMotion.current
    val still = LocalEInk.current
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bring: (Int) -> Unit = { index -> scope.launch { if (moves) place.animateScrollToPage(index) else place.scrollToPage(index) } }
    val stroke = if (!still) Modifier else Modifier.pointerInput(books.size, rightToLeft) {
        var moved = 0f
        detectHorizontalDragGestures(
            onDragStart = { moved = 0f },
            onDragEnd = {
                val next = stripStep(place.currentPage, books.size, moved, 32.dp.toPx(), rightToLeft)
                if (next != place.currentPage) bring(next)
            },
        ) { change, by ->
            change.consume()
            moved += by
        }
    }
    // The cloth in front lies under the whole strip, so that it goes on beside an iPhone's camera.
    val cloth = bookCloth(books[front].id)
    HorizontalPager(
        place, modifier.wovenCloth(cloth.color, cloth.words).testTag("home-open-strip").then(stroke),
        pageSize = object : PageSize {
            override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int): Int = (availableSpace - peek.roundToPx()).coerceAtLeast(1)
        },
        userScrollEnabled = !still, key = { index -> books.getOrNull(index)?.id ?: -1 - index },
    ) { index ->
        val book = books.getOrNull(index) ?: return@HorizontalPager
        Box(Modifier.fillMaxWidth()) {
            card(book)
            // What shows of a book that is not in front is one thing to touch, whatever of it that is.
            if (index != front) {
                val forward = stringResource(Res.string.phone_lib_open_bring, book.t)
                Box(Modifier.matchParentSize().semantics { contentDescription = forward }
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.Button) { bring(index) })
            }
        }
    }
}

/** How many books are open, and the way to their list. */
@Composable
internal fun PhoneOpenWord(count: Int, side: Int = 10) {
    val about = pluralStringResource(Res.plurals.phone_lib_open_about, count, count)
    Box(
        Modifier.height(48.dp).testTag("home-open").semantics { contentDescription = about }.action("sheet:open", role = Role.Button).padding(horizontal = side.dp),
        contentAlignment = Alignment.Center,
    ) { PhoneLibText(stringResource(Res.string.phone_lib_open_count, count) + " ⌄", 15, 18, FontWeight.Bold, maxLines = 1) }
}

/** The open books as a list: a touch opens one where it was left, its cross closes it and leaves it in the library. */
@Composable
internal fun PhoneOpenRows(state: UiState) {
    val books = state.openBooks()
    books.forEachIndexed { index, book ->
        val shut = stringResource(Res.string.phone_lib_open_shut, book.t)
        MirroredRow(Modifier.fillMaxWidth().heightIn(min = 66.dp).then(if (index == books.lastIndex) Modifier else Modifier.bottomRule(1.dp, Hairline)).padding(end = 8.dp)) {
            MirroredRow(
                Modifier.weight(1f).testTag("open-book-${book.id}")
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = phoneOpening(book, state.color, "list"))
                    .padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BookCover(book, state.color, with(BookOpening) { Modifier.size(34.dp, 48.dp).coverPlace(book.id, "list") }, tiny = true, padding = 3.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PhoneLibText(book.t, 16, 21, FontWeight.SemiBold, maxLines = 2)
                    PhoneLibText(openWords(state, book), 13, 18, FontWeight.Normal, maxLines = 1)
                }
            }
            Box(
                Modifier.size(44.dp, 48.dp).testTag("open-book-shut-${book.id}").semantics { contentDescription = shut }.action("tabclose:${book.id}", role = Role.Button),
                contentAlignment = Alignment.Center,
            ) { Icon("close", Modifier.size(20.dp), Ink) }
        }
    }
}
