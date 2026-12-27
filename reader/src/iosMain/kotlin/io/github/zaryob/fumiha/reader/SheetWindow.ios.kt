package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties

internal actual fun sheetWindow(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false, scrimColor = Color.Transparent)
