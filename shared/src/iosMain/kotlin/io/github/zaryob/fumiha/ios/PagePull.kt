package io.github.zaryob.fumiha.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.CurlPageView
import io.github.zaryob.fumiha.reader.LocalPageCurl
import io.github.zaryob.fumiha.reader.PageInkPicture
import io.github.zaryob.fumiha.state.pdfSpread
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIImage
import platform.UIKit.UIRectFill
import platform.UIKit.UIView
import kotlin.coroutines.resume

/**
 * How far in from the window's left edge a finger is the way back's and never the page's. It is so
 * whether or not anything is open to go back from, which [FumihaIosController.canEdgeBack] settles:
 * with nothing to close, the same drag is a swipe and turns the page when the finger lifts.
 */
private val BACK_EDGE = 20.dp

/** How long a page that is slow to be drawn is waited for, under the one that was read. */
private const val PAGE_COMES_MS = 4000L

/**
 * Lets the page of [reader]'s book, the system's [view], curl as a sheet of paper: hands the sheet the
 * view's picture, and [reader] the sheet, for the touches that reach the view and not Compose.
 */
@Composable
internal fun PageFollowsFinger(reader: FumihaIosController, pdf: Boolean, view: () -> UIView?) {
    val curl = LocalPageCurl.current
    val density = LocalDensity.current
    DisposableEffect(curl, reader, density, pdf) {
        reader.pageCurl = curl
        curl?.pageView = CurlPageView(
            picture = { over -> view()?.let { pagePicture(it, density.density, over) } },
            drawn = {
                view()?.let { page ->
                    withTimeoutOrNull(PAGE_COMES_MS) {
                        suspendCancellableCoroutine { waiting ->
                            reader.platform.readerPageDrawn(page) { if (waiting.isActive) waiting.resume(Unit) }
                        }
                    }
                }
            },
            keepsForBack = { at -> reader.pageOrigin.x + at.x < with(density) { BACK_EDGE.toPx() } },
            preview = if (!pdf) null else { delta ->
                view()?.let { reader.pdfPreview(it, delta, density.density.toDouble()) }
            },
        )
        onDispose { if (reader.pageCurl === curl) reader.pageCurl = null }
    }
}

@OptIn(ExperimentalForeignApi::class)
private suspend fun FumihaIosController.pdfPreview(view: UIView, delta: Int, scale: Double): ImageBitmap? {
    val step = if (state.pdfSpread()) 2 else 1
    val page = linkedPageTarget(delta) ?: (state.i("r.page", 1) + delta * step)
    val image = suspendCancellableCoroutine<UIImage?> { waiting ->
        platform.pdfPreview(view, page.coerceAtLeast(1)) { if (waiting.isActive) waiting.resume(it) }
    } ?: return null
    // Use the same centred viewport as the live page, including the margins around a cropped sheet.
    return pageBitmap(view, scale) {
        val frame = view.bounds.useContents { CGRectMake(0.0, 0.0, size.width, size.height) }
        view.backgroundColor?.setFill()
        UIRectFill(frame)
        val x = view.bounds.useContents { size.width } - image.size.useContents { width }
        // The live scroll view opens a sheet taller than the viewport at its top.
        val y = (view.bounds.useContents { size.height } - image.size.useContents { height }).coerceAtLeast(0.0)
        image.drawAtPoint(CGPointMake(x / 2, y / 2))
        true
    }?.also { it.asSkiaBitmap().setImmutable() }
}

/** A finger has come down on the page's view. */
fun FumihaIosController.pageTouched() {
    pageCurl?.touched()
}

fun FumihaIosController.preparePdfTurn() {
    pageCurl?.prepareNativeTurn { PageInkPicture.currentBitmap() }
}

/** Whether a finger that came down at [fromX], [fromY] and is at [x], [y], in pixels of the page, would take it. */
fun FumihaIosController.pageMayBePulled(fromX: Float, fromY: Float, x: Float, y: Float): Boolean =
    pageCurl?.mayGrab(Offset(fromX, fromY), Offset(x, y)) == true

/** That finger takes the page, which is [height] pixels high; [at] is the time in milliseconds. */
fun FumihaIosController.pagePulled(fromX: Float, fromY: Float, x: Float, y: Float, height: Float, at: Long) {
    pageCurl?.grab(Offset(fromX, fromY), Offset(x, y), at, height)
}

/** The finger that took the page is at [x], [y]. */
fun FumihaIosController.pagePullMoved(x: Float, y: Float, at: Long) {
    pageCurl?.move(Offset(x, y), at)
}

/** The finger has lifted: the page goes on over, or falls back. */
fun FumihaIosController.pagePullReleased(at: Long) {
    pageCurl?.release(at)
}

/** The finger was taken away, by a second one or by the system: the page falls back. */
fun FumihaIosController.pagePullDropped() {
    pageCurl?.letFall()
}

/**
 * The page in [host] with [over] laid on it, [scale] pixels to a point. Only the view that shows the
 * page is pictured, the lowest one in sight: what lies over it in [host] is a cover that is on its way
 * out, in the page's old colour or with the page before, and would be turned over with the sheet.
 */
private fun pagePicture(host: UIView, scale: Float, over: List<ImageBitmap>): ImageBitmap? {
    val shown = host.subviews.firstOrNull { it is UIView && !it.hidden } as? UIView ?: return null
    val page = pictureOf(shown, scale.toDouble()) ?: return null
    val whole = if (over.isEmpty()) page else ImageBitmap(page.width, page.height).also { whole ->
        val canvas = Canvas(whole)
        for (part in listOf(page) + over) canvas.drawImage(part, Offset.Zero, Paint())
    }
    // One that may still change is copied for every frame it is drawn in.
    whole.asSkiaBitmap().setImmutable()
    return whole
}
