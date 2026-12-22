package io.github.zaryob.fumiha.reader

import kotlin.math.roundToInt

/**
 * What a page number typed for the open book asks for. A book of pages jumps to the page. A
 * flowing book is told the page too, under a name of its own: each platform counts a flowing
 * book's pages its own way, and a share of the book cannot carry a page number through that
 * (page 151 of 300 and page 152 are the same hundredth).
 */
fun typedPageAction(page: Int, flowing: Boolean): String = if (flowing) "epubPage:$page" else "jump:$page"

/** The hundredth of a flowing book at which its [page] of [pages] begins, for a reader that seeks by share. */
fun typedPageShare(page: Int, pages: Int): Int =
    ((page - 1) * 100.0 / pages.coerceAtLeast(1)).roundToInt().coerceIn(0, 100)
