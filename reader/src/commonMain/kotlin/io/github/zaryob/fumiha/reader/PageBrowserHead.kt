package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.sheetInk
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.tools_close
import io.github.zaryob.fumiha.reader.resources.tools_map_single_page
import io.github.zaryob.fumiha.reader.resources.tools_pdf_browser
import io.github.zaryob.fumiha.reader.resources.tools_pdf_browser_columns
import io.github.zaryob.fumiha.reader.resources.tools_pdf_browser_jump
import io.github.zaryob.fumiha.reader.resources.tools_pdf_browser_page_number
import io.github.zaryob.fumiha.reader.resources.tools_preview_range
import org.jetbrains.compose.resources.stringResource

/**
 * What stands over a book's pages laid out small to choose from: the heading with the way out,
 * how many columns there are, a page number to go to, and which pages are in view of how many.
 * [close] is the action that leaves the pages for the one being read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageBrowserHead(columns: Int, first: Int, last: Int, pages: Int, close: String, dispatch: (String) -> Unit) {
    CompositionLocalProvider(LocalDispatch provides dispatch) {
        Column(Modifier.fillMaxWidth().testTag("page-browser-head"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.tools_pdf_browser), Modifier.weight(1f), color = sheetInk(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                T(stringResource(Res.string.tools_close), close)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T(stringResource(Res.string.tools_pdf_browser_columns, 2), "pdfPreviewColumns:4", selected = columns == 2, horizontalPadding = 9.dp)
                T(stringResource(Res.string.tools_pdf_browser_columns, 3), "pdfPreviewColumns:9", selected = columns == 3, horizontalPadding = 9.dp)
                PageBrowserNumber(pages) { dispatch("pdfPreviewScroll:$it") }
            }
            Text(stringResource(Res.string.tools_preview_range, first, last, pages), color = sheetInk(), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            HorizontalDivider(color = sheetInk())
        }
    }
}

/** The name under one of the small pages. */
@Composable
fun pageBrowserPageName(page: Int): String = stringResource(Res.string.tools_map_single_page, page)

/** A page number typed in, and the button that brings that page into view among the small ones. */
@Composable
private fun PageBrowserNumber(pages: Int, onJump: (Int) -> Unit) {
    var input by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val label = stringResource(Res.string.tools_pdf_browser_page_number)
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
                .testTag("page-browser-number").semantics { contentDescription = label },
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
                .testTag("page-browser-jump")
                .clickable(enabled = enabled, role = Role.Button, onClick = ::submit).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(Res.string.tools_pdf_browser_jump), color = if (enabled) sheetInk() else Color.Gray, fontSize = 14.sp)
        }
    }
}
