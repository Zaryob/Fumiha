package io.github.zaryob.fumiha.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.data.QrCode
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.touchSize
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.veil
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.raisedBox
import org.jetbrains.compose.resources.stringResource

/**
 * While a book is being offered to a nearby device: the code for the other device's camera, the
 * book's title, and how many have taken it. The link and the count come from the platform's sender.
 */
@Composable
fun NearbyShareDialog(state: UiState) {
    val link = state.s("share.link")
    if (link.isEmpty()) return
    val qr = remember(link) { QrCode.encode(link) } ?: return
    if (phonePages()) return PhoneNearbyShare(state, qr)
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    // On a phone on its side the code and its words are taller than the screen: they scroll there,
    // so "Bitti" can be reached.
    val scrolls = if (LocalWindowLayout.current.isShortWindow) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Box(
        // A touch beside the window ends the offer, as "Bitti" does, and never reaches the books.
        Modifier.fillMaxSize().veil().outsideTap { dispatch("share:stop") }.testTag("nearby-share"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 380.dp).padding(24.dp).raisedBox(2.dp).consumeBackgroundTaps().padding(20.dp).then(scrolls),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryText(stringResource(Res.string.nearby_title), size = 19, bold = true, serif = true)
            LibraryText(state.s("share.title"), size = 15, color = Ink, maxLines = 2)
            Canvas(Modifier.size(240.dp).background(Color.White).padding(12.dp)) {
                val cell = size.minDimension / qr.size
                for (y in 0 until qr.size) for (x in 0 until qr.size) {
                    if (qr.dark(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                }
            }
            LibraryText(
                stringResource(if (state.b("share.hotspot")) Res.string.nearby_help_hotspot else Res.string.nearby_help),
                size = 14, color = Ink,
            )
            val sent = state.i("share.sent")
            if (sent > 0) LibraryText(stringResource(Res.string.nearby_sent, sent), size = 14, bold = true)
            Box(
                Modifier.heightIn(min = touchSize(44.dp)).answerFrame().action("share:stop").padding(horizontal = 22.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                LibraryText(stringResource(Res.string.nearby_done), size = 15, bold = true)
            }
        }
    }
}

/**
 * Before a book is taken from a nearby device: a link can be opened by any page or app, so the
 * reader says where the book would come from and takes it only when told to. The sender's own
 * name for itself is said when it came with the code; an address says nothing of whose it is.
 */
@Composable
fun NearbyReceiveDialog(state: UiState) {
    val host = state.s("receive.host")
    val device = state.s("receive.device")
    if (phonePages()) return FootSheet(host.ifEmpty { null }) { PhoneNearbyReceive(host, device) }
    if (host.isEmpty()) return
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    Box(
        // A touch beside the question refuses the book: nothing is taken without being told to.
        Modifier.fillMaxSize().veil().outsideTap { dispatch("share:refuse") }.testTag("nearby-receive"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 380.dp).padding(24.dp).raisedBox(2.dp).consumeBackgroundTaps().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryText(stringResource(Res.string.nearby_take_title), size = 19, bold = true, serif = true)
            val text = if (device.isEmpty()) Res.string.nearby_take_help else Res.string.nearby_take_help_named
            LibraryText(stringResource(text, device.ifEmpty { host }), size = 14, color = Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((label, action) in listOf(Res.string.nearby_refuse to "share:refuse", Res.string.nearby_take to "share:take")) {
                    Box(
                        Modifier.heightIn(min = touchSize(44.dp)).answerFrame().action(action).padding(horizontal = 22.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LibraryText(stringResource(label), size = 15, bold = true)
                    }
                }
            }
        }
    }
}
