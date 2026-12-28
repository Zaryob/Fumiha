package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIView

/** Remembers the view a page is drawn by, so it can be pictured as the page's colour changes. */
class SystemPageView {
    private var view: UIView? = null

    fun of(view: UIView): UIView = view.also { this.view = it }

    /** The view as it stands on the screen, or null where the system gives no picture of it. */
    @OptIn(ExperimentalForeignApi::class)
    internal fun picture(size: IntSize): ImageBitmap? {
        val view = view?.takeIf { it.window != null } ?: return null
        val (width, height) = view.bounds.useContents { this.size.width to this.size.height }
        if (width <= 0.0 || height <= 0.0 || size.width <= 0 || size.height <= 0) return null
        var drawn = false
        val format = UIGraphicsImageRendererFormat().apply { scale = size.width / width }
        val image = UIGraphicsImageRenderer(view.bounds, format).imageWithActions {
            drawn = view.drawViewHierarchyInRect(view.bounds, afterScreenUpdates = false)
        }.CGImage
        if (!drawn || image == null) return null
        val row = size.width * 4
        val bytes = ByteArray(row * size.height)
        bytes.usePinned { pinned ->
            val space = CGColorSpaceCreateDeviceRGB()
            val context = CGBitmapContextCreate(
                pinned.addressOf(0), size.width.toULong(), size.height.toULong(), 8u, row.toULong(), space,
                CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
            )
            CGContextDrawImage(context, CGRectMake(0.0, 0.0, size.width.toDouble(), size.height.toDouble()), image)
            CGContextRelease(context)
            CGColorSpaceRelease(space)
        }
        val bitmap = Bitmap()
        val info = ImageInfo(size.width, size.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        return if (bitmap.installPixels(info, bytes, row)) bitmap.asComposeImageBitmap() else null
    }
}

@Composable
fun rememberSystemPageView(): SystemPageView = remember { SystemPageView() }

@Composable
fun Modifier.pictured(page: SystemPageView): Modifier = systemPagePicture(page::picture)
