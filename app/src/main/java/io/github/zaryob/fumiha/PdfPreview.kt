package io.github.zaryob.fumiha

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.ui.T
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PdfPreview(document: PdfDocument, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val grid = state.i("r.pdf.grid")
    val side = if (grid == 4) 2 else 3
    val total = document.timeline.pages
    val batch = ((state.i("r.pdf.previewPage", 1) - 1) / grid).coerceIn(0, (total - 1) / grid)
    val first = batch * grid + 1
    val last = minOf(first + grid - 1, total)
    val pages = remember(first, last) { (first..last).toList() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Each visible thumbnail is rendered on demand with a small, bounded bitmap.
    val images by produceState(emptyMap<Int, PdfFrame>(), lifecycle, document, first, grid) {
        value = emptyMap()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            value = withContext(Dispatchers.IO) {
                buildMap {
                    for (page in pages) {
                        val frame = try {
                            document.render(PdfViewport(page, 230, 306, "fit", 1f, 0, 0))
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            null
                        }
                        if (frame != null) put(page, frame)
                    }
                }
            }
        }
    }
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            T("Geri", "back")
            Text(stringResource(R.string.tools_preview_range, first, last, total))
            T("Önceki", "turn:-1", disabled = batch == 0)
            T("Sonraki", "turn:1", disabled = last == total)
        }
        repeat(side) { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(side) { column ->
                    val page = first + row * side + column
                    if (page > last) Spacer(Modifier.weight(1f))
                    else Column(Modifier.weight(1f).border(1.dp, Color.Black).clickable { dispatch("previewJump:$page") }) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            images[page]?.let { frame ->
                                val image = remember(frame) { frame.bitmap.asImageBitmap() }
                                Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) { Text(page.toString()) }
                    }
                }
            }
        }
    }
}
