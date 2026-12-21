package io.github.zaryob.fumiha.ink

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

internal actual fun createGrainImageBitmap(size: Int, alphas: ByteArray): ImageBitmap {
    val rgba = ByteArray(size * size * 4)
    for (i in 0 until size * size) {
        val a = alphas[i]
        val base = i * 4
        rgba[base] = a
        rgba[base + 1] = a
        rgba[base + 2] = a
        rgba[base + 3] = a
    }
    return Image.makeRaster(ImageInfo.makeN32Premul(size, size), rgba, size * 4).toComposeImageBitmap()
}
