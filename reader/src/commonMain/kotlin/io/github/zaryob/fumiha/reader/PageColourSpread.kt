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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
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
import io.github.zaryob.fumiha.core.ui.PlayingEffects
import io.github.zaryob.fumiha.core.ui.PageSweeps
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

/** The reader's spread, for the parts of it that lie deep in the screen; null where a colour changes at once. */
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

/** The circle around [at] that covers the whole of [area], wherever that lies around it. */
internal fun spreadRadius(at: Offset, area: Rect): Float = spreadRadius(at - area.topLeft, area.size)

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
 *
 * Where the pages are views of the system's ([systemPages]) the picture has holes in their places,
 * with only the handwriting and the ribbon in them. The view under such a hole spreads its own colour
 * in the same circle and says when it begins; see [SystemPageSpread].
 */
internal class PageColourSpread(
    private val scope: CoroutineScope,
    private val pageLayer: GraphicsLayer,
    private val probeLayer: GraphicsLayer,
    private val systemPages: Boolean = false,
) {
    private class Shot(val picture: ImageBitmap, val probe: IntArray)

    /** [paper] is the colour the page had. */
    private class Cover(val shot: Shot, val at: Offset, val paper: Color) {
        val grown = Animatable(0f)

        /** How far it had opened when a later colour came, where it stops there; see [stand]. */
        var stoodAt by mutableStateOf<Float?>(null)
            private set
        val open get() = stoodAt ?: grown.value

        /** The view of the system's pictures its circle as it is and opens a new one over it, so this one stops too. */
        fun stand() {
            if (stoodAt == null) stoodAt = grown.value
        }
    }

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
    private var paper = Color.Unspecified
    private var place: String? = null
    private var type: String? = null
    private var relaid = false

    private fun touchedLately() = touched?.let { it.elapsedNow() < TOUCH_LIFE_MS.milliseconds } == true

    private fun pressed(at: Offset) {
        // Whatever plays by itself on the reader ends at a touch: a ribbon, a quote on its way, and the colour that still spreads.
        PlayingEffects.touched()
        // The system's own pages spread their colour themselves and are not cut short from here.
        if (!systemPages) covers.clear()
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
     * they are set in; [paper] is the colour of the ground around them. The old page's picture is laid over the pages in the frame their colour changes.
     */
    fun follow(background: String, place: String, type: String, paper: Color) {
        val recoloured = this.background != null && background != this.background
        val moved = this.place != null && place != this.place
        val reset = this.type != null && type != this.type
        val oldPaper = this.paper
        this.background = background
        this.paper = paper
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
        val cover = Cover(old, touch, oldPaper)
        if (systemPages) covers.forEach { it.stand() }
        covers += cover
        scope.launch { open(cover) }
    }

    private suspend fun open(cover: Cover) {
        try {
            if (systemPages) {
                if (!SystemPageSpread.opens { withFrameNanos { } }) return
            } else withTimeoutOrNull(REPAINT_LIMIT_MS) {
                var last: IntArray? = null
                while (true) {
                    val now = probe() ?: break
                    if (pageRepainted(cover.shot.probe, last, now)) break
                    last = now
                }
            }
            cover.grown.animateTo(1f, tween(Motion.LONG, easing = Motion.Standard))
        } finally {
            // Whatever was laid before this one is open wherever this one is; one that stands goes with the later one.
            val index = if (cover.stoodAt == null) covers.indexOf(cover) else -1
            if (index >= 0) covers.removeRange(0, index + 1)
        }
    }

    private suspend fun takeShot(): Shot? {
        PageSweeps.finish()
        picturing = true
        try {
            // The next frame draws the pages into the layer.
            withFrameNanos { }
            withFrameNanos { }
            val picture = picture(pageLayer) ?: return null
            // The system's page says itself when it has changed.
            return Shot(picture, if (systemPages) IntArray(0) else probe() ?: return null)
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
            picture(probeLayer)?.pixels()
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
            // The holes for the system's views are cut in what is drawn straight onto the screen.
            if (systemPages) drawContent() else drawLayer(pageLayer)
        } else drawContent()
        drawCovers()
    }

    private fun DrawScope.drawCovers() {
        if (covers.isEmpty()) return
        val later = covers.asReversed()
        later.forEachIndexed { index, cover ->
            // The window was turned or resized: the picture is of a page that is no longer there.
            if (!cover.fits(size)) return
            val open = Path()
            for (i in 0..index) open.addOval(Rect(later[i].at, reach(later[i].at, size) * later[i].open))
            clipPath(open, ClipOp.Difference) {
                // In place of what is drawn there now, so that the holes in the picture stay holes.
                drawImage(cover.shot.picture, blendMode = if (systemPages) BlendMode.Src else BlendMode.SrcOver)
            }
        }
    }

    private fun Cover.fits(size: Size) = size == IntSize(shot.picture.width, shot.picture.height).toSize()

    /** How far the circle around [at] grows: over the pages, [size] large, and over the ground around them where that has their colour. */
    private fun reach(at: Offset, size: Size): Float {
        val pages = content?.takeIf { it.isAttached }
        val ground = SystemPageSpread.ground?.takeIf { systemPages && SystemPageSpread.groundOfPage && it.isAttached }
        if (pages == null || ground == null) return spreadRadius(at, size)
        return spreadRadius(at, pages.localBoundingBoxOf(ground, clipBounds = false))
    }

    /** The circle a colour chosen just now spreads in, in the window's pixels: its middle and how far it grows. */
    internal fun circle(): Pair<Offset, Float>? {
        val pages = content?.takeIf { it.isAttached && touchedLately() } ?: return null
        return pages.localToWindow(touch) to reach(touch, pages.size.toSize())
    }

    /** Draws the old colour of the [ground] the pages lie on, wherever it is not open yet. */
    internal fun DrawScope.drawOldGround(ground: LayoutCoordinates) {
        val pages = content?.takeIf { it.isAttached && ground.isAttached } ?: return
        val open = Path()
        for (cover in covers.asReversed()) {
            if (!cover.fits(pages.size.toSize())) return
            open.addOval(Rect(ground.localPositionOf(pages, cover.at), reach(cover.at, pages.size.toSize()) * cover.open))
            clipPath(open, ClipOp.Difference) { drawRect(cover.paper) }
        }
    }
}

/** The spread of the reader showing [state], and [beside] it another book; null where nothing may move. */
@Composable
internal fun rememberPageColourSpread(state: UiState, beside: UiState?): PageColourSpread? {
    if (!LocalMotion.current) return null
    val systemPages = LocalPageTurnsItself.current
    val scope = rememberCoroutineScope()
    val pageLayer = rememberGraphicsLayer()
    val probeLayer = rememberGraphicsLayer()
    val spread = remember(systemPages) { PageColourSpread(scope, pageLayer, probeLayer, systemPages) }
    // Which of two books was touched last changes nothing on the screen: they are named in one order.
    val books = listOfNotNull(state, beside).let { if (beside != null && state.readsBeside()) it.asReversed() else it }
    spread.follow(
        background = books.joinToString { it.readingBackground() },
        place = books.joinToString { it.turnsMade() },
        type = books.joinToString { book -> listOf("size", "line", "margin", "weight", "family").joinToString(":") { book.value("r.f.$it").toString() } },
        paper = state.pagePaper(),
    )
    SideEffect { spread.inReach = state.pageColourInReach() }
    // The reader is left with a colour still waiting: it was chosen all the same.
    DisposableEffect(spread) {
        if (systemPages) SystemPageSpread.spread = spread
        onDispose {
            spread.flush()
            if (SystemPageSpread.spread === spread) SystemPageSpread.spread = null
        }
    }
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
