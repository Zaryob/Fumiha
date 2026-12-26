package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperDeep
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.currentDecimalSeparator
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.PAGE_MARGIN_VERTICAL_MAX
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.abs
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.stringResource

/** The menu at the foot of an upright phone's page is the one in use: its pages have a form of their own. */
@Composable
internal fun phoneMenuForm(): Boolean = phoneReader() && !LocalWindowLayout.current.usesSideBar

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

/** Narrow, the app's own, and wide: the same three the ready-made themes are set in. */
internal val LINE_SPACING_PRESETS = listOf(1.3, 1.55, 1.8)

/** The side margin's three named widths, as the tablet's row of them has. */
private val MARGIN_PRESETS = listOf(24, 56, 96)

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
    val scope = tr(if (state.s("r.scope") == "book") "Bu kitap" else "Tüm kitaplar")
    when (sub.substringAfterLast('/')) {
        "themes" -> {
            PhonePageHead(tr("Tema"), up, scope)
            ThemePresetSection(state, showHeading = false)
            AppearanceScope(state)
        }
        "fonts" -> {
            PhonePageHead(tr("Yazı tipi"), up, scope)
            PhoneFontRows(state)
        }
        "spacing" -> {
            PhonePageHead(stringResource(Res.string.reader_look_spacing), up, scope)
            PhoneStepRow(state, "r.f.line", "Satır aralığı", 1.0, 2.2, .05)
            PhoneStepRow(state, "r.a.para", "Paragraf aralığı", 0.0, 1.5, .1)
            PhoneStepRow(state, "r.a.letter", "Karakter aralığı", 0.0, .15, .01)
            PhoneStepRow(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0)
            PhoneStepRow(state, "r.f.marginTop", stringResource(Res.string.reader_margin_top), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0)
            PhoneStepRow(state, "r.f.marginBottom", stringResource(Res.string.reader_margin_bottom), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, lastRow = true)
        }
        "typography" -> {
            PhonePageHead(stringResource(Res.string.reader_look_type_settings), up, scope)
            MenuListRow(tr("Yazı tipi"), "set:r.more:typography/fonts", trailing = "${fontLabel(state, state.s("r.f.family"))} ›")
            val weights = listOf("İnce", "Normal", "Orta", "Yarı kalın", "Kalın", "Çok kalın").map { tr(it) }
            PhoneStepRow(state, "r.f.weight", "Kalınlık", 300.0, 800.0, 100.0,
                words = { weights[((it - 300.0) / 100.0).toInt().coerceIn(0, weights.lastIndex)] })
            MenuListRow(stringResource(Res.string.reader_look_spacing), "set:r.more:typography/spacing", lastRow = true)
            LiveTextLayoutControls(state, weight = false)
            val theme = themePresets(state).firstOrNull { it.first == state.s("r.theme") }?.second ?: tr("Özel")
            MenuListRow(tr("Tema"), "set:r.more:typography/themes", trailing = "$theme ›", lastRow = true)
        }
        else -> {
            PhonePageHead(tr("Görünüm"), back = null, note = scope)
            PhoneTypeSizeRow(state)
            PhoneGroundTiles(state)
            val line = lineSpacingPreset(state.n("r.f.line"))
            val steps = listOf(Res.string.reader_margin_narrow, Res.string.reader_margin_balanced, Res.string.reader_margin_wide)
            PhoneChoiceRow(tr("Satır aralığı"), steps.mapIndexed { index, label ->
                val value = LINE_SPACING_PRESETS[index]
                Choice(stringResource(label), "set:r.f.line:$value", line == value)
            })
            val margin = state.n("r.f.margin")
            PhoneChoiceRow(stringResource(Res.string.reader_margin), steps.mapIndexed { index, label ->
                val value = MARGIN_PRESETS[index]
                Choice(stringResource(label), "set:r.f.margin:$value", abs(margin - value) <= 10)
            })
            MenuListRow(stringResource(Res.string.reader_look_type_more), "set:r.more:typography",
                modifier = Modifier.testTag("reader-look-type"), lastRow = true)
            return true
        }
    }
    return false
}

/**
 * The head of one of the look's pages: the way back to the page above it, its name, which books
 * the settings are for, and the cross that shuts the menu's page.
 */
@Composable
private fun PhonePageHead(title: String, back: String?, note: String) {
    val backLabel = tr("Geri")
    val shut = tr("Kapat")
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (back != null) Box(
            Modifier.size(width = 36.dp, height = 48.dp).testTag("reader-look-back").semantics { contentDescription = backLabel }
                .action(back, role = Role.Button),
            contentAlignment = Alignment.CenterStart,
        ) { Icon("back", Modifier.size(20.dp), Ink) }
        Text(title, Modifier.weight(1f), color = Ink, fontSize = if (back == null) 20.sp else 19.sp,
            fontWeight = if (back == null) FontWeight.ExtraBold else FontWeight.Bold,
            fontFamily = if (back == null) TitleFont else UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(note, color = Ink, fontSize = 13.sp, fontFamily = UiFont, maxLines = 1, softWrap = false)
        Box(
            Modifier.size(width = 36.dp, height = 48.dp).testTag("reader-look-close").semantics { contentDescription = shut }
                .action("panel:look", role = Role.Button),
            contentAlignment = Alignment.CenterEnd,
        ) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

/** A choice of three as one row: its name, and the three beside it. Large type sets the name over them. */
@Composable
private fun PhoneChoiceRow(label: String, choices: List<Choice>) {
    if (LocalDensity.current.fontScale > 1.3f) LabeledChoices(label) { modifier -> Segment(choices, modifier) }
    else MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Segment(choices, Modifier.weight(2f))
    }
}

/** The size of the type: a smaller and a larger letter to touch, and the size between them. */
@Composable
private fun PhoneTypeSizeRow(state: UiState) {
    val label = tr("Yazı boyutu")
    val size = state.n("r.f.size")
    MirroredRow(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable
        fun letter(sign: String, delta: Int, type: Int, enabled: Boolean) = Box(
            Modifier.weight(1f).height(48.dp).alpha(if (enabled) 1f else .4f).background(PaperTint)
                .semantics { contentDescription = "$label $sign" }
                .action("step:r.f.size:$delta:12:36", enabled = enabled, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Text("A$sign", color = Ink, fontSize = type.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont) }
        letter("−", -1, 16, size > 12.0)
        Text(stepValueText(size, 1.0), Modifier.widthIn(min = 56.dp).testTag("reader-look-size").semantics { contentDescription = label },
            color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, textAlign = TextAlign.Center)
        letter("+", 1, 23, size < 36.0)
    }
}

/** The four grounds a page can have, each shown as the page would look on it. */
@Composable
private fun PhoneGroundTiles(state: UiState) {
    val active = state.readingBackground()
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple("doc", Res.string.reader_bg_document, Paper to Ink),
            Triple("light", Res.string.reader_bg_light, Color.White to Color(0xFF15171C)),
            Triple("sepia", Res.string.reader_bg_sepia, Color(0xFFF6EFE2) to Color(0xFF2B2418)),
            Triple("night", Res.string.reader_bg_night, Color(0xFF121212) to Color(0xFFE6E4DE)),
        ).forEach { (key, name, colours) ->
            val chosen = active == key
            val label = stringResource(name)
            Column(
                Modifier.weight(1f).semantics { contentDescription = label; selected = chosen }
                    .action("set:r.bg:$key", role = Role.Button),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    // The chosen one stands in a frame a little off it, which shows around the dark ground too.
                    Modifier.fillMaxWidth().height(40.dp)
                        .then(if (chosen) Modifier.border(2.dp, Ink).padding(4.dp) else Modifier.border(1.dp, PaperDeep))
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
            Modifier.fillMaxWidth().heightIn(min = 48.dp).bottomRule(1.dp, Ink)
                .semantics { contentDescription = name; selected = chosen }
                .action("set:r.f.family:$key", role = Role.Button),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(name, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontFamily = family,
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (chosen) Icon("done", Modifier.size(20.dp), Ink)
        }
    }
    MenuListRow(stringResource(Res.string.reader_import_font_faces), "importFont", lastRow = true)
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
    val shown = words?.invoke(value) ?: stepValueText(value, step, currentDecimalSeparator())
    MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).let { if (lastRow) it else it.bottomRule(1.dp, Ink) },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 15.sp)
        @Composable
        fun stepButton(icon: String, sign: String, delta: Double, enabled: Boolean) = Box(
            Modifier.size(48.dp).alpha(if (enabled) 1f else .35f).semantics { contentDescription = "$title $sign" }
                .action("step:$path:$delta:$min:$max", enabled = enabled, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, Modifier.size(20.dp), Ink) }
        stepButton("minus", "−", -step, value > min + step / 2)
        Text(shown, Modifier.widthIn(min = if (words == null) 44.dp else 84.dp).semantics { contentDescription = title },
            color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
            textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        stepButton("plus", "+", step, value < max - step / 2)
    }
}
