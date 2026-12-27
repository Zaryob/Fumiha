package io.github.zaryob.fumiha.ios

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.ScreenEdges
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.state.UiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientationDidChangeNotification
import platform.UIKit.UIInterfaceOrientationLandscapeLeft
import platform.UIKit.UIUserInterfaceIdiomPhone
import platform.UIKit.UIWindowScene

/** What an iPhone's screen keeps the pages clear of, and what is left of it at the edges for them to colour. */
internal class PhoneScreen(val insets: WindowInsets, val edges: ScreenEdges)

/** Whether this is an iPhone; an iPad's window is never one, however small it is made. */
@Composable
internal fun isPhoneScreen(): Boolean {
    val window = LocalWindowLayout.current
    return UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPhone && window.isSpecified && window.isSmallScreen
}

/**
 * How an iPhone's pages are laid on its screen. Upright they stand clear of the clock and the home
 * bar. On its side a phone has little height, so the pages have all of it, and only the side with
 * the camera is kept free in full: the other needs no more than its round corners take.
 */
@Composable
internal fun phoneScreen(): PhoneScreen {
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val keyboard = WindowInsets.ime.getBottom(density)
    val left = safe.getLeft(density, LayoutDirection.Ltr)
    val right = safe.getRight(density, LayoutDirection.Ltr)
    val top = safe.getTop(density)
    val bottom = safe.getBottom(density)
    val lying = LocalWindowLayout.current.usesSideBar
    val cameraOnRight = cameraOnRight()
    return with(density) {
        val corner = CORNER_SIDE.roundToPx()
        val room = if (!lying) WindowInsets(left, top, right, bottom) else WindowInsets(
            left = if (cameraOnRight) minOf(left, corner) else left,
            top = 0,
            right = if (cameraOnRight) right else minOf(right, corner),
            bottom = keyboard,
        )
        PhoneScreen(
            room,
            ScreenEdges(
                left = room.getLeft(density, LayoutDirection.Ltr).toDp(),
                top = room.getTop(density).toDp(),
                right = room.getRight(density, LayoutDirection.Ltr).toDp(),
                // A keyboard stands on the edge itself; there is nothing left of it to colour.
                bottom = if (keyboard > 0) 0.dp else room.getBottom(density).toDp(),
                foot = if (lying && keyboard == 0) bottom.toDp() else 0.dp,
            ),
        )
    }
}

/** The side of a phone on its side that has no camera. */
private val CORNER_SIDE = 30.dp

/**
 * Whether a phone on its side has its camera on the right. Turning it over from one side to the
 * other changes neither the window's size nor its insets, so the turn itself is listened for.
 */
@Composable
private fun cameraOnRight(): Boolean {
    var onRight by remember { mutableStateOf(screenTurnedLeft()) }
    val scope = rememberCoroutineScope()
    // The window's own size says when the phone is stood up or laid down.
    LaunchedEffect(LocalWindowLayout.current.usesSideBar) { onRight = screenTurnedLeft() }
    DisposableEffect(Unit) {
        UIDevice.currentDevice.beginGeneratingDeviceOrientationNotifications()
        val watch = NSNotificationCenter.defaultCenter.addObserverForName(
            UIDeviceOrientationDidChangeNotification, null, NSOperationQueue.mainQueue,
        ) { _ ->
            // The screen follows the device a moment later, or not at all where its turning is locked.
            scope.launch { repeat(4) { delay(150); onRight = screenTurnedLeft() } }
        }
        onDispose {
            NSNotificationCenter.defaultCenter.removeObserver(watch)
            UIDevice.currentDevice.endGeneratingDeviceOrientationNotifications()
        }
    }
    return onRight
}

private fun screenTurnedLeft(): Boolean = UIApplication.sharedApplication.connectedScenes
    .firstNotNullOfOrNull { it as? UIWindowScene }?.interfaceOrientation == UIInterfaceOrientationLandscapeLeft

/** The clock and the signs beside it in white, where what lies under them is dark. */
@Composable
internal fun PhoneStatusText(light: Boolean) {
    LaunchedEffect(light) {
        NSNotificationCenter.defaultCenter.postNotificationName(STATUS_TEXT, `object` = null, userInfo = mapOf<Any?, Any?>("light" to light))
    }
}

/** The scene's root listens for this; see `FumihaSceneRoot`. */
private const val STATUS_TEXT = "FumihaStatusText"

/** Whether the cloth the open book's cover lies on asks for white writing. */
internal fun openingIsDark(state: UiState): Boolean = bookCloth(state.i("r.book")).color.luminance() < 0.5f

/**
 * Whether the open flowing book has yet to draw its first page. A book that opens at once never
 * says so, and one that says nothing for long is left to show whatever it has.
 */
@Composable
internal fun pageAwaited(controller: FumihaIosController, state: UiState): Boolean {
    val reading = state.s("screen") == "reader"
    val book = state.i("r.book")
    LaunchedEffect(reading) { if (!reading) controller.drawnBook = 0 }
    val due = reading && state.b("r.epub") && controller.drawnBook != book && !state.b("r.err") &&
        state.s("r.split").isEmpty() && !state.b("r.scrap.full")
    var shown by remember(book, due) { mutableStateOf(false) }
    LaunchedEffect(book, due) {
        if (!due) return@LaunchedEffect
        delay(AWAIT_QUIET_MS)
        shown = true
        delay(AWAIT_LONGEST_MS)
        shown = false
    }
    return due && shown
}

private const val AWAIT_QUIET_MS = 250L
private const val AWAIT_LONGEST_MS = 10_000L
