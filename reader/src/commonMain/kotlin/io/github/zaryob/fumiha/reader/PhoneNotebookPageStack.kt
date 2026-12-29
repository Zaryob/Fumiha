package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.paperLook
import io.github.zaryob.fumiha.state.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** The strip of the notebook's cloth down the edge of its pages. */
internal val PhoneSpineWidth = 12.dp

/** The ground between a page and the next one. */
private val PhonePageGap = 14.dp

/** How much of a page has to be in sight for it to stay where it is when it becomes the open one. */
private const val SEEN_ENOUGH = 0.6f

/** Where each page of a notebook begins and how high it is, in pixels, one under the other. */
internal class PhonePageRun(heights: List<Float>, gap: Float) {
    val heights: List<Float> = heights.toList()
    val tops: List<Float>
    val length: Float

    init {
        var y = 0f
        tops = heights.map { height -> y.also { y += height + gap } }
        length = (y - gap).coerceAtLeast(0f)
    }

    fun bottom(index: Int): Float = tops[index] + heights[index]

    /** The pages of which something shows between [from] and [to]. */
    fun shown(from: Float, to: Float): IntRange {
        val first = tops.indices.firstOrNull { bottom(it) > from } ?: return IntRange.EMPTY
        return first..(tops.indices.lastOrNull { tops[it] < to } ?: first)
    }

    /**
     * The page being looked at when the pages are scrolled to [offset] of [limit] in a place [view]
     * high. The line that decides it goes down the screen as the pages go up, so the first and the
     * last page have their turn however short they are.
     */
    fun looked(offset: Float, limit: Float, view: Float): Int {
        val line = offset + if (limit <= 0f) 0f else view * (offset / limit).coerceIn(0f, 1f)
        return tops.indices.lastOrNull { tops[it] <= line } ?: 0
    }

    /** The share of the page at [index] that is in sight, of what could be. */
    fun seen(index: Int, offset: Float, view: Float): Float {
        val inSight = minOf(bottom(index), offset + view) - maxOf(tops[index], offset)
        return inSight / minOf(heights[index], view).coerceAtLeast(1f)
    }
}

/** How far the pages are scrolled, and which of them the scroll itself has made the open one. */
internal class PhonePageScroll {
    var offset by mutableFloatStateOf(0f)
    var limit by mutableFloatStateOf(0f)
    /** The page the place on screen already agrees with; another open page has to be brought in sight. */
    var known = -1
    /** The width the offset was measured on; a turned phone shows the same lines on its new width. */
    var width = 0f
    /** Where the open page begins. */
    var openTop = 0f
    var glide: Job? = null

    fun by(delta: Float): Float {
        val before = offset.coerceIn(0f, limit)
        offset = (before + delta).coerceIn(0f, limit)
        return offset - before
    }

    /** Moves no further than it takes to have what lies from [top] to [bottom] in a place [view] high. */
    fun show(top: Float, bottom: Float, view: Float) {
        val now = offset.coerceIn(0f, limit)
        offset = when {
            bottom > now + view -> minOf(bottom - view, top)
            top < now -> top
            else -> return
        }.coerceIn(0f, limit)
    }
}

/**
 * The pages of a notebook on a phone, one under the other beside the notebook's cloth. The open page
 * is the live [sheet]; the ones before and after it show what is on them, and a touch or a stroke on
 * one of them makes it the open one where it stands. A finger moves the pages while no tool is in
 * hand, and two fingers do at any time. [covered] is how much of the foot lies under a bar or the
 * keyboard: the last page can still be drawn up clear of it. Without [spine] the pages lie against
 * a band that is drawn beside them.
 */
@Composable
internal fun PhonePageStack(
    book: ScrapbookController, state: UiState, template: String, cloth: Cloth, scroll: PhonePageScroll, covered: Float,
    fingerWrites: Boolean, held: Boolean, dispatch: (String) -> Unit, modifier: Modifier, spine: Boolean = true,
    sheet: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val fling = ScrollableDefaults.flingBehavior()
    BoxWithConstraints(modifier.background(PaperTint).clipToBounds().testTag("notebook-page-stack")) {
        val density = LocalDensity.current
        val spineRoom = if (spine) with(density) { PhoneSpineWidth.roundToPx() } else 0
        val full = constraints.maxHeight.toFloat()
        val wide = (constraints.maxWidth - spineRoom).toFloat().coerceAtLeast(1f)
        val view = (full - covered).coerceAtLeast(1f)
        val run = PhonePageRun(book.pages.map { it.height * wide / it.width }, with(density) { PhonePageGap.toPx() })
        val limit = (run.length - view).coerceAtLeast(0f)
        val open = book.pageIndex.coerceIn(0, book.pages.lastIndex.coerceAtLeast(0))
        // The notebook opens on the page it was left on, already in its place.
        if (scroll.known < 0) {
            scroll.known = open
            scroll.width = wide
            scroll.limit = limit
            scroll.offset = run.tops[open].coerceIn(0f, limit)
        }
        if (scroll.width != wide) {
            scroll.offset *= wide / scroll.width
            scroll.width = wide
        }
        SideEffect {
            scroll.limit = limit
            scroll.openTop = run.tops[open]
        }
        LaunchedEffect(book.pageIndex) {
            if (scroll.known == open) return@LaunchedEffect
            scroll.known = open
            scroll.glide?.cancel()
            if (run.seen(open, scroll.offset.coerceIn(0f, limit), view) < SEEN_ENOUGH) {
                scroll.limit = limit
                scroll.offset = run.tops[open].coerceIn(0f, limit)
            }
        }
        // What is typed in, what was just placed and what the reader came for are never out of sight.
        var placed by remember(book.notebookId) { mutableStateOf("") }
        val waiting = book.pending?.id
        SideEffect { if (waiting != null) placed = waiting }
        val wanted = book.editing ?: book.lit?.id ?: placed.takeIf { waiting == null && it in book.selection }
        val item = wanted?.let { id -> book.pages.getOrNull(open)?.items?.firstOrNull { it.id == id } }
        var typedHeight by remember(book.editing) { mutableStateOf(0) }
        LaunchedEffect(wanted, item?.h, typedHeight, open, view, wide) {
            if (item == null) return@LaunchedEffect
            val scale = wide / book.pages[open].width
            val margin = with(density) { 16.dp.toPx() }
            scroll.limit = limit
            scroll.known = open
            scroll.show(run.tops[open] + item.y * scale - margin, 
                run.tops[open] + maxOf(item.bottom * scale, item.y * scale + typedHeight) + margin, view)
        }
        val runNow by rememberUpdatedState(run)
        val viewNow by rememberUpdatedState(view)
        val writes by rememberUpdatedState(fingerWrites)
        val heldNow by rememberUpdatedState(held)
        // The open page follows what is looked at, unless something on it is in hand.
        fun moved(delta: Float): Float {
            val went = scroll.by(delta)
            if (book.selection.isEmpty() && book.editing == null) {
                val looked = runNow.looked(scroll.offset, scroll.limit, viewNow)
                if (looked != book.pageIndex) {
                    scroll.known = looked
                    book.goTo(looked)
                }
            }
            return went
        }
        /** Whether one finger set down at [at] moves the pages: not where it writes, draws a band or drags what is picked. */
        fun oneFingerMoves(at: Offset): Boolean {
            if (book.mode == "pen" && writes || book.mode == "select" && book.penBarOpen) return false
            val scale = wide / book.page.width
            val x = (at.x - spineRoom) / scale
            val y = (at.y + scroll.offset.coerceIn(0f, scroll.limit) - (runNow.tops.getOrNull(book.pageIndex) ?: 0f)) / scale
            val under = book.page.itemAt(x, y)?.id ?: book.page.strokeAt(x, y)?.id
            return under == null || under !in book.selection
        }
        val pagesInSight by remember(run, full) { derivedStateOf { run.shown(scroll.offset.coerceIn(0f, scroll.limit), scroll.offset.coerceIn(0f, scroll.limit) + full) } }
        Box(
            Modifier.fillMaxSize().pointerInput(book, wide) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    scroll.glide?.cancel()
                    if (down.type != PointerType.Touch || heldNow) return@awaitEachGesture
                    var alone = oneFingerMoves(down.position)
                    val starts = mutableMapOf<PointerId, Offset>(down.id to down.position)
                    val speed = VelocityTracker()
                    var went = 0f
                    var moving = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        // A stylus on the page is writing: no finger moves the page under it.
                        if (!moving && event.changes.any { it.type != PointerType.Touch }) return@awaitEachGesture
                        val fingers = event.changes.filter { it.pressed }
                        fingers.forEach { if (it.id !in starts) starts[it.id] = it.position }
                        val slop = viewConfiguration.touchSlop
                        val travel = fingers.map { it.position - starts.getValue(it.id) }
                        if (!moving && fingers.size > 1) {
                            // Both have to go the same way: a hand resting beside the finger that writes stays where it is.
                            moving = travel.all { it.y > slop } || travel.all { it.y < -slop }
                        } else if (!moving && alone && starts.size == 1 && travel.isNotEmpty() && travel[0].getDistance() > slop) {
                            if (abs(travel[0].y) > abs(travel[0].x)) moving = true else alone = false
                        }
                        if (moving) {
                            if (fingers.isNotEmpty()) {
                                val step = fingers.map { it.positionChange().y }.average().toFloat()
                                went += step
                                speed.addPosition(fingers[0].uptimeMillis, Offset(0f, went))
                                moved(-step)
                            }
                            event.changes.forEach { it.consume() }
                        }
                        if (fingers.isEmpty()) break
                    }
                    if (moving) scroll.glide = scope.launch { fling.glide(-speed.calculateVelocity().y, ::moved) }
                }
            },
        ) {
            for (index in pagesInSight) {
                val page = book.pages.getOrNull(index) ?: continue
                key(index) {
                    val rule = Hairline
                    val high = run.heights[index]
                    Box(
                        Modifier.offset { IntOffset(spineRoom, (run.tops[index] - scroll.offset.coerceIn(0f, scroll.limit)).roundToInt()) }
                            // On its side the phone is lower than a page is high, and the page keeps its height.
                            .wrapContentSize(Alignment.TopStart, unbounded = true)
                            .size(with(density) { wide.toDp() }, with(density) { high.toDp() })
                            // The page's own edges, against the ground it lies on.
                            .drawBehind {
                                val hair = 1.dp.toPx()
                                if (index > 0) drawRect(rule, Offset(0f, -hair), Size(size.width, hair))
                                drawRect(rule, Offset(0f, size.height), Size(size.width, hair))
                            },
                    ) {
                        if (index == book.pageIndex) sheet()
                        else PhoneRestingPage(book, index, page, page.template ?: template, wide / page.width, state, fingerWrites, held, dispatch) {
                            scroll.known = index
                            book.goTo(index)
                        }
                    }
                }
            }
        }
        if (spine) PhoneSpine(cloth)
        val typed = book.editing?.let { id -> book.page.items.firstOrNull { it.id == id } }
        if (typed != null) PhoneTypedBox(book, typed, Modifier.offset {
            IntOffset(0, (run.tops[open] + typed.y * wide / book.page.width - scroll.offset.coerceIn(0f, scroll.limit)).roundToInt())
        }.onSizeChanged { typedHeight = it.height })
    }
}

/** The box being typed in, over the page and as wide as the screen lets it: on the page its letters are too small to type by. */
@Composable
private fun PhoneTypedBox(book: ScrapbookController, item: ScrapItem, modifier: Modifier) {
    val focus = remember(item.id) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        focus.requestFocus()
        keyboard?.show()
    }
    // A box opened again is gone on with from its end.
    var field by remember(item.id) { mutableStateOf(TextFieldValue(item.text, TextRange(item.text.length))) }
    BasicTextField(
        field,
        { value ->
            field = value.copy(text = value.text.take(2_000))
            book.edit(remember = false) { page -> page.copy(items = page.items.map { if (it.id == item.id) it.copy(text = field.text) else it }) }
        },
        modifier.padding(horizontal = 20.dp).fillMaxWidth().background(Paper).border(2.dp, Accent).consumeBackgroundTaps()
            .padding(horizontal = 14.dp, vertical = 10.dp).focusRequester(focus).testTag("scrapbook-text-field").onFocusChanged {
                if (it.isFocused) focused = true else if (focused && book.editing == item.id) book.finishEditing()
            },
        textStyle = TextStyle(color = Ink, fontSize = 19.sp * item.textScale, lineHeight = 27.sp * item.textScale, fontFamily = UiFont),
        cursorBrush = SolidColor(Ink),
    )
}

private suspend fun FlingBehavior.glide(velocity: Float, move: (Float) -> Float) {
    val pages = object : ScrollScope {
        override fun scrollBy(pixels: Float): Float = move(pixels)
    }
    with(pages) { performFling(velocity) }
}

/**
 * A page that is in sight but not the open one: everything on it as the live sheet shows it. The pen
 * writes on it at once, and with the stroke it becomes the open page ([open]); so does a touch,
 * which does there what it would have done on the open page.
 */
@Composable
private fun PhoneRestingPage(
    book: ScrapbookController, index: Int, page: ScrapPage, template: String, scale: Float, state: UiState,
    fingerWrites: Boolean, held: Boolean, dispatch: (String) -> Unit, open: () -> Unit,
) {
    val density = LocalDensity.current
    val look = paperLook(template)
    val drawStroke = rememberNotebookStrokeDrawer(look.dark)
    val openNow by rememberUpdatedState(open)
    PaperTemplateSurface(
        template, tileUnitPx = scale,
        modifier = Modifier.fillMaxSize().clipToBounds().testTag("notebook-resting-page").pointerInput(book, index, scale) {
            detectTapGestures { at ->
                val quote = book.pending != null
                openNow()
                val x = at.x / scale
                val y = at.y / scale
                val under = book.page.itemAt(x, y)
                when {
                    quote -> if (book.acceptsPlacementTap()) book.place(x, y)
                    book.mode == "text" -> if (under == null) book.addText(x, y) else if (!under.isQuote) {
                        book.checkpoint()
                        book.editing = under.id
                    }
                    book.mode == "select" -> (under?.id ?: book.page.strokeAt(x, y)?.id)?.let { book.selection = setOf(it) }
                }
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) { page.strokes.forEach { drawScrapStroke(it, scale, state.color, page, look.dark, drawStroke) } }
        val tool = state.notebookTool()
        // A shape is drawn against the open page, so with one in hand a touch opens this page first.
        if (book.mode == "pen" && book.pending == null && book.editing == null && !held && tool !in notebookShapeTools) {
            val link = LocalNotebookPen.current
            val width = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
            val color = state.s("r.pen.color", "#1E1D1B")
            NotebookInkSurface(
                tool, notebookLiveInk(tool, color, state.color, look.dark, highlightsInGrey), width, look.dark, fingerOnly = book.nativePen,
                passFingers = !fingerWrites && !book.penBarOpen,
                onStart = {
                    link?.wrote(PEN_ON_NOTEBOOK)
                    book.penTouches++
                },
            ) { samples, erasing ->
                openNow()
                book.commitPenStroke(
                    samples, tool, with(density) { width.dp.toPx() } / scale, color,
                    eraseMode = if (erasing) state.eraseModeFor(tool) else null, scribbleErase = state.penScribbleErase(),
                )
            }
        }
        fun unit(value: Float) = with(density) { (value * scale).toDp() }
        fun font(value: Float) = with(density) { (value * scale).toSp() }
        page.items.forEach { item ->
            key(item.id) {
                Box(Modifier.offset { IntOffset((item.x * scale).roundToInt(), (item.y * scale).roundToInt()) }.width(unit(item.w))) {
                    if (item.isQuote) QuoteCard(item, false, ::unit, ::font) {
                        openNow()
                        dispatch("scrapSource:${item.id}")
                    } else TextBox(item, false, book, ::unit, ::font, look)
                }
            }
        }
    }
}

/** The cloth the pages are bound in, down their left edge, and the shade it throws on them. */
@Composable
private fun PhoneSpine(cloth: Cloth) {
    Canvas(Modifier.width(PhoneSpineWidth).fillMaxHeight().clipToBounds().testTag("notebook-spine")) {
        drawRect(cloth.color)
        weave(cloth.color)
    }
    if (castsShadow) Box(Modifier.padding(start = PhoneSpineWidth).width(12.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0x3315171C), Color(0x0015171C)))))
}

/** Rows of small waves, each lying over the one above it, in white thread. */
private fun DrawScope.weave(ground: Color) {
    val wide = 16.dp.toPx()
    val step = 4.dp.toPx()
    val thread = Stroke(0.48.dp.toPx())
    var row = 0
    while (row * step < size.height + wide / 2) {
        val y = row * step
        var x = if (row % 2 == 0) 0f else wide / 2
        while (x < size.width + wide / 2) {
            drawCircle(ground, wide / 2, Offset(x, y))
            for (ring in listOf(1f, 0.68f, 0.36f)) drawCircle(Color.White.copy(alpha = 0.4f), wide / 2 * ring, Offset(x, y), style = thread)
            x += wide
        }
        row++
    }
}
