package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.PEN_SLOT_MAX
import io.github.zaryob.fumiha.state.PEN_SLOT_MIN
import io.github.zaryob.fumiha.state.PEN_WIDTH_MAX
import io.github.zaryob.fumiha.state.PEN_WIDTH_MIN
import io.github.zaryob.fumiha.state.fountainPenNibs
import io.github.zaryob.fumiha.state.penEraseMode
import io.github.zaryob.fumiha.state.penShapes
import io.github.zaryob.fumiha.state.shapeLineStyles
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** Set where the notebook's Select and Text are drawn as cells of the phone's tools: what a touch on one does besides its own work. */
internal val LocalPhoneToolCells = compositionLocalOf<(() -> Unit)?> { null }

/** A colour that white paper would swallow. */
internal fun Color.isPale(): Boolean = luminance() > 0.82f

/** Touchable where it is enabled, as a button. */
internal fun Modifier.pressed(enabled: Boolean, onTouch: () -> Unit): Modifier = clickable(enabled = enabled, role = Role.Button, onClick = onTouch)

/** The tools of the pen: shapes, what is done beside them, the kinds of line, what the pen understands, and where its bar stands. */
@Composable
internal fun ColumnScope.PhoneToolSheet(pen: PhonePen, dock: String?) {
    val state = pen.state
    val dispatch = LocalDispatch.current
    val line = Accent
    val shape = state.penShape()
    val lying = phoneOnSide()
    // Five shapes and then four, each row sharing the whole width; on a phone on its side they all stand in one.
    val rows = if (lying) listOf(penShapes) else listOf(penShapes.take(5), penShapes.drop(5))
    rows.forEach { keys ->
        val mark = rememberSlidingMark(shape.takeIf { it in keys })
        ToolRowFrame(52.dp, mark) {
            keys.forEachIndexed { index, key ->
                val label = penShapeLabel(key)
                RuledCell(mark, key, index > 0, shape == key, line, label, Modifier.weight(1f).action("penShape:$key", role = Role.Button)) {
                    PenShapeGlyph(key, Ink, Modifier.size(25.dp))
                }
            }
        }
    }
    CompositionLocalProvider(LocalPhoneToolCells provides { dispatch("penFold") }) {
        EvenRow(Modifier.fillMaxWidth().height(60.dp).bottomRule(1.dp, Hairline)) {
            // The first touch on the page is the fill's own, so its colours wait for a touch on their dot.
            PhoneToolCell("fill", stringResource(Res.string.reader_phone_pen_fill_short), Modifier.testTag("phone-tool-fill"), pen.inHand && pen.tool == "fill") {
                dispatch("penTool:fill")
                dispatch("penFold")
            }
            if (pen.head != null) pen.head.invoke() else {
                PhoneToolCell("textbox", stringResource(Res.string.reader_phone_pen_text_short), Modifier, pen.tool == "textbox") {
                    dispatch("penTool:textbox")
                    dispatch("penFold")
                }
                PhoneToolCell("lasso", stringResource(Res.string.reader_pen_lasso), Modifier, pen.tool == "lasso") {
                    dispatch("penTool:lasso")
                    dispatch("penFold")
                }
            }
            if (pen.redoAction != null) PhoneToolCell("redo", stringResource(Res.string.reader_pen_redo), Modifier, enabled = pen.hasRedo, action = pen.redoAction)
        }
    }
    val dashMark = rememberSlidingMark(state.penDash())
    ToolRowFrame(50.dp, dashMark) {
        shapeLineStyles.forEachIndexed { index, style ->
            val label = lineStyleLabel(style)
            RuledCell(dashMark, style, index > 0, state.penDash() == style, line, label, Modifier.weight(1f).action("penDash:$style", role = Role.Button)) {
                LineStyleGlyph(style, Ink, Modifier.size(34.dp, 20.dp))
            }
        }
    }
    // These belong to a book's page; a notebook's pen has none of them.
    if (!pen.notebook) {
        PhoneSheetSwitch(stringResource(Res.string.reader_pen_palm_lock), "", state.penPalmLock(), "penPalm", Modifier.heightIn(min = 58.dp))
        PhoneSheetSwitch(stringResource(Res.string.reader_phone_pen_scribble_short), "", state.penScribbleErase(), "penScribbleErase", Modifier.heightIn(min = 58.dp))
        PhoneSheetSwitch(stringResource(Res.string.reader_phone_pen_circle_short), "", state.penCircleHighlight(), "penCircleHighlight", Modifier.heightIn(min = 58.dp))
        val shortcuts = shortcutEntries(state, penSupported = true, cell = 48.dp, penSection = true)
        if (shortcuts.isNotEmpty()) PhoneSheetPart(stringResource(Res.string.reader_quick_title)) {
            shortcuts.chunked(6).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { it() } } }
        }
    }
    if (dock != null) DockChoice(dock)
}

/** Where the bar stands, as one row of four. On a side it is the round button's side, so that is set with it. */
@Composable
private fun DockChoice(dock: String) {
    val dispatch = LocalDispatch.current
    val line = Accent
    Column(Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.reader_phone_pen_bar_place), color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        val mark = rememberSlidingMark(dock)
        Row(Modifier.fillMaxWidth().height(46.dp).background(PaperTint).slidingMarkRow(mark)) {
            listOf(
                "bottom" to Res.string.reader_phone_pen_bar_foot, "top" to Res.string.reader_phone_pen_bar_head,
                "left" to Res.string.reader_phone_pen_bar_left, "right" to Res.string.reader_phone_pen_bar_right,
            ).forEach { (key, name) ->
                val chosen = dock == key
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .slidingMark(mark, key, chosen) {
                            drawRect(paleCloth(line))
                            footLine(line, 4.dp)
                        }
                        .testTag("phone-pen-dock-$key").semantics { selected = chosen }.pressed(true) {
                            if (key == "left" || key == "right") {
                                dispatch(if (key == "left") "fab:0" else "fab:1")
                                dispatch("penDock:side")
                            } else dispatch("penDock:$key")
                            // The sheet shuts as the bar goes, whatever tool is in hand.
                            dispatch("penFold")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(name), color = Ink, fontSize = stripTextSize(15), lineHeight = stripTextSize(18), fontFamily = UiFont, maxLines = 1,
                        softWrap = false, fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ToolRowFrame(high: Dp, mark: SlidingMark, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(high).bottomRule(1.dp, Hairline).slidingMarkRow(mark), content = content)

/** One of a row of signs, ruled off from the one before it; the chosen one is underlined. */
@Composable
private fun RuledCell(mark: SlidingMark, key: String, ruled: Boolean, chosen: Boolean, line: Color, label: String, modifier: Modifier, sign: @Composable () -> Unit) {
    val rule = Hairline
    Box(
        modifier.fillMaxHeight().drawBehind { if (ruled) drawRect(rule, Offset.Zero, Size(1.dp.toPx(), size.height)) }.slidingMark(mark, key, chosen) { footLine(line, 4.dp) }
            .semantics { contentDescription = label; selected = chosen },
        contentAlignment = Alignment.Center,
    ) { sign() }
}

/** A tool as a sign over its word. */
@Composable
internal fun PhoneToolCell(
    icon: String, label: String, modifier: Modifier, chosen: Boolean = false, enabled: Boolean = true, action: String = "", onTouch: (() -> Unit)? = null,
) {
    val dispatch = LocalDispatch.current
    val ink = if (enabled) Ink else DisabledInk
    CellFrame(modifier.fillMaxHeight().chosenLine(chosen, Accent).semantics { selected = chosen; contentDescription = label }, gap = 5.dp, enabled = enabled,
        onTouch = onTouch ?: { dispatch(action) }) {
        Icon(icon, Modifier.size(22.dp), ink)
        CellWord(label, ink, 13, chosen)
    }
}

/** Lays whatever it is given side by side, each as wide as the next. */
@Composable
internal fun EvenRow(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { parts, constraints ->
    val wide = constraints.maxWidth
    val high = constraints.maxHeight
    val count = parts.size.coerceAtLeast(1)
    val edges = List(count + 1) { wide * it / count }
    val laid = parts.mapIndexed { index, part -> part.measure(Constraints.fixed(edges[index + 1] - edges[index], high)) }
    layout(wide, high) { laid.forEachIndexed { index, part -> part.placeRelative(edges[index], 0) } }
}

/** What the fill or the shapes are doing, the colour they draw in, and the way to lay them down. */
@Composable
internal fun PhoneToolRow(pen: PhonePen, modifier: Modifier) {
    val state = pen.state
    val dispatch = LocalDispatch.current
    val filling = pen.tool == "fill"
    val choose = stringResource(Res.string.reader_phone_pen_colour_choose)
    val leave = stringResource(Res.string.reader_phone_pen_tool_leave)
    val colour = state.writtenInk(state.s("r.pen.color", "#1E1D1B"))
    Row(modifier.height(52.dp).padding(start = 20.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!filling) PenShapeGlyph(state.penShape(), Ink, Modifier.size(26.dp))
        Text(if (filling) stringResource(Res.string.reader_phone_pen_fill_touch) else penShapeLabel(state.penShape()), Modifier.weight(1f), color = Ink,
            fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 2)
        Box(Modifier.size(48.dp).testTag("phone-tool-colour").semantics { contentDescription = choose }.pressed(true) { dispatch("penTool:${pen.tool}") },
            contentAlignment = Alignment.Center) { ColourDot(colour, 30.dp) }
        Box(Modifier.size(48.dp).semantics { contentDescription = leave }.pressed(true) { dispatch("penPreset:${state.i("r.pen.slot")}") },
            contentAlignment = Alignment.Center) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

@Composable
private fun ColourDot(colour: Color, wide: Dp) =
    Box(Modifier.size(wide).clip(CircleShape).background(colour).border(1.dp, if (colour.isPale()) Hairline else Color.Transparent, CircleShape))

/** The colour [hex] leaves on the page: without colours the dark grey and the white are still themselves. */
internal fun UiState.writtenInk(hex: String): Color = resolveDisplayInkColor(hex, color, nightMode = false)

/** What the shapes or the fill draw in: the width of the line, where there is a line, and the colour. */
@Composable
internal fun PhoneToolInk(pen: PhonePen) = Column(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)) {
    if (pen.tool != "fill") WidthRow(pen) else Box(Modifier.height(14.dp))
    Colours(pen)
}

/** The settings of the pen in hand: which saved one it is, its tip, its width and its colour. The highlighter shows a sample in place of the tips. */
@Composable
internal fun PhonePenStyle(pen: PhonePen) {
    val state = pen.state
    val slot = state.i("r.pen.slot")
    val rule = Hairline
    val removable = state.penSlotCount() > PEN_SLOT_MIN
    if (pen.marking) Box(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(Res.string.reader_pen_sample), Modifier.background(penMarkColour(pen.tool, state.s("r.pen.color"), state.writtenInk(state.s("r.pen.color"))).copy(alpha = .45f))
            .padding(horizontal = 22.dp, vertical = 4.dp), color = Ink, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
        if (removable) RemovePen(slot, Modifier.align(Alignment.CenterEnd))
    } else {
        SavedPenFrames(pen, removable)
        val tips = listOf(
            "pen" to stringResource(Res.string.reader_phone_pen_fountain_short), "ballpoint" to stringResource(Res.string.reader_phone_pen_ballpoint_short),
            "pencil" to penTipLabel("pencil"), "brush" to penTipLabel("brush"), "charcoal" to stringResource(Res.string.reader_phone_pen_charcoal_short),
        )
        // The square nibs are the fountain pen's own, chosen in the row under it.
        TipRow(tips) { pen.tool == it || (it == "pen" && pen.tool in fountainPenNibs) }
        if (pen.tool in fountainPenNibs) TipRow(
            fountainPenNibs.map { it to if (it == "pen") stringResource(Res.string.reader_phone_pen_nib_round) else penTipLabel(it) },
        ) { pen.tool == it }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(rule))
    WidthRow(pen)
    Colours(pen)
}

@Composable
private fun SavedPenFrames(pen: PhonePen, removable: Boolean) = Row(
    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val state = pen.state
    val line = Accent
    val slot = state.i("r.pen.slot")
    val count = state.penSlotCount()
    for (index in 0 until count) {
        val preset = state.penPreset(index)
        val label = stringResource(Res.string.reader_pen_preset, index + 1)
        Column(
            Modifier.weight(1f).height(48.dp).then(if (index == slot) Modifier.border(2.5.dp, line) else Modifier)
                .semantics { contentDescription = label; selected = index == slot }
                // The one framed is open already: a touch on it would shut its settings.
                .pressed(index != slot) { pen.openPen(index) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Icon(if (preset.tool == "marker") "highlighter" else penTipIcon(preset.tool), Modifier.size(24.dp), Ink)
            InkLine(penMarkColour(preset.tool, preset.color, state.writtenInk(preset.color)), 26.dp)
        }
    }
    if (count < PEN_SLOT_MAX) {
        val add = stringResource(Res.string.reader_pen_add_slot)
        Box(Modifier.weight(1f).height(48.dp).semantics { contentDescription = add }.action("penPresetAdd", role = Role.Button), contentAlignment = Alignment.Center) {
            Icon("plus", Modifier.size(22.dp), Ink)
        }
    }
    if (removable) RemovePen(slot, Modifier)
}

@Composable
private fun RemovePen(slot: Int, modifier: Modifier) =
    Box(modifier.height(48.dp).action("penPresetRemove:$slot", role = Role.Button).padding(start = 4.dp), contentAlignment = Alignment.CenterEnd) {
        Text(tr("Sil"), color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    }

@Composable
private fun TipRow(tips: List<Pair<String, String>>, chosen: (String) -> Boolean) {
    val line = Accent
    val rule = Hairline
    val dispatch = LocalDispatch.current
    val mark = rememberSlidingMark(tips.firstOrNull { chosen(it.first) }?.first, of = tips.map { it.first })
    Row(Modifier.fillMaxWidth().height(66.dp).drawBehind { drawRect(rule, size = Size(size.width, 1.dp.toPx())) }.slidingMarkRow(mark)) {
        tips.forEach { (tip, label) ->
            val on = chosen(tip)
            CellFrame(Modifier.weight(1f).fillMaxHeight().slidingMark(mark, tip, on) { footLine(line, 4.dp, inset = 4.dp) }.testTag("pen-tip-$tip").semantics { selected = on; contentDescription = label },
                gap = 5.dp, onTouch = { dispatch("penPresetTip:$tip") }) {
                Icon(penTipIcon(tip), Modifier.size(24.dp), Ink)
                CellWord(label, Ink, 12, on, light = true)
            }
        }
    }
}

/** The width of the line: its name, a slider, and the number it stands at. */
@Composable
private fun WidthRow(pen: PhonePen) {
    val state = pen.state
    val dispatch = LocalDispatch.current
    val committed = state.i("r.pen.w", 3).coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX)
    // What is dragged to is held here until the finger lifts, so only this row is drawn meanwhile.
    var draft by remember(state.i("r.pen.slot")) { mutableStateOf<Int?>(null) }
    val shown = draft ?: committed
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr("Kalınlık"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        PenWidthSlider(committed, shown, onPreview = { draft = it }, onCommit = { dispatch("set:r.pen.w:$it") }, Modifier.weight(1f), flat = Accent)
        Box(Modifier.width(20.dp), contentAlignment = Alignment.CenterEnd) {
            Text("$shown", color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, softWrap = false)
        }
    }
}

/** The colours as two rows of dots; the one in use has a ring round it. */
@Composable
private fun Colours(pen: PhonePen) {
    val state = pen.state
    val active = state.s("r.pen.color", "#1E1D1B")
    val ink = Ink
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        penColours(state).chunked(8).forEach { row ->
            Row(Modifier.fillMaxWidth().height(44.dp)) {
                row.forEach { (hex, name) ->
                    val on = active.equals(hex, ignoreCase = true) || (hex == "#1E1D1B" && active == "#000") || (hex == "#8C867C" && active == "#777")
                    val label = tr(name)
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = label; selected = on }.action("set:r.pen.color:$hex", role = Role.Button),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Box(Modifier.size(38.dp).border(2.dp, ink, CircleShape))
                        ColourDot(state.writtenInk(hex), if (on) 29.dp else 34.dp)
                    }
                }
            }
        }
    }
}

/** What the eraser takes away, and the way to clear the whole page, which is asked about first. */
@Composable
internal fun PhonePenEraser(pen: PhonePen) {
    val dispatch = LocalDispatch.current
    val mode = penEraseMode(pen.state.s("r.pen.erase"))
    var asking by remember { mutableStateOf(false) }
    if (asking && pen.hasInk) {
        val hint = if (pen.state.catalog != null) stringResource(Res.string.reader_pen_clear_undo_hint) else ""
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.reader_pen_clear_question), color = Ink, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont)
            if (hint.isNotEmpty()) Text(hint, color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
        }
        PhoneFootRow {
            PhoneFootButton(tr("Vazgeç"), main = false, tag = "reader-pen-clear-cancel") { asking = false }
            PhoneFootButton(stringResource(Res.string.reader_pen_clear_confirm), main = true, tag = "reader-pen-clear-confirm") {
                asking = false
                dispatch(pen.clearAction)
            }
        }
        return
    }
    EraserRow(stringResource(Res.string.reader_phone_pen_erase_stroke), stringResource(Res.string.reader_phone_pen_erase_stroke_note), mode == "stroke", "stroke")
    EraserRow(stringResource(Res.string.reader_phone_pen_erase_touched), "", mode == "partial", "partial")
    EraserRow(stringResource(Res.string.reader_phone_pen_erase_area), "", mode == "area", "area")
    val ink = if (pen.hasInk) Ink else DisabledInk
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("reader-pen-clear").pressed(pen.hasInk) { asking = true }.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon("trash", Modifier.size(22.dp), ink)
        Text(stringResource(Res.string.reader_phone_pen_erase_page), color = ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    }
}

@Composable
private fun EraserRow(label: String, note: String, chosen: Boolean, mode: String) {
    val line = Accent
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).background(if (chosen) paleCloth(line) else Paper).bottomRule(1.dp, Hairline)
            .then(if (chosen) Modifier.drawBehind { drawRect(line, size = Size(5.dp.toPx(), size.height)) } else Modifier)
            .semantics(mergeDescendants = true) { selected = chosen }.action("set:r.pen.erase:$mode", role = Role.RadioButton).padding(horizontal = 20.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold, fontFamily = UiFont)
            if (chosen && note.isNotEmpty()) Text(note, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
        }
        if (chosen) Icon("done", Modifier.size(22.dp), Ink)
    }
}
