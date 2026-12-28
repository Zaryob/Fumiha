package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import io.github.zaryob.fumiha.core.ui.CoverPlace
import io.github.zaryob.fumiha.core.ui.KeptPicture
import io.github.zaryob.fumiha.core.ui.LeftPage
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.NotebookCovers
import io.github.zaryob.fumiha.core.ui.PageTouch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.keptIn
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.printedCloth
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookCover
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.launch

/** What is on the screen as far as a notebook's cover is concerned: the [notebook] whose page is open, if one is, and the [screen]. */
internal data class NotebookSpot(val notebook: String?, val screen: String)

internal fun UiState.notebookSpot(): NotebookSpot {
    val screen = s("screen")
    val shelf = screen == "notes" && b("notes.browse")
    val open = screen == "notes" && !shelf && catalog != null
    return NotebookSpot(s("notes.active").takeIf { open && it.isNotEmpty() }, if (shelf) "shelf" else screen)
}

internal enum class NotebookMove { OPENS, CLOSES, NONE }

/** What the cover does when the screen goes from [was] to [now]. Between a book and a notebook, and from one notebook to another, there is no cover. */
internal fun notebookMove(was: NotebookSpot, now: NotebookSpot): NotebookMove = when {
    was.screen == "reader" || now.screen == "reader" -> NotebookMove.NONE
    was.notebook == null && now.notebook != null -> NotebookMove.OPENS
    was.notebook != null && now.notebook == null -> NotebookMove.CLOSES
    else -> NotebookMove.NONE
}

/** The whole opening of a notebook whose page is ready in time, and its closing. */
internal const val NOTEBOOK_OPENING_MS = 1000
internal const val NOTEBOOK_CLOSING_MS = 600

// What each part of the cover does, as shares of the whole: first the band comes off, then the cover
// rises, and it turns on its hinge while it still does.
private const val BAND_OFF = 0.2f
private const val RISE_FROM = 0.1f
private const val RISE_TO = 0.82f
private const val TURN_FROM = 0.26f

/** The cover begins to turn this long after the touch, if the page is there by then, and turns for [NOTEBOOK_TURN_MS]. */
internal const val NOTEBOOK_TURN_FROM_MS = NOTEBOOK_OPENING_MS * 26 / 100
internal const val NOTEBOOK_TURN_MS = NOTEBOOK_OPENING_MS - NOTEBOOK_TURN_FROM_MS

/** A notebook's cover at one moment: its [band] off, the cover [grown] and [turning], each from 0 to 1, and how much of it is [shown]. */
internal class NotebookCoverMoment(val band: Float, val grown: Float, val turning: Float, val shown: Float)

/** The cover [at] a share of its opening. It turns by a time of its own, [turning], since it may have waited for the page. */
internal fun notebookOpeningAt(at: Float, turning: Float) =
    NotebookCoverMoment(part(at, 0f, BAND_OFF), Motion.Standard.transform(part(at, RISE_FROM, RISE_TO)), turning, 1f)

/**
 * The cover of a notebook that closes, [left] of the way from shut: the opening played backwards. Where
 * no cover on the screen waits for it ([lands] is false) it shuts where it is and fades.
 */
internal fun notebookClosingAt(left: Float, lands: Boolean): NotebookCoverMoment {
    val back = notebookOpeningAt(left, part(left, TURN_FROM, 1f))
    return if (lands) back else NotebookCoverMoment(back.band, 1f, back.turning, part(left, 0f, TURN_FROM))
}

/**
 * Where a closing cover comes down, as [seen] tells it. The place may be laid out late, or scrolled,
 * but once the cover has left the page and it is chosen the cover keeps to it.
 */
internal class CoverLanding(private val seen: () -> Rect?) {
    private var place: Rect? = null

    fun at(chosen: Boolean): Rect? {
        val now = seen()
        place = if (!chosen) now else place?.let { now ?: it }
        return place
    }
}

/**
 * A notebook opening from its cover and closing again. Whatever was touched to open or leave it, this
 * sees only that its page came or went: [BookOpeningOverlay] tells it, and plays what it starts.
 */
internal object NotebookOpening {
    class Flight(val notebook: StudyNotebookView, val opens: Boolean, val from: CoverPlace?) {
        val began = TimeSource.Monotonic.markNow()

        private val place = CoverLanding { NotebookCovers.places.at(notebook.id)?.bounds }

        fun landing(left: Float): Rect? = place.at(chosen = left < RISE_TO)
    }

    var flight by mutableStateOf<Flight?>(null)
        private set

    /** The notebook's page as it was last drawn, for its cover to close over. */
    val page = KeptPicture { flight?.opens == false }

    /** The pen or a finger on that page. */
    val touch = PageTouch()

    fun moved(was: NotebookSpot, now: NotebookSpot, state: UiState, motion: Boolean) {
        val move = notebookMove(was, now)
        val moving = flight
        // A page left before its cover was open is simply gone, and so is a cover left before it was shut.
        end()
        if (!motion || move == NotebookMove.NONE || move == NotebookMove.CLOSES && moving != null) return
        val id = (if (move == NotebookMove.OPENS) now.notebook else was.notebook) ?: return
        val notebook = state.studyNotebooks().firstOrNull { it.id == id } ?: return
        if (move == NotebookMove.OPENS) {
            val from = NotebookCovers.places.at(id)?.takeIf { it.bounds.width > 0f && it.bounds.height > 0f } ?: return
            NotebookCovers.pagesReady.clear()
            flight = Flight(notebook, opens = true, from = from)
        } else {
            flight = Flight(notebook, opens = false, from = null)
            NotebookCovers.places.lifted = id
        }
    }

    fun end() {
        if (flight != null) flight = null
        if (NotebookCovers.places.lifted != null) NotebookCovers.places.lifted = null
        BookOpening.shelf.letGo()
        page.letGo()
    }

}

/** Any touch here ends the opening or closing of a cover. It is only watched, never taken: the pen and the page get it all the same. */
@Composable
internal fun Modifier.endsCoverMotion(): Modifier = if (!LocalMotion.current) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            // A touch on what lies under the cover is meant for that: the cover is gone at once, and the touch goes on.
            if (event.type == PointerEventType.Press) {
                if (NotebookOpening.flight != null) NotebookOpening.end()
                BookClosing.end()
                BookSwipe.touched()
            }
            NotebookOpening.touch.touched(down = event.changes.any { it.pressed })
        }
    }
}

/** Keeps the notebook's page as it was last drawn, for its cover to close over. */
@Composable
internal fun Modifier.keptForClosing(): Modifier = keptIn(NotebookOpening.page, busy = NotebookOpening.touch::writing)

/** Plays the opening and the closing of a notebook over [state]'s screen. */
@Composable
internal fun NotebookOpeningOverlay(state: UiState) {
    val motion = LocalMotion.current
    val spot = state.notebookSpot()
    // Noticed while the new screen is being composed, so the cover is there from its first frame.
    val last = remember { arrayOf(spot) }
    if (last[0] != spot) {
        NotebookOpening.moved(last[0], spot, state, motion)
        last[0] = spot
    }
    val flight = NotebookOpening.flight ?: return
    if (!motion) return NotebookOpening.end()
    val elsewhere by rememberUpdatedState(state.b("notes.elsewhere"))
    val lead = remember(flight) { Animatable(if (flight.opens) 0f else 1f) }
    val turning = remember(flight) { Animatable(0f) }
    DisposableEffect(flight) { onDispose { if (NotebookOpening.flight === flight) NotebookOpening.end() } }
    LaunchedEffect(flight) {
        if (flight.opens) {
            val left = TimeSource.Monotonic.markNow()
            launch { lead.animateTo(1f, tween(NOTEBOOK_OPENING_MS, easing = LinearEasing)) }
            // A notebook that is open in another window has no page here to wait for.
            fun pageReady() = elsewhere || flight.notebook.id in NotebookCovers.pagesReady
            while (!coverMayTurn(left.elapsedNow().inWholeMilliseconds, flight.began.elapsedNow().inWholeMilliseconds, pageReady(), NOTEBOOK_TURN_FROM_MS)) {
                withFrameNanos { }
            }
            // A page reported just now is drawn in the next frame.
            withFrameNanos { }
            turning.animateTo(1f, tween(NOTEBOOK_TURN_MS, easing = LinearEasing))
        } else lead.animateTo(0f, tween(NOTEBOOK_CLOSING_MS, easing = LinearEasing))
        if (NotebookOpening.flight === flight) NotebookOpening.end()
    }
    val window = LocalWindowInfo.current.containerSize
    if (window.width <= 0 || window.height <= 0) return
    val whole = window.toSize()
    val full = coverFlight(Rect.Zero, whole, 1f, 0f, 0f).cover
    fun moment() = if (flight.opens) notebookOpeningAt(lead.value, turning.value)
        else notebookClosingAt(lead.value, lands = flight.landing(lead.value) != null)
    fun place(): CoverFlight {
        val now = moment()
        val stood = flight.from?.bounds ?: flight.landing(lead.value) ?: full
        return coverFlight(stood, whole, now.grown, now.turning, 0f)
    }
    val paper = flight.from?.ground ?: Paper
    OverWindow(window) {
        Canvas(Modifier.fillMaxSize()) {
            val at = place()
            if (flight.from != null) drawShelfAround(at.page, flight.from.bounds, paper)
            // Under a cover that is shut and fading the page is not seen any more.
            else if (at.turned > 0f || moment().shown == 1f) drawPageUnder(NotebookOpening.page, at, full)
        }
        val least = with(LocalDensity.current) { LEAST_COVER.toPx() }
        val front = flight.from?.let { laidCover(it.bounds) } ?: Size(least, least * NOTEBOOK_COVER_RATIO)
        val cover = notebookCover(flight.notebook.cover, flight.notebook.id) ?: defaultNotebookCover(flight.notebook.id)
        CoverSide(front, inside = false, boundRight = false, ::place, shown = { moment().shown }) {
            NotebookCoverArt(flight.notebook.title, cover.pattern, cover.color, Modifier.fillMaxSize(), soft = phoneLibrary(), bandOff = { moment().band })
        }
        CoverSide(full.size, inside = true, boundRight = false, ::place) {
            Box(Modifier.fillMaxSize().printedCloth(notebookCloth(cover.color), cover.pattern))
        }
    }
}

/** The page [kept] a cover closes over, which goes down with the cover: what [full] covers of the window comes to lie under it. */
internal fun DrawScope.drawPageUnder(kept: KeptPicture, at: CoverFlight, full: Rect, shots: List<LeftPage.Shot> = emptyList()) {
    clipRect(at.page.left, at.page.top, at.page.right, at.page.bottom) {
        drawRect(Paper)
        val page = kept.drawn ?: return@clipRect
        val across = at.cover.width / full.width
        val down = at.cover.height / full.height
        withTransform({
            translate(at.cover.left - full.left * across, at.cover.top - full.top * down)
            scale(across, down, Offset.Zero)
        }) {
            shots.forEach {
                drawImage(
                    it.picture, dstOffset = IntOffset(it.at.left.roundToInt(), it.at.top.roundToInt()),
                    dstSize = IntSize(it.at.width.roundToInt(), it.at.height.roundToInt()),
                )
            }
            translate(page.at.x, page.at.y) { drawLayer(page.layer) }
        }
    }
}
