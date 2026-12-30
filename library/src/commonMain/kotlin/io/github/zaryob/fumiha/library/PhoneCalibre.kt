package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.outsideTap
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.library.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The library on the reader's own computer, on a phone: a page to say where it is, then its lists,
 * then its books. The system's back goes one page back, and closes it from the first.
 */
@Composable
internal fun PhoneCalibre(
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
    val pages = remember { CalibrePages() }
    LaunchedEffect(state.busy) { if (!state.busy) pages.rest() }
    val held = pages.with(state.feed, state.canGoBack)
    val feed = state.feed?.let { shownTogether(held) }
    // A list that grew under the reader's hand is left in one step, however many pages came.
    val back = {
        if (!state.busy) pages.leave()
        repeat(held.size.coerceAtLeast(1)) { onBack() }
    }
    val load = { url: String ->
        pages.ask(url)
        onLoad(url)
    }
    Dialog(
        onDismissRequest = if (feed == null) onClose else back,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        CompositionLocalProvider(LocalDispatch provides { action -> if (action == CLOSE) onClose() else if (action == BACK) back() }) {
            if (feed == null) PhoneCalibreServer(state, onAddressChange, onUsernameChange, onPasswordChange, onConnect)
            else PhoneCalibreFeed(state.copy(canGoBack = !pages.first), feed, onSearch, load, onDownload, back)
        }
    }
}

/**
 * The pages of one list of the catalogue that are shown as one, in the order they came. The app
 * holds one page at a time; the page asked for as the next of the last one goes under it here, and
 * any other begins a list of its own. The lists left for that one are kept for the way back.
 */
internal class CalibrePages {
    private class Open(val pages: List<CalibreUiFeed>, val first: Boolean)

    private val lists = mutableListOf<Open>()
    private var more = false
    private var back = false

    /** Whether the list shown is the one the library opened with. */
    val first: Boolean get() = lists.lastOrNull()?.first ?: true

    /** [url] is being asked for: it goes under the others only where it is what follows the last of them. */
    fun ask(url: String) {
        more = lists.lastOrNull()?.pages?.last()?.nextUrl == url
        back = false
    }

    /** The list before this one is being gone back to. */
    fun leave() {
        more = false
        back = true
    }

    /** Nothing is on its way any more, whether it came or not. */
    fun rest() { more = false }

    /** The pages to show now that the app holds [feed]; [canGoBack] says whether another was open before it. */
    fun with(feed: CalibreUiFeed?, canGoBack: Boolean): List<CalibreUiFeed> {
        val open = lists.lastOrNull()
        when {
            feed == null -> lists.clear()
            feed == open?.pages?.last() -> Unit
            more && open != null -> lists[lists.lastIndex] = Open(open.pages + feed, open.first)
            back && lists.getOrNull(lists.lastIndex - 1)?.pages?.last() == feed -> lists.removeAt(lists.lastIndex)
            else -> {
                if (back) lists.clear()
                lists += Open(listOf(feed), first = !canGoBack)
            }
        }
        if (feed != open?.pages?.last()) {
            more = false
            back = false
        }
        return lists.lastOrNull()?.pages.orEmpty()
    }
}

/** Several pages of one list as a single one: named as the first is, and going on where the last ends. */
internal fun shownTogether(pages: List<CalibreUiFeed>): CalibreUiFeed? {
    val first = pages.firstOrNull() ?: return null
    return if (pages.size == 1) first else first.copy(entries = pages.flatMap { it.entries }, nextUrl = pages.last().nextUrl)
}

private const val CLOSE = "calibre:close"
private const val BACK = "calibre:back"

@Composable
private fun PhoneCalibreServer(
    state: CalibreDialogState, onAddress: (String) -> Unit, onUsername: (String) -> Unit, onPassword: (String) -> Unit, onConnect: () -> Unit,
) = PhonePage(Modifier.imePadding().testTag("phone-calibre")) {
    PhoneCloseHead(stringResource(Res.string.phone_calibre_title), CLOSE)
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhoneLibText(stringResource(Res.string.phone_calibre_intro), 15, 22, FontWeight.Normal, Modifier.padding(bottom = 8.dp))
        val wrong = state.status == CalibreStatus.AUTH_ERROR
        PhoneCalibreField(state.address, onAddress, stringResource(Res.string.calibre_address), !state.busy, KeyboardType.Uri, hint = "http://192.168.1.5:8080")
        if (!wrong) calibreTrouble(state, stringResource(Res.string.phone_calibre_unreachable))?.let { PhoneCalibreTrouble(it) }
        PhoneCalibreField(state.username, onUsername, stringResource(Res.string.phone_calibre_username), !state.busy)
        PhoneCalibreField(state.password, onPassword, stringResource(Res.string.phone_calibre_password), !state.busy, KeyboardType.Password, last = true, onDone = onConnect)
        if (wrong) PhoneCalibreTrouble(stringResource(Res.string.phone_calibre_auth))
    }
    PhoneFoot {
        PhoneButton(
            stringResource(if (state.busy) Res.string.phone_calibre_connecting else Res.string.phone_calibre_connect), "",
            Modifier.weight(1f).testTag("calibre-connect"), filled = true, disabled = state.busy, onClick = onConnect,
        )
    }
}

/** What went wrong, in words; null where nothing did. [unreachable] is said when the server does not answer. */
@Composable
private fun calibreTrouble(state: CalibreDialogState, unreachable: String): String? = when {
    state.busy -> null
    state.status == CalibreStatus.INVALID_ADDRESS -> stringResource(Res.string.calibre_invalid_address)
    state.status == CalibreStatus.AUTH_ERROR -> stringResource(Res.string.phone_calibre_auth)
    state.status == CalibreStatus.CONNECTION_ERROR -> unreachable
    else -> state.detailMessage.takeIf { it.isNotBlank() }
}

@Composable
private fun PhoneCalibreTrouble(text: String, modifier: Modifier = Modifier) =
    PhoneLibText(text, 14, 19, FontWeight.Bold, modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("calibre-trouble"))

/** A box to type in on the grey plane, with a line in the book's colour under it while it is typed in. */
@Composable
private fun PhoneCalibreField(
    value: String, onChange: (String) -> Unit, label: String, enabled: Boolean, kind: KeyboardType = KeyboardType.Text,
    /** What stands in the empty box, where it is not the [label] itself. */
    hint: String = label, last: Boolean = false, onDone: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val line = Accent
    val clear = tr("Temizle")
    var typing by remember { mutableStateOf(false) }
    BasicTextField(
        value, onChange,
        Modifier.fillMaxWidth().height(52.dp).onFocusChanged { typing = it.isFocused }.background(PaperTint)
            .drawBehind { if (typing) drawRect(line, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx())) }
            .semantics { contentDescription = label },
        enabled = enabled,
        textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont),
        cursorBrush = SolidColor(Ink),
        singleLine = true,
        visualTransformation = if (kind == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = kind, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); onDone() }),
        decorationBox = { inner ->
            MirroredRow(Modifier.fillMaxSize().padding(start = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) PhoneLibText(hint, 17, 24, FontWeight.Normal, color = InkSecondary, maxLines = 1)
                    inner()
                }
                if (value.isNotEmpty() && enabled) Box(
                    Modifier.size(44.dp, 52.dp).semantics { contentDescription = clear }
                        .clickable(interactionSource = null, indication = pressTone(), role = Role.Button) { onChange("") },
                    contentAlignment = Alignment.Center,
                ) { Icon("close", Modifier.size(18.dp), Ink) }
            }
        },
    )
}

/** One list of the catalogue: ways into other lists, and books with a word that brings each one here. */
@Composable
private fun PhoneCalibreFeed(
    state: CalibreDialogState, feed: CalibreUiFeed, onSearch: (String) -> Unit, onLoad: (String) -> Unit,
    onDownload: (CalibreUiEntry, CalibreUiDownload) -> Unit, onBack: () -> Unit,
) {
    var search by remember(feed.url) { mutableStateOf("") }
    // The file asked for last, and those that have come since this list was opened.
    var asked by remember(feed.url) { mutableStateOf("") }
    var added by remember(feed.url) { mutableStateOf(emptySet<String>()) }
    var choosing by remember(feed.url) { mutableStateOf<CalibreUiEntry?>(null) }
    LaunchedEffect(state.status, state.busy) {
        if (state.busy || asked.isEmpty()) return@LaunchedEffect
        if (state.status == CalibreStatus.ADDED) added = added + asked
        asked = ""
    }
    fun take(entry: CalibreUiEntry, item: CalibreUiDownload) {
        choosing = null
        asked = item.url
        onDownload(entry, item)
    }
    val first = !state.canGoBack
    Box(Modifier.fillMaxSize()) {
        PhonePage(Modifier.imePadding().testTag("phone-calibre-feed")) {
            PhoneBackHead(feed.title.ifBlank { stringResource(Res.string.phone_calibre_title) }, BACK, heavy = true)
            // The whole library is searched, so the box stands on its first page.
            if (first && feed.searchTemplate != null) PhoneField(
                search, { search = it }, stringResource(Res.string.phone_calibre_search),
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), onDone = { if (search.isNotBlank() && !state.busy) onSearch(search) },
            )
            if (feed.entries.isEmpty()) PhoneSaying(stringResource(Res.string.phone_calibre_empty), "", Modifier.weight(1f).fillMaxWidth())
            else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (first && feed.searchTemplate != null) item { Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline)) }
                itemsIndexed(feed.entries) { _, entry ->
                    val list = entry.catalogUrl
                    if (list != null) PhoneLibRow(entry.title, "", note = entry.author, height = 58.dp, onClick = { if (!state.busy) onLoad(list) })
                    else PhoneCalibreBook(
                        entry, busy = state.busy, coming = state.busy && entry.downloads.any { it.url == asked }, here = entry.downloads.any { it.url in added },
                    ) { entry.downloads.singleOrNull()?.let { take(entry, it) } ?: run { choosing = entry } }
                }
                feed.previousUrl?.let { url ->
                    item { PhoneLibRow(stringResource(Res.string.phone_calibre_more_before), "", height = 58.dp, leads = false, onClick = { if (!state.busy) onLoad(url) }) }
                }
                feed.nextUrl?.let { url ->
                    item { PhoneLibRow(stringResource(Res.string.phone_calibre_more_next), "", height = 58.dp, leads = false, last = true, onClick = { if (!state.busy) onLoad(url) }) }
                }
            }
            val trouble = calibreTrouble(state, stringResource(Res.string.phone_calibre_download_failed))
                ?: if (state.busy && asked.isEmpty()) stringResource(Res.string.phone_calibre_connecting) else null
            if (trouble != null || first) Column(Modifier.fillMaxWidth().risenEdge().background(Paper).clearOfHomeBar()) {
                if (trouble != null) PhoneCalibreTrouble(trouble, Modifier.padding(start = 20.dp, top = 14.dp, end = 20.dp, bottom = if (first) 2.dp else 16.dp))
                if (first) PhoneButtonRow { PhoneButton(stringResource(Res.string.phone_calibre_change), "", Modifier.weight(1f), disabled = state.busy, onClick = onBack) }
            }
        }
        FootSheet(choosing) { entry ->
            Box(Modifier.fillMaxSize().outsideTap { choosing = null }, contentAlignment = Alignment.BottomCenter) {
                Column(Modifier.risesFromFoot().fillMaxWidth().risenEdge().background(Paper).consumeBackgroundTaps().clearOfHomeBar().padding(bottom = 8.dp).testTag("calibre-formats")) {
                    Column(Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PhoneLibText(stringResource(Res.string.phone_calibre_choose_format), 20, 25, FontWeight.ExtraBold)
                        PhoneLibText(entry.title, 15, 21, FontWeight.Normal, maxLines = 2)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
                    entry.downloads.forEachIndexed { index, item ->
                        PhoneLibRow(item.format.label, "", height = 58.dp, leads = false, last = index == entry.downloads.lastIndex, onClick = { take(entry, item) })
                    }
                }
            }
        }
    }
}

/** A book of the catalogue: its name, who wrote it and in which formats it is there, and the word that brings it. */
@Composable
private fun PhoneCalibreBook(entry: CalibreUiEntry, busy: Boolean, coming: Boolean, here: Boolean, onTake: () -> Unit) = MirroredRow(
    Modifier.fillMaxWidth().heightIn(min = 74.dp).bottomRule(1.dp, Hairline).padding(end = 8.dp),
) {
    Column(Modifier.weight(1f).padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PhoneLibText(entry.title, 16, 21, FontWeight.ExtraBold, maxLines = 2, spacing = -0.2)
        PhoneLibText(listOf(entry.author, entry.downloads.joinToString(", ") { it.format.label }).filter { it.isNotBlank() }.joinToString(" · "),
            13, 18, FontWeight.Normal, maxLines = 3)
    }
    val word = stringResource(if (coming) Res.string.phone_calibre_downloading else if (here) Res.string.phone_calibre_added else Res.string.phone_calibre_download)
    Box(
        Modifier.heightIn(min = 48.dp).semantics { contentDescription = "${entry.title}, $word" }
            .clickable(interactionSource = null, indication = pressTone(), enabled = !busy && !here, role = Role.Button, onClick = onTake)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { PhoneLibText(word, 15, 18, FontWeight.Bold, color = if (coming || here) InkSecondary else Ink, maxLines = 1) }
}

/** A book folder that has to be shown to Android once more; one Android lets nobody choose is [blocked]. */
data class PhoneFolderAgain(val uri: String, val name: String, val blocked: Boolean = false)

/**
 * The folders that have to be chosen again, on a phone. Those chosen since the page was opened stay
 * in the list with a tick, so the reader sees how many are left. A folder that cannot be chosen
 * says so, and offers [onPick], which chooses its books one by one.
 */
@Composable
fun PhoneFoldersAgain(waiting: List<PhoneFolderAgain>, onChoose: (uri: String) -> Unit, onClose: () -> Unit, onPick: () -> Unit = {}) {
    var seen by remember { mutableStateOf(emptyList<PhoneFolderAgain>()) }
    val all = seen + waiting.filter { it !in seen }
    LaunchedEffect(waiting) { seen = all }
    if (all.isEmpty()) return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        CompositionLocalProvider(LocalDispatch provides { action -> if (action == CLOSE) onClose() }) {
            PhonePage(Modifier.testTag("phone-folders-again")) {
                MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhoneLibText(stringResource(Res.string.phone_calibre_folders_title), 18.5, 30, FontWeight.Black, Modifier.weight(1f), maxLines = 1, spacing = -0.4)
                    PhoneLibIconButton("close", tr("Kapat"), CLOSE)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    item {
                        PhoneLibText(stringResource(Res.string.phone_calibre_folders_body), 15, 22, FontWeight.Normal,
                            Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 19.dp))
                    }
                    itemsIndexed(all, key = { _, it -> it.uri }) { _, folder ->
                        if (folder !in waiting) PhoneLibRow(folder.name, "", icon = "folder", note = stringResource(Res.string.phone_calibre_folders_chosen), height = 58.dp, chosen = true, onClick = {})
                        else if (folder.blocked) PhoneFolderToChoose(
                            folder.name, stringResource(Res.string.phone_lib_first_downloads), stringResource(Res.string.phone_lib_pick_book), onPick,
                        )
                        else PhoneFolderToChoose(folder.name, "", stringResource(Res.string.phone_calibre_folders_choose)) { onChoose(folder.uri) }
                    }
                }
                PhoneFoot {
                    // Once every folder is chosen there is nothing left to put off.
                    if (waiting.isNotEmpty()) PhoneButton(stringResource(Res.string.phone_calibre_folders_later), CLOSE, Modifier.weight(1f))
                    // A folder that cannot be chosen is not waited for.
                    PhoneButton(stringResource(Res.string.phone_calibre_folders_done), CLOSE, Modifier.weight(1f), filled = true,
                        disabled = all.size == waiting.size && waiting.any { !it.blocked })
                }
            }
        }
    }
}

/** A folder still to be seen to: its [name], a [note] where there is something to say of it, and the [word] for what a touch does. */
@Composable
private fun PhoneFolderToChoose(name: String, note: String, word: String, onChoose: () -> Unit) = MirroredRow(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).bottomRule(1.dp, Hairline)
        .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = onChoose).padding(start = 20.dp, end = 20.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Icon("folder", Modifier.size(23.dp), Ink)
    Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PhoneLibText(name, 16, 21, FontWeight.SemiBold, maxLines = 2)
        if (note.isNotEmpty()) PhoneLibText(note, 13, 18, FontWeight.Normal)
    }
    PhoneLibText(word, 15, 18, FontWeight.Bold, maxLines = 1)
}
