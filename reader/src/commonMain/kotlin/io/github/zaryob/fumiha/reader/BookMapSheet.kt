package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.tools_book_map_title
import io.github.zaryob.fumiha.reader.resources.tools_close
import io.github.zaryob.fumiha.reader.resources.tools_export_open_file
import io.github.zaryob.fumiha.reader.resources.tools_export_saved_named
import io.github.zaryob.fumiha.reader.resources.tools_map_annotations
import io.github.zaryob.fumiha.reader.resources.tools_map_bookmark
import io.github.zaryob.fumiha.reader.resources.tools_map_go_back
import io.github.zaryob.fumiha.reader.resources.tools_map_highlight
import io.github.zaryob.fumiha.reader.resources.tools_map_ink
import io.github.zaryob.fumiha.reader.resources.tools_map_note
import io.github.zaryob.fumiha.reader.resources.tools_map_page
import io.github.zaryob.fumiha.reader.resources.tools_map_page_span
import io.github.zaryob.fumiha.reader.resources.tools_map_pages
import io.github.zaryob.fumiha.reader.resources.tools_map_percent
import io.github.zaryob.fumiha.reader.resources.tools_map_position
import io.github.zaryob.fumiha.reader.resources.tools_map_section
import io.github.zaryob.fumiha.reader.resources.tools_map_single_page
import io.github.zaryob.fumiha.reader.resources.tools_map_visited
import io.github.zaryob.fumiha.reader.resources.tools_pdf_browser
import io.github.zaryob.fumiha.core.ui.BlackSlider
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.touchSize
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.SliderMarker
import io.github.zaryob.fumiha.core.ui.SliderMarkerShape
import io.github.zaryob.fumiha.core.ui.T
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

private const val BOOK_MAP_FLOW_SLOTS = 100

enum class SharedMapMark { SECTION, PAGES, BOOKMARK, HIGHLIGHT, NOTE, INK }

data class SharedBookMapEntry(
    val kind: SharedMapMark,
    val progress: Double,
    val page: Int,
    val label: String = "",
    val endPage: Int = page,
)

data class SharedBookMapSnapshot(
    val title: String,
    val progress: Int,
    val page: Int,
    val pages: Int,
    val epub: Boolean,
    val canReturn: Boolean,
    val entries: List<SharedBookMapEntry>,
    val visited: List<IntRange>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedBookMap(snapshot: SharedBookMapSnapshot, dispatch: (String) -> Unit) {
    val value = if (snapshot.epub) snapshot.progress else snapshot.page
    val start = if (snapshot.epub) 0 else 1
    val end = if (snapshot.epub) 100 else snapshot.pages.coerceAtLeast(1)
    val slots = if (snapshot.epub) BOOK_MAP_FLOW_SLOTS else snapshot.pages.coerceAtLeast(1)
    var preview by remember { mutableStateOf<Int?>(null) }
    val visibleValue = preview ?: value
    val coverage = remember(snapshot.visited, slots) {
        snapshot.visited.map { it.first.toDouble() / slots..(it.last + 1).toDouble() / slots }
    }
    val markers = remember(snapshot.entries, snapshot.epub) {
        snapshot.entries.map { entry ->
            val shape = when (entry.kind) {
                SharedMapMark.SECTION, SharedMapMark.PAGES -> SliderMarkerShape.LINE
                SharedMapMark.BOOKMARK -> SliderMarkerShape.DIAMOND
                SharedMapMark.NOTE, SharedMapMark.HIGHLIGHT, SharedMapMark.INK -> SliderMarkerShape.DOT
            }
            SliderMarker(if (snapshot.epub) entry.progress * 100 else entry.page.toDouble(), shape)
        }.distinct()
    }
    val shapes = remember(markers) { markers.mapTo(mutableSetOf()) { it.shape } }
    val activeIndex = remember(snapshot) {
        snapshot.entries.indexOfLast {
            (it.kind == SharedMapMark.SECTION || it.kind == SharedMapMark.PAGES) &&
                if (snapshot.epub) it.progress <= snapshot.progress / 100.0 else it.page <= snapshot.page
        }.coerceAtLeast(0)
    }

    Dialog(onDismissRequest = { dispatch("closeBookMap") }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        if (selectionMenuIsSheet()) {
            PhoneBookMap(snapshot, dispatch)
            return@Dialog
        }
        Column(
            Modifier.fillMaxSize().background(Paper).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(Res.string.tools_book_map_title),
                        color = Ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = TitleFont,
                    )
                    Text(snapshot.title, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                T(stringResource(Res.string.tools_close), "closeBookMap")
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (snapshot.epub) stringResource(Res.string.tools_map_percent, visibleValue)
                    else stringResource(Res.string.tools_map_page, visibleValue, snapshot.pages),
                    Modifier.weight(1f),
                    color = Ink,
                    fontWeight = FontWeight.Bold,
                )
                if (snapshot.canReturn) T(stringResource(Res.string.tools_map_go_back), "bookMapReturn")
                if (!snapshot.epub) T(stringResource(Res.string.tools_pdf_browser), "pdfPreview:4")
            }
            BlackSlider(
                value = visibleValue.toDouble(),
                min = start.toDouble(),
                max = end.toDouble(),
                step = 1.0,
                label = stringResource(Res.string.tools_map_position),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                onValueChange = { preview = it.roundToInt() },
                onValueCommit = { target ->
                    preview = null
                    if (target != null && target.roundToInt() != value) dispatch("bookMapSeek:${target.roundToInt()}")
                },
                covered = coverage,
                markers = markers,
            )
            if (shapes.isNotEmpty() || coverage.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (SliderMarkerShape.LINE in shapes) MapLegend("│", stringResource(Res.string.tools_map_section))
                    if (SliderMarkerShape.DIAMOND in shapes) MapLegend("◆", stringResource(Res.string.tools_map_bookmark))
                    if (SliderMarkerShape.DOT in shapes) MapLegend("●", stringResource(Res.string.tools_map_annotations))
                    if (coverage.isNotEmpty()) MapLegend("━", stringResource(Res.string.tools_map_visited))
                }
            }
            HorizontalDivider(color = ruleColour())
            val list = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
                itemsIndexed(snapshot.entries) { index, entry ->
                    val kind = when (entry.kind) {
                        SharedMapMark.SECTION -> Res.string.tools_map_section
                        SharedMapMark.PAGES -> Res.string.tools_map_pages
                        SharedMapMark.BOOKMARK -> Res.string.tools_map_bookmark
                        SharedMapMark.HIGHLIGHT -> Res.string.tools_map_highlight
                        SharedMapMark.NOTE -> Res.string.tools_map_note
                        SharedMapMark.INK -> Res.string.tools_map_ink
                    }
                    val label = when (entry.kind) {
                        SharedMapMark.PAGES -> stringResource(Res.string.tools_map_page_span, entry.page, entry.endPage)
                        else -> entry.label.ifBlank { stringResource(kind) }
                    }
                    val location = if (snapshot.epub) stringResource(Res.string.tools_map_percent, (entry.progress * 100).roundToInt())
                    else stringResource(Res.string.tools_map_single_page, entry.page)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clickable { dispatch("bookMapEntry:$index") }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                    ) {
                        Text(label, color = Ink, maxLines = 3, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        if (entry.kind != SharedMapMark.PAGES) {
                            Text(stringResource(kind) + " · " + location, color = Ink, fontSize = 14.sp)
                        }
                    }
                    HorizontalDivider(color = ruleColour())
                }
            }
        }
    }
}

@Composable
private fun MapLegend(symbol: String, label: String) {
    Text("$symbol $label", color = Ink, fontSize = 14.sp)
}

@Composable
fun SharedExportedFileBanner(
    fileName: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** How high over the window's foot it stands in a tablet's reader; null everywhere else. */
    tabletFoot: Dp? = null,
) {
    if (selectionMenuIsSheet()) {
        // The strip goes away by itself; the file stays where it was saved.
        androidx.compose.runtime.LaunchedEffect(fileName) {
            kotlinx.coroutines.delay(NOTICE_INFO_MS)
            onDismiss()
        }
        PhoneNotice(stringResource(Res.string.tools_export_saved_named, fileName), modifier.padding(bottom = 56.dp),
            io.github.zaryob.fumiha.core.ui.tr("Aç") to onOpen)
        return
    }
    Row(
        modifier
            // Above the menu's strip and the pages' status lines, never over their words.
            .padding(start = 16.dp, end = 16.dp, bottom = tabletFoot ?: 108.dp)
            .widthIn(max = 520.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(if (tabletLayout()) Modifier.background(PaperTint) else Modifier.background(Paper).border(1.5.dp, Ink, RoundedCornerShape(10.dp)))
            .then(when {
                tabletFoot == null -> Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                // On e-ink a frame parts it from the page or the list it lies on.
                else -> Modifier.registerOverlayBounds("exportedNotice").then(if (castsShadow) Modifier else Modifier.border(1.5.dp, Ink, RoundedCornerShape(10.dp)))
                    .consumeBackgroundTaps().padding(horizontal = 13.4.dp, vertical = 7.35.dp)
            }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(Res.string.tools_export_saved_named, fileName),
            Modifier.weight(1f),
            color = Ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            // A long name takes a second line there, or the word that says what happened to the file is cut off.
            maxLines = if (tabletFoot == null) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .heightIn(min = touchSize(40.dp))
                .clip(RoundedCornerShape(6.dp))
                .then(if (tabletLayout()) Modifier else Modifier.border(1.dp, Ink, RoundedCornerShape(6.dp)))
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(Res.string.tools_export_open_file), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier
                .heightIn(min = touchSize(40.dp))
                .clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onDismiss)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(Res.string.tools_close), color = io.github.zaryob.fumiha.core.ui.InkSecondary, fontSize = 13.sp)
        }
    }
}
