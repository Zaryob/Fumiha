package io.github.zaryob.fumiha

import kotlin.math.floor

/** Where a bookmark of an EPUB lies: its file, and how far into that. */
internal data class EpubBookmarkSpot(val file: String, val share: Double)

/** How a chapter is laid out now: the [columns] across one screen, and how many [screens] it takes. */
internal data class EpubColumns(val columns: Int, val screens: Int)

/** The bookmarks on the screen shown, and those of them in its later half, the second of two pages. */
internal data class EpubScreenBookmarks(val here: List<Int> = emptyList(), val far: List<Int> = emptyList())

/**
 * How far before a screen, as a share of its chapter, a place still counts as on it: a share that was
 * written down falls a hair to either side of the edge it was taken at. An iPhone allows the same.
 */
private const val EDGE = 0.0005

/** A chapter shown whole on one screen is said to be at 1; no screen begins at a chapter's end. */
private fun fromStart(share: Double): Double = if (share.isFinite() && share < 1) share.coerceAtLeast(0.0) else 0.0

/**
 * Which of the bookmarks at [spots] lie on the screen that begins at [start] of [file], and in which
 * half of it. Shares run the way the book is read, so the later half is the left one where that is
 * from right to left. A screen that is one page has no halves, and nothing is told of it.
 */
internal fun epubScreenBookmarks(
    spots: Map<Int, EpubBookmarkSpot>, file: String, start: Double, layout: EpubColumns?,
): EpubScreenBookmarks {
    if (layout == null || layout.columns != 2 || layout.screens <= 0) return EpubScreenBookmarks()
    val screens = layout.screens
    val screen = floor(fromStart(start) * screens + 0.01).coerceAtMost(screens - 1.0)
    val first = screen / screens - EDGE
    val second = (screen + 0.5) / screens - EDGE
    val end = (screen + 1) / screens - EDGE
    val here = spots.filterValues { it.file == file && fromStart(it.share) >= first && fromStart(it.share) < end }
    return EpubScreenBookmarks(here.keys.sorted(), here.filterValues { fromStart(it.share) >= second }.keys.sorted())
}

/** Asks a chapter how it is laid out: its file, the columns across one screen, and its screens. */
internal const val EPUB_COLUMNS_SCRIPT =
    "(function(){var d=document.scrollingElement||document.documentElement,w=window.innerWidth;" +
        "if(!d||!w||!document.body||document.readyState==='loading')return '';" +
        "var c=window.__fumihaPages?1:(parseInt(getComputedStyle(document.documentElement).columnCount)||1);" +
        "return [location.pathname,c,Math.max(1,Math.round(d.scrollWidth/w))].join('\\n');})()"

/** Reads the text [EPUB_COLUMNS_SCRIPT] answered; null where it could not say, or spoke for another chapter than [file]. */
internal fun parseEpubColumns(answer: String?, file: String): EpubColumns? {
    val parts = answer?.split('\n')?.takeIf { it.size == 3 && chapterIs(it[0], file) } ?: return null
    val columns = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
    val screens = parts[2].toIntOrNull()?.takeIf { it in 1..SCREEN_COUNT_LIMIT } ?: return null
    return EpubColumns(columns, screens)
}
