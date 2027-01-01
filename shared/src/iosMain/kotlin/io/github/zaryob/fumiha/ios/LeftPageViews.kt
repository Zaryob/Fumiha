package io.github.zaryob.fumiha.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.UIKitView
import io.github.zaryob.fumiha.core.ui.LeftPage
import io.github.zaryob.fumiha.reader.PageViews
import io.github.zaryob.fumiha.reader.placeInPicture
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextScaleCTM
import platform.CoreGraphics.CGContextTranslateCTM
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.UIKit.UIGraphicsGetCurrentContext
import platform.UIKit.UIGraphicsPopContext
import platform.UIKit.UIGraphicsPushContext
import platform.UIKit.UIView

/** A page's view on the screen and where it stands in the window. */
private class PageView {
    var view: UIView? = null
    var at = Rect.Zero
    val hold = PageHold()
}

/**
 * The view Compose has put a page into. Compose lets that view go with the page still in it, while the
 * page lives on for the next screen. VoiceOver, asking such a page where it stands, then went up into a
 * view that was half gone, and the app closed.
 */
internal class PageHold {
    private var holder: UIView? = null

    fun placed(view: UIView) {
        if (holder == null) holder = view.superview
    }

    /** Takes [view] out of the view it was put into here, unless it already stands somewhere else. */
    fun letGo(view: UIView) {
        if (holder != null && view.superview == holder) view.removeFromSuperview()
        holder = null
    }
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
        update = { view ->
            page.hold.placed(view)
            update(view)
        },
        onRelease = page.hold::letGo,
        modifier = modifier.onGloballyPositioned { page.at = Rect(it.positionInWindow(), it.size.toSize()) },
    )
}

/** Takes the pages' pictures for the cover that closes over them, where a cover may move at all. */
internal fun pictureLeftPages() {
    if (LeftPage.picture.drawn == null) return
    LeftPage.shots = pageViews.mapNotNull { page -> page.view?.let { pictureOf(it, PICTURE_SCALE) }?.let { LeftPage.Shot(it, page.at) } }
}

/**
 * The pages' views for the notebook that comes to the book's side: the page as it was goes into the
 * shared picture of the screen, which alone can lie under the notebook and over the page at once.
 */
internal class IosPageViews(private val platform: FumihaIosPlatform) : PageViews {
    override fun pictureWith(around: ImageBitmap, at: Offset): ImageBitmap? {
        val shots = pageViews.map { page ->
            val view = page.view ?: return null
            // The picture stands in for the page itself, so it has every pixel of the screen.
            placeInPicture(page.at, at) to (pictureOf(view, view.window?.screen?.scale ?: return null) ?: return null)
        }
        val whole = ImageBitmap(around.width, around.height)
        val canvas = Canvas(whole)
        val paint = Paint()
        for ((place, shot) in shots) canvas.drawImageRect(shot, dstOffset = place.topLeft, dstSize = place.size, paint = paint)
        canvas.drawImage(around, Offset.Zero, paint)
        // One that may still change is copied for every frame it is drawn in.
        whole.asSkiaBitmap().setImmutable()
        return whole
    }

    override suspend fun stand() {
        for (view in pageViews.mapNotNull { it.view }) suspendCancellableCoroutine { waiting ->
            platform.whenPageStands(view) { if (waiting.isActive) waiting.resume(Unit) }
        }
    }
}

/** A picture is seen only while it shrinks under a cover: more points than these to one of the view's take time and are not seen. */
private const val PICTURE_SCALE = 2.0

@OptIn(ExperimentalForeignApi::class)
internal fun pictureOf(view: UIView, scale: Double): ImageBitmap? {
    if (view.window == null) return null
    return pageBitmap(view, scale) {
        // The bitmap starts at zero. A scroll view's bounds already include its content offset.
        val target = view.bounds.useContents { CGRectMake(0.0, 0.0, size.width, size.height) }
        if (!view.drawViewHierarchyInRect(target, afterScreenUpdates = false)) {
            // PDFKit can report an incomplete hierarchy while a tile is being replaced.
            // The composited layer still holds the sheet the finger touched.
            val context = UIGraphicsGetCurrentContext() ?: return@pageBitmap false
            view.layer.renderInContext(context)
        }
        true
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun pageBitmap(view: UIView, scale: Double, draw: () -> Boolean): ImageBitmap? {
    val width = view.bounds.useContents { kotlin.math.round(size.width * scale).toInt() }
    val height = view.bounds.useContents { kotlin.math.round(size.height * scale).toInt() }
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
        CGContextScaleCTM(context, scale, -scale)
        UIGraphicsPushContext(context)
        try {
            draw()
        } finally {
            UIGraphicsPopContext()
            CGContextRelease(context)
        }
    }
    if (!drawn) return null
    return Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL), pixels, width * 4).toComposeImageBitmap()
}
