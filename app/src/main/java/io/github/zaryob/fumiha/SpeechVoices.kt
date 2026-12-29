package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.reader.R as ReaderR
import io.github.zaryob.fumiha.reader.VoiceRow
import io.github.zaryob.fumiha.reader.DeviceVoice
import io.github.zaryob.fumiha.reader.DeviceVoicesPage
import io.github.zaryob.fumiha.reader.SharedOwnNamesSection
import io.github.zaryob.fumiha.reader.ShelfScreenBar
import io.github.zaryob.fumiha.reader.SharedSpokenNameCard
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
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
    val choices = voices.orEmpty().map { voice ->
        val kin = voices.orEmpty().filter { it.locale == voice.locale }
        val name = voice.locale.displayName
        val label = if (kin.size > 1) "$name ${kin.indexOf(voice) + 1}" else name
        DeviceVoice(voice.id, label, voice.locale.language in languages)
    }
    DeviceVoicesPage(choices, selected, dispatch,
        beforeVoices = {
            if (state.b("r.voice.supported")) item { NaturalVoices(state, dispatch) }
            item { SharedOwnNamesSection(state, dispatch) }
        },
        deviceSettings = {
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
            }
        },
    )
}

@Composable
private fun Heading(text: String) = io.github.zaryob.fumiha.reader.VoicesHeading(text)

@Composable
private fun Words(text: String, strong: Boolean = false) =
    Text(text, color = Ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal)

@Composable
private fun NaturalVoices(state: UiState, dispatch: (String) -> Unit) {
    val whole = state.i("r.voice.megabytes")
    val arrived = state.i("r.voice.arrived")
    val installed = state.b("r.voice.installed")
    val selected = state.s("r.tool.voice")
    // On a phone the one thing to do about the voices is a bar across the page.
    val wide = if (io.github.zaryob.fumiha.reader.selectionMenuIsSheet()) Modifier.fillMaxWidth() else Modifier
    Column(Modifier.fillMaxWidth().testTag("natural-voices")) {
        Heading(stringResource(R.string.tools_voices_natural))
        // The voices stand here before they can be used as well, as what the download brings.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf("F", "M").forEach { group ->
                Column(Modifier.weight(1f)) {
                    neuralVoices.filter { it.startsWith(group) }.forEach { id ->
                        val (label, number) = naturalVoiceName(id)
                        VoiceRow(stringResource(label, number), chosen = installed && selected == NEURAL_VOICE + id, tag = "voice-$id", enabled = installed) {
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
                    Words(stringResource(if (state.b("r.voice.sampling")) ReaderR.string.tools_voice_sampling else R.string.tools_voice_sample_hint))
                    NaturalLanguages(state)
                    val ratio = state.n("r.voice.ratio")
                    Words(when {
                        ratio <= 0 -> stringResource(R.string.voice_speed_unknown)
                        ratio < 1 -> stringResource(R.string.voice_speed_slow, "%.1f".format(ratio))
                        else -> stringResource(R.string.voice_speed, "%.1f".format(ratio))
                    })
                    VoiceRow(stringResource(R.string.tools_voice_soft), chosen = state.b("r.voice.soft"), tag = "voice-soft") { dispatch("ttsSoft") }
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
                            T(stringResource(R.string.tools_voice_upgrade, state.i("r.voice.upgradeMb")), "ttsUpgrade", primary = true)
                        }
                    }
                    val made = state.i("r.prep.megabytes")
                    if (made > 0) T(stringResource(R.string.prepare_clear, made), "ttsPreparedClear")
                    if (state.b("r.voice.removing")) {
                        Words(stringResource(R.string.tools_voice_remove_ask), strong = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            T(stringResource(ReaderR.string.scrap_cancel), "ttsRemoveAsk:false")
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
                    T(stringResource(R.string.tools_voice_stop), "ttsDownloadStop", wide)
                }
                arrived > 0 -> {
                    Words(stringResource(R.string.tools_voice_download_paused, arrived, whole), strong = true)
                    Arrived(arrived, whole)
                    if (state.b("r.voice.failed")) Words(stringResource(R.string.tools_voice_download_failed))
                    T(stringResource(R.string.tools_voice_resume), "ttsDownload", wide, primary = true)
                }
                else -> {
                    Words(stringResource(R.string.tools_voice_natural_about, whole))
                    NaturalLanguages(state)
                    if (state.b("r.voice.failed")) Words(stringResource(R.string.tools_voice_download_failed), strong = true)
                    T(stringResource(R.string.tools_voice_download, whole), "ttsDownload", wide, primary = true)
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
            engines.forEach { engine -> VoiceRow(engine.name, chosen = engine.id == state.s("r.voice.engine")) { dispatch("ttsEngine:${engine.id}") } }
        } else Words(stringResource(R.string.tools_voice_engine_one, engines.firstOrNull()?.name ?: "–"))
        VoiceRow(stringResource(R.string.tools_voice_settings), last = true, leads = true) {
            runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

/** How much has arrived, as a framed rule filling with ink; on a colour screen, a grey one filling with the book's colour. */
@Composable
private fun Arrived(arrived: Int, whole: Int) {
    val part = if (whole > 0) (arrived.toFloat() / whole).coerceIn(0f, 1f) else 0f
    // A phone's bar fills with the book's colour on a grey ground, as its other measures do.
    val phone = io.github.zaryob.fumiha.reader.selectionMenuIsSheet()
    val tablet = tabletLayout()
    val fill = if (phone || tablet) io.github.zaryob.fumiha.core.ui.Accent else Ink
    Box(
        Modifier.fillMaxWidth().then(when {
            phone -> Modifier.height(10.dp).background(io.github.zaryob.fumiha.core.ui.PaperTint)
            tablet -> Modifier.height(14.dp).background(io.github.zaryob.fumiha.core.ui.TrackColour)
            else -> Modifier.height(14.dp).border(1.5.dp, Ink)
        })
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f) }.testTag("voice-progress"),
    ) {
        if (part > 0f) Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(fill))
    }
}

/**
 * Asks whether to fetch the faster networks for a voice an earlier version fetched, where the
 * connection is paid for by the megabyte and they do not come by themselves: once when the app is
 * opened, and again when that voice cannot keep up with a reading.
 */
@Composable
internal fun FasterVoiceDialog(state: UiState, dispatch: (String) -> Unit) {
    val megabytes = state.i("r.voice.offer")
    // On a phone it is asked at the foot of the page, which stays in sight.
    if (io.github.zaryob.fumiha.core.ui.phoneLayout()) return io.github.zaryob.fumiha.library.PhoneFootQuestion(
        megabytes > 0, "faster-voice-offer", stringResource(R.string.tools_voice_faster_ask),
        stringResource(R.string.tools_voice_faster_ask_text, megabytes), stringResource(R.string.tools_voice_faster_later),
        stringResource(R.string.tools_voice_faster_get), onNo = { dispatch("ttsUpgradeLater") }, onYes = { dispatch("ttsUpgrade") },
    )
    if (megabytes <= 0) return
    androidx.compose.ui.window.Dialog(onDismissRequest = { dispatch("ttsUpgradeLater") }) {
        io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().raisedBox(1.5.dp).padding(20.dp)
                .testTag("faster-voice-offer"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.tools_voice_faster_title),
                color = Ink, fontFamily = TitleFont, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.tools_voice_faster_offer, megabytes), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                DialogButton(stringResource(R.string.tools_voice_faster_later), strong = false) { dispatch("ttsUpgradeLater") }
                DialogButton(stringResource(R.string.tools_voice_upgrade, megabytes), strong = true) { dispatch("ttsUpgrade") }
            }
        }
    }
}

/** Asks once for the right to set the device's sleep time, where it alone decides when the screen goes off. */
@Composable
internal fun SleepPermissionDialog(state: UiState, dispatch: (String) -> Unit) {
    if (!state.b("r.sleepAsk")) return
    androidx.compose.ui.window.Dialog(onDismissRequest = { dispatch("sleepAskLater") }) {
        io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().raisedBox(1.5.dp).padding(20.dp)
                .testTag("sleep-permission"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.sleep_permission_title),
                color = Ink, fontFamily = TitleFont, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.sleep_permission_text), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                DialogButton(stringResource(R.string.tools_voice_faster_later), strong = false) { dispatch("sleepAskLater") }
                DialogButton(stringResource(R.string.sleep_permission_open), strong = true) {
                    dispatch("sleepAskLater")
                    dispatch("sleepAllow")
                }
            }
        }
    }
}
