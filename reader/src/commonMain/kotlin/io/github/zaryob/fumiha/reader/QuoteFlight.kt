package io.github.zaryob.fumiha.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import io.github.zaryob.fumiha.state.ADD_QUOTE_HERE
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.PlayingEffects
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapbookController
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long the quote's card takes from the page to its place in the notebook. */
internal const val QUOTE_FLIGHT_MS = 560

/** How long the words' place on the page is good for: a notebook that takes longer to open shows its card at once. */
internal const val QUOTE_SOURCE_FRESH_MS = 3_000L

/** How long a card that was placed may take to be laid out on its sheet before the flight is given up. */
private const val QUOTE_LANDING_WAIT_MS = 1_500L

/** How far above the straight way the card is at the middle of its flight. */
private val QuoteFlightLift = 46.dp

/** Where the flying card is at one moment: [along] its way, how far it is [lifted] of the whole lift, and how it is drawn. */
internal data class QuoteFlightPose(val along: Float, val lifted: Float, val turn: Float, val scale: Float, val alpha: Float)

private fun part(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * The card at [t] of its flight, from 0 to 1: it is on its way for the first 84 hundredths, rising
 * and leaning a little towards the middle, and settles for the rest. At the end it lies as the
 * card on the sheet does.
 */
internal fun quoteFlightPose(t: Float): QuoteFlightPose {
    val time = t.coerceIn(0f, 1f)
    val along = Motion.Standard.transform(part(time, 0f, .84f))
    val up = sin(PI.toFloat() * along)
    val settling = part(time, .84f, 1f)
    return QuoteFlightPose(
        along = along,
        lifted = up,
        turn = -2.5f * up,
        scale = .94f + .06f * along + .07f * up + .012f * sin(PI.toFloat() * settling),
        alpha = part(time, 0f, .1f),
    )
}

/** Where the card's corner is on its way from [from] to [to], [lift] above the straight line at its highest. */
internal fun quoteFlightCorner(from: Offset, to: Offset, pose: QuoteFlightPose, lift: Float): Offset =
    Offset(from.x + (to.x - from.x) * pose.along, from.y + (to.y - from.y) * pose.along - lift * pose.lifted)

/** Whether words chosen [elapsedMs] ago are still where the card may rise from. */
internal fun quoteSourceFresh(elapsedMs: Long): Boolean = elapsedMs in 0..QUOTE_SOURCE_FRESH_MS

/** One card on its way: the quote, where it rose from and, once its card is laid out, where it lands. */
@Stable
internal class FlyingQuote(val item: ScrapItem, val from: Rect) {
    /** The placed card's bounds in the root, as the sheet lays it out. */
    var to by mutableStateOf<Rect?>(null)
    /** Pixels to one unit of the sheet the card lies on. */
    var sheetScale by mutableFloatStateOf(0f)
    var time by mutableFloatStateOf(0f)
}

/**
 * The quote's way from the book's page to the notebook. The quote is placed and stored first; the
 * flight is only a picture of its card, drawn over both pages while the card itself waits unseen in
 * its place. There is one of these for the app, since the page the words are on and the notebook
 * are drawn far from each other.
 */
@Stable
internal object QuoteFlight {
    private var source: Pair<Rect, TimeMark>? = null

    var flying by mutableStateOf<FlyingQuote?>(null)
        private set

    /** The chosen words lie at [from] in the root as they are sent to the notebook. */
    fun rememberSource(from: Rect?) {
        source = from?.takeIf { !it.isEmpty }?.let { it to TimeSource.Monotonic.markNow() }
    }

    /** The place the words were sent from, once: a quote placed later for another reason does not fly from it. */
    fun takeSource(): Rect? {
        val (from, at) = source ?: return null
        source = null
        return from.takeIf { quoteSourceFresh(at.elapsedNow().inWholeMilliseconds) }
    }

    /** Whether the card of quote [id] is drawn by the flight just now, and not by its sheet. */
    fun carries(id: String): Boolean = flying?.item?.id == id

    /** The sheet has laid the card of quote [id] out at [bounds] in the root, [scale] pixels to its unit. */
    fun landsAt(id: String, bounds: Rect, scale: Float) {
        val quote = flying?.takeIf { it.item.id == id } ?: return
        quote.sheetScale = scale
        quote.to = bounds
    }

    /** The card of quote [id] is no longer on the sheet in view: its page was left or the quote taken back. */
    fun gone(id: String) {
        if (carries(id)) flying = null
    }

    /** The notebook the card was on its way to is off the screen. */
    fun letGo() {
        flying = null
    }

    /**
     * The card of [item] is about to be placed and will fly from [from]. Said before the quote is on
     * its sheet, so that the sheet never shows the card and tells where it lies from its first frame.
     */
    fun begin(item: ScrapItem, from: Rect): FlyingQuote = FlyingQuote(item, from).also { flying = it }

    /** Flies the card of [quote] to where its sheet lays it out. Returns when it has landed, or a touch has put it there. */
    suspend fun fly(quote: FlyingQuote) {
        try {
            withTimeoutOrNull(QUOTE_LANDING_WAIT_MS) { snapshotFlow { quote.to }.first { it != null } } ?: return
            // A touch anywhere on the reader has the card in its place at once.
            PlayingEffects.orTouch {
                animate(0f, 1f, animationSpec = tween(QUOTE_FLIGHT_MS, easing = LinearEasing)) { value, _ -> quote.time = value }
            }
        } finally {
            if (flying === quote) flying = null
        }
    }
}

/**
 * [action] is about to be done with the chosen words, which lie at [from] in the root's own
 * measure. Sent to a notebook that opens beside the book, their card rises from there.
 */
fun quoteLeavesWith(action: String, from: Rect?) {
    if (action.startsWith("scrapAdd:") && action != ADD_QUOTE_HERE) QuoteFlight.rememberSource(from)
}

/**
 * The card on its way, drawn over everything in the box this is the last thing of. It takes no
 * touch. The card is the notebook's own, as it lies picked on its sheet, so its last frame is the
 * sheet's.
 */
@Composable
internal fun QuoteFlightLayer() {
    val quote = QuoteFlight.flying ?: return
    val to = quote.to ?: return
    val scale = quote.sheetScale.takeIf { it > 0f } ?: return
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.testTag("quote-flight")) {
        fun unit(value: Float) = with(density) { (value * scale).toDp() }
        fun font(value: Float) = with(density) { (value * scale).toSp() }
        val lift = with(density) { QuoteFlightLift.toPx() }
        val corner = unit(ScrapMeasures.CARD_CORNER)
        Box(
            Modifier
                .offset {
                    val at = quoteFlightCorner(quote.from.topLeft, to.topLeft, quoteFlightPose(quote.time), lift) - origin
                    IntOffset(at.x.roundToInt(), at.y.roundToInt())
                }
                .width(with(density) { to.width.toDp() })
                .graphicsLayer {
                    val pose = quoteFlightPose(quote.time)
                    rotationZ = pose.turn
                    scaleX = pose.scale
                    scaleY = pose.scale
                    alpha = pose.alpha
                    shape = RoundedCornerShape(corner)
                    shadowElevation = 14.dp.toPx() * pose.lifted
                },
        ) {
            QuoteCard(quote.item, selected = true, ::unit, ::font, openSource = null)
        }
    }
}

/**
 * A quote sent to [book] takes the first free place by itself as soon as the notebook is read, on a
 * new page where this one is full, and lies picked there to be moved. Where things may move its
 * card flies over from the words it was made of; a notebook in a window of its own is too far for
 * that ([flies]). With [penAway] the pen is laid down for it; [placing] is told the quote's id just before.
 */
@Composable
internal fun QuotesPlaceThemselves(book: ScrapbookController, flies: Boolean, penAway: Boolean = false, placing: (String) -> Unit = {}) {
    val moves = LocalMotion.current
    val flights = rememberCoroutineScope()
    LaunchedEffect(book.pending, book.loaded) {
        val quote = book.pending?.takeIf { book.loaded } ?: return@LaunchedEffect
        val from = QuoteFlight.takeSource()?.takeIf { moves && flies }
        val flying = from?.let { QuoteFlight.begin(quote, it) }
        placing(quote.id)
        book.placeWaitingQuote(penAway)
        if (flying != null) flights.launch { QuoteFlight.fly(flying) }
    }
    DisposableEffect(Unit) { onDispose { QuoteFlight.letGo() } }
}

/** Puts the quote that waits for a place in the first free one and leaves it picked; [penAway] closes the pen's bar for it. */
internal fun ScrapbookController.placeWaitingQuote(penAway: Boolean) {
    if (pending == null || !loaded) return
    if (penAway) putPenAway()
    placeAuto()
}
