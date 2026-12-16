package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.reader.PdfTextDialog
import io.github.zaryob.fumiha.prototype.reader.ReflowedText
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.zaryob.fumiha.prototype.reader.PdfFigureBox
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.T
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PdfTextSnapshot(
    val page: Int,
    val pages: Int,
    val fontSize: Int,
    val content: PdfPageText? = null,
    val failed: Boolean = false,
)

@Composable
internal fun PdfTextView(
    snapshot: PdfTextSnapshot, dispatch: (String) -> Unit, onPageDisplayed: ((View) -> Unit)?,
    renderFigure: suspend (PageBox) -> Bitmap?,
) {
    val result = snapshot.content
    PdfTextDialog(
        snapshot.page, snapshot.pages, snapshot.fontSize, result?.text, result?.recognized == true,
        snapshot.failed, dispatch,
        canSelect = result?.recognized == true && result.blocks.any { it.figure == null && it.bounds != null },
        onDisplayed = {
            if (snapshot.content != null && onPageDisplayed != null) {
                val view = LocalView.current
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(view, snapshot.page, lifecycle) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { onPageDisplayed(view.rootView) }
                }
            }
        },
        figures = if (result == null || result.blocks.none { it.figure != null }) null else {
            @Composable {
                SelectionContainer {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(result.blocks) { block ->
                            val figure = block.figure
                            if (figure == null) ReflowedText(block.text, snapshot.fontSize)
                            else PdfFigure(figure, renderFigure)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun PdfFigure(bounds: PageBox, render: suspend (PageBox) -> Bitmap?) {
    val bitmap by produceState<Bitmap?>(null, bounds) {
        value = withContext(Dispatchers.IO) {
            try {
                render(bounds)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }
    PdfFigureBox(bounds.width / bounds.height, bitmap?.asImageBitmap())
}
