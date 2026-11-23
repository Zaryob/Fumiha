package io.github.zaryob.fumiha.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.LibraryViewModel
import io.github.zaryob.fumiha.data.BookLayout
import io.github.zaryob.fumiha.data.LibraryMode
import io.github.zaryob.fumiha.data.LibraryPreferences
import io.github.zaryob.fumiha.data.Source

@Composable
internal fun SettingsScreen(
    sources: List<Source>, prefs: LibraryPreferences, busy: Boolean, model: LibraryViewModel,
    addFolder: () -> Unit, showDialog: (LibraryDialog) -> Unit,
) {
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingsHeading("Scanning folders")
        Text("Fumiha indexes PDF and EPUB files in the folders you choose, including their subfolders.", style = BooxTypography.Body)
        if (sources.isEmpty()) Text("No folders connected.", style = BooxTypography.Label, color = BooxColors.SoftInk)
        sources.forEach { source ->
            Row(
                Modifier.fillMaxWidth().background(BooxColors.Wash, RoundedCornerShape(8.dp)).padding(start = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(BooxIcons.FOLDER, color = BooxColors.Pine)
                Text(source.name, Modifier.weight(1f).padding(vertical = 8.dp), style = BooxTypography.Body)
                BooxComponents.IconButton(BooxIcons.CLOSE, "Disconnect ${source.name}", !busy) {
                    showDialog(LibraryDialog.Disconnect(source))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BooxComponents.Button("Add folder", addFolder, icon = BooxIcons.PLUS, enabled = !busy)
            BooxComponents.Button("Refresh folders", model::refresh, icon = BooxIcons.REFRESH, enabled = !busy && sources.isNotEmpty())
        }
        SettingToggle("Scan folders on startup", prefs.autoScanFolders) { value ->
            model.settings { it.copy(autoScanFolders = value) }
        }
        HorizontalDivider(color = BooxColors.Rule)
        SettingsHeading("Display")
        SettingToggle("Show document covers", prefs.showCovers) { value -> model.settings { it.copy(showCovers = value) } }
        SettingToggle("Show recently opened book in Library", prefs.showRecent) { value -> model.settings { it.copy(showRecent = value) } }
        Text("Book layout", style = BooxTypography.Label)
        Row(Modifier.background(BooxColors.Wash, RoundedCornerShape(8.dp))) {
            BookLayout.entries.forEach { layout ->
                Option(layout.label, prefs.layout == layout, { model.settings { it.copy(layout = layout) } })
            }
        }
        HorizontalDivider(color = BooxColors.Rule)
        SettingsHeading("Organization")
        Text("Library mode", style = BooxTypography.Label)
        Row(Modifier.background(BooxColors.Wash, RoundedCornerShape(8.dp))) {
            LibraryMode.entries.forEach { mode ->
                Option(mode.label, prefs.mode == mode, { model.settings { it.copy(mode = mode) } })
            }
        }
        BooxComponents.Button("Restore hidden books", model::restoreHidden)
        HorizontalDivider(color = BooxColors.Rule)
        SettingsHeading("Reader")
        SettingToggle("Use Android’s reader chooser", prefs.alwaysChooseReader) { value ->
            model.settings { it.copy(alwaysChooseReader = value) }
        }
    }
}

@Composable
private fun SettingsHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = BooxTypography.Heading, color = BooxColors.Ink)
}

@Composable
private fun SettingToggle(label: String, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(5.dp)
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = BooxDimensions.Touch)
            .toggleable(value = enabled, role = Role.Checkbox, onValueChange = onChange)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), style = BooxTypography.Body)
        Box(
            Modifier.size(24.dp).background(if (enabled) BooxColors.Pine else BooxColors.Paper, shape)
                .border(1.dp, if (enabled) BooxColors.Pine else BooxColors.Ink, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (enabled) Glyph(BooxIcons.CHECK, Modifier.size(17.dp), BooxColors.White)
        }
    }
}
