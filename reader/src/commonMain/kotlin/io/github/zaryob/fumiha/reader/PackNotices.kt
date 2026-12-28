package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** How long a word about a language pack stays over the page. */
private const val PACK_NOTICE_MS = 10_000L

/**
 * On a phone, over the foot of the page: that a language pack goes on coming after its sheet was
 * closed, with the way to give it up, and that it is here, with the way to the translation that
 * waited for it. Both leave after a while; the second waits until the page is [free] to be seen.
 */
@Composable
internal fun PackNotices(state: UiState, phone: Boolean, free: Boolean, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val arrived = state.s("r.translate.arrived")
    // Only a phone says so; elsewhere the word is taken away, not to come up later on a folded screen.
    if (!phone) {
        if (arrived.isNotEmpty()) LaunchedEffect(Unit) { dispatch("set:r.translate.arrived:") }
        return
    }
    if (!free) return
    if (arrived.isNotEmpty()) {
        LaunchedEffect(arrived) {
            delay(PACK_NOTICE_MS)
            dispatch("set:r.translate.arrived:")
        }
        PhoneNotice(packsHere(languageCodesIn(arrived)), modifier, stringResource(Res.string.reader_pack_open) to { dispatch("translateOpen") })
        return
    }
    val coming = state.s("r.translate.coming")
    // The page beside the book says of itself what it waits for.
    if (coming.isEmpty() || state.s("r.split") == "translate") return
    var said by remember(coming) { mutableStateOf(false) }
    LaunchedEffect(coming) {
        delay(PACK_NOTICE_MS)
        said = true
    }
    val codes = languageCodesIn(coming)
    if (!said) PhoneNotice(
        if (state.b("r.translate.comingWifi")) stringResource(Res.string.reader_pack_wifi) else packsComing(codes),
        modifier, tr("Vazgeç") to { dispatch("translatePackStop:$coming") },
    )
}
