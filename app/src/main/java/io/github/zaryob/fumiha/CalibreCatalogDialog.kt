package io.github.zaryob.fumiha

import androidx.compose.runtime.Composable
import io.github.zaryob.fumiha.prototype.library.CalibreDialogState
import io.github.zaryob.fumiha.prototype.library.CalibreStatus
import io.github.zaryob.fumiha.prototype.library.CalibreUiDownload
import io.github.zaryob.fumiha.prototype.library.CalibreUiEntry
import io.github.zaryob.fumiha.prototype.library.CalibreUiFeed
import io.github.zaryob.fumiha.prototype.library.SharedCalibreCatalogDialog
import java.net.URI

@Composable
internal fun CalibreCatalogDialog(model: CalibreCatalogModel) {
    val feed = model.feed
    val uiState = CalibreDialogState(
        visible = model.visible,
        address = model.address,
        username = model.username,
        password = model.password,
        feed = feed?.let { f ->
            CalibreUiFeed(
                url = f.url.toString(),
                title = f.title,
                entries = f.entries.map { e ->
                    CalibreUiEntry(
                        title = e.title,
                        author = e.author,
                        catalogUrl = e.catalog?.toString(),
                        downloads = e.downloads.map { d -> CalibreUiDownload(d.url.toString(), d.format) },
                    )
                },
                nextUrl = f.next?.toString(),
                previousUrl = f.previous?.toString(),
                searchTemplate = f.searchTemplate,
            )
        },
        busy = model.busy,
        canGoBack = model.canGoBack,
        status = when (model.message) {
            R.string.calibre_invalid_address -> CalibreStatus.INVALID_ADDRESS
            R.string.calibre_auth_error -> CalibreStatus.AUTH_ERROR
            R.string.calibre_connection_error -> CalibreStatus.CONNECTION_ERROR
            R.string.calibre_added -> CalibreStatus.ADDED
            else -> CalibreStatus.NONE
        },
    )

    SharedCalibreCatalogDialog(
        state = uiState,
        onAddressChange = { model.address = it },
        onUsernameChange = { model.username = it },
        onPasswordChange = { model.password = it },
        onConnect = model::connect,
        onSearch = model::search,
        onLoad = { url -> model.load(URI.create(url)) },
        onDownload = { uiEntry, uiDownload ->
            val row = uiState.feed?.entries?.indexOf(uiEntry) ?: -1
            val entry = feed?.entries?.getOrNull(row)
            val download = entry?.downloads?.getOrNull(uiEntry.downloads.indexOf(uiDownload))
            if (entry != null && download != null) model.download(entry, download)
        },
        onBack = model::back,
        onClose = model::close,
    )
}
