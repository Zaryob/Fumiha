package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.pdf.R as PdfR

import io.github.zaryob.fumiha.reader.R as ReaderR
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.currentLook
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.core.ui.BlackSlider
import io.github.zaryob.fumiha.core.ui.SliderMarker
import io.github.zaryob.fumiha.core.ui.SliderMarkerShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.reader.SharedBookMap
import io.github.zaryob.fumiha.reader.SharedBookMapEntry
import io.github.zaryob.fumiha.reader.SharedBookMapSnapshot
import io.github.zaryob.fumiha.reader.SharedMapMark
import kotlin.math.roundToInt

internal enum class MapMark { SECTION, PAGES, BOOKMARK, HIGHLIGHT, NOTE, INK }

internal data class BookMapEntry(
    val kind: MapMark,
    val progress: Double,
    val page: Int,
    val label: String = "",
    val locator: EpubPlace? = null,
    val endPage: Int = page,
    val annotation: TextTarget? = null,
)

internal data class BookMapSnapshot(
    val title: String,
    val progress: Int,
    val page: Int,
    val pages: Int,
    val epub: Boolean,
    val canReturn: Boolean,
    val entries: List<BookMapEntry>,
    val visited: List<IntRange>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookMap(snapshot: BookMapSnapshot, dispatch: (String) -> Unit) {
    // On a phone the map is the shared page, set out as the reader's other pages are.
    if (io.github.zaryob.fumiha.reader.selectionMenuIsSheet()) {
        SharedBookMap(
            SharedBookMapSnapshot(snapshot.title, snapshot.progress, snapshot.page, snapshot.pages, snapshot.epub, snapshot.canReturn,
                snapshot.entries.map { SharedBookMapEntry(SharedMapMark.valueOf(it.kind.name), it.progress, it.page, it.label, it.endPage) },
                snapshot.visited),
            dispatch,
        )
        return
    }
    val value = if (snapshot.epub) snapshot.progress else snapshot.page
    val start = if (snapshot.epub) 0 else 1
    val end = if (snapshot.epub) 100 else snapshot.pages
    val slots = if (snapshot.epub) EPUB_COVERAGE_SLOTS else snapshot.pages
    var preview by remember { mutableStateOf<Int?>(null) }
    val visibleValue = preview ?: value
    val coverage = remember(snapshot.visited, slots) {
        snapshot.visited.map { it.first.toDouble() / slots..(it.last + 1).toDouble() / slots }
    }
    val markers = remember(snapshot.entries, snapshot.epub) {
        snapshot.entries.map { entry ->
            val shape = when (entry.kind) {
                MapMark.SECTION, MapMark.PAGES -> SliderMarkerShape.LINE
                MapMark.BOOKMARK -> SliderMarkerShape.DIAMOND
                MapMark.NOTE, MapMark.HIGHLIGHT, MapMark.INK -> SliderMarkerShape.DOT
            }
            SliderMarker(if (snapshot.epub) entry.progress * 100 else entry.page.toDouble(), shape)
        }.distinct()
    }
    val shapes = remember(markers) { markers.mapTo(mutableSetOf()) { it.shape } }
    val activeIndex = remember(snapshot) {
        snapshot.entries.indexOfLast {
            it.kind in setOf(MapMark.SECTION, MapMark.PAGES) &&
                if (snapshot.epub) it.progress <= snapshot.progress / 100.0 else it.page <= snapshot.page
        }.coerceAtLeast(0)
    }

    Dialog(onDismissRequest = { dispatch("closeBookMap") }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // The same paper and ink as the rest of the reader, not a white sheet of its own.
        Column(Modifier.fillMaxSize().background(io.github.zaryob.fumiha.core.ui.Paper).padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.tools_book_map_title), color = mapInk(), fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        fontFamily = io.github.zaryob.fumiha.core.ui.TitleFont)
                    Text(snapshot.title, color = mapInk(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                T(stringResource(ReaderR.string.tools_close), "closeBookMap")
            }
            // The position on the left, its actions on the right, all on one line.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (snapshot.epub) stringResource(R.string.tools_map_percent, visibleValue)
                    else stringResource(R.string.tools_map_page, visibleValue, snapshot.pages),
                    Modifier.weight(1f),
                    color = mapInk(), fontWeight = FontWeight.Bold,
                )
                if (snapshot.canReturn) T(stringResource(R.string.tools_map_go_back), "bookMapReturn")
                if (!snapshot.epub) T(stringResource(PdfR.string.tools_pdf_browser), "pdfPreview:4")
            }
            BlackSlider(
                visibleValue.toDouble(), start.toDouble(), end.toDouble(), 1.0,
                // Room at both ends, so the thumb is not cut by the screen edge at the first page.
                stringResource(R.string.tools_map_position), Modifier.fillMaxWidth().padding(horizontal = 12.dp),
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
                    if (SliderMarkerShape.LINE in shapes) MapLegend("│", stringResource(R.string.tools_map_section))
                    if (SliderMarkerShape.DIAMOND in shapes) MapLegend("◆", stringResource(R.string.tools_map_bookmark))
                    if (SliderMarkerShape.DOT in shapes) MapLegend("●", stringResource(R.string.tools_map_annotations))
                    if (coverage.isNotEmpty()) MapLegend("━", stringResource(R.string.tools_map_visited))
                }
            }
            HorizontalDivider(color = if (tabletLayout()) Hairline else mapRule())
            val list = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
                itemsIndexed(snapshot.entries) { index, entry ->
                    val kind = when (entry.kind) {
                        MapMark.SECTION -> R.string.tools_map_section
                        MapMark.PAGES -> R.string.tools_map_pages
                        MapMark.BOOKMARK -> R.string.tools_map_bookmark
                        MapMark.HIGHLIGHT -> R.string.tools_map_highlight
                        MapMark.NOTE -> R.string.tools_map_note
                        MapMark.INK -> R.string.tools_map_ink
                    }
                    val label = when (entry.kind) {
                        MapMark.PAGES -> stringResource(R.string.tools_map_page_span, entry.page, entry.endPage)
                        else -> entry.label.ifBlank { stringResource(kind) }
                    }
                    val location = if (snapshot.epub) stringResource(R.string.tools_map_percent, (entry.progress * 100).roundToInt())
                    else stringResource(PdfR.string.tools_map_single_page, entry.page)
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable { dispatch("bookMapEntry:$index") }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                    ) {
                        Text(label, color = mapInk(), maxLines = 3, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        if (entry.kind != MapMark.PAGES) {
                            Text(stringResource(kind) + " · " + location, color = mapInk(), fontSize = 14.sp)
                        }
                    }
                    HorizontalDivider(color = if (tabletLayout()) Hairline else mapRule())
                }
            }
        }
    }
}

@Composable
private fun MapLegend(symbol: String, label: String) {
    Text("$symbol $label", color = mapInk(), fontSize = 14.sp)
}

/** The map's ground is [io.github.zaryob.fumiha.core.ui.Paper] on every screen, so its words follow that ground: light over a night page. */
@Composable
private fun mapInk(): Color = if (currentLook.dark) Ink else Color.Black

/** A rule on that ground: the hairline at night, black by day as before. */
@Composable
private fun mapRule(): Color = if (currentLook.dark) Hairline else Color.Black
