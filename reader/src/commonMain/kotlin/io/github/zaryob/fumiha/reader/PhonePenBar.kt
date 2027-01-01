package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.SlidingMark
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import io.github.zaryob.fumiha.core.ui.LocalEInk
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.FoldHalves
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.PEN_SLOT_MAX
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.LASSO_PATH
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.inkPath
import io.github.zaryob.fumiha.state.lassoCaught
import io.github.zaryob.fumiha.state.lassoCopyAction
import io.github.zaryob.fumiha.state.lassoEraseActions
import io.github.zaryob.fumiha.state.lassoLoop
import io.github.zaryob.fumiha.state.lassoNoteAction
import io.github.zaryob.fumiha.state.readerPenTips
import org.jetbrains.compose.resources.stringResource

/** The strip of the phone's pen bar along the foot or the head of the screen. */
internal val PhonePenStripHeight = 64.dp

/** The row of saved pens over that strip. */
private val PhonePenRowHeight = 50.dp

/** The saved pens as a column, beside a strip that stands up. */
private val PhonePenColumnWidth = 64.dp

/** How much of the page's foot the bar takes with its row of pens. */
internal val PhonePenRoom = PhonePenStripHeight + PhonePenRowHeight

/** The same where it is laid out now: on an opened phone the pens and the strip share one row. */
@Composable
internal fun phonePenRoom(): Dp = if (phoneOpened()) PhonePenStripHeight else PhonePenRoom

/** What the phone's pen bar shows and is told: the same for a book's page and for a notebook's. */
internal class PhonePen(
    val state: UiState,
    /** What is open over the strip: the pen's settings, the eraser's, the tools, or nothing. */
    val panel: String?,
    val undoAction: String,
    val redoAction: String?,
    val hasUndo: Boolean,
    val hasRedo: Boolean,
    val hasInk: Boolean,
    val clearAction: String,
    /** False while a notebook's Select or Text is in hand, so no pen is shown as the one in use. */
    val inHand: Boolean = true,
    /** The notebook's Select and Text, which stand among the tools there. */
    val head: (@Composable () -> Unit)? = null,
    /** What the bar is called to the pen engine, which keeps the ink off it. */
    val name: String = "penBar",
    val tool: String = state.s("r.pen.tool"),
    /** Takes a saved pen and opens its settings. */
    val openPen: (Int) -> Unit,
) {
    val notebook: Boolean get() = head != null
    val marking: Boolean get() = inHand && tool == MARKER
    val writing: Boolean get() = inHand && tool in readerPenTips && tool != MARKER
    val erasing: Boolean get() = inHand && tool == "eraser"
    /** Whether the tool in hand has a row of its own over the strip. */
    val hasRow: Boolean get() = !inHand || tool in readerPenTips || tool == "fill" || tool == "shapes" || tool == "lasso"
    val toolsOpen: Boolean get() = panel == "more" || panel == "dock"
}

private const val MARKER = "marker"

/** Where the bar stands on an upright phone: along the foot, unless it was sent elsewhere. */
internal fun phonePenDock(chosen: String, side: String): String = when (chosen) {
    "top" -> "top"
    "side" -> side
    else -> "bottom"
}

/** The two shortcuts follow saved positions, even when both pens have the same tip. */
internal fun phonePenPick(index: Int, count: Int): List<String> =
    if (index < count) listOf("penPreset:$index")
    else listOf("penPresetAdd", "penPresetTip:$MARKER", "set:r.pen.color:#D4A017", "penFold")

/** The chosen one's line: along the foot of a cell that lies, down the near edge of one that stands. */
internal fun Modifier.chosenLine(on: Boolean, line: Color, upright: Boolean = false, inset: Dp = 0.dp): Modifier =
    if (!on) this else drawBehind { chosenLine(line, upright, inset) }

private fun DrawScope.chosenLine(line: Color, upright: Boolean, inset: Dp = 0.dp) {
    val thick = 4.dp.toPx()
    if (upright) drawRect(line, Offset.Zero, Size(thick, size.height))
    else drawRect(line, Offset(inset.toPx(), size.height - thick), Size(size.width - inset.toPx() * 2, thick))
}

@Composable
internal fun phoneTipLabel(tip: String): String = when (tip) {
    "pen" -> stringResource(Res.string.reader_phone_pen_fountain_short)
    "ballpoint" -> stringResource(Res.string.reader_phone_pen_ballpoint_short)
    "charcoal" -> stringResource(Res.string.reader_phone_pen_charcoal_short)
    MARKER -> stringResource(Res.string.reader_pen_marker_short)
    else -> penTipLabel(tip)
}

internal fun phoneTipIcon(tip: String) = if (tip == MARKER) "highlighter" else penTipIcon(tip)

/** The words of the bar, across the screen or down its edge: undo and redo stand among them, so neither is looked for in a sheet. */
@Composable
internal fun PhonePenStrip(pen: PhonePen, upright: Boolean, modifier: Modifier = Modifier) {
    val state = pen.state
    val dispatch = LocalDispatch.current
    val count = state.penSlotCount()
    val inHand = when {
        pen.writing || pen.marking -> "slot-${pen.savedInHand()}"
        pen.erasing -> "eraser"
        else -> "tools"
    }
    val mark = rememberSlidingMark(inHand)
    val pale = paleCloth(Accent)
    val line = Accent
    val marked = { cell: String -> Modifier.slidingMark(mark, cell, inHand == cell) {
        drawRect(pale)
        chosenLine(line, upright)
    } }
    @Composable
    fun shortcut(index: Int, cell: Modifier) {
        val tip = if (index < count) state.penPreset(index).tool else MARKER
        val key = "slot-$index"
        val hex = if (index < count) state.penPreset(index).color else "#D4A017"
        PenStripCell(phoneTipIcon(tip), phoneTipLabel(tip), inHand == key,
            cell.then(marked(key)).testTag(if (index == 0) "phone-pen-pen" else "phone-pen-marker"),
            sample = penMarkColour(tip, hex, state.writtenInk(hex))) {
            if (pen.panel == "style" && index < count && index != state.i("r.pen.slot")) pen.openPen(index)
            else phonePenPick(index, count).forEach(dispatch)
        }
    }
    val eraserLabel = tr("Silgi")
    val undoLabel = tr("Geri al")
    val redoLabel = pen.redoAction?.let { stringResource(Res.string.reader_pen_redo) }
    val toolsLabel = stringResource(Res.string.reader_phone_pen_tools)
    val doneLabel = stringResource(Res.string.reader_pen_done)
    val cells = listOfNotNull<@Composable (Modifier) -> Unit>(
        { shortcut(0, it) },
        { shortcut(1, it) },
        { PenStripCell("eraser", eraserLabel, pen.erasing, it.then(marked("eraser")).testTag("phone-pen-eraser")) { dispatch("penTool:eraser") } },
        { PenStripCell("undo", undoLabel, false, it.testTag("phone-pen-undo"), enabled = pen.hasUndo) { dispatch(pen.undoAction) } },
        pen.redoAction?.let { redo -> { PenStripCell("redo", redoLabel.orEmpty(), false, it.testTag("phone-pen-redo"), enabled = pen.hasRedo) { dispatch(redo) } } },
        { PenStripCell("shapes", toolsLabel, pen.toolsOpen || inHand == "tools",
            it.then(marked("tools")).toolsOpenMark(pen.toolsOpen && inHand != "tools", line, pale, upright).testTag("phone-pen-tools")) { dispatch(if (pen.toolsOpen) "penFold" else "penSub:more") } },
        { PenStripCell("done", doneLabel, false, it.testTag("phone-pen-done")) { dispatch("pendone") } },
    )
    val tipLabels = phoneTipRows.flatten().map { phoneTipLabel(it) }
    val fixedLabels = listOfNotNull(eraserLabel, undoLabel, redoLabel, toolsLabel, doneLabel)
    val ground = modifier.background(PaperTint).consumeBackgroundTaps().testTag("reader-pen")
    // One fixed size for every word of the strip, measured across all possible nib names so changing a pen never resizes the bar.
    val density = LocalDensity.current
    if (upright) {
        val cellWidthPx = with(density) { (PhoneSideBarWidth - 4.dp).roundToPx() }
        val less = stripWordReduction(cellWidthPx, fixedLabels, tipLabels)
        CompositionLocalProvider(LocalStripWords provides less) {
            Column(ground.width(PhoneSideBarWidth).slidingMarkRow(mark)) { cells.forEach { it(Modifier.weight(1f).fillMaxWidth()) } }
        }
    } else {
        BoxWithConstraints(ground.fillMaxWidth().height(PhonePenStripHeight)) {
            val cellWidthPx = with(density) { (maxWidth / cells.size - 4.dp).roundToPx() }
            val less = stripWordReduction(cellWidthPx, fixedLabels, tipLabels)
            CompositionLocalProvider(LocalStripWords provides less) {
                Row(Modifier.fillMaxSize().slidingMarkRow(mark)) { cells.forEach { it(Modifier.weight(1f).fillMaxHeight()) } }
            }
        }
    }
}

/** How many sizes smaller the words of a strip are written, fixed for all possible pen names so nothing jumps. */
private val LocalStripWords = compositionLocalOf { 0 }

@Composable
private fun stripWordReduction(cellWidthPx: Int, fixedLabels: List<String>, tipLabels: List<String>): Int {
    if (cellWidthPx <= 0) return 0
    val measurer = rememberTextMeasurer()
    val maxSteps = 12 - SmallestCellWord
    for (less in 0 until maxSteps) {
        val fontSize = stripTextSize(12 - less)
        val singleStyle = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold, fontFamily = UiFont)
        val wrappedStyle = singleStyle.copy(lineHeight = stripTextSize(12 - less + 1))
        val fitsFixed = fixedLabels.all { label ->
            !measurer.measure(label, singleStyle, maxLines = 1, softWrap = false, constraints = Constraints(maxWidth = cellWidthPx)).hasVisualOverflow
        }
        val fitsTips = fitsFixed && tipLabels.all { label ->
            val wraps = label.contains(' ')
            !measurer.measure(
                label,
                if (wraps) wrappedStyle else singleStyle,
                maxLines = if (wraps) 2 else 1,
                softWrap = wraps,
                constraints = Constraints(maxWidth = cellWidthPx),
            ).hasVisualOverflow
        }
        if (fitsTips) return less
    }
    return maxSteps
}

private fun Modifier.toolsOpenMark(open: Boolean, line: Color, pale: Color, upright: Boolean): Modifier =
    (if (open && upright) background(pale) else this).chosenLine(open, line, upright)

@Composable
private fun PenStripCell(
    icon: String, label: String, chosen: Boolean, modifier: Modifier, enabled: Boolean = true, sample: Color? = null, onTouch: () -> Unit,
) {
    val less = LocalStripWords.current
    val wraps = sample != null && label.contains(' ')
    val ink = if (enabled) Ink else DisabledInk
    CellFrame(
        modifier.semantics { selected = chosen; contentDescription = label },
        gap = if (wraps) 2.dp else 4.dp, enabled = enabled, onTouch = onTouch,
    ) {
        Box(Modifier.height(26.dp), contentAlignment = Alignment.TopCenter) {
            Icon(icon, Modifier.size(if (sample == null) 24.dp else 21.dp), ink)
            if (sample != null) Box(Modifier.align(Alignment.BottomCenter)) { InkLine(sample, 22.dp) }
        }
        Box(Modifier.padding(horizontal = 2.dp)) {
            CellWord(label, ink, 12, chosen, lines = if (wraps) 2 else 1, less = less)
        }
    }
}

/**
 * What stands over the strip: the open panel, or the row that goes with the tool in hand. Nothing
 * while there is neither, as with the eraser out and its choices shut.
 */
@Composable
internal fun PhonePenAbove(
    pen: PhonePen, tallest: Dp, modifier: Modifier = Modifier, dock: String? = null,
    /** False where the row stands beside the strip and not over it. */
    row: Boolean = true,
) {
    val dispatch = LocalDispatch.current
    val open = pen.panel != null
    // The way back shuts what is open over the strip before it lays the pen down.
    if (open) PlatformBackHandler(overPage = false) { dispatch("penFold") }
    Column(modifier.fillMaxWidth()) {
        if (open) Column(
            Modifier.registerOverlayBounds("penPanel").fillMaxWidth().heightIn(max = tallest).background(Paper).consumeBackgroundTaps()
                .testTag("reader-pen-panel-${pen.panel}").verticalScroll(rememberScrollState()),
        ) {
            when (pen.panel) {
                "style" -> PhonePenStyle(pen)
                "eraser" -> PhonePenEraser(pen)
                "fill", "shapes" -> PhoneToolInk(pen)
                "lasso" -> Unit
                else -> PhoneToolSheet(pen, dock)
            }
        }
        if (row && pen.panel != "style" && pen.panel != "eraser" && !pen.toolsOpen) PhonePenRow(pen)
    }
}

/** The row that goes with the tool in hand: the saved pens, what the fill and the shapes draw in, or what the lasso caught. */
@Composable
private fun PhonePenRow(pen: PhonePen) {
    val ground = Modifier.fillMaxWidth().background(Paper).consumeBackgroundTaps()
    when {
        !pen.inHand -> pen.head?.let { head -> CompositionLocalProvider(LocalPhoneToolCells provides {}) { EvenRow(ground.height(60.dp)) { head() } } }
        pen.writing || pen.marking -> {
            val mark = rememberSlidingMark(pen.savedInHand())
            Row(ground.height(PhonePenRowHeight).horizontalScroll(rememberScrollState()).slidingMarkRow(mark).penBox().padding(start = 8.dp, end = 4.dp)) { SavedPens(pen, mark, upright = false) }
        }
        pen.tool == "fill" || pen.tool == "shapes" -> PhoneToolRow(pen, ground)
        pen.tool == "lasso" -> PhoneLassoRow(pen.state, ground.height(60.dp))
        else -> Unit
    }
}

/**
 * What can be done with a drawn lasso: it goes to the notebook, and the handwriting in it is written
 * once more or taken away. Until one is drawn there is only the note to begin and the tool to put down.
 */
@Composable
private fun PhoneLassoRow(state: UiState, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val penLink = LocalNotebookPen.current
    val drawn = state.lassoLoop().isNotEmpty()
    // The strokes are looked up again when touched: the page may have been written on or erased since.
    val holdsInk = remember(state.value(LASSO_PATH), state.list(inkPath(state.i("r.book"), state.inkSheet())), state.list(CARRIED_INK_PATH)) {
        lassoCopyAction(state.lassoCaught(pageTextHangs)) != null
    }
    Row(modifier) {
        val cell = Modifier.weight(1f)
        if (!drawn) PhoneToolCell("notes", stringResource(Res.string.reader_pen_lasso_capture), cell, action = "lassoNote")
        else {
            PhoneToolCell("notes", stringResource(Res.string.reader_sel_to_notebook), cell.testTag("phone-lasso-note"), action = state.lassoNoteAction())
            PhoneToolCell("copy", stringResource(Res.string.tools_copy_selection), cell.testTag("phone-lasso-copy"), enabled = holdsInk) {
                penLink?.wrote(PEN_ON_BOOK)
                lassoCopyAction(state.lassoCaught(pageTextHangs))?.let(dispatch)
                dispatch("lassoDrop")
            }
            PhoneToolCell("trash", stringResource(Res.string.scrap_delete), cell.testTag("phone-lasso-delete"), enabled = holdsInk) {
                penLink?.wrote(PEN_ON_BOOK)
                lassoEraseActions(state.lassoCaught(pageTextHangs)).forEach(dispatch)
                dispatch("lassoDrop")
            }
        }
        PhoneToolCell("close", stringResource(Res.string.reader_phone_pen_tool_leave_short), cell, action = "lassoCancel")
    }
}

/** The pen of a book's page, with what it is told by the reader. */
@Composable
internal fun bookPhonePen(state: UiState): PhonePen {
    val dispatch = LocalDispatch.current
    val steps = state.penSteps()
    return PhonePen(state, state.penPanel(), steps.undoAction, steps.redoAction, steps.hasUndo, steps.hasRedo, state.hasInk(), "clearink:page", openPen = {
        // A saved pen's own button opens its settings when that pen is out already.
        dispatch("penPreset:$it")
        dispatch("penPreset:$it")
    })
}

/**
 * The bar on a notebook's page: along the foot of the page, or down the edge of a phone on its
 * side. Its caller keeps a margin round the bar, which this one has no use for.
 */
@Composable
internal fun PhoneNotePenBar(pen: PhonePen, told: (String) -> Unit, modifier: Modifier, barModifier: Modifier) {
    val lying = phoneOnSide()
    CompositionLocalProvider(LocalDispatch provides told) {
        BoxWithConstraints(modifier.layout { part, room ->
            val margin = 8.dp.roundToPx()
            val laid = part.measure(room.copy(minWidth = 0, minHeight = 0, maxWidth = room.maxWidth + margin * 2, maxHeight = room.maxHeight + margin * 2))
            layout(laid.width - margin * 2, laid.height - margin * 2) { laid.place(-margin, -margin) }
        }) {
            val tallest = maxHeight
            if (lying) Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomEnd) {
                    PhonePenBeside(pen, minOf(tallest, PhoneSideSheetHeight), null, Modifier.fillMaxHeight(), alone = true)
                }
                PhonePenStrip(pen, upright = true, Modifier.registerOverlayBounds(pen.name).sideEdge(false).fillMaxHeight())
            } else PhonePenBar(pen, "bottom", tallest, barModifier = barModifier, docks = false)
        }
    }
}

/** Which of the saved pens is in hand, or null while something else is. */
private fun PhonePen.savedInHand(): Int? =
    state.i("r.pen.slot").takeIf { inHand && it in 0 until state.penSlotCount() && tool == state.penPreset(it).tool }

/** How far the pen in hand stands over the others in their row. */
private val PenInHandRise = 4.dp

/** How far a saved pen of a row is lifted: the one in hand by [PenInHandRise], and none at all on e-ink or in a column. */
internal fun savedPenRise(chosen: Boolean, upright: Boolean, eInk: Boolean): Dp = if (chosen && !upright && !eInk) PenInHandRise else 0.dp

/** The saved pens, each by its tip, its width and its colour, and the way to save one more. */
@Composable
internal fun SavedPens(pen: PhonePen, mark: SlidingMark, upright: Boolean, editing: Boolean = false) {
    val state = pen.state
    val eInk = LocalEInk.current
    val line = Accent
    val pale = paleCloth(line)
    val inHand = pen.savedInHand()
    val count = state.penSlotCount()
    for (index in 0 until count) {
        val preset = state.penPreset(index)
        val chosen = index == inHand
        val label = stringResource(Res.string.reader_pen_preset, index + 1)
        val detail = stringResource(Res.string.reader_pen_slot_state, penTipLabel(preset.tool), preset.width)
        val rise by animateDpAsState(savedPenRise(chosen && !editing, upright, eInk))
        Row(
            (if (upright) Modifier.fillMaxWidth().height(52.dp) else Modifier.width(62.dp).fillMaxHeight())
                .slidingMark(mark, index, chosen) {
                    drawRect(pale)
                    chosenLine(line, upright, inset = 6.dp)
                }
                .semantics { contentDescription = label; stateDescription = detail; selected = chosen }
                .testTag("phone-preset-$index")
                .then(if (editing) Modifier.pressed(!chosen) { pen.openPen(index) }
                      else Modifier.action("penPreset:$index", role = Role.Button).penComesOut(index))
                .offset { IntOffset(0, -rise.roundToPx()) },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(phoneTipIcon(preset.tool), Modifier.size(24.dp), Ink)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${preset.width}", color = Ink, fontSize = stripTextSize(12), lineHeight = stripTextSize(13), fontWeight = FontWeight.SemiBold,
                    fontFamily = UiFont, maxLines = 1)
                InkLine(penMarkColour(preset.tool, preset.color, state.writtenInk(preset.color)), 16.dp)
            }
        }
    }
    if (count < PEN_SLOT_MAX) {
        val add = stringResource(Res.string.reader_pen_add_slot)
        Box(
            (if (upright) Modifier.fillMaxWidth().height(52.dp) else Modifier.width(48.dp).fillMaxHeight()).semantics { contentDescription = add }
                .testTag("phone-preset-add").action("penPresetAdd", role = Role.Button).then(if (editing) Modifier else Modifier.penComesOut(count)),
            contentAlignment = Alignment.Center,
        ) { Icon("plus", Modifier.size(22.dp), Ink) }
    }
}

/** A short line in a pen's colour. White ink is ruled round, or nothing would be seen of it. */
@Composable
internal fun InkLine(color: Color, long: Dp) {
    val edge = Hairline
    Box(Modifier.size(long, 4.dp).background(color).then(if (color.isPale()) Modifier.drawBehind {
        drawRect(edge, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    } else Modifier))
}

/** The saved pens beside a strip that stands up; nothing where the tool in hand has no such row. */
@Composable
internal fun PhonePenColumn(pen: PhonePen, modifier: Modifier = Modifier) {
    val rule = Hairline
    if (!pen.writing && !pen.marking) return
    val mark = rememberSlidingMark(pen.savedInHand())
    Column(
        modifier.width(PhonePenColumnWidth).background(Paper).drawBehind { drawRect(rule, Offset.Zero, Size(1.dp.toPx(), size.height)) }
            .consumeBackgroundTaps().penBox().verticalScroll(rememberScrollState()).slidingMarkRow(mark).padding(vertical = 6.dp),
    ) { SavedPens(pen, mark, upright = true) }
}

/** The bar along the foot of an upright phone, or along its head: the strip at the edge, and what goes with it on the page's side. */
@Composable
internal fun PhonePenBar(
    pen: PhonePen, dock: String, tallest: Dp, modifier: Modifier = Modifier,
    /** Laid on the strip and its row alone, along the foot, for a page that is told how much of it they cover. */
    barModifier: Modifier = Modifier,
    /** False where the bar has only one place to stand. */
    docks: Boolean = true,
) {
    val room = tallest - PhonePenStripHeight - 24.dp
    if (dock == "top") Column(
        modifier.fillMaxWidth().registerOverlayBounds(pen.name).penBarSlides(PenBarSide.TOP).fallenEdge().background(PaperTint)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
    ) {
        PenStripWithRow(pen)
        PhonePenAbove(pen, room, dock = dock.takeIf { docks }, row = !phoneOpened())
    } else Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        // What the page keeps clear of is the same whatever is open: it does not move as a sheet comes and goes.
        Spacer(Modifier.fillMaxWidth().height(phonePenRoom() + roundCornerRoom()).then(barModifier))
        Column(Modifier.fillMaxWidth().registerOverlayBounds(pen.name).penBarSlides(PenBarSide.BOTTOM).risenEdge()) {
            PhonePenAbove(pen, room, dock = dock.takeIf { docks }, row = !phoneOpened())
            PenStripWithRow(pen, roundCornerRoom())
        }
    }
}

/** The strip across an upright phone, and on an opened one what goes with it before the fold and the strip after it. */
@Composable
private fun PenStripWithRow(pen: PhonePen, corner: Dp = 0.dp) {
    val strip = @Composable { PhonePenStrip(pen, upright = false, Modifier.background(PaperTint).padding(bottom = corner)) }
    if (!phoneOpened()) return strip()
    FoldHalves(
        Modifier.background(Paper),
        first = {
            Box(Modifier.fillMaxWidth().height(PhonePenStripHeight), contentAlignment = Alignment.Center) { PhonePenRow(pen) }
        },
        second = strip,
    )
}

/** The bar down one edge of an upright phone, with its saved pens and its sheets on the page's side. */
@Composable
internal fun PhonePenUpright(pen: PhonePen, dock: String, tallest: Dp, modifier: Modifier = Modifier) {
    val left = dock == "left"
    val strip = @Composable { PhonePenStrip(pen, upright = true, Modifier.registerOverlayBounds(pen.name).sideEdge(left).height(minOf(tallest, 432.dp))) }
    val from = if (left == (LocalLayoutDirection.current == LayoutDirection.Ltr)) PenBarSide.LEFT else PenBarSide.RIGHT
    // Only the bar at the edge has to go out of sight; an open sheet lies across the whole page.
    val travel = (PhoneSideBarWidth + PhonePenColumnWidth + 24.dp).takeIf { pen.panel == null }
    Row(modifier.fillMaxWidth().penBarSlides(from, travel), verticalAlignment = Alignment.CenterVertically) {
        if (left) strip()
        Box(Modifier.weight(1f), contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd) {
            // Over the middle of the page it has no edge of the screen to lie against, so it is ruled round.
            if (pen.panel != null || pen.hasRow) Box(Modifier.border(1.dp, Hairline)) { PhonePenBeside(pen, tallest, dock) }
        }
        if (!left) strip()
    }
}

/** What goes with a strip that stands up: the saved pens or active drawing controls beside it, full settings across the page. */
@Composable
internal fun PhonePenBeside(
    pen: PhonePen, tallest: Dp, dock: String?, column: Modifier = Modifier,
    /** The strip stands in the place of the screen's own bar, so only what goes with it comes and goes, out from under it. */
    alone: Boolean = false,
) {
    val from = if (LocalLayoutDirection.current == LayoutDirection.Rtl) PenBarSide.LEFT else PenBarSide.RIGHT
    if (pen.panel == null && (pen.writing || pen.marking)) PhonePenColumn(pen, column.registerOverlayBounds("penPanel").then(if (alone) Modifier.penBarSlides(from, tucked = true) else Modifier))
    else if (pen.panel == null && pen.inHand && pen.tool in listOf("shapes", "fill")) {
        PhoneToolRow(pen, column.width(PhonePenColumnWidth).registerOverlayBounds("penPanel")
            .background(Paper).consumeBackgroundTaps().verticalScroll(rememberScrollState()), upright = true)
    } else if (pen.panel != null || pen.hasRow) PhonePenAbove(pen, tallest, (if (alone) Modifier.penBarSlides(PenBarSide.BOTTOM) else Modifier).risenEdge(), dock)
}

/** The frame of any cell of the bar: a sign over its word, the whole of it to be touched. */
@Composable
internal fun CellFrame(
    modifier: Modifier, gap: Dp, enabled: Boolean = true, onTouch: () -> Unit, content: @Composable () -> Unit,
) = Column(
    modifier.pressed(enabled, onTouch), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
) { content() }

@Composable
internal fun CellWord(
    label: String, ink: Color, size: Int, chosen: Boolean = false, light: Boolean = false,
    /** How many sizes smaller the word is written, and what is told when it still does not fit its cell. */
    lines: Int = 1, less: Int = 0, onTight: (() -> Unit)? = null,
) {
    Text(
        label, color = ink, fontSize = stripTextSize(size - less), lineHeight = stripTextSize(size - less + if (lines > 1) 1 else 3), fontFamily = UiFont,
        fontWeight = if (chosen) FontWeight.Bold else if (light) FontWeight.Medium else FontWeight.SemiBold,
        maxLines = lines, softWrap = lines > 1, textAlign = TextAlign.Center,
        onTextLayout = { if (onTight != null && it.hasVisualOverflow && size - less > SmallestCellWord) onTight() },
    )
}

/** The smallest a word of the strip is written. */
private const val SmallestCellWord = 9
