package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.QUICK_TOOL_LIMIT
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.liveReaderQuickTools
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** How many of the bar's buttons stand beside each other in its picture. */
private const val BAR_COLUMNS = 7

/**
 * The quick bar's settings on a phone: whether it opens, the bar itself as it stands, its size and
 * its lie, and under them every button that can still be added.
 */
@Composable
internal fun PhoneQuickBarPage(state: UiState, modifier: Modifier) {
    val chosen = state.strings("r.qb").filter { it in liveReaderQuickTools }
    val byKey = remember { quickTools.associateBy { it.key } }
    val full = chosen.size >= QUICK_TOOL_LIMIT
    Column(modifier.fillMaxSize().background(Paper).testTag("reader-quick-settings")) {
        MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val back = tr("Geri")
            Box(Modifier.size(48.dp).semantics { contentDescription = back }.eInkAlone().action("back"), contentAlignment = Alignment.Center) {
                Icon("back", Modifier.size(22.dp), Ink)
            }
            Text(stringResource(Res.string.reader_quick_title), Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp,
                fontWeight = FontWeight.Black, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.height(48.dp).action("qbreset").padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Words(stringResource(Res.string.reader_quick_reset), 15, 18, FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            BarSwitch(stringResource(Res.string.reader_quick_while_reading), "r.quick", state.b("r.quick"))
            Column(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Words(stringResource(Res.string.reader_quick_customize), 14, 18, FontWeight.Bold)
                if (chosen.isNotEmpty()) BarPicture(chosen.mapNotNull(byKey::get))
                Words(stringResource(Res.string.reader_quick_remove_note), 13, 18, FontWeight.Normal)
            }
            BarChoice(state, tr("Boyut"), "r.qbSize", 214, "80" to "%80", "100" to "%100", "120" to "%120")
            BarPlace(phoneQuickAtSide(state.s("r.qbStyle")))
            Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)) {
                Words(if (full) stringResource(Res.string.reader_quick_full, QUICK_TOOL_LIMIT) else stringResource(Res.string.reader_quick_add_hint),
                    14, 18, FontWeight.ExtraBold, Accent)
            }
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp)) {
                quickTools.filter { it.key !in chosen && it.key in liveReaderQuickTools }.chunked(4).forEach { tools ->
                    Row(Modifier.fillMaxWidth()) { repeat(4) { index -> AddCell(tools.getOrNull(index), full) } }
                }
            }
        }
    }
}

@Composable
private fun Words(text: String, size: Int, line: Int, weight: FontWeight, color: Color = Ink, align: TextAlign = TextAlign.Start) =
    Text(text, color = color, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFamily = UiFont, textAlign = align)

@Composable
private fun BarSwitch(label: String, path: String, on: Boolean) {
    val fill = if (on) Accent else InkTertiary
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).bottomRule(1.dp, Hairline)
            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(on) }
            .action("set:$path:${!on}", role = Role.Switch).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.weight(1f)) { Words(label, 16, 21, FontWeight.SemiBold) }
        Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
            drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
            drawCircle(Color.White, 12.dp.toPx(), Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
        }
    }
}

@Composable
private fun BarChoice(state: UiState, label: String, path: String, wide: Int, vararg options: Pair<String, String>) {
    val now = state.s(path)
    MirroredRow(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { Words(label, 16, 18, FontWeight.SemiBold) }
        Segment(options.map { (key, name) -> Choice(name, "set:$path:$key", now == key) }, Modifier.width(wide.dp))
    }
}

/** Where the bar is while a book is read: over the foot of the page, or along its side. */
@Composable
private fun BarPlace(atSide: Boolean) {
    MirroredRow(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { Words(stringResource(Res.string.reader_quick_place), 16, 18, FontWeight.SemiBold) }
        Segment(
            listOf(
                Choice(stringResource(Res.string.reader_quick_place_foot), "set:r.qbStyle:$PHONE_QUICK_FOOT", !atSide),
                Choice(stringResource(Res.string.reader_quick_place_side), "set:r.qbStyle:$PHONE_QUICK_SIDE", atSide),
            ),
            Modifier.width(150.dp).testTag("reader-quick-place"),
        )
    }
}

/** The bar's buttons in their order. A touch takes one off; held, it is carried to another place. */
@Composable
private fun BarPicture(tools: List<Tool>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columns = if (tools.size <= BAR_COLUMNS) tools.size.coerceAtLeast(5) else (tools.size + 1) / 2
    val cell = maxWidth / columns
    val high = 54.dp
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    var carried by remember { mutableStateOf<String?>(null) }
    var moved by remember { mutableStateOf(Offset.Zero) }
    Column(Modifier.border(1.5.dp, Ink)) {
        tools.chunked(columns).forEachIndexed { row, line ->
            Row {
                line.forEachIndexed { column, tool ->
                    val index = row * columns + column
                    val lifted = carried == tool.key
                    val label = tr(tool.label)
                    Box(
                        Modifier.size(width = cell, height = high)
                            .drawBehind {
                                val hair = 1.dp.toPx()
                                if (column > 0) drawRect(Hairline, size = Size(hair, size.height))
                                if (row > 0) drawRect(Hairline, size = Size(size.width, hair))
                            }
                            .then(if (lifted) Modifier.offset { IntOffset(moved.x.roundToInt(), moved.y.roundToInt()) }.background(Paper).border(2.dp, Ink) else Modifier)
                            .pointerInput(tool.key, columns, tools.size, index) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { carried = tool.key; moved = Offset.Zero },
                                    onDragEnd = {
                                        val target = (index + (moved.x / cell.toPx()).roundToInt() + columns * (moved.y / high.toPx()).roundToInt())
                                            .coerceIn(0, tools.lastIndex)
                                        carried = null
                                        if (target != index) dispatch("qbmove:${tool.key}:$target")
                                    },
                                    onDragCancel = { carried = null },
                                ) { change, amount ->
                                    change.consume()
                                    moved += amount
                                }
                            }
                            .semantics { contentDescription = label }.action("qbt:${tool.key}"),
                        contentAlignment = Alignment.Center,
                    ) { Icon(tool.icon, Modifier.size(22.dp), Ink) }
                }
            }
        }
    }
}

/** A button that can be put on the bar: its icon over its name. */
@Composable
private fun RowScope.AddCell(tool: Tool?, full: Boolean) {
    if (tool == null) return Box(Modifier.weight(1f))
    val label = tr(tool.label)
    val tint = if (full) DisabledInk else Ink
    Column(
        Modifier.weight(1f).heightIn(min = 70.dp).semantics { contentDescription = label }.action("qbt:${tool.key}", enabled = !full)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(tool.icon, Modifier.size(22.dp), tint)
        Text(label, color = tint, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
