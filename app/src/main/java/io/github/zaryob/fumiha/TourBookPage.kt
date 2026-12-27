package io.github.zaryob.fumiha

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.reader.TourPage

/**
 * The tour's sample page, set by the same page the reader uses for a book of flowing text: one
 * chapter, its heading first, laid out and broken into pages with the reader's own settings. The
 * tour shows the first page of each chapter. Nothing here is saved or remembered.
 */
@Composable
internal fun TourBookPage(page: TourPage, modifier: Modifier) {
    val document = remember(page.key, page.chapter, page.paragraphs) {
        PagedTextDocument(
            format = BookFormat.FB2,
            blocks = listOf(TextBlock(page.chapter, isHeading = true)) + page.paragraphs.map { TextBlock(it) },
        )
    }
    val state = remember(page.state) { page.state.update("r.page" to 1) }
    val marks = remember(page.marked, page.markStyle, page.markColor, page.selected, page.heldInBlue) {
        listOfNotNull(
            page.marked?.let { sentence ->
                ReaderAnnotation(
                    id = "tour-mark",
                    target = TextTarget(page = 1, text = sentence),
                    note = "",
                    underline = page.markStyle == "line",
                    colorIndex = page.markColor,
                    style = when (page.markStyle) {
                        "line" -> "underline"
                        "strike", "wavy" -> page.markStyle
                        else -> "highlight"
                    },
                )
            },
            page.selected?.takeIf { page.heldInBlue }?.let { words ->
                ReaderAnnotation(id = "tour-held", target = TextTarget(page = 1, text = words), note = "", underline = false, colorIndex = 1)
            },
        )
    }
    // A sentence read aloud is underlined as it is in every book; a held one is washed as a place
    // just found is.
    val focus = (page.spoken ?: page.selected.takeUnless { page.heldInBlue })?.let { TextTarget(page = 1, text = it) }
    val handle = remember(document) { PagedTextRenderHandle() }
    PagedTextPage(
        document = document,
        state = state,
        marks = marks,
        focus = focus,
        renderHandle = handle,
        onMetrics = { _, _ -> },
        onPageDisplayed = { _, _, _ -> },
        modifier = modifier,
        exactLines = true,
    )
}
