package io.github.zaryob.fumiha.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.min

/** What a page's picture is put together from, lowest first: what is not named here stays behind when the page turns. */
enum class CurlPart { PAGE, INK, RIBBON }

/** What the page's own reader does for a page that curls. */
class PageCurlHost(
    /** Whether a finger may take the page now: no menu, no selection, no pen. */
    val mayTake: () -> Boolean,
    /** Turns the book by 1 or -1. */
    val turn: (delta: Int) -> Unit,
    /** Goes back to [page], from which the book was turned by [delta], as if it had not been. */
    val undo: (page: Int, delta: Int) -> Unit,
    /** Comes back once the page now asked for is drawn; false when the book had no such page. */
    val drawn: suspend () -> Boolean,
    /** Whether the book has no page to turn to by [delta]: what the turn then means waits until the finger has lifted. */
    val ends: (delta: Int) -> Boolean = { false },
)

/** A page that is a view of the system's, which Compose shows but cannot picture. */
class CurlPageView(
    /** The view as it is now with [over], each as large as the page, laid on it; null when it cannot be pictured. */
    val picture: (over: List<ImageBitmap>) -> ImageBitmap?,
    /** Comes back once the page the book was turned to is on the view. */
    val drawn: suspend () -> Unit,
    /** Whether a finger that came down at this place of the page belongs to the system's way back. */
    val keepsForBack: (Offset) -> Boolean,
    /** Where available, picture the adjacent sheet without moving the reader or writing its position. */
    val preview: (suspend (delta: Int) -> ImageBitmap?)? = null,
)

/**
 * Whether a page that is a view of the system's curls from [before] to [now], as the book counts its
 * pages: to the next or the one before, two pages at a time in a spread. A place further off is a
 * jump, and is there at once.
 */
internal fun curlsTo(before: Int, now: Int): Boolean = abs(now - before) in 1..2

/**
 * A tap plays a turn by itself. A drag moves a picture of the page under the finger. Readers with
 * a preview keep their place until release. The others lay out the next page behind the sheet
 * and return to the original page if the reader lets it fall back.
 */
class PageCurl internal constructor(private val scope: CoroutineScope, private val density: Density, page: Int) {
    internal lateinit var host: PageCurlHost
    /** Set where the page is a view of the system's. */
    var pageView: CurlPageView? = null
    internal var rightToLeft = false
    internal var viewport = Size.Zero
    private val width get() = viewport.width
    internal val layers = mutableMapOf<CurlPart, GraphicsLayer>()
    /** The page in view is being pictured: its parts draw themselves through their layers meanwhile. */
    internal var wanted by mutableStateOf(false)
        private set

    private var page = page
    private var back = false
    private var picture: PagePicture? = null
    private var taking: Job? = null
    private var play: Job? = null
    private var grip: Grip? = null
    /** The page the book is on its way back to, after one let go of early. */
    private var undoTo: Int? = null

    /** The page that was read, over the book; null while no page turns. */
    private var leaving by mutableStateOf<PagePicture?>(null)
    /** The page that was read has not left yet. */
    val turning: Boolean get() = leaving != null
    /** The page turned to. */
    private var coming by mutableStateOf<PagePicture?>(null)
    private var stage by mutableStateOf(Stage.HELD)
    /** How far the finger is still ahead of the sheet, which was held while the new page was drawn. */
    private val lag = Animatable(0f)
    private val settling = Animatable(0f)

    private enum class Stage { HELD, FOLLOWS, PREVIEW, SETTLES }

    /** A finger on the page. */
    private class Grip(val from: Offset, val delta: Int, val toLeft: Boolean, val fromTop: Boolean, val page: Int) {
        var gone by mutableFloatStateOf(0f)
        var tilt by mutableFloatStateOf(0f)
        var speed = 0f
        var x = from.x
        var at = 0L
        /** This finger has asked the book for the page. */
        var asked = false
        /** The book has turned to it. */
        var turned = false
        var previewing = false
        val released = CompletableDeferred<Boolean>()
    }

    /** A finger has come down on the page: a picture is taken now, so that it is there if the page turns. */
    fun touched() {
        if (leaving != null || grip != null || pictureFits()) return
        // Picturing a view of the system's takes a moment of its own, so it is not done for a finger that means something else.
        if (pageView == null || host.mayTake()) take()
    }

    /** After a scroll the next pull must capture the visible portion of the page again. */
    internal fun beginScroll() {
        taking?.cancel()
        picture = null
    }

    /** Whether a finger that came down at [from] and is at [to] would take the page. */
    fun mayGrab(from: Offset, to: Offset): Boolean =
        curlDelta(to.x - from.x, rightToLeft) != 0 && grip == null && leaving == null && width > 0f &&
            pageView?.keepsForBack(from) != true && host.mayTake()

    private fun PagePicture.fits(area: Size) =
        abs(size.width - area.width) <= 4f && abs(size.height - area.height) <= 4f

    private fun pictureFits(): Boolean = picture?.fits(viewport) == true

    /**
     * A finger that came down at [from] has begun to pull the page sideways and is at [to]. False when
     * the page is not to be taken; the drag then means what it does without a curl.
     */
    fun grab(from: Offset, to: Offset, atMs: Long, height: Float): Boolean {
        if (!mayGrab(from, to)) return false
        val delta = curlDelta(to.x - from.x, rightToLeft)
        val held = Grip(from, delta, toLeft = to.x < from.x, fromTop = from.y < height / 2, page = page).also { it.at = atMs }
        grip = held
        move(to, atMs)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (!pictureFits()) withTimeoutOrNull(TAKE_MS) { take().join() }
            if (grip !== held) return@launch
            // On a native page view, never drop back to a frozen turn-on-release auto-curl if the async
            // capture timed out: take a synchronous snapshot of the view right here so the sheet follows the finger.
            if (!pictureFits() && pageView != null && width > 0f) {
                pageView?.picture(emptyList())?.let { image ->
                    picture = PagePicture(listOf(image), paperOf(image))
                }
            }
            if (grip !== held) return@launch
            val preview = pageView?.preview
            val old = picture?.takeIf { it.fits(viewport) }
            when {
                // Nothing can be shown of it moving: the book turns when the finger lifts.
                old == null || host.ends(delta) -> {
                    if (held.released.await()) {
                        if (grip === held) grip = null
                        host.turn(delta)
                    } else if (grip === held) grip = null
                }
                // Let go of before anything moved.
                held.released.isCompleted && !held.released.await() -> grip = null
                preview != null -> pullPreview(held, old, preview)
                else -> {
                    held.asked = true
                    host.turn(delta)
                    delay(NO_TURN_MS)
                    // The book has no page there: nothing came, and nothing is to be undone.
                    if (grip === held && !held.turned) loseGrip()
                }
            }
        }
        return true
    }

    /** A PDF can supply the page underneath independently. Keep its rendering off the drag path. */
    private fun pullPreview(held: Grip, old: PagePicture, preview: suspend (Int) -> ImageBitmap?) {
        play?.cancel()
        held.previewing = true
        back = held.delta < 0
        stage = Stage.PREVIEW
        leaving = old
        coming = PagePicture(emptyList(), old.paper)
        play = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val loading = launch {
                val image = preview(held.delta)
                if (image != null && grip === held) coming = PagePicture(listOf(image), old.paper)
            }
            val over = held.released.await()
            val from = held.gone
            // Nothing has changed in the book if the reader lets the sheet fall back.
            val drawn = if (over) {
                held.asked = true
                host.turn(held.delta)
                launch {
                    pageThere()
                    // A fast flick can reach the real page before its preview finishes.
                    if (coming?.layers?.isEmpty() == true) {
                        loading.cancel()
                        coming = if (back) pictureNow() else null
                    }
                }
            } else null
            settle(from, if (over) 1f else 0f, curlSettleMs(from, over), Motion.Enter)
            drawn?.join()
            loading.cancel()
            clear()
            rest()
        }
    }

    /** The finger that took the page is at [to]. */
    fun move(to: Offset, atMs: Long) {
        val held = grip ?: return
        held.gone = curlGone(held.from.x, to.x, width, held.toLeft)
        held.tilt = min(width * .32f, abs(to.y - held.from.y) * .8f)
        val dp = (to.x - held.x) / density.density * if (held.toLeft) -1f else 1f
        val passed = atMs - held.at
        if (passed > 0) {
            held.speed = if (passed > STILL_MS) 0f else held.speed * .6f + dp / passed * .4f
            held.x = to.x
            held.at = atMs
        }
    }

    /** The finger has lifted: the page goes on over, or falls back. */
    fun release(atMs: Long) {
        val held = grip ?: return
        held.released.complete(curlFinishes(held.gone, if (atMs - held.at > STILL_MS) 0f else held.speed))
    }

    /** The finger was taken away, by a second one or by the system: the page falls back. */
    fun letFall() {
        grip?.released?.complete(false)
    }

    /** The book shows [now]; told while it is composed, so that the old page covers the new one from its first frame. */
    internal fun shows(now: Int) {
        if (now == page) return
        val before = page
        page = now
        if (now == undoTo) return
        undoTo = null
        val held = grip
        // A released preview is already settling. The reader catching up must not start another curl.
        if (held != null && held.previewing && held.asked && !held.turned && curlsTo(before, now) &&
            (now < before) == back) {
            held.turned = true
            picture = null
            return
        }
        play?.cancel()
        play = null
        // A turn no finger here asked for takes the page away from the one that holds it.
        if (held != null && held.asked && !held.turned) held.turned = true else loseGrip()
        back = now < before
        stage = Stage.HELD
        coming = null
        leaving = picture?.takeIf { pageView == null || curlsTo(before, now) }
        picture = null
    }

    /** The page now shown is composed. */
    internal fun settledOn() {
        if (play?.isActive == true) return
        play = scope.launch { turnOver(); rest() }
    }

    private fun loseGrip() {
        grip?.released?.complete(false)
        grip = null
    }

    private suspend fun turnOver() {
        val held = grip?.takeIf { it.asked }
        val old = leaving ?: return loseGrip()
        if (!pageThere()) {
            // The book had no such page after all, and shows the one it did.
            picture = old
            return clear()
        }
        // Going back, the page before comes down over the one that was read, so it needs a picture too.
        if (back) {
            coming = pictureNow()
            if (coming == null) {
                // The book has already turned and nothing can be shown of it moving.
                leaving = null
                if (held != null && !held.released.await()) host.undo(held.page, held.delta)
                return clear()
            }
        }
        if (held == null) {
            settle(0f, 1f, Motion.LONG, PageEasing)
            return finish()
        }
        lag.snapTo(held.gone - shown(held))
        stage = Stage.FOLLOWS
        val catching = scope.launch { lag.animateTo(0f, tween(CATCH_UP_MS, easing = Motion.Enter)) }
        val over = try {
            held.released.await()
        } catch (cancelled: CancellationException) {
            catching.cancel()
            throw cancelled
        }
        catching.cancel()
        val from = shown(held)
        if (over) {
            settle(from, 1f, curlSettleMs(from, true), Motion.Enter)
            return finish()
        }
        // The book goes back at once, unseen behind the two pictures, so that a tap made while the page
        // still falls turns the page the reader sees.
        if (coming == null) coming = pictureNow()
        val covered = coming != null
        undoTo = held.page
        if (covered) host.undo(held.page, held.delta)
        settle(from, 0f, curlSettleMs(from, false), Motion.Enter)
        if (!covered) host.undo(held.page, held.delta)
        withFrameNanos { }
        pageThere()
        undoTo = null
        picture = old
        clear()
    }

    /** Waits until the page now asked for is drawn; false when the book had no such page. */
    private suspend fun pageThere(): Boolean {
        val view = pageView ?: return host.drawn()
        view.drawn()
        withFrameNanos { }
        withFrameNanos { }
        return true
    }

    private suspend fun settle(from: Float, to: Float, duration: Int, easing: Easing) {
        settling.snapTo(from)
        stage = Stage.SETTLES
        settling.animateTo(to, tween(duration, easing = easing))
    }

    private fun finish() {
        if (back) picture = coming
        clear()
    }

    private fun clear() {
        leaving = null
        coming = null
        loseGrip()
    }

    /** A page that rests is pictured, for a turn that no finger announces. */
    private suspend fun rest() {
        delay(REST_MS)
        // A mark on its way is not cut short for a picture that nobody has asked for yet.
        withTimeoutOrNull(REST_MS * 2) { while (PageSweeps.moving) delay(STILL_MS) }
        take()
    }

    /** A fast tap can turn a native page before the two frames for the overlay capture have run. */
    fun prepareNativeTurn(ink: () -> ImageBitmap?) {
        if (grip != null || pictureFits()) return
        val image = pageView?.picture(listOfNotNull(ink())) ?: return
        picture = PagePicture(listOf(image), paperOf(image))
    }

    private fun take(): Job = taking?.takeIf { it.isActive } ?: scope.launch(start = CoroutineStart.UNDISPATCHED) {
        val of = page
        val taken = pictureNow()
        if (taken != null && of == page && leaving == null) picture = taken
    }.also { taking = it }

    /** A picture of the page as it is now under whatever lies over it; null when it cannot be taken. */
    private suspend fun pictureNow(): PagePicture? {
        PageSweeps.finish()
        val view = pageView
        val parts = if (view == null) CurlPart.entries else CurlPart.entries - CurlPart.PAGE
        if (view != null && parts.none { layers[it] != null }) {
            return try {
                val image = view.picture(emptyList()) ?: return null
                if (CurlPart.PAGE !in layers) return null
                PagePicture(listOf(image), paperOf(image))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        wanted = true
        try {
            // The next frame draws the page into the layers.
            withFrameNanos { }
            withFrameNanos { }
            val drawn = parts.mapNotNull { part ->
                layers[part]?.takeIf { it.size.width > 0 && it.size.height > 0 }?.toImageBitmap()
            }
            val taken = if (view == null) drawn else listOfNotNull(view.picture(drawn))
            if (CurlPart.PAGE !in layers || taken.isEmpty()) return null
            return PagePicture(taken, withContext(Dispatchers.Default) { paperOf(taken.first()) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        } finally {
            wanted = false
        }
    }

    /** How far the sheet has gone under [held]. */
    private fun shown(held: Grip?): Float = when (stage) {
        // Lifted no further than the margin while the page below is drawn, so no line of it is seen come.
        Stage.HELD -> if (back || held == null) 0f else min(held.gone, HELD_LIFT * density.density / width.coerceAtLeast(1f))
        Stage.PREVIEW -> held?.gone ?: 0f
        Stage.FOLLOWS -> ((held?.gone ?: 0f) - lag.value).coerceIn(0f, 1f)
        Stage.SETTLES -> settling.value
    }

    internal fun DrawScope.drawCurl() {
        val old = leaving ?: return
        // The view was given another size meanwhile: a picture of the old one fits nothing.
        if (!old.fits(size)) return
        val held = grip
        val gone = shown(held)
        val still = if (stage == Stage.SETTLES && held != null) 1f - settledShare() else 1f
        val tilt = (held?.tilt ?: (TAP_TILT.dp.toPx())) * still
        val fromTop = held?.fromTop == true
        val new = coming
        if (back) {
            drawPicture(old)
            if (new != null && gone > 0f) drawFoldedPage(new, 1f - gone, !rightToLeft, tilt, fromTop)
        } else {
            if (new != null) drawPicture(new)
            drawFoldedPage(old, gone, !rightToLeft, tilt, fromTop)
        }
    }

    /** How much of its last way a page let go of has made. */
    private fun settledShare(): Float {
        val held = grip ?: return 0f
        val from = held.gone
        val to = settling.targetValue
        return if (abs(to - from) < .001f) 1f else ((settling.value - from) / (to - from)).coerceIn(0f, 1f)
    }

    private companion object {
        /** How long a page rests before it is pictured. */
        const val REST_MS = 350L
        /** How long a finger waits for a picture of its page. */
        const val TAKE_MS = 300L
        /** A book that has not turned by now has no page there. */
        const val NO_TURN_MS = 500L
        /** A finger that has not moved for this long is not flicking. */
        const val STILL_MS = 80L
        const val CATCH_UP_MS = 120
        const val HELD_LIFT = 16f
        const val TAP_TILT = 26
    }
}

/** A page turned by a tap: it starts gently and lays itself down softly. */
private val PageEasing: Easing = CubicBezierEasing(.45f, .05f, .25f, 1f)

/**
 * The sheet that [page] of [book] is, or null where nothing may move and where [on] is false: the
 * page then changes at once.
 */
@Composable
fun rememberPageCurl(book: Any, page: Int, on: Boolean, rightToLeft: Boolean, host: PageCurlHost): PageCurl? {
    if (!on || !LocalMotion.current) return null
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val curl = remember(density, book) { PageCurl(scope, density, page).also { it.host = host } }
    SideEffect {
        curl.host = host
        curl.rightToLeft = rightToLeft
    }
    curl.shows(page)
    LaunchedEffect(curl, page) { curl.settledOn() }
    return curl
}

/** Marks a part of the page that goes with it when it turns. */
@Composable
fun Modifier.curlPart(curl: PageCurl?, part: CurlPart): Modifier {
    if (curl == null) return this
    val layer = rememberGraphicsLayer()
    DisposableEffect(curl, layer, part) {
        curl.layers[part] = layer
        onDispose { if (curl.layers[part] === layer) curl.layers.remove(part) }
    }
    return drawWithContent {
        if (part == CurlPart.PAGE) curl.viewport = size
        // A view of the system's is shown through a hole in what is drawn here, and a layer would close it.
        if (curl.wanted && (part != CurlPart.PAGE || curl.pageView == null)) {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else drawContent()
    }
}

/** The turning page itself, laid over the book's own page; it takes no touch. */
@Composable
fun PageCurlSheet(curl: PageCurl, modifier: Modifier) {
    Spacer(modifier.drawBehind { with(curl) { drawCurl() } })
}

/**
 * Lets a finger pull the page over. A drag is the page's when it sets out sideways, with one finger
 * and before a long press is due. A page fitted to the width can also take a vertical drag to scroll.
 * The first movement decides which gesture owns the finger. A stylus never pulls.
 */
fun Modifier.curlDrags(curl: PageCurl, panVertically: ((Float) -> Unit)? = null): Modifier = pointerInput(curl, panVertically != null) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) return@awaitEachGesture
        curl.touched()
        pull(curl, down.id, down.position, down.uptimeMillis, panVertically)
    }
}

private suspend fun AwaitPointerEventScope.pull(
    curl: PageCurl, finger: PointerId, from: Offset, downAt: Long, panVertically: ((Float) -> Unit)?,
) {
    var pulling = false
    var scrolling = false
    var lastY = from.y
    try {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == finger } ?: return
            if (event.changes.size > 1 || (change.isConsumed && !pulling && !scrolling)) return
            if (scrolling) {
                val dy = change.position.y - lastY
                lastY = change.position.y
                change.consume()
                if (dy != 0f) panVertically?.invoke(dy)
                if (!change.pressed) return
                continue
            }
            if (!change.pressed) {
                if (pulling) {
                    change.consume()
                    pulling = false
                    curl.release(change.uptimeMillis)
                }
                return
            }
            if (!pulling) {
                val way = change.position - from
                val slop = min(viewConfiguration.touchSlop, 10.dp.toPx())
                val maxHold = maxOf(viewConfiguration.longPressTimeoutMillis, 500L)
                if (way.getDistance() < slop) continue
                if (change.uptimeMillis - downAt >= maxHold) return
                if (abs(way.x) <= abs(way.y)) {
                    if (panVertically == null || curl.turning) return
                    scrolling = true
                    curl.beginScroll()
                    lastY = change.position.y
                    change.consume()
                    panVertically(way.y)
                    continue
                }
                if (!curl.grab(from, change.position, change.uptimeMillis, size.height.toFloat())) return
                pulling = true
            } else curl.move(change.position, change.uptimeMillis)
            if (change.positionChange() != Offset.Zero) change.consume()
        }
    } finally {
        if (pulling) curl.letFall()
    }
}
