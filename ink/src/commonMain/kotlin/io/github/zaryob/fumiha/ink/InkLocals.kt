package io.github.zaryob.fumiha.ink

import androidx.compose.runtime.staticCompositionLocalOf

/** Whether the device has a pen of its own: then only the pen draws, and a hand only taps. */
val LocalPenOnlyDrawing = staticCompositionLocalOf { false }
