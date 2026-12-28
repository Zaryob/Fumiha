package io.github.zaryob.fumiha.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.UIKitView
import io.github.zaryob.fumiha.core.ui.LeftPage
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.UIKit.UIGraphicsPopContext
import platform.UIKit.UIGraphicsPushContext
import platform.UIKit.UIView

/** A page's view on the screen and where it stands in the window. */
private class PageView {
    var view: UIView? = null
    var at = Rect.Zero
}

private val pageViews = LinkedHashSet<PageView>()

/** A view of the system's that shows a book's page. Compose cannot picture it, so it is remembered here for [pictureLeftPages]. */
@Composable
internal fun PicturedPageView(factory: () -> UIView, update: (UIView) -> Unit, modifier: Modifier) {
    val page = remember { PageView() }
    DisposableEffect(page) {
        pageViews += page
        onDispose { pageViews -= page }
    }
    UIKitView(
        factory = { factory().also { page.view = it } },
        update = update,
        modifier = modifier.onGloballyPositioned { page.at = Rect(it.positionInWindow(), it.size.toSize()) },
    )
}

/** Takes the pages' pictures for the cover that closes over them, where a cover may move at all. */
internal fun pictureLeftPages() {
    if (LeftPage.picture.drawn == null) return
    LeftPage.shots = pageViews.mapNotNull { page -> page.view?.let(::pictureOf)?.let { LeftPage.Shot(it, page.at) } }
}

/** A picture is seen only while it shrinks under a cover: more points than these to one of the view's take time and are not seen. */
private const val PICTURE_SCALE = 2.0

@OptIn(ExperimentalForeignApi::class)
private fun pictureOf(view: UIView): ImageBitmap? {
    if (view.window == null) return null
    val width = view.bounds.useContents { (size.width * PICTURE_SCALE).toInt() }
    val height = view.bounds.useContents { (size.height * PICTURE_SCALE).toInt() }
    if (width <= 0 || height <= 0) return null
    val pixels = ByteArray(width * height * 4)
    val drawn = pixels.usePinned { pinned ->
        val colours = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(
            pinned.addressOf(0), width.toULong(), height.toULong(), 8u, (width * 4).toULong(), colours,
            CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little,
        )
        CGColorSpaceRelease(colours)
        if (context == null) return@usePinned false
        CGContextTranslateCTM(context, 0.0, height.toDouble())
        CGContextScaleCTM(context, PICTURE_SCALE, -PICTURE_SCALE)
        UIGraphicsPushContext(context)
        val done = view.drawViewHierarchyInRect(view.bounds, afterScreenUpdates = false)
        UIGraphicsPopContext()
        CGContextRelease(context)
        done
    }
    if (!drawn) return null
    return Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL), pixels, width * 4).toComposeImageBitmap()
}
