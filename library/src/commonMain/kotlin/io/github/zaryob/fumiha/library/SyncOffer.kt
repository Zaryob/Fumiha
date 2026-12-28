package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.veil
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.outsideTap
import org.jetbrains.compose.resources.stringResource

/** The places the sync question offers, fixed when it is put so its buttons never move. */
data class SyncChoices(val drive: Boolean, val icloud: Boolean)

/**
 * Whether the sync question is put in this run of the app. It comes with the first frame of a
 * library that has a book in it: there is nothing to keep in step before that, and a card that
 * turned up later could land under a finger already on its way to something else. A run that opens
 * on something other than the library, or in which the person has done anything before that frame,
 * leaves the question for the next launch. Once answered or put away it stays away for the rest of
 * the run, whatever the platform reports later.
 */
class SyncOfferGate {
    private var choices: SyncChoices? = null
    private var decided = false
    // The library has been drawn, and whether it had a book in it then.
    private var seenLibrary = false
    private var seenBooks = false
    // Read by the Back key as well as by the card, so both hear of it when it is put.
    private var asking by mutableStateOf<SyncChoices?>(null)
    private var settled by mutableStateOf(false)

    /**
     * Told by the platform before the first frame: where this device could keep a copy when
     * nothing is connected and the question was never answered. Too late once the library is up.
     */
    fun canOffer(drive: Boolean, icloud: Boolean) {
        if (decided) return
        choices = if (drive || icloud) SyncChoices(drive, icloud) else null
    }

    /** The library is being drawn, with books of the reader's own in it or, as [withBooks] says, without; the first such drawing decides the run. */
    fun libraryShown(withBooks: Boolean): SyncChoices? {
        seenLibrary = true
        if (withBooks) seenBooks = true
        if (!decided && withBooks) {
            decided = true
            asking = choices
        }
        return showing
    }

    /** The person did something: if the question was not put yet, it waits for the next launch. */
    fun touched() {
        // A library with no book in it has nothing to offer yet: adding that first book is a touch
        // too, and must not take the question away before it was ever put.
        if (seenLibrary && !seenBooks) return
        decided = true
    }

    /** Answered or put away: gone for the rest of the run. */
    fun settle() {
        decided = true
        settled = true
    }

    /** What the card shows now, or null when there is no card. */
    val showing: SyncChoices? get() = if (settled) null else asking
}

/**
 * Asked once, the first time the app opens with somewhere to sync to and nothing connected: whether
 * to keep a copy in the reader's own Google Drive or iCloud. It can be passed over, and the same
 * choice stays in the settings; a build with no provider never shows it.
 */
@Composable
fun SyncOfferDialog(state: UiState, gate: SyncOfferGate) {
    // Only over the library, and only once it has a book in it: a book or a notebook that is open
    // is not interrupted by it.
    val offered = if (state.s("screen") == "library") gate.libraryShown(withBooks = state.hasOwnBooks) else null
    if (phonePages()) return FootSheet(offered) { (drive, icloud) -> PhoneSyncOffer(drive, icloud) }
    val (drive, icloud) = offered ?: return
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    // On a phone on its side the choices are taller than the screen: they scroll there.
    val scrolls = if (LocalWindowLayout.current.isShortWindow) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Box(
        // A touch beside the question passes it over, as "later" does, and never reaches the books.
        Modifier.fillMaxSize().veil().outsideTap { dispatch("sync:later") }.testTag("sync-offer"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp).raisedBox(2.dp).consumeBackgroundTaps().padding(20.dp).then(scrolls),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryText(stringResource(Res.string.catalog_sync_offer_title), size = 19, bold = true, serif = true)
            LibraryText(stringResource(syncIntro(drive, icloud)), size = 14, color = Ink)
            LibraryText(stringResource(Res.string.catalog_sync_offer_help), size = 14, color = Ink)
            val choices = buildList {
                if (drive) add(Res.string.catalog_sync_offer_google to "sync:drive")
                if (icloud) add(Res.string.catalog_sync_offer_icloud to "sync:icloud")
                add(Res.string.catalog_sync_offer_later to "sync:later")
            }
            for ((label, action) in choices) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).plane(2.dp).action(action).padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LibraryText(stringResource(label), size = 15, bold = true)
                }
            }
        }
    }
}

/** Asked once, with the first folder added: whether books put in it later come by themselves. */
@Composable
internal fun FolderScanOffer(state: UiState) {
    if (!state.b("folders.askScan")) return
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    // A touch beside the question is its "no": the folder is not watched unless that is asked for.
    Box(
        Modifier.fillMaxSize().veil().outsideTap { dispatch("set:folders.askScan:false") }.testTag("folder-scan-offer"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(24.dp).raisedBox(2.dp).consumeBackgroundTaps().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibraryText(stringResource(Res.string.catalog_folder_scan_title), size = 19, bold = true, serif = true)
            LibraryText(stringResource(Res.string.catalog_folder_scan_help), size = 14, color = Ink)
            for (yes in listOf(true, false)) Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).plane(2.dp).clickable(role = Role.Button) {
                    if (yes) dispatch("set:opt.autoScan:true")
                    dispatch("set:folders.askScan:false")
                }.padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                LibraryText(stringResource(if (yes) Res.string.catalog_folder_scan_yes else Res.string.catalog_folder_scan_no), size = 15, bold = true)
            }
        }
    }
}

/** The opening words of sync, naming only the providers this device can use. */
internal fun syncIntro(drive: Boolean, icloud: Boolean) = when {
    drive && icloud -> Res.string.catalog_sync_intro
    icloud -> Res.string.catalog_sync_intro_icloud
    else -> Res.string.catalog_sync_intro_drive
}
