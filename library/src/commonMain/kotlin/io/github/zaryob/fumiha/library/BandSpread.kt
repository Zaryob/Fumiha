package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.hypot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/*
 * The band of the book being read, when that is another book than the band last showed: the new
 * book's band comes out from under its cover in a growing circle, over the old book's.
 */

/** The books a band showed, and which of them stood in front. */
internal data class BandShown(val books: List<DemoBook>, val front: Int = 0) {
    val book: DemoBook? get() = books.getOrNull(front)
}

/**
 * The band that still lies under the new one when the book read last is [now], or null where the
 * new one is simply there: nothing was shown before, the same book was read last then, it is the one
 * the strip was turned to, or the book in front is not among the library's own any more.
 */
internal fun bandLeaving(shown: BandShown?, now: Int?, known: (Int) -> Boolean): BandShown? {
    val front = shown?.book?.id ?: return null
    return shown.takeIf { now != null && it.books.first().id != now && front != now && known(front) }
}

/** How far the new band reaches from the middle of its cover at [part] of the way: from behind the cover to past the farthest corner. */
internal fun spreadReach(begin: Float, width: Float, height: Float, part: Float): Float =
    begin + (hypot(width, height) - begin).coerceAtLeast(0f) * part

/** What the library's band and its marks last showed. Kept while a book is read, when the library is not on the screen. */
private object BandMemory {
    var shown by mutableStateOf<BandShown?>(null)

    /** The book whose cloth the library's marks last had; null while they had a notebook's. */
    var marks by mutableStateOf<Int?>(null)

    /** A band is on the screen and changes, or is about to. */
    var playing = false
}

private fun UiState.has(id: Int): Boolean = books.any { it.id == id } || recent.any { it.id == id }

/**
 * The cloth of the library's marks. While the band still changes they keep the one they had, and
 * take the new book's as the band is done.
 */
@Composable
internal fun libraryMarks(state: UiState): Cloth? {
    val now = state.recent.firstOrNull()?.id
    val books = state.s("screen") != "notes"
    val leaving by remember(state, now) { derivedStateOf { bandLeaving(BandMemory.shown, now, state::has) != null } }
    val changes = LocalMotion.current && state.s("screen") == "library" && leaving
    LaunchedEffect(now, books, changes) {
        // A page without the band, or with it scrolled away, has nothing to wait for.
        if (changes) do repeat(BAND_FRAMES) { withFrameNanos { } } while (BandMemory.playing)
        BandMemory.marks = now.takeIf { books }
    }
    val kept = BandMemory.marks?.takeIf { changes && it != now && state.has(it) }
    return if (kept != null) bookCloth(kept) else libraryCloth(state)
}

/**
 * The place of the band. [band] draws it for the books it is given, with the strip's place among
 * them and the name its cover is kept under. The old band only lies there to be covered: it takes
 * no touch and is not read out.
 */
@Composable
internal fun BandSpread(
    state: UiState, books: List<DemoBook>, modifier: Modifier = Modifier, place: PagerState = rememberPagerState { books.size },
    spot: String = "strip", begin: Dp = 70.dp, band: @Composable (List<DemoBook>, PagerState, String) -> Unit,
) {
    val now = books.first().id
    val old = if (LocalMotion.current) bandLeaving(BandMemory.shown, now, state::has) else null
    val front = place.currentPage.coerceIn(books.indices)
    if (old == null) SideEffect { BandMemory.shown = BandShown(books, front) }
    // Below zero the new band is not seen yet.
    val part = remember(now, old != null) { Animatable(-1f) }
    val covers = LocalCatalogCovers.current
    LaunchedEffect(now, old != null) {
        if (old == null) return@LaunchedEffect
        BandMemory.playing = true
        try {
            // A book being opened from here is read last at once, but its band is for the way back.
            // One coming back lands on the band first, and the colour spreads from under it.
            snapshotFlow { BookOpening.opening == null && BookClosing.flight?.landed != false }.first { it }
            // The colour comes out of the cover, so the cover has to be there, and its cloth known.
            withTimeoutOrNull(COVER_WAIT_MS) { covers?.load(now) }
            repeat(2) { withFrameNanos { } }
            part.snapTo(0f)
            // A touch lays the new band out whole.
            if (LibraryEffects.orTouch { part.animateTo(1f, tween(Motion.LONG, easing = Motion.Standard)) }) part.snapTo(1f)
        } finally {
            BandMemory.playing = false
            // Left half way, the new book has been seen all the same.
            if (part.value >= 0f) BandMemory.shown = BandShown(books)
        }
    }
    val at = remember { BandPlace() }
    Box(modifier.onGloballyPositioned { at.corner = it.positionInWindow() }, propagateMinConstraints = true) {
        if (old != null) Box(Modifier.matchParentSize().clearAndSetSemantics { }, propagateMinConstraints = true) {
            band(old.books, rememberPagerState(old.front) { old.books.size }, "leaving")
        }
        Box(
            Modifier.drawWithContent {
                if (old == null) return@drawWithContent drawContent()
                if (part.value < 0f) return@drawWithContent
                val from = BookOpening.coverAt(now, spot)?.takeIf { it.width > 0f }?.center?.minus(at.corner) ?: Offset(begin.toPx(), size.height / 2)
                val circle = Path().apply { addOval(Rect(from, spreadReach(begin.toPx(), size.width, size.height, part.value))) }
                clipPath(circle) { this@drawWithContent.drawContent() }
            },
            propagateMinConstraints = true,
        ) { band(books, place, spot) }
    }
}

/** Whether a band is changing, or about to: a cover that has landed on it stays until it has. */
internal fun bandChanges(): Boolean = BandMemory.playing

/** Where the band stands in the window. */
private class BandPlace {
    var corner = Offset.Zero
}

/** How many frames a band has to come on the screen: a list that goes up to it needs two. */
private const val BAND_FRAMES = 4

/** How long the old band stays for the new book's cover, which is read again on coming back. */
private const val COVER_WAIT_MS = 300L
