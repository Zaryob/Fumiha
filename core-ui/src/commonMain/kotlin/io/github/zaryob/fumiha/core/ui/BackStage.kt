package io.github.zaryob.fumiha.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * A Back gesture as the platform sees it: Android's own, or the swipe from the left edge of an
 * iPhone. It only says where the finger is. What Back does is asked for in the usual way, once, when
 * the gesture has ended well; one that is given up asks for nothing.
 */
@Stable
class BackSwipe {
    var active by mutableStateOf(false)
        private set
    /** How far the page has been drawn, from 0 to 1. It keeps its last value when the finger is gone. */
    var progress by mutableFloatStateOf(0f)
        private set
    /** How far the finger went down from where it began, in dp; less than nothing when it went up. */
    var lean by mutableFloatStateOf(0f)
        private set
    /** The finger came in from the right edge. */
    var fromRight by mutableStateOf(false)
        private set

    /** What lies open over the screens that follow this gesture, the last one on top: each has a gesture of its own to follow. */
    private val over = mutableListOf<BackSwipe>()
    /** The one of them that follows the gesture under way. */
    private var follows: BackSwipe? = null

    /** Whether a gesture is under way, whoever follows it. */
    val underWay: Boolean get() = follows?.underWay ?: active

    /** From now on, and until [close], a gesture is followed by [page] and not by what lies under it. */
    fun open(page: BackSwipe) {
        over += page
    }

    fun close(page: BackSwipe) {
        over -= page
        if (follows === page) follows = null
        page.end()
    }

    fun begin(fromRight: Boolean = false) {
        end()
        over.lastOrNull()?.let {
            follows = it
            return it.begin(fromRight)
        }
        this.fromRight = fromRight
        progress = 0f
        lean = 0f
        active = true
    }

    fun move(progress: Float, lean: Float) {
        follows?.let { return it.move(progress, lean) }
        if (!active) return
        this.progress = progress.coerceIn(0f, 1f)
        this.lean = lean
    }

    /** The finger is gone, whether Back follows or not. */
    fun end() {
        follows?.end()
        follows = null
        active = false
    }
}

/** The Back gesture the screens drawn here follow, where the platform has one. */
val LocalBackSwipe = staticCompositionLocalOf<BackSwipe?> { null }

/** The gesture for what is [open] over the screens here, which follows it in their place; null where the platform has none. */
@Composable
fun openBackSwipe(open: Boolean): BackSwipe? {
    val whole = LocalBackSwipe.current ?: return null
    val own = remember(whole) { BackSwipe() }
    if (open) DisposableEffect(whole, own) {
        whole.open(own)
        onDispose { whole.close(own) }
    }
    return own
}

/** How much of the page's way a finger has gone that [moved] so many dp over a window [width] dp wide. */
fun backProgress(moved: Float, width: Float): Float =
    if (width <= 0f) 0f else (moved / (width * if (width < 600f) 0.55f else 0.35f)).coerceIn(0f, 1f)

/**
 * Whether a finger let go of [moved] dp from the edge goes back. At [speed] dp a second it may be on
 * its way back to the edge: then it has changed its mind.
 */
fun backFinishes(moved: Float, speed: Float): Boolean = moved > 48f && speed > -200f

/**
 * A screen of the app as Back sees it: its [name], and whether it is a [page] lying on another one.
 * What is not, like the tabs of a phone's bar, only gives way to a finger and not to a press. One
 * that is [apart] has a way of its own to come and go.
 */
data class BackPlace(val name: String, val page: Boolean = true, val apart: Boolean = false)

/** How a page on its way out is drawn: moved by [x] dp and [y] dp, at [scale] of its size. */
internal data class BackPose(val x: Float, val y: Float, val scale: Float, val alpha: Float, val lift: Float)

/** After the finger is gone, how long a page takes to leave or to fall back into its place. */
const val BACK_MS = Motion.SHORT

/** The page drawn [progress] of the way by a finger that leans by [lean] dp, and [gone], from 0 to 1, of its way out of a window [width] dp wide. */
internal fun backPose(progress: Float, lean: Float, gone: Float, width: Float, fromRight: Boolean = false): BackPose {
    val out = Motion.Exit.transform(gone)
    val x = -10f * progress + width * 0.5f * out
    return BackPose(
        x = if (fromRight) -x else x,
        y = lean * 0.06f * progress,
        scale = 1f - 0.14f * progress - 0.04f * out,
        alpha = 1f - (out / 0.6f).coerceIn(0f, 1f),
        lift = if (progress > 0f) 6f + 14f * progress else 0f,
    )
}

/**
 * Whether the page at [was] leaves over the one at [now]. After a finger, when [shown] was to be seen
 * underneath, it does if Back really led there; after a press, if it was a page lying on [under].
 */
internal fun backLeaves(was: BackPlace, now: BackPlace, under: BackPlace?, shown: BackPlace?): Boolean = when {
    was.apart || now.apart || was == now -> false
    shown != null -> now == shown
    else -> was.page && now == under
}

/**
 * The page in view, the one shown under it while a finger draws it aside, and the picture of one that
 * is leaving. The page is drawn into [front] and keeps it as it goes, while the next one is drawn into
 * [back]; [empty] lets go of what was drawn in one.
 */
internal class BackStageState<P : Any>(private var front: P, private var back: P, val below: P, private var place: BackPlace, private val empty: (P) -> Unit) {
    class Leaving<P>(val picture: P, val progress: Float, val lean: Float, val fromRight: Boolean, val overBelow: Boolean)

    /** What lies under the page in view, asked of the state it was last drawn from. */
    private var under: () -> BackPlace? = { null }
    private var drawn = false
    /** Counts the changes of place. What is drawn by it is drawn again at each, so that every page has its picture. */
    var changes by mutableIntStateOf(0)
        private set
    var belowDrawn = false

    /** The place shown underneath, for as long as the page over it is not back at rest. */
    var shown by mutableStateOf<BackPlace?>(null)
        private set
    var leaving by mutableStateOf<Leaving<P>?>(null)
        private set
    /** How much is left of the finger's way while the page falls back. */
    var kept by mutableFloatStateOf(0f)
        private set
    var gone by mutableFloatStateOf(0f)
        private set

    fun update(now: BackPlace, under: () -> BackPlace?, swipe: BackSwipe?, moves: Boolean) {
        val was = place
        val before = this.under
        place = now
        this.under = under
        if (!moves) {
            stop()
            shown = null
            drawn = false
            return
        }
        if (was != now) {
            val seen = shown
            val leaves = drawn && backLeaves(was, now, if (was.page && seen == null) before() else null, seen)
            stop()
            if (leaves) {
                leaving = if (seen != null && swipe != null) Leaving(front, progress(swipe), swipe.lean, swipe.fromRight, belowDrawn)
                else Leaving(front, 0f, 0f, fromRight = false, overBelow = false)
                gone = 0f
                front = back.also { back = front }
            }
            shown = null
            drawn = false
            changes++
        }
        if (swipe?.active == true && shown == null) under()?.let {
            stop()
            belowDrawn = false
            shown = it
        }
        if (swipe?.active == true) kept = 1f
    }

    fun progress(swipe: BackSwipe): Float = when {
        shown == null -> 0f
        swipe.active -> swipe.progress
        else -> swipe.progress * kept
    }

    suspend fun fallBack() {
        if (shown == null) return
        animate(1f, 0f, animationSpec = tween(BACK_MS, easing = Motion.Enter)) { left, _ -> kept = left }
        shown = null
        empty(below)
    }

    suspend fun leave() {
        animate(0f, 1f, animationSpec = tween(BACK_MS, easing = LinearEasing)) { at, _ -> gone = at }
        stop()
    }

    /** What is leaving is gone at once. */
    fun stop() {
        val picture = leaving?.picture ?: return
        leaving = null
        empty(picture)
        empty(below)
    }

    /** Where the page in view is to be drawn now. */
    fun pictureToDraw(): P {
        changes
        drawn = true
        return front
    }
}

/** Draws the page in view with [content], as far aside as the finger has it. */
private fun DrawScope.drawFront(stage: BackStageState<GraphicsLayer>, swipe: BackSwipe?, content: DrawScope.() -> Unit) {
    val picture = stage.pictureToDraw()
    picture.record { content() }
    drawPageAside(picture, swipe?.let(stage::progress) ?: 0f, swipe?.lean ?: 0f, 0f, swipe?.fromRight == true)
}

private fun DrawScope.drawLeaving(stage: BackStageState<GraphicsLayer>) {
    val page = stage.leaving ?: return
    if (page.overBelow) drawLayer(stage.below)
    drawPageAside(page.picture, page.progress, page.lean, stage.gone, page.fromRight)
}

/**
 * Draws the [picture] of a page [progress] of the way aside under a finger that leans by [lean] dp,
 * and [gone], from 0 to 1, of its way out from there.
 */
fun DrawScope.drawPageAside(picture: GraphicsLayer, progress: Float, lean: Float, gone: Float, fromRight: Boolean) {
    val pose = backPose(progress, lean, gone, size.width / density, fromRight)
    picture.pivotOffset = Offset(if (fromRight) 0f else size.width, size.height / 2)
    picture.translationX = pose.x.dp.toPx()
    picture.translationY = pose.y.dp.toPx()
    picture.scaleX = pose.scale
    picture.scaleY = pose.scale
    picture.alpha = pose.alpha
    if (pose.lift > 0f) picture.setRectOutline(Offset.Zero, androidx.compose.ui.geometry.Size(size.width, size.height))
    picture.shadowElevation = pose.lift.dp.toPx()
    drawLayer(picture)
}

/** Lets go of all that was drawn in it. */
private fun GraphicsLayer.empty() = record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) { }

/**
 * Shows [content], the screen at [place]. While [swipe] is under way the screen follows the finger,
 * smaller than it was, and [beneath] is drawn at rest behind it: the screen Back leads to, whose place
 * [under] tells, or none where Back changes nothing that can be drawn here. When Back is done the
 * page that was left goes out over the new one; that is in place, and takes a touch, from the first moment.
 *
 * [content] stays where it is through all of this and is given its new state as ever. [beneath] is
 * only looked at: it takes no touch and no focus, and what it draws must send no action.
 * On e-ink, and wherever nothing may move, [content] is all there is.
 */
@Composable
fun BackStage(
    place: BackPlace,
    under: () -> BackPlace?,
    swipe: BackSwipe?,
    modifier: Modifier = Modifier,
    beneath: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val first = rememberGraphicsLayer()
    val second = rememberGraphicsLayer()
    val below = rememberGraphicsLayer()
    val stage = remember(first, second, below) { BackStageState(first, second, below, place) { it.empty() } }
    val moves = LocalMotion.current && !LocalEInk.current
    stage.update(place, under, swipe, moves)
    LaunchedEffect(stage, swipe?.active == true, stage.shown) { if (swipe?.active != true) stage.fallBack() }
    LaunchedEffect(stage, stage.leaving) { if (stage.leaving != null) stage.leave() }
    val touched = if (stage.leaving == null) Modifier else Modifier.pointerInput(stage) {
        awaitPointerEventScope {
            while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) stage.stop()
        }
    }
    Box(modifier.then(touched)) {
        if (stage.shown != null) SeenBeneath(stage.below, { stage.belowDrawn = true }, Modifier.matchParentSize(), beneath)
        // A page is drawn as a picture that can be moved and that outlasts it; a tab only under a finger.
        val pictured = moves && !place.apart && (place.page || stage.shown != null)
        Box(
            // Drawn straight into the picture: a layer in between would go on showing the next page in the one that leaves.
            if (!pictured) Modifier else Modifier.drawWithContent { drawFront(stage, swipe) { this@drawWithContent.drawContent() } },
        ) { content() }
        if (stage.leaving != null) Spacer(Modifier.matchParentSize().drawBehind { drawLeaving(stage) })
    }
}

/** A screen that is only looked at, under the one a finger draws aside: it takes no touch and no focus and sends no action. It leaves its picture in [picture]. */
@Composable
fun SeenBeneath(picture: GraphicsLayer, drawn: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(
    modifier.clearAndSetSemantics { }.focusProperties { canFocus = false }.drawWithContent {
        picture.record { this@drawWithContent.drawContent() }
        drawn()
        drawLayer(picture)
    },
) {
    CompositionLocalProvider(LocalDispatch provides NoDispatch, LocalInnerBacks provides null, LocalBackSwipe provides null, content = content)
    // A second finger beside the page that is held touches nothing underneath.
    Box(Modifier.matchParentSize().pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
    })
}

private val NoDispatch: (String) -> Unit = { }
