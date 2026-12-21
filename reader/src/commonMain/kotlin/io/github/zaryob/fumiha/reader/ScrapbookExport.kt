package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.ink.DemoStroke
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.notebook.StudyEntryView

fun List<ScrapPage>.toStudyExportViews(notebookId: String): List<StudyEntryView> = buildList {
    this@toStudyExportViews.forEachIndexed { pageIndex, page ->
        val ordered = page.items.sortedWith(compareBy<ScrapItem> { it.y }.thenBy { it.x })
        for (item in ordered) {
            if (item.isQuote) {
                add(
                    StudyEntryView(
                        id = item.id, noteId = notebookId, kind = "quote", body = "", quote = item.text,
                        bookId = null, bookKey = item.bookKey.ifEmpty { null }, bookTitle = item.bookTitle,
                        page = item.page, citation = if (item.page > 0) "S. ${item.page}" else "",
                        location = item.location,
                    ),
                )
            } else if (item.text.isNotBlank()) {
                add(
                    StudyEntryView(
                        id = item.id, noteId = notebookId, kind = "text", body = item.text, quote = "",
                        bookId = null, bookKey = null, bookTitle = "", page = 0, citation = "",
                    ),
                )
            }
        }
        if (page.strokes.isNotEmpty()) {
            val demoStrokes = page.strokes.map { stroke ->
                DemoStroke(
                    w = stroke.width,
                    c = stroke.color,
                    pts = stroke.points.joinToString(" ") { (x, y) ->
                        "${(x.coerceIn(0f, page.width) * 10).toInt() / 10f},${(y.coerceIn(0f, page.height) * 10).toInt() / 10f}"
                    },
                    paperAspect = page.width / page.height,
                )
            }
            add(
                StudyEntryView(
                    id = "scrap-ink-$pageIndex", noteId = notebookId, kind = "sketch", body = "", quote = "",
                    bookId = null, bookKey = null, bookTitle = "", page = 0, citation = "",
                    hasInk = true, inkStrokes = demoStrokes,
                ),
            )
        }
    }
}
