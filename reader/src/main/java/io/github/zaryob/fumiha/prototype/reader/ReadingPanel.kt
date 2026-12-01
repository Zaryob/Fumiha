package io.github.zaryob.fumiha.prototype.reader

import io.github.zaryob.fumiha.prototype.ui.drawSliderThumb
import io.github.zaryob.fumiha.prototype.ui.percent
import io.github.zaryob.fumiha.prototype.ui.SliderThumbRadius
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import io.github.zaryob.fumiha.prototype.data.inkMarkGroups
import io.github.zaryob.fumiha.prototype.data.inkSheetPage
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.ReaderResult
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.BlackSlider
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.Choice
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Pager
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.Segment
import io.github.zaryob.fumiha.prototype.ui.SheetTopShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.Toggle
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import io.github.zaryob.fumiha.prototype.ui.tr
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun ReadingPanel(
    state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, modifier: Modifier,
) {
    val panel = state.s("r.panel")
    val live = state.catalog != null
    if (live) {
        ReadingMenuStrip(state, book, flow, viewportHeight, modifier)
        return
    }
    val maxHeight = viewportHeight * .45f
    val compact = maxHeight < 360.dp
    val height = (viewportHeight * .4f).coerceIn(minOf(360.dp, maxHeight), maxHeight)
    Column(
        modifier
            .fillMaxWidth()
            .height(height)
            .registerOverlayBounds("readingPanel")
            .background(Paper)
            .topRule(1.5.dp)
            .consumeBackgroundTaps()
            .clipToBounds(),
    ) {
        MirroredRow(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .bottomRule(1.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val tabs = if (live) listOf(
                Tool("page", "open", stringResource(R.string.reader_navigation)) to "set:r.panel:null",
                Tool("look", "aa", "Görünüm") to "panel:look",
                Tool("notes", "note", stringResource(R.string.reader_note_index)) to "readerIndex:notes",
                Tool("display", "light", stringResource(R.string.reader_display)) to "panel:display",
                Tool("more", "more", "Daha fazla") to "panel:more",
            ) else listOf(
                Tool("page", "open", "Sayfa") to "set:r.panel:null",
                Tool("toc", "toc", "İçindekiler") to "panel:toc",
                Tool("look", "aa", "Görünüm") to "panel:look",
            ) + (if (book.fixed) listOf(Tool("layout", "layout", "Yerleşim") to "panel:layout") else emptyList()) +
                (Tool("more", "more", "Daha fazla") to "panel:more")

            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { (tab, action) ->
                    val notes = panel == "toc" && state.s("r.toc") in listOf("notes", "ink")
                    val active = tab.key == panel ||
                        (tab.key == "page" && (panel.isEmpty() || live && panel == "toc" && !notes)) ||
                        (tab.key == "notes" && notes) ||
                        (tab.key == "look" && panel == "layout")
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .widthIn(min = 48.dp)
                            .semantics { this.selected = active }
                            .action(action)
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(tab.icon, Modifier.size(16.dp), if (active) Ink else InkSecondary)
                            Text(
                                tr(tab.label),
                                color = if (active) Ink else InkSecondary,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                        Box(
                            Modifier
                                .width(28.dp)
                                .height(2.5.dp)
                                .background(if (active) Ink else Color.Transparent),
                        )
                    }
                }
            }
            T("Masam", "split:text", icon = "split", selected = state.s("r.split").isNotEmpty(), horizontalPadding = 10.dp, fontSize = 13)
        }
        val scroll = if (panel in listOf("look", "layout", "display", "more") || (compact && panel != "toc")) {
            Modifier.verticalScroll(key(panel) { rememberScrollState() })
        } else Modifier
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).clipToBounds().then(scroll),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PanelBody(state, book, flow, viewportHeight, panel, live)
        }
    }
}

/**
 * The reader's menu: one strip along the bottom. Each button opens its own small panel above the
 * strip, or acts at once (the pen and the notebook); with no panel open the page stays in view.
 */
@Composable
private fun ReadingMenuStrip(state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, modifier: Modifier) {
    val panel = state.s("r.panel")
    val moreSub = state.s("r.more")
    val notes = panel == "toc" && state.s("r.toc") in listOf("notes", "ink")
    val bodyMax = (viewportHeight * .55f - 54.dp).coerceAtLeast(160.dp)
    val tocHeight = (viewportHeight * .44f - 54.dp).coerceIn(minOf(300.dp, bodyMax), bodyMax)
    Column(
        modifier
            .fillMaxWidth()
            .registerOverlayBounds("readingPanel")
            .background(Paper)
            .topRule(1.5.dp)
            .consumeBackgroundTaps()
            .testTag("reader-menu"),
    ) {
        if (panel.isNotEmpty()) {
            val scrollable = panel in listOf("look", "layout", "display", "refresh", "split")
            val panelBox = when {
                panel == "toc" -> Modifier.fillMaxWidth().height(tocHeight)
                scrollable -> Modifier.fillMaxWidth().heightIn(max = bodyMax).verticalScroll(key(panel, moreSub) { rememberScrollState() })
                else -> Modifier.fillMaxWidth()
            }
            Column(
                panelBox
                    .bottomRule(1.5.dp)
                    .padding(horizontal = 22.dp, vertical = 16.dp)
                    .clipToBounds()
                    .testTag("reader-menu-panel"),
                verticalArrangement = Arrangement.spacedBy(if (panel == "more" || panel == "notebook") 0.dp else 10.dp),
            ) {
                PanelBody(state, book, flow, viewportHeight, panel, live = true)
            }
        }
        MirroredRow(Modifier.fillMaxWidth().height(68.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            MenuStripButton("toc", tr("İçindekiler"), "readerIndex:toc", panel == "toc", Modifier.weight(1f))
            MenuStripButton("progress", tr("İlerleme"), "panel:nav", panel == "nav", Modifier.weight(1f))
            MenuStripButton("aa", tr("Görünüm"), "panel:look", panel == "look" || panel == "layout", Modifier.weight(1f))
            MenuStripButton("split", stringResource(R.string.reader_menu_split), "panel:split",
                panel == "split" || panel == "notebook" || state.s("r.split").isNotEmpty(), Modifier.weight(1f))
            // The book's notebook, one tap away, opening over the book with the way back on top.
            MenuStripButton("notes", stringResource(R.string.reader_menu_notebook), "notebookOpen", false, Modifier.weight(1f))
            if (state.b("r.epd")) {
                MenuStripButton("refresh", tr("Yenile"), "panel:refresh", panel == "refresh", Modifier.weight(1f))
            }
            // Always there: besides the light and tone it holds the sleep timer.
            MenuStripButton("contrast", stringResource(R.string.reader_display), "panel:display", panel == "display", Modifier.weight(1f))
            MenuStripButton("more", stringResource(R.string.reader_menu_more), "panel:more", panel == "more", Modifier.weight(1f))
        }
    }
}

@Composable
private fun MenuStripButton(icon: String, label: String, action: String, active: Boolean, modifier: Modifier, enabled: Boolean = true) {
    val tint = if (enabled) Ink else InkTertiary
    Column(
        modifier
            .fillMaxHeight()
            .semantics { selected = active; contentDescription = label }
            .then(if (enabled) Modifier.action(action) else Modifier)
            // The open panel's button carries a rule along its top edge, against the panel above.
            .then(if (active) Modifier.drawBehind {
                drawRect(Ink, Offset(size.width * .2f, 0f), Size(size.width * .6f, 3.dp.toPx()))
            } else Modifier)
            .padding(top = 8.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(26.dp), tint)
        Text(
            label,
            color = tint,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuListRow(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    trailing: String = "›",
    enabled: Boolean = true,
    lastRow: Boolean = false,
) {
    val fg = if (enabled) Ink else InkTertiary
    val sub = if (enabled) InkSecondary else InkTertiary
    MirroredRow(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .let { if (lastRow) it else it.bottomRule(1.dp) }
            .then(if (enabled) Modifier.action(action) else Modifier)
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = fg, fontSize = 15.sp, fontWeight = FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(trailing, color = sub, fontSize = 14.sp, fontWeight = FontWeight.Normal, maxLines = 1)
    }
}

@Composable
private fun SubListBackRow(title: String, action: String = "set:r.more:null") {
    val backLabel = tr("Geri")
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .bottomRule(1.dp)
            .action(action)
            .semantics { contentDescription = backLabel },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("‹", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.PanelBody(state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, panel: String, live: Boolean) {
    when (panel) {
        "toc" -> Contents(state, book, viewportHeight)
        "look" -> if (flow) LookFlow(state) else LookFixed(state)
        "layout" -> LayoutPanel(state)
        "notebook" -> {
            val activeNb = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }
                ?: state.studyNotebooks().firstOrNull()
            Text(
                activeNb?.title ?: stringResource(R.string.reader_menu_notebook),
                Modifier.padding(bottom = 8.dp),
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MenuListRow(
                label = stringResource(R.string.reader_open_split_desk),
                action = "split:text",
                trailing = if (state.s("r.split") == "text") "${tr("Açık")} ›" else "›",
            )
            MenuListRow(label = stringResource(R.string.reader_open_full_notebook), action = "notebookOpen")
            MenuListRow(label = stringResource(R.string.reader_notes_and_highlights), action = "readerIndex:notes")
            MenuListRow(label = stringResource(R.string.reader_export_notebook), action = "exportStudyNote", lastRow = true)
        }
        "display" -> {
            Option(stringResource(R.string.reader_night_mode), Modifier.fillMaxWidth()) {
                Toggle("r.night", state.isNightMode())
            }
            if (live && book.fixed) PdfToneControls(state)
            DisplayControls(state)
            if (live) SleepControls(state)
        }
        "refresh" -> RefreshControls(state)
        "split" -> if (live) SplitControls(state, book) else MorePanel(state)
        "more" -> if (live) LiveMorePanel(state, book) else MorePanel(state)
        else -> ReadingControls(state, book, flow)
    }
}

@Composable
private fun LiveMorePanel(state: UiState, book: DemoBook) {
    val pdf = book.fixed
    val sub = state.s("r.more")
    when (sub) {
        "speech" -> {
            SubListBackRow(stringResource(R.string.tools_read_aloud))
            MenuListRow(
                label = stringResource(if (state.b("r.tts")) R.string.tools_speech_stop else R.string.reader_speech_start),
                action = "tts",
            )
            MenuListRow(
                label = stringResource(R.string.tools_speech_voices),
                action = "ttsVoices",
                lastRow = true,
            )
        }
        "compare" -> {
            val splitActive = state.s("r.split") in listOf("doc", "other")
            SubListBackRow(stringResource(R.string.reader_compare))
            if (pdf) {
                MenuListRow(label = stringResource(R.string.reader_compare_same), action = "compare:same")
            }
            MenuListRow(
                label = stringResource(R.string.reader_compare_other),
                action = "compare:choose",
                lastRow = !splitActive,
            )
            if (splitActive) {
                MenuListRow(
                    label = stringResource(R.string.reader_compare_close),
                    action = "compare:close",
                    lastRow = true,
                )
            }
        }
        "export" -> {
            SubListBackRow(stringResource(R.string.reader_export))
            MenuListRow(label = stringResource(R.string.tools_notes_export), action = "exportNotes")
            if (pdf) {
                MenuListRow(label = stringResource(R.string.tools_ink_pdf_export), action = "exportInkPdf")
            }
            MenuListRow(label = stringResource(R.string.reader_export_notebook), action = "exportStudyNote", lastRow = true)
        }
        "settings" -> {
            SubListBackRow(tr("Ayarlar"))
            if (pdf && state.b("r.searchSupported")) {
                MenuListRow(label = stringResource(R.string.tools_select_text), action = "pdfSelect")
            }
            if (pdf) {
                MenuListRow(label = stringResource(R.string.reader_pen_marks), action = "inkMarks")
            }
            MenuListRow(label = tr("Döndür"), action = "rotateScreen")
            MenuListRow(
                label = tr("Durum çubuğu"),
                action = "tog:r.status",
                trailing = tr(if (state.b("r.status")) "Açık" else "Kapalı"),
            )
            MenuListRow(label = tr("Dokunma bölgeleri"), action = "go:zones")
            MenuListRow(
                label = stringResource(R.string.reader_quick_title),
                action = "go:qbset",
                trailing = "${tr(if (state.b("r.quick")) "Açık" else "Kapalı")} ›",
            )
            MenuListRow(label = tr("Tüm ayarlar"), action = "go:settings", lastRow = true)
        }
        else -> {
            val allInk = state.value("r.ink") as? Map<*, *> ?: emptyMap<Any, Any>()
            val markStrokes = allInk.entries.sumOf { (key, contents) ->
                if (!key.toString().startsWith("${book.id}:")) return@sumOf 0
                val page = key.toString().substringAfter(':').toIntOrNull() ?: return@sumOf 0
                state.pageInk(page).count { it.kind in listOf("marker", "underline", "strike") }
            }
            val noteCount = state.list("r.annotations").size + state.list("r.bookScrapQuotes").size + markStrokes
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                Column(Modifier.weight(1f)) {
                    MenuListRow(
                        label = stringResource(R.string.tools_read_aloud),
                        action = "set:r.more:speech",
                        trailing = if (state.b("r.tts")) "${stringResource(R.string.reader_pen_on)} ›" else "›",
                        enabled = state.b("r.ttsSupported"),
                    )
                    MenuListRow(
                        label = stringResource(R.string.reader_notes_and_highlights),
                        action = "readerIndex:notes",
                        trailing = "$noteCount ›",
                    )
                    MenuListRow(label = tr("Kitap haritası"), action = "bookMap")
                    MenuListRow(label = stringResource(R.string.reader_compare), action = "set:r.more:compare", lastRow = true)
                }
                Column(Modifier.weight(1f)) {
                    MenuListRow(
                        label = stringResource(R.string.tools_pdf_text_view),
                        action = "pdfText",
                        enabled = pdf,
                    )
                    MenuListRow(
                        label = stringResource(R.string.tools_pdf_ocr),
                        action = "pdfOcr",
                        enabled = pdf,
                    )
                    MenuListRow(label = stringResource(R.string.reader_export), action = "set:r.more:export")
                    MenuListRow(label = tr("Ayarlar"), action = "set:r.more:settings", lastRow = true)
                }
            }
        }
    }
}

private fun hasDisplayHardware(state: UiState) =
    state.b("r.epd") || state.i("r.light.cold.max") > 0 || state.i("r.light.warm.max") > 0

/** How dark and how clean a PDF page is drawn; it sits with the panel settings it is tuned against. */
@Composable
private fun PdfToneControls(state: UiState) {
    ReaderControl(state, "r.pdf.contrast", "Kontrast", 0.0, 100.0, 5.0, "%")
    ReaderControl(state, "r.pdf.enh", "Koyu güçlendirme", 0.0, 100.0, 5.0, "%")
    ReaderControl(state, "r.pdf.bleach", "Açık renk ağartma", 0.0, 100.0, 5.0, "%")
    ReaderControl(state, "r.pdf.sharpen", stringResource(R.string.reader_pdf_sharpen), 0.0, 100.0, 5.0, "%")
    ReaderControl(state, "r.pdf.watermark", stringResource(R.string.reader_pdf_watermark_fade), 0.0, 100.0, 5.0, "%")
}

@Composable
private fun DisplayControls(state: UiState) {
    if (!hasDisplayHardware(state)) return
    FrontLightSlider(state, "cold", stringResource(R.string.reader_front_light))
    FrontLightSlider(state, "warm", stringResource(
        if (state.b("r.light.temperature")) R.string.reader_front_light_temperature
        else R.string.reader_front_light_warm,
    ))
}

/** At bedtime, from the book itself: how long the reader may be left untouched before the screen sleeps. */
@Composable
private fun SleepControls(state: UiState) {
    LabeledSegment(
        state, tr("Uyku zamanlayıcısı"), "opt.sleep",
        "0" to tr("Kapalı"), "15" to tr("15 dk"), "30" to tr("30 dk"), "60" to tr("60 dk"),
    )
    Caption(tr("Bu süre boyunca dokunulmazsa ışık söner ve cihaz uykuya bırakılır"))
}

/** How the panel redraws: the update mode, and how many page turns pass between full refreshes. */
@Composable
private fun RefreshControls(state: UiState) {
    LabeledSegment(state, tr("Yenileme modu"), "r.rf.mode", "regal" to "Regal", "normal" to "Normal", "fast" to "Hızlı")
    LabeledSegment(
        state,
        stringResource(R.string.reader_refresh_every),
        "r.rf.every",
        "1" to "1", "3" to "3", "5" to "5", "10" to "10", "30" to "30", "50" to "50",
        "0" to stringResource(R.string.reader_refresh_never),
    )
    Caption(stringResource(R.string.reader_refresh_every_hint))
    T(stringResource(R.string.reader_full_refresh), "boox:refresh", icon = "refresh")
}

/**
 * The split view: what shares the screen with the page, and which way the screen is divided.
 * The study notebook's own entries sit underneath.
 */
@Composable
private fun SplitControls(state: UiState, book: DemoBook) {
    val split = state.s("r.split")
    val comparing = split in listOf("doc", "other")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        if (book.fixed) SplitChoice("columns", stringResource(R.string.reader_split_same), "compare:same", split == "doc")
        SplitChoice("books", stringResource(R.string.reader_split_other), "compare:choose", split == "other")
        SplitChoice("notes", stringResource(R.string.reader_split_notebook), "split:text", split == "text")
        if (book.fixed) SplitChoice("pen", stringResource(R.string.reader_split_ink), "split:ink", split == "ink")
        SplitChoice("translate", stringResource(R.string.reader_split_translate), "split:translate", split == "translate")
    }
    LabeledSegment(state, stringResource(R.string.reader_split_style), "r.splitStyle",
        "h" to stringResource(R.string.reader_split_side_by_side), "v" to stringResource(R.string.reader_split_stacked))
    if (comparing) MenuListRow(label = stringResource(R.string.reader_compare_close), action = "compare:close")
    MenuListRow(label = stringResource(R.string.reader_open_full_notebook), action = "notebookOpen")
    MenuListRow(label = stringResource(R.string.reader_export_notebook), action = "exportStudyNote", lastRow = true)
}

@Composable
private fun RowScope.SplitChoice(icon: String, label: String, action: String, active: Boolean) {
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 72.dp)
            .semantics { selected = active; contentDescription = label }
            .action(action)
            .then(if (active) Modifier.border(1.5.dp, Ink) else Modifier)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(26.dp), Ink)
        Text(label, color = Ink, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2)
    }
}

private const val FRONT_LIGHT_DRAG_INTERVAL_MS = 200L
private const val RAIL_FOLLOW_DELAY_MS = 350L

@Composable
private fun FrontLightSlider(state: UiState, channel: String, label: String) {
    val max = state.i("r.light.$channel.max")
    if (max <= 0) return
    val value = state.i("r.light.$channel.step").coerceIn(0, max)
    val dispatch = LocalDispatch.current
    var pending by remember(channel) { mutableStateOf<Double?>(null) }
    val shown = pending ?: value.toDouble()
    // The light follows the thumb while it is dragged, a few steps a second so the panel is not
    // flooded with changes; the release below settles the final step.
    LaunchedEffect(channel) {
        snapshotFlow { pending?.roundToInt() }.filterNotNull().distinctUntilChanged().collect { step ->
            dispatch("boox:setLight:$channel:$step")
            delay(FRONT_LIGHT_DRAG_INTERVAL_MS)
        }
    }
    // Laid out like the page-tone controls above it: label, step down, slider, value, step up.
    MirroredRow(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Strong(label, Modifier.width(128.dp))
        T("−", "boox:setLight:$channel:${(value - 1).coerceAtLeast(0)}", Modifier.width(52.dp), horizontalPadding = 0.dp,
            disabled = value <= 0)
        BlackSlider(shown, 0.0, max.toDouble(), 1.0, label, Modifier.weight(1f),
            onValueChange = { pending = it },
            onValueCommit = {
                pending = null
                if (it != null) dispatch("boox:setLight:$channel:${it.toInt()}")
            })
        Box(Modifier.width(76.dp).height(48.dp).border(1.dp, Ink), contentAlignment = Alignment.Center) {
            Text("${(shown * 100 / max).roundToInt()}%", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        T("+", "boox:setLight:$channel:${(value + 1).coerceAtMost(max)}", Modifier.width(52.dp), horizontalPadding = 0.dp,
            disabled = value >= max)
    }
}

@Composable
private fun ReadingControls(state: UiState, book: DemoBook, flow: Boolean) {
    val page = state.i("r.page")
    val count = state.document.pages.coerceAtLeast(1)
    val live = state.catalog != null
    val epub = live && state.b("r.epub")
    val progress = if (epub) state.i("r.progress") else (page * 100f / count).roundToInt()
    val dispatch = LocalDispatch.current
    val position = if (epub) progress.toDouble() else page.toDouble()
    var preview by remember(position) { mutableStateOf<Double?>(null) }

    if (live) {
        val chapters = state.document.chapters
        val shownValue = (preview ?: position).roundToInt()
        val shownPage = if (epub) page else shownValue.coerceIn(1, count)
        val shownProgress = if (epub) shownValue.coerceIn(0, 100) else (shownPage * 100f / count).roundToInt()
        val chTicks = buildList {
            add(if (epub) 0.0 else 1.0)
            chapters.forEach { ch ->
                add(if (epub) (ch.page - 1) * 100.0 / count else ch.page.toDouble())
            }
            add(if (epub) 100.0 else count.toDouble())
        }.distinct()
        val pagesLeftText = if (chapters.isNotEmpty() && !epub) {
            val chIdx = chapters.indexOfLast { it.page <= shownPage }.coerceAtLeast(0)
            val nextStart = chapters.getOrNull(chIdx + 1)?.page ?: (count + 1)
            val left = (nextStart - shownPage - 1).coerceAtLeast(0)
            percent(shownProgress) + " · " + pluralStringResource(R.plurals.reader_chapter_pages_left, left, left)
        } else {
            percent(shownProgress)
        }

        // Everything about where the reader is sits on this one panel: the book, the page, the
        // rail with its chapter ticks, the chapter steps and the way back.
        val chapterAt = chapters.indexOfLast { it.page <= page }
        Text(
            book.t,
            color = Ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B("undo", stringResource(R.string.reader_previous_position), "backpos", io = true, disabled = !state.b("r.canReturn"))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$shownPage / $count", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                val chapterName = chapterLabel(state, shownPage)
                if (chapterName.isNotEmpty()) {
                    Text(chapterName, color = InkSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(pagesLeftText, color = InkSecondary, fontSize = 13.sp, maxLines = 1)
        }
        // The page follows the thumb once it rests for a moment, so the reader sees where they
        // are heading without the page being redrawn for every step of the drag.
        LaunchedEffect(preview) {
            val target = preview ?: return@LaunchedEffect
            delay(RAIL_FOLLOW_DELAY_MS)
            dispatch(if (epub) "epubSeek:${target.roundToInt()}" else "set:r.page:${target.roundToInt()}")
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            B("prevch", "Önceki bölüm", "ch:-1", io = true, disabled = chapterAt <= 0)
            Box(Modifier.weight(1f)) {
                ChapterProgressRail(
                    value = preview ?: position,
                    min = if (epub) 0.0 else 1.0,
                    max = if (epub) 100.0 else count.toDouble(),
                    ticks = chTicks,
                    onValueChange = { preview = it },
                    onValueCommit = { next ->
                        preview = null
                        if (next != null) {
                            dispatch(if (epub) "epubSeek:${next.roundToInt()}" else "set:r.page:${next.roundToInt()}")
                        }
                    },
                )
            }
            B("nextch", "Sonraki bölüm", "ch:1", io = true, disabled = chapters.isEmpty() || chapterAt >= chapters.lastIndex)
            if (book.fixed) B("grid", stringResource(R.string.reader_pages), "pdfPreview:4", io = true)
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(
                stringResource(R.string.reader_night_mode),
                "nightMode",
                icon = "sleep",
                selected = state.isNightMode(),
                horizontalPadding = 10.dp,
                fontSize = 13,
            )
            T(
                tr("Sesli okuma"),
                "tts",
                icon = "speak",
                selected = state.b("r.tts"),
                horizontalPadding = 10.dp,
                fontSize = 13,
            )
        }
        val gotoLabel = if (epub) stringResource(R.string.reader_go_to_epub_position) else tr("Sayfaya git")
        val fieldLabel = if (epub) stringResource(R.string.reader_epub_position) else tr("Sayfa")
        MirroredRow(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .action("gotoOpen"),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(gotoLabel, Modifier.weight(1f).padding(end = 12.dp), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Normal)
            InlinePageBox(page = page, maxPage = count, label = fieldLabel)
        }
        return
    }

    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        B("prevch", "Önceki bölüm", "ch:-1", io = true)
        BlackSlider(preview ?: position, 1.0, count.toDouble(), 1.0,
            "İlerleme", Modifier.weight(1f),
            ticks = state.document.chapters.map { it.page.toDouble() },
            onValueChange = { preview = it },
            onValueCommit = { new ->
                preview = null
                if (new != null) dispatch("set:r.page:${new.roundToInt()}")
            })
        B("nextch", "Sonraki bölüm", "ch:1", io = true)
    }
    val recent = state.recent.filter { it.id != book.id }.take(3)
    if (recent.isNotEmpty()) MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Strong("Son okunanlar")
        recent.forEach { b ->
            T("${b.t} · ${percent(b.p)}", "open:${b.id}", Modifier.weight(1f))
        }
    }
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Strong("Sayfaya git")
        PageNumber(page, count)
        Text("/ $count · ${percent(progress)}", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        T(stringResource(R.string.reader_return_position, state.i("r.prev")), "backpos")
    }
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (flow) {
            B("fminus", "Yazı küçült", "step:r.f.size:-1:12:36", Modifier.weight(1f), io = true)
            B("fplus", "Yazı büyüt", "step:r.f.size:1:12:36", Modifier.weight(1f), io = true, sub = "${state.i("r.f.size")} pt")
        } else {
            B("zout", "Uzaklaştır", "step:r.pdf.manual:-10:50:400", Modifier.weight(1f), io = true)
            B("zin", "Yakınlaştır", "step:r.pdf.manual:10:50:400", Modifier.weight(1f), io = true, sub = percent((state.zoom() * 100).roundToInt()))
        }
        B("dim", "Işık azalt", "step:r.light:-10:0:100", Modifier.weight(1f), io = true)
        B("light", "Işık artır", "step:r.light:10:0:100", Modifier.weight(1f), io = true, sub = percent(state.i("r.light")))
        B("bookmark", "Yer imi", "bm", Modifier.weight(1f), io = true, selected = page in state.ints("r.bms"))
        B("search", "Kitapta ara", "find", Modifier.weight(1f), io = true)
    }
}

@Composable
private fun ChapterProgressRail(
    value: Double,
    min: Double,
    max: Double,
    ticks: List<Double>,
    onValueChange: (Double) -> Unit,
    onValueCommit: (Double?) -> Unit,
) {
    val update by rememberUpdatedState(onValueChange)
    val commit by rememberUpdatedState(onValueCommit)
    val description = tr("İlerleme")
    val span = (max - min).coerceAtLeast(1.0)
    val clamped = value.coerceIn(min, max)
    val fraction = ((clamped - min) / span).toFloat().coerceIn(0f, 1f)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clamped.toFloat(),
                    range = min.toFloat()..max.toFloat(),
                    steps = (span.roundToInt() - 1).coerceAtLeast(0),
                )
                setProgress { target ->
                    if (target.isFinite()) {
                        commit(target.toDouble().coerceIn(min, max))
                        true
                    } else false
                }
            }
            .pointerInput(min, max) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val inset = 8.5.dp.toPx()
                    val travel = (size.width - 2 * inset).coerceAtLeast(1f)
                    fun valueAt(x: Float): Double {
                        val p = ((x - inset) / travel).coerceIn(0f, 1f)
                        return (min + p * span).roundToInt().toDouble().coerceIn(min, max)
                    }
                    var next = valueAt(down.position.x)
                    var finished = false
                    down.consume()
                    update(next)
                    try {
                        while (true) {
                            val pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (pointer.isConsumed) break
                            next = valueAt(pointer.position.x)
                            pointer.consume()
                            if (!pointer.pressed) {
                                finished = true
                                break
                            }
                            update(next)
                        }
                    } finally {
                        commit(next.takeIf { finished })
                    }
                }
            },
    ) {
        val radius = 8.5.dp.toPx()
        val travel = (size.width - 2 * radius).coerceAtLeast(0f)
        val y = size.height / 2f
        val lineStroke = 1.5.dp.toPx()
        val tickHeight = 11.dp.toPx()
        drawRect(Ink, Offset(radius, y - lineStroke / 2f), Size(travel, lineStroke))
        ticks.forEach { tick ->
            val f = ((tick - min) / span).coerceIn(0.0, 1.0).toFloat()
            val x = radius + f * travel
            drawRect(Ink, Offset(x - lineStroke / 2f, y - tickHeight / 2f), Size(lineStroke, tickHeight))
        }
        drawSliderThumb(Offset(radius + fraction * travel, y), radius)
    }
}

@Composable
private fun InlinePageBox(page: Int, maxPage: Int, label: String) {
    val dispatch = LocalDispatch.current
    val focus = LocalFocusManager.current
    var text by remember(page) { mutableStateOf(TextFieldValue(page.toString())) }
    if (text.text != page.toString() && text.selection.collapsed && text.text.isEmpty()) {
        SideEffect { text = TextFieldValue(page.toString()) }
    }
    BasicTextField(
        value = text,
        onValueChange = { next ->
            val filtered = next.text.filter(Char::isDigit).take(maxPage.toString().length.coerceAtLeast(4))
            text = next.copy(text = filtered)
        },
        modifier = Modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 38.dp)
            .background(Paper)
            .border(1.5.dp, Ink)
            .semantics { contentDescription = label },
        singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Ink),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            text.text.toIntOrNull()?.let { dispatch("set:r.page:${it.coerceIn(1, maxPage)}") }
            focus.clearFocus()
        }),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                inner()
            }
        },
    )
}

private data class Entry(
    val page: Int, val label: String, val detail: String, val icon: String? = null, val selected: Boolean = false,
    val action: String? = null, val deleteAction: String? = null,
    val annotationId: String? = null, val noteType: String = "", val colorIndex: Int = -1, val chapter: String = "",
)

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Contents(state: UiState, book: DemoBook, height: Dp, sheet: Boolean = false) {
    val toc = state.s("r.toc")
    if (state.catalog != null && toc == "find") {
        LiveSearch(state, height)
        return
    }
    val p = state.i("r.page")
    val chapters = state.document.chapters
    val bookmarks = state.ints("r.bms")
    val live = state.catalog != null
    val allInk = state.value("r.ink") as? Map<*, *> ?: emptyMap<Any, Any>()
    val inkForBook = remember(allInk, book.id) {
        allInk.entries.mapNotNull { (key, contents) ->
            if (!key.toString().startsWith("${book.id}:")) return@mapNotNull null
            val page = key.toString().substringAfter(':').toIntOrNull() ?: return@mapNotNull null
            val strokes = contents as? List<*> ?: return@mapNotNull null
            if (strokes.isEmpty()) null else page to strokes.size
        }.sortedBy { it.first }
    }
    val notebookStrokes = if (live) state.list("r.splitInk.${book.id}").size else 0
    val inkEntries = inkForBook.size + if (notebookStrokes > 0) 1 else 0
    val notes = if (live) emptyList() else bookNotes(book.id, state.s("r.hl"), p)
    if (sheet) Unit else if (live) StateSegment(
        state, "r.toc", *(listOf("toc" to "İçindekiler", "bm" to stringResource(R.string.reader_bookmarks, bookmarks.size),
            "notes" to stringResource(R.string.tools_annotations)) +
            listOfNotNull(
                ("ink" to stringResource(R.string.reader_handwriting, inkEntries)).takeIf { book.fixed || notebookStrokes > 0 },
                ("find" to "Arama").takeIf { state.b("r.searchSupported") },
            )).toTypedArray(),
        modifier = Modifier.fillMaxWidth(),
    ) else StateSegment(
        state, "r.toc", "toc" to "İçindekiler", "bm" to stringResource(R.string.reader_bookmarks, bookmarks.size),
        "notes" to stringResource(R.string.reader_notes, notes.size),
        "ink" to stringResource(R.string.reader_handwriting, inkForBook.size), "find" to "Arama",
        modifier = Modifier.fillMaxWidth(),
    )
    val annotations = state.list("r.annotations").filterIsInstance<ReaderResult>()
    val notesQuery = state.s("r.notes.q").trim()
    val notesType = state.s("r.notes.type").ifEmpty { "all" }
    val notesColor = state.i("r.notes.color", -2)
    val notesChapter = state.s("r.notes.chapter").ifEmpty { "all" }
    val notesSelectMode = live && toc == "notes" && state.b("r.notes.select")
    val rawNotesSelectedIds = if (notesSelectMode) state.strings("r.notes.selected").toSet() else emptySet()
    val currentChapterTitle = chapterLabel(state, p)
    if (live && toc == "notes") {
        val dispatch = LocalDispatch.current
        LaunchedEffect(allInk) { dispatch("inkMarkTexts") }
    }
    val allNoteEntries = if (toc == "notes" && live) buildList {
        annotations.forEach { item ->
            val style = item.style.ifEmpty { "highlight" }
            val pageStr = stringResource(R.string.reader_page_short, item.page)
            val detail = listOfNotNull(item.chapter.takeIf { it.isNotBlank() }, pageStr).joinToString(" · ")
            add(Entry(
                page = item.page,
                label = item.text,
                detail = detail,
                icon = "note",
                selected = item.id in rawNotesSelectedIds,
                action = if (notesSelectMode) "notesSelectItem:${item.id}" else "annotationInspect:${item.id}",
                deleteAction = if (notesSelectMode) null else "annotationDelete:${item.id}",
                annotationId = item.id,
                noteType = style,
                colorIndex = item.colorIndex,
                chapter = chapterLabel(state, item.page).ifEmpty { item.chapter },
            ))
        }
        // A passage marked line by line is one entry, titled with the words it starts with.
        val markTexts = state.value("r.inkMarkText") as? Map<*, *>
        for ((page, _) in inkForBook) {
            val pageInk = state.pageInk(page)
            inkMarkGroups(pageInk).forEach { group ->
                val index = group.first()
                val kind = pageInk[index].kind
                val label = stringResource(when (kind) {
                    "underline" -> R.string.reader_underline_pen
                    "strike" -> R.string.reader_strike_pen
                    else -> R.string.reader_marker_pen
                })
                val displayPage = inkSheetPage(page)
                val pageLabel = stringResource(R.string.reader_page_short, displayPage)
                val words = markTexts?.get("$page:$index")?.toString().orEmpty()
                add(Entry(
                    page = displayPage,
                    label = words.ifEmpty { label },
                    detail = if (words.isEmpty()) pageLabel else "$label · $pageLabel",
                    icon = "highlighter",
                    action = "inkMarkAt:$page:$index",
                    noteType = "ink",
                    chapter = chapterLabel(state, displayPage),
                ))
            }
        }
        state.list("r.bookScrapQuotes").forEach { raw ->
            val map = raw as? Map<*, *> ?: return@forEach
            val noteId = map["noteId"]?.toString().orEmpty()
            val noteTitle = map["noteTitle"]?.toString().orEmpty().ifEmpty { "Defter" }
            val scrapPage = (map["scrapPage"] as? Number)?.toInt() ?: 0
            val itemId = map["itemId"]?.toString().orEmpty()
            val quoteText = map["text"]?.toString().orEmpty()
            val bookPage = (map["page"] as? Number)?.toInt() ?: 1
            if (noteId.isNotEmpty() && quoteText.isNotEmpty()) {
                add(Entry(
                    page = bookPage,
                    label = quoteText,
                    detail = stringResource(R.string.reader_notebook_quote, noteTitle, scrapPage + 1),
                    icon = "notes",
                    action = "scrapToastOpen:$noteId:$scrapPage:$itemId",
                    noteType = "highlight",
                    chapter = chapterLabel(state, bookPage),
                ))
            }
        }
    }.sortedBy(Entry::page) else emptyList()
    val filteredNoteEntries = if (toc == "notes" && live) allNoteEntries.filter { entry ->
        (notesQuery.isEmpty() || entry.label.contains(notesQuery, ignoreCase = true) || entry.detail.contains(notesQuery, ignoreCase = true)) &&
            (notesType == "all" || entry.noteType == notesType) &&
            (notesColor < -1 || entry.colorIndex == notesColor) &&
            (notesChapter == "all" || (notesChapter == "current" && currentChapterTitle.isNotEmpty() && entry.chapter == currentChapterTitle))
    } else emptyList()
    val notesFiltersActive = notesQuery.isNotEmpty() || notesType != "all" || notesColor >= -1 || notesChapter != "all"
    val selectableIds = remember(filteredNoteEntries) { filteredNoteEntries.mapNotNull(Entry::annotationId) }
    val notesSelectedIds = remember(rawNotesSelectedIds, selectableIds) {
        val visibleSet = selectableIds.toSet()
        rawNotesSelectedIds.filter { it in visibleSet }.toSet()
    }
    val entries = when (toc) {
        "ink" -> inkForBook.map { (page, count) ->
            if (live) Entry(page, stringResource(R.string.reader_page_short, page), pluralStringResource(R.plurals.tools_ink_strokes, count, count), "pen")
            else Entry(page, chapterLabel(state, page), pluralStringResource(R.plurals.reader_strokes, count, count, page), "pen")
        } + if (notebookStrokes > 0) listOf(Entry(
            0, tr("El yazısı notu"), pluralStringResource(R.plurals.tools_ink_strokes, notebookStrokes, notebookStrokes), "pen",
        )) else emptyList()
        "bm" -> bookmarks.map { page ->
            Entry(page, chapterLabel(state, page).ifEmpty { stringResource(R.string.reader_page_short, page) },
                stringResource(R.string.reader_page_short, page), "bookmark", deleteAction = "bmdel:$page".takeIf { live })
        }
        "notes" -> if (!live) notes else filteredNoteEntries
        "find" -> stringArrayResource(R.array.reader_hits).zip(listOf(28, 31, 77, 158, 259)).map { (hit, page) ->
            Entry(page, hit, stringResource(R.string.reader_page_short, page))
        }
        else -> chapters.mapIndexed { i, chapter ->
            val selected = i == chapters.indexOfLast { it.page <= p }
            val detail = when {
                selected -> stringResource(R.string.reader_you_are_here, chapter.page)
                live && state.b("r.epub") -> "${stringResource(R.string.reader_epub_position)} ${chapter.page}"
                else -> stringResource(R.string.reader_page_short, chapter.page)
            }
            Entry(chapter.page, chapterLabel(state, chapter.page), detail, selected = selected)
        }
    }
    val notesChromePx = if (live && toc == "notes") 125f else 0f
    val per = if (sheet) ((height.value - 210f - notesChromePx) / 50f).toInt().coerceAtLeast(3)
    else ((height.value * .4f - 230f - notesChromePx) / 50f).toInt().coerceAtLeast(2)
    val pages = ceil(entries.size.toDouble() / per).toInt()
    val page = state.i("r.tocPage").coerceIn(0, (pages - 1).coerceAtLeast(0))
    if (live && toc == "notes") {
        val dispatch = LocalDispatch.current
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReaderField(
                value = state.s("r.notes.q"),
                onChange = { dispatch("set:r.notes.q:$it") },
                label = stringResource(R.string.reader_notes_search_hint),
                modifier = Modifier.weight(1f),
            )
            if (annotations.isNotEmpty()) {
                T(
                    stringResource(if (notesSelectMode) R.string.reader_notes_bulk_done else R.string.reader_notes_bulk_select),
                    "notesSelectToggle",
                    selected = notesSelectMode,
                    horizontalPadding = 10.dp,
                    fontSize = 13,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val countText = if (notesFiltersActive) {
                stringResource(R.string.reader_notes_filtered_count, filteredNoteEntries.size, allNoteEntries.size)
            } else {
                stringResource(R.string.reader_notes_count, allNoteEntries.size)
            }
            Caption(countText)
            listOf(
                "all" to R.string.reader_notes_filter_all,
                "highlight" to R.string.reader_notes_filter_highlight,
                "underline" to R.string.reader_notes_filter_underline,
                "strike" to R.string.reader_notes_filter_strike,
                "wavy" to R.string.reader_notes_filter_wavy,
                "ink" to R.string.reader_notes_filter_ink,
            ).forEach { (key, res) ->
                T(stringResource(res), "set:r.notes.type:$key", selected = notesType == key, horizontalPadding = 8.dp, fontSize = 12)
            }
            if (chapters.isNotEmpty()) {
                val chapterAction = if (notesChapter == "current") "set:r.notes.chapter:all" else "set:r.notes.chapter:current"
                T(
                    stringResource(if (notesChapter == "current") R.string.reader_notes_filter_chapter_current else R.string.reader_notes_filter_chapter_all),
                    chapterAction,
                    selected = notesChapter == "current",
                    horizontalPadding = 8.dp,
                    fontSize = 12,
                )
            }
            if (state.color) {
                listOf(
                    -2 to R.string.reader_notes_color_all,
                    0 to R.string.reader_notes_color_yellow,
                    1 to R.string.reader_notes_color_blue,
                    2 to R.string.reader_notes_color_green,
                ).forEach { (idx, res) ->
                    T(stringResource(res), "set:r.notes.color:$idx", selected = notesColor == idx, horizontalPadding = 8.dp, fontSize = 12)
                }
            }
            if (notesFiltersActive) {
                T(stringResource(R.string.reader_notes_reset_filters), "notesFilterReset", horizontalPadding = 8.dp, fontSize = 12)
            }
        }
        if (notesSelectMode && state.b("r.notes.confirmDelete") && notesSelectedIds.isNotEmpty()) {
            MirroredRow(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.reader_notes_delete_confirm, notesSelectedIds.size),
                    Modifier.weight(1f),
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                T(stringResource(R.string.reader_exit_confirm_cancel), "set:r.notes.confirmDelete:false", horizontalPadding = 10.dp, fontSize = 12)
                T(stringResource(R.string.reader_notes_delete_selected, notesSelectedIds.size), "annotationDeleteBatch", selected = true, horizontalPadding = 10.dp, fontSize = 12)
            }
        }
    }
    Column(Modifier.weight(1f).fillMaxWidth()) {
        if (entries.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (live && book.fixed && toc !in listOf("bm", "notes", "ink", "find")) {
                    Caption(stringResource(R.string.reader_empty_toc_explanation))
                    T(stringResource(R.string.reader_browse_pages), "pdfPreview:4", icon = "grid", selected = true)
                } else {
                    Text(tr("Henüz kayıt yok."), fontSize = 17.sp)
                }
            }
        }
        entries.drop(page * per).take(per).forEach { entry ->
            val action = entry.action ?: when {
                live && toc == "bm" -> "bookmarkGo:${entry.page}"
                live && toc == "ink" -> if (entry.page == 0) "inkGo:notebook" else "inkGo:${entry.page}"
                else -> "jump:${entry.page}"
            }
            if (entry.deleteAction != null) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    EntryRow(entry.label.take(90), entry.detail, action, entry.icon, modifier = Modifier.weight(1f))
                    B("trash", "Sil", entry.deleteAction, io = true)
                }
            } else {
                EntryRow(entry.label, entry.detail, action, entry.icon, entry.selected)
            }
        }
    }
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (toc) {
            "toc" -> if (live) {
                T(stringResource(R.string.tools_book_map), "bookMap")
                if (book.fixed && entries.isNotEmpty()) T(stringResource(R.string.tools_page_browser), "pdfPreview:4")
            }
            "bm" -> if (live) {
                val bookmarked = p in bookmarks
                T(stringResource(if (bookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add), "bm", selected = bookmarked)
            }
            "find" -> {
                val dispatch = LocalDispatch.current
                ReaderField(state.s("r.find"), { dispatch("set:r.find:$it") }, "Kitapta ara", Modifier.weight(1f))
            }
            "ink" -> if (live) T(stringResource(R.string.tools_ink_pdf_export), "exportInkPdf", Modifier.weight(2f, fill = false))
                else T("PNG / PDF olarak dışa aktar", "stub:El yazısı PNG veya PDF olarak kaydedildi")
            "notes" -> if (live) {
                if (notesSelectMode) {
                    if (selectableIds.isNotEmpty()) {
                        T(stringResource(R.string.reader_notes_select_all), "notesSelectAll:${selectableIds.joinToString(",")}", horizontalPadding = 10.dp, fontSize = 13)
                    }
                    if (notesSelectedIds.isNotEmpty()) {
                        T(stringResource(R.string.reader_notes_export_selected, notesSelectedIds.size), "exportSelectedNotes", selected = true, horizontalPadding = 10.dp, fontSize = 13)
                        T(stringResource(R.string.reader_notes_delete_selected, notesSelectedIds.size), "set:r.notes.confirmDelete:true", horizontalPadding = 10.dp, fontSize = 13)
                    }
                } else {
                    T(stringResource(R.string.tools_notes_export), "exportNotes")
                    if (book.fixed) T(stringResource(R.string.reader_pen_marks), "inkMarks")
                }
            } else T("Markdown olarak dışa aktar", "stub:Vurgu ve notlar Markdown olarak kaydedildi")
        }
        if (toc != "find") Spacer(Modifier.weight(1f))
        if (sheet) Caption(stringResource(R.string.reader_total, entries.size))
        if (pages > 1) Pager("tpage", page, pages)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LiveSearch(state: UiState, height: Dp) {
    val dispatch = LocalDispatch.current
    val focus = LocalFocusManager.current
    val query = state.s("r.find")
    val marks = state.s("r.search.scope") == "marks"
    val items = state.list("r.search.results").filterIsInstance<ReaderResult>()
    val pdf = state.catalog != null && state.books.firstOrNull { it.id == state.i("r.book") }?.f == "PDF"
    val controlsHeight = if (pdf) 308f else 260f
    val perPage = ((height.value * .4f - controlsHeight) / 50).toInt().coerceAtLeast(1)
    val pages = ceil(items.size.toDouble() / perPage).toInt()
    val current = state.i("r.tocPage").coerceIn(0, (pages - 1).coerceAtLeast(0))
    CompositionLocalProvider(LocalDispatch provides { action ->
        focus.clearFocus()
        dispatch(action)
    }) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("İçindekiler", "set:r.toc:toc")
            ReaderField(query, { dispatch("set:r.find:$it") }, "Kitapta ara", Modifier.weight(1f), onDone = { dispatch("searchBook") })
            T("Ara", "searchBook", disabled = query.isBlank() && !marks)
        }
        StateSegment(
            "r.search.scope", if (marks) "marks" else "content",
            "content" to stringResource(R.string.reader_search_content),
            "marks" to stringResource(R.string.reader_search_marks),
            modifier = Modifier.fillMaxWidth(),
        )
        if (pdf && !marks) T(stringResource(R.string.tools_pdf_ocr), "pdfOcr")
    }
    if (state.s("r.search.status") == "ready") Strong(stringResource(R.string.reader_search_count, items.size))
    Column(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
        when (state.s("r.search.status")) {
            "busy" -> Caption(stringResource(R.string.tools_searching))
            "empty" -> Caption(stringResource(R.string.tools_no_results))
            "error" -> Caption(stringResource(R.string.tools_search_error))
            else -> items.drop(current * perPage).take(perPage).forEach { result ->
                EntryRow(result.text, if (result.page > 0) stringResource(R.string.reader_page_short, result.page) else "EPUB",
                    "searchHit:${result.id}", match = state.s("r.search.query"))
            }
        }
    }
    if (pages > 1) Pager("tpage", current, pages)
}

@Composable
private fun bookNotes(id: Int, hl: String, page: Int): List<Entry> {
    val catalog = stringArrayResource(R.array.reader_demo_notes)
    val items = listOf(
        Triple(0, 28, "Gri dolgu" to true),
        Triple(0, 104, "Düz çizgi" to false),
        Triple(9, 61, "Çerçeve" to true),
        Triple(24, 12, "Dalgalı çizgi" to false),
        Triple(17, 3, "Düz çizgi" to true),
    ).mapIndexedNotNull { i, (book, atPage, style) ->
        if (book != id) return@mapIndexedNotNull null
        val details = tr(style.first) + if (style.second) " · " + tr("notlu") else ""
        Entry(atPage, "“${catalog[i]}”", "$details · " + stringResource(R.string.reader_page_short, atPage))
    }
    if (hl.isEmpty()) return items
    val style = when (hl) {
        "fill" -> "Gri dolgu"
        "wave" -> "Dalgalı çizgi"
        "box" -> "Çerçeve"
        else -> "Düz çizgi"
    }
    return items + Entry(page, "“${stringResource(R.string.reader_sample_mark)}”",
        tr(style) + " · " + stringResource(R.string.reader_page_short, page))
}

@Composable
internal fun EntryRow(
    label: String, detail: String, action: String, icon: String? = null, selected: Boolean = false, match: String = "",
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    MirroredRow(
        modifier
            .height(50.dp)
            .background(Paper)
            .then(
                if (selected) Modifier.drawBehind {
                    drawRect(Ink, Offset.Zero, Size(3.dp.toPx(), size.height))
                } else Modifier
            )
            .bottomRule(1.dp)
            .action(action)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, color = Ink)
        val snippet = buildAnnotatedString {
            append(label)
            if (match.isNotEmpty()) {
                val position = label.indexOf(match, ignoreCase = true)
                if (position >= 0) addStyle(
                    SpanStyle(fontWeight = FontWeight.ExtraBold, textDecoration = TextDecoration.Underline),
                    position,
                    position + match.length,
                )
            }
        }
        Text(snippet, Modifier.weight(1f), color = Ink, fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = InkSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun Strong(label: String, modifier: Modifier = Modifier) =
    Text(tr(label), modifier, fontSize = 15.sp, fontWeight = FontWeight.Bold)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePresetSection(state: UiState) {
    val dispatch = LocalDispatch.current
    val active = state.s("r.theme")
    val builtIn = listOf(
        "Varsayılan" to tr("Varsayılan"),
        "Sıkı" to tr("Sıkı"),
        "Ferah" to tr("Ferah"),
        "Büyük punto" to tr("Büyük punto"),
        "Kalın" to stringResource(R.string.reader_theme_bold),
        "Gece" to stringResource(R.string.reader_theme_night),
    )
    val custom0 = state.customTheme(0)
    val custom1 = state.customTheme(1)
    val custom0Label = if (custom0.name == "Özel 1") stringResource(R.string.reader_theme_custom_1) else custom0.name
    val custom1Label = if (custom1.name == "Özel 2") stringResource(R.string.reader_theme_custom_2) else custom1.name
    val editingSlot = when (active) {
        "custom:0" -> 0
        "custom:1" -> 1
        else -> null
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Strong("Tema")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            builtIn.forEach { (key, label) ->
                T(label, "theme:$key", selected = active == key, horizontalPadding = 10.dp, fontSize = 13)
            }
            T(custom0Label, "theme:custom:0", selected = active == "custom:0", horizontalPadding = 10.dp, fontSize = 13)
            T(custom1Label, "theme:custom:1", selected = active == "custom:1", horizontalPadding = 10.dp, fontSize = 13)
        }
        if (editingSlot != null) {
            val slotTheme = state.customTheme(editingSlot)
            val fallbackName = if (editingSlot == 0) stringResource(R.string.reader_theme_custom_1) else stringResource(R.string.reader_theme_custom_2)
            var nameDraft by remember(editingSlot, slotTheme.name) {
                mutableStateOf(if (slotTheme.name == "Özel 1" || slotTheme.name == "Özel 2") fallbackName else slotTheme.name)
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReaderField(
                    value = nameDraft,
                    onChange = { nameDraft = it },
                    label = stringResource(R.string.reader_theme_name_hint),
                    modifier = Modifier.weight(1f),
                    onDone = { dispatch("themeSave:$editingSlot:${nameDraft.trim()}") },
                )
                T(
                    stringResource(R.string.reader_theme_save),
                    "themeSave:$editingSlot:${nameDraft.trim()}",
                    selected = true,
                    horizontalPadding = 10.dp,
                    fontSize = 13,
                )
                if (slotTheme.saved) {
                    T(
                        stringResource(R.string.reader_theme_reset),
                        "themeReset:$editingSlot",
                        horizontalPadding = 10.dp,
                        fontSize = 13,
                    )
                }
            }
        } else {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                T(
                    stringResource(R.string.reader_theme_save_as, custom0Label),
                    "themeSave:0:${custom0.name}",
                    horizontalPadding = 10.dp,
                    fontSize = 12,
                )
                T(
                    stringResource(R.string.reader_theme_save_as, custom1Label),
                    "themeSave:1:${custom1.name}",
                    horizontalPadding = 10.dp,
                    fontSize = 12,
                )
            }
        }
    }
}

@Composable
private fun BackgroundColorRow(state: UiState) {
    val activeBg = state.readingBackground()
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Strong(stringResource(R.string.reader_bg_color), Modifier.width(128.dp))
        Segment(
            listOf(
                Choice(stringResource(R.string.reader_bg_document), "set:r.bg:doc", activeBg == "doc"),
                Choice(stringResource(R.string.reader_bg_light), "set:r.bg:light", activeBg == "light"),
                Choice(stringResource(R.string.reader_bg_sepia), "set:r.bg:sepia", activeBg == "sepia"),
                Choice(stringResource(R.string.reader_bg_night), "set:r.bg:night", activeBg == "night"),
            ),
            Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookFlow(state: UiState) {
    if (state.catalog != null) {
        // The advanced settings open as their own list, as the More menu's lists do, instead of
        // being added under the basic ones until the panel has to scroll.
        if (state.b("r.adv")) {
            SubListBackRow(tr("Gelişmiş ayarlar"), "set:r.adv:false")
            Scope(state)
            ThemePresetSection(state)
            BackgroundColorRow(state)
            ReaderControl(state, "r.f.weight", "Kalınlık", 300.0, 800.0, 100.0)
            ReaderControl(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0, "dp")
            LabeledSegment(state, "Hizalama", "r.a.align", "left" to "Sola", "justify" to "İki yana")
            LabeledSegment(state, "Sütun", "r.a.cols", "auto" to "Otomatik", "1" to "Tek", "2" to "Çift")
            Option("Heceleme", Modifier.fillMaxWidth()) { Toggle("r.a.hyph", state.b("r.a.hyph")) }
            Option("Paragraf girintisi", Modifier.fillMaxWidth()) { Toggle("r.a.indent", state.b("r.a.indent")) }
            Option("Yayıncı stilini yok say", Modifier.fillMaxWidth()) { Toggle("r.a.nopub", state.b("r.a.nopub")) }
            ReaderControl(state, "r.a.para", "Paragraf aralığı", 0.0, 1.5, .1, "rem")
            ReaderControl(state, "r.a.letter", "Karakter aralığı", 0.0, .15, .01, "rem")
            if (state.books.firstOrNull { it.id == state.i("r.book") }?.f == "TXT") {
                Option("Karakter kodlaması", Modifier.fillMaxWidth()) {
                    StateSegment(state, "r.a.enc", "UTF-8" to "UTF-8", "Windows-1254" to "Windows-1254", "ISO-8859-9" to "ISO-8859-9")
                }
            }
            return
        }
        ThemePresetSection(state)
        BackgroundColorRow(state)
        ReaderControl(state, "r.f.size", "Yazı boyutu", 12.0, 36.0, 1.0, "pt")
        FontPreviewCards(state, includeDyslexic = true)
        ReaderControl(state, "r.f.line", "Satır aralığı", 1.0, 2.2, .05)
        MarginPresetRow(state)
        MenuListRow(label = tr("Gelişmiş ayarlar"), action = "set:r.adv:true")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            T(stringResource(R.string.reader_make_default), "saveDefaultAppearance")
            if (state.s("r.scope") == "book") {
                T(stringResource(R.string.tools_reset_book_appearance), "resetBookAppearance")
            }
        }
        return
    }
    val advanced = state.b("r.adv")
    ThemePresetSection(state)
    BackgroundColorRow(state)
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StateSegment(state, "r.scope", "all" to "Tüm kitaplar", "book" to "Bu kitap", modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        StateSegment(state, "r.adv", "false" to "Temel", "true" to "Gelişmiş", modifier = Modifier.weight(1f))
    }
    if (advanced) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Başlık yazı tipi", Modifier.weight(1f)) { StateSegment(state, "r.a.head", "serif" to "Serif", "sans" to "Sans") }
                Option("Hizalama", Modifier.weight(1f)) { StateSegment(state, "r.a.align", "left" to "Sola", "justify" to "İki yana") }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Heceleme", Modifier.weight(1f)) { Toggle("r.a.hyph", state.b("r.a.hyph")) }
                Option("Paragraf girintisi", Modifier.weight(1f)) { Toggle("r.a.indent", state.b("r.a.indent")) }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Sütun", Modifier.weight(1f)) { StateSegment(state, "r.a.cols", "1" to "Tek", "2" to "Çift") }
                Option("Akış", Modifier.weight(1f)) { StateSegment(state, "r.a.mode", "page" to "Sayfa", "scroll" to "Kaydırma") }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Metin yönü", Modifier.weight(1f)) { StateSegment(state, "r.a.dir", "ltr" to "Soldan", "rtl" to "Sağdan") }
                Option("Yayıncı stilini yok say", Modifier.weight(1f)) { Toggle("r.a.nopub", state.b("r.a.nopub")) }
            }
        }
        ReaderControl(state, "r.a.para", "Paragraf aralığı", 0.0, 24.0, 2.0, "dp")
        ReaderControl(state, "r.a.letter", "Karakter aralığı", 0.0, 3.0, .5, "dp")
        ReaderControl(state, "r.a.dark", "Koyu güçlendirme", 0.0, 100.0, 5.0)
        ReaderControl(state, "r.a.light", "Açık renk ağartma", 0.0, 100.0, 5.0)
        Option("Karakter kodlaması", Modifier.fillMaxWidth()) {
            StateSegment(state, "r.a.enc", "UTF-8" to "UTF-8", "Windows-1254" to "Windows-1254", "ISO-8859-9" to "ISO-8859-9")
        }
    } else {
        ReaderControl(state, "r.f.size", "Yazı boyutu", 12.0, 36.0, 1.0, "pt")
        FontPreviewCards(state, includeDyslexic = false)
        ReaderControl(state, "r.f.weight", "Kalınlık", 300.0, 800.0, 100.0)
        ReaderControl(state, "r.f.line", "Satır aralığı", 1.0, 2.2, .05)
        MarginPresetRow(state)
        ReaderControl(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0, "dp")
    }
}

@Composable
private fun FontPreviewCards(state: UiState, includeDyslexic: Boolean) {
    val context = LocalContext.current
    val live = state.catalog != null
    val active = state.s("r.f.family")
    val customName = state.s("r.f.customName")
    val customPath = state.s("r.f.customPath")
    val accessibleDfa = remember(context) {
        runCatching { FontFamily(Typeface.createFromAsset(context.assets, "readium/readium-css/fonts/AccessibleDfA.otf")) }.getOrNull()
    }
    val iaDuospace = remember(context) {
        runCatching { FontFamily(Typeface.createFromAsset(context.assets, "readium/readium-css/fonts/iAWriterDuospace-Regular.ttf")) }.getOrNull()
    }
    val openDyslexic = remember(context) {
        runCatching { FontFamily(Typeface.createFromAsset(context.assets, "readium/fonts/OpenDyslexic-Regular.otf")) }.getOrNull()
    }
    val customFont = remember(customPath) {
        if (customPath.isEmpty()) null else runCatching {
            val file = java.io.File(customPath)
            if (file.isFile) FontFamily(Typeface.createFromFile(file)) else null
        }.getOrNull()
    }
    val cards = buildList {
        add(Triple("serif", "Serif", FontFamily.Serif))
        add(Triple("sans", "Sans", FontFamily.SansSerif))
        add(Triple("mono", "Mono", FontFamily.Monospace))
        if (accessibleDfa != null) add(Triple("accessible_dfa", "AccessibleDfA", accessibleDfa))
        if (iaDuospace != null) add(Triple("ia_duospace", "iA Duospace", iaDuospace))
        if (includeDyslexic && (openDyslexic != null || !live)) {
            add(Triple("dyslexic", "OpenDyslexic", openDyslexic ?: FontFamily.SansSerif))
        }
        if (customName.isNotEmpty() && (customFont != null || !live)) {
            add(Triple("custom", customName, customFont ?: FontFamily.Serif))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Strong("Yazı tipi")
            T(stringResource(R.string.reader_import_font_faces), if (live) "importFont" else "stub:Klasörden TTF/OTF seçilir", horizontalPadding = 10.dp, fontSize = 13)
        }
        cards.chunked(3).forEach { rowCards ->
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowCards.forEach { (key, label, family) ->
                    val selected = active == key
                    Column(
                        Modifier
                            .weight(1f)
                            .height(68.dp)
                            .background(Paper)
                            .border(if (selected) 2.dp else 1.dp, Ink)
                            .semantics { this.selected = selected }
                            .action("set:r.f.family:$key")
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Aa", color = Ink, fontFamily = family, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(
                            label,
                            color = if (selected) Ink else InkSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(3 - rowCards.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MarginPresetRow(state: UiState) {
    val currentMargin = state.n("r.f.margin").roundToInt()
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Strong("Kenar", Modifier.width(128.dp))
        listOf("Dar" to 24, "Dengeli" to 56, "Geniş" to 96).forEach { (label, dpVal) ->
            val selected = kotlin.math.abs(currentMargin - dpVal) <= 10
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .background(Paper)
                    .border(if (selected) 2.dp else 1.dp, Ink)
                    .semantics { this.selected = selected }
                    .action("set:r.f.margin:$dpVal")
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tr(label),
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Option(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    MirroredRow(modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Strong(label, Modifier.padding(end = 8.dp))
        content()
    }
}

@Composable
private fun Scope(state: UiState) = LabeledSegment(
    state, "Geçerli olduğu yer", "r.scope", "all" to "Tüm kitaplar", "book" to "Bu kitap",
)

@Composable
internal fun LabeledSegment(state: UiState, label: String, path: String, vararg options: Pair<String, String>) {
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Strong(label, Modifier.width(128.dp))
        StateSegment(state, path, *options, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun LookFixed(state: UiState) {
    if (state.catalog != null) {
        val mode = state.s("r.pdf.layout", "page")
        StateSegment(
            "r.pdf.layout", mode,
            "page" to "Orijinal", "crop" to "Kenar kırpma", "columns" to "Sütun",
            "comic" to "Çizgi roman", "custom" to "Özel bölgeler",
            modifier = Modifier.fillMaxWidth(),
        )
        LayoutModeOptions(state, mode)
        LabeledSegment(state, "Yakınlaştırma", "r.pdf.zoom", "fit" to "Ekrana sığdır", "width" to "Genişliğe sığdır", "manual" to "Elle")
        ReaderControl(state, "r.pdf.manual", "Elle (%)", 100.0, 250.0, 10.0, "%")
        MenuListRow(label = stringResource(R.string.reader_layout_options), action = "panel:layout", lastRow = true)
        return
    }
    LabeledSegment(state, "Okuma teması", "r.pdf.theme", "orig" to "Orijinal", "net" to "Net görünüm",
        "scroll" to "Kaydırmalı", "two" to "Çift sayfa", "custom" to "Özel")
    LabeledSegment(state, "Yakınlaştırma", "r.pdf.zoom", "fit" to "Ekrana sığdır", "width" to "Genişliğe sığdır",
        "orig" to "Orijinal", "manual" to "Elle")
    ReaderControl(state, "r.pdf.manual", "Elle (%)", 50.0, 400.0, 10.0, "%")
    ReaderControl(state, "r.pdf.enh", "Güçlendirme", 0.0, 100.0, 25.0)
    Scope(state)
    Caption(tr("Yakınlaştırılmışken sürükleme sayfayı kaydırır, kenar dokunuşu sayfa çevirir. Ayrı kaydırma modu yoktur."))
}

/** The settings that belong to the chosen page layout; nothing for layouts that have none. */
@Composable
private fun LayoutModeOptions(state: UiState, mode: String) {
    when (mode) {
        "crop" -> {
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StateSegment(state, "r.pdf.crop", "auto" to "Otomatik", "manual" to "Elle", modifier = Modifier.weight(1f))
                T("Tek ve çift sayfa ayrı", "tog:r.pdf.odd", selected = state.b("r.pdf.odd"))
            }
            if (state.s("r.pdf.crop") == "manual") {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(R.string.tools_pdf_draw_crop), "pdfCropSelect", selected = state.b("r.pdf.cropSelect"))
                    T(stringResource(R.string.tools_pdf_clear_crop), "pdfManualCropReset",
                        disabled = state.s("r.pdf.cropRect").isEmpty() && state.s("r.pdf.cropRectOdd").isEmpty())
                }
            }
        }
        "comic" -> Caption(tr("Paneller ve sayfa çevirme sağdan sola sıralanır."))
        "custom" -> {
            val regionCount = state.strings("r.pdf.regions").size
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(stringResource(R.string.tools_pdf_regions_count, regionCount), Modifier.weight(1f))
                T("Bölge çiz", "pdfRegionSelect", selected = state.b("r.pdf.regionSelect"))
                T(stringResource(R.string.tools_pdf_clear_regions), "pdfRegionClear", disabled = regionCount == 0)
            }
        }
        else -> Unit
    }
}

@Composable
private fun LayoutPanel(state: UiState) {
    if (state.catalog != null) {
        SubListBackRow(stringResource(R.string.reader_layout_options), action = "panel:look")
        LabeledSegment(state, stringResource(R.string.tools_pdf_direction), "r.pdf.direction",
            "system" to stringResource(R.string.tools_device_default), "portrait" to stringResource(R.string.tools_pdf_portrait),
            "landscape" to stringResource(R.string.tools_pdf_landscape))
        Option(stringResource(R.string.tools_pdf_facing), Modifier.fillMaxWidth()) { Toggle("r.pdf.spread", state.b("r.pdf.spread")) }
        T(stringResource(R.string.tools_pdf_reset_appearance), "resetPdfAppearance")
        if (state.b("r.pdf.folderAvailable")) {
            T(stringResource(R.string.tools_pdf_save_folder), "savePdfFolderAppearance")
            if (state.b("r.pdf.folderProfile")) T(stringResource(R.string.tools_pdf_reset_folder), "resetPdfFolderAppearance")
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Strong("Önizleme ızgarası", Modifier.weight(1f))
            T("4 sayfa", "pdfPreview:4")
            T("9 sayfa", "pdfPreview:9")
        }
        return
    }
    val mode = state.s("r.pdf.layout")
    val layouts = listOf(Tool("orig", "page", "Orijinal"), Tool("crop", "crop", "Kenar kırpma"),
        Tool("cols", "columns", "Sütun"), Tool("comic", "comic", "Çizgi roman"),
        Tool("custom", "custom", "Özel bölgeler"), Tool("reflow", "reflow", "Yeniden akıt"))
    ToolGrid(layouts, 6) { tool, m ->
        B(tool.icon, tool.label, "set:r.pdf.layout:${tool.key}", m, selected = mode == tool.key, boxed = true)
    }
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (mode) {
            "crop" -> {
                StateSegment(state, "r.pdf.crop", "auto" to "Otomatik", "manual" to "Elle", modifier = Modifier.weight(1f))
                T("Tek ve çift sayfa ayrı", "tog:r.pdf.odd", selected = state.b("r.pdf.odd"))
            }
            "cols" -> {
                Caption(tr("2×2 bölge · sayfa çevirme bölgeleri sırayla izler"), Modifier.weight(1f))
                T("Bölgeleri düzenle", "stub:Bölge sayısı ve okuma sırası seçilir")
            }
            "comic" -> Caption(tr("Paneller ve sayfa çevirme sağdan sola sıralanır."))
            "custom" -> {
                Caption(tr("3 bölge tanımlı"), Modifier.weight(1f))
                T("Bölge çiz", "stub:Sayfa üstünde dikdörtgen çizilir")
                T("Sırala", "stub:Bölgelere dokunarak sıra verilir")
            }
            "reflow" -> {
                StateSegment(state, "r.pdf.reflowKind", "text" to "Metin tabanlı PDF", modifier = Modifier.weight(1f))
                T("Taranmış (sonraki sürüm)", "", disabled = true)
            }
            else -> Caption(tr("Dosyadaki düzen olduğu gibi gösterilir."))
        }
    }
    LabeledSegment(state, "Önizleme ızgarası", "r.pdf.grid", "1" to "1 sayfa", "4" to "4 sayfa", "9" to "9 sayfa")
    Scope(state)
}

@Composable
private fun MorePanel(state: UiState) {
    val more = state.s("r.more")
    when (more) {
        "split" -> {
            SubHeading("Bölünmüş görünüm")
            val modes = listOf(Tool("doc", "columns", "Aynı belge"), Tool("other", "books", "Başka belge"),
                Tool("ink", "pen", "El yazısı notu"), Tool("text", "note", "Metin notu"))
            ToolGrid(modes, 4) { tool, m ->
                B(tool.icon, tool.label, "split:${tool.key}", m, selected = state.s("r.split") == tool.key, boxed = true)
            }
            LabeledSegment(state, "Bölme yönü", "r.splitStyle", "h" to "Yan yana", "v" to "Alt alta")
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(tr("Not belgeye bağlanır ve onun adını alır."), Modifier.weight(1f))
                T("Bölmeyi kapat", "set:r.split:null", disabled = state.s("r.split").isEmpty())
            }
        }
        "screen" -> {
            SubHeading("Ekran")
            ReaderControl(state, "r.scr.contrast", "Kontrast", 0.0, 100.0, 5.0)
            if (state.color) {
                ReaderControl(state, "r.scr.sat", "Doygunluk", 0.0, 100.0, 5.0)
                ReaderControl(state, "r.scr.bright", "Renk parlaklığı", 0.0, 100.0, 5.0)
                Option("Resim sadeleştirme", Modifier.fillMaxWidth()) { Toggle("r.scr.simplify", state.b("r.scr.simplify")) }
            } else {
                Caption(tr("Doygunluk, renk parlaklığı ve resim sadeleştirme yalnız renkli e-ink ekranda görünür."))
            }
            Scope(state)
        }
        else -> {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong("Yenileme modu", Modifier.width(128.dp))
                StateSegment(state, "r.rf.mode", "regal" to "Kalite (Regal)", "fast" to "Hızlı", modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                StateSegment(state, "r.rf.depth", "normal" to "Normal", "deep" to "Yoğun", modifier = Modifier.weight(1f))
            }
            LabeledSegment(state, "Tam yenileme (sayfada bir)", "r.rf.every",
                "1" to "1", "3" to "3", "5" to "5", "10" to "10", "30" to "30", "50" to "50", "0" to "Kapalı")
            val live = state.catalog != null
            val tools = listOf(
                Tool("zact:pen", "pen", "El yazısı"), Tool("set:r.more:split", "columns", "Bölünmüş görünüm"),
                Tool("set:r.more:screen", "screen", "Ekran"), Tool("tts", "speak", "Sesli okuma"),
                Tool(if (live) "boox:refresh" else "stub:Tam yenileme yapıldı", "refresh", "Şimdi tam yenile"),
                Tool(if (live) "rotateScreen" else "stub:Ekran yönü: yatay", "rotate", "Döndür"), Tool("go:zones", "touch", "Dokunma bölgeleri"),
                Tool("go:qbset", "quick", "Hızlı çubuk"), Tool("tog:r.status", "status", "Durum çubuğu"),
                Tool(if (live) "split:ink" else "stub:Not için boş sayfa eklendi", "addpage", "Boş sayfa ekle"),
                Tool(if (live) "exportNotes" else "stub:Vurgu ve notlar Markdown olarak kaydedildi", "share", "Notları dışa aktar"),
                Tool("go:settings", "settings", "Tüm ayarlar"),
            )
            ToolGrid(tools, 4) { tool, m ->
                val selected = when (tool.icon) {
                    "pen" -> state.b("r.pen.on")
                    "columns" -> state.s("r.split").isNotEmpty()
                    "speak" -> state.b("r.tts")
                    "status" -> state.b("r.status")
                    else -> false
                }
                val sub = when (tool.icon) {
                    "quick" -> tr(if (state.b("r.quick")) "Açık" else "Kapalı")
                    "status" -> tr(if (state.b("r.status")) "Açık" else "Kapalı")
                    else -> null
                }
                B(tool.icon, tool.label, tool.key, m, selected = selected, boxed = true, sub = sub)
            }
        }
    }
}

@Composable
private fun SubHeading(label: String) {
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SmallHeading(label)
        T("Geri", "set:r.more:null")
    }
}

@Composable
internal fun ToolGrid(
    tools: List<Tool>,
    columns: Int,
    content: @Composable (Tool, Modifier) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { content(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The book's index as a sheet down the left side, as the device's reader shows it: contents,
 * bookmarks, notes and handwriting under one header, one page of entries at a time.
 */
@Composable
internal fun ContentsSheet(state: UiState, book: DemoBook, viewportWidth: Dp, viewportHeight: Dp, modifier: Modifier) {
    val toc = state.s("r.toc").ifEmpty { "toc" }
    val wide = viewportWidth >= 600.dp
    val title = when (toc) {
        "bm" -> stringResource(R.string.reader_bookmarks_plain)
        "notes" -> stringResource(R.string.tools_annotations)
        "ink" -> tr("El yazısı")
        "find" -> tr("Kitapta ara")
        else -> tr("İçindekiler")
    }
    Column(
        modifier
            .then(if (wide) Modifier.fillMaxWidth(.5f) else Modifier.fillMaxWidth())
            .fillMaxHeight()
            .registerOverlayBounds("readingPanel")
            .background(Paper)
            .drawBehind {
                val line = 1.5.dp.toPx()
                drawRect(Ink, Offset(size.width - line, 0f), Size(line, size.height))
            }
            .consumeBackgroundTaps()
            .testTag("reader-contents"),
    ) {
        MirroredRow(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            B("back", "Kapat", "zact:menu", io = true)
            Text(title, Modifier.weight(1f), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.b("r.searchSupported")) B("search", "Kitapta ara", "set:r.toc:find", io = true, selected = toc == "find")
            if (toc == "bm") B("bookmark", stringResource(
                if (state.i("r.page") in state.ints("r.bms")) R.string.reader_bookmark_remove else R.string.reader_bookmark_add,
            ), "bm", io = true, selected = state.i("r.page") in state.ints("r.bms"))
        }
        val inkTab = book.fixed || state.list("r.splitInk.${book.id}").isNotEmpty()
        MirroredRow(Modifier.fillMaxWidth().height(52.dp).bottomRule(1.5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            ContentsTab("toc", tr("İçindekiler"), "toc", toc)
            ContentsTab("bookmark", stringResource(R.string.reader_bookmarks_plain), "bm", toc)
            ContentsTab("note", stringResource(R.string.tools_annotations), "notes", toc)
            if (inkTab) ContentsTab("pen", tr("El yazısı"), "ink", toc)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clipToBounds(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Contents(state, book, viewportHeight, sheet = true)
        }
    }
}

@Composable
private fun RowScope.ContentsTab(icon: String, label: String, key: String, current: String) {
    val active = key == current
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics { selected = active; contentDescription = label }
            .action("set:r.toc:$key", role = Role.Tab)
            .then(if (active) Modifier.drawBehind {
                drawRect(Ink, Offset(size.width * .3f, size.height - 3.dp.toPx()), Size(size.width * .4f, 3.dp.toPx()))
            } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, Modifier.size(26.dp), if (active) Ink else InkSecondary)
    }
}
