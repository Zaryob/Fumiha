package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.EInkCellLine
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/*
 * The signs at the start of the line under a page on a tablet: "Menu" under a book, and under a
 * notebook the way out and its menu. Each is written in the dark shade of its own cloth.
 */

/** Between the menu's sign and what the line says after it. */
internal val MenuMarkGap = 22.dp

/** The narrowest notebook page whose line has room for its signs in words. */
private val WordsFrom = 480.dp

/** Where the way out under a notebook's page leads. */
internal enum class NotebookExit { Notebooks, Library, Book, Before, Beside }

/**
 * Where leaving the notebook leads from [placement]: beside a book it shuts the notebook alone, over
 * a book it goes back to that book, and on its own screen to what it was opened from. Null where the
 * line has no way out: in a window of its own and beside another notebook.
 */
internal fun notebookExit(state: UiState, placement: String): NotebookExit? = when (placement) {
    "split" -> NotebookExit.Beside
    "overlay" -> NotebookExit.Book
    "full" -> if (state.b("notes.fromShelf")) NotebookExit.Notebooks else when (state.strings("stack").lastOrNull()) {
        null, "library" -> NotebookExit.Library
        "reader" -> NotebookExit.Book
        else -> NotebookExit.Before
    }
    else -> null
}

/** What the way out asks for. */
internal fun notebookExitAction(exit: NotebookExit, state: UiState, placement: String): String =
    if (exit == NotebookExit.Beside) sideCloseAction(state) else notebookLeaveAction(placement)

/** Whether the signs under a notebook's page are written out: never beside a book, nor on a page of [width] too narrow for them. */
internal fun notebookSignsInWords(exit: NotebookExit, width: Dp): Boolean = exit != NotebookExit.Beside && width >= WordsFrom

/** Three lines and, with [word], the menu's name beside them. */
@Composable
internal fun MenuMark(colour: Color, modifier: Modifier = Modifier, word: Boolean = true) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp, 14.dp)) {
            for (y in listOf(2f, 7f, 12f)) {
                drawLine(colour, Offset(1.dp.toPx(), y.dp.toPx()), Offset(17.dp.toPx(), y.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
        if (word) SignWord(tr("Menü"), colour)
    }

/** The way out at the start of a notebook's line. */
@Composable
internal fun NotebookExitButton(exit: NotebookExit, words: Boolean, colour: Color, onClick: () -> Unit) {
    val word = when (exit) {
        NotebookExit.Notebooks -> stringResource(Res.string.scrap_notebooks)
        NotebookExit.Library -> tr("Kitaplık")
        NotebookExit.Book -> stringResource(Res.string.scrap_back_to_book)
        NotebookExit.Before -> stringResource(Res.string.scrap_back)
        NotebookExit.Beside -> stringResource(Res.string.scrap_close_notebook)
    }
    val spoken = if (exit == NotebookExit.Notebooks) stringResource(Res.string.scrap_back_to_notebooks) else word
    Row(
        Modifier.footSign(spoken, "scrapbook-exit", onClick)
            .padding(start = if (words) 16.dp else 8.dp, end = if (words) 10.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon("back", Modifier.size(20.dp), colour)
        if (words) SignWord(word, colour)
    }
}

/** The notebook's menu, after its name. */
@Composable
internal fun NotebookMenuButton(words: Boolean, colour: Color, onClick: () -> Unit) {
    Row(
        Modifier.footSign(stringResource(Res.string.scrap_menu), "scrapbook-menu-mark", onClick).padding(horizontal = if (words) 16.dp else 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { MenuMark(colour, word = words) }
    // On e-ink a line parts each sign from the one before it; the last is closed the same way.
    if (LocalEInk.current) Box(Modifier.width(EInkCellLine).height(NotebookStatusHeight).background(Ink))
}

/** One sign of the line as a button of the line's full height; on e-ink it is one of the line's cells. */
@Composable
private fun Modifier.footSign(spoken: String, tag: String, onClick: () -> Unit): Modifier =
    height(NotebookStatusHeight).widthIn(min = eInkTouchSize(0.dp)).testTag(tag).semantics { contentDescription = spoken }
        .eInkCell(paper = null)
        .clickable(role = Role.Button, interactionSource = null, indication = eInkPress(), onClick = onClick)

@Composable
private fun SignWord(text: String, colour: Color) =
    Text(text, color = colour, fontSize = stripTextSize(14), lineHeight = stripTextSize(18), fontWeight = buttonWeight(FontWeight.SemiBold),
        fontFamily = UiFont, maxLines = 1, softWrap = false)
