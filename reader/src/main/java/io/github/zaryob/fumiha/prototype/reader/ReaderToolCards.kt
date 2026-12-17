package io.github.zaryob.fumiha.prototype.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.T

@Composable
fun SheetRow(label: String, last: Boolean = false, chosen: Boolean = false, tag: String = "", enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (last) Modifier else Modifier.drawBehind {
                val line = 1.dp.toPx()
                drawRect(Ink, Offset(0f, size.height - line), Size(size.width, line))
            })
            .then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
            .semantics { if (chosen) selected = true }
            .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = if (enabled) Ink else InkTertiary, fontSize = 16.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        // The choice in force is marked by a tick as well as by weight.
        if (chosen) Text("✓", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SharedOwnNamesSection(state: UiState, dispatch: (String) -> Unit) {
    val names = (state.value("r.voice.names") as? List<*>)?.filterIsInstance<Pair<*, *>>().orEmpty()
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp).testTag("spoken-names"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.tools_names), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.tools_names_hint), color = InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        names.forEach { (name, reading) -> SheetRow("$name → $reading") { dispatch("ttsName:$name") } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedSpokenNameCard(state: UiState, dispatch: (String) -> Unit) {
    val name = state.s("r.tool.name")
    var reading by remember(name) { mutableStateOf(state.s("r.tool.reading")) }
    val label = stringResource(R.string.tools_name_reading)
    Column(
        Modifier.fillMaxWidth().background(Paper).border(1.5.dp, Ink).padding(20.dp).testTag("spoken-name"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(R.string.tools_name_fix),
            color = Ink,
            fontFamily = FontFamily.Serif,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(name, color = Ink, fontSize = 22.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.tools_name_hint), color = InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).border(1.5.dp, Ink).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                reading,
                { reading = it.take(120) },
                Modifier.fillMaxWidth().testTag("spoken-name-field").semantics { contentDescription = label },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 18.sp),
                cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (reading.isNotBlank()) dispatch("ttsNameSave:$reading") }),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T(stringResource(R.string.tools_name_save), "ttsNameSave:$reading", selected = true, disabled = reading.isBlank())
            T(
                stringResource(if (state.b("r.voice.sampling")) R.string.tools_voice_sampling else R.string.tools_name_try),
                "ttsNameTry:$reading",
                disabled = reading.isBlank(),
            )
            if (state.b("r.tool.nameOwn")) T(stringResource(R.string.tools_name_forget), "ttsNameSave:")
            T(stringResource(R.string.tools_close), "dismissTool", outlined = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedRelinkDialog(state: UiState, text: String, dispatch: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Paper)
            .border(1.5.dp, Ink)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("relink-dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.tools_relink_title),
            color = Ink,
            fontFamily = FontFamily.Serif,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        val missingLabel = text.ifBlank { stringResource(R.string.scrap_source) }
        Text(stringResource(R.string.tools_relink_missing, missingLabel), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
        val matches = (state.value("r.tool.relinkMatches") as? List<*>).orEmpty()
            .filterIsInstance<Pair<*, *>>()
        if (matches.isNotEmpty()) {
            Text(stringResource(R.string.tools_relink_matches), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            LazyColumn(Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(matches) { (bookId, bookTitle) ->
                    val id = bookId?.toString().orEmpty()
                    val label = bookTitle?.toString().orEmpty()
                    if (id.isNotEmpty() && label.isNotEmpty()) {
                        T(label, "relinkSelect:$id", Modifier.fillMaxWidth())
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(stringResource(R.string.tools_relink_choose_file), "relinkPickFile", selected = true)
            Spacer(Modifier.weight(1f))
            T(stringResource(R.string.tools_close), "dismissTool")
        }
    }
}

@Composable
fun PdfFigureBox(aspectRatio: Float, bitmap: ImageBitmap?) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(aspectRatio.coerceIn(0.25f, 6f)),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                it,
                stringResource(R.string.tools_pdf_figure),
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
