package io.github.zaryob.fumiha

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.StudyNotebook
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The books read last, as the Boox home screen's library card shows them. */
class LibraryWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        FumihaWidgets.update(context, goAsync())
}

/** The notebooks written in last, with a button that opens a new one. */
class NotesWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        FumihaWidgets.update(context, goAsync())
}

internal object FumihaWidgets {
    private const val ROWS = 3
    private const val THUMB_WIDTH = 150
    private const val THUMB_HEIGHT = 200
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pending: Job? = null

    /**
     * Redraws both cards once the app has left the screen. Leaving saves the reading position and the
     * notebook page in the background, so the cards wait a moment to show them as they were left.
     */
    fun refreshSoon(context: Context) {
        val app = context.applicationContext
        if (!hasWidgets(app)) return
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(1_500)
                draw(app)
            }
        }
    }

    fun update(context: Context, result: android.content.BroadcastReceiver.PendingResult) {
        val app = context.applicationContext
        scope.launch {
            try {
                draw(app)
            } finally {
                result.finish()
            }
        }
    }

    private fun hasWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return manager.getAppWidgetIds(ComponentName(context, LibraryWidgetProvider::class.java)).isNotEmpty() ||
            manager.getAppWidgetIds(ComponentName(context, NotesWidgetProvider::class.java)).isNotEmpty()
    }

    private suspend fun draw(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val libraryIds = manager.getAppWidgetIds(ComponentName(context, LibraryWidgetProvider::class.java))
        val notesIds = manager.getAppWidgetIds(ComponentName(context, NotesWidgetProvider::class.java))
        if (libraryIds.isEmpty() && notesIds.isEmpty()) return
        val repository = LibraryRepository.get(context)
        try {
            if (libraryIds.isNotEmpty()) {
                if (repository.library.value.books.isEmpty()) repository.load()
                manager.updateAppWidget(libraryIds, libraryViews(context, repository))
            }
            if (notesIds.isNotEmpty()) manager.updateAppWidget(notesIds, notesViews(context, repository))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("Fumiha", "Could not draw the home screen widgets", error)
        }
    }

    private suspend fun libraryViews(context: Context, repository: LibraryRepository): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_library)
        views.setOnClickPendingIntent(R.id.widget_header, link(context, "fumiha://library"))
        views.removeAllViews(R.id.widget_rows)
        val books = recentBooks(repository.library.value.books)
        books.forEachIndexed { index, book ->
            val row = RemoteViews(context.packageName, R.layout.widget_book_row)
            row.setViewVisibility(R.id.widget_divider, if (index == 0) View.INVISIBLE else View.VISIBLE)
            row.setTextViewText(R.id.widget_row_title, book.title)
            row.setTextViewText(R.id.widget_row_meta, "${book.format.label}  |  ${book.progress ?: 0}%")
            val cover = runCatching { repository.cover(book) }.getOrNull()?.let(::shrink)
            if (cover != null) {
                row.setImageViewBitmap(R.id.widget_thumb, cover)
                row.setViewVisibility(R.id.widget_thumb_label, View.GONE)
            } else {
                row.setViewVisibility(R.id.widget_thumb, View.GONE)
                row.setViewVisibility(R.id.widget_thumb_label, View.VISIBLE)
                row.setTextViewText(R.id.widget_thumb_label, book.format.label)
            }
            row.setOnClickPendingIntent(R.id.widget_row,
                link(context, "fumiha://open?bookId=${Uri.encode(book.id)}"))
            views.addView(R.id.widget_rows, row)
        }
        // Empty places keep the rows at the same height whether one book is shown or three.
        repeat(ROWS - books.size) { views.addView(R.id.widget_rows, blankRow(context, R.layout.widget_book_row)) }
        views.setViewVisibility(R.id.widget_empty, if (books.isEmpty()) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_rows, if (books.isEmpty()) View.GONE else View.VISIBLE)
        return views
    }

    private suspend fun notesViews(context: Context, repository: LibraryRepository): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_notes)
        views.setOnClickPendingIntent(R.id.widget_header, link(context, "fumiha://notes"))
        views.setOnClickPendingIntent(R.id.widget_new_note, link(context, "fumiha://notes/new"))
        views.removeAllViews(R.id.widget_rows)
        val notebooks = repository.studyNotebooks().take(ROWS)
        val dates = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        notebooks.forEachIndexed { index, notebook ->
            val preview = notebookPreview(decodeScrapPages(repository.studyPages(notebook.id)))
            val row = RemoteViews(context.packageName, R.layout.widget_note_row)
            row.setViewVisibility(R.id.widget_divider, if (index == 0) View.INVISIBLE else View.VISIBLE)
            row.setTextViewText(R.id.widget_row_title, notebook.title)
            val pages = context.resources.getQuantityString(R.plurals.widget_note_pages, preview.pageCount, preview.pageCount)
            row.setTextViewText(R.id.widget_row_meta, "$pages   ${dates.format(Date(notebook.updatedAt))}")
            row.setImageViewBitmap(R.id.widget_thumb, notebookThumbnail(notebook, preview.page))
            row.setOnClickPendingIntent(R.id.widget_row,
                link(context, "fumiha://notes?id=${Uri.encode(notebook.id)}"))
            views.addView(R.id.widget_rows, row)
        }
        repeat(ROWS - notebooks.size) { views.addView(R.id.widget_rows, blankRow(context, R.layout.widget_note_row)) }
        views.setViewVisibility(R.id.widget_empty, if (notebooks.isEmpty()) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_rows, if (notebooks.isEmpty()) View.GONE else View.VISIBLE)
        return views
    }

    private fun blankRow(context: Context, layout: Int) = RemoteViews(context.packageName, layout).apply {
        setViewVisibility(R.id.widget_row, View.INVISIBLE)
    }

    /** The books opened last, newest first, as the library's recent row lists them. */
    internal fun recentBooks(books: List<Book>): List<Book> =
        books.filter { (it.opened ?: 0L) > 0L }.sortedByDescending { it.opened }.take(ROWS)

    private fun link(context: Context, uri: String): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri), context, ReadingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, uri.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** A cover small enough for the launcher to take, which limits what a widget may carry. */
    private fun shrink(bitmap: Bitmap): Bitmap {
        val scale = minOf(1f, THUMB_HEIGHT.toFloat() / bitmap.height, THUMB_WIDTH.toFloat() / bitmap.width)
        if (scale >= 1f) return bitmap
        return Bitmap.createScaledBitmap(bitmap, max(1, (bitmap.width * scale).roundToInt()),
            max(1, (bitmap.height * scale).roundToInt()), true)
    }

    /** A notebook page in miniature: its paper, its ink, and its text as grey lines. */
    private fun notebookThumbnail(notebook: StudyNotebook, page: ScrapPage): Bitmap {
        val bitmap = Bitmap.createBitmap(THUMB_WIDTH, THUMB_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val scale = THUMB_WIDTH / SCRAP_WIDTH
        val template = page.template ?: notebook.template.id
        drawPaper(canvas, template, scale)
        val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = 0xFF8A867E.toInt() }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB5B1A8.toInt() }
        for (item in page.items) {
            val left = item.x * scale
            val top = item.y * scale
            val width = item.w * scale
            val height = max(item.h, 60f) * scale
            if (item.isQuote) canvas.drawRoundRect(RectF(left, top, left + width, top + height), 2f, 2f, box)
            var y = top + 42f * scale
            while (y < top + height - 4f) {
                canvas.drawRect(left + 6f * scale, y - 2f, left + width * 0.9f, y, line)
                y += 42f * scale
            }
        }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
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
                ink.style = Paint.Style.STROKE
                continue
            }
            val path = Path()
            stroke.points.forEachIndexed { index, (x, y) ->
                if (index == 0) path.moveTo(x * scale, y * scale) else path.lineTo(x * scale, y * scale)
            }
            canvas.drawPath(path, ink)
        }
        return bitmap
    }

    private fun drawPaper(canvas: Canvas, template: String, scale: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC9C5BC.toInt(); strokeWidth = 1f }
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
                var y = step
                while (y < height) {
                    var x = step
                    while (x < width) { canvas.drawCircle(x, y, 0.9f, paint); x += step }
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
