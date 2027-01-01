package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.CoverPlaces
import io.github.zaryob.fumiha.core.ui.KeptPicture
import io.github.zaryob.fumiha.core.ui.LeftPage
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.foldHalves
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.core.ui.keptIn
import io.github.zaryob.fumiha.core.ui.printedCloth
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.launch

/**
 * A book opening from its cover: the cover grows from where it stood on the shelf to fill the
 * screen, and turns on its hinge with the book's page ready under it. The library keeps where each cover is; a touch
 * that opens one starts it, and [BookOpeningOverlay], drawn over everything at the app's root, plays it.
 */
object BookOpening {
    /** The covers of books in view. The band of the book being read, with the open books on it, goes before the shelf under it. */
    internal val places = CoverPlaces<Int>(foremost = setOf("strip", "hero", "hero-open"))

    /** The pictures of the covers in view, so the cover that grows has its picture from its first frame. */
    internal val pictures = HashMap<Int, ImageBitmap>()

    /** The library as it was last drawn, seen around the cover while it grows. */
    internal val shelf = KeptPicture { opening != null || NotebookOpening.flight?.opens == true }

    internal var opening by mutableStateOf<Opening?>(null)

    /** The book whose first page the reader has laid out and drawn, and when it said so. */
    private var shown by mutableStateOf<PageShown?>(null)

    private class PageShown(val book: Int, val at: TimeSource.Monotonic.ValueTimeMark)

    // A page reported a moment before a cover starts still belongs to it: the reading view can
    // report its first page before the library dispatches the open action.
    private const val SHOWN_BEFORE_START_MS = 250L

    internal class Opening(
        val book: DemoBook,
        val from: Rect,
        /** What lies behind the cover where it stood; null is the library's paper. */
        val ground: Color?,
        val picture: ImageBitmap?,
        val color: Boolean,
        val images: CatalogCovers?,
        /** Whether the reader says when this book's first page is drawn; the cover stays shut until then. */
        val waitsForPage: Boolean,
        /** When the cover began, so a late overlay still ends the wait at the same moment. */
        val began: TimeSource.Monotonic.ValueTimeMark,
    )

    /**
     * Where a cover stands in the window, kept as it is laid out. An open book may stand among the
     * covers too, so a cover in another [spot] than those is kept apart from them. [ground] is the
     * colour it lies on where that is not the library's paper.
     */
    @Composable
    internal fun Modifier.coverPlace(id: Int, spot: String = "", ground: Color? = null): Modifier = places.placed(this, id, spot, ground)

    /** Where the cover of book [id] in [spot] stands in the window. */
    internal fun coverAt(id: Int, spot: String): Rect? = places.inSpot(id, spot)?.bounds

    internal fun start(book: DemoBook, color: Boolean, images: CatalogCovers?, spot: String = "") {
        // A second touch on the cover that is already opening does not start it over.
        if (opening?.book?.id == book.id) return
        val place = places.inSpot(book.id, spot)?.takeIf { it.visible } ?: return
        val began = TimeSource.Monotonic.markNow()
        // Keep a page this same book showed a moment ago so an opening reported before the tap is
        // not erased; anything older belonged to a reading session that has since been closed.
        shown = shown?.takeIf {
            it.book == book.id && (began - it.at).inWholeMilliseconds <= SHOWN_BEFORE_START_MS
        }
        val format = BookFormat.entries.firstOrNull { it.label == book.f }
        opening = Opening(
            book = book,
            from = place.bounds,
            ground = place.ground,
            picture = pictures[book.id],
            color = color,
            images = images,
            waitsForPage = format != null && openingWaitsForPage(format),
            began = began,
        )
    }

    internal fun end() {
        opening = null
        shelf.letGo()
    }

    /** The book on the screen is about to be left for the library by a link: its cover does not close. */
    fun leaveQuietly() {
        BookClosing.quiet = true
    }

    /** The open book is being left by [leaveQuietly], or slid away by a finger: its cover does not close, finished or not. */
    val leavesQuietly: Boolean get() = BookClosing.quiet || LeftPage.carried

    /** The reader has laid out and drawn the first page of the book with [id]: the cover may go. */
    fun pageShown(id: Int) {
        shown = PageShown(id, TimeSource.Monotonic.markNow())
    }

    internal fun firstPageShown(opening: Opening): Boolean {
        val page = shown ?: return false
        if (page.book != opening.book.id) return false
        // A page shown while this cover is up, or just before it began, is this opening's own.
        return page.at >= opening.began ||
            (opening.began - page.at).inWholeMilliseconds <= SHOWN_BEFORE_START_MS
    }
}

/** Whether this is the iPhone and iPad app, which is built on fewer libraries than the Android one. */
internal expect val libraryOnIos: Boolean

/**
 * Whether the reader reports when the first page of a [format] is drawn, so the cover can wait for
 * that page. A book of another format is taken to be ready as soon as the reader is up.
 */
internal expect fun openingWaitsForPage(format: BookFormat): Boolean

/** How long a cover may stay for a first page that never comes, so a broken book cannot hang on it. */
internal const val PAGE_WAIT_MS = 1500L

/** The whole opening of a book whose page is ready in time: slow enough for the turn of the cover to be seen. */
internal const val OPENING_MS = 1000
internal const val GROW_MS = OPENING_MS * 80 / 100
/** The cover begins to turn while it still grows, if the page is there by then. */
internal const val TURN_FROM_MS = OPENING_MS * 22 / 100
internal const val TURN_MS = OPENING_MS - TURN_FROM_MS

/** On a wide screen the cover is down by this part of the turn; its inside fades off the left page in the rest. */
internal const val LAID_DOWN = 0.82f

/** Upright the cover turns until it is out of sight past the edge; on a wide screen it lies down on the other half. */
private const val TURN_AWAY = 104f
private const val TURN_OVER = 180f

/** How far the eye is from the turning cover. */
private val EYE = 2400.dp

/** [Modifier.graphicsLayer] counts the camera's distance in units of this many pixels. */
private const val CAMERA_UNIT = 72f

/** A cover from a row of a list is laid out no narrower than this, so its words are fit to be seen large. */
internal val LEAST_COVER = 120.dp

/** The library's room around a cover that its shadow reaches. */
private val COVER_SHADOW = 16.dp

/**
 * Whether the cover may begin to turn: [flown] ms after it left its place and [sinceTap] ms after the
 * touch. It turns no sooner than [from] and waits, shut, for the page under it, but never longer than
 * [PAGE_WAIT_MS] after the touch.
 */
internal fun coverMayTurn(flown: Long, sinceTap: Long, pageReady: Boolean, from: Int = TURN_FROM_MS): Boolean =
    flown >= from && (pageReady || sinceTap >= PAGE_WAIT_MS)

/** Where an opening book is at one moment, in the window's own measures. */
internal class CoverFlight(
    /** The shut cover's bounds; it turns on one of their sides. */
    val cover: Rect,
    /** How far it has turned, from 0 to 1, and the same in degrees. */
    val turned: Float,
    val degrees: Float,
    /** The part of the window where the book's page is seen or covered; the library is around it. */
    val page: Rect,
    /** How much of the cover's inside is still there. */
    val lining: Float,
)

/** Where the two halves of a window meet, in its pixels: the left one ends at [left] and the right one begins at [right]. */
internal data class CoverSeam(val left: Float, val right: Float)

/**
 * The fold of a phone that is opened out, which a book opens on there as its two pages lie on both
 * sides of it. Null without an upright fold, and on a phone that folds in three, where the pages
 * follow neither fold.
 */
internal fun WindowLayout.coverSeam(density: Float): CoverSeam? {
    val upright = folds.ifEmpty { listOfNotNull(fold) }.count { it.orientation == FoldOrientation.Vertical }
    if (!isOpenedPhone || upright != 1) return null
    val (near, hidden) = foldHalves()
    return CoverSeam(near.value * density, (near + hidden).value * density)
}

/** Whether a book opens from the middle of the [window], as it does on one wider than tall and on every fold. */
internal fun opensFromMiddle(window: Size, seam: CoverSeam?): Boolean = seam != null || window.width > window.height

/**
 * The opening of a book whose cover stood at [from] in a [window], with the cover [grown] so far and
 * [turning] through its turn, both from 0 to 1. On a window wider than tall the book opens from its
 * middle: the cover comes down on the half where the book begins, which is the right one, or the left
 * for a book read from right to left ([leftHalf] 1), and turns over onto the other. On an opened
 * folding phone the halves are the two sides of its [seam].
 */
internal fun coverFlight(from: Rect, window: Size, grown: Float, turning: Float, leftHalf: Float, seam: CoverSeam? = null): CoverFlight {
    val wide = opensFromMiddle(window, seam)
    val down = wide && turning >= LAID_DOWN
    return turnedCover(
        from, window, grown, leftHalf,
        turned = Motion.Standard.transform(if (wide) (turning / LAID_DOWN).coerceAtMost(1f) else turning),
        lining = if (down) ((1f - turning) / (1f - LAID_DOWN)).coerceIn(0f, 1f) else 1f, down = down, seam = seam,
    )
}

/** The cover of [coverFlight] when it has [turned] so far; once it is [down] on the other half the whole window is the book's. */
internal fun turnedCover(
    from: Rect, window: Size, grown: Float, leftHalf: Float, turned: Float, lining: Float, down: Boolean, seam: CoverSeam? = null,
): CoverFlight {
    val wide = opensFromMiddle(window, seam)
    val left = if (wide) (seam?.right ?: (window.width / 2)) * (1f - leftHalf) else 0f
    val right = if (wide) window.width + ((seam?.left ?: (window.width / 2)) - window.width) * leftHalf else window.width
    val cover = Rect(
        left = from.left + (left - from.left) * grown,
        top = from.top * (1f - grown),
        right = from.right + (right - from.right) * grown,
        bottom = from.bottom + (window.height - from.bottom) * grown,
    )
    return CoverFlight(
        cover = cover,
        turned = turned,
        degrees = turned * if (wide) TURN_OVER else TURN_AWAY,
        page = if (down) Rect(Offset.Zero, window) else cover,
        lining = lining,
    )
}

/** Keeps the library's last drawing for a cover to grow over. Where nothing moves there is nothing to keep. */
@Composable
internal fun Modifier.keptForOpening(): Modifier = keptIn(BookOpening.shelf)

/** Plays the opening and the closing of a book and of a notebook over [state]'s screen, and stands a finished book there. */
@Composable
fun BookOpeningOverlay(state: UiState) {
    NotebookOpeningOverlay(state)
    BookClosingOverlay(state)
    BookFinishingOverlay(state)
    BookSwipeOverlay(state)
    LibraryEffectTouch()
    val opening = BookOpening.opening ?: return
    if (!LocalMotion.current) {
        BookOpening.end()
        return
    }
    val now by rememberUpdatedState(state)
    val reading = state.s("screen") == "reader"
    val grown = remember(opening) { Animatable(0f) }
    val turning = remember(opening) { Animatable(0f) }
    val leftHalf = remember(opening) { Animatable(0f) }
    // Known once the book is read: until then the cover is bound on the left.
    var boundRight by remember(opening) { mutableStateOf(false) }
    var entered by remember(opening) { mutableStateOf(false) }
    val window = LocalWindowInfo.current.containerSize
    val seam = LocalWindowLayout.current.coverSeam(LocalDensity.current.density)
    LaunchedEffect(opening, reading) {
        // Gone back before the book was open: the library is there again, with nothing over it.
        if (reading) entered = true else if (entered) BookOpening.end()
    }
    DisposableEffect(opening) { onDispose { if (BookOpening.opening === opening) BookOpening.end() } }
    LaunchedEffect(opening) {
        val left = TimeSource.Monotonic.markNow()
        launch { grown.animateTo(1f, tween(GROW_MS, easing = Motion.Standard)) }
        fun inReader() = now.s("screen") == "reader"
        fun pageReady() = inReader() && (now.b("r.err") || !opening.waitsForPage || BookOpening.firstPageShown(opening))
        val touched = LibraryEffects.orTouch {
            while (!coverMayTurn(left.elapsedNow().inWholeMilliseconds, opening.began.elapsedNow().inWholeMilliseconds, pageReady())) {
                withFrameNanos { }
            }
            // The book never came up: there is nothing to open the cover onto.
            if (!inReader()) return@orTouch
            // A page reported just now is drawn in the next frame.
            withFrameNanos { }
            boundRight = now.rightToLeft
            if (boundRight && opensFromMiddle(window.toSize(), seam)) leftHalf.animateTo(1f, tween(Motion.SHORT, easing = Motion.Standard))
            turning.animateTo(1f, tween(TURN_MS, easing = LinearEasing))
        }
        // A touch takes the cover away at once, but not off a library the book has not come up over yet.
        if (touched) while (!inReader() && opening.began.elapsedNow().inWholeMilliseconds < PAGE_WAIT_MS) withFrameNanos { }
        BookOpening.end()
    }
    if (window.width <= 0 || window.height <= 0) return
    val whole = window.toSize()
    fun flight() = coverFlight(opening.from, whole, grown.value, turning.value, leftHalf.value, seam)
    val paper = opening.ground ?: Paper
    OverWindow(window) {
        Canvas(Modifier.fillMaxSize()) {
            val at = flight()
            drawShelfAround(at.page, opening.from, paper)
            // The shade the cover throws on the page, drawn in to the hinge as it opens.
            val shut = 1f - at.turned
            val reach = at.cover.width * (0.2f + 0.7f * shut)
            val hinge = if (boundRight) at.cover.right else at.cover.left
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color(0xFF15171C).copy(alpha = 0.42f * shut), Color(0x0015171C)),
                    startX = hinge, endX = if (boundRight) hinge - reach else hinge + reach,
                ),
                at.cover.topLeft, at.cover.size,
            )
        }
        FlyingBookCover(
            opening.book, opening.color, opening.images, opening.picture, laidCover(opening.from),
            coverFlight(opening.from, whole, 1f, 0f, 0f, seam).cover.size, boundRight, ::flight,
        )
    }
}

/** Both sides of the cover of [book], laid out at [front] and [inside] and drawn where its [flight] has it. */
@Composable
internal fun BoxScope.FlyingBookCover(
    book: DemoBook, color: Boolean, images: CatalogCovers?, picture: ImageBitmap?, front: Size, inside: Size,
    boundRight: Boolean, flight: () -> CoverFlight, shown: () -> Float = { 1f },
) {
    val density = LocalDensity.current
    CoverSide(front, inside = false, boundRight, flight, shown) {
        CompositionLocalProvider(LocalCatalogCovers provides images) {
            BookCover(
                book, color,
                Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    val spine = size.width * 0.03f
                    drawRect(
                        Brush.horizontalGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.24f)),
                            startX = if (boundRight) size.width else 0f, endX = if (boundRight) size.width - spine else spine,
                        ),
                        Offset(if (boundRight) size.width - spine else 0f, 0f), Size(spine, size.height),
                    )
                },
                padding = with(density) { (front.width * 0.07f).toDp() }, bare = true, picture = picture,
            )
        }
    }
    CoverSide(inside, inside = true, boundRight, flight, shown) {
        Box(Modifier.fillMaxSize().printedCloth(bookCloth(book.id)))
    }
}

/**
 * Laid over the whole [window] and in its measures: bars that come or go as a book takes the screen
 * move what is under this, and must not move the cover.
 */
@Composable
internal fun OverWindow(window: IntSize, content: @Composable BoxScope.() -> Unit) = Box(
    Modifier.layout { measurable, constraints ->
        val all = measurable.measure(Constraints.fixed(window.width, window.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val here = coordinates?.positionInWindow() ?: Offset.Zero
            all.place(-here.x.roundToInt(), -here.y.roundToInt())
        }
    },
    content = content,
)

/** The screen a cover left, around the [page] that opens, with [ground] where the cover stood at [from]. */
internal fun DrawScope.drawShelfAround(page: Rect, from: Rect, ground: Color) {
    val shelf = BookOpening.shelf.drawn ?: return
    clipRect(page.left, page.top, page.right, page.bottom, ClipOp.Difference) {
        translate(shelf.at.x, shelf.at.y) { drawLayer(shelf.layer) }
        // The cover has left its place on the shelf.
        val shadow = COVER_SHADOW.toPx()
        drawRect(ground, from.topLeft, Size(from.width + shadow, from.height + shadow))
    }
}

/** The size a cover that stood at [from] is laid out at before it is scaled to where it flies. */
@Composable
internal fun laidCover(from: Rect): Size {
    val laid = maxOf(from.width, with(LocalDensity.current) { LEAST_COVER.toPx() })
    return Size(laid, from.height * laid / from.width)
}

/**
 * One side of a cover that turns, its outside or its [inside]. It is laid out once at [size] and only
 * scaled, moved and turned from frame to frame: nothing is measured or loaded again, so the frames
 * keep up with the screen. [shown] is how much of it can be seen as a whole.
 */
@Composable
internal fun BoxScope.CoverSide(
    size: Size, inside: Boolean, boundRight: Boolean, flight: () -> CoverFlight, shown: () -> Float = { 1f }, content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier.align(Alignment.TopStart)
            .requiredSize(with(density) { size.width.toDp() }, with(density) { size.height.toDp() })
            .graphicsLayer {
                val at = flight()
                val hinge = if (boundRight) 1f else 0f
                transformOrigin = TransformOrigin(hinge, 0.5f)
                scaleX = at.cover.width / size.width
                scaleY = at.cover.height / size.height
                translationX = (if (boundRight) at.cover.right else at.cover.left) - size.width * hinge
                translationY = at.cover.center.y - size.height / 2
                // The free edge comes up towards the reader.
                rotationY = if (boundRight) at.degrees else -at.degrees
                cameraDistance = EYE.toPx() / CAMERA_UNIT
                alpha = (if (inside != at.degrees > 90f) 0f else if (inside) at.lining else 1f) * shown()
            },
    ) { content() }
}
