package io.github.zaryob.fumiha.prototype.reader

import android.os.Build
import android.text.format.DateUtils
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.zaryob.fumiha.engine.InkSample

fun formatRelativeDayTime(epochMillis: Long): String = DateUtils.getRelativeTimeSpanString(
    epochMillis,
    System.currentTimeMillis(),
    DateUtils.DAY_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE,
).toString()

@Composable
internal fun rememberNotebookStrokeDrawer(): DrawScope.(
    kind: String,
    color: String,
    width: Float,
    samples: List<InkSample>,
    colorScreen: Boolean,
    sheetWidth: Float,
    sheetHeight: Float,
) -> Unit {
    val renderer = LocalNativeStrokeRenderer.current
    return remember(renderer) {
        { kind, color, width, samples, colorScreen, sheetWidth, sheetHeight ->
            drawNotebookInk(kind, color, width, samples, colorScreen, renderer, sheetWidth, sheetHeight)
        }
    }
}

/**
 * A menu over the notebook, in a window of its own. Android shows the bars it hides whenever such
 * a window takes the focus, over the page and the notebook's own bottom row; the menu asks for
 * them hidden as the notebook's window under it does.
 */
@Composable
internal fun NotebookPopup(
    alignment: Alignment = Alignment.TopStart,
    offset: IntOffset,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val host = LocalView.current
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        val menu = LocalView.current
        DisposableEffect(menu) {
            hideBarsAsUnder(host, menu.rootView)
            onDispose {}
        }
        content()
    }
}

private fun hideBarsAsUnder(host: View, menu: View) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val shown = host.rootWindowInsets?.isVisible(WindowInsets.Type.systemBars()) ?: true
        if (shown) return
        menu.windowInsetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    } else {
        @Suppress("DEPRECATION")
        menu.systemUiVisibility = host.rootView.systemUiVisibility
    }
}
