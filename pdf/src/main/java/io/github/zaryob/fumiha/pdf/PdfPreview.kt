package io.github.zaryob.fumiha.pdf

import io.github.zaryob.fumiha.reader.R as ReaderR
import android.graphics.Bitmap
import io.github.zaryob.fumiha.core.ui.sheetInk
import io.github.zaryob.fumiha.core.ui.sheetPaper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.tabletLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbnailWorker = Dispatchers.IO.limitedParallelism(1)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfPreview(
    document: FixedPageDocument,
    state: UiState,
    modifier: Modifier,
    dispatch: (String) -> Unit,
    onFirstVisible: (Int) -> Unit,
) {
    val grid = state.i("r.pdf.grid")
    val columns = if (grid == 4) 2 else 3
    val pages = document.timeline.pages
    val original = state.i("r.page").coerceIn(1, pages)
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = original - 1)
    val visiblePages by remember(gridState) {
        derivedStateOf { gridState.layoutInfo.visibleItemsInfo.mapTo(mutableSetOf()) { it.index + 1 } }
    }
    val request = state.i("r.pdf.previewTarget")
    val focusPage = state.i("r.pdf.previewFocus")
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val onScroll by rememberUpdatedState(onFirstVisible)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex + 1 }.collect { onScroll(it) }
    }
    LaunchedEffect(request, pages) {
        if (request in 1..pages) {
            gridState.scrollToItem(request - 1)
            dispatch("pdfPreviewArrived:$request")
        }
    }

    Column(modifier.fillMaxSize().imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.tools_pdf_browser), Modifier.weight(1f), color = sheetInk(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            T(stringResource(ReaderR.string.tools_close), "back")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            T(stringResource(R.string.tools_pdf_browser_columns, 2), "pdfPreviewColumns:4", selected = columns == 2, horizontalPadding = 9.dp)
            T(stringResource(R.string.tools_pdf_browser_columns, 3), "pdfPreviewColumns:9", selected = columns == 3, horizontalPadding = 9.dp)
            PageBrowserSearch(pages) { dispatch("pdfPreviewScroll:$it") }
        }
        val first = visiblePages.minOrNull() ?: original
        val last = visiblePages.maxOrNull() ?: original
        Text(stringResource(R.string.tools_preview_range, first, last, pages), color = sheetInk())
        HorizontalDivider(color = sheetInk())
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(pages, key = { it + 1 }) { index ->
                val page = index + 1
                PdfThumbnail(document, page, started && page in visiblePages, page == original, page == focusPage) {
                    dispatch("previewJump:$page")
                }
            }
        }
    }
}

@Composable
private fun PageBrowserSearch(pages: Int, onJump: (Int) -> Unit) {
    var input by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.tools_pdf_browser_page_number)
    fun submit() {
        val page = input.toIntOrNull()?.takeIf { it in 1..pages } ?: return
        onJump(page)
        input = ""
        focus.clearFocus()
    }
    // A field and a button are grey planes on a tablet, as they are on its other screens.
    val tablet = tabletLayout()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicTextField(
            value = input,
            onValueChange = { text -> if (text.length <= pages.toString().length && text.all(Char::isDigit)) input = text },
            modifier = Modifier.widthIn(min = 62.dp, max = 85.dp)
                .then(if (tablet) Modifier.background(PaperTint) else Modifier.border(1.dp, sheetInk())).padding(8.dp)
                .semantics { contentDescription = label },
            singleLine = true,
            textStyle = TextStyle(color = sheetInk(), fontSize = 16.sp),
            cursorBrush = SolidColor(sheetInk()),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { submit() }),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (input.isEmpty()) Text(label, fontSize = 13.sp, color = sheetInk(), maxLines = 1)
                    inner()
                }
            },
        )
        val enabled = input.toIntOrNull() in 1..pages
        Box(
            Modifier.heightIn(min = 48.dp)
                .then(if (tablet && enabled) Modifier.background(PaperTint) else Modifier.border(1.dp, if (enabled) sheetInk() else Color.Gray))
                .clickable(enabled = enabled, role = Role.Button, onClick = ::submit).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.tools_pdf_browser_jump), color = if (enabled) sheetInk() else Color.Gray)
        }
    }
}

@Composable
private fun PdfThumbnail(document: FixedPageDocument, page: Int, visible: Boolean, current: Boolean, target: Boolean, onOpen: () -> Unit) {
    val bitmap by produceState<Bitmap?>(null, document, page, visible) {
        if (!visible || value != null) return@produceState
        value = withContext(thumbnailWorker) {
            try {
                document.thumbnail(page)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }
    val positionLabel = when {
        target -> stringResource(R.string.tools_pdf_browser_target)
        current -> stringResource(R.string.tools_pdf_browser_current)
        else -> null
    }
    val border = when {
        target -> 4.dp
        current -> 2.dp
        else -> 1.dp
    }
    // A page's frame is grey on a tablet, a shade darker round the page being read; the page looked for keeps its black one.
    val frame = if (target || !tabletLayout()) sheetInk() else if (current) HairlineStrong else Hairline
    Column(
        Modifier.fillMaxWidth().border(border, frame).clickable(role = Role.Button, onClick = onOpen)
            .semantics {
                if (target) selected = true
                if (positionLabel != null) stateDescription = positionLabel
            }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f), contentAlignment = Alignment.Center) {
            bitmap?.let { image ->
                val framed = remember(image) { image.asImageBitmap() }
                Image(framed, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        Text(
            stringResource(R.string.tools_map_single_page, page),
            Modifier.fillMaxWidth().background(if (target) sheetInk() else sheetPaper()).padding(horizontal = 4.dp, vertical = 3.dp),
            color = if (target) sheetPaper() else sheetInk(),
            fontWeight = if (target || current) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
