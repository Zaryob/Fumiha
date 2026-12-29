package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.pageTextSave
import org.jetbrains.compose.resources.stringResource

/** The sizes a text box on the page is written in. */
internal val pageTextSizes = listOf(12, 16, 22, 28)

/** What the sheet's own button is called: a new box is added, one that is on the page already is saved. */
internal fun pageTextDeed(editIndex: Int): String = if (editIndex >= 0) "Kaydet" else "Ekle"

/**
 * The text box of a book's page, on a phone: a sheet over the keyboard with the words, their size and
 * the button that puts them on the page. The page stays in sight above it and takes no touch meanwhile.
 */
@Composable
internal fun PhoneTextBoxSheet(state: UiState, modifier: Modifier = Modifier) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val words = state.s("r.pen.textDraft.text")
    val size = state.i("r.pen.textDraft.size", 16)
    val field = remember { FocusRequester() }
    val line = Accent
    // The keyboard comes with the sheet: there is nothing else to do on it before words are typed.
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    Box(modifier.fillMaxSize().consumeBackgroundTaps().registerOverlayBounds("inkTextBox"), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().imePadding().risenEdge().background(Paper).consumeBackgroundTaps().padding(bottom = roundCornerRoom())
                .testTag("phone-text-box"),
        ) {
            PhoneSheetHead(stringResource(Res.string.reader_pen_textbox)) { dispatch("inkTextClose") }
            ReaderField(
                value = words,
                onChange = { dispatch("inkTextDraft:$it") },
                label = stringResource(Res.string.reader_pen_textbox_hint),
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().heightIn(min = 52.dp, max = 132.dp).focusRequester(field),
                singleLine = false,
                ground = Modifier.background(PaperTint).drawBehind { footLine(line, 3.dp) },
            )
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val sizeLabel = stringResource(Res.string.reader_pen_textbox_size)
                Row(Modifier.weight(2f).height(52.dp).border(1.dp, HairlineStrong).semantics { contentDescription = sizeLabel }) {
                    pageTextSizes.forEach { one ->
                        val chosen = one == size
                        Box(
                            Modifier.weight(1f).fillMaxHeight().drawBehind { if (chosen) footLine(line, 3.dp) }.semantics { selected = chosen }
                                .testTag("phone-text-size-$one").phoneTap(role = Role.RadioButton) { dispatch("inkTextSize:$one") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$one", color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont,
                                fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium)
                        }
                    }
                }
                PhoneNotebookButton(tr(pageTextDeed(state.i("r.pen.textDraft.editIndex", -1))), Modifier.weight(1f).testTag("phone-text-add"), filled = true,
                    enabled = words.isNotBlank()) { dispatch(state.pageTextSave()) }
            }
        }
    }
}
