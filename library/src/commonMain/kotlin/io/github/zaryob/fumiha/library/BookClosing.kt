package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.toSize
import io.github.zaryob.fumiha.core.ui.LeftPage
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState

/** What is on the screen as far as a closing book is concerned: the [book] whose page is open, if one is, and the [screen]. */
internal data class BookSpot(
    val book: Int?, val screen: String,
    /** The screen was opened over the book, which is gone back to from it. */
    val overBook: Boolean = false,
    /** The open book is read from right to left, so its cover turns on the right. */
    val boundRight: Boolean = false,
    /** What the library shows of itself: a step back within it ends the closing too. */
    val within: String = "",
)

internal fun UiState.bookSpot(): BookSpot {
    val screen = s("screen")
    // A finished book has closed already, before it is left.
    val open = screen == "reader" && catalog != null && !b("r.err") && !b("r.loading") && !b("r.finished")
    return BookSpot(i("r.book").takeIf { open && it > 0 }, screen, "reader" in strings("stack"), open && rightToLeft,
        within = listOf("lib.source", "lib.dir", "lib.shelf", "sheet").joinToString("/") { value(it).toString() })
}

/** The screens a book is left for with its cover closing: those that show books. */
private val SHELVES = setOf("library", "search", "stats", "profile")

/** Whether the cover closes when the screen goes from [was] to [now]: not on the way to a notebook, to another book, or to a page over this one. */
internal fun bookCloses(was: BookSpot, now: BookSpot): Boolean =
    was.book != null && now.book == null && now.screen in SHELVES && !now.overBook

/** The opening's own length: the cover shuts and goes back to its place in the time it took to come. */
internal const val BOOK_CLOSING_MS = OPENING_MS

// The opening's own shares, played the other way: the cover turns back over the turn it made, and
// reaches its place after the grow it made. On a wide screen the inside of the cover comes back on
// the left page before it lifts from there.
// TURN_FROM_MS / OPENING_MS, TURN_MS / OPENING_MS and GROW_MS / OPENING_MS of the opening.
private const val TURN_FROM_SHARE = 0.22f
private const val TURN_SHARE = 0.78f
private const val GROW_SHARE = 0.8f
/** How far into the closing the cover's place in the library is taken, before it begins to shrink into it. */
private const val PLACE_FROM = 0.1f

/** A closing cover at one moment: how much of the window it still fills ([grown]), how far it is [turned], and how much of it is [shown]. */
internal class BookCoverMoment(val grown: Float, val turned: Float, val lining: Float, val down: Boolean, val shown: Float)

/**
 * The cover of a closing book that has [gone] so much of its way. The opening, played the other way:
 * at each moment the cover stands where it stood when the book opened at the same distance from the
 * end. Where no cover on the screen waits for it ([lands] is false) it shuts where it is and fades.
 */
internal fun bookClosingAt(gone: Float, wide: Boolean, lands: Boolean): BookCoverMoment {
    // The moment of the opening this one undoes.
    val opening = 1f - gone
    val turning = ((opening - TURN_FROM_SHARE) / TURN_SHARE).coerceIn(0f, 1f)
    val down = wide && turning >= LAID_DOWN
    return BookCoverMoment(
        grown = if (lands) Motion.Standard.transform((opening / GROW_SHARE).coerceAtMost(1f)) else 1f,
        turned = Motion.Standard.transform(if (wide) (turning / LAID_DOWN).coerceAtMost(1f) else turning),
        lining = if (down) ((1f - turning) / (1f - LAID_DOWN)).coerceIn(0f, 1f) else 1f,
        down = down,
        shown = if (lands) 1f else 1f - part(gone, TURN_SHARE, 1f),
    )
}

/**
 * A book's cover closing over its page as the book is left, and going back to the book's place in the
 * library. Whatever was touched to leave it, this sees only that the page went: [BookOpeningOverlay]
 * tells it, and plays what it starts.
 */
internal object BookClosing {
    class Flight(val book: DemoBook, val boundRight: Boolean) {
        private val place = CoverLanding { BookOpening.places.at(book.id)?.bounds }

        // The place is taken as the cover sets out, before it shrinks into it.
        fun landing(gone: Float): Rect? = place.at(chosen = gone > PLACE_FROM)

        /** The cover lies in its place. It stays there while the band under it takes the book's colour. */
        var landed by mutableStateOf(false)
    }

    var flight by mutableStateOf<Flight?>(null)
        private set

    /** The library's covers, for a cover drawn over it. */
    var images by mutableStateOf<CatalogCovers?>(null)

    /** The book now open is left without its cover. */
    var quiet = false

    fun moved(was: BookSpot, now: BookSpot, state: UiState, motion: Boolean) {
        // A finger that slid the page away has shown the way out already.
        val still = quiet || LeftPage.carried || !motion || BookOpening.opening != null || !bookCloses(was, now)
        quiet = false
        // The cover of a book just finished closes over the page that is kept here.
        if (state.s("screen") == "reader" && state.b("r.finished")) return end()
        val book = if (still) null else (state.books + state.recent).firstOrNull { it.id == was.book }
        if (book == null) {
            end()
            LeftPage.forget()
            return
        }
        LeftPage.leave()
        // A view of the system's leaves a hole in the page's picture there, through which its own picture is seen.
        if (libraryOnIos) LeftPage.picture.drawn?.layer?.compositingStrategy = CompositingStrategy.Offscreen
        flight = Flight(book, was.boundRight)
        BookOpening.places.lifted = book.id
    }

    fun end() {
        if (flight == null) return
        flight = null
        BookOpening.places.lifted = null
        LeftPage.forget()
    }
}

/** Plays the closing of a book over [state]'s screen. */
@Composable
internal fun BookClosingOverlay(state: UiState) {
    val motion = LocalMotion.current
    val spot = state.bookSpot()
    // Noticed while the new screen is being composed, so the cover is there from its first frame.
    val last = remember { arrayOf(spot) }
    if (last[0] != spot) {
        BookClosing.moved(last[0], spot, state, motion)
        last[0] = spot
    }
    val flight = BookClosing.flight ?: return
    if (!motion) return BookClosing.end()
    val gone = remember(flight) { Animatable(0f) }
    DisposableEffect(flight) { onDispose { if (BookClosing.flight === flight) BookClosing.end() } }
    LaunchedEffect(flight) {
        // A touch puts the book back in its place at once.
        val touched = LibraryEffects.orTouch { gone.animateTo(1f, tween(BOOK_CLOSING_MS, easing = LinearEasing)) }
        if (!touched && flight.landing(1f) != null) {
            flight.landed = true
            while (bandChanges()) withFrameNanos { }
        }
        if (BookClosing.flight === flight) BookClosing.end()
    }
    val window = LocalWindowInfo.current.containerSize
    if (window.width <= 0 || window.height <= 0) return
    val whole = window.toSize()
    val leftHalf = if (flight.boundRight) 1f else 0f
    // On an opened folding phone the cover comes down on the fold, as it went up from it.
    val seam = LocalWindowLayout.current.coverSeam(LocalDensity.current.density)
    val full = coverFlight(Rect.Zero, whole, 1f, 0f, leftHalf, seam).cover
    fun moment() = bookClosingAt(gone.value, opensFromMiddle(whole, seam), lands = flight.landing(gone.value) != null)
    fun place(): CoverFlight {
        val now = moment()
        return turnedCover(flight.landing(gone.value) ?: full, whole, now.grown, leftHalf, now.turned, now.lining, now.down, seam)
    }
    OverWindow(window) {
        Canvas(Modifier.fillMaxSize()) {
            val at = place()
            // Under a cover that is shut the page is not seen any more.
            if (at.turned > 0f) drawPageUnder(LeftPage.picture, at, full, LeftPage.shots)
        }
        val least = with(LocalDensity.current) { LEAST_COVER.toPx() }
        FlyingBookCover(
            flight.book, state.color, BookClosing.images, CoverPictures.of(flight.book.id), Size(least, least * COVER_RATIO), full.size,
            flight.boundRight, ::place, shown = { moment().shown },
        )
    }
}

/** The height of a cover in the library's bands and shelves for its width. */
private const val COVER_RATIO = 1.4f
