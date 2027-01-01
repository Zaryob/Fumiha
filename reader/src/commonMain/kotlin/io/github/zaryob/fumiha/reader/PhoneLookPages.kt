package io.github.zaryob.fumiha.reader

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import io.github.zaryob.fumiha.core.ui.InkSecondary
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.BlackSlider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.width
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Accent
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperDeep
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.currentDecimalSeparator
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.slidingFrame
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.disabledAlpha
import io.github.zaryob.fumiha.core.ui.EInkSwitch
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.PAGE_MARGIN_VERTICAL_MAX
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.abs
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.stringResource

/** The menu at the foot of a phone's page is the one in use: its pages have a form of their own. */
@Composable
internal fun phoneMenuForm(): Boolean = phoneReader()

/**
 * A value as a row of steps shows it: with as many decimals as its step has, and the decimal mark
 * of the reader's language.
 */
internal fun stepValueText(value: Double, step: Double, separator: Char = '.'): String {
    val decimals = when {
        step >= 1.0 -> 0
        step >= 0.1 -> 1
        else -> 2
    }
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    if (decimals == 0) return "$sign$scaled"
    return "$sign${scaled / scale}$separator${(scaled % scale).toString().padStart(decimals, '0')}"
}

/** Which of the three named line spacings [line] is, or none of them. */
internal fun lineSpacingPreset(line: Double): Double? = LINE_SPACING_PRESETS.firstOrNull { abs(it - line) < 0.08 }

/** The page under the type's settings on which a text file's encoding is chosen. */
internal const val ENCODING_PAGE = "encoding"

/** Narrow, the app's own, and wide: the same three the ready-made themes are set in. */
internal val LINE_SPACING_PRESETS = listOf(1.3, 1.55, 1.8)

/** The side margin's three named widths, as the tablet's row of them has. */
internal val MARGIN_PRESETS = listOf(24, 56, 96)

/**
 * How a flowing book looks, on a phone. The first page holds what is changed most often, each with
 * one touch; the type's own settings are a page under it, and the typeface, the spacing and the
 * themes are pages under that. Every page is short, so the book stays in sight over it and is seen
 * to change. Says whether it drew the first page.
 */
@Composable
internal fun PhoneLookFlow(state: UiState): Boolean {
    val sub = state.s("r.more")
    val up = "set:r.more:${sub.substringBeforeLast('/', "").ifEmpty { "null" }}"
    val scope = if (state.s("r.scope") == "book") stringResource(Res.string.reader_scope_only_book) else tr("Tüm kitaplar")
    when (sub.substringAfterLast('/')) {
        "themes" -> {
            PhonePageHead(tr("Tema"), up, "")
            PhoneThemePage(state)
        }
        "fonts" -> {
            PhonePageHead(tr("Yazı tipi"), up, scope)
            PhoneFontRows(state)
        }
        "spacing" -> {
            PhonePageHead(stringResource(Res.string.reader_look_spacing), up, "")
            PhoneStepRow(state, "r.f.line", "Satır aralığı", 1.0, 2.2, .05)
            PhoneStepRow(state, "r.a.para", "Paragraf aralığı", 0.0, 1.5, .1)
            PhoneStepRow(state, "r.a.letter", stringResource(Res.string.reader_letter_gap), 0.0, .15, .01)
            PhoneStepRow(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0)
            PhoneStepRow(state, "r.f.marginTop", stringResource(Res.string.reader_gap_top), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0)
            PhoneStepRow(state, "r.f.marginBottom", stringResource(Res.string.reader_gap_bottom), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, lastRow = true)
        }
        ENCODING_PAGE -> {
            Box(Modifier.padding(horizontal = 20.dp)) { PhonePageHead(stringResource(Res.string.reader_enc_title), up, stringResource(Res.string.reader_scope_only_book)) }
            PhoneEncodingRows(state)
        }
        "typography" -> {
            PhonePageHead(stringResource(Res.string.reader_look_type_settings), up, scope)
            MenuListRow(tr("Yazı tipi"), "set:r.more:typography/fonts", trailing = "${fontLabel(state, state.s("r.f.family"))} ›")
            val weights = listOf("İnce", "Normal", "Orta", "Yarı kalın", "Kalın", "Çok kalın").map { tr(it) }
            PhoneStepRow(state, "r.f.weight", "Kalınlık", 300.0, 800.0, 100.0,
                words = { weights[((it - 300.0) / 100.0).toInt().coerceIn(0, weights.lastIndex)] })
            MenuListRow(stringResource(Res.string.reader_look_spacing), "set:r.more:typography/spacing")
            PhoneTypeRows(state)
            MenuListRow(stringResource(Res.string.reader_themes_saved), "set:r.more:typography/themes", lastRow = true)
        }
        else -> {
            if (phoneOnSide()) {
                PhoneSideLook(state)
                return true
            }
            val spaces: @Composable (width: Dp?, row: @Composable (@Composable () -> Unit) -> Unit) -> Unit = { width, row ->
                val line = lineSpacingPreset(state.n("r.f.line"))
                val steps = listOf(Res.string.reader_margin_narrow, Res.string.reader_preset_normal, Res.string.reader_margin_wide)
                row {
                    PhoneChoiceRow(tr("Satır aralığı"), steps.mapIndexed { index, label ->
                        val value = LINE_SPACING_PRESETS[index]
                        Choice(stringResource(label), "set:r.f.line:$value", line == value)
                    }, width)
                }
                val margin = state.n("r.f.margin")
                row {
                    PhoneChoiceRow(tr("Kenar boşluğu"), steps.mapIndexed { index, label ->
                        val value = MARGIN_PRESETS[index]
                        Choice(stringResource(label), "set:r.f.margin:$value", abs(margin - value) <= 10)
                    }, width)
                }
            }
            if (phoneOpened()) {
                PhoneFoldLook(size = { PhoneTypeSizeRow(state, tight = true) }, spacing = { spaces(192.dp) { it() } }, grounds = { PhoneGroundTiles(state) })
                return true
            }
            // Whose settings these are is said on the pages under this one, where they are set one by one.
            // The rows are ruled off from one edge of the screen to the other; beside another page the menu keeps its own margin.
            val margins = if (state.menuOnSide()) 0.dp else 20.dp
            Box(Modifier.padding(horizontal = margins).height(52.dp), contentAlignment = Alignment.Center) { PhonePageHead(tr("Görünüm"), back = null, note = "") }
            Box(Modifier.padding(start = margins, top = 4.dp, end = margins, bottom = 12.dp)) { PhoneTypeSizeRow(state) }
            Box(Modifier.padding(start = margins, top = 4.dp, end = margins, bottom = 14.dp)) { PhoneGroundTiles(state) }
            // Which way the screen is held is asked here, on the page that says how the book looks:
            // it is asked for often, and it was four touches deep in the reading settings.
            PhoneDirectionRow(
                state, FLOW_SCREEN_DIRECTION,
                Modifier.fillMaxWidth().topRule(1.dp, Hairline).padding(start = margins, top = 10.dp, end = margins, bottom = 10.dp)
                    .testTag("reader-look-direction"),
            )
            spaces(null) { content ->
                Box(
                    Modifier.fillMaxWidth().topRule(1.dp, Hairline).heightIn(min = 58.dp).padding(horizontal = margins, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { content() }
            }
            val more = stringResource(Res.string.reader_look_type_more)
            MirroredRow(
                Modifier.fillMaxWidth().topRule(1.dp, Hairline).heightIn(min = 56.dp).testTag("reader-look-type")
                    .semantics { contentDescription = more }.action("set:r.more:typography", role = Role.Button).padding(horizontal = margins, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(more, Modifier.weight(1f), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
                Text("›", color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
            }
            return true
        }
    }
    return false
}

/**
 * How a flowing book looks, on a phone on its side: two low rows across the foot of the page, so
 * the lines over them are seen to change. The first has the size, the four grounds and the cross;
 * the second the two spacings and the way to the type's own settings.
 */
@Composable
private fun PhoneSideLook(state: UiState) {
    val shut = tr("Kapat")
    val steps = listOf(Res.string.reader_margin_narrow, Res.string.reader_preset_normal, Res.string.reader_margin_wide)
    val line = lineSpacingPreset(state.n("r.f.line"))
    val margin = state.n("r.f.margin")
    // A smaller phone keeps the names whole and gives the choices less room.
    val choices = if (LocalWindowLayout.current.widthDp < 740) 132.dp else 170.dp
    MirroredRow(Modifier.fillMaxWidth().padding(start = 18.dp, top = 12.dp, end = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(226.dp)) { PhoneTypeSizeRow(state, height = 48) }
        Box(Modifier.weight(1f)) { PhoneGroundTiles(state) }
        Box(
            Modifier.size(48.dp).testTag("reader-look-close").semantics { contentDescription = shut }.eInkAlone().action("panel:look", role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon("close", Modifier.size(20.dp), Ink) }
    }
    MirroredRow(Modifier.fillMaxWidth().topRule(1.dp, Hairline).heightIn(min = 62.dp).padding(start = 18.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        @Composable
        fun choice(label: String, options: List<Choice>) = MirroredRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, Modifier.weight(1f), color = Ink, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Segment(options, Modifier.width(choices))
        }
        choice(tr("Satır aralığı"), steps.mapIndexed { index, label ->
            val value = LINE_SPACING_PRESETS[index]
            Choice(stringResource(label), "set:r.f.line:$value", line == value)
        })
        choice(tr("Kenar boşluğu"), steps.mapIndexed { index, label ->
            val value = MARGIN_PRESETS[index]
            Choice(stringResource(label), "set:r.f.margin:$value", abs(margin - value) <= 10)
        })
        Box(Modifier.height(48.dp).testTag("reader-look-type").action("set:r.more:typography", role = Role.Button).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center) {
            Text(tr("Yazı tipi") + " ›", color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                maxLines = 1, softWrap = false)
        }
    }
}

/**
 * How a book of fixed pages looks, on a phone. The first page holds how the page is laid on the
 * screen and its ground; what is set once for a book is a short page each under it: the contrast,
 * the cropping and splitting, and which way the book is held. A PDF read as text has the type's
 * settings in their place. Says whether it drew the first page.
 */
@Composable
internal fun PhoneLookFixed(state: UiState, isPdf: Boolean): Boolean {
    val mode = state.s("r.pdf.layout", "page")
    val text = mode == "reflow" && isPdf
    val up = "set:r.more:null"
    when (state.s("r.more")) {
        "pdfTone" -> {
            PhonePageHead(stringResource(Res.string.reader_pdf_look_tone), up, "")
            val tones = listOf(
                Triple("r.pdf.contrast", tr("Kontrast"), "contrast"),
                Triple("r.pdf.enh", stringResource(Res.string.reader_tone_dark), "enh"),
                Triple("r.pdf.bleach", stringResource(Res.string.reader_tone_light), "bleach"),
                Triple("r.pdf.sharpen", stringResource(Res.string.reader_pdf_sharpen), "sharpen"),
                Triple("r.pdf.watermark", stringResource(Res.string.reader_tone_watermark), "watermark"),
            )
            tones.forEach { (path, label, key) -> PhoneSlideRow(state, path, label, key) }
            val dispatch = LocalDispatch.current
            val changed = tones.any { state.n(it.first) != 0.0 }
            Box(Modifier.fillMaxWidth().height(58.dp).topRule(1.dp, Hairline).alpha(if (changed) 1f else .45f).testTag("pdf-tone-reset")
                .semantics { role = Role.Button }.clickable(enabled = changed) { tones.forEach { dispatch("set:${it.first}:0") } },
                contentAlignment = Alignment.CenterStart) {
                Text(stringResource(Res.string.reader_tone_reset), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
            }
            return false
        }
        "pdfCrop" -> {
            PhonePageHead(stringResource(Res.string.reader_pdf_look_crop), up, "")
            // The rows part themselves with their rules, so the page's own gap does not come between them.
            Column(Modifier.fillMaxWidth()) { PhoneCropRows(state, mode) }
            return false
        }
        "pdfTurn" -> {
            PhonePageHead(stringResource(Res.string.reader_pdf_look_turn), up, "")
            PhoneTurnPage(state)
            return false
        }
        "fonts" -> if (text) {
            PhonePageHead(tr("Yazı tipi"), up, "")
            PhoneFontRows(state)
            return false
        }
        "spacing" -> if (text) {
            PhonePageHead(stringResource(Res.string.reader_look_spacing), up, "")
            PhoneStepRow(state, "r.f.line", "Satır aralığı", 1.1, 2.2, .05)
            PhoneStepRow(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0)
            PhoneStepRow(state, "r.f.marginTop", stringResource(Res.string.reader_margin_top), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0)
            PhoneStepRow(state, "r.f.marginBottom", stringResource(Res.string.reader_margin_bottom), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, lastRow = true)
            LiveTextLayoutControls(state, weight = false)
            return false
        }
    }
    PhonePageHead(tr("Görünüm"), back = null, note = "")
    // The three ways most pages are read in; the rarer ones are on the page for cropping and splitting.
    MirroredRow(Modifier.fillMaxWidth().testTag("pdf-look-layout"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PhoneModeTile("page", stringResource(Res.string.reader_pdf_look_page), "set:r.pdf.layout:page", mode == "page")
        PhoneModeTile("crop", stringResource(Res.string.reader_pdf_look_cropped), "set:r.pdf.layout:crop", mode == "crop")
        if (isPdf && pdfReflows) PhoneModeTile("reflow", stringResource(Res.string.reader_pdf_look_text), "set:r.pdf.layout:reflow", mode == "reflow")
    }
    if (text) {
        PhoneTypeSizeRow(state)
        PhoneGroundTiles(state, fixed = true)
        MenuListRow(tr("Yazı tipi"), "set:r.more:fonts", trailing = "${fontLabel(state, state.s("r.f.family"))} ›")
        MenuListRow(stringResource(Res.string.reader_look_spacing), "set:r.more:spacing")
    } else {
        StateSegment(state, "r.pdf.zoom", "fit" to "Ekrana sığsın", "width" to "Eni sığsın",
            "manual" to "${tr("Elle")} ${percent(state.n("r.pdf.manual").coerceIn(100.0, 250.0).toInt())}",
            modifier = Modifier.fillMaxWidth())
        if (state.s("r.pdf.zoom") == "manual") PhoneStepRow(state, "r.pdf.manual", "Elle (%)", 100.0, 250.0, 10.0, lastRow = true)
        if (isPdf) PdfLandscapeSpread(state)
        PhoneGroundTiles(state, fixed = true)
    }
    // Which way the screen is held, on the page that says how the page is laid out.
    PhoneDirectionRow(
        state, "r.pdf.direction",
        Modifier.fillMaxWidth().topRule(1.dp, Hairline).padding(horizontal = 20.dp, vertical = 10.dp).testTag("pdf-look-direction"),
    )
    MenuListRow(stringResource(Res.string.reader_pdf_look_tone), "set:r.more:pdfTone", modifier = Modifier.testTag("pdf-look-tone"))
    MenuListRow(stringResource(Res.string.reader_pdf_look_crop), "set:r.more:pdfCrop", modifier = Modifier.testTag("pdf-look-crop"))
    MenuListRow(stringResource(Res.string.reader_pdf_look_turn), "set:r.more:pdfTurn", modifier = Modifier.testTag("pdf-look-turn"), lastRow = true)
    return true
}

/**
 * The offer over the foot of a PDF's page whose type stays small on a phone: one touch reads the
 * page as text, the cross sends the offer away, and either way it is not made in that book again.
 */
@Composable
internal fun PdfTextOffer(modifier: Modifier = Modifier, cropToo: Boolean = false) {
    val dispatch = LocalDispatch.current
    val shut = tr("Kapat")
    Column(modifier.fillMaxWidth().risenEdge(1.dp).background(Paper).consumeBackgroundTaps().testTag("pdf-text-offer")) {
        MirroredRow(Modifier.fillMaxWidth().height(46.dp).padding(start = 20.dp, end = 6.dp)) {
            Text(stringResource(Res.string.reader_pdf_small_type), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(48.dp).semantics { contentDescription = shut }.eInkAlone().action("pdfTextOffer:close", role = Role.Button),
                contentAlignment = Alignment.Center) { Icon("close", Modifier.size(20.dp), Ink) }
        }
        MirroredRow(Modifier.fillMaxWidth().padding(start = 20.dp, top = 2.dp, end = 20.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable
            fun way(label: String, tag: String, onTouch: () -> Unit) = Box(
                Modifier.weight(1f).height(52.dp).background(PaperTint).testTag(tag).semantics { role = Role.Button }
                    .clickable(onClick = onTouch).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1,
                overflow = TextOverflow.Ellipsis) }
            // A page that still has its margins can lose them first; that alone often makes the type large enough.
            if (cropToo) way(stringResource(Res.string.reader_pdf_crop_edges), "pdf-text-offer-crop") {
                dispatch("set:r.pdf.layout:crop"); dispatch("pdfTextOffer:close")
            }
            if (pdfReflows) way(stringResource(Res.string.reader_pdf_read_as_text), "pdf-text-offer-read") { dispatch("pdfTextOffer:read") }
        }
    }
}

/** One way a PDF's page is laid out, as a tile: a small picture of it over its name, in a heavy frame of the book's colour while it is the one in use. */
@Composable
private fun RowScope.PhoneModeTile(icon: String, label: String, action: String, chosen: Boolean) {
    Column(
        Modifier.weight(1f).height(68.dp).border(if (chosen) 2.5.dp else 1.dp, if (chosen) Accent else HairlineStrong)
            .semantics { contentDescription = label; selected = chosen }.action(action, role = Role.RadioButton),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(22.dp), Ink)
        Text(label, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontFamily = UiFont,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Which way the screen is held: the device's own way, portrait, or landscape. A book of fixed pages
 * keeps its own setting and a flowing book shares one, so the caller says which of the two is set.
 */
@Composable
internal fun PhoneDirectionRow(state: UiState, path: String, modifier: Modifier = Modifier) {
    val held = state.s(path).takeIf { it == "portrait" || it == "landscape" } ?: "system"
    // One line, as the spacing rows above it have: the page stays short and the book stays in sight.
    MirroredRow(modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.reader_settings_turn), Modifier.weight(1f), color = Ink, fontSize = 14.sp, lineHeight = 17.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Segment(
            listOf("system" to Res.string.tools_device_default, "portrait" to Res.string.tools_pdf_portrait, "landscape" to Res.string.tools_pdf_landscape)
                .map { (key, name) -> Choice(stringResource(name), "set:$path:$key", held == key) },
            Modifier.width(192.dp),
        )
    }
}
/**
 * The head of one of the look's pages: the way back to the page above it, its name, which books
 * the settings are for, and the cross that shuts the menu's page.
 */
@Composable
private fun PhonePageHead(title: String, back: String?, note: String) {
    val backLabel = tr("Geri")
    val shut = tr("Kapat")
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp).pulledDownTo("panel:look")) {
        if (back != null) Box(
            Modifier.padding(end = 2.dp).size(width = eInkTouchSize(36.dp), height = 48.dp).testTag("reader-look-back").semantics { contentDescription = backLabel }
                .eInkAlone().action(back, role = Role.Button),
            contentAlignment = if (LocalEInk.current) Alignment.Center else Alignment.CenterStart,
        ) { Icon("back", Modifier.size(20.dp), Ink) }
        // Where the two do not fit beside each other the note goes under the name, and the name stays whole.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.padding(end = 8.dp), color = Ink, fontSize = if (back == null) 20.sp else 19.sp,
                fontWeight = if (back == null) FontWeight.ExtraBold else FontWeight.Bold,
                fontFamily = if (back == null) TitleFont else UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotEmpty()) Text(note, color = Ink, fontSize = 13.sp, fontFamily = UiFont, maxLines = 1, softWrap = false)
        }
        Box(
            Modifier.size(width = eInkTouchSize(36.dp), height = 48.dp).testTag("reader-look-close").semantics { contentDescription = shut }
                .eInkAlone().action("panel:look", role = Role.Button),
            contentAlignment = if (LocalEInk.current) Alignment.Center else Alignment.CenterEnd,
        ) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

/** A choice of three as one row: its name, and the three beside it. Large type sets the name over them. */
@Composable
private fun PhoneChoiceRow(
    label: String, choices: List<Choice>,
    /** How wide the three are where the row has a place of its own; null for two thirds of it. */
    width: Dp? = null,
) {
    if (LocalDensity.current.fontScale > 1.3f) LabeledChoices(label) { modifier -> Segment(choices, modifier) }
    else MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1.1f), color = Ink, fontSize = if (width == null) 15.sp else 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Segment(choices, if (width == null) Modifier.weight(2f) else Modifier.width(width))
    }
}

/** The size of the type: a smaller and a larger letter to touch, and the size between them. */
@Composable
private fun PhoneTypeSizeRow(state: UiState, height: Int = 52, tight: Boolean = height < 52) {
    val label = tr("Yazı boyutu")
    val size = state.n("r.f.size")
    MirroredRow(Modifier.fillMaxWidth().height(height.dp), horizontalArrangement = Arrangement.spacedBy(if (tight) 0.dp else 10.dp)) {
        @Composable
        fun letter(sign: String, delta: Int, type: Int, enabled: Boolean) = Box(
            Modifier.weight(1f).height(height.dp).alpha(if (enabled) 1f else disabledAlpha(.4f)).background(Paper).border(1.dp, HairlineStrong).eInkAlone(disabled = !enabled)
                .semantics { contentDescription = "$label $sign" }
                .action("step:r.f.size:$delta:12:36", enabled = enabled, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Text("A$sign", color = Ink, fontSize = type.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont) }
        letter("−", -1, 16, size > 12.0)
        Text(stepValueText(size, 1.0), Modifier.widthIn(min = if (tight) 48.dp else 64.dp).testTag("reader-look-size").semantics { contentDescription = label },
            color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, textAlign = TextAlign.Center)
        letter("+", 1, 23, size < 36.0)
    }
}

/** The four grounds a page can have, each shown as the page would look on it. */
@Composable
private fun PhoneGroundTiles(
    state: UiState,
    /** A book of fixed pages has a document's ground and a light one, not a book's and a paper's. */
    fixed: Boolean = false,
) {
    // The chosen ground, not the one a dark screen makes of it: the device's tile is lit when it is chosen.
    val active = state.s("r.bg", io.github.zaryob.fumiha.state.READING_BACKGROUND_DEVICE)
    val line = Accent
    val mark = rememberSlidingMark(active)
    val allowed = availableReadingGrounds(io.github.zaryob.fumiha.core.ui.drawsColour)
    MirroredRow(Modifier.fillMaxWidth().slidingMarkRow(mark, over = true), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            // The screen's own: dark where it is dark, and the light paper where it is not.
            Triple(io.github.zaryob.fumiha.state.READING_BACKGROUND_DEVICE, Res.string.reader_bg_device, Color(0xFFEDEDED) to Color(0xFF1C1C1E)),
            // The book's own ground is shown as the book has it, whatever the menu around it wears.
            Triple("doc", if (fixed) Res.string.reader_bg_document else Res.string.reader_bg_book, Color.White to Color(0xFF15171C)),
            Triple("light", if (fixed) Res.string.reader_bg_light else Res.string.reader_bg_paper, Color.White to Color(0xFF15171C)),
            Triple("sepia", Res.string.reader_bg_sepia, Color(0xFFF6EFE2) to Color(0xFF2B2418)),
            Triple("night", Res.string.reader_bg_night, Color(0xFF121212) to Color(0xFFE6E4DE)),
        ).filter { it.first in allowed }.forEach { (key, name, colours) ->
            val chosen = active == key
            val label = stringResource(name)
            Column(
                Modifier.weight(1f).semantics { contentDescription = label; selected = chosen }
                    .action("set:r.bg:$key", role = Role.Button),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    // The chosen one stands in a frame a little off it, which shows around the dark ground too.
                    Modifier.fillMaxWidth().height(48.dp)
                        .slidingFrame(mark, key, chosen, line, 3.dp)
                        .border(1.dp, HairlineStrong)
                        .background(colours.first),
                    contentAlignment = Alignment.Center,
                ) { Text("Aa", color = colours.second, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
                Text(label, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontFamily = UiFont,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Every face as a row set in that face; the one the book is in is heavier and marked. */
@Composable
private fun PhoneFontRows(state: UiState) {
    val active = state.s("r.f.family")
    readerFontFaces(state, includeDyslexic = true).forEach { (key, family) ->
        val chosen = active == key
        val name = fontLabel(state, key)
        MirroredRow(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).bottomRule(1.dp, Hairline)
                .semantics { contentDescription = name; selected = chosen }
                .action("set:r.f.family:$key", role = Role.Button),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(name, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontFamily = family,
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (chosen) Icon("done", Modifier.size(20.dp), Ink)
        }
    }
    MenuListRow(stringResource(Res.string.reader_font_add_file), "importFont", lastRow = true, icon = "plus")
}

/**
 * One setting as a row: its name, and its value between a step down and a step up. No slider: the
 * row is as low as a row of a list, so a page of them leaves the book in sight.
 */
@Composable
private fun PhoneStepRow(
    state: UiState, path: String, label: String, min: Double, max: Double, step: Double,
    lastRow: Boolean = false,
    /** A name for each value, where the number says nothing to the reader. */
    words: ((Double) -> String)? = null,
) {
    val title = tr(label)
    val value = state.n(path).coerceIn(min, max)
    // Nothing is written as a plain nought, however fine the steps are.
    val shown = words?.invoke(value) ?: if (value == 0.0) "0" else stepValueText(value, step, currentDecimalSeparator())
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).let { if (lastRow) it else it.bottomRule(1.dp, Hairline) },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        @Composable
        fun stepButton(icon: String, sign: String, delta: Double, enabled: Boolean) = Box(
            Modifier.size(48.dp).alpha(if (enabled) 1f else disabledAlpha(.35f)).semantics { contentDescription = "$title $sign" }
                .eInkAlone(disabled = !enabled).action("step:$path:$delta:$min:$max", enabled = enabled, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, Modifier.size(20.dp), Ink) }
        stepButton("minus", "−", -step, value > min + step / 2)
        Text(shown, Modifier.widthIn(min = if (words == null) 44.dp else 84.dp).semantics { contentDescription = title },
            color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
            textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        stepButton("plus", "+", step, value < max - step / 2)
    }
}

/**
 * One of a page's tones as a row: its name, a rail to draw along, and the number it stands at. The
 * page behind follows the thumb while it moves, and the number is kept when it is let go.
 */
@Composable
private fun PhoneSlideRow(state: UiState, path: String, label: String, tone: String) {
    val dispatch = LocalDispatch.current
    var moving by remember(path) { mutableStateOf<Double?>(null) }
    val value = moving ?: state.n(path).coerceIn(0.0, 100.0)
    MirroredRow(Modifier.fillMaxWidth().height(58.dp).topRule(1.dp, Hairline), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.width(128.dp), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        BlackSlider(
            value = value, min = 0.0, max = 100.0, step = 5.0, label = label, modifier = Modifier.weight(1f), plain = true,
            onValueChange = {
                moving = it
                dispatch("pdfTonePreview:$tone:${it.toInt()}")
            },
            onValueCommit = {
                if (it != null) dispatch("set:$path:${it.toInt()}")
                moving = null
                dispatch("pdfTonePreview:$tone:")
            },
        )
        Text(value.toInt().toString(), Modifier.widthIn(min = 26.dp), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
            fontFamily = UiFont, textAlign = TextAlign.End, maxLines = 1)
    }
}

/** The name over one part of a page of settings. */
@Composable
private fun PhonePartName(label: String) {
    Text(label, Modifier.padding(top = 12.dp, bottom = 8.dp), color = Ink, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
}

/** Something done once for the book, as a row to touch: what it does, and under it what else goes with it. */
@Composable
private fun PhoneDeedRow(label: String, note: String, action: String, tag: String) {
    Column(Modifier.fillMaxWidth().heightIn(min = 58.dp).topRule(1.dp, Hairline).testTag(tag).action(action, role = Role.Button).padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
        Text(label, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
        if (note.isNotEmpty()) Text(note, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
    }
}

/**
 * Which way a PDF is held and turned, the sheet of small pages, and what is done once for the
 * book or its folder. Resetting throws away what was drawn by hand, so it asks first; the question
 * takes the rows' place and is forgotten when the page is left.
 */
@Composable
private fun PhoneTurnPage(state: UiState) {
    val dispatch = LocalDispatch.current
    PhonePartName(stringResource(Res.string.reader_turn_screen))
    StateSegment(state, "r.pdf.direction", "system" to stringResource(Res.string.tools_device_default),
        "portrait" to stringResource(Res.string.tools_pdf_portrait), "landscape" to stringResource(Res.string.tools_pdf_landscape),
        modifier = Modifier.fillMaxWidth())
    PhonePartName(stringResource(Res.string.reader_turn_order))
    StateSegment(state, "r.pdf.turn", "auto" to "Otomatik", "ltr" to "Soldan", "rtl" to "Sağdan", modifier = Modifier.fillMaxWidth())
    PhonePartName(stringResource(Res.string.reader_turn_thumbs))
    val grid = state.i("r.pdf.grid", 1)
    Segment(listOf(Choice("4 sayfa", "pdfPreview:4", grid == 4), Choice("9 sayfa", "pdfPreview:9", grid == 9)), Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
    val resetting = state.s("r.pdf.confirmReset")
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { dispatch("set:r.pdf.confirmReset:null") } }
    if (resetting == "book" || resetting == "folder") {
        Column(Modifier.fillMaxWidth().topRule(1.dp, Hairline).padding(vertical = 12.dp).testTag("pdf-reset-confirm"),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(if (resetting == "book") Res.string.reader_pdf_reset_confirm else Res.string.reader_pdf_reset_folder_confirm),
                color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                T(stringResource(Res.string.reader_exit_confirm_cancel), "set:r.pdf.confirmReset:null", Modifier.weight(1f))
                T(stringResource(Res.string.reader_pdf_reset_do), if (resetting == "book") "resetPdfAppearance" else "resetPdfFolderAppearance",
                    Modifier.weight(1f), primary = true)
            }
        }
    } else {
        if (state.b("r.pdf.folderAvailable")) {
            PhoneDeedRow(stringResource(Res.string.reader_pdf_apply_folder), "", "savePdfFolderAppearance", "pdf-apply-folder")
            if (state.b("r.pdf.folderProfile")) PhoneDeedRow(stringResource(Res.string.tools_pdf_reset_folder), "", "set:r.pdf.confirmReset:folder", "pdf-reset-folder")
        }
        PhoneDeedRow(stringResource(Res.string.reader_pdf_reset_this), stringResource(Res.string.reader_pdf_reset_note), "set:r.pdf.confirmReset:book", "pdf-reset-book")
    }
}

/** A choice of a few as one row of a list: its name, and the choices beside it on their grey plane. */
@Composable
private fun PhoneInlineChoice(state: UiState, label: String, path: String, vararg options: Pair<String, String>) {
    val current = state.s(path)
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 52.dp).bottomRule(1.dp, Hairline).padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Segment(options.map { (key, name) -> Choice(name, "set:$path:$key", current == key) }, Modifier.weight(2f))
    }
}

/** Something that is on or off, as one row of a list: its name, and a switch that fills with the book's colour while it is on. */
@Composable
private fun PhoneSwitchRow(label: String, path: String, on: Boolean) {
    val fill = if (on) Accent else HairlineStrong
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).bottomRule(1.dp, Hairline).testTag("switch-$path")
            .semantics { contentDescription = label; role = Role.Switch; stateDescription = if (on) "on" else "off" }
            .action("set:$path:${!on}", role = Role.Switch),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = UiFont)
        if (LocalEInk.current) EInkSwitch(on) else Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
            drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            val knob = size.height / 2 - 4.dp.toPx()
            drawCircle(Color.White, knob, Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
        }
    }
}

/**
 * How the lines are set, as rows of the type's page: how they are aligned, how many columns, and
 * what is switched on or off. A book whose writing can run either way, and a plain text file, have
 * their own rows.
 */
@Composable
private fun PhoneTypeRows(state: UiState) {
    PhoneInlineChoice(state, tr("Hizalama"), "r.a.align", "auto" to stringResource(Res.string.reader_choice_auto_short), "left" to tr("Sola"),
        "justify" to stringResource(Res.string.reader_align_justified))
    PhoneInlineChoice(state, tr("Sütun"), "r.a.cols", "auto" to stringResource(Res.string.reader_choice_auto_short), "1" to tr("Tek"), "2" to tr("Çift"))
    if (state.b("r.flowChoice")) {
        PhoneInlineChoice(state, tr("Metin yönü"), "r.flow", "auto" to stringResource(Res.string.reader_choice_auto_short), "vertical" to tr("Dikey"),
            "horizontal" to tr("Yatay"))
        PhoneSwitchRow(tr("Furigana'yı gizle"), "r.a.noruby", state.b("r.a.noruby"))
    }
    PhoneSwitchRow(stringResource(Res.string.reader_type_hyphen), "r.a.hyph", state.b("r.a.hyph"))
    PhoneSwitchRow(tr("Paragraf girintisi"), "r.a.indent", state.b("r.a.indent"))
    PhoneSwitchRow(stringResource(Res.string.reader_type_ignore_publisher), "r.a.nopub", state.b("r.a.nopub"))
    // A Japanese text file is read as a book, whose letters were told apart without the reader's help.
    if (state.books.firstOrNull { it.id == state.i("r.book") }?.f == "TXT" && !state.b("r.epub")) {
        MenuListRow(stringResource(Res.string.reader_enc_title), "set:r.more:typography/$ENCODING_PAGE", trailing = "${state.s("r.a.enc", "UTF-8")} ›")
    }
}

/**
 * The themes as tiles to touch, where the look counts, and what is done with it: kept under a name
 * of the reader's own, thrown away again, set back for the book, or made the look of new books.
 */
@Composable
private fun PhoneThemePage(state: UiState) {
    val dispatch = LocalDispatch.current
    val active = state.s("r.theme")
    val slots = (0..1).map { it to state.customTheme(it) }
    // A place of the reader's own is a tile only once a look was kept in it.
    val tiles = themePresets(state).filter { (key, _) -> !key.startsWith("custom:") || slots.any { (slot, theme) -> key == "custom:$slot" && theme.saved } }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(3).forEach { row ->
            // A look of the reader's own that stands alone in its row takes two places: its name can be long.
            val wide = row.singleOrNull()?.first?.startsWith("custom:") == true
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (wide) 4.dp else 8.dp)) {
                row.forEach { (key, label) ->
                    val chosen = active == key
                    Box(
                        Modifier.weight(if (wide) 2f else 1f).height(48.dp).border(if (chosen) 3.dp else 1.dp, if (chosen) Accent else HairlineStrong)
                            .semantics { selected = chosen }.action("theme:$key", role = Role.RadioButton).padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Ink, fontSize = 14.sp, lineHeight = 17.sp, fontFamily = UiFont,
                            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, maxLines = 2, textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(if (wide) 1 else 3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
    PhonePartName(stringResource(Res.string.reader_theme_where))
    StateSegment(state, "r.scope", "all" to "Tüm kitaplar", "book" to stringResource(Res.string.reader_scope_only_book), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
    val free = slots.firstOrNull { !it.second.saved }?.first
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    if (free != null) {
        if (naming) MirroredRow(Modifier.fillMaxWidth().topRule(1.dp, Hairline).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val keep = {
                dispatch("themeSave:$free:${name.trim()}")
                naming = false
                name = ""
            }
            // The box is ready to be typed in as it appears.
            val box = remember { androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { box.requestFocus() } }
            ReaderField(name, { name = it.take(24) }, stringResource(Res.string.reader_theme_name_hint),
                Modifier.weight(1f).focusRequester(box).testTag("theme-name"), onDone = keep)
            Box(Modifier.height(48.dp).alpha(if (name.isBlank()) .4f else 1f).background(Ink).testTag("theme-keep-do").semantics { role = Role.Button }
                .clickable(enabled = name.isNotBlank(), onClick = keep).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(Res.string.reader_theme_save), color = Paper, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, maxLines = 1)
            }
        } else Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline)) {
            Box(Modifier.fillMaxWidth().testTag("theme-keep").semantics { role = Role.Button }.clickable { naming = true }) {
                PhonePlainDeed("plus", stringResource(Res.string.reader_theme_keep_named), "›")
            }
        }
    }
    // Each is named in its row, so it need not be the one in use to be thrown away.
    slots.filter { (_, theme) -> theme.saved }.forEach { (slot, theme) ->
        Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline).testTag("theme-delete").action("themeReset:$slot", role = Role.Button)) {
            PhonePlainDeed("trash", stringResource(Res.string.reader_theme_delete_named, theme.name), "")
        }
    }
    if (state.s("r.scope") == "book") Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline).action("resetBookAppearance", role = Role.Button)) {
        PhonePlainDeed(null, stringResource(Res.string.reader_theme_reset_book), "")
    }
    Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline).action("saveDefaultAppearance", role = Role.Button)) {
        PhonePlainDeed(null, stringResource(Res.string.reader_theme_for_new_books), "")
    }
}

/** What a row of deeds shows: a small picture where it has one, its words in heavy type, and a mark at the end where it leads on. */
@Composable
private fun PhonePlainDeed(icon: String?, label: String, trailing: String) {
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 50.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (icon != null) Icon(icon, Modifier.size(22.dp), Ink)
        Text(label, Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = UiFont)
        if (trailing.isNotEmpty()) Text(trailing, color = InkSecondary, fontSize = 14.sp, fontFamily = UiFont)
    }
}
