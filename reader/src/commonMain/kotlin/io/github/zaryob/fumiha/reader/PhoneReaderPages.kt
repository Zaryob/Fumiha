package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.BlackSlider
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** A few plain words under a page's head that say what the page is for. */
@Composable
private fun PageWords(text: String) = Text(
    text, Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(horizontal = 20.dp, vertical = 14.dp),
    color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont,
)

/** The book a quote came from is gone: the books it may be now, with their covers, and a way to pick a file. */
@Composable
internal fun PhoneRelinkPage(state: UiState, text: String, dispatch: (String) -> Unit) {
    val matches = (state.value("r.tool.relinkMatches") as? List<*>).orEmpty().filterIsInstance<Pair<*, *>>()
        .mapNotNull { (id, title) -> id?.toString()?.takeIf(String::isNotEmpty)?.let { it to title?.toString().orEmpty() } }
    CompositionLocalProvider(LocalDispatch provides dispatch) {
        Column(Modifier.fillMaxSize().background(Paper).testTag("relink-dialog")) {
            val name = text.replace(Regex("\\s+"), " ").trim().ifBlank { stringResource(Res.string.scrap_source) }
            PhonePageTitle(stringResource(Res.string.reader_relink_missing, name), back = null, close = "dismissTool", small = true)
            PageWords(stringResource(Res.string.reader_relink_which))
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(matches) { _, (id, title) ->
                    // The choice names a book by its contents; its cover and author are the shelf's, found by the title.
                    val book = state.books.firstOrNull { it.id.toString() == id } ?: state.books.filter { it.t == title }.singleOrNull()
                    MirroredRow(
                        Modifier.fillMaxWidth().heightIn(min = 72.dp).bottomRule(1.dp, Hairline).semantics(mergeDescendants = true) { }
                            .action("relinkSelect:$id", role = Role.Button).padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        book?.let { PhoneSmallCover(it.id, 36.dp, 50.dp) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val author = book?.a.orEmpty()
                            if (author.isNotEmpty()) Text(author, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            PhoneFootRow(Modifier.risenEdge().background(Paper).padding(bottom = roundCornerRoom())) {
                PhoneFootButton(stringResource(Res.string.reader_relink_file), main = false, tag = "relink-file") { dispatch("relinkPickFile") }
            }
        }
    }
}

/**
 * The words of scanned pages read on the phone: which pages, how they are laid out, and how far it
 * has come. Once it is done the page says so, and leads to what can be done with the words.
 */
@Composable
internal fun PhoneScanPage(snapshot: PdfOcrSnapshot, dispatch: (String) -> Unit) {
    var pages by rememberSaveable { mutableStateOf("this") }
    var first by rememberSaveable { mutableStateOf(snapshot.currentPage.toString()) }
    var last by rememberSaveable { mutableStateOf(snapshot.currentPage.toString()) }
    var mode by rememberSaveable { mutableStateOf(PdfOcrMode.AUTO) }
    var division by rememberSaveable { mutableStateOf(50f) }
    var force by rememberSaveable { mutableStateOf(false) }
    val run = snapshot.run
    val running = run?.running == true
    val from = when (pages) { "this" -> snapshot.currentPage; "all" -> 1; else -> first.toIntOrNull() ?: 0 }
    val to = when (pages) { "this" -> snapshot.currentPage; "all" -> snapshot.pageCount; else -> last.toIntOrNull() ?: 0 }
    val valid = from in 1..to && to <= snapshot.pageCount
    val focus = LocalFocusManager.current
    val done = run != null && !run.running && run.completed >= run.total && run.recognized + run.cached > 0
    Column(Modifier.fillMaxSize().background(Paper).imePadding().testTag("scan-page")) {
        // The page's own choices are set here; whatever is not one of them goes out to the reader.
        CompositionLocalProvider(LocalDispatch provides { action ->
            when {
                action.startsWith("scanPages:") -> pages = action.substringAfter(':')
                action.startsWith("scanMode:") -> mode = PdfOcrMode.valueOf(action.substringAfter(':'))
                action == "scanAgain" -> force = !force
                else -> dispatch(action)
            }
        }) {
            PhonePageTitle(stringResource(Res.string.reader_scan_title), back = null, close = "closePdfOcr")
            if (done && run != null) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(start = 32.dp, end = 32.dp, bottom = 90.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                    Text(if (run.completed == 1) stringResource(Res.string.reader_scan_done_one) else stringResource(Res.string.reader_scan_done, run.completed),
                        color = Ink, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
                    Text(stringResource(Res.string.reader_scan_done_body), color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
                    if (run.empty > 0) Text(stringResource(Res.string.reader_scan_empty, run.empty), color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont)
                    if (run.failures > 0) Text(stringResource(Res.string.tools_ocr_failures, run.failures), color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont)
                }
                PhoneFootRow(Modifier.padding(bottom = roundCornerRoom())) {
                    PhoneFootButton(stringResource(Res.string.reader_scan_text), main = false, tag = "scan-text") { dispatch("closePdfOcr"); dispatch("pdfText") }
                    PhoneFootButton(stringResource(Res.string.reader_scan_search), main = true, tag = "scan-search") { dispatch("closePdfOcr"); dispatch("find") }
                }
                return@CompositionLocalProvider
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                PageWords(stringResource(Res.string.reader_scan_about))
                PhoneSheetPart(stringResource(Res.string.reader_scan_pages)) {
                    Segment(
                        listOf("this" to Res.string.reader_scan_this, "all" to Res.string.reader_scan_all, "range" to Res.string.reader_scan_range)
                            .map { (key, name) -> Choice(stringResource(name), "scanPages:$key", pages == key, disabled = running) },
                        Modifier.fillMaxWidth(),
                    )
                    if (pages == "range") MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ScanPageBox(first, stringResource(Res.string.tools_ocr_first), !running) { first = it }
                        Text("–", color = Ink, fontSize = 17.sp, fontFamily = UiFont)
                        ScanPageBox(last, stringResource(Res.string.tools_ocr_last), !running) { last = it }
                        Text("/ ${snapshot.pageCount}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
                    }
                }
                PhoneSheetPart(stringResource(Res.string.reader_scan_layout)) {
                    Segment(
                        listOf(PdfOcrMode.AUTO to Res.string.tools_ocr_auto, PdfOcrMode.SINGLE to Res.string.reader_scan_single, PdfOcrMode.SPREAD to Res.string.reader_scan_double)
                            .map { (key, name) -> Choice(stringResource(name), "scanMode:${key.name}", mode == key, disabled = running) },
                        Modifier.fillMaxWidth(),
                    )
                    // Where two pages lie on one sheet, the line between them is moved until it falls in the fold.
                    if (mode == PdfOcrMode.SPREAD) {
                        val label = stringResource(Res.string.tools_ocr_division, division.toInt())
                        Text(label, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont)
                        snapshot.preview?.takeIf { from == snapshot.currentPage && from == to }?.let { page ->
                            BoxWithConstraints(Modifier.widthIn(max = 220.dp).fillMaxWidth().aspectRatio(page.width.toFloat() / page.height).border(1.dp, HairlineStrong)) {
                                Image(page, null, Modifier.fillMaxSize())
                                Box(Modifier.offset(x = maxWidth * (division / 100f)).fillMaxHeight().width(2.dp).background(Accent))
                            }
                        }
                        BlackSlider(division.toDouble(), 20.0, 80.0, 1.0, label, Modifier.fillMaxWidth(), plain = true,
                            onValueChange = { if (!running) division = it.toFloat() },
                            onValueCommit = { value -> if (!running && value != null) division = value.toFloat() })
                    }
                }
                PhoneSheetSwitch(stringResource(Res.string.reader_scan_again), "", force, "scanAgain", Modifier.heightIn(min = 58.dp), enabled = !running)
                val grey = HairlineStrong
                val ink = Ink
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    @Composable
                    fun line(words: String) = Text(words, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont)
                    if (run != null) {
                        Text(stringResource(Res.string.reader_scan_count, run.completed, run.total), color = Ink, fontSize = 18.sp, lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold, fontFamily = UiFont)
                        Box(Modifier.fillMaxWidth().height(8.dp).border(1.dp, grey).drawBehind {
                            drawRect(ink, size = Size(size.width * run.completed / run.total.coerceAtLeast(1), size.height))
                        })
                        if (run.stopping) line(stringResource(Res.string.tools_ocr_stopping, run.completed, run.total))
                        else if (run.empty > 0) line(stringResource(Res.string.reader_scan_empty, run.empty))
                        else if (run.completed > 0 && run.failures == 0) line(stringResource(Res.string.reader_scan_none_empty))
                        if (run.failures > 0) line(stringResource(Res.string.tools_ocr_failures, run.failures))
                    } else {
                        // Which pages have their words already, so nothing is read twice without being asked.
                        val covered = snapshot.searchable
                        if (snapshot.coverageFailed) line(stringResource(Res.string.tools_ocr_coverage_failed))
                        else if (!covered.isNullOrEmpty()) line(stringResource(Res.string.tools_ocr_coverage_pages, covered.joinToString(", ") {
                            if (it.first == it.last) it.first.toString() else "${it.first}–${it.last}"
                        }))
                    }
                }
            }
            PhoneFootRow(Modifier.risenEdge().background(Paper).padding(bottom = roundCornerRoom())) {
                if (running) PhoneFootButton(stringResource(Res.string.reader_scan_stop), main = false, tag = "scan-stop", enabled = run?.stopping != true) { dispatch("pdfOcrStop") }
                else PhoneFootButton(stringResource(Res.string.reader_scan_start), main = true, tag = "scan-start", enabled = valid) {
                    focus.clearFocus()
                    dispatch("pdfOcrStart:$from:$to:${mode.name}:${division.toInt()}:$force")
                }
            }
        }
    }
}

/** A box a page number is typed in. */
@Composable
private fun ScanPageBox(value: String, label: String, enabled: Boolean, change: (String) -> Unit) = BasicTextField(
    value, { change(it.filter(Char::isDigit).take(5)) },
    Modifier.size(width = 84.dp, height = 48.dp).border(1.dp, HairlineStrong).semantics { contentDescription = label },
    enabled = enabled, singleLine = true, cursorBrush = SolidColor(Ink),
    textStyle = TextStyle(color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, textAlign = TextAlign.Center),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { inner() } },
)

/**
 * The map of the book on a phone's whole screen: the line of the book with the reader's marks on
 * it, and under it every chapter with the marks that lie in it. A touch on any of them goes there.
 */
@Composable
fun PhoneBookMap(snapshot: SharedBookMapSnapshot, dispatch: (String) -> Unit) {
    val value = (if (snapshot.epub) snapshot.progress else snapshot.page).toDouble()
    val start = if (snapshot.epub) 0.0 else 1.0
    val end = if (snapshot.epub) 100.0 else snapshot.pages.coerceAtLeast(1).toDouble()
    var preview by remember(value) { mutableStateOf<Double?>(null) }
    fun at(entry: SharedBookMapEntry) = if (snapshot.epub) entry.progress * 100 else entry.page.toDouble()
    val ticks = remember(snapshot) {
        val chapters = snapshot.entries.filter { it.kind == SharedMapMark.SECTION }
        // A book of very many short chapters would rule the line from end to end.
        (listOf(start) + (if (chapters.size <= 40) chapters.map(::at) else emptyList()) + end).distinct()
    }
    val marks = remember(snapshot) {
        mergeRailMarks(snapshot.entries.mapIndexedNotNull { index, entry -> railKind(entry.kind)?.let { RailMark(at(entry), it, "bookMapEntry:$index") } },
            span = end - start)
    }
    CompositionLocalProvider(LocalDispatch provides { action ->
        // The cross leaves the menu the map was opened from as well; the arrow goes back to it.
        if (action == "closeBookMapAndMenu") {
            dispatch("closeBookMap")
            dispatch("set:r.menu:false")
        } else dispatch(action)
    }) {
        Column(Modifier.fillMaxSize().background(Paper).testTag("book-map")) {
            PhonePageTitle(stringResource(Res.string.tools_book_map_title), back = "closeBookMap", close = "closeBookMapAndMenu")
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(70.dp), contentAlignment = Alignment.BottomCenter) {
                ChapterProgressRail(
                    value = preview ?: value, min = start, max = end, ticks = ticks,
                    onValueChange = { preview = it },
                    onValueCommit = { target ->
                        preview = null
                        if (target != null && target.roundToInt() != value.roundToInt()) dispatch("bookMapSeek:${target.roundToInt()}")
                    },
                    marks = marks, onMark = { dispatch(it.action) },
                )
            }
            MirroredRow(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                @Composable
                fun key(kind: SharedMapMark, name: String) = MirroredRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MapSign(kind)
                    Text(name, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1)
                }
                key(SharedMapMark.HIGHLIGHT, stringResource(Res.string.reader_notes_filter_highlight))
                key(SharedMapMark.NOTE, stringResource(Res.string.reader_index_note_one))
                key(SharedMapMark.BOOKMARK, tr("Yer imi"))
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                if (snapshot.canReturn) item { PhoneSheetRow(stringResource(Res.string.reader_place_return), "bookMapReturn") }
                if (!snapshot.epub) item { PhoneSheetRow(stringResource(Res.string.tools_pdf_browser), "pdfPreview:4") }
                itemsIndexed(snapshot.entries) { index, entry ->
                    val place = if (snapshot.epub) percent((entry.progress * 100).roundToInt()) else stringResource(Res.string.reader_page_short, entry.page)
                    val heading = entry.kind == SharedMapMark.SECTION
                    val name = when {
                        entry.kind == SharedMapMark.PAGES -> stringResource(Res.string.tools_map_page_span, entry.page, entry.endPage)
                        entry.label.isNotBlank() -> entry.label.replace(Regex("\\s+"), " ").trim()
                        else -> stringResource(when (entry.kind) {
                            SharedMapMark.SECTION -> Res.string.tools_map_section
                            SharedMapMark.BOOKMARK -> Res.string.tools_map_bookmark
                            SharedMapMark.NOTE -> Res.string.tools_map_note
                            SharedMapMark.INK -> Res.string.tools_map_ink
                            else -> Res.string.tools_map_highlight
                        })
                    }
                    MirroredRow(
                        Modifier.fillMaxWidth().heightIn(min = if (heading) 48.dp else 46.dp)
                            .then(if (heading) Modifier else Modifier.bottomRule(1.dp, Hairline))
                            .semantics(mergeDescendants = true) { }.action("bookMapEntry:$index", role = Role.Button).padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (entry.kind != SharedMapMark.SECTION && entry.kind != SharedMapMark.PAGES) Box(Modifier.width(16.dp), contentAlignment = Alignment.Center) { MapSign(entry.kind) }
                        Text(name, Modifier.weight(1f), color = Ink, fontSize = if (heading) 14.sp else 15.sp, lineHeight = 20.sp,
                            fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (entry.kind != SharedMapMark.PAGES) Text(place, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun railKind(kind: SharedMapMark): RailMarkKind? = when (kind) {
    SharedMapMark.HIGHLIGHT, SharedMapMark.INK -> RailMarkKind.Highlight
    SharedMapMark.NOTE -> RailMarkKind.Note
    SharedMapMark.BOOKMARK -> RailMarkKind.Bookmark
    SharedMapMark.SECTION, SharedMapMark.PAGES -> null
}

/** The sign of a mark, the same in the list and on the book's line: a dot, a square, a diamond, and a pen for what was written by hand. */
@Composable
private fun MapSign(kind: SharedMapMark) {
    if (kind == SharedMapMark.INK) return Icon("pen", Modifier.size(16.dp), Ink)
    val ink = Ink
    Canvas(Modifier.size(10.dp)) { mapSign(kind, ink) }
}

private fun DrawScope.mapSign(kind: SharedMapMark, ink: androidx.compose.ui.graphics.Color) = when (kind) {
    SharedMapMark.NOTE -> drawRect(ink, Offset(1.dp.toPx(), 1.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx()), style = Stroke(1.5.dp.toPx()))
    SharedMapMark.BOOKMARK -> {
        val c = size.width / 2
        drawPath(Path().apply { moveTo(c, 0f); lineTo(c * 2, c); lineTo(c, c * 2); lineTo(0f, c); close() }, ink)
    }
    else -> {
        drawCircle(RailHighlight, 4.dp.toPx())
        drawCircle(ink, 4.dp.toPx(), style = Stroke(1.dp.toPx()))
    }
}
