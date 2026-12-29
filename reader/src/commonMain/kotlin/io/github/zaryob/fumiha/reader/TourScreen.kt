package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.data.SampleBook
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DEMO_TOUR_END
import io.github.zaryob.fumiha.state.DEMO_TOUR_INK_HEIGHT
import io.github.zaryob.fumiha.state.DEMO_TOUR_INK_WIDTH
import io.github.zaryob.fumiha.state.DEMO_TOUR_POINTS
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.DEMO_TOUR_STEPS
import io.github.zaryob.fumiha.state.DemoTour
import io.github.zaryob.fumiha.state.DemoTourTexts
import io.github.zaryob.fumiha.state.demoTourShow
import io.github.zaryob.fumiha.state.demoTourState
import io.github.zaryob.fumiha.state.touchZoneIndex
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/**
 * One page of the tour's sample book, handed to the host so its own reader sets it: the same type,
 * spacing, justification and hyphenation as the person's books. Each chapter opens on a page of its
 * own, so [chapter] and [paragraphs] start at the top of the page and run past its foot.
 */
@Immutable
data class TourPage(
    /** The tour's state: its reading settings are the person's own, copied and never written back. */
    val state: UiState,
    /** Which chapter this is, to tell one page from the other. */
    val key: String,
    val chapter: String,
    val paragraphs: List<String>,
    /** The language the sample text is written in, for its line breaks and hyphens. */
    val language: String,
    /** The words held selected by a long press, if any. */
    val selected: String?,
    /** The sentence the reader highlighted, if any, and how: "line" underlines, others fill. */
    val marked: String?,
    val markStyle: String,
    /** The sentence being read aloud, without sound, if any. */
    val spoken: String?,
    /** Which of the four highlight colours the mark has. */
    val markColor: Int = 0,
    /** Whether the held words lie on the blue of a selection, in the place of the grey a place just found has. */
    val heldInBlue: Boolean = false,
)

/** The host's reader, setting one page of the tour's book. */
typealias TourPageContent = @Composable (page: TourPage, modifier: Modifier) -> Unit

/**
 * The tour, over the real reader, on a page and a book of its own. The screen never receives the
 * app's dispatch: it holds a [DemoTour] made here, and every button and page touch goes through
 * [DemoTour.dispatch], which only ever reduces the tour's own state. [reading] is the app's state,
 * only read, so the sample page is set the way the person reads. [page] is the host's reader;
 * [library] is the host's shelf, shown still behind the last card with the tour's book on it.
 *
 * The card is part of the layout, under the reading surface, so it can never cover the page, the
 * menu or the notebook it is talking about. Nothing dims, nothing blinks, and nothing depends on a
 * frame of animation.
 */
@Composable
fun DemoTourScreen(
    /** The tour is over: whether the reader goes on to add a book, and the sample book to keep, if any. */
    onClose: (addBook: Boolean, sample: SampleBook?) -> Unit,
    page: TourPageContent,
    modifier: Modifier = Modifier,
    reading: UiState? = null,
    library: (@Composable (state: UiState, modifier: Modifier) -> Unit)? = null,
    /** Set by a Back key: the tour closes as its own button closes it. */
    leaving: Boolean = false,
) {
    // An upright phone has a shorter tour of its own, laid over the page it speaks of.
    if (selectionMenuIsSheet()) {
        PhoneTourScreen(onClose, page, modifier, reading, leaving)
        return
    }
    val texts = rememberTourTexts()
    val language = stringResource(Res.string.tour_language)
    val sampleTexts = rememberSampleTexts()
    // The person's settings as they were when the tour opened; nothing the app does meanwhile and
    // nothing the tour does reaches the other.
    var walk by remember(texts) { mutableStateOf(DemoTour(demoTourState(texts, reading))) }
    var spoken by remember { mutableIntStateOf(0) }
    // The writing step's own sheet of glass: "Show me" draws the pen line, and it is forgotten as
    // soon as the card moves on.
    var demoInk by remember(walk.step) { mutableStateOf(false) }
    val dispatch: (String) -> Unit = { action -> walk = walk.dispatch(action) }

    // "Show me" plays the step's still states one after another.
    LaunchedEffect(walk.showNonce) {
        if (walk.showNonce == 0 || walk.finished) return@LaunchedEffect
        val step = walk.step
        for (group in demoTourShow(step)) {
            if (walk.step != step) return@LaunchedEffect
            group.forEach { action -> walk = walk.show(listOf(listOf(action))) }
            delay(380)
        }
        if (step == 3) demoInk = true
    }

    // While the page is read aloud, the mark moves from sentence to sentence at a reading pace, a
    // few rounds, and starts again whenever listening is turned on or "Show me" is asked for.
    LaunchedEffect(walk.state.b("r.tts"), walk.step, walk.showNonce) {
        if (!walk.state.b("r.tts")) return@LaunchedEffect
        spoken = 0
        // The read-aloud bar shows the same sentence the page marks.
        walk = walk.copy(state = walk.state.speak(texts.spoken[0]))
        repeat(texts.spoken.size * 4 - 1) {
            delay(1600)
            if (!walk.state.b("r.tts")) return@LaunchedEffect
            spoken = (spoken + 1) % texts.spoken.size
            walk = walk.copy(state = walk.state.speak(texts.spoken[spoken]))
        }
    }

    // Doing the thing by hand also moves on, after a moment to see what was done. A drawn line
    // asks for a little longer than a tap.
    LaunchedEffect(walk.done) {
        val done = walk.done
        if (done >= 0) {
            delay(if (done == 3) 1200 else 700)
            if (walk.done == done) walk = walk.advance()
        }
    }

    LaunchedEffect(walk.closed) {
        if (walk.closed) onClose(walk.addBook, walk.sample(texts, sampleTexts))
    }
    LaunchedEffect(leaving) { if (leaving) dispatch("tour:close") }

    // Every button on the card and every touch on the page goes through the tour's own dispatcher,
    // and nothing in the tour moves.
    androidx.compose.runtime.CompositionLocalProvider(
        LocalDispatch provides dispatch,
        LocalMotion provides false,
        // The reader asks its host for the notebook beside the page. The tour answers with its own
        // small pane, drawn from the tour's state: the person's notebook can neither appear here nor
        // be written to from inside the tour. The "source" placement is the book's own page, which
        // the reader already draws underneath; the tour leaves it alone.
        LocalNotebookPane provides { paneModifier, placement ->
            if (placement == "split" || placement == "full") {
                TourNotebook(walk.state, texts, paneModifier)
            }
        },
        // A cover or a PDF mark snapper belongs to the person's books; the tour's sample book asks
        // neither of them.
        LocalReaderCover provides null,
        LocalMarkSnapper provides null,
    ) {
        BoxWithConstraints(
            modifier.fillMaxSize().background(Paper)
                // The tour is drawn over the app: a touch anywhere on it is the tour's, and none
                // falls through to the screen underneath.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Final) } }
                .windowInsetsPadding(WindowInsets.safeDrawing).testTag("tour-frame"),
        ) {
            val cardLimit = maxHeight * .55f
            if (walk.finished) {
                // The shelf the next book goes on, as it looks with the tour's book on it. It is a
                // picture only: nothing on it answers a touch.
                Box(Modifier.fillMaxSize()) {
                    if (library != null) {
                        library(walk.state.update("screen" to "library"), Modifier.fillMaxSize())
                    } else {
                        TourReader(walk, texts, language, spoken, demoInk, page, Modifier.fillMaxSize())
                    }
                    Box(Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    })
                }
                TourEndCard(
                    step = walk.step,
                    texts = texts,
                    limit = cardLimit,
                    // At the foot of the window, so the shelf and its book stay in view above it.
                    modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    TourReader(walk, texts, language, spoken, demoInk, page, Modifier.weight(1f).fillMaxWidth())
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                        TourCard(
                            step = walk.step,
                            texts = texts,
                            limit = cardLimit,
                            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/** What the tour leaves in the library. One closed on its first step leaves nothing. */
private fun DemoTour.sample(texts: DemoTourTexts, words: SampleTexts): SampleBook? = if (step == 0) null else sampleBook(
    texts, words, tourMark(state, marked), marked,
)

@Composable
private fun TourReader(
    walk: DemoTour,
    texts: DemoTourTexts,
    language: String,
    spoken: Int,
    demoInk: Boolean,
    page: TourPageContent,
    modifier: Modifier,
) {
    val state = walk.state
    val number = state.i("r.page").coerceIn(1, 2)
    val raw = if (number <= 1) texts.pageOne else texts.pageTwo
    // The sentence between the two `|` marks is the one a long press takes and a highlight keeps.
    val callout = tourSentence(raw)
    val tourPage = TourPage(
        state = state,
        key = "tour-$number",
        chapter = if (number <= 1) texts.chapter else texts.chapterTwo,
        paragraphs = raw.map { it.replace("|", "") },
        language = language,
        selected = callout.takeIf { state.s("r.sel").isNotEmpty() },
        marked = callout.takeIf { state.s("r.hl").isNotEmpty() && walk.marked == number },
        markStyle = state.s("r.hl"),
        spoken = if (state.b("r.tts")) texts.spoken[spoken % texts.spoken.size] else null,
    )
    val dispatch = LocalDispatch.current
    val menu = state.b("r.menu")
    val touch = state.readerTouchEnabled()
    Box(modifier.testTag("tour-surface")) {
        PrototypeReader(
            state = state,
            modifier = Modifier.matchParentSize(),
            pageContent = { surface ->
                // The held sentence is always near the top of a chapter's first page, so the
                // selection bar is set at the foot of the page, clear of it, rather than at a guess.
                Box(surface.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val foot: Map<androidx.compose.ui.layout.AlignmentLine, Int> = mapOf(SelectionTop to placeable.height, SelectionBottom to placeable.height)
                    layout(placeable.width, placeable.height, foot) { placeable.place(0, 0) }
                }) {
                    page(tourPage, Modifier.fillMaxSize())
                    // The page's own touches, as a book's page answers them: a tap in a zone, a long
                    // press on a sentence, a swipe to turn. They reach only the tour's state.
                    if (!menu && touch) {
                        TourPageTouches(dispatch, Modifier.matchParentSize().testTag("tour-page"))
                    }
                }
            },
        )
        // The writing step has its own sheet of glass over the page: a stroke goes to the tour's own
        // ink, while the page and its words stay under it. The pen's own surface needs the live book
        // behind it; this is the smallest honest stand-in, and it takes a pencil too.
        if (walk.step == 3) {
            TourInk(demoInk, Modifier.matchParentSize().testTag("tour-ink"))
        }
    }
}

@Composable
internal fun TourPageTouches(dispatch: (String) -> Unit, modifier: Modifier) {
    var travel by remember { mutableStateOf(0f) }
    Box(
        modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { at -> dispatch("zone:${touchZoneIndex(at.x / size.width, at.y / size.height)}") },
                    onLongPress = { dispatch("sel:bar") },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { travel = 0f },
                    onDragEnd = {
                        val far = 48.dp.toPx()
                        if (travel <= -far) dispatch("turn:1") else if (travel >= far) dispatch("turn:-1")
                    },
                ) { change, amount ->
                    change.consume()
                    travel += amount
                }
            },
    )
}

/**
 * The notebook beside the page, as the tour shows it: the title it was filed under, the sentence,
 * and where it came from. The real notebook pane is run by a host that owns the person's pages, so
 * the tour keeps this small page of its own with the same paper and the same reading order.
 */
@Composable
private fun TourNotebook(state: UiState, texts: DemoTourTexts, modifier: Modifier) {
    val notebook = state.studyNotebooks().firstOrNull()
    val entry = state.studyEntries().firstOrNull()
    val quote = entry?.quote?.takeIf { it.isNotEmpty() } ?: texts.quote
    val source = listOf(entry?.bookTitle ?: texts.book, entry?.citation ?: texts.citation)
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
    val tablet = tabletLayout()
    Box(modifier.fillMaxSize().background(PaperLift)) {
        // The notebook's dotted page, still: a sheet of paper the reader would write on.
        Canvas(Modifier.matchParentSize()) {
            val gap = 24.dp.toPx()
            var y = gap
            while (y < size.height) {
                var x = gap
                while (x < size.width) {
                    drawCircle(InkSecondary.copy(alpha = .3f), 1.dp.toPx(), Offset(x, y))
                    x += gap
                }
                y += gap
            }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                notebook?.title?.takeIf { it.isNotEmpty() } ?: texts.notebook,
                color = Ink,
                fontSize = 15.sp,
                fontWeight = if (tablet) FontWeight.Medium else FontWeight.SemiBold,
                maxLines = 1,
            )
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(InkSecondary))
                Text(
                    quote,
                    modifier = Modifier.weight(1f),
                    color = Ink,
                    // A tablet sets the book's own words in a serif, as its notebook does.
                    fontFamily = if (tablet) FontFamily.Serif else TitleFont,
                    fontWeight = if (tablet) FontWeight.Medium else null,
                    fontSize = 15.sp,
                    lineHeight = 23.sp,
                )
            }
            Text(source, color = InkSecondary, fontSize = 12.sp, fontWeight = if (tablet) FontWeight.Medium else null)
        }
    }
}

@Composable
internal fun TourInk(showDemo: Boolean, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    // The stroke stays on the glass after the finger lifts, so the reader sees what they wrote
    // until the card moves on.
    var points by remember { mutableStateOf<List<Offset>>(emptyList()) }
    Canvas(
        modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { points = listOf(it) },
                    onDragEnd = { if (points.size > 1) dispatch("tour:ink") },
                    onDragCancel = { points = emptyList() },
                ) { change, _ ->
                    // The page under it must not turn while a word is being written.
                    change.consume()
                    points = points + change.position
                }
            },
    ) {
        val path = Path()
        if (points.size > 1) {
            path.moveTo(points[0].x, points[0].y)
            for (point in points.drop(1)) path.lineTo(point.x, point.y)
        } else if (showDemo) {
            // The same line "Show me" draws, brought from the page's own measures to this window.
            val first = DEMO_TOUR_POINTS.first()
            path.moveTo(
                first.first / DEMO_TOUR_INK_WIDTH * size.width,
                first.second / DEMO_TOUR_INK_HEIGHT * size.height,
            )
            for (point in DEMO_TOUR_POINTS.drop(1)) {
                path.lineTo(
                    point.first / DEMO_TOUR_INK_WIDTH * size.width,
                    point.second / DEMO_TOUR_INK_HEIGHT * size.height,
                )
            }
        }
        if (points.size > 1 || showDemo) {
            drawPath(
                path,
                Ink,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

@Composable
private fun TourCard(
    step: Int,
    texts: DemoTourTexts,
    limit: Dp,
    modifier: Modifier = Modifier,
) {
    val close = stringResource(Res.string.tour_close)
    val count = stringResource(Res.string.tour_step_count, step + 1, DEMO_TOUR_STEPS)
    val words = tourWords(tabletLayout(), last = false)
    Column(
        modifier
            .heightIn(max = limit)
            .tourCardBox()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("tour-card"),
    ) {
        MirroredRow(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                count,
                modifier = Modifier.weight(1f),
                color = InkSecondary,
                fontSize = 12.sp,
                fontWeight = words.count,
            )
            B("close", close, "tour:close", Modifier.size(48.dp).testTag("tour-close"), io = true)
        }
        Text(
            texts.steps.getOrElse(step) { "" },
            modifier = Modifier.weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            color = Ink,
            fontFamily = TitleFont,
            fontSize = words.size.sp,
            lineHeight = words.line.sp,
            fontWeight = words.weight,
            textAlign = TextAlign.Start,
        )
        MirroredRow(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            T(
                texts.showMe,
                "tour:show",
                Modifier.weight(1f).testTag("tour-show"),
                fontSize = 15,
                wrapLabel = true,
            )
            T(
                texts.next,
                "tour:next",
                Modifier.weight(1f).testTag("tour-next"),
                primary = true,
                inkOnTablet = true,
                fontSize = 15,
                wrapLabel = true,
            )
        }
    }
}

@Composable
private fun TourEndCard(step: Int, texts: DemoTourTexts, limit: Dp, modifier: Modifier = Modifier) {
    val close = stringResource(Res.string.tour_close)
    val count = stringResource(Res.string.tour_step_count, step + 1, DEMO_TOUR_STEPS)
    val words = tourWords(tabletLayout(), last = true)
    Column(
        modifier
            .widthIn(max = 480.dp)
            .heightIn(max = limit)
            .tourCardBox()
            .padding(20.dp)
            .testTag("tour-card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            count,
            color = InkSecondary,
            fontSize = 12.sp,
            fontWeight = words.count,
        )
        Text(
            texts.steps.getOrElse(step) { "" },
            modifier = Modifier.verticalScroll(rememberScrollState()),
            color = Ink,
            fontFamily = TitleFont,
            fontSize = words.size.sp,
            lineHeight = words.line.sp,
            fontWeight = words.weight,
        )
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T(
                texts.addBook,
                "tour:addbook",
                Modifier.weight(1.5f).testTag("tour-add"),
                primary = true,
                inkOnTablet = true,
                fontSize = 15,
                wrapLabel = true,
            )
            T(
                close,
                "tour:close",
                Modifier.weight(1f).testTag("tour-close"),
                fontSize = 15,
                wrapLabel = true,
            )
        }
    }
}

/** How a card's words are set: the size and line of what it says, its weight, and the weight of the step's number. */
internal data class TourWords(val size: Int, val line: Int, val weight: FontWeight?, val count: FontWeight)

/**
 * A tablet says each step in bold a little larger, so the card is read from where the page is held;
 * the [last] card, which has more room, keeps its size. Elsewhere the words stay as light as the page's.
 */
internal fun tourWords(tablet: Boolean, last: Boolean): TourWords = when {
    tablet -> TourWords(if (last) 17 else 18, 25, FontWeight.Bold, FontWeight.Medium)
    else -> TourWords(if (last) 17 else 16, if (last) 25 else 23, null, FontWeight.SemiBold)
}

/** The ground of the tour's card. */
@Composable
private fun Modifier.tourCardBox(): Modifier =
    if (tabletLayout()) raisedBox(1.5.dp, CardShape) else background(PaperLift, CardShape).border(1.5.dp, Ink, CardShape)

/** The words the one-sentence view shows while the tour's page is being read. */
private fun UiState.speak(sentence: String): UiState =
    update("r.ttsFull" to sentence, "r.ttsSentence" to sentence)

@Composable
internal fun rememberTourTexts(): DemoTourTexts = DemoTourTexts(
    book = stringResource(Res.string.tour_book_title),
    author = stringResource(Res.string.tour_book_author),
    chapter = stringResource(Res.string.tour_chapter),
    chapterTwo = stringResource(Res.string.tour_chapter_two),
    pageOne = stringArrayResource(Res.array.tour_page_one),
    pageTwo = stringArrayResource(Res.array.tour_page_two),
    spoken = listOf(
        stringResource(Res.string.tour_spoken_1),
        stringResource(Res.string.tour_spoken_2),
        stringResource(Res.string.tour_spoken_3),
    ),
    notebook = stringResource(Res.string.tour_notebook_title),
    quote = stringResource(Res.string.tour_quote),
    citation = stringResource(Res.string.tour_citation),
    steps = listOf(
        stringResource(Res.string.tour_step_1), stringResource(Res.string.tour_step_2),
        stringResource(Res.string.tour_step_3), stringResource(Res.string.tour_step_4),
        stringResource(Res.string.tour_step_5), stringResource(Res.string.tour_step_6),
        stringResource(Res.string.tour_step_7),
    ),
    showMe = stringResource(Res.string.tour_show_me),
    next = stringResource(Res.string.tour_next),
    addBook = stringResource(Res.string.tour_add_book),
)
