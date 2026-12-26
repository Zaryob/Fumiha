package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.engine.BookFormat

// Every reflowable book, plain text included, is laid out by the flowing web view, which reports
// its first page; fixed-layout books are drawn directly and never report one.
internal actual fun openingWaitsForPage(format: BookFormat): Boolean = format.isReflowable

internal actual val libraryOnIos: Boolean = true
