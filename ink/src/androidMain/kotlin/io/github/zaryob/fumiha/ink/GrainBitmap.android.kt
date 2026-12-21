package io.github.zaryob.fumiha.ink

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun createGrainImageBitmap(size: Int, alphas: ByteArray): ImageBitmap {
    val pixels = IntArray(size * size) { idx -> ((alphas[idx].toInt() and 0xFF) shl 24) or 0x00FFFFFF }
    return android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}
