package io.github.zaryob.fumiha

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import java.util.Locale

/** The device's own voice, whichever suits the book's language. */
internal const val DEVICE_VOICE = "device"

/** What a natural voice is called: the words, and its number among the women or the men. */
internal fun naturalVoiceName(id: String): Pair<Int, Int> =
    (if (id.startsWith("F")) R.string.tools_voice_woman else R.string.tools_voice_man) to (id.drop(1).toIntOrNull() ?: 1)

/**
 * Who reads the books aloud. Touching a voice chooses it and lets it be heard; the page stays open
 * to try another. Nothing on it moves while a download goes on or ends, so a touch lands where it
 * was meant to.
 */
@Composable
internal fun VoicesPage(state: UiState, dispatch: (String) -> Unit) {
    val voices = (state.value("r.tool.voices") as? List<*>)?.filterIsInstance<OfflineVoice>()
    val selected = state.s("r.tool.voice")
    val languages = state.strings("r.voice.languages")
    var everyLanguage by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Paper).consumeBackgroundTaps().testTag("voices-page")) {
        ShelfScreenBar(stringResource(R.string.tools_offline_voices), close = { dispatch("dismissTool") })
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp)) {
            if (state.b("r.voice.supported")) item { NaturalVoices(state, dispatch) }
            item { OwnNames(state, dispatch) }
            item { Heading(stringResource(R.string.tools_voices_device)) }
            item { DeviceEngines(state, dispatch) }
            if (voices != null) items(languages.distinct().filter { language -> voices.none { it.locale.sameLanguage(Locale.forLanguageTag(language)) } }) { language ->
                val name = Locale.forLanguageTag(language).getDisplayLanguage(LocalConfiguration.current.locales[0])
                val natural = state.b("r.voice.installed") && language in neuralLanguages
                Box(Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                    Words(stringResource(if (natural) R.string.tools_voice_missing_natural else R.string.tools_voice_missing, name))
                }
            }
            if (voices == null || voices.isEmpty()) {
                item { Box(Modifier.padding(top = 10.dp)) { Words(stringResource(if (voices == null) R.string.tools_voices_loading else R.string.tools_no_offline_voices)) } }
                return@LazyColumn
            }
            // The reader's own languages first; the other fifty wait until they are asked for.
            val near = voices.filter { it.locale.language in languages || it.id == selected }
            val shown = if (everyLanguage) near + (voices - near.toSet()) else near
            item { SheetRow(stringResource(R.string.tools_voice_auto), chosen = selected == DEVICE_VOICE) { dispatch("ttsVoice:$DEVICE_VOICE") } }
            // Without keys: a name an engine gave to two voices would otherwise close the app.
            items(shown) { voice ->
                // Numbered within their language: the engine's own names say nothing to a reader.
                val kin = voices.filter { it.locale == voice.locale }
                val name = voice.locale.displayName
                SheetRow(if (kin.size > 1) "$name ${kin.indexOf(voice) + 1}" else name, chosen = voice.id == selected) { dispatch("ttsVoice:${voice.id}") }
            }
            if (!everyLanguage && near.size < voices.size) item {
                SheetRow(stringResource(R.string.tools_voice_other_languages, voices.size - near.size) + "  ›", last = true) { everyLanguage = true }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Words(text: String, strong: Boolean = false) =
    Text(text, color = Ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal)

@Composable
private fun NaturalVoices(state: UiState, dispatch: (String) -> Unit) {
    val whole = state.i("r.voice.megabytes")
    val arrived = state.i("r.voice.arrived")
    val installed = state.b("r.voice.installed")
    val selected = state.s("r.tool.voice")
    Column(Modifier.fillMaxWidth().testTag("natural-voices")) {
        Heading(stringResource(R.string.tools_voices_natural))
        // The voices stand here before they can be used as well, as what the download brings.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf("F", "M").forEach { group ->
                Column(Modifier.weight(1f)) {
                    neuralVoices.filter { it.startsWith(group) }.forEach { id ->
                        val (label, number) = naturalVoiceName(id)
                        SheetRow(stringResource(label, number), chosen = installed && selected == NEURAL_VOICE + id, tag = "voice-$id", enabled = installed) {
                            dispatch("ttsVoice:$NEURAL_VOICE$id")
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(min = 216.dp).padding(top = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                installed -> {
                    Words(stringResource(if (state.b("r.voice.sampling")) R.string.tools_voice_sampling else R.string.tools_voice_sample_hint))
                    NaturalLanguages(state)
                    val ratio = state.n("r.voice.ratio")
                    Words(when {
                        ratio <= 0 -> stringResource(R.string.voice_speed_unknown)
                        ratio < 1 -> stringResource(R.string.voice_speed_slow, "%.1f".format(ratio))
                        else -> stringResource(R.string.voice_speed, "%.1f".format(ratio))
                    })
                    SheetRow(stringResource(R.string.tools_voice_soft), chosen = state.b("r.voice.soft"), tag = "voice-soft") { dispatch("ttsSoft") }
                    // A voice an earlier version fetched, while the faster networks are not here yet.
                    if (state.b("r.voice.upgrade")) {
                        if (state.b("r.voice.fetching")) {
                            Words(stringResource(R.string.tools_voice_downloading, arrived, whole), strong = true)
                            Arrived(arrived, whole)
                        } else {
                            Words(stringResource(R.string.tools_voice_upgrade_hint))
                            // On mobile data or a Wi-Fi marked as such, the reader decides.
                            if (state.b("r.voice.metered")) {
                                Words(stringResource(R.string.tools_voice_upgrade_metered, state.i("r.voice.upgradeMb")), strong = true)
                            }
                            if (state.b("r.voice.failed")) Words(stringResource(R.string.tools_voice_download_failed))
                            T(stringResource(R.string.tools_voice_upgrade, state.i("r.voice.upgradeMb")), "ttsUpgrade", selected = true)
                        }
                    }
                    val made = state.i("r.prep.megabytes")
                    if (made > 0) T(stringResource(R.string.prepare_clear, made), "ttsPreparedClear")
                    if (state.b("r.voice.removing")) {
                        Words(stringResource(R.string.tools_voice_remove_ask), strong = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            T(stringResource(R.string.scrap_cancel), "ttsRemoveAsk:false")
                            T(stringResource(R.string.tools_voice_remove_yes), "ttsRemove")
                        }
                    } else {
                        T(stringResource(R.string.tools_voice_remove, state.i("r.voice.kept").coerceAtLeast(whole)), "ttsRemoveAsk:true")
                    }
                }
                state.b("r.voice.fetching") -> {
                    Words(stringResource(R.string.tools_voice_downloading, arrived, whole), strong = true)
                    Arrived(arrived, whole)
                    Words(stringResource(R.string.tools_voice_download_stays))
                    T(stringResource(R.string.tools_voice_stop), "ttsDownloadStop")
                }
                arrived > 0 -> {
                    Words(stringResource(R.string.tools_voice_download_paused, arrived, whole), strong = true)
                    Arrived(arrived, whole)
                    if (state.b("r.voice.failed")) Words(stringResource(R.string.tools_voice_download_failed))
                    T(stringResource(R.string.tools_voice_resume), "ttsDownload", selected = true)
                }
                else -> {
                    Words(stringResource(R.string.tools_voice_natural_about, whole))
                    NaturalLanguages(state)
                    if (state.b("r.voice.failed")) Words(stringResource(R.string.tools_voice_download_failed), strong = true)
                    T(stringResource(R.string.tools_voice_download, whole), "ttsDownload", selected = true)
                }
            }
        }
    }
}

/** The languages the natural voices read, the reader's own first and the rest when asked for. */
@Composable
private fun NaturalLanguages(state: UiState) {
    val locale = LocalConfiguration.current.locales[0]
    val own = state.strings("r.voice.languages").distinct().filter { it in neuralLanguages }
    var every by remember { mutableStateOf(false) }
    fun name(language: String) = Locale.forLanguageTag(language).getDisplayLanguage(locale)
    val rest = (neuralLanguages - own.toSet()).map(::name).sortedWith(java.text.Collator.getInstance(locale))
    val shown = own.map(::name)
    val text = if (every || shown.isEmpty()) (shown + rest).joinToString(", ") else stringResource(R.string.tools_voice_languages_more, shown.joinToString(", "), rest.size)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("natural-languages").clickable(enabled = !every) { every = true },
        verticalArrangement = Arrangement.Center,
    ) {
        Words(stringResource(R.string.tools_voice_languages))
        Words(text, strong = true)
    }
}

/** The speech engines on the device to pick from, and the way to Android's own settings, where voices are fetched. */
@Composable
private fun DeviceEngines(state: UiState, dispatch: (String) -> Unit) {
    val engines = (state.value("r.voice.engines") as? List<*>)?.filterIsInstance<DeviceEngine>().orEmpty()
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp).testTag("device-engines"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (engines.size > 1) {
            Words(stringResource(R.string.tools_voice_engine))
            engines.forEach { engine -> SheetRow(engine.name, chosen = engine.id == state.s("r.voice.engine")) { dispatch("ttsEngine:${engine.id}") } }
        } else Words(stringResource(R.string.tools_voice_engine_one, engines.firstOrNull()?.name ?: "–"))
        SheetRow(stringResource(R.string.tools_voice_settings) + "  ›", last = true) {
            runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

/** How much has arrived, as a framed rule filling with ink. */
@Composable
private fun Arrived(arrived: Int, whole: Int) {
    val part = if (whole > 0) (arrived.toFloat() / whole).coerceIn(0f, 1f) else 0f
    Box(
        Modifier.fillMaxWidth().height(14.dp).border(1.5.dp, Ink)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }.testTag("voice-progress"),
    ) {
        if (part > 0f) Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(Ink))
    }
}

/** The names the reader has corrected, to be heard or changed again. */
@Composable
private fun OwnNames(state: UiState, dispatch: (String) -> Unit) {
    val names = (state.value("r.voice.names") as? List<*>)?.filterIsInstance<Pair<*, *>>().orEmpty()
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp).testTag("spoken-names"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Heading(stringResource(R.string.tools_names))
        Words(stringResource(R.string.tools_names_hint))
        names.forEach { (name, reading) -> SheetRow("$name → $reading") { dispatch("ttsName:$name") } }
    }
}

/** One name and how the voice should say it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpokenNameCard(state: UiState, dispatch: (String) -> Unit) {
    val name = state.s("r.tool.name")
    var reading by remember(name) { mutableStateOf(state.s("r.tool.reading")) }
    val label = stringResource(R.string.tools_name_reading)
    Column(
        Modifier.fillMaxWidth().background(Paper).border(1.5.dp, Ink).padding(20.dp).testTag("spoken-name"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Heading(stringResource(R.string.tools_name_fix))
        Text(name, color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Words(stringResource(R.string.tools_name_hint))
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).border(1.5.dp, Ink).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            BasicTextField(
                reading, { reading = it.take(120) },
                Modifier.fillMaxWidth().testTag("spoken-name-field").semantics { contentDescription = label }, singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 18.sp), cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (reading.isNotBlank()) dispatch("ttsNameSave:$reading") }),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T(stringResource(R.string.tools_name_save), "ttsNameSave:$reading", selected = true, disabled = reading.isBlank())
            T(stringResource(if (state.b("r.voice.sampling")) R.string.tools_voice_sampling else R.string.tools_name_try), "ttsNameTry:$reading", disabled = reading.isBlank())
            if (state.b("r.tool.nameOwn")) T(stringResource(R.string.tools_name_forget), "ttsNameSave:")
            T(stringResource(R.string.tools_close), "dismissTool", outlined = false)
        }
    }
}

/**
 * Asks once whether to fetch the faster networks for a voice an earlier version fetched, where the
 * connection is paid for by the megabyte and they do not come by themselves.
 */
@Composable
internal fun FasterVoiceDialog(state: UiState, dispatch: (String) -> Unit) {
    val megabytes = state.i("r.voice.offer")
    if (megabytes <= 0) return
    androidx.compose.ui.window.Dialog(onDismissRequest = { dispatch("ttsUpgradeLater") }) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().background(Paper).border(1.5.dp, Ink).padding(20.dp)
                .testTag("faster-voice-offer"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.tools_voice_faster_title),
                color = Ink, fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.tools_voice_faster_offer, megabytes), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                DialogButton(stringResource(R.string.tools_voice_faster_later), strong = false) { dispatch("ttsUpgradeLater") }
                DialogButton(stringResource(R.string.tools_voice_upgrade, megabytes), strong = true) { dispatch("ttsUpgrade") }
            }
        }
    }
}
