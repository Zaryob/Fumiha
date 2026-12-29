package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** What stands at the foot of a screen. What is higher comes up over what is lower. */
object FootLevel {
    const val NONE = 0
    /** A menu, whose own pages open inside it. */
    const val MENU = 1
    /** A sheet, alone or in a menu's place. */
    const val SHEET = 2
}

/** What moves as the foot of a screen changes: whether something [comes] up, and whether what stood there [goes] down. */
data class FootMove(val comes: Boolean, val goes: Boolean)

/** A higher level rises over the one before it, which goes away under it; a lower one is found standing as the higher goes down. */
fun footMove(from: Int, to: Int): FootMove = FootMove(comes = to > from, goes = from > FootLevel.NONE && to != from)

/**
 * What of a panel that is to stand at [open] is seen while something else may have it [covered]: one
 * that [stood] before waits under the cover as it was, one that opened under it comes up once it is
 * uncovered, and one that closes under it is gone.
 */
fun footSeen(open: Int, stood: Int, covered: Boolean): Int = if (covered) minOf(open, stood) else open

/** The timing of a panel at the foot, in milliseconds from the touch that called it or sent it away. */
object FootMotion {
    const val RISE = Motion.SHORT
    const val LEAVE = Motion.QUICK
    /** The buttons of a menu's strip settle one after another: when the first starts, how far apart they are, how long each takes. */
    const val SETTLE_FROM = 26
    const val SETTLE_APART = 20
    const val SETTLE = 170
    /** A strip has eight buttons at most; any after that come with the eighth. */
    const val LAST_BUTTON = 7
    const val END = SETTLE_FROM + LAST_BUTTON * SETTLE_APART + SETTLE

    /** How much of its way up a panel has come. */
    fun risen(ms: Float): Float = Motion.Enter.transform((ms / RISE).coerceIn(0f, 1f))

    /** How much of its way down a leaving panel has gone. */
    fun left(ms: Float): Float = Motion.Exit.transform((ms / LEAVE).coerceIn(0f, 1f))

    /** How far the button in place [order] of the strip has settled. */
    fun settled(ms: Float, order: Int): Float =
        Motion.Enter.transform(((ms - SETTLE_FROM - order.coerceIn(0, LAST_BUTTON) * SETTLE_APART) / SETTLE).coerceIn(0f, 1f))
}

/**
 * The coming and going of what stands at the foot of one screen. Only what is drawn moves: the panel
 * is laid out, touched and read aloud in its place from the first frame. What leaves is a picture of
 * the panel as it was last drawn, so nothing waits for it and every touch goes to what is under it.
 */
@Stable
class FootPanel internal constructor(first: GraphicsLayer, second: GraphicsLayer, level: Int) {
    /** A panel on its way out: its picture, where it stood, how far down it already was, the veil it had, and whether it leaves to the [head]. */
    internal class Gone(val layer: GraphicsLayer, val at: Offset, val from: Float, val veil: Color?, val under: Boolean, val head: Boolean)

    internal var level = level
        private set

    /** The picture that the panel in view is drawn through, and the one kept for what leaves. */
    internal var front by mutableStateOf(first)
        private set
    private var back = second

    internal var moves by mutableIntStateOf(0)
        private set
    private var riseMs by mutableFloatStateOf(FootMotion.END.toFloat())
    private var leaveMs by mutableFloatStateOf(0f)
    /** Where the panel started, as a share of its whole way: less than all of it where it turned back on its way out. */
    private var riseFrom = 1f
    internal var gone by mutableStateOf<Gone?>(null)
        private set

    // Of the panel in view: whether its picture is there, where it stands, whether that is the head of the screen, and the veil behind it.
    internal var drawn = false
    internal var at = Offset.Zero
    internal var head = false
    internal var veil: Color? = null

    /** The Back gesture that draws the panel down, and how much of its way is left while the panel comes back up from there. */
    internal var swipe: BackSwipe? = null
    internal var kept by mutableFloatStateOf(0f)
    private val drawnDown: Float get() = swipe?.let { drawnDown(it.progress, if (it.active) 1f else kept) } ?: 0f

    /** How far below its place the panel in view is drawn, as a share of its whole way. */
    internal val comingDown: Float get() = maxOf(riseFrom * (1f - FootMotion.risen(riseMs)), drawnDown)

    /** The same of the panel that is leaving. */
    internal fun goneDown(panel: Gone): Float = panel.from + (1f - panel.from) * FootMotion.left(leaveMs)

    /** A strip caught on its way out comes back whole; only one that comes from below settles. */
    internal fun settled(order: Int): Float = if (riseFrom < 1f) 1f else FootMotion.settled(riseMs, order)

    internal fun goTo(next: Int, moving: Boolean) {
        if (!moving) {
            // A picture nobody will see again is let go of in [play].
            val closed = drawn && next == FootLevel.NONE
            if (gone != null || closed) {
                if (gone == null) front = back.also { back = front }
                moves++
            }
            level = next
            drawn = false
            veil = null
            gone = null
            riseMs = FootMotion.END.toFloat()
            return
        }
        if (next == level) return
        val move = footMove(level, next)
        level = next
        val turnsBack = gone?.takeIf { move.comes && !move.goes && !it.under && !it.head }?.let(::goneDown)
        val downAlready = comingDown
        if (move.goes) {
            gone = if (drawn) Gone(front, at, downAlready, veil, under = move.comes, head = head) else null
            front = back.also { back = front }
            drawn = false
            head = false
            veil = null
        } else gone = null
        kept = 0f
        riseFrom = turnsBack ?: 1f
        riseMs = if (move.comes) 0f else FootMotion.END.toFloat()
        leaveMs = 0f
        moves++
    }

    /** Plays what [goTo] began. With [yields] a touch on the screen ends what leaves at once; what comes goes on. */
    internal suspend fun play(yields: Boolean = false) = coroutineScope {
        val comes = riseMs < FootMotion.END
        if (gone == null) {
            forget()
            if (!comes) return@coroutineScope
        }
        val watch = if (!yields || gone == null) null else launch {
            PlayingEffects.orTouch { awaitCancellation() }
            forget()
        }
        val end = if (comes) FootMotion.END else FootMotion.LEAVE
        animate(0f, end.toFloat(), animationSpec = tween(end, easing = LinearEasing)) { ms, _ ->
            if (comes) riseMs = ms
            if (gone != null) {
                leaveMs = ms
                if (ms >= FootMotion.LEAVE) forget()
            }
        }
        watch?.cancel()
    }

    /** Lets go of the picture of what has left, and of all that was drawn in it. */
    private fun forget() {
        gone = null
        back.record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) { }
    }

    /** The upper edge, in the root's pixels, of a panel on its way; null while nothing moves. [reach] is what it goes beyond its own height. */
    internal fun edge(reach: Float): Float? {
        val leaving = gone?.takeIf { !it.under }
        return if (leaving != null) leaving.at.y + goneDown(leaving) * (leaving.layer.size.height + reach)
        else if (drawn && comingDown > 0f) at.y + comingDown * (front.size.height + reach)
        else null
    }

    /** The upper edge of the same panel at rest. */
    internal val restEdge: Float get() = gone?.takeIf { !it.under }?.at?.y ?: at.y
}

/** The panel whose motion the parts drawn here follow. */
val LocalFootPanel = compositionLocalOf<FootPanel?> { null }

/** How far past its own height a panel goes, so that its shadow is off the screen too. */
private val PastFoot = 80.dp

/**
 * The motion of what stands at the foot, which is now at [level] (see [FootLevel]). It is remembered
 * where the screen is, not where the panel is, so that it can still draw a panel that is gone:
 * [Leaving] stands once before the panel and once after everything the panel lies over. With
 * [moves] false, for something that opens elsewhere than at the foot, all of it is at once in place.
 * While something else has it [covered] nothing of it moves; see [footSeen]. With [yields] a touch
 * ends what leaves.
 */
@Composable
fun rememberFootPanel(level: Int, moves: Boolean = true, covered: Boolean = false, yields: Boolean = false): FootPanel {
    val first = rememberGraphicsLayer()
    val second = rememberGraphicsLayer()
    val panel = remember(first, second) { FootPanel(first, second, footSeen(level, FootLevel.NONE, covered)) }
    panel.goTo(footSeen(level, panel.level, covered), moves && !covered && LocalMotion.current)
    LaunchedEffect(panel, panel.moves) { if (panel.moves > 0) panel.play(yields) }
    return panel
}

/** How far down a finger [progress] of its way has a panel, of the way it goes to be gone, with [kept] of that left after it let go. */
internal fun drawnDown(progress: Float, kept: Float): Float = 0.5f * progress * kept

/** Lets the panel follow a Back gesture down while it is [open] and Back would close it. */
@Composable
fun FootPanel.FollowsBack(open: Boolean) {
    val swipe = openBackSwipe(open && LocalMotion.current)
    this.swipe = swipe
    LaunchedEffect(this, swipe?.active == true) {
        if (swipe?.active == true) kept = 1f
        else if (kept > 0f) animate(kept, 0f, animationSpec = tween(Motion.SHORT, easing = Motion.Enter)) { left, _ -> kept = left }
    }
}

/** What is on its way out, drawn [under] the panel that takes its place or over the page it uncovers. It takes no touch. */
@Composable
fun FootPanel.Leaving(under: Boolean) {
    val panel = gone?.takeIf { it.under == under } ?: return
    val here = remember { arrayOf(Offset.Zero) }
    Spacer(
        Modifier.fillMaxSize().onGloballyPositioned { here[0] = it.positionInRoot() }.graphicsLayer { }.drawBehind {
            val down = goneDown(panel)
            panel.veil?.let { drawRect(it, alpha = 1f - down) }
            val from = panel.at - here[0]
            val way = down * (panel.layer.size.height + PastFoot.toPx())
            translate(from.x, from.y + if (panel.head) -way else way) { drawLayer(panel.layer) }
        },
    )
}

/**
 * Sees the touches that end what leaves, for a panel that yields to them where nothing else tells of
 * the touches (see [PlayingEffects]). It stands over everything and takes none of them.
 */
@Composable
fun FootPanel.EndsAtTouch() {
    if (gone != null) Spacer(Modifier.fillMaxSize().seesPress(PlayingEffects::touched))
}

/**
 * A sheet that comes up from the foot of the box it is in while it is [open], and goes down again.
 * The sheet itself says what of it rises, with [risesFromFoot].
 */
@Composable
fun FootSheet(open: Boolean, content: @Composable () -> Unit) {
    val panel = rememberFootPanel(if (open) FootLevel.SHEET else FootLevel.NONE)
    panel.FollowsBack(open)
    if (open) CompositionLocalProvider(LocalFootPanel provides panel, content = content)
    panel.Leaving(under = false)
}

/** The same for a sheet about one thing, open while there is one [shown]. */
@Composable
fun <T : Any> FootSheet(shown: T?, content: @Composable (T) -> Unit) = FootSheet(open = shown != null) { shown?.let { content(it) } }

/** Draws this as the panel that rises. It goes before everything the panel is made of, its shadow and its paddings too. */
@Composable
fun Modifier.risesFromFoot(panel: FootPanel? = LocalFootPanel.current): Modifier {
    if (panel == null || !LocalMotion.current) return this
    return onGloballyPositioned { panel.at = it.positionInRoot() }
        // The panel is drawn once; on its way only its place on the screen is drawn again.
        .graphicsLayer { }
        .drawWithContent {
            val down = panel.comingDown * (size.height + PastFoot.toPx())
            if (down == 0f) drawContent() else translate(top = down) { this@drawWithContent.drawContent() }
        }
        .graphicsLayer { }
        .drawWithContent {
            val picture = panel.front
            picture.record { this@drawWithContent.drawContent() }
            panel.drawn = true
            drawLayer(picture)
        }
}

/**
 * Draws this as the [panel], for a card or a bar over the page: at the foot, or at the head with
 * [fromHead], which it then comes from and leaves to. Unlike with [risesFromFoot] it goes straight to
 * the screen, and the picture for its leaving is taken beside that. One that is [written] on has no
 * picture taken while a finger or the pen is down on it, so that nothing comes between the pen and its line.
 */
@Composable
fun Modifier.standsAtFoot(panel: FootPanel, written: Boolean = false, fromHead: () -> Boolean = { false }): Modifier {
    if (!LocalMotion.current) return this
    val touch = remember(panel) { PageTouch() }
    val seen = if (!written) this else pointerInput(touch) {
        awaitPointerEventScope {
            while (true) touch.touched(down = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed })
        }
    }
    return seen.onGloballyPositioned { panel.at = it.positionInRoot() }
        .drawWithContent {
            val away = panel.comingDown * (size.height + PastFoot.toPx())
            panel.head = fromHead()
            if (away == 0f) drawContent() else translate(top = if (panel.head) -away else away) { this@drawWithContent.drawContent() }
        }
        .graphicsLayer { }
        .drawWithContent {
            if (!touch.writing()) {
                panel.front.record { this@drawWithContent.drawContent() }
                panel.drawn = true
            }
            drawContent()
        }
}

/**
 * For something at the foot that goes away without leaving from there: it comes in once over its own
 * height as it first appears. Only its drawing moves, so it is laid out and touched in its place from
 * the first frame, and once it is there nothing of this is left on it.
 */
@Composable
fun Modifier.comesUpFromFoot(): Modifier {
    var up by remember { mutableStateOf(false) }
    if (!LocalMotion.current || up) return this
    val ms = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        try {
            ms.animateTo(FootMotion.RISE.toFloat(), tween(FootMotion.RISE, easing = LinearEasing))
        } finally {
            up = true
        }
    }
    return drawWithContent {
        val away = (1f - FootMotion.risen(ms.value)) * (size.height + PastFoot.toPx())
        translate(top = away) { this@drawWithContent.drawContent() }
    }
}

/** The [veil] behind a sheet, which comes and goes with it. */
@Composable
fun Modifier.footVeil(): Modifier {
    val panel = LocalFootPanel.current
    if (panel == null || !LocalMotion.current || LocalEInk.current) return veil()
    panel.veil = VeilColour
    return drawBehind { drawRect(VeilColour, alpha = 1f - panel.comingDown) }
}

/**
 * What a button of a rising menu's strip shows settles into its place a moment after the button
 * before it. It goes on the inside of the button, right after its padding: the button itself, its
 * ground and its frame are in place with the panel.
 */
@Composable
fun Modifier.settlesInPlace(): Modifier {
    val panel = LocalFootPanel.current
    if (panel == null || !LocalMotion.current) return this
    var order by remember { mutableIntStateOf(0) }
    return onPlaced { inside ->
        val button = inside.parentCoordinates ?: inside
        if (button.size.width > 0) order = (button.positionInParent().x / button.size.width).roundToInt()
    }.graphicsLayer {
        val settled = panel.settled(order)
        // The sign and the word do not lie on each other, so each fades by itself and neither is cut at the edge.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = settled
        translationY = (1f - settled) * 10.dp.toPx()
    }
}

/**
 * Keeps this, a button standing on the page, off a panel on its way: it is drawn in its own place
 * until the panel's edge reaches it, and rides on that edge from there. [lifted] is how many pixels
 * above its own place it is laid out, for one that is laid out where the panel leaves it.
 */
@Composable
fun Modifier.ridesOnPanel(panel: FootPanel?, lifted: () -> Int = { 0 }): Modifier {
    if (panel == null || !LocalMotion.current) return this
    val foot = remember { floatArrayOf(0f) }
    return onGloballyPositioned { foot[0] = it.positionInRoot().y + it.size.height }.drawWithContent {
        val ride = rideOnPanel(panel, foot[0], size.height, lifted)
        if (ride == 0f) drawContent() else translate(top = ride) { this@drawWithContent.drawContent() }
    }
}

/** How far from its own place such a button is drawn now, for what moves with it: its lower edge is at [foot] in the root and it is [height] pixels high. */
fun DrawScope.rideOnPanel(panel: FootPanel, foot: Float, height: Float, lifted: () -> Int = { 0 }): Float {
    val edge = panel.edge(PastFoot.toPx())
    // Where a panel leaves no room over itself there was no button on its edge.
    if (edge == null || panel.restEdge < height) return 0f
    return minOf(foot + lifted(), edge) - foot
}
