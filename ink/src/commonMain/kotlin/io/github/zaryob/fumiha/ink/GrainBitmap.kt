package io.github.zaryob.fumiha.ink

import androidx.compose.ui.graphics.ImageBitmap

internal expect fun createGrainImageBitmap(size: Int, alphas: ByteArray): ImageBitmap
