package io.github.zaryob.fumiha.prototype.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.library.resources.*
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.action
import org.jetbrains.compose.resources.stringResource

/**
 * Asked once, the first time the app opens with somewhere to sync to and nothing connected: whether
 * to keep a copy in the reader's own Google Drive or iCloud. It can be passed over, and the same
 * choice stays in the settings; a build with no provider never shows it.
 */
@Composable
fun SyncOfferDialog(state: UiState) {
    // Only over the library: a book or a notebook that is open is not interrupted by it.
    if (!state.b("sync.offer") || state.s("screen") != "library") return
    val drive = state.b("sync.available")
    val icloud = state.b("sync.icloud.available")
    if (!drive && !icloud) return
    Box(
        Modifier.fillMaxSize().background(Color(0x66000000)).testTag("sync-offer"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp).background(Paper).border(2.dp, Ink).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryText(stringResource(Res.string.catalog_sync_offer_title), size = 19, bold = true, serif = true)
            LibraryText(stringResource(Res.string.catalog_sync_intro), size = 14, color = Ink)
            LibraryText(stringResource(Res.string.catalog_sync_offer_help), size = 14, color = Ink)
            val choices = buildList {
                if (drive) add(Res.string.catalog_sync_offer_google to "sync:drive")
                if (icloud) add(Res.string.catalog_sync_offer_icloud to "sync:icloud")
                add(Res.string.catalog_sync_offer_later to "sync:later")
            }
            for ((label, action) in choices) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).border(2.dp, Ink).action(action).padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LibraryText(stringResource(label), size = 15, bold = true)
                }
            }
        }
    }
}
