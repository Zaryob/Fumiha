package io.github.zaryob.fumiha

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.zaryob.fumiha.data.StudyNoteEntry
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.toCalendarDate
import io.github.zaryob.fumiha.state.StudyEntryView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.reader.NotebookHost
import io.github.zaryob.fumiha.reader.PendingPdfTemplate
import io.github.zaryob.fumiha.reader.appendEntryToPages as sharedAppendEntryToPages
import io.github.zaryob.fumiha.reader.at as sharedAt
import io.github.zaryob.fumiha.reader.decodeScrapPage as sharedDecodeScrapPage
import io.github.zaryob.fumiha.reader.decodeScrapPages as sharedDecodeScrapPages
import io.github.zaryob.fumiha.reader.encode as sharedEncode
import io.github.zaryob.fumiha.reader.encodeNonEmptyPages as sharedEncodeNonEmptyPages
import io.github.zaryob.fumiha.reader.erased as sharedErased
import io.github.zaryob.fumiha.reader.estimateScrapHeight as sharedEstimateScrapHeight
import io.github.zaryob.fumiha.reader.followingPage as sharedFollowingPage
import io.github.zaryob.fumiha.reader.formatRelativeDayTime
import io.github.zaryob.fumiha.reader.isPageFlick as sharedIsPageFlick
import io.github.zaryob.fumiha.reader.movingPage as sharedMovingPage
import io.github.zaryob.fumiha.reader.notebookPreview as sharedNotebookPreview
import io.github.zaryob.fumiha.reader.pagesFromEntries as sharedPagesFromEntries
import io.github.zaryob.fumiha.reader.penStroke as sharedPenStroke
import io.github.zaryob.fumiha.reader.plannerPages as sharedPlannerPages
import io.github.zaryob.fumiha.reader.scrapPageItemCount as sharedScrapPageItemCount
import io.github.zaryob.fumiha.reader.scribbleErased as sharedScribbleErased
import io.github.zaryob.fumiha.reader.toStudyExportViews as sharedToStudyExportViews
import io.github.zaryob.fumiha.reader.withDuplicate as sharedWithDuplicate
import io.github.zaryob.fumiha.reader.withoutPage as sharedWithoutPage
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

internal const val SCRAP_WIDTH = io.github.zaryob.fumiha.reader.SCRAP_WIDTH
internal const val SCRAP_HEIGHT = io.github.zaryob.fumiha.reader.SCRAP_HEIGHT
internal const val SCRAP_PAGE_GONE = io.github.zaryob.fumiha.reader.SCRAP_PAGE_GONE

internal typealias ScrapItem = io.github.zaryob.fumiha.reader.ScrapItem
internal typealias PenFeel = io.github.zaryob.fumiha.reader.PenFeel
internal typealias ScrapStroke = io.github.zaryob.fumiha.reader.ScrapStroke
internal typealias ScrapPage = io.github.zaryob.fumiha.reader.ScrapPage
internal typealias NotebookPreview = io.github.zaryob.fumiha.reader.NotebookPreview
internal typealias ScrapbookController = io.github.zaryob.fumiha.reader.ScrapbookController

internal fun penStroke(id: String, width: Float, color: String, kind: String, samples: List<InkSample>): ScrapStroke =
    sharedPenStroke(id, width, color, kind, samples)

internal fun scrapPageItemCount(items: Int, hasInk: Boolean): Int =
    sharedScrapPageItemCount(items, hasInk)

internal fun ScrapItem.at(x: Float, y: Float, sheetWidth: Float = SCRAP_WIDTH, sheetHeight: Float = SCRAP_HEIGHT): ScrapItem =
    sharedAt(x, y, sheetWidth, sheetHeight)

internal fun notebookPreview(pages: List<ScrapPage>): NotebookPreview =
    sharedNotebookPreview(pages)

internal fun estimateScrapHeight(text: String, width: Float, quote: Boolean): Float =
    sharedEstimateScrapHeight(text, width, quote)

internal fun pagesFromEntries(entries: List<StudyNoteEntry>): List<ScrapPage> =
    sharedPagesFromEntries(entries)

internal fun List<ScrapPage>.followingPage(): ScrapPage = sharedFollowingPage()

internal fun List<ScrapPage>.withoutPage(index: Int): List<ScrapPage> = sharedWithoutPage(index)

internal fun List<ScrapPage>.movingPage(from: Int, to: Int): List<ScrapPage> = sharedMovingPage(from, to)

internal fun List<ScrapPage>.withDuplicate(index: Int, newId: (String) -> String): List<ScrapPage> =
    sharedWithDuplicate(index, newId)

internal fun appendEntryToPages(existing: List<ScrapPage>, entry: StudyNoteEntry): Pair<List<ScrapPage>, Int> =
    sharedAppendEntryToPages(existing, entry)

internal fun decodeScrapPages(rows: List<Pair<Int, String>>): List<ScrapPage> =
    sharedDecodeScrapPages(rows)

internal fun List<ScrapPage>.encodeNonEmptyPages(): List<Pair<Int, String>> = sharedEncodeNonEmptyPages()

internal fun List<ScrapPage>.toStudyExportViews(notebookId: String): List<StudyEntryView> =
    sharedToStudyExportViews(notebookId)

internal fun ScrapPage.encode(): String = sharedEncode()

internal fun decodeScrapPage(raw: String): ScrapPage = sharedDecodeScrapPage(raw)

internal fun ScrapPage.erased(mode: String, radius: Float, sweep: List<Pair<Float, Float>>, newId: () -> String): ScrapPage =
    sharedErased(mode, radius, sweep, newId)

internal fun ScrapPage.scribbleErased(
    sweep: List<Pair<Float, Float>>,
    radius: Float = io.github.zaryob.fumiha.state.penEraserRadius("stroke"),
): ScrapPage = sharedScribbleErased(sweep, radius)

internal fun isPageFlick(total: Offset, durationMs: Long, minDistance: Float): Boolean =
    sharedIsPageFlick(total, durationMs, minDistance)

internal fun writtenAgo(time: Long): String = formatRelativeDayTime(time)

internal fun plannerPages(kind: DatedPlanner, today: LocalDate, locale: Locale): List<String> =
    sharedPlannerPages(kind, today.toCalendarDate(), WeekFields.of(locale).firstDayOfWeek.value)

@Composable
internal fun ScrapbookDragHandle(book: ScrapbookController, item: ScrapItem, onClick: () -> Unit, onDrop: () -> Unit = {}) {
    io.github.zaryob.fumiha.reader.ScrapbookDragHandle(book, item, onClick, onDrop)
}

@Composable
internal fun PagePreview(page: ScrapPage, notebookTemplate: String, colorScreen: Boolean, modifier: Modifier) {
    io.github.zaryob.fumiha.reader.PagePreview(page, notebookTemplate, colorScreen, modifier)
}

@Composable
internal fun ScrapbookPane(
    model: ReadingModel,
    state: UiState,
    placement: String,
    modifier: Modifier,
    dispatch: (String) -> Unit,
) {
    val pickCustomFile = LocalPickCustomTemplateFile.current
    val host = remember(model, pickCustomFile) { ReadingModelNotebookHost(model, pickCustomFile) }
    io.github.zaryob.fumiha.reader.ScrapbookPane(host, state, placement, modifier, dispatch)
}

/**
 * Two notebooks side by side, each drawn from its own reader: [first] holds the one the screen
 * opened with and how the pages are laid, [second] the one beside it. What is asked on either goes
 * through [dispatchOn] with the reader it was asked on.
 */
@Composable
internal fun NotebookPairPane(
    first: ReadingModel,
    second: ReadingModel,
    modifier: Modifier,
    dispatchOn: (ReadingModel, String) -> Unit,
) {
    val pickCustomFile = LocalPickCustomTemplateFile.current
    val firstHost = remember(first, pickCustomFile) { ReadingModelNotebookHost(first, pickCustomFile) }
    val secondHost = remember(second, pickCustomFile) { ReadingModelNotebookHost(second, pickCustomFile) }
    io.github.zaryob.fumiha.reader.NotebookPair(
        io.github.zaryob.fumiha.reader.NotebookSide(firstHost, first.notebookFirstState()) { action -> dispatchOn(first, action) },
        io.github.zaryob.fumiha.reader.NotebookSide(secondHost, first.notebookPairState()) { action -> dispatchOn(second, action) },
        secondFront = first.notebookFront === second,
        onTouched = { onSecond -> first.notebookTouched(if (onSecond) second else first) },
        modifier = modifier,
    )
}

private class ReadingModelNotebookHost(
    private val model: ReadingModel,
    private val pickCustomFile: (((String) -> Unit) -> Unit)?,
) : NotebookHost {
    override val scrapbook: ScrapbookController get() = model.scrapbook
    override val notebookPreviews: Map<String, NotebookPreview> get() = model.notebookPreviews
    override val customTemplates: List<CustomPaperTemplate> get() = model.customTemplates
    override val recentTemplates: List<String> get() = model.recentTemplates
    override val templateBitmapRevision: Int get() = model.templateBitmapRevision
    override val pendingPdfTemplate: PendingPdfTemplate?
        get() = model.pendingPdfTemplate?.let { PendingPdfTemplate(it.uri.toString(), it.displayName, it.pageCount) }
    override val pdfNotebookProgress: Pair<Int, Int>? get() = model.pdfNotebookProgress

    override fun createNotebook(
        title: String,
        paperTemplate: String,
        cloth: String,
        firstPages: List<ScrapPage>,
        landscape: Boolean,
    ) {
        model.createNotebook(title, paperTemplate, cloth = cloth, firstPages = firstPages, landscape = landscape)
    }

    override fun applyTemplateToCurrentPage(template: String?) {
        model.applyTemplateToCurrentPage(template)
    }

    override fun applyTemplateToNotebook(template: String, everyPage: Boolean) {
        model.applyTemplateToNotebook(template, everyPage = everyPage)
    }

    override fun deleteCustomTemplate(id: String) {
        model.deleteCustomTemplate(id)
    }

    override fun customTemplateThumbnail(id: String): ImageBitmap? =
        model.customTemplateThumbnail(id)?.asImageBitmap()

    override suspend fun renderPdfTemplateThumb(handle: String, pageIndex: Int): ImageBitmap? =
        model.renderPdfTemplateThumb(Uri.parse(handle), pageIndex)?.asImageBitmap()

    override fun confirmPdfTemplatePage(pageIndex: Int) {
        model.confirmPdfTemplatePage(pageIndex)
    }

    override fun makeNotebookFromPdf(onMade: () -> Unit) {
        model.makeNotebookFromPdf(onMade)
    }

    override fun dismissPdfTemplateChoice() {
        model.dismissPdfTemplateChoice()
    }

    override fun requestCustomTemplateImport(onImported: (String) -> Unit) {
        pickCustomFile?.invoke(onImported)
    }

    override fun currentScrapHighlights(): List<ScrapItem> = model.currentScrapHighlights()

    override suspend fun libraryScrapHighlights(): List<ScrapItem> = model.libraryScrapHighlights()

    override fun openHighlight(item: ScrapItem) = model.openHighlight(item)

    override fun stageScrapQuote(item: ScrapItem) {
        model.stageScrapQuote(item)
    }
}
