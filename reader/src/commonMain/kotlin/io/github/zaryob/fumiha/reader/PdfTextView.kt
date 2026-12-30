package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.sheetInk
import io.github.zaryob.fumiha.core.ui.sheetPaper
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import io.github.zaryob.fumiha.reader.resources.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.MirroredRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfTextDialog(
    page: Int, pages: Int, fontSize: Int, text: String?, recognized: Boolean, failed: Boolean,
    dispatch: (String) -> Unit, canSelect: Boolean = false, onDisplayed: @Composable () -> Unit = {},
    figures: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = { dispatch("closePdfText") }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        onDisplayed()
        Box(Modifier.fillMaxSize().background(sheetPaper()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.tools_pdf_text_title), color = sheetInk(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(Res.string.tools_map_page, page, pages), color = sheetInk())
                    }
                    T(stringResource(Res.string.tools_pdf_original), "closePdfText")
                }
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!text.isNullOrBlank() || figures != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            T(stringResource(Res.string.tools_pdf_text_smaller), "pdfTextSize:-2", disabled = fontSize <= 14)
                            T(stringResource(Res.string.tools_pdf_text_larger), "pdfTextSize:2", disabled = fontSize >= 32)
                            if (canSelect) {
                                T(stringResource(Res.string.tools_ocr_select), "pdfTextSelect")
                            }
                        }
                        Text(stringResource(if (recognized) Res.string.tools_pdf_text_ocr else Res.string.tools_pdf_text_embedded),
                            color = sheetInk(), fontSize = 14.sp)
                        HorizontalDivider(color = sheetInk())
                        key(page) {
                            if (figures == null) {
                                Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                    SelectionContainer { ReflowedText(text.orEmpty(), fontSize) }
                                }
                            } else {
                                figures()
                            }
                        }
                    } else {
                        val message = when {
                            failed -> Res.string.tools_pdf_text_error
                            text == null -> Res.string.tools_pdf_text_working
                            else -> Res.string.tools_pdf_text_empty
                        }
                        Text(stringResource(message), color = sheetInk())
                        if (failed) T(stringResource(Res.string.tools_pdf_text_retry), "pdfText")
                    }
                }
                HorizontalDivider(color = sheetInk())
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(Res.string.tools_pdf_text_previous), "pdfTextTurn:-1", Modifier.weight(1f),
                        disabled = page == 1, icon = "left")
                    T(stringResource(Res.string.tools_pdf_text_next), "pdfTextTurn:1", Modifier.weight(1f),
                        disabled = page == pages, icon = "right")
                }
            }
        }
    }
}

@Composable
fun ReflowedText(text: String, fontSize: Int) {
    Text(text, color = sheetInk(), fontSize = fontSize.sp, lineHeight = (fontSize * 1.45).sp)
}

@Composable
fun PdfFigureBox(aspectRatio: Float, bitmap: ImageBitmap?) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(aspectRatio.coerceIn(0.25f, 6f)),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                it,
                stringResource(Res.string.tools_pdf_figure),
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                colorFilter = io.github.zaryob.fumiha.core.ui.pictureFilter,
            )
        }
    }
}
