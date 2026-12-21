package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.notebook.appendEntryToPages as notebookAppendEntryToPages
import io.github.zaryob.fumiha.notebook.at as notebookAt
import io.github.zaryob.fumiha.notebook.decodeScrapPage as notebookDecodeScrapPage
import io.github.zaryob.fumiha.notebook.decodeScrapPages as notebookDecodeScrapPages
import io.github.zaryob.fumiha.notebook.encode as notebookEncode
import io.github.zaryob.fumiha.notebook.encodeNonEmptyPages as notebookEncodeNonEmptyPages
import io.github.zaryob.fumiha.notebook.erased as notebookErased
import io.github.zaryob.fumiha.notebook.estimateScrapHeight as notebookEstimateScrapHeight
import io.github.zaryob.fumiha.notebook.followingPage as notebookFollowingPage
import io.github.zaryob.fumiha.notebook.movingPage as notebookMovingPage
import io.github.zaryob.fumiha.notebook.notebookPreview as notebookNotebookPreview
import io.github.zaryob.fumiha.notebook.pagesFromEntries as notebookPagesFromEntries
import io.github.zaryob.fumiha.notebook.penStroke as notebookPenStroke
import io.github.zaryob.fumiha.notebook.scrapPageItemCount as notebookScrapPageItemCount
import io.github.zaryob.fumiha.notebook.scribbleErased as notebookScribbleErased
import io.github.zaryob.fumiha.notebook.sketchOnlyPage as notebookSketchOnlyPage
import io.github.zaryob.fumiha.notebook.withDuplicate as notebookWithDuplicate
import io.github.zaryob.fumiha.notebook.withoutPage as notebookWithoutPage
import io.github.zaryob.fumiha.notebook.StudyNoteEntry

// The notebook model now lives in :notebook. These aliases and forwarders keep the reader's
// existing names and signatures working for Fumiha's screens and glue.
typealias CustomPaperTemplate = io.github.zaryob.fumiha.notebook.CustomPaperTemplate
typealias PendingPdfTemplate = io.github.zaryob.fumiha.notebook.PendingPdfTemplate
typealias NotebookHost = io.github.zaryob.fumiha.notebook.NotebookHost
typealias ScrapItem = io.github.zaryob.fumiha.notebook.ScrapItem
typealias PenFeel = io.github.zaryob.fumiha.notebook.PenFeel
typealias ScrapStroke = io.github.zaryob.fumiha.notebook.ScrapStroke
typealias ScrapPage = io.github.zaryob.fumiha.notebook.ScrapPage
typealias NotebookPreview = io.github.zaryob.fumiha.notebook.NotebookPreview
typealias ScrapbookController = io.github.zaryob.fumiha.notebook.ScrapbookController

const val SCRAP_WIDTH = io.github.zaryob.fumiha.notebook.SCRAP_WIDTH
const val SCRAP_HEIGHT = io.github.zaryob.fumiha.notebook.SCRAP_HEIGHT
const val SCRAP_PAGE_GONE = io.github.zaryob.fumiha.notebook.SCRAP_PAGE_GONE
const val PDF_NOTEBOOK_MAX_PAGES = io.github.zaryob.fumiha.notebook.PDF_NOTEBOOK_MAX_PAGES

fun penStroke(id: String, width: Float, color: String, kind: String, samples: List<io.github.zaryob.fumiha.engine.InkSample>): ScrapStroke =
    notebookPenStroke(id, width, color, kind, samples)
fun scrapPageItemCount(items: Int, hasInk: Boolean): Int = notebookScrapPageItemCount(items, hasInk)
fun ScrapItem.at(x: Float, y: Float, sheetWidth: Float = SCRAP_WIDTH, sheetHeight: Float = SCRAP_HEIGHT): ScrapItem =
    this.notebookAt(x, y, sheetWidth, sheetHeight)
fun notebookPreview(pages: List<ScrapPage>): NotebookPreview = notebookNotebookPreview(pages)
fun estimateScrapHeight(text: String, width: Float, quote: Boolean): Float =
    notebookEstimateScrapHeight(text, width, quote)
fun pagesFromEntries(entries: List<StudyNoteEntry>): List<ScrapPage> = notebookPagesFromEntries(entries)
fun List<ScrapPage>.followingPage(): ScrapPage = this.notebookFollowingPage()
fun List<ScrapPage>.withoutPage(index: Int): List<ScrapPage> = this.notebookWithoutPage(index)
fun List<ScrapPage>.movingPage(from: Int, to: Int): List<ScrapPage> = this.notebookMovingPage(from, to)
fun List<ScrapPage>.withDuplicate(index: Int, newId: (String) -> String): List<ScrapPage> =
    this.notebookWithDuplicate(index, newId)
fun appendEntryToPages(existing: List<ScrapPage>, entry: StudyNoteEntry): Pair<List<ScrapPage>, Int> =
    notebookAppendEntryToPages(existing, entry)
fun decodeScrapPages(rows: List<Pair<Int, String>>): List<ScrapPage> = notebookDecodeScrapPages(rows)
fun List<ScrapPage>.encodeNonEmptyPages(): List<Pair<Int, String>> = this.notebookEncodeNonEmptyPages()
fun ScrapPage.encode(): String = this.notebookEncode()
fun decodeScrapPage(raw: String): ScrapPage = notebookDecodeScrapPage(raw)

/**
 * A sketch as a page of its own, on paper like [lastPagePayload]. It never lands on a page that
 * already holds ink; a caller saves it as the page after the notebook's last one.
 */
fun sketchPagePayload(inkPayload: String, lastPagePayload: String): String {
    val template = lastPagePayload.takeIf { it.isNotBlank() }?.let { notebookDecodeScrapPage(it).template }
    val entry = StudyNoteEntry(
        id = "sketch",
        notebookId = "",
        kind = "ink",
        inkPayload = inkPayload,
        createdAt = 0,
    )
    return notebookSketchOnlyPage(entry, template).notebookEncode()
}
fun ScrapPage.erased(mode: String, radius: Float, sweep: List<Pair<Float, Float>>, newId: () -> String): ScrapPage =
    this.notebookErased(mode, radius, sweep, newId)
fun ScrapPage.scribbleErased(
    sweep: List<Pair<Float, Float>>,
    radius: Float = io.github.zaryob.fumiha.state.penEraserRadius("stroke"),
): ScrapPage = this.notebookScribbleErased(sweep, radius)
