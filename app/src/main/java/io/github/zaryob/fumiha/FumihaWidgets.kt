package io.github.zaryob.fumiha

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.StudyNotebook
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.core.ui.percentText
import java.text.DateFormat
import java.util.Date
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Every card draws all cards: they read the same books and notebooks, and there are few of them. */
open class FumihaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        FumihaWidgets.update(context, goAsync())

    /** Made larger or smaller, a card shows more or less in its rows. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        FumihaWidgets.update(context, goAsync())
}

/** The books read last as a list: cover, title, author and how far along. */
class LibraryWidgetProvider : FumihaWidgetProvider()

/** The two books read last, with large covers. */
class LibraryCoversWidgetProvider : FumihaWidgetProvider()

/** Six books, three to a row. */
class LibraryGridWidgetProvider : FumihaWidgetProvider()

/** Four covers side by side, for a wide strip of the home screen. */
class LibraryShelfWidgetProvider : FumihaWidgetProvider()

/** Three books side by side, a cell shorter than the grid. */
class LibraryRowWidgetProvider : FumihaWidgetProvider()

/** The books read last beside the notebooks written in last. */
class LibraryNotesWidgetProvider : FumihaWidgetProvider()

/** The notebooks written in last as a list, with a button that opens a new one. */
class NotesWidgetProvider : FumihaWidgetProvider()

/** The pages of the notebooks written in last, side by side. */
class NotesGridWidgetProvider : FumihaWidgetProvider()

/** The size a card has on the home screen, in dp, and what fits in it. Zero where the launcher does not say. */
internal data class WidgetRoom(val width: Int, val height: Int) {
    /** Room beside the covers for a word or two of the title. */
    val showsPictures get() = width >= 200
    /** Room in the heading for the button's word beside the plus. */
    val showsNewWord get() = width >= 280
    /** How tall each of a list's [rows] is, under the card's heading; tall where the launcher does not say. */
    fun rowHeight(rows: Int): Int = if (height <= 0) 200 else (height - 80) / rows
}

internal object FumihaWidgets {
    private enum class Card(
        val provider: Class<out FumihaWidgetProvider>,
        val library: Boolean,
        /** Items per row; one means a list with a row for each item. */
        val columns: Int,
        val rows: Int,
        /** Whether the card shows the library list and the notes list side by side. */
        val pair: Boolean = false,
    ) {
        LIBRARY_LIST(LibraryWidgetProvider::class.java, true, 1, 3),
        LIBRARY_COVERS(LibraryCoversWidgetProvider::class.java, true, 2, 1),
        LIBRARY_GRID(LibraryGridWidgetProvider::class.java, true, 3, 2),
        LIBRARY_SHELF(LibraryShelfWidgetProvider::class.java, true, 4, 1),
        LIBRARY_ROW(LibraryRowWidgetProvider::class.java, true, 3, 1),
        LIBRARY_NOTES(LibraryNotesWidgetProvider::class.java, true, 1, 3, pair = true),
        NOTES_LIST(NotesWidgetProvider::class.java, false, 1, 3),
        NOTES_GRID(NotesGridWidgetProvider::class.java, false, 3, 1);

        val count get() = columns * rows
        val notes get() = !library || pair
    }

    private const val COVER_WIDTH = 240
    private const val COVER_HEIGHT = 360
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null

    /**
     * Redraws the cards once the app has left the screen. Leaving saves the reading position and the
     * notebook page in the background, so the cards wait a moment to show them as they were left.
     */
    fun refreshSoon(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app) ?: return
        if (Card.entries.all { ids(app, manager, it).isEmpty() }) return
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(1_500)
                draw(app)
            }
        }
    }

    fun update(context: Context, result: BroadcastReceiver.PendingResult) {
        val app = context.applicationContext
        scope.launch {
            try {
                draw(app)
            } finally {
                result.finish()
            }
        }
    }

    private fun ids(context: Context, manager: AppWidgetManager, card: Card): IntArray =
        manager.getAppWidgetIds(ComponentName(context, card.provider))

    private suspend fun draw(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val placed = Card.entries.associateWith { ids(context, manager, it) }.filterValues { it.isNotEmpty() }
        if (placed.isEmpty()) return
        val repository = LibraryRepository.get(context)
        try {
            if (placed.keys.any { it.library } && repository.library.value.books.isEmpty()) repository.load()
            val shelf = Shelf(context, repository)
            for ((card, ids) in placed) for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val room = WidgetRoom(
                    width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                    height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
                )
                manager.updateAppWidget(id, views(context, card, shelf, room))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("Fumiha", "Could not draw the home screen widgets", error)
        }
    }

    /** What the cards show, read once for all of them; covers and pages are drawn as they are first asked for. */
    private class Shelf(val context: Context, val repository: LibraryRepository) {
        val books = recentBooks(repository.library.value.books, Card.entries.filter { it.library }.maxOf { it.count })
        private val covers = HashMap<String, Bitmap?>()
        private var notebooks: List<Pair<StudyNotebook, NotebookPreview>>? = null

        suspend fun cover(book: Book): Bitmap? = covers.getOrPut(book.id) {
            runCatching { repository.cover(book) }.getOrNull()?.let(::shrink)
        }

        suspend fun notebooks(): List<Pair<StudyNotebook, NotebookPreview>> = notebooks
            ?: repository.studyNotebooks().take(Card.entries.filter { it.notes }.maxOf { it.count }).map {
                it to notebookPreview(decodeScrapPages(repository.studyPages(it.id)))
            }.also { notebooks = it }
    }

    private suspend fun views(context: Context, card: Card, shelf: Shelf, room: WidgetRoom): RemoteViews {
        if (!card.pair) return cardViews(context, card.library, card.columns, card.rows, shelf, room)
        val half = room.copy(width = room.width / 2)
        val views = RemoteViews(context.packageName, R.layout.widget_pair)
        views.removeAllViews(R.id.widget_left)
        views.removeAllViews(R.id.widget_right)
        views.addView(R.id.widget_left, cardViews(context, library = true, columns = card.columns, rows = card.rows, shelf = shelf, room = half))
        views.addView(R.id.widget_right, cardViews(context, library = false, columns = card.columns, rows = card.rows, shelf = shelf, room = half))
        return views
    }

    private suspend fun cardViews(context: Context, library: Boolean, columns: Int, rows: Int, shelf: Shelf, room: WidgetRoom): RemoteViews {
        val count = columns * rows
        val list = columns == 1
        val views = RemoteViews(context.packageName, R.layout.widget_card)
        views.removeAllViews(R.id.widget_rows)
        val items: List<RemoteViews> = if (library) {
            views.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_library)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_library_title))
            views.setTextViewText(R.id.widget_empty, context.getString(R.string.widget_library_empty))
            views.setOnClickPendingIntent(R.id.widget_header, link(context, "fumiha://library"))
            shelf.books.take(count).map { bookView(context, list, it, shelf.cover(it) ?: titleCover(it.title), room, rows) }
        } else {
            views.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_notes)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_notes_title))
            views.setTextViewText(R.id.widget_empty, context.getString(R.string.widget_notes_empty))
            views.setOnClickPendingIntent(R.id.widget_header, link(context, "fumiha://notes"))
            views.setViewVisibility(R.id.widget_new, View.VISIBLE)
            // Text set in the layout is read in the launcher's language, not the app's.
            views.setTextViewText(R.id.widget_new_label, context.getString(R.string.widget_new_short))
            // In a narrow card the word pushed the heading out; the plus alone says as much.
            if (!room.showsNewWord) {
                views.setViewVisibility(R.id.widget_new_label, View.GONE)
                views.setViewVisibility(R.id.widget_icon, View.GONE)
                views.setViewVisibility(R.id.widget_chevron, View.GONE)
            }
            views.setContentDescription(R.id.widget_new, context.getString(R.string.widget_new_short))
            views.setOnClickPendingIntent(R.id.widget_new, link(context, "fumiha://notes/new"))
            shelf.notebooks().take(count).map { (notebook, preview) -> noteView(context, list, notebook, preview, room, rows) }
        }
        // Empty places keep every row and column the same size however few items there are.
        val blank = if (library) {
            if (list) R.layout.widget_book_row else R.layout.widget_book_cell
        } else {
            if (list) R.layout.widget_note_row else R.layout.widget_note_cell
        }
        val places = items + List(count - items.size) {
            RemoteViews(context.packageName, blank).apply { setViewVisibility(R.id.widget_item, View.INVISIBLE) }
        }
        if (list) {
            places.forEachIndexed { index, item ->
                item.setViewVisibility(R.id.widget_divider, if (index == 0) View.GONE else View.VISIBLE)
                views.addView(R.id.widget_rows, item)
            }
        } else {
            places.chunked(columns).forEach { row ->
                val line = RemoteViews(context.packageName, R.layout.widget_cell_row)
                row.forEach { line.addView(R.id.widget_cell_row, it) }
                views.addView(R.id.widget_rows, line)
            }
        }
        views.setViewVisibility(R.id.widget_empty, if (items.isEmpty()) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_rows, if (items.isEmpty()) View.GONE else View.VISIBLE)
        return views
    }

    private fun bookView(context: Context, list: Boolean, book: Book, cover: Bitmap, room: WidgetRoom, rows: Int): RemoteViews {
        val row = RemoteViews(context.packageName, if (list) R.layout.widget_book_row else R.layout.widget_book_cell)
        row.setTextViewText(R.id.widget_item_title, book.title)
        if (list) {
            row.setTextViewText(R.id.widget_item_detail,
                listOf(book.author.trim(), book.format.label).filter(String::isNotEmpty).joinToString("  ·  "))
            // A low row has no height for the title's two lines, the author and the progress all at once.
            if (!room.showsPictures) {
                row.setViewVisibility(R.id.widget_thumb_place, View.GONE)
                row.setViewVisibility(R.id.widget_item_progress, View.GONE)
            } else {
                val height = room.rowHeight(rows)
                if (height < 106) row.setViewVisibility(R.id.widget_item_detail, View.GONE)
                if (height < 88) row.setInt(R.id.widget_item_title, "setMaxLines", 1)
            }
        }
        row.setImageViewBitmap(R.id.widget_thumb, cover)
        val progress = book.progress
        if (book.opened == null || progress == null) {
            row.setViewVisibility(R.id.widget_item_bar, View.GONE)
            row.setTextViewText(R.id.widget_item_percent,
                if (list) context.getString(R.string.widget_book_new) else "${book.format.label}  ·  ${context.getString(R.string.widget_book_new)}")
        } else {
            row.setProgressBar(R.id.widget_item_bar, 100, progress.coerceIn(0, 100), false)
            row.setTextViewText(R.id.widget_item_percent,
                percentText(progress, context.resources.configuration.locales[0]))
        }
        row.setOnClickPendingIntent(R.id.widget_item, link(context, "fumiha://open?bookId=${Uri.encode(book.id)}"))
        return row
    }

    private fun noteView(context: Context, list: Boolean, notebook: StudyNotebook, preview: NotebookPreview, room: WidgetRoom, rows: Int): RemoteViews {
        val row = RemoteViews(context.packageName, if (list) R.layout.widget_note_row else R.layout.widget_note_cell)
        row.setTextViewText(R.id.widget_item_title, notebook.title)
        val pages = context.resources.getQuantityString(R.plurals.widget_note_pages, preview.pageCount, preview.pageCount)
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(notebook.updatedAt))
        // With no room for both, the page count is whole and the date goes.
        row.setTextViewText(R.id.widget_item_detail, if (list && !room.showsNewWord) pages else "$pages  ·  $date")
        if (list && !room.showsPictures) row.setViewVisibility(R.id.widget_thumb_place, View.GONE)
        if (list && room.rowHeight(rows) < 80) row.setInt(R.id.widget_item_title, "setMaxLines", 1)
        val width = if (list) 150 else COVER_WIDTH
        row.setImageViewBitmap(R.id.widget_thumb, notebookThumbnail(notebook, preview.page, width, (width * SCRAP_HEIGHT / SCRAP_WIDTH).roundToInt()))
        row.setOnClickPendingIntent(R.id.widget_item, link(context, "fumiha://notes?id=${Uri.encode(notebook.id)}"))
        return row
    }

    /** The books opened last, newest first; when too few were opened, the ones added last fill the places. */
    internal fun recentBooks(books: List<Book>, count: Int): List<Book> {
        val opened = books.filter { (it.opened ?: 0L) > 0L }.sortedByDescending { it.opened }
        val added = books.filter { (it.opened ?: 0L) <= 0L }.sortedByDescending { it.added }
        return (opened + added).take(count)
    }

    private fun link(context: Context, uri: String): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri), context, ReadingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, uri.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * A cover small enough for the launcher to take, which limits what a widget may carry, with its
     * outline drawn on it: the picture is fitted whole into its place, so a frame around the place would
     * stand apart from it.
     */
    private fun shrink(bitmap: Bitmap): Bitmap {
        val scale = minOf(1f, COVER_HEIGHT.toFloat() / bitmap.height, COVER_WIDTH.toFloat() / bitmap.width)
        val width = max(1, (bitmap.width * scale).roundToInt())
        val height = max(1, (bitmap.height * scale).roundToInt())
        val framed = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(framed).apply {
            drawBitmap(bitmap, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            outline(this)
        }
        return framed
    }

    /**
     * A cover for a book that has none: its title on plain paper, in type small enough for its
     * longest word. As text in the layout it broke words anywhere and was stretched to its place.
     */
    private fun titleCover(title: String): Bitmap {
        val bitmap = Bitmap.createBitmap(COVER_WIDTH, COVER_WIDTH * 4 / 3, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFFF5F3EE.toInt())
        val inside = COVER_WIDTH - 32
        val type = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SERIF; color = 0xFF1E1D1B.toInt(); textSize = 44f }
        val words = title.split(' ').filter(String::isNotEmpty)
        while (type.textSize > 20f && words.any { type.measureText(it) > inside }) type.textSize -= 2f
        val text = StaticLayout.Builder.obtain(title, 0, title.length, type, inside)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(5).setEllipsize(TextUtils.TruncateAt.END).build()
        canvas.translate(16f, (bitmap.height - text.height) / 2f)
        text.draw(canvas)
        canvas.translate(-16f, -(bitmap.height - text.height) / 2f)
        outline(canvas)
        return bitmap
    }

    private fun outline(canvas: Canvas) {
        val paint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xFF1E1D1B.toInt() }
        canvas.drawRect(1f, 1f, canvas.width - 1f, canvas.height - 1f, paint)
    }

    /** A notebook page in miniature: its paper, its ink, and its text as grey lines. */
    private fun notebookThumbnail(notebook: StudyNotebook, page: ScrapPage, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        // A page on its side is shown whole, centred in the upright frame.
        val scale = min(width / page.width, height / page.height)
        val unshifted = canvas.save()
        canvas.translate((width - page.width * scale) / 2f, (height - page.height * scale) / 2f)
        canvas.clipRect(0f, 0f, page.width * scale, page.height * scale)
        drawPaper(canvas, page.template ?: notebook.template.id, scale)
        val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = 0xFF8A867E.toInt() }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB5B1A8.toInt() }
        for (item in page.items) {
            val left = item.x * scale
            val top = item.y * scale
            val itemWidth = item.w * scale
            val itemHeight = max(item.h, 60f) * scale
            if (item.isQuote) canvas.drawRoundRect(RectF(left, top, left + itemWidth, top + itemHeight), 2f, 2f, box)
            var y = top + 42f * scale
            while (y < top + itemHeight - 4f) {
                canvas.drawRect(left + 6f * scale, y - max(1f, 3f * scale), left + itemWidth * 0.9f, y, line)
                y += 42f * scale
            }
        }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in page.strokes) {
            val first = stroke.points.firstOrNull() ?: continue
            ink.color = inkColor(stroke.color)
            if (stroke.kind.contains("highlight") || stroke.kind.contains("marker")) ink.alpha = 110
            ink.strokeWidth = (stroke.width * scale).coerceAtLeast(1f)
            if (stroke.points.size == 1) {
                ink.style = Paint.Style.FILL
                canvas.drawCircle(first.first * scale, first.second * scale, ink.strokeWidth / 2f, ink)
                continue
            }
            ink.style = Paint.Style.STROKE
            val path = Path()
            stroke.points.forEachIndexed { index, (x, y) ->
                if (index == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale)
            }
            if (stroke.kind == "fill") {
                ink.style = Paint.Style.FILL
                ink.alpha = 110
            }
            canvas.drawPath(path, ink)
        }
        canvas.restoreToCount(unshifted)
        outline(canvas)
        return bitmap
    }

    private fun drawPaper(canvas: Canvas, template: String, scale: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFCBC3.toInt(); strokeWidth = 1f }
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        when {
            isCoverTemplateId(template) -> {
                canvas.drawColor(0xFFE4E1DA.toInt())
                paint.color = 0xFF8A867E.toInt()
                canvas.drawRect(0f, height * 0.38f, width, height * 0.5f, paint)
            }
            template.startsWith("dot") -> {
                val step = (if (template == "dot-tight") 36f else 50f) * scale
                val radius = max(0.8f, 2.5f * scale)
                var y = step
                while (y < height) {
                    var x = step
                    while (x < width) { canvas.drawCircle(x, y, radius, paint); x += step }
                    y += step
                }
            }
            template.startsWith("grid") || template == "char-grid" || template == "mm-paper" -> {
                val step = (if (template == "grid") 50f else 36f) * scale
                var x = step
                while (x < width) { canvas.drawLine(x, 0f, x, height, paint); x += step }
                var y = step
                while (y < height) { canvas.drawLine(0f, y, width, y, paint); y += step }
            }
            template.startsWith("ruled") || template in setOf("english-4line", "cornell", "todo", "vertical") -> {
                val step = 50f * scale
                var y = step * 2
                while (y < height) { canvas.drawLine(0f, y, width, y, paint); y += step }
            }
        }
    }

    private fun inkColor(raw: String): Int {
        val hex = when {
            raw.length == 4 && raw.startsWith('#') -> raw.substring(1).map { "$it$it" }.joinToString("", prefix = "#")
            raw.length == 9 && raw.startsWith('#') -> "#" + raw.takeLast(6)
            else -> raw
        }
        return runCatching { Color.parseColor(hex) }.getOrDefault(Color.BLACK)
    }
}
