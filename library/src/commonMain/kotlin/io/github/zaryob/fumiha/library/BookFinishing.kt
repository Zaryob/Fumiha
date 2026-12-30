package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.ClothBrick
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LeftPage
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.clothWaves
import io.github.zaryob.fumiha.core.ui.coverDepth
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The cover closes over the last page, waits a moment, takes the stamp, and settles under it. */
internal const val COVER_SHUTS_MS = 600
internal const val STAMP_FROM_MS = COVER_SHUTS_MS + 120
internal const val STAMP_MS = 200
internal const val SETTLES_FROM_MS = STAMP_FROM_MS + STAMP_MS
internal const val BOOK_FINISHING_MS = SETTLES_FROM_MS + 200

// Shares of the closing: on a wide screen the inside of the cover comes back on the left page before it lifts.
private const val LIFT_FROM = 0.1f
private const val SHRINK_FROM = 0.12f
private const val SHUT_BY = 0.7f

/** The cover of a book just finished at one moment, and the stamp pressed onto it. */
internal class FinishMoment(
    val cover: BookCoverMoment,
    /** How much of the stamp is seen, how it is turned, in degrees, and how large it is. */
    val stamp: Float, val stampTurn: Float, val stampSize: Float,
    /** How far down the cover is pushed by the stamp, in dp. */
    val push: Float,
    /** How much is seen of the shadow under the cover, and of the words below it. */
    val shadow: Float, val words: Float,
)

/** What is seen [ms] after the closing began, on a screen that is [wide] or not. */
internal fun bookFinishingAt(ms: Float, wide: Boolean): FinishMoment {
    val gone = (ms / COVER_SHUTS_MS).coerceIn(0f, 1f)
    val pressed = part(ms, STAMP_FROM_MS.toFloat(), SETTLES_FROM_MS.toFloat())
    val down = Motion.Exit.transform(pressed)
    val settled = part(ms, SETTLES_FROM_MS.toFloat(), BOOK_FINISHING_MS.toFloat())
    return FinishMoment(
        cover = BookCoverMoment(
            grown = 1f - Motion.Standard.transform(part(gone, SHRINK_FROM, 1f)),
            turned = 1f - Motion.Standard.transform(part(gone, if (wide) LIFT_FROM else 0f, SHUT_BY)),
            lining = if (wide) part(gone, 0f, LIFT_FROM) else 1f,
            down = wide && gone < LIFT_FROM,
            shown = 1f,
        ),
        stamp = (pressed * 3f).coerceAtMost(1f),
        stampTurn = -14f + 6f * down,
        stampSize = 1.9f - 0.9f * down,
        push = if (settled >= 1f) 0f else sin(settled * PI.toFloat() * 3f) * (1f - settled) * 2.2f,
        shadow = part(ms, COVER_SHUTS_MS.toFloat(), STAMP_FROM_MS.toFloat()),
        words = settled,
    )
}

/**
 * Where the closed cover rests in a [window], both in dp. It is as large and as high as it was drawn, on a [phone] or on
 * a tablet; a window too low for it and the [below] it needs under it moves it up first, and then makes it smaller.
 */
internal fun finishedCover(window: Size, phone: Boolean, below: Float): Rect {
    val drawn = if (phone) Size(190f, 266f) else Size(300f, 420f)
    val top = minOf(window.height * (if (phone) 0.16f else 0.2f), maxOf(24f, window.height - below - drawn.height))
    val height = minOf(drawn.height, window.height - top - below).coerceAtLeast(96f)
    val width = height * drawn.width / drawn.height
    return Rect(Offset((window.width - width) / 2, top), Size(width, height))
}

/** What stands under the cover, from its lower edge to the foot of the button, with a name of two lines. */
private const val BELOW_COVER = 214f

/** The stamp as it was drawn: its side, and how far its corner lies in from the cover's lower right one. */
private const val STAMP_SIDE = 104f
private const val STAMP_IN = 72f
private const val STAMP_UP = 84f
/** The cover on a phone, by which the stamp was drawn. */
private const val STAMPED_HEIGHT = 266f

/**
 * A book that has just been finished: its cover closes over the last page and is stamped, and stands there with what
 * reading it took and the way to the library. Where nothing moves all of it is there at once.
 */
@Composable
internal fun BookFinishingOverlay(state: UiState) {
    if (state.s("screen") != "reader" || !state.b("r.finished")) return
    val book = state.books.firstOrNull { it.id == state.i("r.book") } ?: return
    val motion = LocalMotion.current
    val window = LocalWindowInfo.current.containerSize
    if (window.width <= 0 || window.height <= 0) return
    val ms = remember(book.id) {
        if (motion) {
            LeftPage.leave()
            // A view of the system's leaves a hole in the page's picture there, through which its own picture is seen.
            if (libraryOnIos) LeftPage.picture.drawn?.layer?.compositingStrategy = CompositingStrategy.Offscreen
        }
        Animatable(if (motion) 0f else BOOK_FINISHING_MS.toFloat())
    }
    LaunchedEffect(ms, motion) {
        val end = BOOK_FINISHING_MS.toFloat()
        if (!motion) ms.snapTo(end) else ms.animateTo(end, tween((end - ms.value).roundToInt(), easing = LinearEasing))
    }
    val scope = rememberCoroutineScope()
    val dispatch = LocalDispatch.current
    val leaving = state.s("r.finishedBy").isNotEmpty()

    val density = LocalDensity.current
    val whole = window.toSize()
    val boundRight = state.rightToLeft
    val leftHalf = if (boundRight) 1f else 0f
    val phone = phoneLayout()
    val rest = with(density) {
        finishedCover(Size(whole.width / this.density, whole.height / this.density), phone, BELOW_COVER * fontScale.coerceAtLeast(1f))
    }
    val at = with(density) { Rect(rest.left.dp.toPx(), rest.top.dp.toPx(), rest.right.dp.toPx(), rest.bottom.dp.toPx()) }
    // On an opened folding phone the cover comes down on the fold, as it went up from it.
    val seam = LocalWindowLayout.current.coverSeam(LocalDensity.current.density)
    val full = coverFlight(Rect.Zero, whole, 1f, 0f, leftHalf, seam).cover
    fun moment() = bookFinishingAt(ms.value, opensFromMiddle(whole, seam))
    fun place(): CoverFlight {
        val now = moment()
        val pushed = at.translate(0f, with(density) { now.push.dp.toPx() })
        return turnedCover(pushed, whole, now.cover.grown, leftHalf, now.cover.turned, now.cover.lining, now.cover.down, seam)
    }

    OverWindow(window) {
        val cloth = bookCloth(book.id).color
        val ground = if (castsShadow) paleCloth(cloth).compositeOver(Paper) else Paper
        Box(
            Modifier.fillMaxSize().registerOverlayBounds("bookFinished").testTag("book-finished")
                // A touch ends the movement; one more way out than the button's where the book was being left anyway.
                .outsideTap { if (leaving) dispatch("back") else scope.launch { ms.snapTo(BOOK_FINISHING_MS.toFloat()) } }
                .intoEdges(ground).background(ground).then(if (castsShadow) Modifier.clothWaves(cloth, 0.22f) else Modifier),
        )
        Canvas(Modifier.fillMaxSize()) {
            val now = place()
            // Under a cover that is shut the page is not seen any more.
            if (now.turned > 0f) drawPageUnder(LeftPage.picture, now, full, LeftPage.shots)
        }
        val corner = IntOffset(at.left.roundToInt(), at.top.roundToInt())
        val size = with(density) { Modifier.requiredSize(at.width.toDp(), at.height.toDp()) }
        if (castsShadow) Box(Modifier.offset { corner }.then(size).graphicsLayer { alpha = moment().shadow; translationY = moment().push.dp.toPx() }.coverDepth())
        FlyingBookCover(book, state.color, BookClosing.images, CoverPictures.of(book.id), at.size, full.size, boundRight, ::place)
        if (!castsShadow) Box(Modifier.offset { corner }.then(size).border(1.dp, Ink))
        FinishedStamp(state.s("r.finishedDay"), rest, ::moment)
        FinishedWords(book.t, state, phone, rest.bottom) { moment().words }
    }
}

/** The stamp across the lower right corner of the cover that rests at [cover], in dp: that the book is finished, and the [day]. */
@Composable
private fun FinishedStamp(day: String, cover: Rect, moment: () -> FinishMoment) {
    val coloured = drawsColour
    val lines = if (coloured) Color.White else Ink
    // It is part of a picture, so its words keep to its size, whatever size the reader has text in.
    val density = Density(LocalDensity.current.density, 1f)
    val scale = (cover.height / STAMPED_HEIGHT).coerceAtMost(1f)
    val spare = STAMP_SIDE * (1f - scale) / 2
    val word = tr("Bitti")
    val font = UiFont
    val measurer = rememberTextMeasurer()
    val size = remember(word, font, density) {
        val style = TextStyle(fontFamily = font, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp)
        val room = STAMP_SIDE - 2 * 5f - 2 * 4f
        generateSequence(27f) { it - 1f }.takeWhile { it > 12f }
            .firstOrNull { measurer.measure(word, style.copy(fontSize = it.sp), maxLines = 1, density = density).size.width <= room * density.density } ?: 12f
    }
    CompositionLocalProvider(LocalDensity provides density) {
        Column(
            // It is drawn at its own size and made smaller about its middle where the cover is smaller.
            Modifier.offset((cover.right - STAMP_IN * scale - spare).dp, (cover.bottom - STAMP_UP * scale - spare).dp)
                .requiredSize(STAMP_SIDE.dp)
                .graphicsLayer {
                    val now = moment()
                    alpha = now.stamp
                    rotationZ = now.stampTurn
                    scaleX = now.stampSize * scale
                    scaleY = now.stampSize * scale
                }
                .then(if (castsShadow) Modifier.shadow(6.dp) else Modifier)
                .background(if (coloured) ClothBrick.color else Paper).border(5.dp, lines),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PhoneText(word, size, 30f, weight = FontWeight.Black, color = lines, maxLines = 1, spacing = -0.5f)
            if (day.isNotEmpty()) PhoneText(day, 15f, 20f, weight = FontWeight.Bold, color = lines, maxLines = 1)
        }
    }
}

/** The book's name, what reading it took, and the way to the library, under a cover that ends at [from] dp. */
@Composable
private fun BoxScope.FinishedWords(title: String, state: UiState, phone: Boolean, from: Float, shown: () -> Float) {
    val read = readingTook(state.i("r.finishedDays"), (state.value("r.finishedMillis") as? Number)?.toLong() ?: 0L)
    Column(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = (from + 34f).dp)
            .graphicsLayer { alpha = shown() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PhoneText(title, if (phone) 25f else 34f, if (phone) 31f else 41f, Modifier.semantics { heading() }, FontWeight.ExtraBold,
            align = TextAlign.Center, maxLines = 2, spacing = if (phone) -0.4f else -0.5f)
        if (read != null) {
            PhoneText(read, if (phone) 16f else 19f, if (phone) 20f else 24f, Modifier.padding(top = 6.dp), FontWeight.Medium, align = TextAlign.Center)
        }
        Box(
            Modifier.padding(top = 22.dp).heightIn(min = 54.dp).background(Ink).eInkAlone(main = true).testTag("book-finished-leave").action("back").padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) { PhoneText(tr("Kitaplığa dön"), 17f, 22f, weight = FontWeight.ExtraBold, color = Paper) }
    }
}

/** "You read it in 3 h 40 min, over 6 days."; nothing for a book that was hardly read here. */
@Composable
private fun readingTook(days: Int, millis: Long): String? {
    val minutes = (millis / 60_000L).toInt()
    if (days <= 0 || minutes <= 0) return null
    val time = when {
        minutes < 60 -> stringResource(Res.string.lib_finish_minutes, minutes)
        minutes % 60 == 0 -> stringResource(Res.string.lib_finish_hours, minutes / 60)
        else -> stringResource(Res.string.lib_finish_hours_minutes, minutes / 60, minutes % 60)
    }
    return stringResource(Res.string.lib_finish_read, pluralStringResource(Res.plurals.lib_finish_days, days, days), time)
}
