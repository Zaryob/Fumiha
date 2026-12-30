package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Accent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.DictionarySource
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.showsDayHighlight
import io.github.zaryob.fumiha.state.screenSleepMinutes
import io.github.zaryob.fumiha.state.screenStay
import io.github.zaryob.fumiha.state.screenStayMinutes
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One thing on a page of settings. What has a [name] is found by searching for it; a part's name or
 * a block of words has none. Drawn among the search's finds it is given its page's name as its note.
 */
private class PhoneSetting(val name: String = "", val note: String = "", val draw: @Composable (note: String) -> Unit)

/** One page of settings: its [key] is what `set.page` holds while it is open. */
private class PhoneSettingsPage(val key: String, val title: String, val about: String, val settings: List<PhoneSetting>)

private fun row(name: String, note: String = "", action: String, icon: String? = null, value: String = "", arrow: Boolean = true, high: Boolean = false) =
    PhoneSetting(name, note) { PhoneRow(name, it, action, icon, value, arrow, low = if (high) 70.dp else LocalPhoneRowHeight.current) }

private fun part(name: String) = PhoneSetting { PhonePart(name) }

private fun UiState.switch(name: String, path: String, note: String = ""): PhoneSetting =
    PhoneSetting(name, note) { PhoneSwitchRow(name, path, b(path), it) }

private fun UiState.choice(name: String, path: String, vararg options: Pair<String, String>, note: String = ""): PhoneSetting =
    PhoneSetting(name, note) { words ->
        val dispatch = LocalDispatch.current
        PhoneChoiceBlock(name, words) { PhoneChoices(options.map { (key, label) -> PhoneChoice(label, key == s(path)) { dispatch("set:$path:$key") } }) }
    }

private fun UiState.steps(name: String, path: String, min: Double, max: Double, step: Double, unit: String = "") =
    PhoneSetting(name) { PhoneStepRow(name, path, n(path), min, max, step, unit) }

/**
 * The settings on a phone: a list of pages, each a short list of its own, and a search over all of
 * them. On a phone lying on its side the pages stand beside what the open one holds.
 */
@Composable
internal fun PhoneSettingsScreen(state: UiState, modifier: Modifier) {
    val open = state.s("set.page")
    val query = state.s("set.q")
    val pages = phoneSettingsPages(state)
    val message = tr(state.s("msg"))
    val dispatch = LocalDispatch.current
    // What a row asks before it is done, see [ASK]. Leaving the page takes the question back.
    var asked by rememberSaveable(open) { mutableStateOf("") }
    val asking: (String) -> Unit = { action ->
        if (action.startsWith(ASK)) asked = action.removePrefix(ASK)
        else {
            asked = ""
            dispatch(action)
        }
    }
    CompositionLocalProvider(LocalDispatch provides asking) {
    BoxWithConstraints(modifier.fillMaxSize().background(Paper).imePadding()) {
        val page = pages.firstOrNull { it.key == open.substringBefore('/') }
        if (maxWidth >= 600.dp) {
            val opened = LocalWindowLayout.current.isOpenedPhone
            // The list and the open page stand side by side, so nothing was opened that Back would shut:
            // which page is shown is kept apart from `set.page`, and only a list under a page stays there.
            LaunchedEffect(open) {
                if (page == null || '/' in open) return@LaunchedEffect
                dispatch("set:set.side:$open")
                dispatch("set:set.page:")
            }
            val shown = page ?: pages.firstOrNull { it.key == state.s("set.side") } ?: pages.first()
            val choose = { key: String ->
                if (query.isNotEmpty()) dispatch("set:set.q:")
                dispatch("set:set.page:$key")
            }
            if (opened) PhoneFoldSettings(
                pages = {
                    PhoneHead(tr("Ayarlar"))
                    PhoneSettingsSearch(query)
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("settings-pages")) {
                        pages.forEach { PhoneSidePageRow(it.title, chosen = it.key == shown.key && query.isBlank(), high = 58.dp) { choose(it.key) } }
                    }
                },
                head = {
                    if (message.isNotEmpty()) PhoneSettingsMessage(message)
                    if (query.isBlank()) Column(Modifier.fillMaxWidth().height(126.dp).bottomRule(1.dp, Hairline).padding(horizontal = PhoneSide)) {
                        Box(Modifier.height(60.dp), contentAlignment = Alignment.CenterStart) {
                            PhoneText(shown.title, 19f, 25f, Modifier.semantics { heading() }, FontWeight.ExtraBold, maxLines = 1)
                        }
                        PhoneText(shown.about, 15f, 22f, maxLines = 2)
                    }
                },
            ) {
                Column(Modifier.fillMaxSize()) {
                    if (query.isNotBlank()) PhoneSettingsFinds(pages, query) else PhoneSettingsBody(state, shown, if (page == null) shown.key else open)
                }
            } else Column(Modifier.fillMaxSize()) {
                MirroredRow(Modifier.fillMaxWidth().height(58.dp).bottomRule(1.dp, Hairline).padding(start = 6.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhoneIconButton("back", tr("Geri"), "back")
                    PhoneText(tr("Ayarlar"), 22f, 28f, Modifier.weight(1f).semantics { heading() }, FontWeight.Black, font = TitleFont, maxLines = 1, spacing = -0.3f)
                    Box(Modifier.width(300.dp)) { PhoneSettingsField(query, 44.dp) }
                }
                MirroredRow(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.width(249.dp).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("settings-pages")) {
                        pages.forEach { PhoneSidePageRow(it.title, chosen = it.key == shown.key && query.isBlank()) { choose(it.key) } }
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Hairline))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (message.isNotEmpty()) PhoneSettingsMessage(message)
                        if (query.isNotBlank()) PhoneSettingsFinds(pages, query) else PhoneSettingsBody(state, shown, if (page == null) shown.key else open)
                    }
                }
            }
        } else if (page == null) Column(Modifier.fillMaxSize()) {
            PhoneHead(tr("Ayarlar"))
            PhoneSettingsSearch(query)
            if (message.isNotEmpty()) PhoneSettingsMessage(message)
            if (query.isNotBlank()) PhoneSettingsFinds(pages, query)
            else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("settings-pages")) {
                pages.forEach { PhoneRow(it.title, it.about, "set:set.page:${it.key}", low = 68.dp) }
            }
        } else Column(Modifier.fillMaxSize()) {
            PhoneHead(when (open) {
                "library/folders" -> stringResource(Res.string.phone_folders)
                "about/sources" -> stringResource(Res.string.phone_open_sources)
                "reading/fonts" -> tr("Yazı tipi")
                "speech/names" -> stringResource(Res.string.phone_names)
                else -> page.title
            })
            if (message.isNotEmpty()) PhoneSettingsMessage(message)
            PhoneSettingsBody(state, page, open)
        }
        // Books taken out here can be put back here, as in the library.
        if (asked.isEmpty()) PhoneRemovedNotice(state, Modifier.align(Alignment.BottomCenter).clearOfHomeBar().padding(bottom = 8.dp))
        FootSheet(asked.takeIf { it.isNotEmpty() }) { PhoneSettingsQuestion(state, it) }
    }
    }
}

/** Begins an action that is not done at once: the page asks first, at its foot, and what follows names the question. */
private const val ASK = "ask:"

/**
 * What the page asks before something that cannot be taken back, or that takes much away, is done.
 * A touch beside the question answers no.
 */
@Composable
private fun PhoneSettingsQuestion(state: UiState, asked: String) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val count = state.books.size
    val (title, words) = when (asked) {
        "removeAll" -> pluralStringResource(Res.plurals.phone_remove_all_ask, count, count) to stringResource(Res.string.phone_remove_all_text)
        else -> stringResource(Res.string.phone_disconnect_ask) to stringResource(Res.string.phone_disconnect_ask_text)
    }
    Box(Modifier.fillMaxSize().outsideTap { dispatch(ASK) }.testTag("settings-question"), contentAlignment = Alignment.BottomCenter) {
        PhoneQuestion(title, words, Modifier.risesFromFoot().consumeBackgroundTaps()) {
            PhoneBigButton(tr("Vazgeç"), ASK, Modifier.weight(1f), plain = true)
            when (asked) {
                // With a way back for a while where the screen can show one; e-ink brings them back from the row above.
                "removeAll" -> PhoneBigButton(tr("Kaldır"), if (LocalEInk.current) "catalog:removeAll:quiet" else "catalog:removeAll", Modifier.weight(1f))
                else -> PhoneBigButton(stringResource(Res.string.phone_disconnect_yes), "sync:driveForgetNow", Modifier.weight(1f))
            }
        }
    }
}

/** What just came of something done on these pages. */
@Composable
private fun PhoneSettingsMessage(words: String) = Box(Modifier.fillMaxWidth().background(PaperTint).padding(horizontal = PhoneSide, vertical = 10.dp)) {
    PhoneText(words, 14f, 18f, weight = FontWeight.Medium)
}

/** The open page's own list, or the shorter list one of its rows opens. */
@Composable
private fun ColumnScope.PhoneSettingsBody(state: UiState, page: PhoneSettingsPage, open: String) {
    // Every page starts at its top, wherever the one before it was left.
    key(open) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("settings-page")) {
            when (open) {
                "library/folders" -> PhoneFolders(state)
                "reading/fonts" -> PhoneFonts(state)
                "speech/names" -> PhoneNames(state)
                "about/sources" -> {
                    PhoneRow(stringResource(Res.string.phone_licence_texts), action = "showLicenses:thirdParty")
                    usedLibraries.forEach { (name, licence) -> PhoneRow(name, tr(licence)) }
                }
                else -> page.settings.forEach { it.draw(it.note) }
            }
        }
    }
}

/** Every setting whose name, words or page has the [query] in it, each as it stands on its own page. */
@Composable
private fun ColumnScope.PhoneSettingsFinds(pages: List<PhoneSettingsPage>, query: String) {
    val text = query.trim()
    val finds = pages.flatMap { page -> page.settings.filter { it.name.isNotEmpty() }.map { page to it } }
        .filter { (page, setting) -> "${setting.name} ${setting.note} ${page.title}".contains(text, ignoreCase = true) }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (finds.isEmpty()) PhoneText(tr("Eşleşen ayar yok."), 15f, 22f, Modifier.padding(horizontal = PhoneSide, vertical = 18.dp))
        else CompositionLocalProvider(LocalPhoneRowHeight provides 70.dp) {
            finds.forEach { (page, setting) -> key(page.key, setting.name) { setting.draw(page.title) } }
        }
    }
}

/** Where a setting is looked for by its name; the rule under it is the first row's upper edge. */
@Composable
private fun PhoneSettingsSearch(query: String) =
    Box(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, bottom = 13.dp)) { PhoneSettingsField(query, 52.dp) }

/** The box itself, as high as the place it stands in lets it be. */
@Composable
private fun PhoneSettingsField(query: String, high: Dp) {
    val dispatch = LocalDispatch.current
    val hint = tr("Ayarlarda ara")
    val clear = tr("Temizle")
    // The field keeps its own text so the cursor stays put while the state is written on each key.
    var input by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    LaunchedEffect(query) { if (query != input.text) input = TextFieldValue(query, TextRange(query.length)) }
    BasicTextField(
        input,
        {
            val changed = it.text != input.text
            input = it
            if (changed) dispatch("set:set.q:${it.text}")
        },
        Modifier.fillMaxWidth().background(PaperTint).semantics { contentDescription = hint },
        singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont),
        cursorBrush = SolidColor(Ink),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = high).padding(start = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon("search", Modifier.size(20.dp), Ink)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (input.text.isEmpty()) PhoneText(hint, 17f, 24f, color = InkSecondary, maxLines = 1)
                    field()
                }
                if (input.text.isNotEmpty()) Box(
                    Modifier.size(48.dp, minOf(high, 48.dp)).semantics { contentDescription = clear }.testTag("query-clear").clickable(role = Role.Button) {
                        input = TextFieldValue("")
                        dispatch("set:set.q:")
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon("close", Modifier.size(20.dp), Ink) }
            }
        },
    )
}

/** One of the pages' names in the list beside the open one. */
@Composable
private fun PhoneSidePageRow(title: String, chosen: Boolean, high: Dp = 50.dp, onTouch: () -> Unit) {
    val line = Accent
    Box(
        Modifier.fillMaxWidth().heightIn(min = high)
            .then(if (chosen) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, size = Size(5.dp.toPx(), size.height)) } else Modifier)
            .bottomRule(1.dp, Hairline).semantics { selected = chosen }
            .clickable(interactionSource = null, indication = pressTone(), role = Role.Tab, onClick = onTouch).padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) { PhoneText(title, 16f, 18f, weight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 2) }
}

@Composable
private fun phoneSettingsPages(state: UiState): List<PhoneSettingsPage> = listOf(
    PhoneSettingsPage(
        "library", tr("Kitaplık"),
        stringResource(if (showsRemovedBooks(state.catalog)) Res.string.phone_home_library else Res.string.phone_home_library_short),
        phoneLibrarySettings(state),
    ),
    PhoneSettingsPage("reading", tr("Okuma görünümü"), stringResource(Res.string.phone_home_reading), listOf(
        state.steps(tr("Yazı boyutu"), "r.f.size", 12.0, 36.0, 1.0),
        state.steps(tr("Satır aralığı"), "r.f.line", 1.0, 2.2, 0.05),
        row(tr("Yazı tipi"), action = "set:set.page:reading/fonts", value = phoneFontName(state, state.s("r.f.family"))),
        state.switch(stringResource(Res.string.phone_hyphen), "r.a.hyph"),
        state.switch(stringResource(Res.string.phone_own_style), "r.a.nopub"),
        row(tr("Yazı tipi klasörü"), state.s("r.f.customName").ifEmpty { stringResource(Res.string.phone_font_files) }, "importFont", value = tr("Seç")),
    )),
    PhoneSettingsPage(
        "touch", tr("Dokunma ve tuşlar"),
        stringResource(if (showsVolumeKeys(state.catalog)) Res.string.phone_home_touch else Res.string.phone_home_touch_short),
        phoneTouchSettings(state),
    ),
    PhoneSettingsPage(
        "screen", stringResource(Res.string.phone_screen),
        stringResource(if (showsSleepTimer(state.catalog)) Res.string.phone_home_screen else Res.string.phone_home_screen_short),
        phoneScreenSettings(state),
    ),
    PhoneSettingsPage("speech", tr("Sesli okuma"), stringResource(Res.string.phone_home_speech), listOf(
        state.steps(tr("Okuma hızı"), "r.speed", 0.5, 3.0, 0.1, "×"),
        row(tr("Ses"), action = "ttsVoices", value = voiceLabel(state)),
        row(stringResource(Res.string.phone_names), action = "set:set.page:speech/names", value = spokenNames(state).size.takeIf { it > 0 }?.toString().orEmpty()),
    )),
    PhoneSettingsPage("words", tr("Sözlük ve notlar"), stringResource(Res.string.phone_home_words), phoneWordSettings(state)),
    PhoneSettingsPage("sync", stringResource(Res.string.phone_sync_title), phoneSyncAbout(state), phoneSyncSettings(state)),
    PhoneSettingsPage("about", tr("Hakkında"), stringResource(Res.string.phone_home_about), phoneAboutSettings(state)),
)

@Composable
private fun phoneLibrarySettings(state: UiState): List<PhoneSetting> {
    val folders = state.catalog?.sources.orEmpty()
    return listOfNotNull(
        row(stringResource(Res.string.phone_folders), action = "set:set.page:library/folders",
            value = pluralStringResource(Res.plurals.phone_folder_count, folders.size, folders.size)).takeIf { folders.isNotEmpty() },
        row(stringResource(Res.string.catalog_add_folder), action = "catalog:import", icon = "plus"),
        row(stringResource(Res.string.phone_pick_book), action = "catalog:openFile", icon = "page"),
        row(stringResource(Res.string.phone_calibre), action = "openCalibre", icon = "books"),
        state.switch(tr("Açılışta klasörleri tara"), "opt.autoScan"),
        row(stringResource(Res.string.phone_scan_now), action = "catalog:refresh", icon = "refresh", arrow = false),
        row(stringResource(Res.string.phone_bring_back), action = "catalog:restore").takeIf { showsRemovedBooks(state.catalog) },
        // Only where removing leaves the files alone and the row above brings the books back.
        row(stringResource(Res.string.phone_remove_all), pluralStringResource(Res.plurals.phone_remove_all_note, state.books.size, state.books.size),
            "${ASK}removeAll", high = true).takeIf { showsRemovedBooks(state.catalog) && state.books.isNotEmpty() },
    )
}

/** The faces a book can be set in, by the names they are kept under. The app brings the last three along on Android only. */
private fun phoneFonts(state: UiState): List<String> =
    listOf("serif", "sans", "mono") + (if (libraryOnIos) emptyList() else listOf("accessible_dfa", "ia_duospace", "dyslexic")) +
        listOfNotNull("custom".takeIf { state.s("r.f.customName").isNotEmpty() })

/** What the face kept as [key] is called. */
private fun phoneFontName(state: UiState, key: String): String = when (key) {
    "sans" -> "Sans"
    "mono" -> "Mono"
    "accessible_dfa" -> "AccessibleDfA"
    "ia_duospace" -> "iA Duospace"
    "dyslexic" -> "OpenDyslexic"
    "custom" -> state.s("r.f.customName").ifEmpty { "Serif" }
    else -> "Serif"
}

/** Every face as a row; the one books are set in is marked. */
@Composable
private fun PhoneFonts(state: UiState) {
    val faces = phoneFonts(state)
    val active = state.s("r.f.family").takeIf { it in faces } ?: "serif"
    faces.forEach { key -> PhoneRow(phoneFontName(state, key), action = "set:r.f.family:$key", arrow = false, chosen = key == active) }
}

/** The names the reader has said how to read aloud, each with its sound. */
private fun spokenNames(state: UiState): List<Pair<String, String>> =
    (state.value("r.voice.names") as? List<*>).orEmpty().filterIsInstance<Pair<*, *>>().map { (name, sound) -> name.toString() to sound.toString() }

/** Those names, each leading to the card that changes its sound or gives it back to the voice, under how one is added. */
@Composable
private fun PhoneNames(state: UiState) {
    PhoneText(stringResource(Res.string.phone_names_hint), 15f, 22f,
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 6.dp, bottom = 14.dp))
    spokenNames(state).forEach { (name, sound) -> PhoneRow(name, sound, "ttsName:$name") }
}

/** The folders the library is read from, each with the way to let go of it. */
@Composable
private fun PhoneFolders(state: UiState) {
    state.catalog?.sources.orEmpty().forEach { source ->
        PhoneRow(source.name, bookCount(source.bookCount)) {
            PhoneRowButton("trash", stringResource(Res.string.phone_folder_remove, source.name), "catalog:removeSource:${source.uri}")
        }
    }
    PhoneRow(stringResource(Res.string.catalog_add_folder), action = "catalog:import", icon = "plus")
}

/** An icon to touch at the end of a row, drawn on the line the other rows' marks end at. */
@Composable
private fun PhoneRowButton(icon: String, label: String, action: String) =
    Box(Modifier.size(width = 22.dp, height = 41.dp), contentAlignment = Alignment.Center) {
        PhoneIconButton(icon, label, action, Modifier.requiredSize(48.dp))
    }

@Composable
private fun phoneTouchSettings(state: UiState): List<PhoneSetting> {
    val keys = showsVolumeKeys(state.catalog)
    return listOfNotNull(
        state.choice(stringResource(Res.string.phone_hand), "hand", "left" to tr("Sol el"), "right" to tr("Sağ el"),
            note = stringResource(Res.string.phone_hand_note)),
        row(tr("Dokunma bölgeleri"), action = "go:zones", value = tr(zonePresetLabels.getValue(state.s("zp", "classic")))),
        state.switch(stringResource(Res.string.phone_volume), "opt.volKeys").takeIf { keys },
        state.switch(stringResource(Res.string.phone_volume_reverse), "opt.invKeys").takeIf { keys },
        state.switch(stringResource(Res.string.phone_ask_leave), "opt.exitConfirm", stringResource(Res.string.phone_ask_leave_note)),
    )
}

@Composable
private fun phoneScreenSettings(state: UiState): List<PhoneSetting> {
    val stays = tr("Okurken ekran ne zaman kapansın")
    val refused = state.b("opt.awakeRefused")
    val refusal = tr("Cihaz ekranı açık tutmaya izin vermiyor")
    return listOfNotNull(
        if (showsSleepTimer(state.catalog)) PhoneSetting(stays) { PhoneScreenStay(state, stays) }
        else state.switch(tr("Okurken ekranı açık tut"), "opt.awake"),
        PhoneSetting { PhoneText(refusal, 13f, 18f, Modifier.padding(horizontal = PhoneSide, vertical = 10.dp)) }.takeIf { refused },
        row(stringResource(Res.string.catalog_sleep_allow), stringResource(Res.string.catalog_sleep_allow_note), "sleepAllow",
            value = stringResource(Res.string.catalog_sleep_allow_button)).takeIf { refused },
        state.choice(stringResource(Res.string.phone_turn), "r.turnAnim",
            "none" to stringResource(Res.string.phone_turn_none), "slide" to tr("Kaydır"), "curl" to tr("Kıvır"))
            .takeIf { showsMotionSettings(state.b("r.epd") || state.b("opt.eink") || LocalEInk.current) },
        state.switch(tr("Hareketi azalt"), "opt.reduceMotion")
            .takeIf { showsMotionSettings(state.b("r.epd") || state.b("opt.eink") || LocalEInk.current) },
        state.switch(stringResource(Res.string.phone_foot_line), "r.status", stringResource(Res.string.phone_foot_line_note)),
        state.switch(stringResource(Res.string.phone_foot_clock), "r.statusClock"),
        state.choice(stringResource(Res.string.phone_buttons), "labels",
            "auto" to stringResource(Res.string.phone_icon_only), "all" to stringResource(Res.string.phone_icon_name)),
        row(tr("Hızlı çubuk"), action = "go:qbset", value = tr(if (state.b("r.quick")) "Açık" else "Kapalı")),
        // Asked of an e-ink screen; colour switched off is still offered back on any other.
        state.switch(tr("Renkli e-ink"), "color", tr("Cihazdan algılanır; kalem, vurgu ve kapak renklerini açar"))
            .takeIf { !state.color || state.b("r.epd") || state.b("opt.eink") },
        // How the panel redraws is asked only where the app can tell the panel.
        state.choice(tr("Yenileme modu"), "r.rf.mode", "normal" to tr("Normal"), "regal" to tr("Kalite (Regal)"), "fast" to tr("Hızlı")).takeIf { state.b("r.epd") },
        state.choice(tr("Tam yenileme sıklığı"), "r.rf.every", *listOf("0", "1", "5", "10", "20", "50")
            .map { it to if (it == "0") stringResource(Res.string.catalog_device_refresh_default) else it }.toTypedArray(), note = tr("Kaç sayfada bir"))
            .takeIf { state.b("r.epd") },
        // An e-ink reader of another make is not known by itself, so its owner says so here.
        state.switch(stringResource(Res.string.lib_eink_screen), "opt.eink", stringResource(Res.string.lib_eink_screen_note)).takeIf { !libraryOnIos },
    )
}

/** When the screen goes dark while reading. Touching the time a second time shows the others there are. */
@Composable
private fun PhoneScreenStay(state: UiState, label: String) {
    val dispatch = LocalDispatch.current
    val stay = state.screenStay()
    val minutes = state.screenStayMinutes()
    val timed = stay != "device" && stay != "always"
    var times by remember { mutableStateOf(false) }
    PhoneChoiceBlock(label, stringResource(Res.string.phone_stay_note)) {
        PhoneChoices(listOf(
            PhoneChoice(tr("Cihazın süresi"), stay == "device") { times = false; dispatch("screenStay:device") },
            PhoneChoice(tr("Hep açık"), stay == "always") { times = false; dispatch("screenStay:always") },
            PhoneChoice(tr("$minutes dk"), timed, opens = true) {
                times = !times
                if (!timed) dispatch("screenStay:$minutes")
            },
        ))
        if (timed && times) PhoneChoices(screenSleepMinutes.filter { it > 0 }.map { PhoneChoice(tr("$it dk"), it == minutes) { dispatch("screenStay:$it") } })
    }
}

@Composable
private fun phoneWordSettings(state: UiState): List<PhoneSetting> {
    val sources = state.list("dictionarySources").filterIsInstance<DictionarySource>()
    val pending = (state.value("dictionaryPendingRemoval") as? DictionarySource)?.id
    val removing = state.b("dictionaryRemoving")
    // One being added has a row of its own among the others, so its progress is not said a second time over them.
    val coming = state.s("dictionaryImportName").takeIf { state.b("r.tool.importing") }.orEmpty()
    val said = state.s("dictionaryImportStatus").takeIf { coming.isEmpty() }.orEmpty()
    val progress = stringResource(Res.string.phone_dictionary_coming, percent(state.i("dictionaryImportPercent")))
    val none = stringResource(when {
        state.b("dictionarySourcesError") -> Res.string.catalog_dictionary_list_error
        state.value("dictionarySources") == null -> Res.string.catalog_dictionary_loading
        else -> Res.string.catalog_dictionary_empty
    })
    val adds = listOf(
        stringResource(Res.string.phone_add_chapter) to "opt.expChapter",
        stringResource(Res.string.phone_add_date) to "opt.expTime",
        stringResource(Res.string.phone_add_page) to "opt.expPage",
    )
    return listOf(part(stringResource(Res.string.phone_dictionaries))) +
        listOfNotNull(PhoneSetting { PhoneText(said, 14f, 20f, Modifier.padding(horizontal = PhoneSide, vertical = 8.dp)) }.takeIf { said.isNotEmpty() }) +
        (if (sources.isEmpty() && coming.isNotEmpty()) emptyList() else if (sources.isEmpty()) listOf(PhoneSetting {
            PhoneText(none, 15f, 22f, Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 6.dp, bottom = 14.dp))
        }) else sources.map { PhoneSetting(it.name) { _ -> PhoneDictionary(it, removing, asked = pending == it.id) } }) +
        listOfNotNull(PhoneSetting { PhoneRow(coming, progress) }.takeIf { coming.isNotEmpty() }) +
        listOf(
            row(stringResource(Res.string.catalog_add_dictionary), stringResource(Res.string.phone_dictionary_kinds), "importDictionary", icon = "plus"),
            part(stringResource(Res.string.phone_highlights)),
            stringResource(Res.string.phone_day_highlight).let { name ->
                val on = state.showsDayHighlight(phone = phoneLayout(), eInk = LocalEInk.current)
                PhoneSetting(name, stringResource(Res.string.phone_day_highlight_note)) { PhoneSwitchRow(name, "opt.dayHighlight", on, it) }
            },
            part(stringResource(Res.string.phone_export)),
            state.choice(stringResource(Res.string.phone_format), "opt.exp", "pdf" to "PDF", "md" to "Markdown", "txt" to stringResource(Res.string.phone_text)),
            state.choice(stringResource(Res.string.phone_where), "opt.expFolder", "ask" to stringResource(Res.string.catalog_export_folder_ask),
                "notes" to stringResource(Res.string.phone_note_folder), "beside" to stringResource(Res.string.catalog_export_folder_beside)),
        ) +
        adds.map { (name, path) -> PhoneSetting(name) { PhoneSwitchRow(name, path, state.b(path), it, low = 52.dp) } }
}

/** One dictionary. Removing it deletes every definition, so the row asks again in its own place before it does. */
@Composable
private fun PhoneDictionary(source: DictionarySource, removing: Boolean, asked: Boolean) {
    if (removing || !asked) return PhoneRow(source.name, if (removing) stringResource(Res.string.catalog_dictionary_removing) else "") {
        if (!removing) PhoneRowButton("trash", stringResource(Res.string.phone_dictionary_remove, source.name), "dictionaryRemoveRequest:${source.id}")
    }
    Column(
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PhoneText(source.name, 16f, 21f, weight = FontWeight.SemiBold, maxLines = 2)
            PhoneText(stringResource(Res.string.catalog_dictionary_remove_question), 15f, 22f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PhoneBigButton(stringResource(Res.string.catalog_dictionary_remove_cancel), "dictionaryRemoveCancel", Modifier.weight(1f), plain = true)
            PhoneBigButton(stringResource(Res.string.catalog_dictionary_remove_confirm), "dictionaryRemoveConfirm", Modifier.weight(1f))
        }
    }
}

@Composable
private fun phoneSyncAbout(state: UiState): String {
    val places = listOfNotNull("iCloud".takeIf { state.b("sync.icloud.available") }, "Google Drive".takeIf { state.b("sync.available") })
    return if (places.isEmpty()) stringResource(Res.string.phone_home_files) else stringResource(Res.string.phone_home_sync, places.joinToString(", "))
}

/**
 * Where a copy is kept: the reader's own Google Drive or iCloud, where this build can reach one, and
 * a file on the phone. Fumiha keeps no account and runs no server.
 */
@Composable
private fun phoneSyncSettings(state: UiState): List<PhoneSetting> {
    val drive = state.b("sync.available")
    val icloud = state.b("sync.icloud.available")
    val driveOn = drive && state.b("sync.connected")
    val icloudOn = icloud && state.b("sync.icloud.on")
    val cut = stringResource(Res.string.phone_disconnect)
    if (icloud) return phoneCloudSettings(state, drive, driveOn, icloudOn)
    return listOfNotNull(
        // A sync that ran without a word on the page leaves what it ran into here.
        PhoneSetting {
            PhoneText(state.s("sync.lastError"), 14f, 20f, Modifier.padding(horizontal = PhoneSide, vertical = 12.dp), color = Accent)
        }.takeIf { state.s("sync.lastError").isNotEmpty() },
        PhoneSetting { PhoneSyncOn(stringResource(Res.string.phone_connected_drive), state.s("sync.last"), "sync:drive") }.takeIf { driveOn },
        // The copy cannot be brought back, so it is asked first: on the page here, and by the platform on an iPhone.
        row(cut, stringResource(Res.string.phone_disconnect_drive_note), if (libraryOnIos) "sync:driveForget" else "${ASK}driveForget", high = true).takeIf { driveOn },
        PhoneSetting { PhoneSyncOff() }.takeIf { drive && !driveOn },
        part(stringResource(Res.string.phone_on_phone)),
        row(stringResource(Res.string.phone_save_file), stringResource(Res.string.catalog_backup_contents), "catalog:exportBackup", icon = "page", high = true),
        row(stringResource(Res.string.phone_load_file), stringResource(Res.string.phone_load_file_note), "catalog:restoreBackup", icon = "open", high = true),
        PhoneSetting {
            PhoneText(stringResource(Res.string.phone_no_server), 14f, 20f, Modifier.padding(horizontal = PhoneSide, vertical = 16.dp))
        }.takeIf { drive },
    )
}

/**
 * The same on an iPhone, where the copy is in the reader's own iCloud: a switch, and what is done with
 * the copy. Google Drive is a row under it, for a reader who has an Android device as well. Both are
 * put off by asking what is to become of the copy, which the platform does.
 */
@Composable
private fun phoneCloudSettings(state: UiState, drive: Boolean, driveOn: Boolean, icloudOn: Boolean): List<PhoneSetting> {
    @Composable
    fun last(time: String) = if (time.isEmpty()) stringResource(Res.string.catalog_sync_never) else stringResource(Res.string.phone_cloud_last, time)
    return listOfNotNull(
        PhoneSetting {
            PhoneText(state.s("sync.lastError"), 14f, 20f, Modifier.padding(horizontal = PhoneSide, vertical = 12.dp), color = Accent)
        }.takeIf { state.s("sync.lastError").isNotEmpty() },
        PhoneSetting {
            PhoneText(stringResource(Res.string.phone_cloud_about), 15f, 22f,
                Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 6.dp, bottom = 14.dp))
        },
        PhoneSetting(stringResource(Res.string.phone_cloud_sync)) {
            PhoneSwitchRow(stringResource(Res.string.phone_cloud_sync), "sync.icloud.on", icloudOn, if (icloudOn) last(state.s("sync.icloud.last")) else "",
                low = 66.dp, action = if (icloudOn) "sync:icloudForget" else "sync:icloud")
        },
        // Either of the two in use is written now by the one row.
        row(stringResource(Res.string.catalog_sync_now), action = if (icloudOn) "sync:icloud" else "sync:drive", icon = "swap", arrow = false)
            .takeIf { icloudOn || driveOn },
        row(stringResource(Res.string.phone_cloud_drive), stringResource(Res.string.phone_cloud_drive_note), "sync:drive", high = true).takeIf { drive && !driveOn },
        row(stringResource(Res.string.phone_connected_drive), last(state.s("sync.last")), "sync:driveForget", high = true).takeIf { driveOn },
        row(stringResource(Res.string.phone_cloud_delete), action = "sync:icloudForget", icon = "trash").takeIf { icloudOn },
        part(stringResource(Res.string.phone_on_phone)),
        row(stringResource(Res.string.phone_save_file), stringResource(Res.string.catalog_backup_contents), "catalog:exportBackup", icon = "page", high = true),
        row(stringResource(Res.string.phone_load_file), stringResource(Res.string.phone_load_file_note), "catalog:restoreBackup", icon = "open", high = true),
    )
}

@Composable
private fun PhoneSyncOn(title: String, last: String, action: String) = PhoneSyncBlock(
    title, if (last.isEmpty()) stringResource(Res.string.catalog_sync_never) else stringResource(Res.string.phone_last_sync, last),
) { PhoneBigButton(stringResource(Res.string.catalog_sync_now), action, Modifier.fillMaxWidth(), icon = "refresh") }

@Composable
private fun PhoneSyncOff() = PhoneSyncBlock(
    stringResource(Res.string.phone_not_connected), stringResource(Res.string.phone_connect_drive_text),
) { PhoneBigButton(stringResource(Res.string.catalog_sync_offer_google), "sync:drive", Modifier.fillMaxWidth()) }

/** How a copy stands, in a line and a few words, over what can be done about it. */
@Composable
private fun PhoneSyncBlock(title: String, words: String, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(horizontal = PhoneSide, vertical = 18.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    PhoneText(title, 20f, 26f, weight = FontWeight.Bold, font = TitleFont)
    PhoneText(words, 15f, 22f)
    content()
}

@Composable
private fun phoneAboutSettings(state: UiState): List<PhoneSetting> {
    val version = stringResource(Res.string.phone_version, state.catalog?.appVersion.orEmpty().ifEmpty { "0.1.0" })
    return listOf(
        PhoneSetting {
            Column(
                Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 26.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PhoneText("Fumiha", 32f, 40f, weight = FontWeight.ExtraBold, font = TitleFont)
                PhoneText(version, 16f, 18f)
            }
        },
        row(stringResource(Res.string.phone_tour), stringResource(Res.string.phone_tour_note), "tour"),
        row(stringResource(Res.string.phone_licence), action = "showLicenses:fumiha", value = "GPL-3.0"),
        row(stringResource(Res.string.phone_open_sources), action = "set:set.page:about/sources", value = usedLibraries.size.toString()),
    )
}
