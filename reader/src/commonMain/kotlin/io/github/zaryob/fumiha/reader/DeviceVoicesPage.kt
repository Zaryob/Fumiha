package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.core.ui.*
import org.jetbrains.compose.resources.stringResource

data class DeviceVoice(val id: String, val label: String, val preferred: Boolean)

@Composable
fun SharedOwnNamesSection(state: UiState, dispatch: (String) -> Unit) {
    val names = (state.value("r.voice.names") as? List<*>)?.filterIsInstance<Pair<*, *>>().orEmpty()
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp).testTag("spoken-names"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        VoicesHeading(stringResource(Res.string.tools_names))
        Text(stringResource(Res.string.tools_names_hint), color = InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        names.forEach { (name, reading) -> VoiceRow("$name → $reading") { dispatch("ttsName:$name") } }
    }
}

@Composable
fun DeviceVoicesPage(
    voices: List<DeviceVoice>, selected: String, dispatch: (String) -> Unit,
    beforeVoices: LazyListScope.() -> Unit = {}, deviceSettings: LazyListScope.() -> Unit = {},
) {
    var everyLanguage by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Paper).consumeBackgroundTaps().testTag("voices-page")) {
        val phone = phoneReader()
        if (phone) PhoneCoverHead(stringResource(Res.string.tools_offline_voices)) { dispatch("dismissTool") }
        else Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .drawBehind { drawRect(Ink, Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val back = stringResource(Res.string.reader_trail_back)
            Box(Modifier.size(48.dp).semantics { contentDescription = back }
                .clickable(role = Role.Button) { dispatch("dismissTool") }, contentAlignment = Alignment.Center) {
                Icon("back", Modifier.size(20.dp), Ink)
            }
            Text(stringResource(Res.string.tools_offline_voices), Modifier.weight(1f), color = Ink,
                fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = if (phone) 20.dp else 24.dp, vertical = if (phone) 14.dp else 18.dp)) {
            beforeVoices()
            item { VoicesHeading(stringResource(Res.string.tools_voices_device)) }
            deviceSettings()
            if (voices.isEmpty()) return@LazyColumn
            val (near, other) = voices.partition { it.preferred || it.id == selected }
            item { VoiceRow(stringResource(Res.string.tools_voice_auto), chosen = selected == "device") { dispatch("ttsVoice:device") } }
            items(if (everyLanguage) near + other else near) { voice ->
                VoiceRow(voice.label, chosen = voice.id == selected) { dispatch("ttsVoice:${voice.id}") }
            }
            if (!everyLanguage && other.isNotEmpty()) item {
                VoiceRow(stringResource(Res.string.tools_voice_other_languages, other.size), last = true, leads = true) { everyLanguage = true }
            }
        }
    }
}

/** The name over one part of the voices' page; on a phone it is small and in the book's colour, as on the settings' pages. */
@Composable
fun VoicesHeading(text: String) =
    if (phoneReader()) Text(text, color = Accent, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold)
    else Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)

/** A row of the voices' page. */
@Composable
fun VoiceRow(
    label: String, last: Boolean = false, chosen: Boolean = false, tag: String = "", enabled: Boolean = true,
    /** The row leads somewhere: a phone has the mark of that at its end, other screens after its words. */
    leads: Boolean = false, onClick: () -> Unit,
) = SheetRow(if (leads && !phoneReader()) "$label  ›" else label, last && !phoneReader(), chosen, tag, enabled, voices = true, leads = leads, onClick = onClick)

@Composable
fun SheetRow(label: String, last: Boolean = false, chosen: Boolean = false, tag: String = "", enabled: Boolean = true, voices: Boolean = false, leads: Boolean = false, onClick: () -> Unit) {
    // A phone's rows are a little higher, parted by a thin grey rule, with a drawn tick.
    val phone = voices && phoneReader()
    val rule = if (phone) Hairline else Ink
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (phone) 54.dp else 52.dp)
            .then(if (last) Modifier else Modifier.drawBehind {
                val line = 1.dp.toPx()
                drawRect(rule, Offset(0f, size.height - line), Size(size.width, line))
            })
            .then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
            .semantics { if (chosen) selected = true }
            .clickable(interactionSource = null, indication = io.github.zaryob.fumiha.core.ui.pressTone(), enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = if (enabled) Ink else InkTertiary, fontSize = 16.sp, fontWeight = if (chosen) FontWeight.Bold else if (phone) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        // The choice in force is marked by a tick as well as by weight.
        if (leads && phone) Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
        if (chosen && phone) Icon("done", Modifier.size(20.dp), Ink)
        else if (chosen) Text("✓", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
