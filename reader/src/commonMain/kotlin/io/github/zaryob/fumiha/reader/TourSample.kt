package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import io.github.zaryob.fumiha.data.MARK_STYLES
import io.github.zaryob.fumiha.data.SampleBook
import io.github.zaryob.fumiha.data.SampleMark
import io.github.zaryob.fumiha.data.sampleWords
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoTourTexts
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** What is written in the sample book beside the tour's own words. */
internal data class SampleTexts(
    val language: String, val noted: String, val note: String, val onlyNotebook: String, val notebook: String, val place: String,
)

@Composable
internal fun rememberSampleTexts(): SampleTexts = SampleTexts(
    language = stringResource(Res.string.tour_language),
    noted = stringResource(Res.string.sample_noted),
    note = stringResource(Res.string.sample_note),
    onlyNotebook = stringResource(Res.string.sample_notebook_only),
    notebook = stringResource(Res.string.sample_notebook),
    place = stringResource(Res.string.reader_epub_position) + " 1",
)

/** The sentence of a page of the tour that a long press takes: the one between two `|` marks. */
internal fun tourSentence(page: List<String>): String? = page.firstNotNullOfOrNull { it.split('|').getOrNull(1) }?.trim()

/**
 * The book the library keeps once the tour is over, with the [mark] the reader made in it on the
 * chapter [marked], or a highlight in the first one where they made none.
 */
internal fun sampleBook(texts: DemoTourTexts, words: SampleTexts, mark: SampleMark?, marked: Int): SampleBook? {
    val chapters = listOf(texts.pageOne, texts.pageTwo)
    fun find(sentence: String?, chapter: Int) = sentence?.let { sampleWords(it, chapter, chapters[chapter - 1].map { p -> p.replace("|", "") }) }
    val chapter = if (mark == null) 1 else marked.coerceIn(1, chapters.size)
    return SampleBook(
        language = words.language, title = texts.book, marked = find(tourSentence(chapters[chapter - 1]), chapter) ?: return null, mark = mark,
        noted = find(words.noted, 1) ?: return null, note = words.note, onlyNotebook = words.onlyNotebook, notebook = words.notebook, place = words.place,
    )
}

/** The file of the sample book in [language], as the app carries it. */
suspend fun sampleBookFile(language: String): ByteArray = Res.readBytes("files/sample/$language.epub")

/** The mark the reader made in the tour whose [state] this is, on the chapter [marked]; null when there is none. */
internal fun tourMark(state: UiState, marked: Int): SampleMark? {
    val kind = state.s("r.hl")
    if (kind.isEmpty() || marked < 1) return null
    return SampleMark(when (kind) {
        "line" -> "underline"
        in MARK_STYLES -> kind
        else -> "highlight"
    }, state.i("r.hlc"))
}
