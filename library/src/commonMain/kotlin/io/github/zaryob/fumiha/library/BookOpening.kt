package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A book opening from its cover: the cover grows from where it stood on the shelf to fill the
 * screen, and fades as the book comes up under it. The library keeps where each cover is; a touch
 * that opens one starts it, and [BookOpeningOverlay], drawn over everything at the app's root, plays it.
 */
object BookOpening {
    private val covers = HashMap<Pair<Int, String>, Rect>()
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
        val color: Boolean,
        val images: CatalogCovers?,
        /** A book the reading view lays out asynchronously is blank until its first page is drawn. */
        val waitsForPage: Boolean,
        /** When the cover began, so a late overlay still ends the wait at the same moment. */
        val began: TimeSource.Monotonic.ValueTimeMark,
    )

    /**
     * Where a cover stands in the window, kept as it is laid out. An open book may stand among the
     * covers too, so a cover in another [spot] than those is kept apart from them.
     */
    internal fun Modifier.coverPlace(id: Int, spot: String = ""): Modifier = onGloballyPositioned { covers[id to spot] = it.boundsInWindow() }

    /** Where the cover of book [id] in [spot] stands in the window. */
    internal fun coverAt(id: Int, spot: String): Rect? = covers[id to spot]

    internal fun start(book: DemoBook, color: Boolean, images: CatalogCovers?, spot: String = "") {
        val from = covers[book.id to spot]?.takeIf { it.width > 0f && it.height > 0f } ?: return
        val began = TimeSource.Monotonic.markNow()
        // Keep a page this same book showed a moment ago so an opening reported before the tap is
        // not erased; anything older belonged to a reading session that has since been closed.
        shown = shown?.takeIf {
            it.book == book.id && (began - it.at).inWholeMilliseconds <= SHOWN_BEFORE_START_MS
        }
        val format = BookFormat.entries.firstOrNull { it.label == book.f }
        opening = Opening(
            book = book,
            from = from,
            color = color,
            images = images,
            waitsForPage = format != null && openingWaitsForPage(format),
            began = began,
        )
    }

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
 * Whether the reading view lays [format] out asynchronously and only then reports its first page,
 * so its cover must wait for that page instead of fading at once.
 */
internal expect fun openingWaitsForPage(format: BookFormat): Boolean

/** How long a cover may stay for a first page that never comes, so a broken book cannot hang on it. */
private const val PAGE_WAIT_MS = 1500L

@Composable
fun BookOpeningOverlay() {
    val opening = BookOpening.opening ?: return
    if (!LocalMotion.current) {
        BookOpening.opening = null
        return
    }
    val progress = remember(opening) { Animatable(0f) }
    // A book that waits for its page keeps its cover whole until the page is there to be shown.
    val whole = remember(opening) { Animatable(1f) }
    LaunchedEffect(opening) {
        progress.animateTo(1f, tween(Motion.LONG, easing = Motion.Standard))
        if (opening.waitsForPage) {
            // The sheet under the cover is blank until the first page is laid out: hold the cover
            // over it, and let it go with the page unseen if the book never shows one in time.
            val drawn = BookOpening.firstPageShown(opening)
            withTimeoutOrNull((PAGE_WAIT_MS - opening.began.elapsedNow().inWholeMilliseconds).coerceAtLeast(0L)) {
                snapshotFlow { BookOpening.firstPageShown(opening) }.first { it }
            }
            // A page shown before this frame has had its frame to be drawn; one that arrives just
            // now waits one more, so the cover never lifts off a blank sheet.
            if (!drawn) withFrameNanos { }
            // Quick, so the text is fully seen sooner; the page is already under it.
            whole.animateTo(0f, tween(Motion.QUICK, easing = Motion.Exit))
        }
        BookOpening.opening = null
    }
    var origin by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        // The cover is drawn on the very first frame, before the overlay has been laid out: its
        // own place is only known afterwards, and waiting for it would show the empty book below.
        val here = origin ?: Offset.Zero
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val from = opening.from.translate(-here.x, -here.y)
        val density = LocalDensity.current
        // The cover is laid out once, where it stood, and only scaled and moved from frame to frame:
        // nothing is measured or loaded again while it grows, so the frames keep up with the screen.
        Box(
            Modifier
                .offset { IntOffset(from.left.roundToInt(), from.top.roundToInt()) }
                .size(with(density) { from.width.toDp() }, with(density) { from.height.toDp() })
                .graphicsLayer {
                    val p = progress.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    scaleX = 1f + (width / from.width - 1f) * p
                    scaleY = 1f + (height / from.height - 1f) * p
                    translationX = -from.left * p
                    translationY = -from.top * p
                    // Whole while it grows, then gone as the book shows under it. A book that waits
                    // for its first page fades only once that page is drawn.
                    alpha = if (opening.waitsForPage) whole.value
                    else if (p < 0.55f) 1f else (1f - (p - 0.55f) / 0.45f).coerceIn(0f, 1f)
                },
        ) {
            CompositionLocalProvider(LocalCatalogCovers provides opening.images) {
                BookCover(opening.book, opening.color, Modifier.fillMaxSize(), padding = with(density) { (from.width * 0.07f).toDp() })
            }
        }
    }
}
