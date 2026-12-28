package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.ClothSea
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalLeftHand
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalOverlayBounds
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bindBook
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.data.SampleBook
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoTourTexts
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.demoTourState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

internal const val PHONE_TOUR_STEPS = 4

/** What the reader is shown, in the order it is shown. */
internal enum class PhoneTourStep { Turn, Menu, Mark, Write }

/**
 * Where a phone's tour is. Like the longer tour it lives on a [state] of its own: what is touched
 * is answered here or by the plain reducer, and nothing reaches the app. [done] says the reader has
 * just done what the step asks; the card then says so and waits to be sent on. The first step has
 * nothing to say once it is done: a page turned, it gives way to the next by itself.
 */
internal data class PhoneTour(
    val state: UiState,
    val step: PhoneTourStep = PhoneTourStep.Turn,
    val done: Boolean = false,
    val closed: Boolean = false,
    val addBook: Boolean = false,
    /** The page the reader made their mark on, or 0. */
    val marked: Int = 0,
    /** How often the page was turned on the first step. */
    val turns: Int = 0,
) {
    /** What the tour leaves in the library. One closed on its first card leaves nothing. */
    fun sample(texts: DemoTourTexts, words: SampleTexts): SampleBook? = if (step == PhoneTourStep.Turn) null else sampleBook(
        texts, words, tourMark(state, marked), marked,
    )

    fun dispatch(action: String): PhoneTour = when {
        action == "tour:close" -> copy(closed = true)
        action == "tour:addbook" -> copy(closed = true, addBook = true)
        action == "tour:next" -> advance()
        action == "sel:bar" -> if (step == PhoneTourStep.Mark && !done) copy(state = state.update("r.sel" to "bar")) else this
        action == "dismissTool" -> copy(state = state.update("r.sel" to null))
        action.startsWith("markSelection:") -> if (state.s("r.sel").isEmpty()) this else copy(
            state = state.update("r.sel" to null, "r.hl" to action.substringAfter(':')), done = true, marked = state.i("r.page"),
        )
        !answered(action) -> this
        else -> {
            val next = state.reduce(action)
            when {
                step == PhoneTourStep.Menu -> copy(state = next, done = done || next.b("r.menu"))
                // Only the menu's own step opens it; elsewhere it would lie where the card is.
                next.b("r.menu") -> this
                step == PhoneTourStep.Turn && next.i("r.page") != state.i("r.page") -> copy(state = next, turns = turns + 1)
                else -> copy(state = next)
            }
        }
    }

    /** The next step, on a clean page. What the reader made, a larger type or a mark, stays. */
    private fun advance(): PhoneTour = if (step.ordinal == PHONE_TOUR_STEPS - 1) this else copy(
        state = state.update("r.menu" to false, "r.panel" to null, "r.more" to null, "r.sel" to null),
        step = PhoneTourStep.entries[step.ordinal + 1], done = false,
    )

    /**
     * Whether the tour's book has an answer to [action]: turning, the menu, and the look of the
     * page. The shelf, the notebook, the voice and the search belong to the person's own books.
     */
    private fun answered(action: String): Boolean = when (action.substringBefore(':')) {
        "turn", "zone", "zact", "jump", "step" -> true
        "panel" -> action == "panel:look" || state.s("r.panel").isNotEmpty() && action != "panel:toc"
        "set" -> action.startsWith("set:r.")
        else -> false
    }
}

/** The tour's book has a number no book of the reader's has, so its colour is its own. */
private const val PHONE_TOUR_BOOK = -4646

/** How long the page just turned to is left alone before the tour goes on; another turn begins it anew. */
private const val PHONE_TOUR_TURN_MS = 1200L

/** A slow line drawn by hand under a few words, across and down in parts of its own box. */
private val WrittenLine = listOf(0f to .35f, .16f to .6f, .4f to .75f, .62f to .55f, .82f to .5f, 1f to .3f)

/**
 * The tour on an upright phone: the sample book fills the screen as a book does, and a card that
 * rises from the foot says one thing at a time. The card always stands over what it speaks of, the
 * line at the foot, the menu or the tools for chosen words, and never on it.
 */
@Composable
internal fun PhoneTourScreen(
    onClose: (addBook: Boolean, sample: SampleBook?) -> Unit, page: TourPageContent, modifier: Modifier, reading: UiState?, leaving: Boolean,
) {
    val texts = rememberTourTexts()
    val language = stringResource(Res.string.tour_language)
    var tour by remember(texts) { mutableStateOf(PhoneTour(demoTourState(texts, reading, PHONE_TOUR_BOOK))) }
    val dispatch: (String) -> Unit = { action -> tour = tour.dispatch(action) }
    val sampleTexts = rememberSampleTexts()
    LaunchedEffect(leaving) { if (leaving) dispatch("tour:close") }
    LaunchedEffect(tour.closed) { if (tour.closed) onClose(tour.addBook, tour.sample(texts, sampleTexts)) }

    LaunchedEffect(tour.step, tour.turns) {
        if (tour.step != PhoneTourStep.Turn || tour.turns == 0) return@LaunchedEffect
        delay(PHONE_TOUR_TURN_MS)
        dispatch("tour:next")
    }

    LaunchedEffect(Unit) { bindBook(PHONE_TOUR_BOOK, ClothSea) }

    val state = tour.state
    val number = state.i("r.page").coerceIn(1, 2)
    val raw = if (number == 1) texts.pageOne else texts.pageTwo
    // The sentence between the two `|` marks is the one a long press takes and a highlight keeps.
    val callout = tourSentence(raw)
    val holding = state.s("r.sel").isNotEmpty()
    // A mark lies on the page it was made on, and on no other.
    val mark = state.s("r.hl").takeIf { tour.marked == number }.orEmpty()
    val tourPage = TourPage(
        state = state, key = "tour-$number", chapter = if (number == 1) texts.chapter else texts.chapterTwo,
        paragraphs = raw.map { it.replace("|", "") }, language = language,
        selected = callout.takeIf { holding }, marked = callout.takeIf { mark.isNotEmpty() },
        markStyle = if (mark == "underline") "line" else mark, spoken = null, markColor = state.i("r.hlc"), heldInBlue = true,
    )
    val density = LocalDensity.current
    val leftHand = LocalLeftHand.current
    // How much of the foot the menu or the tools take, as they are measured.
    var menuTop by remember { mutableStateOf<Float?>(null) }
    var toolsHeight by remember { mutableIntStateOf(0) }
    CompositionLocalProvider(
        LocalDispatch provides dispatch,
        LocalCloth provides ClothSea.onThisScreen(),
        LocalMotion provides false,
        LocalNotebookPane provides { _, _ -> },
        LocalReaderCover provides null,
        LocalMarkSnapper provides null,
        LocalOverlayBounds provides { key, bounds -> if (key == "readingPanel") menuTop = bounds?.top },
    ) {
        BoxWithConstraints(
            modifier.fillMaxSize().background(Paper)
                // The tour is drawn over the app: no touch on it falls through to the screen underneath.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Final) } }
                .windowInsetsPadding(WindowInsets.safeDrawing).testTag("tour-frame"),
        ) {
            val height = maxHeight
            val statusHeight = PaneStatusHeight + roundCornerRoom()
            Box(Modifier.fillMaxSize().testTag("tour-surface")) {
                PrototypeReader(
                    // The reader's own card for chosen words stays away: the tour shows the tools itself. While the
                    // menu is shut the page is not one to write on, so no pen button floats over it.
                    state = state.update("r.sel" to null, "r.epub" to state.b("r.menu")),
                    modifier = Modifier.matchParentSize(),
                    pageContent = { surface -> Box(surface) { page(tourPage, Modifier.fillMaxSize()) } },
                )
                // Over the reader and down to its foot line, which opens the menu itself.
                if (!state.b("r.menu") && !holding && state.readerTouchEnabled()) {
                    TourPageTouches(dispatch, Modifier.fillMaxSize().padding(bottom = statusHeight).testTag("tour-page"))
                }
            }
            if (tour.step == PhoneTourStep.Write) {
                TourInk(false, Modifier.matchParentSize().testTag("tour-ink"))
                // Under the chapter's name, where every page of the book has an empty line whatever its type.
                val type = state.i("r.f.size", 19)
                val letters = tourPage.chapter.length * type * if (language == "ja") 1f else .56f
                PhoneTourWriting(Modifier.offset(x = 22.dp, y = (16 + 1.6f * type).dp + state.n("r.f.marginTop", 0.0).dp)
                    .size(width = minOf(letters.dp, maxWidth - 44.dp), height = 9.dp))
            }
            val menuOpen = state.b("r.menu")
            val toolsRoom = with(density) { toolsHeight.toDp() }
            if (holding) {
                val chosen = state.update("r.tool.mode" to "selection", "r.tool.text" to callout.orEmpty(), "r.searchSupported" to true, "r.ttsHere" to true)
                SharedSelectionMenu(chosen, existing = false, landscape = false, dispatch = dispatch,
                    modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { toolsHeight = it.height })
            }
            // A page of the menu has the whole foot to itself; the card is back once it is shut.
            if (!(menuOpen && state.s("r.panel").isNotEmpty())) {
                val foot: Dp = when {
                    holding -> toolsRoom
                    menuOpen -> menuTop?.let { height - with(density) { it.toDp() } + WindowTop() } ?: 0.dp
                    tour.step == PhoneTourStep.Menu && !tour.done -> statusHeight + 12.dp
                    tour.step == PhoneTourStep.Menu || tour.step == PhoneTourStep.Mark -> statusHeight
                    else -> 0.dp
                }
                PhoneTourCard(tour, tallest = (height - foot - 40.dp).coerceAtLeast(160.dp),
                    Modifier.align(Alignment.BottomCenter).padding(bottom = foot.coerceAtLeast(0.dp)))
            }
            // The ring lies on the one thing to touch now. It takes no touch itself.
            val side = if (leftHand) Alignment.BottomEnd else Alignment.BottomStart
            if (tour.step == PhoneTourStep.Menu && !tour.done && !menuOpen) {
                PhoneTourRing(Modifier.align(side).offset(x = if (leftHand) (-25).dp else 25.dp, y = 3.dp - (statusHeight - PaneStatusHeight)))
            }
            // The kinds of mark share the width between four, and the first of them is the highlight.
            if (holding && toolsHeight > 0) PhoneTourRing(
                Modifier.align(Alignment.BottomStart).offset(x = maxWidth / 8 - 27.dp, y = 27.dp - toolsRoom + 26.dp),
            )
        }
    }
}

/** How far the system's own bars push the tour down, to turn a place in the window into one in the tour. */
@Composable
private fun WindowTop(): Dp = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }

@Composable
private fun PhoneTourRing(modifier: Modifier) {
    val line = Accent
    Canvas(modifier.size(54.dp).testTag("tour-ring")) {
        drawCircle(Ink.copy(alpha = .1f))
        drawCircle(line, radius = size.minDimension / 2 - 1.25.dp.toPx(), style = Stroke(2.5.dp.toPx()))
    }
}

/** A line written with the pen, as the last step shows it. */
@Composable
private fun PhoneTourWriting(modifier: Modifier) {
    Canvas(modifier) {
        val at = WrittenLine.map { (x, y) -> Offset(x * size.width, y * size.height) }
        val path = Path().apply {
            moveTo(at[0].x, at[0].y)
            // Bent through the middles between the points, so the line has no corners.
            for (i in 1 until at.lastIndex) quadraticTo(at[i].x, at[i].y, (at[i].x + at[i + 1].x) / 2, (at[i].y + at[i + 1].y) / 2)
            lineTo(at.last().x, at.last().y)
        }
        drawPath(path, Ink, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The card: which step this is, the one thing to know or do, and the two ways on. */
@Composable
private fun PhoneTourCard(tour: PhoneTour, tallest: Dp, modifier: Modifier) {
    val line = Accent
    val step = tour.step
    val title = stringResource(when (step) {
        PhoneTourStep.Turn -> Res.string.phone_tour_turn_title
        PhoneTourStep.Menu -> if (tour.done) Res.string.phone_tour_menu_done else Res.string.phone_tour_menu_title
        PhoneTourStep.Mark -> if (tour.done) Res.string.phone_tour_mark_done else Res.string.phone_tour_mark_title
        PhoneTourStep.Write -> Res.string.phone_tour_write_title
    })
    val note = when {
        step == PhoneTourStep.Turn -> stringResource(Res.string.phone_tour_turn_text)
        step == PhoneTourStep.Write -> stringResource(Res.string.phone_tour_write_text)
        !tour.done -> ""
        step == PhoneTourStep.Menu -> stringResource(Res.string.phone_tour_menu_done_text)
        else -> stringResource(Res.string.phone_tour_mark_done_text)
    }
    Column(
        modifier.fillMaxWidth().heightIn(max = tallest).risenEdge().background(Paper)
            .drawBehind { drawRect(line, size = Size(size.width, 5.dp.toPx())) }
            .consumeBackgroundTaps()
            .padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 18.dp)
            .testTag("tour-card"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MirroredRow(Modifier.weight(1f, fill = false).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Column(
                // What has changed is said to those who hear the screen.
                Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PhoneTourText("${step.ordinal + 1} / $PHONE_TOUR_STEPS", 14, 18, FontWeight.SemiBold)
                PhoneTourText(title, 20, 27, FontWeight.Bold)
                if (note.isNotEmpty()) PhoneTourText(note, 15, 21, FontWeight.Normal)
            }
            if (tour.done) {
                val done = stringResource(Res.string.phone_tour_done)
                Box(Modifier.size(44.dp).background(line, CircleShape).semantics { contentDescription = done }, contentAlignment = Alignment.Center) {
                    Icon("done", Modifier.size(26.dp), Color.White)
                }
            }
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when (step) {
                PhoneTourStep.Turn -> {
                    PhoneTourButton(stringResource(Res.string.phone_tour_close), "tour:close", Modifier.width(104.dp), tag = "tour-close")
                    PhoneTourButton(stringResource(Res.string.phone_tour_next), "tour:next", Modifier.weight(1f), filled = true, tag = "tour-next")
                }
                PhoneTourStep.Write -> {
                    PhoneTourButton(stringResource(Res.string.phone_tour_finish), "tour:close", Modifier.width(104.dp), tag = "tour-close")
                    PhoneTourButton(stringResource(Res.string.phone_tour_add_book), "tour:addbook", Modifier.weight(1f), filled = true, tag = "tour-add")
                }
                else -> {
                    PhoneTourButton(stringResource(Res.string.phone_tour_close_tour), "tour:close", Modifier.weight(1f), tag = "tour-close")
                    PhoneTourButton(stringResource(if (tour.done) Res.string.phone_tour_next else Res.string.phone_tour_skip), "tour:next",
                        Modifier.weight(1f), tag = "tour-next")
                }
            }
        }
    }
}

@Composable
private fun PhoneTourButton(label: String, action: String, modifier: Modifier, filled: Boolean = false, tag: String) = Box(
    modifier.heightIn(min = 50.dp).background(if (filled) Ink else PaperTint).action(action).padding(horizontal = 8.dp, vertical = 6.dp).testTag(tag),
    contentAlignment = Alignment.Center,
) { PhoneTourText(label, 16, 18, if (filled) FontWeight.Bold else FontWeight.SemiBold, if (filled) Paper else Ink, TextAlign.Center) }

@Composable
private fun PhoneTourText(text: String, size: Int, line: Int, weight: FontWeight, color: Color = Ink, align: TextAlign = TextAlign.Start) =
    Text(text, color = color, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFamily = UiFont, textAlign = align)
