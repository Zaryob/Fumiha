package io.github.zaryob.fumiha

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.T

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalibreCatalogDialog(model: CalibreCatalogModel) {
    if (!model.visible) return
    val feed = model.feed
    var search by remember(feed?.url) { mutableStateOf("") }
    Dialog(onDismissRequest = model::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.imePadding().padding(18.dp)) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().clip(CardShape).background(PaperLift)
                    .border(1.dp, HairlineStrong, CardShape).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.calibre_title), color = Ink, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                    CalibreButton(stringResource(R.string.calibre_close), onClick = model::close)
                }
                if (feed == null) {
                    OutlinedTextField(model.address, { model.address = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.calibre_address)) }, placeholder = { Text("http://192.168.1.5:8080") },
                        singleLine = true, enabled = !model.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                    OutlinedTextField(model.username, { model.username = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.calibre_username)) }, enabled = !model.busy, singleLine = true)
                    OutlinedTextField(model.password, { model.password = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.calibre_password)) }, singleLine = true, enabled = !model.busy,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    CalibreButton(stringResource(R.string.calibre_connect), selected = true, disabled = model.busy, onClick = model::connect)
                } else {
                    Text(feed.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    if (feed.searchTemplate != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(search, { search = it }, Modifier.weight(1f),
                                label = { Text(stringResource(R.string.calibre_search)) }, singleLine = true)
                            CalibreButton(stringResource(R.string.calibre_search), disabled = model.busy || search.isBlank(), onClick = { model.search(search) })
                        }
                    }
                    if (feed.entries.isEmpty()) Text(stringResource(R.string.calibre_empty), color = InkSecondary)
                    LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 540.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(feed.entries) { entry ->
                            Column(Modifier.fillMaxWidth().clip(CardShape).background(Paper).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (entry.catalog != null) {
                                    CalibreButton(entry.title, modifier = Modifier.fillMaxWidth(), disabled = model.busy,
                                        onClick = { model.load(entry.catalog) })
                                } else {
                                    Text(entry.title, color = Ink, fontWeight = FontWeight.SemiBold)
                                }
                                if (entry.author.isNotBlank()) Text(entry.author, color = InkSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    entry.downloads.forEach { item ->
                                        CalibreButton(stringResource(R.string.calibre_download, item.format.label), disabled = model.busy,
                                            onClick = { model.download(entry, item) })
                                    }
                                }
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CalibreButton(stringResource(if (model.canGoBack) R.string.calibre_back else R.string.calibre_server),
                            disabled = model.busy, onClick = model::back)
                        feed.previous?.let { url ->
                            CalibreButton(stringResource(R.string.calibre_previous), disabled = model.busy, onClick = { model.load(url) })
                        }
                        feed.next?.let { url ->
                            CalibreButton(stringResource(R.string.calibre_next), disabled = model.busy, onClick = { model.load(url) })
                        }
                    }
                }
                val message = if (model.busy) R.string.calibre_working else model.message
                message?.let { Text(stringResource(it), color = InkSecondary) }
            }
        }
    }
}

@Composable
private fun CalibreButton(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    disabled: Boolean = false,
    onClick: () -> Unit,
) {
    CompositionLocalProvider(LocalDispatch provides { onClick() }) {
        T(label, action = "calibre", modifier = modifier, selected = selected, disabled = disabled)
    }
}
