package io.github.zaryob.fumiha.prototype.reader

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import io.github.zaryob.fumiha.prototype.data.penToolWidth
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import androidx.compose.runtime.LaunchedEffect
import io.github.zaryob.fumiha.prototype.data.penEraseMode
import io.github.zaryob.fumiha.prototype.data.penEraserRadius
import io.github.zaryob.fumiha.prototype.ui.parsePaperInkColor
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.liveReaderQuickTools
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.HighlightAmber
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.SheetTopShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.Toggle
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import io.github.zaryob.fumiha.prototype.ui.tr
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
                .background(Paper)
                .border(1.5.dp, Ink)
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
                        .then(if (isSelected) Modifier.bottomRule(2.dp) else Modifier)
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
                    Box(Modifier.width(1.dp).height(48.dp).background(Ink))
                }
            }
            if (state.color) {
                Box(Modifier.width(1.dp).height(48.dp).background(Ink))
                highlightColors.take(3).forEachIndexed { idx, (label, fill, _) ->
                    val active = state.i("r.hlc") == idx
                    val swatchLabel = tr(label)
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
                                .then(if (active) Modifier.border(2.dp, Ink).padding(3.dp) else Modifier)
                                .size(width = 24.dp, height = 14.dp)
                                .background(fill)
                                .border(1.dp, Ink),
                        )
                    }
                }
            }
            Box(Modifier.width(1.dp).height(48.dp).background(Ink))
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
                    Box(Modifier.width(1.dp).height(48.dp).background(Ink))
                }
            }
        }
        if (style) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Paper)
                    .border(1.5.dp, Ink),
            ) {
                if (state.color) {
                    MirroredRow(Modifier.fillMaxWidth()) {
                        highlightColors.forEachIndexed { idx, (label, fill, _) ->
                            val selected = state.i("r.hlc") == idx
                            MirroredRow(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .background(Paper)
                                    .then(if (selected) Modifier.bottomRule(2.5.dp) else Modifier)
                                    .semantics { this.selected = selected }
                                    .action("set:r.hlc:$idx"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            ) {
                                Box(Modifier.size(width = 22.dp, height = 12.dp).background(fill).border(1.dp, Ink))
                                Text(tr(label), color = Ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                val color = if (state.color) state.highlightColors().third else Ink
                val fill = if (state.color) state.highlightColors().second else paperHighlight
                MirroredRow(Modifier.fillMaxWidth().let { if (state.color) it.topRule(1.dp) else it }) {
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

@Composable
internal fun SelectionCard(state: UiState, modifier: Modifier) {
    val kind = state.s("r.sel")
    ReaderCard(modifier.consumeBackgroundTaps().testTag("reader-card-$kind")) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val title = when (kind) {
                "dict" -> tr("uyku · isim")
                "foot" -> tr("Dipnot 1")
                else -> stringResource(R.string.reader_note_title, state.i("r.page"))
            }
            Text(title.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
            T(if (kind == "note") "Vazgeç" else "Kapat", "sel:")
        }
        when (kind) {
            "dict" -> {
                Text(stringResource(R.string.reader_dictionary_definition), fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caption(stringResource(R.string.reader_dictionary_source, 1, 2), Modifier.weight(1f))
                    T("Sonraki sözlük", "stub:Sonraki sözlük gösterilir")
                    T("Kitapta ara", "findsel")
                }
            }
            "foot" -> {
                Text(stringResource(R.string.reader_footnote), fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                MirroredRow(Modifier.fillMaxWidth()) { T("Dipnotlar bölümüne git", "jump:305") }
            }
            else -> {
                var note by remember(state.i("r.book"), state.i("r.page")) { mutableStateOf("") }
                val sample = stringResource(R.string.reader_sample_sentence)
                Caption("“$sample”")
                ReaderField(note, { note = it }, "Notunu yaz", Modifier.fillMaxWidth())
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(R.string.reader_live_note_title), "liveOpen:$sample")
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
@OptIn(ExperimentalComposeUiApi::class)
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
            .background(Paper)
            .border(1.5.dp, Ink)
            .consumeBackgroundTaps()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("reader-live-note"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.reader_live_note_title),
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (notebooks.isNotEmpty()) {
                    io.github.zaryob.fumiha.prototype.ui.NotebookPicker(
                        notebooks.map { it.id to it.title }, activeId, { dispatch("liveTarget:$it") }, fontSize = 14,
                    )
                }
            }
            T(stringResource(R.string.reader_live_note_save), "liveSave", Modifier.heightIn(min = 48.dp),
                selected = true, horizontalPadding = 12.dp, fontSize = 15)
            B("close", "Vazgeç", "liveClose", Modifier.size(48.dp), io = true)
        }

        if (quote.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(2.5.dp).height(34.dp).background(HighlightAmber))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "“$quote”",
                        color = Ink,
                        fontFamily = FontFamily.Serif,
                        fontSize = 14.sp,
                        maxLines = 2,
                    )
                    Text(
                        stringResource(R.string.reader_page_number, page),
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
                .border(1.dp, Ink)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReaderField(
                value = state.s("r.live.text"),
                onChange = { dispatch("liveText:$it") },
                label = stringResource(R.string.reader_live_note_hint),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                singleLine = false,
            )
            // While a note card is open over it, that card's pad takes the pen.
            NoteInkPad(state, "live", strokes, active = state.s("r.tool.mode").isEmpty())

            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(stringResource(R.string.reader_live_note_to_desk), "liveToSplit", icon = "split", horizontalPadding = 10.dp, fontSize = 14)
                Spacer(Modifier.weight(1f))

            }
        }
    }
}

/**
 * A handwriting pad with its pen bar, for the live note ("live") and the note card of a highlight
 * ("note"). Its ink is kept under that name; [active] says whether this pad is the one in front,
 * which the device's pen engine writes into.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NoteInkPad(state: UiState, prefix: String, strokes: List<DemoStroke>, modifier: Modifier = Modifier, active: Boolean = true) {
    val dispatch = LocalDispatch.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The pad writes with the reader's pen in hand; its bar picks the pen and the eraser.
        val penTool = state.s("r.pen.tool", "pen")
        val penWidth = penToolWidth(penTool, state.i("r.pen.w", 3).toFloat())
        val penInkHex = state.s("r.pen.color", "#1E1D1B").let { hex ->
            val rgb = hex.removePrefix("#").let { if (it.length == 3) it.map { c -> "$c$c" }.joinToString("") else it.takeLast(6) }
            if (penTool == "marker") "#66$rgb" else "#$rgb"
        }
        NotePenBar(
            state, vertical = false, canUndo = state.canUndoPadInk(prefix) || strokes.isNotEmpty(), undoAction = "${prefix}UndoInk",
            hasInk = strokes.isNotEmpty(), clearAction = "${prefix}ClearInk", panelWidth = 360.dp, panelMaxHeight = 420.dp,
        )
        val activePoints = remember { mutableStateListOf<Offset>() }
        // A line written on the pad stays on the pad: the card around it must not scroll instead.
        val keepGesture = remember { androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent() }
        var padSize by remember { mutableStateOf(IntSize.Zero) }
        val livePad = LocalLiveNotePad.current
        var padBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        // Only the pad in front hands its place to the device's pen engine.
        LaunchedEffect(livePad, active, padBounds) {
            if (livePad != null && active && padBounds != null) {
                livePad.prefix = prefix
                livePad.bounds = padBounds
            }
        }
        androidx.compose.runtime.DisposableEffect(livePad, active) {
            onDispose { if (livePad?.prefix == prefix) livePad.bounds = null }
        }
        PaperTemplateSurface(
            template = "dot",
            modifier = Modifier
                .fillMaxWidth()
                .height(LIVE_NOTE_PAD_HEIGHT)
                .border(1.dp, Ink)
                // The device's pen engine writes straight into the pad once it knows where it is.
                .onGloballyPositioned { padBounds = it.boundsInWindow() },
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { padSize = it }
                    .pointerInteropFilter(keepGesture) { event ->
                        val w = padSize.width.coerceAtLeast(1).toFloat()
                        val h = padSize.height.coerceAtLeast(1).toFloat()
                        val inkW = READER_INK_WIDTH.toFloat()
                        val inkH = READER_INK_HEIGHT.toFloat()
                        fun norm(px: Float, py: Float) = Offset(
                            (px / w * inkW).coerceIn(0f, inkW),
                            (py / h * inkH).coerceIn(0f, inkH),
                        )
                        // With the device's pen engine the stylus writes on its own, and the hand
                        // resting on the pad must not write at all.
                        if (active && livePad?.nativePen == true) {
                            return@pointerInteropFilter false
                        }
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                keepGesture(true)
                                activePoints.clear()
                                activePoints.add(norm(event.x, event.y))
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                // A move carries every sample since the last frame; all of them
                                // keep the line smooth instead of a few straight jumps.
                                for (h in 0 until event.historySize) {
                                    activePoints.add(norm(event.getHistoricalX(h), event.getHistoricalY(h)))
                                }
                                activePoints.add(norm(event.x, event.y))
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                activePoints.add(norm(event.x, event.y))
                                val pts = activePoints.joinToString(" ") { "${it.x.roundToInt()},${it.y.roundToInt()}" }
                                if (penTool == "eraser") {
                                    // A finger erases like the stylus: what the track crossed goes on lift.
                                    val mode = penEraseMode(state.s("r.pen.erase"))
                                    dispatch("${prefix}Erase:$mode:${penEraserRadius(mode).roundToInt()}:$pts")
                                } else if (activePoints.size > 1) {
                                    dispatch("${prefix}Ink:$penWidth:$penInkHex:$pts:${w / h}")
                                }
                                activePoints.clear()
                                true
                            }
                            MotionEvent.ACTION_CANCEL -> {
                                activePoints.clear()
                                true
                            }
                            else -> true
                        }
                    },
            ) {
                // Each stroke keeps the pen it was written with: its colour and its width.
                val savedPaths = strokes.map { s ->
                    Triple(s.pts.trim().split(' ').mapNotNull { raw ->
                        val p = raw.split(',')
                        val x = p.getOrNull(0)?.toFloatOrNull()
                        val y = p.getOrNull(1)?.toFloatOrNull()
                        if (x != null && y != null) Offset(x / READER_INK_WIDTH * size.width, y / READER_INK_HEIGHT * size.height) else null
                    }, parsePaperInkColor(s.c), s.w)
                } + if (activePoints.isNotEmpty()) {
                    listOf(Triple(activePoints.map { Offset(it.x / READER_INK_WIDTH * size.width, it.y / READER_INK_HEIGHT * size.height) },
                        // The eraser leaves a thin grey track until the lift, as the stylus does.
                        if (penTool == "eraser") Color(0x801E1D1B) else parsePaperInkColor(penInkHex),
                        if (penTool == "eraser") 2f else penWidth))
                } else emptyList()
                savedPaths.forEach { (pts, inkColor, inkWidth) ->
                    if (pts.size < 2) return@forEach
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
                    val width = inkWidth.takeIf { it > 0f }?.dp?.toPx() ?: LIVE_NOTE_INK_WIDTH.toPx()
                    drawPath(path, inkColor, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ZonesScreen(state: UiState, modifier: Modifier) {
    val selected = (state.value("zsel") as? Number)?.toInt()
    val zones = state.strings("zones")
    BoxWithConstraints(modifier.fillMaxSize().background(Paper).clipToBounds().testTag("reader-zones")) {
        val footerHeight = maxHeight * .32f
        if (state.catalog == null) FlowPage(state, Modifier.fillMaxSize(), preview = true)
        else PaperTemplateSurface(template = "blank", modifier = Modifier.fillMaxSize()) {}
        Column(Modifier.fillMaxSize().padding(top = 64.dp, bottom = footerHeight)) {
            repeat(3) { r ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(3) { c ->
                        val index = r * 3 + c
                        val active = index == selected
                        val localLabel = tr(zoneActions[zones.getOrNull(index)].orEmpty())
                        Box(Modifier.weight(1f).fillMaxHeight().testTag("zone-map-$index")
                            .semantics { this.selected = active }
                            .action("zsel:$index", role = Role.Button),
                            contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val w = 1.dp.toPx()
                                drawRect(Ink, Offset(w / 2, w / 2),
                                    Size(size.width - w, size.height - w),
                                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                            }
                            Text(localLabel, Modifier.background(Paper)
                                .border(if (active) 2.dp else 1.dp, Ink).padding(horizontal = 10.dp, vertical = 6.dp),
                                fontSize = 17.sp, color = Ink, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        ReaderHeading(tr("Dokunma bölgeleri"), Modifier.align(Alignment.TopCenter))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(footerHeight)
            .background(PaperLift).topRule().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong("Hazır mod")
                StateSegment(state, "zp", "classic" to "Klasik", "one" to "Tek el", "all" to "Her yer sonraki", "custom" to "Özel",
                    modifier = Modifier.weight(1f))
            }
            if (selected == null) {
                Caption(tr("Bir hücreye dokun, sonra o hücrenin eylemini seç. Sol el / sağ el ayarı haritayı aynalar."))
            } else {
                Text(stringResource(R.string.reader_zone_action, selected + 1).uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val actions = if (state.leftHand) zoneActions.entries.toList().asReversed() else zoneActions.entries
                    actions.forEach { (key, label) -> T(label, "zset:$key", selected = zones.getOrNull(selected) == key) }
                }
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
        ReaderHeading(tr("Hızlı çubuk"), right = stringResource(R.string.reader_quick_buttons, selected.size))
        val body = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        Column(if (live) body.verticalScroll(rememberScrollState()) else body,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (live) {
                SmallHeading("Çubuktakiler · çıkarmak için dokun")
                selected.mapNotNull(byId::get).forEachIndexed { index, tool ->
                    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T(tool.label, "qbt:${tool.key}", Modifier.weight(1f), icon = tool.icon)
                        T(stringResource(R.string.tools_quick_earlier), "qbm:${tool.key}:-1", disabled = index == 0)
                        T(stringResource(R.string.tools_quick_later), "qbm:${tool.key}:1", disabled = index == selected.lastIndex)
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
                Toggle("r.quick", state.b("r.quick"))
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
    Column(Modifier.fillMaxWidth().background(Paper).border(1.dp, Ink).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
val LIVE_NOTE_INK_WIDTH = 2.4.dp
