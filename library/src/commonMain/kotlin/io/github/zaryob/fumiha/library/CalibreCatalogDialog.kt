package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.library.resources.Res
import io.github.zaryob.fumiha.library.resources.calibre_added
import io.github.zaryob.fumiha.library.resources.calibre_address
import io.github.zaryob.fumiha.library.resources.calibre_auth_error
import io.github.zaryob.fumiha.library.resources.calibre_back
import io.github.zaryob.fumiha.library.resources.calibre_close
import io.github.zaryob.fumiha.library.resources.calibre_connect
import io.github.zaryob.fumiha.library.resources.calibre_connection_error
import io.github.zaryob.fumiha.library.resources.calibre_download
import io.github.zaryob.fumiha.library.resources.calibre_empty
import io.github.zaryob.fumiha.library.resources.calibre_invalid_address
import io.github.zaryob.fumiha.library.resources.calibre_next
import io.github.zaryob.fumiha.library.resources.calibre_password
import io.github.zaryob.fumiha.library.resources.calibre_previous
import io.github.zaryob.fumiha.library.resources.calibre_search
import io.github.zaryob.fumiha.library.resources.calibre_server
import io.github.zaryob.fumiha.library.resources.calibre_title
import io.github.zaryob.fumiha.library.resources.calibre_username
import io.github.zaryob.fumiha.library.resources.calibre_working
import io.github.zaryob.fumiha.library.resources.phone_calibre_connecting
import io.github.zaryob.fumiha.library.resources.phone_calibre_title
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.eInkListRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.UndimmedOnEInk
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.touchSize
import org.jetbrains.compose.resources.stringResource

data class CalibreUiDownload(val url: String, val format: BookFormat)

data class CalibreUiEntry(
    val title: String,
    val author: String,
    val catalogUrl: String?,
    val downloads: List<CalibreUiDownload>,
)

data class CalibreUiFeed(
    val url: String,
    val title: String,
    val entries: List<CalibreUiEntry>,
    val nextUrl: String?,
    val previousUrl: String?,
    val searchTemplate: String?,
)

enum class CalibreStatus { NONE, INVALID_ADDRESS, AUTH_ERROR, CONNECTION_ERROR, ADDED }

data class CalibreDialogState(
    val visible: Boolean = false,
    val address: String = "",
    val username: String = "",
    val password: String = "",
    val feed: CalibreUiFeed? = null,
    val busy: Boolean = false,
    val canGoBack: Boolean = false,
    val status: CalibreStatus = CalibreStatus.NONE,
    val detailMessage: String = "",
)

/** Dialog heading matching the phone Calibre flow: the feed title once loaded, or the default title. */
internal fun calibreDialogHeading(feedTitle: String?, defaultTitle: String): String =
    feedTitle?.trim()?.takeIf { it.isNotEmpty() } ?: defaultTitle

/** Label for the Calibre connect button while idle vs connecting. */
internal fun calibreConnectLabel(busy: Boolean, connecting: String, connect: String): String =
    if (busy) connecting else connect

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedCalibreCatalogDialog(
    state: CalibreDialogState,
    onAddressChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConnect: () -> Unit,
    onSearch: (String) -> Unit,
    onLoad: (String) -> Unit,
    onDownload: (CalibreUiEntry, CalibreUiDownload) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    if (!state.visible) return
    if (phoneLibrary()) {
        PhoneCalibre(state, onAddressChange, onUsernameChange, onPasswordChange, onConnect, onSearch, onLoad, onDownload, onBack, onClose)
        return
    }
    val feed = state.feed
    var search by remember(feed?.url) { mutableStateOf("") }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        UndimmedOnEInk()
        Box(Modifier.imePadding().padding(18.dp)) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    .raisedBox(1.5.dp).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        calibreDialogHeading(feed?.title, stringResource(Res.string.phone_calibre_title)),
                        Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Bold, fontSize = 21.sp,
                    )
                    CalibreButton(stringResource(Res.string.calibre_close), onClick = onClose)
                }
                if (feed == null) {
                    // The fields scroll where the window is low; the way to connect stays under them.
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                    OutlinedTextField(
                        state.address,
                        onAddressChange,
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.calibre_address)) },
                        placeholder = { Text("http://192.168.1.5:8080") },
                        singleLine = true,
                        enabled = !state.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = catalogFieldColours(),
                    )
                    OutlinedTextField(
                        state.username,
                        onUsernameChange,
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.calibre_username)) },
                        enabled = !state.busy,
                        singleLine = true,
                        colors = catalogFieldColours(),
                    )
                    OutlinedTextField(
                        state.password,
                        onPasswordChange,
                        Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.calibre_password)) },
                        singleLine = true,
                        enabled = !state.busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = catalogFieldColours(),
                    )
                    }
                    CalibreButton(
                        calibreConnectLabel(state.busy, stringResource(Res.string.phone_calibre_connecting), stringResource(Res.string.calibre_connect)),
                        modifier = Modifier.testTag("calibre-connect"),
                        primary = true,
                        disabled = state.busy,
                        onClick = onConnect,
                    )
                } else {
                    if (feed.searchTemplate != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                search,
                                { search = it },
                                Modifier.weight(1f),
                                label = { Text(stringResource(Res.string.calibre_search)) },
                                singleLine = true,
                                colors = catalogFieldColours(),
                            )
                            CalibreButton(
                                stringResource(Res.string.calibre_search),
                                disabled = state.busy || search.isBlank(),
                                onClick = { onSearch(search) },
                            )
                        }
                    }
                    if (feed.entries.isEmpty()) Text(stringResource(Res.string.calibre_empty), color = InkSecondary)
                    LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 540.dp)) {
                        itemsIndexed(feed.entries) { index, entry ->
                            val catalogUrl = entry.catalogUrl
                            // A section of the catalogue is a row that leads on; a book is a card with its ways to take it.
                            if (catalogUrl != null && entry.downloads.isEmpty()) {
                                CalibreSectionRow(entry, disabled = state.busy, onClick = { onLoad(catalogUrl) })
                                return@itemsIndexed
                            }
                            Column(
                                Modifier.padding(bottom = if (index == feed.entries.lastIndex) 0.dp else 8.dp)
                                    .fillMaxWidth().clip(CardShape).background(Paper).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (catalogUrl != null) {
                                    CalibreButton(
                                        entry.title,
                                        modifier = Modifier.fillMaxWidth(),
                                        disabled = state.busy,
                                        onClick = { onLoad(catalogUrl) },
                                    )
                                } else {
                                    Text(entry.title, color = Ink, fontWeight = FontWeight.SemiBold)
                                }
                                if (entry.author.isNotBlank()) Text(entry.author, color = InkSecondary)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    entry.downloads.forEach { item ->
                                        CalibreButton(
                                            stringResource(Res.string.calibre_download, item.format.label),
                                            disabled = state.busy,
                                            onClick = { onDownload(entry, item) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CalibreButton(
                            stringResource(if (state.canGoBack) Res.string.calibre_back else Res.string.calibre_server),
                            disabled = state.busy,
                            onClick = onBack,
                        )
                        feed.previousUrl?.let { url ->
                            CalibreButton(stringResource(Res.string.calibre_previous), disabled = state.busy, onClick = { onLoad(url) })
                        }
                        feed.nextUrl?.let { url ->
                            CalibreButton(stringResource(Res.string.calibre_next), disabled = state.busy, onClick = { onLoad(url) })
                        }
                    }
                }
                val messageText = when {
                    state.busy -> stringResource(Res.string.calibre_working)
                    state.status == CalibreStatus.INVALID_ADDRESS -> stringResource(Res.string.calibre_invalid_address)
                    state.status == CalibreStatus.AUTH_ERROR -> stringResource(Res.string.calibre_auth_error)
                    state.status == CalibreStatus.CONNECTION_ERROR -> stringResource(Res.string.calibre_connection_error)
                    state.status == CalibreStatus.ADDED -> stringResource(Res.string.calibre_added)
                    state.detailMessage.isNotBlank() -> state.detailMessage
                    else -> null
                }
                messageText?.let { Text(it, color = InkSecondary) }
            }
        }
    }
}

@Composable
private fun CalibreButton(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    disabled: Boolean = false,
    onClick: () -> Unit,
) {
    CompositionLocalProvider(LocalDispatch provides { onClick() }) {
        T(label, action = "calibre", modifier = modifier.heightIn(min = touchSize(44.dp)), primary = primary, disabled = disabled)
    }
}

/**
 * A section of the catalogue: its name read from the left, a thin rule under it and the way on at
 * its end. Its height is in the measure of the window it stands in, as the buttons round it are.
 */
@Composable
private fun CalibreSectionRow(entry: CalibreUiEntry, disabled: Boolean, onClick: () -> Unit) {
    val ink = if (disabled) DisabledInk else Ink
    CompositionLocalProvider(LocalDispatch provides { onClick() }) {
        MirroredRow(
            Modifier
                .fillMaxWidth()
                .action("calibre", enabled = !disabled, role = Role.Button)
                .padding(horizontal = 12.dp)
                .height(52.dp)
                .then(if (LocalEInk.current) Modifier.eInkListRow(chosen = false, last = false) else Modifier.bottomLine(1.dp)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (entry.author.isNotBlank()) {
                    Text(entry.author, color = if (disabled) DisabledInk else InkSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("›", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
    }
}
