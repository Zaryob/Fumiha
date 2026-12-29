package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.engine.BookFormat

// Every kind of page here says when it is there: the flowing web view once it has laid out its first
// page, and a page of fixed size once it has its place on the screen.
internal actual fun openingWaitsForPage(format: BookFormat): Boolean = true

internal actual val libraryOnIos: Boolean = true
