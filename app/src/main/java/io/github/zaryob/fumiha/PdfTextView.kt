package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PdfTextView(
    snapshot: PdfTextSnapshot, dispatch: (String) -> Unit, onPageDisplayed: ((View) -> Unit)?,
    renderFigure: suspend (PageBox) -> Bitmap?,
) {
    Dialog(onDismissRequest = { dispatch("closePdfText") }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        if (snapshot.content != null && onPageDisplayed != null) {
            val view = LocalView.current
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(view, snapshot.page, lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { onPageDisplayed(view.rootView) }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.tools_pdf_text_title), color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.tools_map_page, snapshot.page, snapshot.pages), color = Color.Black)
                    }
                    T(stringResource(R.string.tools_pdf_original), "closePdfText")
                }
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val result = snapshot.content
                    if (result != null && result.blocks.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            T(stringResource(R.string.tools_pdf_text_smaller), "pdfTextSize:-2", disabled = snapshot.fontSize <= 14)
                            T(stringResource(R.string.tools_pdf_text_larger), "pdfTextSize:2", disabled = snapshot.fontSize >= 32)
                            if (result.recognized && result.blocks.any { it.figure == null && it.bounds != null }) {
                                T(stringResource(R.string.tools_ocr_select), "pdfTextSelect")
                            }
                        }
                        Text(stringResource(if (result.recognized) R.string.tools_pdf_text_ocr else R.string.tools_pdf_text_embedded),
                            color = Color.Black, fontSize = 14.sp)
                        HorizontalDivider(color = Color.Black)
                        key(snapshot.page) {
                            if (result.blocks.none { it.figure != null }) {
                                Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                    SelectionContainer { ReflowedText(result.text, snapshot.fontSize) }
                                }
                            } else {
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
                        }
                    } else {
                        val message = when {
                            snapshot.failed -> R.string.tools_pdf_text_error
                            result == null -> R.string.tools_pdf_text_working
                            else -> R.string.tools_pdf_text_empty
                        }
                        Text(stringResource(message), color = Color.Black)
                        if (snapshot.failed) T(stringResource(R.string.tools_pdf_text_retry), "pdfText")
                    }
                }
                HorizontalDivider(color = Color.Black)
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(R.string.tools_pdf_text_previous), "pdfTextTurn:-1", Modifier.weight(1f),
                        disabled = snapshot.page == 1, icon = "left")
                    T(stringResource(R.string.tools_pdf_text_next), "pdfTextTurn:1", Modifier.weight(1f),
                        disabled = snapshot.page == snapshot.pages, icon = "right")
                }
            }
        }
    }
}

@Composable
private fun ReflowedText(text: String, fontSize: Int) {
    Text(text, color = Color.Black, fontSize = fontSize.sp, lineHeight = (fontSize * 1.45).sp)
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
    Box(Modifier.fillMaxWidth().aspectRatio((bounds.width / bounds.height).coerceIn(.25f, 6f)),
        contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(it.asImageBitmap(), stringResource(R.string.tools_pdf_figure), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}
