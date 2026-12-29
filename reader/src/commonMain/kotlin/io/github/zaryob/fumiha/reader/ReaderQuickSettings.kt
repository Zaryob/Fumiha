package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.reader.resources.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.QUICK_TOOL_LIMIT
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.liveReaderQuickTools
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.Toggle
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.tr
import kotlin.math.roundToInt

private val CellHeight = 92.dp
private val CellMinWidth = 96.dp

/**
 * The floating tool bar's settings, laid out like the device's own: the buttons on the bar, which
 * a tap removes and a held drag reorders, and below them every button that can be added.
 */
@Composable
internal fun FloatingToolbarSettings(state: UiState, modifier: Modifier) {
    if (phoneReader()) return PhoneQuickBarPage(state, modifier)
    val selected = state.strings("r.qb").filter { it in liveReaderQuickTools }
    val byId = remember { quickTools.associateBy { it.key } }
    val full = selected.size >= QUICK_TOOL_LIMIT
    Column(modifier.fillMaxSize().background(Paper).testTag("reader-quick-settings")) {
        ReaderHeading(stringResource(Res.string.reader_quick_title))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingRow(stringResource(Res.string.reader_quick_enable)) {
                Toggle("r.quick", state.b("r.quick"), label = stringResource(Res.string.reader_quick_enable))
            }
            LabeledSegment(state, "Boyut", "r.qbSize", "80" to "%80", "100" to "%100", "120" to "%120")
            LabeledSegment(state, "Görünüm stili", "r.qbStyle", "v" to "Dikey", "h" to "Yatay")
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(Res.string.reader_quick_customize), Modifier.weight(1f), color = Ink, fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold)
                T(stringResource(Res.string.reader_quick_reset), "qbreset", horizontalPadding = 12.dp, fontSize = 14)
            }
            ToolGridBox(
                title = stringResource(Res.string.reader_quick_remove_hint),
                tools = selected.mapNotNull(byId::get),
                reorder = true,
                disabled = false,
            )
            ToolGridBox(
                title = if (full) stringResource(Res.string.reader_quick_full, QUICK_TOOL_LIMIT)
                else stringResource(Res.string.reader_quick_add_hint),
                tools = quickTools.filter { it.key !in selected && it.key in liveReaderQuickTools },
                reorder = false,
                disabled = full,
            )
        }
    }
}

@Composable
private fun SettingRow(label: String, trailing: @Composable () -> Unit) {
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp)
        trailing()
    }
}

@Composable
private fun ToolGridBox(title: String, tools: List<Tool>, reorder: Boolean, disabled: Boolean) {
    Column(
        Modifier.fillMaxWidth().border(1.5.dp, ruleColour()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = InkSecondary, fontSize = 14.sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = (maxWidth / CellMinWidth).toInt().coerceIn(3, 8)
            val cellWidth = maxWidth / columns
            val dispatch by rememberUpdatedState(LocalDispatch.current)
            var dragging by remember { mutableStateOf<String?>(null) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Column {
                tools.chunked(columns).forEachIndexed { row, items ->
                    Row(Modifier.fillMaxWidth()) {
                        items.forEachIndexed { column, tool ->
                            val index = row * columns + column
                            val lifted = dragging == tool.key
                            val drag = if (reorder) Modifier.pointerInput(tool.key, columns, tools.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragging = tool.key
                                        offset = Offset.Zero
                                    },
                                    onDragEnd = {
                                        val step = Offset(cellWidth.toPx(), CellHeight.toPx())
                                        val target = index + (offset.x / step.x).roundToInt() + columns * (offset.y / step.y).roundToInt()
                                        dragging = null
                                        offset = Offset.Zero
                                        val clamped = target.coerceIn(0, tools.lastIndex)
                                        if (clamped != index) dispatch("qbmove:${tool.key}:$clamped")
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        offset = Offset.Zero
                                    },
                                ) { change, amount ->
                                    change.consume()
                                    offset += amount
                                }
                            } else Modifier
                            ToolCell(
                                tool,
                                Modifier
                                    .width(cellWidth)
                                    .then(if (lifted) Modifier.offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) } else Modifier)
                                    .then(drag),
                                lifted = lifted,
                                disabled = disabled,
                            )
                        }
                    }
                }
                if (tools.isEmpty()) Spacer(Modifier.height(CellHeight / 2))
            }
        }
    }
}

@Composable
private fun ToolCell(tool: Tool, modifier: Modifier, lifted: Boolean, disabled: Boolean) {
    val label = tr(tool.label)
    val tint = if (disabled) DisabledInk else Ink
    Column(
        modifier
            .height(CellHeight)
            .then(if (lifted) Modifier.raisedBox(2.dp) else Modifier.background(Paper))
            .semantics { contentDescription = label }
            .action("qbt:${tool.key}", enabled = !disabled, role = Role.Button)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Icon(tool.icon, Modifier.size(28.dp), tint) }
        Text(label, color = tint, fontSize = 13.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
    }
}

