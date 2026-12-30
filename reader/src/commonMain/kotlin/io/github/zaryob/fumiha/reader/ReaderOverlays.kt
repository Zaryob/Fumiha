package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.Dp
import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.softRaise
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.reader.resources.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import io.github.zaryob.fumiha.state.placeNoteInk
import io.github.zaryob.fumiha.state.notePadWritten
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.state.notebookInkColor
import io.github.zaryob.fumiha.state.penToolWidth
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.ink.InkSample
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.runtime.LaunchedEffect
import io.github.zaryob.fumiha.state.penEraserRadius
import io.github.zaryob.fumiha.core.ui.paperLook
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.liveReaderQuickTools
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.HighlightAmber
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.ink.pressureOutline
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.SheetTopShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.Toggle
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.uppercaseLocalized
import kotlin.math.roundToInt

internal val paperHighlight = Color(0xFFE6E0D3)

@Composable
internal fun SelectionBar(state: UiState, modifier: Modifier) {
    val style = state.s("r.sel") == "style"
    val actions = listOf(
        Tool("sel:style", "highlight", "Vurgula"),
        Tool("hl:line", "underline", "Altını çiz"),
        Tool("sel:note", "note", "Not ekle"),
        Tool("sel:dict", "dict", "Sözlük"),
        Tool("stub:Seçim panoya kopyalandı", "copy", "Kopyala"),
        Tool("findsel", "search", "Kitapta ara"),
        Tool("stub:Android paylaşım sayfası açılır", "share", "Paylaş"),
    )
    Column(
        modifier
            .widthIn(max = 640.dp)
            .registerOverlayBounds("selectionBar")
            .consumeBackgroundTaps()
            .testTag("reader-selection"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MirroredRow(
            Modifier
                .heightIn(min = 48.dp)
                .raisedBox(1.5.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            actions.take(4).forEachIndexed { idx, t ->
                val isSelected = style && t.icon == "highlight"
                val display = tr(t.label)
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .then(if (isSelected) Modifier.chosenPart(2.dp) else Modifier)
                        .semantics {
                            contentDescription = display
                            if (isSelected) this.selected = true
                        }
                        .action(t.key, role = Role.Button)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        display,
                        color = Ink,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                if (idx < 3) {
                    Box(Modifier.width(1.dp).height(48.dp).background(ruleColour()))
                }
            }
            if (state.choosesHighlight()) {
                Box(Modifier.width(1.dp).height(48.dp).background(ruleColour()))
                highlightColors.take(3).forEachIndexed { idx, (label, fill, _) ->
                    val active = state.i("r.hlc") == idx
                    val swatchLabel = highlightSpoken(idx, tr(label))
                    Box(
                        Modifier
                            .size(48.dp)
                            .semantics {
                                contentDescription = swatchLabel
                                if (active) this.selected = true
                            }
                            .action("set:r.hlc:$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .then(if (active) Modifier.sampleInUse() else Modifier)
                                .size(width = 24.dp, height = 14.dp)
                                .background(highlightSwatch(idx, fill))
                                .sampleOutline(),
                        )
                    }
                }
            }
            Box(Modifier.width(1.dp).height(48.dp).background(ruleColour()))
            actions.drop(4).forEachIndexed { idx, t ->
                val display = tr(t.label)
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = display }
                        .action(t.key, role = Role.Button)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(display, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
                if (idx < actions.size - 5) {
                    Box(Modifier.width(1.dp).height(48.dp).background(ruleColour()))
                }
            }
        }
        if (style) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .raisedBox(1.5.dp),
            ) {
                if (state.choosesHighlight()) {
                    MirroredRow(Modifier.fillMaxWidth()) {
                        highlightColors.forEachIndexed { idx, (label, fill, _) ->
                            val selected = state.i("r.hlc") == idx
                            val spoken = highlightSpoken(idx, tr(label))
                            MirroredRow(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .background(Paper)
                                    .then(if (selected) Modifier.chosenPart(2.5.dp) else Modifier)
                                    .semantics { this.selected = selected; if (highlightsInGrey) contentDescription = spoken }
                                    .action("set:r.hlc:$idx"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            ) {
                                Box(Modifier.size(width = 22.dp, height = 12.dp).background(highlightSwatch(idx, fill)).sampleOutline())
                                if (!highlightsInGrey) Text(tr(label), color = Ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                val color = if (state.color && !highlightsInGrey) state.highlightColors().third else Ink
                val fill = if (highlightsInGrey) highlightGrey(state.i("r.hlc")) else if (state.color) state.highlightColors().second else paperHighlight
                MirroredRow(Modifier.fillMaxWidth().let { if (state.choosesHighlight()) it.topRule(1.dp) else it }) {
                    val looks = listOf(
                        "fill" to if (state.color) "Dolgu" else "Gri dolgu",
                        "line" to "Düz çizgi",
                        "wave" to "Dalgalı çizgi",
                        "box" to "Çerçeve",
                    )
                    looks.forEach { (kind, label) ->
                        Box(Modifier.weight(1f).heightIn(min = 52.dp).action("hl:$kind"), contentAlignment = Alignment.Center) {
                            Box(
                                when (kind) {
                                    "fill" -> Modifier.background(fill)
                                    "box" -> Modifier.border(2.dp, color)
                                    "line" -> Modifier.drawWithContent {
                                        drawContent()
                                        val y = size.height - 1.dp.toPx()
                                        drawLine(color, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                                    }
                                    else -> Modifier.drawWithContent {
                                        drawContent()
                                        val y = size.height - 1.dp.toPx()
                                        val step = 4.dp.toPx()
                                        val wave = Path().apply {
                                            moveTo(0f, y)
                                            var x = 0f
                                            while (x < size.width) {
                                                quadraticTo(x + step / 2, y - step, x + step, y)
                                                quadraticTo(x + step * 1.5f, y + step, minOf(size.width, x + step * 2), y)
                                                x += 2 * step
                                            }
                                        }
                                        drawPath(wave, color, style = Stroke(2.dp.toPx()))
                                    }
                                }.padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(tr(label), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What marks a chosen part of the bar over chosen words: the book's cloth on a tablet, a line [thickness] thick elsewhere. */
@Composable
private fun Modifier.chosenPart(thickness: Dp): Modifier =
    if (tabletLayout()) chosenCloth(Accent) else bottomRule(thickness)

@Composable
internal fun SelectionCard(state: UiState, modifier: Modifier) {
    val kind = state.s("r.sel")
    ReaderCard(modifier.consumeBackgroundTaps().testTag("reader-card-$kind")) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val title = when (kind) {
                "dict" -> tr("uyku · isim")
                "foot" -> tr("Dipnot 1")
                else -> stringResource(Res.string.reader_note_title, state.i("r.page"))
            }
            Text(uppercaseLocalized(title), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
            T(if (kind == "note") "Vazgeç" else "Kapat", "sel:")
        }
        when (kind) {
            "dict" -> {
                Text(stringResource(Res.string.reader_dictionary_definition), fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caption(stringResource(Res.string.reader_dictionary_source, 1, 2), Modifier.weight(1f))
                    T("Sonraki sözlük", "stub:Sonraki sözlük gösterilir")
                    T("Kitapta ara", "findsel")
                }
            }
            "foot" -> {
                Text(stringResource(Res.string.reader_footnote), fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                MirroredRow(Modifier.fillMaxWidth()) { T("Dipnotlar bölümüne git", "jump:305") }
            }
            else -> {
                var note by remember(state.i("r.book"), state.i("r.page")) { mutableStateOf("") }
                val sample = stringResource(Res.string.reader_sample_sentence)
                Caption("“$sample”")
                ReaderField(note, { note = it }, "Notunu yaz", Modifier.fillMaxWidth())
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(Res.string.reader_live_note_title), "liveOpen:$sample")
                    Spacer(Modifier.weight(1f))
                    T("Kaydet", "hl:line")
                }
            }
        }
    }
}

/**
 * Unobtrusive bottom Live Note Card (`02-canli-not-karti.png`) linking highlighted/lassoed passages
 * straight into the active Çalışma Defteri with keyboard OR BOOX dotted stylus scratchpad input.
 */
@OptIn(ExperimentalComposeUiApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun LiveNoteCard(state: UiState, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    val notebooks = state.studyNotebooks()
    val activeId = state.s("notes.active").ifEmpty { notebooks.firstOrNull()?.id.orEmpty() }
    val mode = state.s("r.live.mode", "text")
    val quote = state.s("r.live.quote")
    val page = state.i("r.live.page").takeIf { it > 0 } ?: state.i("r.page")
    val strokes = state.liveNoteInk()

    Column(
        modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .registerOverlayBounds("liveCard")
            .imePadding()
            .raisedBox(1.5.dp)
            .consumeBackgroundTaps()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("reader-live-note"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val phone = LocalWindowLayout.current.isPhoneWidth
        val target: @Composable () -> Unit = {
            if (notebooks.isNotEmpty()) {
                io.github.zaryob.fumiha.core.ui.NotebookPicker(
                    notebooks.map { it.id to it.title }, activeId, { dispatch("liveTarget:$it") }, fontSize = 14,
                )
            }
        }
        val heading: @Composable (Modifier) -> Unit = { place ->
            Text(stringResource(Res.string.reader_live_note_title), place, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        val save: @Composable () -> Unit = {
            T(stringResource(Res.string.reader_live_note_save), "liveSave", Modifier.heightIn(min = 48.dp),
                primary = true, horizontalPadding = 12.dp, fontSize = 15)
        }
        val leave: @Composable () -> Unit = { B("close", "Vazgeç", "liveClose", Modifier.size(48.dp), io = true) }
        if (phone) {
            // Beside the two buttons a phone broke the heading into three lines and left the
            // notebook's name three dots: the heading has the first row, the notebook the second.
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                heading(Modifier.weight(1f))
                leave()
            }
            target()
        } else {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    heading(Modifier)
                    target()
                }
                save()
                leave()
            }
        }

        if (quote.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(2.5.dp).height(34.dp).background(HighlightAmber.onThisScreen()))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "“$quote”",
                        color = Ink,
                        fontFamily = FontFamily.Serif,
                        fontSize = 14.sp,
                        maxLines = 2,
                    )
                    Text(
                        stringResource(Res.string.reader_page_number, page),
                        color = InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(Paper)
                .border(1.dp, if (tabletLayout()) partLine() else Ink)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReaderField(
                value = state.s("r.live.text"),
                onChange = { dispatch("liveText:$it") },
                label = stringResource(Res.string.reader_live_note_hint),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                singleLine = false,
            )
            // While a note card is open over it, that card's pad takes the pen.
            NoteInkPad(state, "live", strokes, active = state.s("r.tool.mode").isEmpty())

            // On a phone saving stands here, at the end of what is written; side by side where both fit.
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                T(stringResource(Res.string.reader_live_note_to_desk), "liveToSplit", icon = "split", horizontalPadding = 10.dp, fontSize = 14)
                if (phone) save()
            }
        }
    }
}

/** The pens whose line is more than its width: a grain, or a nib that swells. Older notes keep no pen and are drawn plain. */
private val noteTippedInk = setOf("brush", "pencil", "charcoal", "calligraphy", "calligraphyLeft")

/** Draws a note's writing on a pad of the size [pad], whose 176 dp form has the shape [plain]. */
private fun DrawScope.drawNoteInk(saved: List<Pair<DemoStroke, List<InkSample>>>, written: Float?, colour: Boolean, dark: Boolean, plain: Float,
    pad: Size = size) {
    // A note keeps the proportions it was written in: it lies at the top of a pad of another shape.
    val place = placeNoteInk(saved.map { (stroke, _) -> mapOf("paperAspect" to stroke.paperAspect, "pad" to written) },
        pad.width / pad.height.coerceAtLeast(1f), plain)
    val across = pad.width * place.share
    val down = if (place.asPad) pad.height else across / place.aspect
    saved.forEach { (stroke, samples) ->
        val inkColor = notebookInkShown(stroke.c, colour, dark, highlightsInGrey)
        val width = (stroke.w.takeIf { it > 0f }?.dp?.toPx() ?: LIVE_NOTE_INK_WIDTH.toPx()) * place.ink
        val pts = samples.map { Offset(it.x / READER_INK_WIDTH * across, it.y / READER_INK_HEIGHT * down) }
        if (pts.size == 1) drawCircle(inkColor, width / 2, pts.first())
        if (pts.size < 2) return@forEach
        // The tips that have a grain or a swelling of their own are drawn as a notebook's ink is, so
        // that a pencil, a charcoal or a brush stays that after the pen lifts.
        if (stroke.kind in noteTippedInk) {
            drawNotebookStroke(stroke.kind, stroke.c, width * READER_INK_WIDTH / across, samples, colour,
                READER_INK_WIDTH * size.width / across, READER_INK_HEIGHT * size.height / down,
                dash = stroke.dash, dark = dark, mono = highlightsInGrey)
            return@forEach
        }
        if (samples.any { it.pressure != null }) {
            drawPath(pressureOutline(pts.mapIndexed { i, p -> p to samples[i].pressure }, width), inkColor)
            return@forEach
        }
        // Curves through the midpoints, so handwriting stays round instead of angular.
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (idx in 1 until pts.size) {
                val prev = pts[idx - 1]
                val cur = pts[idx]
                quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
            }
            lineTo(pts.last().x, pts.last().y)
        }
        drawPath(path, inkColor, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The head of what was written by hand, small and only to look at, under a note that is being typed. */
@Composable
internal fun NoteInkGlance(state: UiState, prefix: String, strokes: List<DemoStroke>, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val written = state.notePadWritten(prefix)
    PaperTemplateSurface(template = "dot", modifier = modifier.clipToBounds()) {
        val dark = paperLook("dot").dark
        val saved = remember(strokes) { strokes.map { it to parseInkSamples(it.pts) } }
        // As wide as the pad was, at this width; what does not fit below the edge is cut.
        Canvas(Modifier.fillMaxSize()) { drawNoteInk(saved, written, state.color, dark, notePadShape(size.width, density), Size(size.width, size.width * 4f)) }
    }
}

/**
 * A handwriting pad with its pen bar, for the live note ("live") and the note card of a highlight
 * ("note"). Its ink is kept under that name; [active] says whether this pad is the one in front,
 * which the device's pen engine writes into. With [fill] the pad takes all the height it is given.
 */
@Composable
fun NoteInkPad(
    state: UiState, prefix: String, strokes: List<DemoStroke>, modifier: Modifier = Modifier, active: Boolean = true, fill: Boolean = false,
    /** False where the pad is only read: the writing is shown as it was kept, with no bar and no pen over it. */
    editable: Boolean = true,
) {
    val dispatch = LocalDispatch.current
    val density = LocalDensity.current.density
    val written = state.notePadWritten(prefix)
    BoxWithConstraints(modifier) {
        // The pen's panel opens only as tall as the card has room for above the pad: a taller one
        // ran past the card's edge and left the second row of colours half cut.
        val panelRoom = if (constraints.hasBoundedHeight) (maxHeight - NOTE_PAD_ROOM).coerceIn(180.dp, 420.dp) else 420.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The pad writes with the reader's pen in hand; its bar picks the pen and the eraser.
        val penTool = state.notePenTool()
        val penWidth = penToolWidth(penTool, state.i("r.pen.w", 3).toFloat())
        val penInkHex = notebookInkColor(penTool, state.s("r.pen.color", "#1E1D1B"))
        if (editable) NotePenBar(
            state, vertical = false, canUndo = state.canUndoPadInk(prefix) || strokes.isNotEmpty(), undoAction = "${prefix}UndoInk",
            hasInk = strokes.isNotEmpty(), clearAction = "${prefix}ClearInk", panelWidth = 360.dp, panelMaxHeight = panelRoom,
        )
        var padSize by remember { mutableStateOf(IntSize.Zero) }
        val livePad = LocalLiveNotePad.current
        var padBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        var padPlace by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        // Only the pad in front hands its place to the device's pen engine.
        LaunchedEffect(livePad, active, padBounds, padPlace) {
            if (livePad != null && active && padBounds != null) {
                livePad.prefix = prefix
                livePad.place = padPlace
                livePad.bounds = padBounds
            }
        }
        androidx.compose.runtime.DisposableEffect(livePad, active) {
            onDispose { if (livePad?.prefix == prefix) livePad.bounds = null }
        }
        val paper: @Composable (Dp) -> Unit = { height ->
            PaperTemplateSurface(
                template = "dot",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    // A thick stroke written at the pad's edge is cut there, not left over the card.
                    .clipToBounds()
                    // A sheet of paper lying on the card.
                    .then(if (tabletLayout()) Modifier.softRaise() else Modifier.border(1.dp, Ink))
                    // The device's pen engine writes straight into the pad once it knows where it is.
                    .onGloballyPositioned {
                        padPlace = androidx.compose.ui.geometry.Rect(it.positionInWindow(), it.size.toSize())
                        padBounds = it.boundsInWindow()
                    },
            ) {
                val dark = paperLook("dot").dark
                val saved = remember(strokes) { strokes.map { it to parseInkSamples(it.pts) } }
                Canvas(Modifier.fillMaxSize().onSizeChanged { padSize = it }) {
                    drawNoteInk(saved, written, state.color, dark, notePadShape(size.width, density))
                }
                if (editable && active && livePad?.nativePen != true) androidx.compose.runtime.key(prefix) {
                    LiveNoteInkSurface(penTool, notebookLiveInk(penTool, penInkHex, state.color, dark, highlightsInGrey), penWidth, dark) { samples, erasing ->
                        val pts = encodeInkSamples(samples)
                        val aspect = padSize.width.toFloat() / padSize.height.coerceAtLeast(1)
                        val shapes = "$aspect:${notePadShape(padSize.width.toFloat(), density)}"
                        if (erasing) {
                            val mode = state.eraseModeFor(penTool)
                            dispatch("${prefix}Erase:$mode:${penEraserRadius(mode).roundToInt()}:$pts:$shapes")
                        } else {
                            dispatch("${prefix}Ink:$penWidth:$penInkHex:$pts:$shapes:$penTool")
                        }
                    }
                }
            }
        }
        if (!fill) paper(LIVE_NOTE_PAD_HEIGHT) else BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            // An open panel of the pen's bar pushes the pad down and does not make it, and the writing, smaller.
            val tallest = remember(constraints.maxWidth, androidx.compose.ui.platform.LocalWindowInfo.current.containerSize) { intArrayOf(0) }
            tallest[0] = maxOf(tallest[0], constraints.maxHeight)
            Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) { paper(with(LocalDensity.current) { tallest[0].toDp() }) }
        }
        }
    }
}

@Composable
internal fun QuickSettings(state: UiState, modifier: Modifier) {
    val selected = state.strings("r.qb")
    val live = state.catalog != null
    if (live) {
        FloatingToolbarSettings(state, modifier)
        return
    }
    val byId = remember { quickTools.associateBy { it.key } }
    val rows = when (state.s("dev")) { "6" -> 4; "7.8" -> 5; "13.3" -> 7; else -> 6 }
    Column(modifier.fillMaxSize().background(Paper).testTag("reader-quick-settings")) {
        ReaderHeading(tr("Hızlı çubuk"), right = stringResource(Res.string.reader_quick_buttons, selected.size))
        val body = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        Column(if (live) body.verticalScroll(rememberScrollState()) else body,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (live) {
                SmallHeading("Çubuktakiler · çıkarmak için dokun")
                selected.mapNotNull(byId::get).forEachIndexed { index, tool ->
                    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T(tool.label, "qbt:${tool.key}", Modifier.weight(1f), icon = tool.icon)
                        T(stringResource(Res.string.tools_quick_earlier), "qbm:${tool.key}:-1", disabled = index == 0)
                        T(stringResource(Res.string.tools_quick_later), "qbm:${tool.key}:1", disabled = index == selected.lastIndex)
                    }
                }
            } else QuickToolSet("Çubuktakiler · çıkarmak için dokun", selected.mapNotNull(byId::get), rows, false)
            val available = quickTools.filter { it.key !in selected && (!live || it.key in liveReaderQuickTools) }
            QuickToolSet("Eklenebilecekler · eklemek için dokun", available, rows, selected.size >= 10)
        }
        Column(Modifier.fillMaxWidth().topRule().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong("Çubuğu göster", Modifier.width(128.dp))
                Toggle("r.quick", state.b("r.quick"), label = "Çubuğu göster")
                Spacer(Modifier.weight(1f))
                T("Varsayılana sıfırla", "qbreset")
            }
            LabeledSegment(state, "Görünüm stili", "r.qbStyle", "v" to "Dikey", "h" to "Yatay")
            LabeledSegment(state, "Boyut", "r.qbSize", "80" to "%80", "100" to "%100", "120" to "%120")
        }
    }
}

@Composable
private fun QuickToolSet(label: String, tools: List<Tool>, columns: Int, disabled: Boolean) {
    Column(Modifier.fillMaxWidth().background(Paper).border(1.dp, ruleColour()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallHeading(label)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            tools.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { B(it.icon, it.label, "qbt:${it.key}", Modifier.weight(1f), disabled = disabled) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Tall enough to write a line or two by hand without cramping. */
private val LIVE_NOTE_PAD_HEIGHT = 176.dp

/** What the pad keeps of the card's height under the pen's bar and its open panel. */
private val NOTE_PAD_ROOM = 200.dp

/** The shape of that pad on a card [width] pixels wide: the box a note's ink is kept in while it finds room there. */
fun notePadShape(width: Float, density: Float): Float = width / (LIVE_NOTE_PAD_HEIGHT.value * density).roundToInt()

val LIVE_NOTE_INK_WIDTH = 2.4.dp
