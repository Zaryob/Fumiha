package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.engine.BookFormat

// Every kind of page here says when it is drawn: flowing, plain text, and those of fixed pages.
internal actual fun openingWaitsForPage(format: BookFormat): Boolean = true

internal actual val libraryOnIos: Boolean = false
