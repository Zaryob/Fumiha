package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.appearSoftly
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.roundToInt

/*
 * The covers of the library moving to their new places when what the shelf holds or its order
 * changes. A cover may go to another row, which the lazy list cannot follow since a row is one item
 * of it, so the places are kept here: where each cover in view stands, and from there the way to
 * wherever the new order has laid it.
 */

/** What a shelf shows: the books in their order, what was asked for, and all the books there are. */
internal class ShelfShown(
    /** Which list this is and how it is laid; the covers of another one have nothing to do with these. */
    val page: String,
    val order: List<Int>,
    /** The order and the filters that were chosen. */
    val asked: String,
    /** Every book of the library, shown here or not. */
    val library: Map<Int, DemoBook>,
    /** How many books stand in a row; one in a list. */
    val across: Int,
)

/** Why the covers move. */
internal class ShelfChange(
    /** The books that were not in the library before. */
    val arrived: Set<Int> = emptySet(),
    /** Those among them that were taken out a while ago and are put back. */
    val returned: Set<Int> = emptySet(),
    /** The books on this shelf that are not in the library any more. */
    val removed: Set<Int> = emptySet(),
    /** Books of another device that are on this one now, each with the number it has here. */
    val fetched: Map<Int, Int> = emptyMap(),
    /** Whether every cover goes straight to its place, or one that changes its row comes in at the side of the new one. */
    val straight: Boolean = true,
) {
    val length: Int get() = if (removed.isEmpty()) SHELF_MS else REMOVE_MS
    /** The others close a gap once the book is off the shelf, and otherwise set out at once. */
    val wait: Float get() = if (removed.isEmpty()) 0f else 0.22f
    /** How much later than the first cover the last one in view sets out, so that it still comes in time. */
    val lastLag: Float get() = minOf(LAST_LAG, 1f - wait - SLIDE)

    /** Whether the label of book [id] is put on once its cover is in its place: only a book new to the library has it so. */
    fun labelledLast(id: Int): Boolean = id in arrived && id !in returned
}

/**
 * What moves the covers from [old] to [new], or null where the new shelf is simply there: the first
 * one seen, the first books of an empty library, another list, or an order that only followed from a
 * book having been read. The books in [taken] were in the library before.
 */
internal fun shelfChange(old: ShelfShown?, new: ShelfShown, taken: Set<Int> = emptySet()): ShelfChange? {
    if (old == null || old.page != new.page || old.library.isEmpty() || old.order == new.order) return null
    val come = new.library.keys - old.library.keys
    val gone = old.library.keys - new.library.keys
    if (come.isEmpty() && gone.isEmpty() && old.asked == new.asked) return null
    val away = gone.mapNotNull(old.library::get).filter { it.elsewhere && it.filename.isNotBlank() }.associateBy { it.filename }
    val fetched = come.mapNotNull(new.library::get).filter { !it.elsewhere }.mapNotNull { here -> away[here.filename]?.let { it.id to here.id } }.toMap()
    return ShelfChange(
        arrived = come - fetched.values.toSet(), returned = come.intersect(taken),
        removed = gone.intersect(old.order.toSet()) - fetched.keys, fetched = fetched,
        straight = new.across == 1 || come.isEmpty() && gone.isEmpty(),
    )
}

/** How far a cover is from its place, in pixels, how large it is and how much of it is there. */
internal data class ShelfPose(val x: Float = 0f, val y: Float = 0f, val scale: Float = 1f, val alpha: Float = 1f) {
    companion object { val Rest = ShelfPose() }
}

/** The whole way of the covers, however many there are. */
internal const val SHELF_MS = 440

/** The same when books are taken out: they are lifted off first. */
internal const val REMOVE_MS = 460

/** The part of the whole one cover takes to slide. */
private const val SLIDE = 0.7f

/** How much later than the first cover the last one in view sets out: eight milliseconds for each on a phone. */
private const val LAST_LAG = 0.126f

/** The part of the way from [from] to [to] that has been covered at [t]. */
internal fun part(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/** How much later a cover at [place] sets out than the one at the head of the [frame], [last] at its foot, all of them following each other row by row. */
internal fun shelfLag(place: Offset, height: Float, frame: Rect, last: Float = LAST_LAG): Float {
    if (frame.width <= 0f || frame.height <= 0f) return 0f
    val along = (place.x - frame.left) / frame.width * height
    return ((place.y - frame.top + along) / frame.height).coerceIn(0f, 1f) * last
}

/** A cover on its straight way at [t] of the whole, from the [start] it was seen at to its rest. */
internal fun slidePose(t: Float, start: ShelfPose, lag: Float): ShelfPose {
    val left = 1f - Motion.Standard.transform(part(t, lag, lag + SLIDE))
    return ShelfPose(start.x * left, start.y * left, 1f + (start.scale - 1f) * left, 1f - (1f - start.alpha) * left)
}

/** A cover that was not on the shelf though the library had it: it comes to be seen in its place. */
internal fun showPose(t: Float): ShelfPose = ShelfPose(alpha = Motion.Enter.transform(part(t, 0.3f, 0.9f)))

/** How far above its place, in dp, and how much larger a new cover is as it begins to come down. */
private const val DROP = 34f
private const val DROP_LARGER = 0.1f

/** A new cover coming down from above into its place, once the others have begun to make room. */
internal fun arrivePose(t: Float, dp: Float): ShelfPose {
    val left = 1f - Motion.Enter.transform(part(t, 0.3f, 0.9f))
    return ShelfPose(y = -DROP * dp * left, scale = 1f + DROP_LARGER * left, alpha = part(t, 0.3f, 0.5f))
}

/** How much of a new cover's label is there: it is put on last. */
internal fun labelSize(t: Float): Float = Motion.Enter.transform(part(t, 0.8f, 1f))

/** How far beside its place, in dp, a cover begins that has gone to another row to make room or to close a gap. */
private const val ASIDE = 26f

/** A cover come to another row, in at the side it was on before: [from] tells which. */
internal fun asidePose(t: Float, from: Float, lag: Float, dp: Float): ShelfPose {
    val left = 1f - Motion.Standard.transform(part(t, lag, lag + SLIDE))
    return ShelfPose(x = (if (from < 0f) -ASIDE else ASIDE) * dp * left, alpha = 1f - left)
}

/** How far a cover is lifted off the shelf, in dp, and how much smaller it is once it is gone. */
private const val LIFT = 14f
private const val LIFT_SMALLER = 0.14f

/** A cover taken out of the library, lifted off the shelf. */
internal fun liftPose(t: Float, dp: Float): ShelfPose {
    val gone = Motion.Exit.transform(part(t, 0f, 0.42f))
    return ShelfPose(y = -LIFT * dp * gone, scale = 1f - LIFT_SMALLER * gone, alpha = 1f - gone)
}

/** A cover the filter leaves out, going where it stands. */
internal fun fadePose(t: Float): ShelfPose = ShelfPose(alpha = 1f - Motion.Exit.transform(part(t, 0f, 0.42f)))

/** A cover sliding out of view over the edge that is [y] away. */
internal fun outPose(t: Float, y: Float, lag: Float): ShelfPose =
    ShelfPose(y = y * Motion.Standard.transform(part(t, lag, lag + SLIDE)))

/** A cover in the list, on the screen or just off it. */
internal class ShelfCell(var book: DemoBook) {
    var pose = ShelfPose.Rest
}

/** Where a cover was last seen at rest, in the window. */
private class SeenCover(val cell: ShelfCell, val at: Rect)

/** Where a cover in view stood as the shelf changed: at rest, or on a way that was cut short. */
internal class ShelfStart(val book: DemoBook, val at: Rect, val pose: ShelfPose) {
    val from: Offset get() = Offset(at.left + pose.x, at.top + pose.y)
}

/** A cover that has no place in view any more, drawn once more on its way out. */
internal class ShelfGhost(val start: ShelfStart, val pose: (t: Float, frame: Rect, dp: Float) -> ShelfPose)

/** One change of the shelf being played: the covers that were in view, from where they stood. */
internal class ShelfFlight(
    val change: ShelfChange,
    starts: Map<Int, ShelfStart>,
    before: List<Int>,
    after: List<Int>,
    private val across: Int,
) {
    val progress = Animatable(0f)
    private val starts = starts.mapKeys { (id, _) -> change.fetched[id] ?: id }
    private val old = before.withIndex().associate { (index, id) -> (change.fetched[id] ?: id) to index }
    private val new = after.withIndex().associate { it.value to it.index }
    private val firstOld = this.starts.keys.mapNotNull(old::get).minOrNull()

    /** The covers there were as the change was first laid out. One scrolled to later is simply there. */
    private var cast: Set<Int>? = null

    /** How far the cover of book [id] is from its place [here], in a shelf that is seen in [frame]. */
    fun poseOf(id: Int, here: Offset, size: Size, frame: Rect, dp: Float, t: Float = progress.value): ShelfPose {
        if (cast?.contains(id) == false) return ShelfPose.Rest
        if (id in change.arrived) return arrivePose(t, dp)
        if (firstOld == null) return ShelfPose.Rest
        val lag = change.wait + shelfLag(here, size.height, frame, change.lastLag)
        val start = starts[id]
        val index = old[id]
        return when {
            start != null -> {
                val way = start.from - here
                // One caught on its way goes on from there, faint as it may be.
                if (change.straight || start.pose != ShelfPose.Rest || sameRow(id)) slidePose(t, start.pose.copy(x = way.x, y = way.y), lag)
                else asidePose(t, way.x, lag, dp)
            }
            index == null -> showPose(t)
            !change.straight -> asidePose(t, 0f, lag, dp)
            // It was out of sight, so it comes in over the edge it was behind.
            else -> slidePose(t, ShelfPose(y = (if (index < firstOld) frame.top - size.height else frame.bottom) - here.y), lag)
        }
    }

    /** Whether the cover stays in its row. Its height does not tell: a line of words over the shelf may go as the new book comes, and move every row. */
    private fun sameRow(id: Int): Boolean = old.getValue(id) / across == new.getValue(id) / across

    /** How large the label of book [id] is, which is put on a new cover once that is in its place. */
    fun labelOf(id: Int): Float = if (change.labelledLast(id)) labelSize(progress.value) else 1f

    /** What was in view and is not among the covers laid out now, which are those in [laid]. */
    fun ghosts(laid: Set<Int>): List<ShelfGhost> {
        cast = laid
        val firstNew = laid.mapNotNull(new::get).minOrNull() ?: 0
        // A cover that goes on to a row out of sight is gone from this one at once, as in the rows that are seen.
        return starts.filterKeys { it !in laid && (change.straight || it !in new) }.map { (id, start) ->
            val index = new[id]
            if (id in change.removed) ShelfGhost(start) { t, _, dp -> liftPose(t, dp) }
            else if (index == null) ShelfGhost(start) { t, _, _ -> fadePose(t) }
            else ShelfGhost(start) { t, frame, _ ->
                val edge = if (index < firstNew) frame.top - start.at.height else frame.bottom
                outPose(t, edge - start.from.y, change.wait + shelfLag(start.from, start.at.height, frame, change.lastLag))
            }
        }
    }
}

/**
 * Where the covers of the library stand. It outlives the pages that take the shelf's place for a
 * while, such as the one its order is chosen on, and goes with the library itself: coming back from a
 * book finds the shelf at rest.
 */
internal class ShelfMemory {
    private var shown: ShelfShown? = null
    private val seen = HashMap<Int, SeenCover>()
    private val cells = HashMap<Int, ShelfCell>()
    /** Covers taken out of the list whose places are dropped once the shelf is laid out again without them. */
    private val loose = HashSet<Int>()
    /** The books that went out of the library while it was on the screen. */
    private val taken = HashSet<Int>()
    private val pictures = HashMap<Int, ImageBitmap>()
    private var root: LayoutCoordinates? = null
    private var frame = Rect.Zero

    var flight by mutableStateOf<ShelfFlight?>(null)
        private set

    val laid: Set<Int> get() = cells.keys.toSet()

    /** The shelf is about to show [now]. The covers set out if that is a change to be seen, and if anything [moves]. */
    fun show(now: ShelfShown, moves: Boolean) {
        val before = shown
        if (before === now) return
        shown = now
        val put = taken.toSet()
        if (before != null) taken += before.library.keys - now.library.keys
        taken -= now.library.keys
        if (before != null && before.page != now.page) {
            still()
            seen.clear()
            return
        }
        if (before == null || before.order == now.order) return
        val change = if (moves) shelfChange(before, now, put) else null
        if (change == null) return still()
        val starts = seen.filterValues { it.at.overlaps(frame) }.mapValues { (_, it) -> ShelfStart(it.cell.book, it.at, it.cell.pose) }
        flight = ShelfFlight(change, starts, before.order, now.order, now.across)
    }

    /** The covers are in their places, wherever they were on their way. */
    fun still() {
        flight = null
        seen.values.forEach { it.cell.pose = ShelfPose.Rest }
    }

    /** Nothing may move: no place is kept. */
    fun forget() {
        still()
        shown = null
        seen.clear()
        taken.clear()
        pictures.clear()
    }

    fun landed(flight: ShelfFlight) {
        if (this.flight === flight) this.flight = null
    }

    fun enter(cell: ShelfCell) {
        cells[cell.book.id] = cell
    }

    fun leave(id: Int, cell: ShelfCell) {
        if (cells[id] !== cell) return
        cells.remove(id)
        loose += id
    }

    fun rootPlaced(at: LayoutCoordinates) {
        root = at
        frame = Rect(at.positionInWindow(), at.size.toSize())
    }

    /** The shelf's own bounds in the window, now. */
    fun frame(): Rect = root?.takeIf { it.isAttached }?.let { Rect(it.positionInWindow(), it.size.toSize()) } ?: frame

    fun placed(id: Int, cell: ShelfCell, at: LayoutCoordinates) {
        if (cells[id] !== cell) return
        seen[id] = SeenCover(cell, Rect(at.positionInWindow(), at.size.toSize()))
        if (loose.isEmpty()) return
        loose.forEach { if (it !in cells) { seen.remove(it); pictures.remove(it) } }
        loose.clear()
    }

    /** The cover of book [id] where it is at hand, so that one laid out anew is not bare for a moment. */
    fun picture(id: Int): ImageBitmap? = pictures[id] ?: BookOpening.pictures[id] ?: CoverPictures.of(id)

    fun keepPicture(id: Int, picture: ImageBitmap) {
        if (id in cells) pictures[id] = picture
    }
}

/** The places of the library's covers, where anything may move. */
internal val LocalShelfMemory = staticCompositionLocalOf<ShelfMemory?> { null }

/** Keeps the places of the covers for as long as the library is on the screen. */
@Composable
internal fun ShelfKeeper(content: @Composable () -> Unit) {
    val memory = remember { ShelfMemory() }
    val moves = LocalMotion.current
    if (!moves) memory.forget()
    CompositionLocalProvider(LocalShelfMemory provides memory.takeIf { moves }, content = content)
}

/**
 * The place of a shelf's [content], which shows [books] in this order. Each cover in it is marked
 * [onShelf]; [cover] draws one that is not in the content any more, on its way out. [across] is how many
 * stand in a row, one in a list.
 */
@Composable
internal fun Shelf(state: UiState, books: List<DemoBook>, across: Int, cover: @Composable (DemoBook) -> Unit, content: @Composable () -> Unit) {
    val memory = LocalShelfMemory.current ?: return content()
    val window = LocalWindowInfo.current.containerSize
    val now = remember(state, books, across, window) {
        ShelfShown(
            page = listOf(state.s("lib.source", "all"), state.s("lib.dir"), state.i("lib.shelf", -1), across, window).joinToString("/"),
            order = books.map { it.id },
            asked = (listOf(state.s("lib.sort"), state.b("lib.asc"), state.b("lib.favorites")) + filterGroups.keys.map { state.strings("lib.f.$it") }).joinToString("/"),
            library = (state.books + state.elsewhereShown).associateBy { it.id },
            across = across,
        )
    }
    // A book being opened from here comes to the head at once, under its own cover: that is no change to be seen.
    // The shelf a closing book comes back to lies still as well.
    memory.show(now, moves = Snapshot.withoutReadObservation { BookOpening.opening == null && BookClosing.flight == null })
    DisposableEffect(memory) { onDispose { memory.still() } }
    val flight = memory.flight
    LaunchedEffect(flight) {
        if (flight == null) return@LaunchedEffect
        // A touch stands every cover in its place at once.
        LibraryEffects.orTouch { flight.progress.animateTo(1f, tween(flight.change.length, easing = LinearEasing)) }
        memory.landed(flight)
    }
    Box(Modifier.fillMaxSize().onPlaced(memory::rootPlaced).onGloballyPositioned(memory::rootPlaced)) {
        content()
        // Laid out after the content, so it is known by then which covers have a place in it. They lie
        // under it, where they take no touch.
        if (flight != null) key(flight) {
            BoxWithConstraints(Modifier.matchParentSize().zIndex(-1f).clipToBounds().clearAndSetSemantics { }) {
                remember(flight) { flight.ghosts(memory.laid) }.forEach { ShelfGhostCover(memory, flight, it, cover) }
            }
        }
    }
}

@Composable
private fun ShelfGhostCover(memory: ShelfMemory, flight: ShelfFlight, ghost: ShelfGhost, cover: @Composable (DemoBook) -> Unit) {
    val start = ghost.start
    val covers = LocalCatalogCovers.current
    // The library may not know the book any more: its cover is the one that was seen.
    val kept = remember(ghost) { memory.picture(start.book.id) }
    val images = remember(ghost, covers) { covers?.let { CatalogCovers(it.revision) { kept } } }
    Box(
        Modifier.layout { measurable, _ ->
            val all = measurable.measure(Constraints.fixedWidth(start.at.width.roundToInt()))
            layout(all.width, all.height) {
                val frame = memory.frame()
                val pose = ghost.pose(flight.progress.value, frame, density)
                all.placeWithLayer(0, 0) {
                    take(pose)
                    transformOrigin = TransformOrigin(0.5f, 0.6f)
                    translationX += start.from.x - frame.left
                    translationY += start.from.y - frame.top
                    scaleX *= start.pose.scale
                    scaleY *= start.pose.scale
                    alpha *= start.pose.alpha
                }
            }
        },
    ) { CompositionLocalProvider(LocalCatalogCovers provides images) { cover(start.book) } }
}

private fun GraphicsLayerScope.take(pose: ShelfPose) {
    translationX = pose.x
    translationY = pose.y
    scaleX = pose.scale
    scaleY = pose.scale
    alpha = pose.alpha
    // The shadow lies outside a cover's bounds and must not be cut off while the cover is faint.
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** The cover of [book] with all that is under it, on a [Shelf]: it slides to this place from the one it had. */
@Composable
internal fun Modifier.onShelf(book: DemoBook): Modifier {
    val memory = LocalShelfMemory.current ?: return this
    val id = book.id
    val cell = remember(memory, id) { ShelfCell(book) }
    cell.book = book
    DisposableEffect(memory, cell) {
        memory.enter(cell)
        onDispose { memory.leave(id, cell) }
    }
    return onGloballyPositioned { memory.placed(id, cell, it) }.layout { measurable, constraints ->
        val all = measurable.measure(constraints)
        layout(all.width, all.height) {
            val flight = memory.flight
            val here = if (flight == null) null else coordinates?.positionInWindow()
            val pose = if (flight == null || here == null) ShelfPose.Rest
            else flight.poseOf(id, here, Size(all.width.toFloat(), all.height.toFloat()), memory.frame(), density)
            cell.pose = pose
            if (flight == null) all.place(0, 0) else all.placeWithLayer(0, 0) { take(pose) }
        }
    }
}

/**
 * The label on the cover of book [id]. On a book that comes while the shelf is on the screen it is
 * put on last; wherever else a cover is shown, its label is there with it from the first frame.
 */
@Composable
internal fun Modifier.labelOnShelf(id: Int): Modifier = putOnLast(id)

/**
 * A row of the list. On a book that comes while the shelf is on the screen it fades in and rises;
 * wherever else a row is shown, it is there with the page from its first frame.
 */
@Composable
internal fun Modifier.appearOnShelf(id: Int, rise: Dp): Modifier {
    val memory = LocalShelfMemory.current
    val arrived = remember(memory, id) {
        Snapshot.withoutReadObservation { memory?.flight }?.change?.labelledLast(id) == true
    }
    return if (arrived) appearSoftly(rise) else this
}

/** What says that book [id] is new: it is put on once the new cover is in its place, growing from [origin]. */
@Composable
internal fun Modifier.putOnLast(id: Int, origin: TransformOrigin = TransformOrigin.Center): Modifier {
    val memory = LocalShelfMemory.current
    val flight = remember(memory, id) { Snapshot.withoutReadObservation { memory?.flight }?.takeIf { it.change.labelledLast(id) } } ?: return this
    return graphicsLayer {
        val size = if (memory?.flight === flight) flight.labelOf(id) else 1f
        scaleX = size
        scaleY = size
        transformOrigin = origin
    }
}
