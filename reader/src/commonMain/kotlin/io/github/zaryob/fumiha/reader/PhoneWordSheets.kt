package io.github.zaryob.fumiha.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.LeadsOn
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.PACK_COMING
import io.github.zaryob.fumiha.state.PACK_HERE
import io.github.zaryob.fumiha.state.PACK_NONE
import io.github.zaryob.fumiha.state.PACK_WIFI
import io.github.zaryob.fumiha.state.TRANSLATION_LANGUAGES
import io.github.zaryob.fumiha.state.TextApp
import io.github.zaryob.fumiha.state.WEB_SEARCH_APP
import io.github.zaryob.fumiha.state.textAppIcon
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** How large one language's pack is, as near as the translator says. */
internal const val PACK_MEGABYTES = 30

/** After this long a download is said to be slow, and the reader is asked whether to go on waiting. */
private const val PACK_SLOW_MS = 60_000L

/** Lets a part of a sheet reach the sheet's edges over the [side] margin its other parts keep. */
internal fun Modifier.toSheetEdges(side: Dp = 20.dp): Modifier = layout { measurable, constraints ->
    val over = side.roundToPx()
    val placed = measurable.measure(constraints.offset(horizontal = over * 2))
    layout((placed.width - over * 2).coerceAtLeast(0), placed.height) { placed.place(-over, 0) }
}

/** Takes [by] of the gap a list of parts leaves over this one, where it belongs to the part above it. */
internal fun Modifier.nearer(by: Dp = 12.dp): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    val up = by.roundToPx()
    layout(placed.width, (placed.height - up).coerceAtLeast(0)) { placed.place(0, -up) }
}

/** A wide button of a sheet: grey, or filled with ink where it is the one that is meant. */
@Composable
internal fun PhoneSheetButton(label: String, main: Boolean, tag: String, modifier: Modifier = Modifier, onTouch: () -> Unit) = Box(
    modifier.heightIn(min = 52.dp).background(if (main) Ink else PaperTint).eInkAlone(main = main).testTag(tag)
        .clickable(role = Role.Button, onClick = onTouch).padding(horizontal = 8.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
) {
    Text(label, color = if (main) Paper else Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = if (main) FontWeight.ExtraBold else FontWeight.Bold,
        fontFamily = UiFont, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/**
 * What the dictionary's sheet says while there is no dictionary to look in: the word can be
 * translated, looked up outside the app where [outside] names a way, or a file added.
 */
@Composable
internal fun PhoneNoDictionary(outside: String?, onTranslate: () -> Unit, onOutside: () -> Unit, onFile: () -> Unit) {
    val file = stringResource(Res.string.reader_word_dictionary_file)
    Column(Modifier.nearer().fillMaxWidth().testTag("dictionary-none")) {
        Text(stringResource(if (outside != null) Res.string.reader_word_no_dictionary else Res.string.reader_word_no_dictionary_file),
            color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = if (outside != null) 16.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PhoneSheetButton(stringResource(Res.string.tools_translate), main = false, tag = "dictionary-translate", Modifier.width(104.dp), onTranslate)
            if (outside != null) PhoneSheetButton(outside, main = true, tag = "dictionary-outside", Modifier.weight(1f), onOutside)
            else PhoneSheetButton(file, main = true, tag = "dictionary-file", Modifier.weight(1f), onFile)
        }
        if (outside != null) Row(
            Modifier.toSheetEdges().fillMaxWidth().heightIn(min = 58.dp).topRule(1.dp, Hairline).testTag("dictionary-file")
                .clickable(role = Role.Button, onClick = onFile).padding(start = 20.dp, top = 8.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(file, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
                Text(stringResource(Res.string.reader_word_dictionary_kinds), color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
            }
            LeadsOn { Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont) }
        }
    }
}

/**
 * The apps a chosen word can be looked up in, one below the other. On a phone's [sheet] the rules
 * between them run from edge to edge.
 */
@Composable
internal fun TextAppList(apps: List<TextApp>, sheet: Boolean, onPick: (TextApp) -> Unit) =
    Column((if (sheet) Modifier.toSheetEdges() else Modifier).fillMaxWidth().testTag("text-apps")) {
        apps.forEachIndexed { index, app ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).then(if (index < apps.lastIndex) Modifier.bottomRule(1.dp, Hairline) else Modifier)
                    .testTag("text-app-${app.id}").clickable(role = Role.Button) { onPick(app) }
                    .padding(horizontal = if (sheet) 21.dp else 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(textAppIcon(app), Modifier.size(20.dp), Ink)
                Text(if (app.id == WEB_SEARCH_APP) stringResource(Res.string.reader_word_web) else app.name, Modifier.weight(1f), color = Ink,
                    fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

/** A download whose length is not known: slanting stripes in the book's colour that keep moving, or stand still where nothing may move. */
@Composable
internal fun PhoneStripes(modifier: Modifier = Modifier) {
    val line = Accent
    val moved = if (!LocalMotion.current) 0f
        else rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing))).value
    Canvas(modifier.fillMaxWidth().height(10.dp).background(PaperTint).clipToBounds()) {
        val period = 22.dp.toPx()
        val wide = 11.dp.toPx()
        val slant = 6.dp.toPx()
        var x = -period * 2 + moved * period
        while (x < size.width) {
            drawPath(Path().apply {
                moveTo(x + slant, 0f)
                lineTo(x + slant + wide, 0f)
                lineTo(x + wide, size.height)
                lineTo(x, size.height)
                close()
            }, line)
            x += period
        }
    }
}

/**
 * What a sheet or a page has seen of the language packs it asked for. The translator says only that
 * something is missing, coming or has failed; which packs, over what they were asked for, and that
 * the failure was a download's, is kept here.
 */
internal class PackWatch {
    var missing by mutableStateOf<List<String>>(emptyList())
    var coming by mutableStateOf(false)
    var slow by mutableStateOf(false)
    var round by mutableStateOf(0)
    var wifiOnly by mutableStateOf(true)

    /** The packs are asked for, over what the reader allowed. */
    fun ask(wifi: Boolean): String {
        wifiOnly = wifi
        return if (wifi) "wifi" else "any"
    }

    fun waitOn() {
        slow = false
        round++
    }
}

/** Follows [status] for the pair [src] and [dst]; [missing] names the packs while the translator does. */
@Composable
internal fun rememberPackWatch(status: String, missing: String, src: String, dst: String): PackWatch {
    val watch = remember(src, dst) { PackWatch() }
    LaunchedEffect(watch, missing) { languageCodesIn(missing).takeIf { it.isNotEmpty() }?.let { watch.missing = it } }
    LaunchedEffect(watch, status) {
        // An error that follows a download is the download's; once the text itself is being translated, the packs are here.
        if (status == "downloading" || status == "waiting_wifi") watch.coming = true else if (status != "error") watch.coming = false
    }
    LaunchedEffect(watch, status == "downloading", watch.round) {
        watch.slow = false
        if (status == "downloading") {
            delay(PACK_SLOW_MS)
            watch.slow = true
        }
    }
    return watch
}

/** Whether [status] is one of those [PhonePackState] speaks for. */
internal fun packStateShown(status: String): Boolean = status in listOf("need_model", "downloading", "waiting_wifi", "offline", "error")

/**
 * What the translation still waits for, with the ways on: whether the packs may be downloaded, that
 * they are coming or wait for Wi-Fi, or that they did not come. [page] sets it for the page beside
 * the book, larger and without a way back to the reading, which goes on above it. [other] is a
 * language that can be translated into at once, and [onElsewhere] hands the words to another app.
 */
@Composable
internal fun PhonePackState(
    status: String, watch: PackWatch, page: Boolean, ink: Color,
    onDownload: (String) -> Unit, onAgain: () -> Unit, onBack: () -> Unit, onGiveUp: () -> Unit,
    other: String? = null, onOther: () -> Unit = {}, onElsewhere: (() -> Unit)? = null,
) {
    val names = watch.missing.map { languageName(it) }
    val megabytes = (watch.missing.size * PACK_MEGABYTES).coerceAtLeast(PACK_MEGABYTES)
    val title: String
    val body: String
    when {
        status == "need_model" -> {
            title = if (names.size > 1) stringResource(Res.string.reader_pack_ask_two, names[0], names[1])
                else stringResource(Res.string.reader_pack_ask_one, names.firstOrNull().orEmpty())
            body = stringResource(Res.string.reader_pack_ask_body, megabytes)
        }
        status == "waiting_wifi" -> {
            title = stringResource(Res.string.reader_pack_wifi)
            body = stringResource(Res.string.reader_pack_wifi_body, megabytes)
        }
        status == "offline" -> {
            title = stringResource(Res.string.reader_pack_offline)
            body = if (other == null) stringResource(Res.string.reader_pack_offline_body)
                else stringResource(Res.string.reader_pack_offline_other, languageName(other))
        }
        status == "downloading" && watch.slow -> {
            title = stringResource(Res.string.reader_pack_slow)
            body = stringResource(Res.string.reader_pack_slow_body)
        }
        status == "downloading" -> {
            title = packsComing(watch.missing)
            body = when {
                names.isEmpty() -> stringResource(if (page) Res.string.reader_pack_coming_page_any else Res.string.reader_pack_coming_body_any)
                else -> stringResource(if (page) Res.string.reader_pack_coming_page else Res.string.reader_pack_coming_body, megabytes)
            }
        }
        watch.coming -> {
            title = stringResource(Res.string.reader_pack_failed)
            body = stringResource(Res.string.reader_pack_failed_body)
        }
        else -> {
            title = if (page) stringResource(Res.string.reader_split_translation_failed) else ""
            body = stringResource(if (page) Res.string.reader_split_translation_failed_body else Res.string.tools_translate_error)
        }
    }
    val coming = status == "downloading"
    val giveUp = tr("Vazgeç")
    // While the pack is not on its way as it should be, another app is one more way to the translation.
    val elsewhere = onElsewhere?.takeIf { !page && status != "need_model" && (!coming || watch.slow) }
    Column(Modifier.fillMaxWidth().padding(top = if (page) 0.dp else 4.dp).testTag("pack-$status")) {
        if (title.isNotEmpty()) Text(title, color = ink, fontSize = if (page) 21.sp else 17.sp, lineHeight = if (page) 27.sp else 24.sp,
            fontWeight = FontWeight.Bold, fontFamily = UiFont)
        if (coming && !page) PhoneStripes(Modifier.padding(top = 10.dp, bottom = 4.dp))
        Text(body, Modifier.padding(top = if (title.isEmpty()) 0.dp else if (page) 10.dp else 8.dp), color = ink, fontSize = 15.sp, lineHeight = 22.sp,
            fontFamily = UiFont)
        if (coming && page) PhoneStripes(Modifier.padding(top = 20.dp))
        Row(Modifier.fillMaxWidth().padding(top = if (page) 18.dp else 16.dp, bottom = if (elsewhere != null) 16.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val half = Modifier.weight(1f)
            val narrow = Modifier.width(104.dp)
            when {
                status == "need_model" -> {
                    PhoneSheetButton(stringResource(Res.string.reader_pack_wifi_only), main = false, tag = "pack-wifi", half) { onDownload(watch.ask(wifi = true)) }
                    PhoneSheetButton(stringResource(Res.string.reader_pack_now), main = true, tag = "pack-now", half) { onDownload(watch.ask(wifi = false)) }
                }
                status == "waiting_wifi" -> {
                    PhoneSheetButton(giveUp, main = false, tag = "pack-stop", narrow, onGiveUp)
                    PhoneSheetButton(stringResource(Res.string.reader_side_pack_mobile), main = true, tag = "pack-any", half) { onDownload(watch.ask(wifi = false)) }
                }
                coming && watch.slow -> {
                    PhoneSheetButton(giveUp, main = false, tag = "pack-stop", narrow, onGiveUp)
                    PhoneSheetButton(stringResource(Res.string.reader_pack_wait_on), main = true, tag = "pack-wait", half) { watch.waitOn() }
                }
                coming -> {
                    PhoneSheetButton(giveUp, main = false, tag = "pack-stop", half, onGiveUp)
                    if (!page) PhoneSheetButton(stringResource(Res.string.reader_pack_back_to_book), main = false, tag = "pack-back", half, onBack)
                }
                status == "offline" -> {
                    if (other != null) PhoneSheetButton(translateInto(other), main = false, tag = "pack-other", half, onOther)
                    PhoneSheetButton(stringResource(Res.string.tools_translate_retry), main = true, tag = "pack-again", half) { onDownload(watch.ask(watch.wifiOnly)) }
                }
                watch.coming -> {
                    if (watch.wifiOnly) PhoneSheetButton(stringResource(Res.string.reader_side_pack_mobile), main = false, tag = "pack-any", Modifier.weight(1.3f)) {
                        onDownload(watch.ask(wifi = false))
                    }
                    PhoneSheetButton(stringResource(Res.string.tools_translate_retry), main = true, tag = "pack-again", half) { onDownload(watch.ask(watch.wifiOnly)) }
                }
                else -> PhoneSheetButton(stringResource(Res.string.tools_translate_retry), main = true, tag = "translate-again", half, onAgain)
            }
        }
        if (elsewhere != null) Row(
            Modifier.toSheetEdges().fillMaxWidth().heightIn(min = 54.dp).topRule(1.dp, Hairline).testTag("pack-elsewhere")
                .clickable(role = Role.Button, onClick = elsewhere).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.reader_pack_elsewhere), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
            Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
        }
    }
}

/** That the packs of [codes] are on their way, by their names where those are known. */
@Composable
internal fun packsComing(codes: List<String>): String = when (codes.size) {
    0 -> stringResource(Res.string.reader_pack_coming_any)
    1 -> stringResource(Res.string.reader_pack_coming_one, languageName(codes[0]))
    else -> stringResource(Res.string.reader_pack_coming_two, languageName(codes[0]), languageName(codes[1]))
}

/** That the packs of [codes] are here now. */
@Composable
internal fun packsHere(codes: List<String>): String = when (codes.size) {
    0 -> stringResource(Res.string.reader_pack_here_any)
    1 -> stringResource(Res.string.reader_pack_here_one, languageName(codes[0]))
    else -> stringResource(Res.string.reader_pack_here_two, languageName(codes[0]), languageName(codes[1]))
}

/** "Translate into" the language with [code]; whole for each, as its ending changes with the name. */
@Composable
internal fun translateInto(code: String): String = stringResource(when (code) {
    "tr" -> Res.string.reader_pack_into_tr
    "de" -> Res.string.reader_pack_into_de
    "fr" -> Res.string.reader_pack_into_fr
    "es" -> Res.string.reader_pack_into_es
    "it" -> Res.string.reader_pack_into_it
    "ja" -> Res.string.reader_pack_into_ja
    "ru" -> Res.string.reader_pack_into_ru
    "ar" -> Res.string.reader_pack_into_ar
    "zh" -> Res.string.reader_pack_into_zh
    else -> Res.string.reader_pack_into_en
})

/** The two languages of a translation in words, with the turn between them; a touch on one opens the list. */
@Composable
internal fun PhoneLanguagePair(
    src: String, dst: String, ink: Color, modifier: Modifier = Modifier, onSwap: () -> Unit,
    /** Translates anew, from a mark at the far end; null leaves the mark out. */
    onAgain: (() -> Unit)? = null,
    onPick: (String) -> Unit,
) = Row(
    modifier.fillMaxWidth().height(52.dp).bottomRule(1.dp, Hairline).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
) {
    @Composable
    fun language(side: String, code: String) = Row(
        Modifier.height(48.dp).testTag("translate-$side").clickable(role = Role.Button) { onPick(side) },
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(languageName(code).ifBlank { code.uppercase() }, color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
            fontFamily = UiFont, maxLines = 1)
        Icon("down", Modifier.size(12.dp), ink)
    }
    val swap = stringResource(Res.string.reader_translate_swap)
    language("src", src)
    Box(Modifier.size(width = 52.dp, height = 48.dp).semantics { contentDescription = swap }.eInkAlone().clickable(role = Role.Button, onClick = onSwap),
        contentAlignment = Alignment.Center) { Icon("swap", Modifier.size(20.dp), ink) }
    language("dst", dst)
    if (onAgain != null) {
        val again = stringResource(Res.string.reader_translate_refresh)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(48.dp).testTag("side-translate-again").semantics { contentDescription = again }.eInkAlone().clickable(role = Role.Button, onClick = onAgain),
            contentAlignment = Alignment.Center) { Icon("refresh", Modifier.size(20.dp), ink) }
    }
}

/**
 * The languages, on a page of the whole screen: the one in use on a wash of the book's colour, which
 * one the text is in, and how the pack of every other is, by [packs], which [onLook] asks for.
 */
@Composable
internal fun PhoneLanguagePage(
    side: String, src: String, dst: String, packs: Map<String, String>, onLook: () -> Unit, onStop: (String) -> Unit,
    onBack: () -> Unit, onPick: (String) -> Unit,
) {
    LaunchedEffect(Unit) { onLook() }
    val active = if (side == "src") src else dst
    val line = Accent
    Dialog(onDismissRequest = onBack, properties = sheetWindow()) {
        Column(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing).testTag("translate-languages")) {
            PhoneCoverHead(stringResource(if (side == "src") Res.string.reader_translate_from else Res.string.reader_translate_to), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                TRANSLATION_LANGUAGES.forEach { lang ->
                    val chosen = lang.code == active
                    val other = lang.code == (if (side == "src") dst else src)
                    val pack = packs[lang.code]
                    val coming = pack == PACK_COMING
                    Column(
                        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)
                            .then(if (chosen) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, Offset.Zero, Size(5.dp.toPx(), size.height)) }
                                else Modifier)
                            .testTag("translate-lang-${lang.code}").semantics(mergeDescendants = true) { selected = chosen }
                            .clickable(role = Role.RadioButton) { onPick(lang.code) }.padding(horizontal = 20.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = if (coming) 54.dp else 62.dp).padding(top = if (coming) 0.dp else 8.dp, bottom = if (coming) 0.dp else 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(languageName(lang.code).ifBlank { lang.label }, Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
                                fontWeight = if (chosen || coming) FontWeight.Bold else FontWeight.Medium, fontFamily = UiFont, maxLines = 1)
                            val says = when {
                                coming -> stringResource(Res.string.reader_pack_row_coming)
                                pack == PACK_WIFI -> stringResource(Res.string.reader_pack_row_wifi)
                                chosen -> ""
                                other -> stringResource(if (side == "src") Res.string.reader_side_translate_to else Res.string.reader_side_translate_from)
                                pack == PACK_NONE -> stringResource(Res.string.reader_pack_row_none, PACK_MEGABYTES)
                                pack == PACK_HERE -> stringResource(Res.string.reader_pack_row_here)
                                else -> ""
                            }
                            if (says.isNotEmpty()) Text(says, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont)
                            if (coming) Box(Modifier.height(48.dp).testTag("pack-stop-${lang.code}").clickable(role = Role.Button) { onStop(lang.code) },
                                contentAlignment = Alignment.Center) {
                                Text(tr("Vazgeç"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
                            }
                            if (chosen) Icon("done", Modifier.size(22.dp), Ink)
                        }
                        if (coming) PhoneStripes(Modifier.padding(bottom = 11.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** The shadow of a sheet at the head of the screen, under its lower edge, as risenEdge is over the upper one; a line of ink on e-ink. */
internal fun Modifier.fallenEdge(): Modifier = drawBehind {
    if (!castsShadow) return@drawBehind drawRect(Ink, Offset(0f, size.height), Size(size.width, 1.dp.toPx()))
    val reach = 30.dp.toPx()
    val shade = Color(0xFF15171C)
    drawRect(
        Brush.verticalGradient(0f to shade.copy(alpha = .09f), .2f to shade.copy(alpha = .05f), .55f to shade.copy(alpha = .02f), 1f to Color.Transparent,
            startY = size.height, endY = size.height + reach),
        Offset(0f, size.height), Size(size.width, reach),
    )
    drawRect(shade.copy(alpha = .08f), Offset(0f, size.height), Size(size.width, 1.dp.toPx()))
}
