package io.github.zaryob.fumiha.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.zaryob.fumiha.core.ui.FootSheet
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.data.QrCode
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** A question at the foot of the library. A touch beside it answers with [away] and never reaches the books. */
@Composable
private fun PhoneAsked(tag: String, away: String, title: String, text: String, answers: @Composable RowScope.() -> Unit) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    Box(Modifier.fillMaxSize().outsideTap { dispatch(away) }.testTag(tag), contentAlignment = Alignment.BottomCenter) {
        PhoneQuestion(title, text, Modifier.risesFromFoot().consumeBackgroundTaps(), answers)
    }
}

/**
 * A question at the foot of a phone's screen while it is [open], for a part of the app that has no page
 * of the library under it. A touch beside it answers [onNo].
 */
@Composable
fun PhoneFootQuestion(open: Boolean, tag: String, title: String, text: String, no: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) =
    FootSheet(open) {
        CompositionLocalProvider(LocalDispatch provides { answer -> if (answer == "yes") onYes() else onNo() }) {
            PhoneAsked(tag, "no", title, text) {
                PhoneBigButton(no, "no", Modifier.weight(1f), plain = true)
                PhoneBigButton(yes, "yes", Modifier.weight(1f))
            }
        }
    }

/** Whether the reader's place and notes are to be kept in their own Google Drive or iCloud. */
@Composable
internal fun PhoneSyncOffer(drive: Boolean, icloud: Boolean) = PhoneAsked(
    "sync-offer", "sync:later", stringResource(Res.string.phone_offer_title),
    stringResource(if (drive && icloud) Res.string.phone_offer_both else if (icloud) Res.string.phone_offer_icloud else Res.string.phone_offer_drive),
) {
    PhoneBigButton(stringResource(Res.string.catalog_sync_offer_later), "sync:later", Modifier.weight(1f), plain = true)
    // With two places to choose from each button carries its place's name.
    if (icloud) PhoneBigButton(if (drive) "iCloud" else stringResource(Res.string.catalog_sync_connect), "sync:icloud", Modifier.weight(1f))
    if (drive) PhoneBigButton(if (icloud) "Google Drive" else stringResource(Res.string.catalog_sync_connect), "sync:drive", Modifier.weight(1f))
}

/** Whether a book offered by the device at [host], which calls itself [device] when it said so, is taken. */
@Composable
internal fun PhoneNearbyReceive(host: String, device: String) = PhoneAsked(
    "nearby-receive", "share:refuse", stringResource(Res.string.nearby_take_title),
    stringResource(
        if (device.isEmpty()) Res.string.phone_nearby_take_help else Res.string.phone_nearby_take_help_named,
        device.ifEmpty { host },
    ),
) {
    PhoneBigButton(stringResource(Res.string.nearby_refuse), "share:refuse", Modifier.weight(1f), plain = true)
    PhoneBigButton(stringResource(Res.string.nearby_take), "share:take", Modifier.weight(1f))
}

/** The page a book is offered on: its name, the code for the other device's camera, and how many have taken it. */
@Composable
internal fun PhoneNearbyShare(state: UiState, qr: QrCode) = Column(Modifier.fillMaxSize().background(Paper).consumeBackgroundTaps().testTag("nearby-share")) {
    PhoneHead(stringResource(Res.string.nearby_title), back = null) { PhoneIconButton("close", tr("Kapat"), "share:stop") }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PhoneText(state.s("share.title"), 20f, 26f, weight = FontWeight.ExtraBold, align = TextAlign.Center, maxLines = 3)
        Canvas(Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f).background(Color.White).padding(15.dp)) {
            val cell = size.minDimension / qr.size
            for (y in 0 until qr.size) for (x in 0 until qr.size) {
                if (qr.dark(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
        PhoneText(stringResource(if (state.b("share.hotspot")) Res.string.nearby_help_hotspot else Res.string.phone_nearby_help), 15f, 22f, align = TextAlign.Center)
        val sent = state.i("share.sent")
        if (sent > 0) PhoneText(stringResource(Res.string.nearby_sent, sent), 16f, 18f, weight = FontWeight.Bold)
    }
    Box(Modifier.fillMaxWidth().risenEdge(1.dp).background(Paper).clearOfHomeBar().padding(start = PhoneSide, end = PhoneSide, top = 12.dp, bottom = 16.dp)) {
        PhoneBigButton(stringResource(Res.string.nearby_done), "share:stop", Modifier.fillMaxWidth())
    }
}
