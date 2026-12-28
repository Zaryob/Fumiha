package io.github.zaryob.fumiha.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.roundToIntRect
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long a new layout waits for the picture of the old one: two frames and the time to read them. */
internal const val LAYOUT_PICTURE_WAIT_MS = 150L

/** The same where the picture is drawn without the graphics chip, as it is on an iPhone or iPad. */
private const val VIEW_PICTURE_WAIT_MS = 300L

/** How long the old text stays for a page that is not seen to be laid out anew. */
private const val RELAY_LIMIT_MS = 1_000L

/** Between two looks at the page that is being laid out, so that the notebook has its frames to itself. */
private const val RELAY_LOOK_MS = 48L

/** How many times smaller than the page the picture is that a new layout is told from. */
private const val LOOK_SCALE = 8

private const val INK_STEP = 24
private const val RELAID_SHARE = 0.03f
private const val RESTING_SHARE = 0.005f
private const val EMPTY_SHARE = 0.002f

/** The timing of a notebook that comes to the book's side and goes, and of the book's words meanwhile. */
internal object NotebookArrivalTiming {
    const val COME = 340
    const val GO = 260

    private fun part(ms: Float, whole: Int, from: Float, to: Float): Float = ((ms / whole - from) / (to - from)).coerceIn(0f, 1f)

    /** How much is seen of the page as it was, [ms] after the new one stands ready under it. */
    fun oldText(ms: Float, coming: Boolean): Float = 1f - if (coming) part(ms, COME, 0f, .25f) else part(ms, GO, .1f, .4f)

    /** How much of the new page its bare paper still covers. */
    fun paper(ms: Float, coming: Boolean): Float = 1f - if (coming) part(ms, COME, .1f, .4f) else part(ms, GO, .4f, .8f)

    /** A way turned back on is walked at the same pace: [share] of it takes that much of the time. */
    fun way(coming: Boolean, share: Float): Int = ((if (coming) COME else GO) * share).roundToInt().coerceAtLeast(Motion.QUICK)
}

/** Whether the notebook comes to the book's side, or leaves it, between this state and [next], with the book staying where it is. */
internal fun UiState.notebookMovesTo(next: UiState): Boolean {
    fun UiState.pages() = catalog != null && s("screen") == next.s("screen") && !b("r.scrap.full") && !b("r.loading") && !b("r.err")
    return pages() && next.pages() && i("r.book") == next.i("r.book") && setOf(sideKind(), next.sideKind()) == setOf("", "text")
}

/** Where the notebook lies in the split it moves in, in pixels: its part with the divider, the handle on that, and its way out. */
internal class ArrivalArea(val whole: Rect, val side: Rect, val handle: Rect?, val travel: Offset) {
    /** The book's part. */
    val book: Rect = when {
        travel.x > 0f -> Rect(whole.left, whole.top, side.left, whole.bottom)
        travel.x < 0f -> Rect(side.right, whole.top, whole.right, whole.bottom)
        travel.y > 0f -> Rect(whole.left, whole.top, whole.right, side.top)
        else -> Rect(whole.left, side.bottom, whole.right, whole.bottom)
    }
}

/**
 * The area of a split [size] large whose side part begins, or before the book ends, at [edge].
 * [grip] is the handle's size, centred on [divider]; the notebook's way out takes the handle with it.
 */
internal fun arrivalArea(size: Size, stacked: Boolean, bookFirst: Boolean, edge: Float, divider: Float, grip: Size?): ArrivalArea {
    val whole = Rect(Offset.Zero, size)
    val side = when {
        stacked && bookFirst -> Rect(0f, edge, size.width, size.height)
        stacked -> Rect(0f, 0f, size.width, edge)
        bookFirst -> Rect(edge, 0f, size.width, size.height)
        else -> Rect(0f, 0f, edge, size.height)
    }
    val handle = grip?.let {
        val middle = if (stacked) Offset(size.width / 2, divider) else Offset(divider, size.height / 2)
        Rect(middle - Offset(it.width / 2, it.height / 2), it)
    }
    val seen = listOfNotNull(side, handle)
    val travel = when {
        stacked && bookFirst -> Offset(0f, size.height - seen.minOf { it.top })
        stacked -> Offset(0f, -seen.maxOf { it.bottom })
        bookFirst -> Offset(size.width - seen.minOf { it.left }, 0f)
        else -> Offset(-seen.maxOf { it.right }, 0f)
    }
    return ArrivalArea(whole, side, handle, travel)
}

/** The part [area], given in pixels of the page, of a picture [width] wide that is [LOOK_SCALE] times smaller. */
internal fun lookedAt(pixels: IntArray, width: Int, area: Rect): IntArray {
    if (width <= 0) return IntArray(0)
    val height = pixels.size / width
    val columns = (area.left / LOOK_SCALE).toInt().coerceIn(0, width) until (area.right / LOOK_SCALE).toInt().coerceIn(0, width)
    val rows = (area.top / LOOK_SCALE).toInt().coerceIn(0, height) until (area.bottom / LOOK_SCALE).toInt().coerceIn(0, height)
    val cut = IntArray(columns.count() * rows.count())
    var at = 0
    for (y in rows) for (x in columns) cut[at++] = pixels[y * width + x]
    return cut
}

/** The share of pixels whose light differs clearly between two pictures. */
private fun movedShare(before: IntArray, now: IntArray): Float {
    if (before.size != now.size || before.isEmpty()) return 1f
    return before.indices.count { stepBetween(before[it], now[it]) > INK_STEP }.toFloat() / before.size
}

private fun stepBetween(a: Int, b: Int): Int =
    abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))

private fun isBare(page: IntArray): Boolean = page.isEmpty() || page.count { stepBetween(page[0], it) > INK_STEP }.toFloat() / page.size < EMPTY_SHARE

/** Whether the words of a page stand in their new lines and move no more; paper that is still empty is not a page yet. */
internal fun pageLaidAnew(before: IntArray, last: IntArray?, now: IntArray): Boolean =
    last != null && (isBare(before) || !isBare(now)) && movedShare(before, now) >= RELAID_SHARE && movedShare(last, now) <= RESTING_SHARE

/** What was drawn into this layer, as a picture; null where it cannot be had. */
internal suspend fun GraphicsLayer.pictureOrNull(): ImageBitmap? = try {
    toImageBitmap()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

/** Calls [settle] as a pen comes down, or a finger while a pen is [inHand]: a stroke begins on the page as it will stay. */
@Composable
internal fun Modifier.settlesForPen(inHand: Boolean, settle: () -> Unit): Modifier {
    val writing by rememberUpdatedState(inHand)
    val settled by rememberUpdatedState(settle)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press &&
                    (writing || event.changes.any { it.type == PointerType.Stylus || it.type == PointerType.Eraser })
                ) settled()
            }
        }
    }
}

/** The pages' own views, where a page is a view of the system's and no layer here can hold it. */
interface PageViews {
    /**
     * [around], a picture of what lies at [at] in the window, with the pages in sight put into the
     * empty places it has for them; null where one of them cannot be pictured.
     */
    fun pictureWith(around: ImageBitmap, at: Offset): ImageBitmap?

    /** Returns when the pages are drawn in the size their views have now. */
    suspend fun stand()
}

/** The views of the pages in sight; null where the pages are drawn like everything else, or cannot be pictured. */
val LocalPageViews = staticCompositionLocalOf<PageViews?> { null }

/** Where a page that stands at [page] in the window lies in a picture of what begins at [picture]. */
fun placeInPicture(page: Rect, picture: Offset): IntRect = page.translate(-picture).roundToIntRect()

/**
 * The notebook coming to the book's side and leaving it. Only what is drawn moves: the new layout is
 * laid out once, before the first frame of the motion, and is touched and told to the pen engine in
 * its place from then on. The page as it was is a picture, taken in the frames before that; it stays
 * over the book until the words stand in their new lines, and then gives way to them. What leaves is
 * that picture's part too, as the notebook itself is gone by then.
 *
 * Where the page is a view of the system's, [views] put it into the picture and tell when its words
 * stand anew. Without them ([pictured] is false) the book is at once as it will be, and only the
 * notebook moves.
 */
@Stable
internal class NotebookArrival(
    private val scope: CoroutineScope,
    private val pages: GraphicsLayer,
    private val look: GraphicsLayer,
    private val pictured: Boolean,
    private val views: PageViews? = null,
) {
    private class Shot(val picture: ImageBitmap, val small: IntArray?)

    /** The screen before the change, when the notebook was [from] of its way out. */
    private class Old(val shot: Shot, val coming: Boolean, val from: Float, val area: ArrivalArea?)

    /** The split the notebook stands in, as last laid out. */
    var area: ArrivalArea? = null

    private var shown: UiState? = null
    private var away by mutableFloatStateOf(1f)
    private var textMs by mutableFloatStateOf(0f)
    private var old by mutableStateOf<Old?>(null)
    private var playing: Job? = null

    private var holding: Job? = null
    private var shot: Shot? = null
    private var answered = false
    private var answers by mutableIntStateOf(0)

    private var picturing by mutableStateOf(false)
    private var looking by mutableStateOf(false)
    /** The pages are being drawn without what this motion lays over them. */
    private var bare = false
    /** Where the box that holds the pages begins in the window. */
    private var corner = Offset.Zero

    /**
     * The state to draw the reader from: [next], but for the frames it takes to picture the page
     * before the notebook comes or goes. Called on every pass that draws the reader.
     */
    fun follow(next: UiState, moves: Boolean): UiState {
        // Drawn again once the picture is there.
        answers
        return Snapshot.withoutReadObservation { step(next, moves) }
    }

    private fun step(next: UiState, moves: Boolean): UiState {
        val last = shown
        val stands = next.sideKind() == "text"
        if (last != null && moves && last.notebookMovesTo(next)) {
            // Coming over a page that no picture can hold, the notebook has nothing to wait for.
            if (!answered && (pictured || !stands)) {
                if (holding == null) hold()
                return last
            }
            shown = next
            go(coming = stands)
            return next
        }
        shown = next
        val waited = holding != null
        release()
        when {
            last == null || !moves || last.sideKind() != next.sideKind() || last.i("r.book") != next.i("r.book") ||
                last.b("r.scrap.full") != next.b("r.scrap.full") -> settle(stands)
            // Asked back before anything had changed: it goes on where it was.
            waited -> play(stands)
            // The old page's picture is no picture of the page turned to.
            old != null && last.turnsMade() != next.turnsMade() -> settle(stands)
        }
        return next
    }

    /** Ends the motion: everything is where it stays. */
    fun settle() = settle(stands = shown?.sideKind() == "text")

    private fun settle(stands: Boolean) {
        playing?.cancel()
        playing = null
        if (old != null) old = null
        val rest = if (stands) 0f else 1f
        if (away != rest) away = rest
    }

    private fun hold() {
        // What is on its way stands still while it is pictured, and goes on, or back, from there.
        playing?.cancel()
        holding = scope.launch {
            val taken = withTimeoutOrNull(if (views == null) LAYOUT_PICTURE_WAIT_MS else VIEW_PICTURE_WAIT_MS) { take() }
            shot = if (views == null) taken else taken?.let { views.pictureWith(it.picture, corner) }?.let { Shot(it, null) }
            answered = true
            answers++
        }
    }

    private fun release() {
        holding?.cancel()
        holding = null
        shot = null
        answered = false
    }

    private fun go(coming: Boolean) {
        val taken = shot
        release()
        old = taken?.let { Old(it, coming, away, area) }
        textMs = 0f
        if (coming) area = null
        play(coming)
    }

    private fun play(coming: Boolean) {
        playing?.cancel()
        val rest = if (coming) 0f else 1f
        playing = scope.launch {
            val before = old
            val words = launch {
                if (before == null || !pictured) return@launch
                // The new layout is there from the next frame on.
                withFrameNanos { }
                awaitPage(before)
                val whole = if (coming) NotebookArrivalTiming.COME else NotebookArrivalTiming.GO
                animate(textMs, whole.toFloat(), animationSpec = tween((whole - textMs).roundToInt().coerceAtLeast(0), easing = LinearEasing)) { now, _ -> textMs = now }
            }
            if (away != rest) {
                animate(away, rest, animationSpec = tween(NotebookArrivalTiming.way(coming, abs(away - rest)), easing = Motion.Standard)) { now, _ -> away = now }
            }
            words.join()
            old = null
        }
    }

    private suspend fun awaitPage(before: Old) {
        if (views != null) {
            // The views take their new size with the frame that was just drawn.
            withFrameNanos { }
            withTimeoutOrNull(RELAY_LIMIT_MS) { views.stand() }
            return
        }
        val small = before.shot.small ?: return
        val book = (before.area.takeUnless { before.coming } ?: area)?.book ?: return
        val width = smaller(before.shot.picture.width)
        val was = lookedAt(small, width, book)
        withTimeoutOrNull(RELAY_LIMIT_MS) {
            var last: IntArray? = null
            while (true) {
                val now = lookedAt(lookNow() ?: break, width, book)
                if (pageLaidAnew(was, last, now)) break
                last = now
                delay(RELAY_LOOK_MS)
            }
        }
    }

    private fun smaller(length: Int) = (length / LOOK_SCALE).coerceAtLeast(1)

    private suspend fun take(): Shot? {
        picturing = true
        val told = pictured && views == null
        looking = told
        try {
            // The next frame draws the pages into the layers.
            withFrameNanos { }
            withFrameNanos { }
            val picture = pages.pictureOrNull() ?: return null
            return Shot(picture, if (told) look.pictureOrNull()?.pixels() else null)
        } finally {
            picturing = false
            looking = false
        }
    }

    private suspend fun lookNow(): IntArray? {
        looking = true
        try {
            withFrameNanos { }
            withFrameNanos { }
            return look.pictureOrNull()?.pixels()
        } finally {
            looking = false
        }
    }

    private fun ImageBitmap.pixels() = IntArray(width * height).also { readPixels(it) }

    /** On the box that holds the pages and nothing that opens over them. */
    fun pages(modifier: Modifier): Modifier = (if (views == null) modifier else modifier.onGloballyPositioned { corner = it.positionInWindow() }).drawWithContent {
        if (looking) {
            bare = true
            try {
                look.record(IntSize(smaller(size.width.toInt()), smaller(size.height.toInt()))) {
                    scale(1f / LOOK_SCALE, Offset.Zero) { this@drawWithContent.drawContent() }
                }
            } finally {
                bare = false
            }
        }
        if (picturing) {
            pages.record { this@drawWithContent.drawContent() }
            drawLayer(pages)
        } else drawContent()
    }

    /** On the notebook's sheet, the divider and its handle, which come and go as one. */
    fun side(modifier: Modifier): Modifier = modifier
        // The sheet is drawn once, and on its way only its place is drawn again.
        .graphicsLayer { }
        .drawWithContent {
            val shift = area?.let { it.travel * away } ?: Offset.Zero
            if (away == 0f) drawContent()
            else translate(shift.x.roundToInt().toFloat(), shift.y.roundToInt().toFloat()) { this@drawWithContent.drawContent() }
        }
        .graphicsLayer { }

    /** The page as it was, between the book in its new lines and the notebook that comes over it. */
    @Composable
    fun Under(paper: Color) = Spacer(Modifier.fillMaxSize().drawBehind {
        val was = old ?: return@drawBehind
        if (bare || !pictured || !was.coming || size.width.toInt() != was.shot.picture.width) return@drawBehind
        val book = area?.book ?: return@drawBehind
        clipRect {
            drawRect(paper, book.topLeft, book.size, alpha = NotebookArrivalTiming.paper(textMs, coming = true))
            drawImage(was.shot.picture, alpha = NotebookArrivalTiming.oldText(textMs, coming = true))
        }
    })

    /** The notebook on its way out, and the book's page as it was beside it, over the book alone. */
    @Composable
    fun Over(paper: Color) = Spacer(Modifier.fillMaxSize().drawBehind {
        val was = old ?: return@drawBehind
        val split = was.area ?: return@drawBehind
        val picture = was.shot.picture
        if (bare || was.coming || size.width.toInt() != picture.width || size.height.toInt() != picture.height) return@drawBehind
        clipRect(split.whole.left, split.whole.top, split.whole.right, split.whole.bottom) {
            if (pictured) {
                drawRect(paper, split.whole.topLeft, split.whole.size, alpha = NotebookArrivalTiming.paper(textMs, coming = false))
                clipPath(split.outline(was.from), ClipOp.Difference) {
                    drawImage(picture, alpha = NotebookArrivalTiming.oldText(textMs, coming = false))
                }
            }
            if (away < 1f) clipPath(split.outline(away)) { drawImage(picture, split.travel * (away - was.from)) }
        }
    })

    private fun ArrivalArea.outline(away: Float) = Path().apply {
        addRect(side.translate(travel * away))
        handle?.let { addRect(it.translate(travel * away)) }
    }
}

/** The motion of the notebook beside the book in this reader; null where nothing may move. */
@Composable
internal fun rememberNotebookArrival(): NotebookArrival? {
    if (!LocalMotion.current) return null
    val scope = rememberCoroutineScope()
    val pages = rememberGraphicsLayer()
    val look = rememberGraphicsLayer()
    val views = LocalPageViews.current
    val pictured = !LocalPageTurnsItself.current || views != null
    return remember(pictured, views) { NotebookArrival(scope, pages, look, pictured, views) }
}

/** The state the reader is drawn from; see [NotebookArrival.follow]. Three panels between two folds stand still. */
@Composable
internal fun NotebookArrival?.shownOf(state: UiState, moves: Boolean = true): UiState =
    this?.follow(state, moves = moves && !LocalWindowLayout.current.threePanels) ?: state

/**
 * Two pages side by side behind the tabs of an upright phone, of which one is in view: the tab
 * touched sends one away and brings the other. The page that comes is the real one, laid out where it
 * stays; the one that leaves is its picture. Views of the system's are in no picture and are moved themselves.
 */
@Stable
internal class PagePush(side: Boolean, private val layer: GraphicsLayer, private val pictured: Boolean) {
    /** The second page stands in view. */
    var side by mutableStateOf(side)
        private set
    /** How far the two have gone to the second one. */
    private var at by mutableFloatStateOf(if (side) 1f else 0f)
    private var moving by mutableStateOf(false)
    private var from = 0f
    private var old by mutableStateOf<ImageBitmap?>(null)
    private var picturing by mutableStateOf(false)

    fun settle(side: Boolean = this.side) {
        this.side = side
        at = if (side) 1f else 0f
        moving = false
        old = null
    }

    suspend fun goTo(next: Boolean) {
        if (next != side) {
            if (pictured) {
                val picture = withTimeoutOrNull(LAYOUT_PICTURE_WAIT_MS) { take() } ?: return settle(next)
                from = at
                old = picture
            }
            side = next
            moving = true
        }
        if (!moving) return
        val rest = if (next) 1f else 0f
        animate(at, rest, animationSpec = tween((Motion.MEDIUM * abs(at - rest)).roundToInt().coerceAtLeast(Motion.QUICK), easing = Motion.Standard)) { now, _ ->
            // A pen that came down meanwhile has ended it.
            if (moving) at = now
        }
        settle()
    }

    private suspend fun take(): ImageBitmap? {
        picturing = true
        try {
            withFrameNanos { }
            withFrameNanos { }
            return layer.pictureOrNull()
        } finally {
            picturing = false
        }
    }

    /** Where the page in place [index] is laid, [width] pixels wide. Called as it is placed. */
    fun place(index: Int, width: Int): Int {
        val shown = side == (index == 1)
        return if (moving && !pictured) ((index - at) * width).roundToInt() else if (shown) 0 else width * 2
    }

    /** On the page in place [index]. */
    fun page(modifier: Modifier, index: Int): Modifier = if (!pictured) modifier else modifier
        .graphicsLayer { }
        .drawWithContent {
            if (!moving) drawContent()
            else translate(((index - at) * size.width).roundToInt().toFloat(), 0f) { this@drawWithContent.drawContent() }
        }
        .graphicsLayer { }

    /** On the box around both pages. */
    fun both(modifier: Modifier): Modifier = modifier.drawWithContent {
        if (picturing) {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else drawContent()
    }

    /** The page that leaves, over the one that comes. */
    @Composable
    fun Leaving() = Spacer(Modifier.fillMaxSize().drawBehind {
        val picture = old ?: return@drawBehind
        if (size.width.toInt() != picture.width || size.height.toInt() != picture.height) return@drawBehind
        val left = (((if (side) 0 else 1) - at) * size.width).roundToInt().toFloat()
        clipRect(left, 0f, left + size.width, size.height) { drawImage(picture, Offset(((from - at) * size.width).roundToInt().toFloat(), 0f)) }
    })
}
