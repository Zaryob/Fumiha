package io.github.zaryob.fumiha.prototype.library

import io.github.zaryob.fumiha.engine.BookFormat

// The EPUB engine lays out these formats and only then reports a page; TXT is drawn at once here.
internal actual fun openingWaitsForPage(format: BookFormat): Boolean =
    format == BookFormat.EPUB || format == BookFormat.MOBI || format == BookFormat.FB2
