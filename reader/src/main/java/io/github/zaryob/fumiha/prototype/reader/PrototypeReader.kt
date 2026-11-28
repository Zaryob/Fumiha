package io.github.zaryob.fumiha.prototype.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.touchZoneIndex
import io.github.zaryob.fumiha.prototype.data.pdfSpread
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.CitationPill
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.LocalNotebookPane
import io.github.zaryob.fumiha.prototype.ui.bottomRule
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import io.github.zaryob.fumiha.prototype.ui.tr
import java.util.Locale
import kotlin.math.roundToInt

// E Ink repaints slowly, so a dragged selection is re-read a few times a second, not every frame.
private const val SELECTION_DRAG_INTERVAL_MS = 120L

@Composable
fun PrototypeReader(
    state: UiState,
    modifier: Modifier = Modifier,
    comparisonContent: (@Composable (Modifier) -> Unit)? = null,
    pageContent: (@Composable (Modifier) -> Unit)? = null,
) {
    when (state.s("screen")) {
        "zones" -> ZonesScreen(state, modifier)
        "qbset" -> QuickSettings(state, modifier)
        else -> when {
            state.b("r.err") -> ReaderError(state, modifier)
            state.b("r.loading") -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.reader_opening))
            }
            else -> ReadingScreen(state, modifier, pageContent, comparisonContent)
        }
    }
}

@Composable
private fun ReadingScreen(
    state: UiState,
    modifier: Modifier,
    pageContent: (@Composable (Modifier) -> Unit)?,
    comparisonContent: (@Composable (Modifier) -> Unit)?,
) {
    val book = state.books.firstOrNull { it.id == state.i("r.book") } ?: return
    val live = state.catalog != null
    val page = state.i("r.page")
    val flow = state.flow(book)
    val menu = state.b("r.menu")
    val status = state.b("r.status") && (!live || state.i("r.pdf.grid") <= 1)
    val pen = state.b("r.pen.on")
    val selection = state.s("r.sel")
    val tts = state.b("r.tts")
    val split = state.s("r.split")
    val splitHorizontal = state.s("r.splitStyle") == "h"
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val density = LocalDensity.current
    val noteImeVisible = split == "text" && WindowInsets.ime.getBottom(density) > 0
    val splitFraction = when {
        noteImeVisible && !splitHorizontal -> 0.75f
        state.s("r.splitRatio") == "40" -> 0.40f
        else -> 0.50f
    }
    var marks by remember(book.id, page, flow) { mutableStateOf<MarkBounds?>(null) }
    var topLeft by remember { mutableStateOf(Offset.Zero) }
    val savedPan = Offset(state.n("r.pdf.panX").toFloat(), state.n("r.pdf.panY").toFloat())
    var livePan by remember(savedPan, page) { mutableStateOf(savedPan) }
    var drawBoxStart by remember { mutableStateOf<Offset?>(null) }
    var drawBoxEnd by remember { mutableStateOf<Offset?>(null) }
    val canPan = !flow && state.zoom() > 1f && state.b("r.gest") && state.b("r.touch")
    val zoneEnabled = flow || state.i("r.pdf.grid") <= 1
    val penSupported = book.fixed || split == "ink"
    val showMenuHint = live && zoneEnabled && state.b("r.menuHint") && state.strings("zones").getOrNull(4) == "menu" &&
        !menu && !pen && !tts && !state.liveNoteOpen() && split.isEmpty()
    val statusHeight = if (status) 32.dp else 0.dp
    val hintHeight = if (showMenuHint) 56.dp else 0.dp
    val footerHeight = statusHeight + hintHeight
    val spread = state.pdfSpread() && page < state.document.pages
    val touch by rememberUpdatedState(state.readerTouchEnabled())
    val onTap: (Offset, Int) -> Unit = { at, zone ->
        val footnoteCenter = marks?.footnote?.center
        val isFootnote = flow && !menu && footnoteCenter != null &&
            (at + topLeft - footnoteCenter).getDistance() <= with(density) { 24.dp.toPx() }
        if (touch) when {
            isFootnote && selection.isEmpty() -> dispatch("foot")
            else -> dispatch("zone:$zone")
        }
    }
    val currentTap by rememberUpdatedState(onTap)

    ReaderPageLayout(state, !menu && !state.liveNoteOpen() && (selection == "bar" || selection == "style"), modifier) {
        val noteImePadding = if (split == "text") Modifier.imePadding() else Modifier
        BoxWithConstraints(Modifier.fillMaxSize().then(noteImePadding).background(Paper).clipToBounds().testTag("reader")
            .onGloballyPositioned { topLeft = it.positionInRoot() }) {
            val viewportHeight = maxHeight
            val viewportWidth = maxWidth
            val pageSurface = when {
                split.isEmpty() -> Modifier.fillMaxSize()
                splitHorizontal -> Modifier.fillMaxWidth(1f - splitFraction).fillMaxHeight()
                else -> Modifier.fillMaxHeight(1f - splitFraction).fillMaxWidth()
            }
            val documentSurface = if (live) pageSurface.padding(bottom = footerHeight) else pageSurface
            if (pageContent != null) pageContent(documentSurface.registerOverlayBounds("inkViewport"))
            else if (flow) FlowPage(state, pageSurface, onMarks = { marks = it })
            else FixedPage(state, book, livePan, pageSurface)
            if (showMenuHint || status) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                if (showMenuHint) {
                    T(stringResource(R.string.tools_reader_menu_hint), "zact:menu",
                        Modifier.fillMaxWidth().height(hintHeight), icon = "more")
                }
                if (status) ReadingStatus(state, Modifier)
            }
            if (zoneEnabled && !pen && !state.liveNoteOpen() && (!live || !state.b("r.epub") || menu)) {
                val onLongPress: () -> Unit = { if (flow && !menu && touch) dispatch("sel:bar") }
                val zones = (if (live) documentSurface else Modifier.fillMaxSize()).pointerInput(flow, menu, touch, spread) {
                    detectTapGestures(
                        onTap = { at -> currentTap(at, touchZoneIndex(at.x / size.width, at.y / size.height)) },
                        onLongPress = if (!menu && live && !state.b("r.epub") && !book.fixed) {
                            { at -> dispatch("reader:selectText:${at.x}:${at.y}") }
                        } else if (!live && flow && !menu) ({ onLongPress() }) else null,
                    )
                }.then(if (canPan && !live) Modifier.pointerInput(savedPan, page, state.zoom()) {
                    val dx = viewportWidth.value * (state.zoom() - 1f)
                    val dy = viewportHeight.value * (state.zoom() - 1f)
                    detectDragGestures(onDragEnd = { dispatch("pan:${livePan.x}:${livePan.y}") },
                        onDragCancel = { livePan = savedPan }) { change, delta ->
                        change.consume()
                        val next = livePan + delta / density.density
                        livePan = Offset(next.x.coerceIn(-dx, 0f), next.y.coerceIn(-dy, 0f))
                    }
                } else if (live && !menu && book.fixed) Modifier.pointerInput(
                    page,
                    state.s("r.pdf.zoom"),
                    state.s("r.pdf.layout"),
                    state.b("r.pdf.select"),
                    state.b("r.pdf.cropSelect"),
                    state.b("r.pdf.regionSelect"),
                ) {
                    var delta = Offset.Zero
                    var start = Offset.Zero
                    var end = Offset.Zero
                    val drawingBox = state.b("r.pdf.cropSelect") || state.b("r.pdf.regionSelect")
                    detectDragGestures(
                        onDragStart = {
                            delta = Offset.Zero
                            start = it
                            end = it
                            if (drawingBox) {
                                drawBoxStart = it
                                drawBoxEnd = it
                            }
                        },
                        onDragEnd = {
                            drawBoxStart = null
                            drawBoxEnd = null
                            when {
                                drawingBox -> {
                                    val w = size.width.coerceAtLeast(1).toFloat()
                                    val h = size.height.coerceAtLeast(1).toFloat()
                                    val l = (minOf(start.x, end.x) / w).coerceIn(0f, 1f)
                                    val t = (minOf(start.y, end.y) / h).coerceIn(0f, 1f)
                                    val r = (maxOf(start.x, end.x) / w).coerceIn(0f, 1f)
                                    val b = (maxOf(start.y, end.y) / h).coerceIn(0f, 1f)
                                    val cmd = if (state.b("r.pdf.cropSelect")) "cropRect" else "customRegion"
                                    dispatch("reader:$cmd:$l:$t:$r:$b")
                                }
                                state.b("r.pdf.select") -> dispatch("reader:select:${start.x}:${start.y}:${end.x}:${end.y}")
                                state.zoom() > 1f || state.s("r.pdf.zoom") == "width" || state.s("r.pdf.layout") in listOf("columns", "comic", "custom") ->
                                    dispatch("reader:pan:${delta.x}:${delta.y}")
                                kotlin.math.abs(delta.x) > size.width * .12f -> {
                                    val swipeDir = if (state.s("r.pdf.layout") == "comic") {
                                        if (delta.x < 0) -1 else 1
                                    } else {
                                        if (delta.x < 0) 1 else -1
                                    }
                                    dispatch("turn:$swipeDir")
                                }
                            }
                        },
                        onDragCancel = {
                            drawBoxStart = null
                            drawBoxEnd = null
                        },
                    ) { change, amount ->
                        change.consume()
                        delta += amount
                        end = change.position
                        if (drawingBox) drawBoxEnd = change.position
                    }
                } else Modifier).then(if (live && !menu && book.fixed && !spread) Modifier.pointerInput(page) {
                    // Hold on a word to select it, then keep dragging to extend the selection.
                    var start = Offset.Zero
                    var sent = Offset.Zero
                    var sentAt = 0L
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at ->
                            start = at
                            sent = at
                            dispatch("reader:select:${at.x}:${at.y}")
                        },
                    ) { change, _ ->
                        change.consume()
                        val at = change.position
                        val moved = (at - sent).getDistance() >= 12.dp.toPx()
                        if (moved && change.uptimeMillis - sentAt >= SELECTION_DRAG_INTERVAL_MS) {
                            sent = at
                            sentAt = change.uptimeMillis
                            dispatch("reader:select:${start.x}:${start.y}:${at.x}:${at.y}")
                        }
                    }
                } else Modifier)
                ZoneSemantics(state, zones)
            }
            val activeBoxStart = drawBoxStart
            val activeBoxEnd = drawBoxEnd
            if (activeBoxStart != null && activeBoxEnd != null) {
                androidx.compose.foundation.Canvas(if (live) documentSurface else Modifier.fillMaxSize()) {
                    val left = minOf(activeBoxStart.x, activeBoxEnd.x)
                    val top = minOf(activeBoxStart.y, activeBoxEnd.y)
                    val w = kotlin.math.abs(activeBoxEnd.x - activeBoxStart.x)
                    val h = kotlin.math.abs(activeBoxEnd.y - activeBoxStart.y)
                    drawRect(
                        color = Ink.copy(alpha = 0.08f),
                        topLeft = Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(w, h),
                    )
                    drawRect(
                        color = Ink,
                        topLeft = Offset(left, top),
                        size = androidx.compose.ui.geometry.Size(w, h),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            if (!spread && (pen || state.ink().isNotEmpty()) && (!live || !book.fixed || (state.i("r.inkPage") == page && state.i("r.pdf.grid") <= 1))) {
                InkLayer(state, if (live) documentSurface.clipToBounds() else Modifier.fillMaxSize(), onFingerTap = onTap)
            }
            if (split.isNotEmpty()) {
                val panelBounds = if (splitHorizontal) {
                    Modifier.align(Alignment.CenterEnd).fillMaxWidth(splitFraction).fillMaxHeight().padding(bottom = if (status) 32.dp else 0.dp)
                } else {
                    Modifier.align(Alignment.BottomCenter).fillMaxHeight(splitFraction).fillMaxWidth().padding(bottom = if (status) 32.dp else 0.dp)
                }
                val notebook = LocalNotebookPane.current
                if (live && notebook != null && split == "text") notebook(panelBounds, "split")
                else SplitPane(state, book, panelBounds, splitHorizontal, comparisonContent)
            }
            val showQuickBar = state.b("r.quick") && !menu && selection.isEmpty() && !tts && !state.liveNoteOpen()
            val quickScale = (state.i("r.qbSize", 100) / 100f).coerceAtLeast(.8f)
            val expanded = pen && state.penExpanded()
            // A side-docked pen bar takes over the edge the vertical quick bar would occupy.
            val penOnQuickEdge = expanded && state.s("r.qbStyle") != "h" && !splitHorizontal &&
                state.penDock() == (if (state.leftHand) "left" else "right")
            if (showQuickBar && !penOnQuickEdge) {
                val quickBottom = if (expanded && state.penDock() == "bottom") footerHeight + 144.dp else footerHeight + 12.dp
                QuickBar(state, bottom = quickBottom, penSupported = penSupported, splitHorizontal = splitHorizontal)
            }
            if (live && state.b("r.scrap.full")) {
                LocalNotebookPane.current?.invoke(Modifier.fillMaxSize(), "overlay")
            }
            if (menu) {
                ReaderTopBar(
                    title = book.t,
                    detail = chapterLabel(state, page),
                    message = tr(state.s("msg")),
                    penActive = pen,
                    showPen = penSupported,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                ReadingPanel(state, book, flow, viewportHeight, Modifier.align(Alignment.BottomCenter))
            } else {
                val returnNoteId = state.s("r.returnNote.noteId")
                if (returnNoteId.isNotEmpty() && !state.liveNoteOpen()) {
                    val noteTitle = state.s("r.returnNote.noteTitle")
                    val label = if (noteTitle.isNotEmpty()) {
                        stringResource(R.string.reader_return_to_note, noteTitle)
                    } else {
                        stringResource(R.string.reader_return_to_study_note)
                    }
                    CitationPill(
                        label = "← $label",
                        action = "noteReturn",
                        modifier = Modifier
                            .align(if (state.leftHand) Alignment.TopEnd else Alignment.TopStart)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .registerOverlayBounds("returnPill"),
                        emphasized = true,
                    )
                }
                if (live && returnNoteId.isEmpty() && state.b("r.canReturn") && !pen && !tts &&
                    !state.liveNoteOpen() && selection.isEmpty()) {
                    CitationPill(
                        label = stringResource(R.string.reader_previous_position),
                        action = "backpos",
                        modifier = Modifier.align(if (state.leftHand) Alignment.TopEnd else Alignment.TopStart)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
                if (state.liveNoteOpen()) {
                    LiveNoteCard(state, Modifier.align(Alignment.BottomCenter))
                } else if (selection in listOf("dict", "note", "foot")) {
                    SelectionCard(state, Modifier.align(Alignment.BottomCenter).registerOverlayBounds("selectionCard"))
                }
                if (tts) TtsBar(state, Modifier.align(Alignment.BottomCenter).offset(y = if (status) (-32).dp else 0.dp))
                val penAllowed = penSupported || (!live && pen)
                val hideCollapsedSphere = !expanded && (
                    split in listOf("text", "doc", "other") ||
                        (!pen && showQuickBar && state.b("r.quickOpen") && split != "ink")
                    )
                val showFloatingPen = penAllowed && !hideCollapsedSphere &&
                    (pen || (!menu && !tts && !state.liveNoteOpen() && selection.isEmpty()))
                if (showFloatingPen) {
                    val wideQuick = showQuickBar && state.s("r.qbStyle") == "h"
                    val bottomPad = when {
                        !expanded && wideQuick -> footerHeight + (76 * quickScale).dp + 16.dp
                        !expanded || state.penDock() == "bottom" -> footerHeight + 12.dp
                        else -> 0.dp
                    }
                    val penAlignment = when {
                        expanded -> when (state.penDock()) {
                            "top" -> Alignment.TopCenter
                            "left" -> Alignment.CenterStart
                            "right" -> Alignment.CenterEnd
                            else -> Alignment.BottomCenter
                        }
                        splitHorizontal -> Alignment.BottomStart
                        showQuickBar && !wideQuick -> if (state.leftHand) Alignment.BottomEnd else Alignment.BottomStart
                        else -> if (state.leftHand) Alignment.BottomStart else Alignment.BottomEnd
                    }
                    val penOffsetMod = if (!expanded || state.penDock() == "bottom") {
                        Modifier.align(penAlignment).padding(bottom = bottomPad)
                    } else {
                        Modifier.align(penAlignment)
                    }
                    // A centred side bar keeps clear of the status footer on both ends.
                    val penRoom = if (expanded && state.penDock() != "bottom") footerHeight * 2 else bottomPad
                    PenBar(state, penOffsetMod, maxWidth = viewportWidth, maxHeight = viewportHeight - penRoom)
                }
                if (state.s("msg").isNotEmpty()) {
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).heightIn(min = 48.dp)
                        .clip(PillShape).background(PaperLift).border(1.dp, HairlineStrong, PillShape).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center) {
                        Text(tr(state.s("msg")), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    detail: String,
    message: String,
    penActive: Boolean,
    showPen: Boolean,
    modifier: Modifier = Modifier,
) {
    MirroredRow(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .registerOverlayBounds("readerTopBar")
            .background(PaperLift)
            .consumeBackgroundTaps()
            .bottomRule(1.dp, Hairline)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ReaderTopAction("back", "Kütüphane", "lib")
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            Text(
                title,
                color = Ink,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    color = InkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (message.isNotEmpty()) {
            Box(
                Modifier
                    .clip(PillShape)
                    .background(Paper)
                    .border(0.75.dp, HairlineStrong, PillShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(message, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        if (showPen) ReaderTopAction("pen", "El yazısı", "zact:pen", selected = penActive)
    }
}

@Composable
private fun ReaderTopAction(
    icon: String,
    label: String,
    action: String,
    selected: Boolean = false,
) {
    val display = tr(label)
    Box(
        Modifier
            .size(48.dp)
            .clip(ControlShape)
            .background(if (selected) PaperTint else Color.Transparent)
            .semantics {
                contentDescription = display
                if (selected) this.selected = true
            }
            .action(action, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, Modifier.size(20.dp), if (selected) Ink else InkSecondary)
    }
}

@Composable
private fun ReaderPageLayout(
    state: UiState,
    showSelection: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            content()
            if (showSelection) SelectionBar(state, Modifier.padding(horizontal = 16.dp))
        },
        modifier = modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val page = measurables[0].measure(constraints)
        val selection = measurables.getOrNull(1)?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val selectionY = if (selection == null) 0 else {
            val anchorBottom = page[SelectionBottom]
            val gap = 8.dp.roundToPx()
            when {
                anchorBottom == AlignmentLine.Unspecified -> (page.height * .3f).roundToInt()
                anchorBottom + gap + selection.height <= page.height * .9f -> anchorBottom + gap
                else -> (page[SelectionTop] - gap - selection.height).coerceAtLeast(0)
            }
        }
        layout(page.width, page.height) {
            page.place(0, 0)
            selection?.place(0, selectionY)
        }
    }
}

@Composable
private fun ReadingStatus(state: UiState, modifier: Modifier) {
    val page = state.i("r.page")
    val count = state.document.pages
    val last = if (state.pdfSpread()) minOf(page + 1, count) else page
    val displayed = if (page == last) "$page" else "$page–$last"
    val progress = (last * 100f / count).roundToInt()
    MirroredRow(
        modifier.fillMaxWidth().height(32.dp).background(PaperLift).topRule(1.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (state.catalog == null) StatusText("14:32")
        StatusText(chapterLabel(state, page), Modifier.widthIn(max = 250.dp))
        // Tapping the page indicator opens the go-to-page controls.
        StatusText(when {
            state.catalog == null -> "$displayed / $count · %$progress"
            state.b("r.epub") -> "%${state.i("r.progress")}"
            else -> "$displayed / $count"
        }, if (state.catalog != null) Modifier.fillMaxHeight().widthIn(min = 64.dp).action("navPanel").testTag("reader-page-indicator")
        else Modifier)
        if (state.catalog == null) {
            StatusText(stringResource(R.string.reader_reading_time))
            StatusText(stringResource(R.string.reader_battery))
        }
    }
}

@Composable
private fun StatusText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        overflow = TextOverflow.Ellipsis)
}

@Composable
private fun ZoneSemantics(state: UiState, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val zones = state.strings("zones")
    Column(modifier) {
        repeat(3) { row ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                repeat(3) { col ->
                    val index = row * 3 + col
                    val label = tr(zoneActions[zones.getOrNull(index)].orEmpty())
                    Box(Modifier.weight(1f).fillMaxHeight().testTag("reader-zone-$index").semantics {
                        contentDescription = label
                        onClick { if (state.readerTouchEnabled()) dispatch("zone:$index"); true }
                    })
                }
            }
        }
    }
}

@Composable
private fun BoxScope.QuickBar(state: UiState, bottom: Dp, penSupported: Boolean, splitHorizontal: Boolean) {
    val live = state.catalog != null
    val open = state.b("r.quickOpen")
    val wide = state.s("r.qbStyle") == "h"
    val scale = (state.i("r.qbSize", 100) / 100f).coerceAtLeast(.8f)
    val activeBookFixed = state.books.firstOrNull { it.id == state.i("r.book") }?.fixed == true
    val tools = state.strings("r.qb").filter { key ->
        !live || when (key) {
            "pen", "eraser" -> penSupported
            "zoomreset" -> activeBookFixed
            "fminus", "fplus" -> !activeBookFixed
            "find" -> state.b("r.searchSupported")
            "tts" -> state.b("r.ttsSupported")
            "prevch", "nextch" -> state.document.chapters.isNotEmpty()
            "backpos" -> state.b("r.canReturn")
            "refresh" -> state.b("r.epd")
            else -> true
        }
    }.mapNotNull { id -> quickTools.firstOrNull { it.key == id } }
    val selected = setOfNotNull(
        "pen".takeIf { state.b("r.pen.on") && state.s("r.pen.tool") != "eraser" },
        "eraser".takeIf { state.b("r.pen.on") && state.s("r.pen.tool") == "eraser" },
        "gest".takeIf { state.b("r.gest") },
        "touchx".takeIf { !state.b("r.touch") },
        "bm".takeIf { state.i("r.page") in state.ints("r.bms") },
    )
    val alignment = when {
        splitHorizontal && wide -> Alignment.BottomStart
        wide -> Alignment.BottomCenter
        splitHorizontal -> Alignment.BottomStart
        state.leftHand -> Alignment.BottomStart
        else -> Alignment.BottomEnd
    }
    val wrap = Modifier
        .align(alignment)
        .then(if (splitHorizontal && wide) Modifier.fillMaxWidth(0.5f) else Modifier)
        .padding(bottom = bottom)
        .registerOverlayBounds("quickBar")
        .clip(CardShape)
        .background(PaperLift)
        .border(1.dp, HairlineStrong, CardShape)
        .consumeBackgroundTaps()
        .padding(2.dp)
    val visible = if (open) tools else emptyList()
    val fold = Tool("fold", "fold", if (open) "Daralt" else "Hızlı çubuğu aç")
    val ordered = if (wide && state.leftHand) (visible + fold).asReversed() else visible + fold
    val item: @Composable (Tool) -> Unit = { t ->
        B(t.icon, t.label, when {
            t.key == "fold" -> "tog:r.quickOpen"
            live -> "quick:${t.key}"
            else -> "zact:${t.key}"
        },
            Modifier.heightIn(min = (56 * scale).dp).widthIn(min = (56 * scale).dp),
            io = true, selected = t.key in selected)
    }
    if (live && wide) {
        Row(wrap, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            if (state.leftHand) item(fold)
            if (visible.isNotEmpty()) Row(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState())) {
                val items = if (state.leftHand) visible.asReversed() else visible
                items.forEach { item(it) }
            }
            if (!state.leftHand) item(fold)
        }
    } else if (live) {
        Column(wrap) {
            if (visible.isNotEmpty()) Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                visible.forEach { Box(Modifier.bottomRule(1.dp)) { item(it) } }
            }
            item(fold)
        }
    } else if (wide) {
        Row(wrap, horizontalArrangement = Arrangement.spacedBy(1.dp)) { ordered.forEach { item(it) } }
    } else {
        Column(wrap) {
            ordered.forEachIndexed { i, tool ->
                Box(if (i == ordered.lastIndex) Modifier else Modifier.bottomRule(1.dp)) { item(tool) }
            }
        }
    }
}

@Composable
private fun ReaderError(state: UiState, modifier: Modifier) {
    val live = state.catalog != null
    Column(modifier.fillMaxSize().background(Paper).testTag("reader-error")) {
        ReaderHeading(if (live) state.s("r.filename") else "bozuk-dosya.epub")
        Column(Modifier.fillMaxSize().padding(40.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("Bu dosya açılamadı."), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(state.s("msg").ifEmpty { stringResource(R.string.reader_broken_message) }, fontSize = 17.sp, textAlign = TextAlign.Center)
            MirroredRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T("Kütüphaneye dön", "back")
                T("Birlikte aç", if (live) "catalog:external:${state.i("r.book")}" else "stub:Yüklü okuyucular listelenir")
            }
        }
    }
}

@Composable
internal fun TtsBar(state: UiState, modifier: Modifier) {
    if (state.catalog != null) {
        val paused = state.b("r.ttsPaused")
        val minutes = state.i("r.sleep")
        Column(modifier.fillMaxWidth().registerOverlayBounds("ttsBar").background(PaperLift).consumeBackgroundTaps().topRule().padding(horizontal = 8.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                B("minus", stringResource(R.string.tools_speech_slower), "step:r.speed:-0.1:0.5:3", io = true)
                Text(String.format(Locale.ROOT, "%.1f×", state.n("r.speed")),
                    Modifier.widthIn(min = 48.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                B("plus", stringResource(R.string.tools_speech_faster), "step:r.speed:0.1:0.5:3", io = true)
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                B(if (paused) "play" else "pause",
                    stringResource(if (paused) R.string.tools_speech_resume else R.string.tools_speech_pause),
                    "ttsPause", Modifier.weight(1f), io = true)
                B("stop", stringResource(R.string.tools_speech_stop), "tts", Modifier.weight(1f), io = true)
                B("speak", stringResource(R.string.tools_speech_voices), "ttsVoices", Modifier.weight(1f), io = true)
                B("sleep", stringResource(R.string.tools_speech_sleep), "ttsSleep", Modifier.weight(1f), io = true,
                    sub = if (minutes == 0) null else stringResource(R.string.tools_sleep_minutes, minutes))
            }
        }
        return
    }
    MirroredRow(
        modifier.fillMaxWidth().height(74.dp).registerOverlayBounds("ttsBar").background(PaperLift).topRule()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        B("minus", "Yavaşlat", "step:r.speed:-0.1:0.5:3", Modifier.weight(1f), io = true)
        Text(String.format(Locale.ROOT, "%.1f×", state.n("r.speed")),
            Modifier.widthIn(min = 56.dp), fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
        B("plus", "Hızlandır", "step:r.speed:0.1:0.5:3", Modifier.weight(1f), io = true)
        B("stop", "Durdur", "tts", Modifier.weight(1f), io = true)
        B("sleep", "Uyku", "stub:Uyku zamanlayıcısı: 15 dk", Modifier.weight(1f), io = true, sub = tr("15 dk"))
        B("speak", "Ses", "stub:Android TTS ses listesi açılır", Modifier.weight(1f), io = true, sub = tr("Türkçe"))
    }
}
