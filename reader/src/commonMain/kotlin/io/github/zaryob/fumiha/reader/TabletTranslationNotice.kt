package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.BooksAndLensPicture
import io.github.zaryob.fumiha.core.ui.BubblesPicture
import io.github.zaryob.fumiha.core.ui.CloudPicture
import io.github.zaryob.fumiha.core.ui.EmptyState
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.otherTarget
import io.github.zaryob.fumiha.state.packStates
import org.jetbrains.compose.resources.stringResource

/** What the translation beside a tablet's book has to say in the place of the text. */
internal enum class TranslationNotice(val picture: NoticePicture) {
    /** The book is already in the language it is to be translated into. */
    SAME_LANGUAGE(NoticePicture.BUBBLES),
    /** The book's language is not one the translator knows. */
    UNSUPPORTED(NoticePicture.BUBBLES),
    PACK_NEEDED(NoticePicture.BUBBLES),
    PACK_COMING(NoticePicture.BUBBLES),
    PACK_SLOW(NoticePicture.BUBBLES),
    PACK_WAITS_WIFI(NoticePicture.BUBBLES),
    TRANSLATING(NoticePicture.BUBBLES),
    /** The page has no words. */
    EMPTY(NoticePicture.BOOKS),
    OFFLINE(NoticePicture.CLOUD),
    PACK_FAILED(NoticePicture.CLOUD),
    FAILED(NoticePicture.CLOUD),
}

internal enum class NoticePicture { BUBBLES, BOOKS, CLOUD }

/**
 * What is said for the translator's [status]; null while the translation itself is shown. [slow] is
 * a pack that has been coming for long, and [packAsked] that a failure followed a pack's download.
 */
internal fun translationNotice(status: String, unsupported: Boolean, hasText: Boolean, slow: Boolean, packAsked: Boolean): TranslationNotice? = when {
    unsupported -> TranslationNotice.UNSUPPORTED
    status == "same_lang" -> TranslationNotice.SAME_LANGUAGE
    status == "need_model" -> TranslationNotice.PACK_NEEDED
    status == "downloading" -> if (slow) TranslationNotice.PACK_SLOW else TranslationNotice.PACK_COMING
    status == "waiting_wifi" -> TranslationNotice.PACK_WAITS_WIFI
    status == "offline" -> TranslationNotice.OFFLINE
    status == "translating" && !hasText -> TranslationNotice.TRANSLATING
    status == "empty" -> TranslationNotice.EMPTY
    status == "error" -> if (packAsked) TranslationNotice.PACK_FAILED else TranslationNotice.FAILED
    else -> null
}

private const val CHOOSE_LANGUAGE = "chooseTranslationLanguage"
private const val WAIT_ON = "waitForPack"

/** Says [notice] in the middle of the page beside the book, with the ways on from it. */
@Composable
internal fun TabletTranslationNotice(
    state: UiState, notice: TranslationNotice, watch: PackWatch, src: String, dst: String, modifier: Modifier, onChooseLanguage: () -> Unit,
) {
    val dispatch = LocalDispatch.current
    val ink = state.pageInkColor()
    val paper = state.pagePaper()
    val missing = watch.missing.ifEmpty { listOf(dst) }
    val megabytes = missing.size * PACK_MEGABYTES
    val other = otherTarget(src, dst, state.packStates())
    val heading = when (notice) {
        TranslationNotice.SAME_LANGUAGE -> stringResource(Res.string.reader_side_same_lang_title, languageName(src))
        TranslationNotice.UNSUPPORTED -> stringResource(Res.string.reader_side_unsupported_title, languageName(state.s("r.translate.unsupportedLang")))
        TranslationNotice.PACK_NEEDED -> stringResource(Res.string.reader_side_pack_title, missing.map { languageName(it) }.joinToString(" + "))
        TranslationNotice.PACK_COMING -> packsComing(watch.missing)
        TranslationNotice.PACK_SLOW -> stringResource(Res.string.reader_pack_slow)
        TranslationNotice.PACK_WAITS_WIFI -> stringResource(Res.string.reader_pack_wifi)
        TranslationNotice.TRANSLATING -> stringResource(Res.string.reader_translate_working)
        TranslationNotice.EMPTY -> stringResource(Res.string.reader_side_empty_title)
        TranslationNotice.OFFLINE -> stringResource(Res.string.reader_pack_offline)
        TranslationNotice.PACK_FAILED -> stringResource(Res.string.reader_pack_failed)
        TranslationNotice.FAILED -> stringResource(Res.string.reader_side_failed_title)
    }
    val line = when (notice) {
        TranslationNotice.SAME_LANGUAGE -> stringResource(Res.string.reader_side_same_lang_body, languageName(src))
        TranslationNotice.UNSUPPORTED -> stringResource(Res.string.reader_side_unsupported_body)
        TranslationNotice.PACK_NEEDED -> stringResource(Res.string.reader_side_pack_body)
        TranslationNotice.PACK_COMING -> if (watch.missing.isEmpty()) stringResource(Res.string.reader_pack_coming_page_any)
            else stringResource(Res.string.reader_pack_coming_page, megabytes)
        TranslationNotice.PACK_SLOW -> stringResource(Res.string.reader_pack_slow_body)
        TranslationNotice.PACK_WAITS_WIFI -> stringResource(Res.string.reader_pack_wifi_body, megabytes)
        TranslationNotice.TRANSLATING -> ""
        TranslationNotice.EMPTY -> stringResource(Res.string.reader_side_empty_body)
        TranslationNotice.OFFLINE -> if (other == null) stringResource(Res.string.reader_pack_offline_body)
            else stringResource(Res.string.reader_pack_offline_other_tablet, languageName(other))
        TranslationNotice.PACK_FAILED -> stringResource(Res.string.reader_pack_failed_body)
        TranslationNotice.FAILED -> state.s("r.translate.error").ifBlank { stringResource(Res.string.reader_side_failed_body) }
    }
    // Only the ways that end on this page are answered here; every other goes where the page's actions go.
    val answer: (String) -> Unit = { action ->
        when (action) {
            CHOOSE_LANGUAGE -> onChooseLanguage()
            WAIT_ON -> watch.waitOn()
            "translateDownload:wifi", "translateDownload:any" -> dispatch("translateDownload:${watch.ask(wifi = action.endsWith("wifi"))}")
            else -> dispatch(action)
        }
    }
    @Composable fun way(label: String, action: String, main: Boolean = false) =
        T(label, action, horizontalPadding = 16.dp, fontSize = 16, primary = main, inkOnTablet = main)
    val buttons: (@Composable () -> Unit)? = when (notice) {
        TranslationNotice.SAME_LANGUAGE -> ({ way(stringResource(Res.string.reader_side_choose_target), CHOOSE_LANGUAGE) })
        TranslationNotice.UNSUPPORTED -> ({ way(stringResource(Res.string.reader_side_choose_language), CHOOSE_LANGUAGE) })
        TranslationNotice.PACK_NEEDED -> ({
            way(stringResource(Res.string.reader_translate_download_wifi), "translateDownload:wifi", main = true)
            way(stringResource(Res.string.reader_side_pack_mobile), "translateDownload:any")
        })
        TranslationNotice.PACK_COMING -> ({ way(tr("Vazgeç"), "translatePackStop:") })
        TranslationNotice.PACK_SLOW -> ({
            way(stringResource(Res.string.reader_pack_wait_on), WAIT_ON, main = true)
            way(tr("Vazgeç"), "translatePackStop:")
        })
        TranslationNotice.PACK_WAITS_WIFI -> ({
            way(stringResource(Res.string.reader_side_pack_mobile), "translateDownload:any")
            way(tr("Vazgeç"), "translatePackStop:")
        })
        TranslationNotice.OFFLINE -> ({
            way(stringResource(Res.string.tools_translate_retry), "translatePage")
            if (other != null) way(translateInto(other), "translateLang:dst:$other")
        })
        TranslationNotice.PACK_FAILED, TranslationNotice.FAILED -> ({ way(stringResource(Res.string.tools_translate_retry), "translatePage") })
        TranslationNotice.TRANSLATING, TranslationNotice.EMPTY -> null
    }
    CompositionLocalProvider(LocalDispatch provides answer) {
        EmptyState(
            // A heading ends without a stop, also where the same words are a sentence elsewhere.
            heading.trimEnd('.', '。', '…'),
            modifier.testTag("side-translate-notice"),
            line = line,
            ink = ink,
            // On the app's own paper the line is as grey as every other; on another ground it is that page's ink, thinned.
            lineColour = if (state.readingBackground() in listOf("night", "sepia")) ink.copy(alpha = .8f) else InkSecondary,
            picture = {
                when (notice.picture) {
                    NoticePicture.BUBBLES -> BubblesPicture(ink, paper)
                    NoticePicture.BOOKS -> BooksAndLensPicture(ink, paper)
                    NoticePicture.CLOUD -> CloudPicture(ink, paper)
                }
            },
            buttons = buttons,
        )
    }
}
