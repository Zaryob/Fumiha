package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.sheetInk
import io.github.zaryob.fumiha.core.ui.sheetPaper
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.BlackSlider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import org.jetbrains.compose.resources.stringResource
import io.github.zaryob.fumiha.reader.resources.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.LocalDispatch

enum class PdfOcrMode { AUTO, SINGLE, SPREAD }

data class PdfOcrSnapshot(
    val currentPage: Int,
    val pageCount: Int,
    val searchable: List<IntRange>? = null,
    val coverageFailed: Boolean = false,
    val run: PdfOcrRun? = null,
    val preview: ImageBitmap? = null,
)

data class PdfOcrRun(
    val total: Int,
    val completed: Int = 0,
    val cached: Int = 0,
    val recognized: Int = 0,
    val empty: Int = 0,
    val failures: Int = 0,
    val running: Boolean = true,
    val stopping: Boolean = false,
)

@Composable
fun PdfOcrView(snapshot: PdfOcrSnapshot, dispatch: (String) -> Unit) {
    var first by rememberSaveable { mutableStateOf(snapshot.currentPage.toString()) }
    var last by rememberSaveable { mutableStateOf(snapshot.currentPage.toString()) }
    var mode by rememberSaveable { mutableStateOf(PdfOcrMode.AUTO) }
    var division by rememberSaveable { mutableStateOf(50f) }
    var force by rememberSaveable { mutableStateOf(false) }
    val firstPage = first.toIntOrNull()
    val lastPage = last.toIntOrNull()
    val valid = firstPage != null && lastPage != null && firstPage in 1..lastPage && lastPage <= snapshot.pageCount
    val run = snapshot.run
    val running = run?.running == true
    Dialog(onDismissRequest = { dispatch("closePdfOcr") }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        if (selectionMenuIsSheet()) {
            PhoneScanPage(snapshot, dispatch)
            return@Dialog
        }
        val focus = LocalFocusManager.current
        Box(Modifier.fillMaxSize().background(sheetPaper()).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.tools_ocr_title), Modifier.weight(1f), color = sheetInk(),
                        fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    T(stringResource(Res.string.tools_ocr_close), "closePdfOcr")
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompositionLocalProvider(LocalDispatch provides { action ->
                        focus.clearFocus()
                        dispatch(action)
                    }) {
                        T(
                            stringResource(Res.string.tools_ocr_scan_page),
                            "pdfOcrStart:${snapshot.currentPage}:${snapshot.currentPage}:${mode.name}:${division.toInt()}:$force",
                            primary = true,
                            disabled = running,
                        )
                    }
                    Text(stringResource(Res.string.tools_ocr_range_help, snapshot.pageCount), color = sheetInk())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OcrPageField(first, { first = it }, stringResource(Res.string.tools_ocr_first), !running, Modifier.weight(1f))
                        OcrPageField(last, { last = it }, stringResource(Res.string.tools_ocr_last), !running, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            PdfOcrMode.AUTO to Res.string.tools_ocr_auto,
                            PdfOcrMode.SINGLE to Res.string.tools_ocr_single,
                            PdfOcrMode.SPREAD to Res.string.tools_ocr_spread,
                        ).forEach { (option, label) ->
                            CompositionLocalProvider(LocalDispatch provides { mode = option }) {
                                T(stringResource(label), "ocrMode", selected = mode == option, disabled = running)
                            }
                        }
                    }
                    if (mode == PdfOcrMode.SPREAD) {
                        val percent = division.toInt()
                        Text(stringResource(Res.string.tools_ocr_division, percent))
                        snapshot.preview?.takeIf { firstPage == snapshot.currentPage && firstPage == lastPage }?.let { page ->
                            BoxWithConstraints(Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(page.width.toFloat() / page.height)) {
                                val left = maxWidth * (division / 100f)
                                Image(page, contentDescription = null, modifier = Modifier.fillMaxSize())
                                Box(Modifier.offset(x = left).fillMaxHeight().width(2.dp).background(sheetInk()))
                            }
                        }
                        // The same slider as everywhere else in the reader; it holds still while reading runs.
                        BlackSlider(division.toDouble(), 20.0, 80.0, 1.0, stringResource(Res.string.tools_ocr_division, percent),
                            Modifier.fillMaxWidth(),
                            onValueChange = { if (!running) division = it.toFloat() },
                            onValueCommit = { value -> if (!running && value != null) division = value.toFloat() })
                    }
                    CompositionLocalProvider(LocalDispatch provides { force = !force }) {
                        T(stringResource(Res.string.tools_ocr_rescan), "ocrRescan", selected = force, disabled = running)
                    }
                    if (running) {
                        T(stringResource(Res.string.tools_ocr_stop), "pdfOcrStop", disabled = run.stopping)
                    } else {
                        CompositionLocalProvider(LocalDispatch provides { action ->
                            focus.clearFocus()
                            dispatch(action)
                        }) {
                            T(stringResource(Res.string.tools_ocr_start), "pdfOcrStart:$firstPage:$lastPage:${mode.name}:${division.toInt()}:$force", disabled = !valid)
                        }
                    }
                    if (run != null) {
                        val status = when {
                            run.stopping -> Res.string.tools_ocr_stopping
                            run.running -> Res.string.tools_ocr_processing
                            run.completed < run.total -> Res.string.tools_ocr_stopped
                            else -> Res.string.tools_ocr_finished
                        }
                        Text(stringResource(status, run.completed, run.total), color = sheetInk())
                        if (run.completed > 0) {
                            Text(stringResource(Res.string.tools_ocr_counts, run.recognized, run.cached, run.empty), color = sheetInk())
                        }
                        if (!run.running && run.empty > 0 && run.recognized == 0 && run.cached == 0) {
                            Text(stringResource(Res.string.tools_ocr_empty_page), color = sheetInk(), fontWeight = FontWeight.Medium)
                        }
                        if (run.failures > 0) Text(stringResource(Res.string.tools_ocr_failures, run.failures), color = sheetInk())
                        if (!run.running && (run.recognized > 0 || run.cached > 0)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompositionLocalProvider(LocalDispatch provides { action ->
                                    dispatch("closePdfOcr")
                                    dispatch(action)
                                }) {
                                    T(stringResource(Res.string.tools_ocr_view_text), "pdfText")
                                    T(stringResource(Res.string.tools_ocr_search_book), "find")
                                }
                                T(stringResource(Res.string.tools_ocr_go_to_page), "closePdfOcr")
                            }
                        }
                    }
                    HorizontalDivider(color = sheetInk())
                    Text(stringResource(Res.string.tools_ocr_coverage_native),
                        color = sheetInk())
                    val coverage = snapshot.searchable
                    Text(when {
                        running || coverage == null && !snapshot.coverageFailed -> stringResource(Res.string.tools_ocr_coverage_loading)
                        snapshot.coverageFailed -> stringResource(Res.string.tools_ocr_coverage_failed)
                        coverage.isNullOrEmpty() -> stringResource(Res.string.tools_ocr_coverage_none)
                        else -> stringResource(Res.string.tools_ocr_coverage_pages, coverage.joinToString(", ") { range ->
                            if (range.first == range.last) range.first.toString() else "${range.first}–${range.last}"
                        })
                    }, color = sheetInk())
                }
            }
        }
    }
}

@Composable
private fun OcrPageField(value: String, change: (String) -> Unit, label: String, enabled: Boolean, modifier: Modifier) {
    // On a tablet the box is a grey plane, and its name at the edge lies on a strip of the page.
    val plane = enabled && tabletLayout()
    val ground = sheetPaper()
    val touches = remember { MutableInteractionSource() }
    val named = plane && (value.isNotEmpty() || touches.collectIsFocusedAsState().value)
    OutlinedTextField(value, { updated -> if (updated.all(Char::isDigit)) change(updated) }, modifier,
        enabled = enabled, singleLine = true, interactionSource = touches,
        label = { Text(label, if (named) Modifier.drawBehind {
            val room = 4.dp.toPx()
            drawRect(ground, Offset(-room, 0f), Size(size.width + 2 * room, size.height))
        } else Modifier) },
        colors = if (plane) OutlinedTextFieldDefaults.colors(
            focusedContainerColor = PaperTint, unfocusedContainerColor = PaperTint,
            focusedBorderColor = Accent, unfocusedBorderColor = Color.Transparent,
        ) else OutlinedTextFieldDefaults.colors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}
