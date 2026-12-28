package io.github.zaryob.fumiha.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.state.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** How long a tapped colour waits for the picture of the page; most taps are longer than taking it. */
private const val PICTURE_WAIT_MS = 150L

/** A change of colour this long after the last touch was not made by that touch. */
private const val TOUCH_LIFE_MS = 1_000L

/** How long the old page holds still for a new one that is not seen to change. */
private const val REPAINT_LIMIT_MS = 500L

/** The side, in pixels, of the small picture a repaint is told from. */
private const val PROBE_SIDE = 24

/** How far a pixel's red, green and blue together must move to count: the palest two papers are 26 apart. */
private const val COLOUR_STEP = 12

/** The part of the picture that changes with even the smaller of two pages; a status line alone is less. */
private const val REPAINTED_SHARE = 0.2f

/** What may still differ between two pictures of a page that has come to rest. */
private const val STILL_SHARE = 0.02f

/** The reader's spread, for the parts of it that lie deep in the screen; null where nothing may move. */
internal val LocalPageColourSpread = staticCompositionLocalOf<PageColourSpread?> { null }

/** Whether [action] gives the page another colour than it has. */
internal fun UiState.changesPageColour(action: String): Boolean = when {
    action == "nightMode" || action == "zact:night" || action == "quick:night" -> true
    action.startsWith("set:r.bg:") || action.startsWith("set:r.night:") || action.startsWith("theme:") ->
        reduce(action).readingBackground() != readingBackground()
    else -> false
}

/** Whether a touch on the screen as it is may change the page's colour, so its picture is worth taking at once. */
internal fun UiState.pageColourInReach(): Boolean =
    if (b("r.menu")) s("r.panel") in lookPanels else b("r.touch") && "night" in readerZones()

/**
 * What changes when a page is turned and not when it is only drawn again: an EPUB on Android finds
 * its page anew after a change of colour, so there the turns made are counted.
 */
internal fun UiState.turnsMade(): String =
    "${i("r.book")}:" + if (value("r.turned") != null) "t${i("r.turned")}" else "${i("r.page")}:${i("r.turns")}"

/** The circle around [at] that covers the whole of [size]. */
internal fun spreadRadius(at: Offset, size: Size): Float =
    hypot(maxOf(abs(at.x), abs(size.width - at.x)), maxOf(abs(at.y), abs(size.height - at.y)))

/** The share of pixels, given as ARGB, that differ between two pictures. */
internal fun changedShare(before: IntArray, now: IntArray): Float {
    if (before.size != now.size || before.isEmpty()) return 1f
    var changed = 0
    for (i in before.indices) {
        val a = before[i]
        val b = now[i]
        val step = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
        if (step > COLOUR_STEP) changed++
    }
    return changed.toFloat() / before.size
}

/** Whether the page has taken its new colour and stopped changing: [last] is the picture taken just before [now]. */
internal fun pageRepainted(before: IntArray, last: IntArray?, now: IntArray): Boolean =
    last != null && changedShare(before, now) >= REPAINTED_SHARE && changedShare(last, now) <= STILL_SHARE

/**
 * The page's colour spreading from the place that was touched. A picture of the page as it was lies
 * over the pages and opens in a growing circle on the ones in the new colour, which are the real
 * ones and were drawn once, in their place. A web page takes its colour a moment late, so the circle
 * begins only once the page under the picture is seen to have changed.
 *
 * Another colour chosen meanwhile lays its own picture under the first and opens both: each picture
 * is seen only outside its own circle and those that came after it.
 */
internal class PageColourSpread(
    private val scope: CoroutineScope,
    private val pageLayer: GraphicsLayer,
    private val probeLayer: GraphicsLayer,
) {
    /** A page drawn by a view of the system's, which the shared drawing cannot see into. */
    internal class SystemPage(val take: (IntSize) -> ImageBitmap?) {
        var at: LayoutCoordinates? = null
    }

    private class Shot(val picture: ImageBitmap, val system: List<Pair<Offset, ImageBitmap>>, val probe: IntArray)

    private class Cover(val shot: Shot, val at: Offset) {
        val grown = Animatable(0f)
    }

    val systemPages = mutableListOf<SystemPage>()

    /** Whether the next touch may change the colour; see [pageColourInReach]. */
    var inReach = false

    private var content: LayoutCoordinates? = null
    private val covers = mutableStateListOf<Cover>()
    private var picturing by mutableStateOf(false)
    private var probing by mutableIntStateOf(0)
    private val probeLock = Mutex()

    private var touch = Offset.Zero
    private var touched: TimeMark? = null
    private var shot: Shot? = null
    private var shooting: Job? = null
    private var waiting: Pair<Job, () -> Unit>? = null

    private var background: String? = null
    private var place: String? = null
    private var type: String? = null
    private var relaid = false

    private fun touchedLately() = touched?.let { it.elapsedNow() < TOUCH_LIFE_MS.milliseconds } == true

    private fun pressed(at: Offset) {
        touch = at
        touched = TimeSource.Monotonic.markNow()
        // A colour still waiting for its picture was chosen by the touch before this one.
        flush()
        shooting?.cancel()
        shooting = null
        shot = null
        if (inReach) shoot()
    }

    private fun shoot(): Job {
        val job = scope.launch {
            shot = takeShot()
            if (shot == null) return@launch
            // A picture nobody asked for is not kept.
            delay(TOUCH_LIFE_MS)
            shot = null
        }
        shooting = job
        return job
    }

    /** Passes [act] on once the page is pictured, or at once where there is no touch for the colour to spread from. */
    fun choose(act: () -> Unit) {
        flush()
        if (!touchedLately() || shot != null) return act()
        if (shooting?.isActive != true) shoot()
        val wait = scope.launch(start = CoroutineStart.LAZY) {
            val taken = withTimeoutOrNull(PICTURE_WAIT_MS) { while (shot == null && shooting?.isActive == true) withFrameNanos { } }
            // A picture taken later than this would be of the new page.
            if (taken == null) shooting?.cancel()
            waiting = null
            act()
        }
        waiting = wait to act
        wait.start()
    }

    /** Sends a colour that is still waiting on its way: what comes after it must not overtake it. */
    fun flush() {
        val (job, act) = waiting ?: return
        waiting = null
        job.cancel()
        shooting?.cancel()
        act()
    }

    /**
     * Called as the reader is composed, with the pages' colours, the place in the books and the type
     * they are set in. The old page's picture is laid over the pages in the frame their colour changes.
     */
    fun follow(background: String, place: String, type: String) {
        val recoloured = this.background != null && background != this.background
        val moved = this.place != null && place != this.place
        val reset = this.type != null && type != this.type
        this.background = background
        this.place = place
        this.type = type
        // A ready-made look sets the type as well, and the page finds its place again under the picture.
        if (recoloured) relaid = reset
        if (moved && !relaid) {
            covers.clear()
            return
        }
        if (!recoloured) return
        val old = shot?.takeIf { touchedLately() && it.picture.width == content?.size?.width && it.picture.height == content?.size?.height }
        shot = null
        shooting?.cancel()
        if (old == null) return
        val cover = Cover(old, touch)
        covers += cover
        scope.launch { open(cover) }
    }

    private suspend fun open(cover: Cover) {
        try {
            withTimeoutOrNull(REPAINT_LIMIT_MS) {
                var last: IntArray? = null
                while (true) {
                    val now = probe() ?: break
                    if (pageRepainted(cover.shot.probe, last, now)) break
                    last = now
                }
            }
            cover.grown.animateTo(1f, tween(Motion.LONG, easing = Motion.Standard))
        } finally {
            // Whatever was laid before this one is open wherever this one is.
            val index = covers.indexOf(cover)
            if (index >= 0) covers.removeRange(0, index + 1)
        }
    }

    private suspend fun takeShot(): Shot? {
        picturing = true
        try {
            // The next frame draws the pages into the layer.
            withFrameNanos { }
            withFrameNanos { }
            val picture = picture(pageLayer) ?: return null
            val whole = content?.takeIf { it.isAttached } ?: return null
            val system = systemPages.mapNotNull { page ->
                val at = page.at?.takeIf { it.isAttached && it.size.width > 0 && it.size.height > 0 } ?: return@mapNotNull null
                // Without this page the picture would have a hole in it: then the colour changes at once.
                whole.localPositionOf(at, Offset.Zero) to (page.take(at.size) ?: return null)
            }
            return Shot(picture, system, probe() ?: return null)
        } finally {
            picturing = false
        }
    }

    /** The pages drawn very small, as they are now. */
    private suspend fun probe(): IntArray? = probeLock.withLock {
        probing++
        try {
            withFrameNanos { }
            withFrameNanos { }
            val shared = picture(probeLayer)?.pixels() ?: return null
            systemPages.filter { it.at?.isAttached == true }.fold(shared) { all, page ->
                all + (page.take(IntSize(PROBE_SIDE, PROBE_SIDE))?.pixels() ?: return null)
            }
        } finally {
            probing--
        }
    }

    private suspend fun picture(layer: GraphicsLayer): ImageBitmap? = try {
        layer.toImageBitmap()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun ImageBitmap.pixels() = IntArray(width * height).also { readPixels(it) }

    /** Sees every touch on the reader first and takes none. */
    fun touches(modifier: Modifier): Modifier = modifier.pointerInput(this) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                when (event.type) {
                    PointerEventType.Press -> event.changes.firstOrNull()?.let { pressed(it.position) }
                    // The tap is answered as the finger leaves, however long it stayed.
                    PointerEventType.Release -> touched = TimeSource.Monotonic.markNow()
                }
            }
        }
    }

    fun pages(modifier: Modifier): Modifier = modifier.onGloballyPositioned { content = it }.drawWithContent {
        if (probing > 0) probeLayer.record(IntSize(PROBE_SIDE, PROBE_SIDE)) {
            scale(PROBE_SIDE / this@drawWithContent.size.width, PROBE_SIDE / this@drawWithContent.size.height, Offset.Zero) {
                this@drawWithContent.drawContent()
            }
        }
        if (picturing) {
            pageLayer.record { this@drawWithContent.drawContent() }
            drawLayer(pageLayer)
        } else drawContent()
        drawCovers()
    }

    private fun DrawScope.drawCovers() {
        if (covers.isEmpty()) return
        val later = covers.asReversed()
        later.forEachIndexed { index, cover ->
            // The window was turned or resized: the picture is of a page that is no longer there.
            if (size != IntSize(cover.shot.picture.width, cover.shot.picture.height).toSize()) return
            val open = Path()
            for (i in 0..index) open.addOval(Rect(later[i].at, spreadRadius(later[i].at, size) * later[i].grown.value))
            clipPath(open, ClipOp.Difference) {
                cover.shot.system.forEach { (at, page) -> drawImage(page, at) }
                drawImage(cover.shot.picture)
            }
        }
    }
}

/** The spread of the reader showing [state], and [beside] it another book; null where nothing may move. */
@Composable
internal fun rememberPageColourSpread(state: UiState, beside: UiState?): PageColourSpread? {
    if (!LocalMotion.current) return null
    val scope = rememberCoroutineScope()
    val pageLayer = rememberGraphicsLayer()
    val probeLayer = rememberGraphicsLayer()
    val spread = remember { PageColourSpread(scope, pageLayer, probeLayer) }
    // Which of two books was touched last changes nothing on the screen: they are named in one order.
    val books = listOfNotNull(state, beside).let { if (beside != null && state.readsBeside()) it.asReversed() else it }
    spread.follow(
        background = books.joinToString { it.readingBackground() },
        place = books.joinToString { it.turnsMade() },
        type = books.joinToString { book -> listOf("size", "line", "margin", "weight", "family").joinToString(":") { book.value("r.f.$it").toString() } },
    )
    SideEffect { spread.inReach = state.pageColourInReach() }
    // The reader is left with a colour still waiting: it was chosen all the same.
    DisposableEffect(spread) { onDispose { spread.flush() } }
    return spread
}

/** What the reader's buttons say, with a change of the page's colour held until the page is pictured. */
@Composable
internal fun PageColourSpread?.dispatching(state: UiState): (String) -> Unit {
    val send = LocalDispatch.current
    if (this == null) return send
    val latest = remember { arrayOf(state) }
    SideEffect { latest[0] = state }
    return remember(this, send) {
        { action ->
            if (latest[0].changesPageColour(action)) choose { send(action) } else {
                flush()
                send(action)
            }
        }
    }
}

/** Where the touches a colour spreads from are seen: around the pages and the menu over them. */
internal fun Modifier.colourSpreadsFromTouch(spread: PageColourSpread?): Modifier = spread?.touches(this) ?: this

/** The pages the colour spreads over, without the menu that lies on them. */
internal fun Modifier.colourSpreadsHere(spread: PageColourSpread?): Modifier = spread?.pages(this) ?: this

/** A page that is a view of the system's, with [take] to picture it in a given size. */
@Composable
fun Modifier.systemPagePicture(take: (IntSize) -> ImageBitmap?): Modifier {
    val spread = LocalPageColourSpread.current ?: return this
    val page = remember(spread) { PageColourSpread.SystemPage(take) }
    DisposableEffect(page) {
        spread.systemPages += page
        onDispose { spread.systemPages -= page }
    }
    return onGloballyPositioned { page.at = it }
}
