package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.PageCurl
import io.github.zaryob.fumiha.core.ui.PageCurlHost
import io.github.zaryob.fumiha.core.ui.rememberPageCurl
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.onLastPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The sheet the book's page is while paper is the chosen turn, for a page whose own view takes the touches; null otherwise. */
val LocalPageCurl = staticCompositionLocalOf<PageCurl?> { null }

/** The number that changes with every page of the book turned, in whatever way the book counts them. */
internal fun UiState.turnKey(): Int =
    // Where a chapter is one page of the book, "r.turns" counts the turns made inside it.
    // An EPUB on Android says where it is only after its page has turned; its turns are counted as they are made.
    if (value("r.turned") != null) i("r.turned") else i("r.page") + i("r.turns")

/**
 * Whether a finger that sets out sideways pulls the page over. A menu, a selection or a tool on the
 * page, a pen that is out and a voice reading aloud each keep the drag to what it means with them.
 */
internal fun UiState.fingerPullsPage(penOut: Boolean): Boolean =
    readerTouchEnabled() && !penOut && !b("r.pen.on") && !b("r.menu") && !b("r.tts") &&
        s("r.sel").isEmpty() && s("r.tool.mode").isEmpty() && !liveNoteOpen()

/** A PDF fitted to the width of its native view can scroll vertically but has no horizontal overflow. */
internal fun UiState.dragTurnsFixedPage(nativePdf: Boolean = false): Boolean =
    !b("r.pdf.select") && !b("r.pdf.cropSelect") && !b("r.pdf.regionSelect") &&
        (zoom() <= 1f || (nativePdf && s("r.pdf.zoom") == "width")) &&
        s("r.pdf.layout") !in listOf("columns", "comic", "custom", "split", "reflow") && i("r.pdf.grid") <= 1

/** The page of [state]'s book as a sheet of paper, where the reader chose that turn and it can be drawn from here. */
@Composable
internal fun rememberReaderCurl(state: UiState, fixed: Boolean, penOut: Boolean, dragTurnsPage: Boolean): PageCurl? {
    val now by rememberUpdatedState(state)
    val pen by rememberUpdatedState(penOut)
    val canDrag by rememberUpdatedState(dragTurnsPage)
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val host = remember(fixed) {
        PageCurlHost(
            mayTake = { now.fingerPullsPage(pen) && canDrag },
            turn = { delta -> dispatch("turn:$delta") },
            undo = { page, delta -> dispatch("unturn:${page - now.i("r.turns")}:$delta") },
            drawn = { pageDrawn(fixed) { now } },
            ends = { delta ->
                if (delta > 0) now.onLastPage() else fixed && now.i("r.page") <= 1
            },
        )
    }
    // Where the page is a view of the system's, a grid of small pages is not one, and changes at once.
    val sheet = !LocalPageTurnsItself.current || state.i("r.pdf.grid", 1) <= 1
    val on = state.catalog != null && sheet && state.s("r.turnAnim", "none") == "curl"
    return rememberPageCurl(state.i("r.book"), state.turnKey(), on, state.rightToLeft, host)
}

/** Waits until the page the book was just turned to is on the screen; false when the book had none. */
private suspend fun pageDrawn(fixed: Boolean, now: () -> UiState): Boolean {
    when {
        // A page of fixed size is drawn elsewhere and says when it is there.
        fixed && now().s("r.pdf.layout") != "reflow" ->
            withTimeoutOrNull(PAGE_COMES_MS) { snapshotFlow { now().let { it.i("r.inkPage") == it.i("r.page") } }.first { it } }
        now().value("r.turnAsked") != null -> {
            // Pages of vertical lines are asked one by one, and answer whether they moved.
            withTimeoutOrNull(PAGE_COMES_MS) { snapshotFlow { now().value("r.turnAsked") }.first { it != "asked" } }
            if (now().value("r.turnAsked") == "none") return false
            delay(PAGE_DRAW_MS)
        }
        else -> delay(PAGE_DRAW_MS)
    }
    withFrameNanos { }
    withFrameNanos { }
    return true
}

/** How long a page that is slow to come is waited for, under the one that was read. */
private const val PAGE_COMES_MS = 900L
/** How long a turned page takes to be drawn before the one over it moves, on a mid-range phone. */
private const val PAGE_DRAW_MS = 140L
