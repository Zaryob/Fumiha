package io.github.zaryob.fumiha.reader

import androidx.compose.ui.window.DialogProperties

// The window's own dimming is taken off where the sheet is hosted, by the window itself.
internal actual fun sheetWindow(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false)
