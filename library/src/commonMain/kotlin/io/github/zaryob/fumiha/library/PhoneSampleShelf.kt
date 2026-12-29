package io.github.zaryob.fumiha.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.data.SampleShelf
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The sample book of the guided tour, while the library has no other to show; null once it has. */
internal fun UiState.onlySample(): DemoBook? = books.singleOrNull()?.takeIf { it.sample && elsewhereShown.isEmpty() }

/** The library after the tour: its sample book, the notebook with the quote from it, and the way to a book of one's own. */
@Composable
internal fun PhoneSampleShelf(state: UiState, book: DemoBook) {
    val written = state.value("lib.sample") as? SampleShelf
    val notebook = written?.takeIf { it.quotes > 0 }?.let { at -> state.studyNotebooks().firstOrNull { it.id == at.notebook } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("home-sample")) {
        PhoneNow(book, state.color, sampleLine(written), stringResource(Res.string.phone_lib_sample_open), menu = true)
        if (written != null && notebook != null) {
            PhoneNotebookRow(notebook, pluralStringResource(Res.plurals.phone_lib_sample_quotes, written.quotes, written.quotes), "home-last-notebook")
        }
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, top = 28.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PhoneLibText(stringResource(Res.string.phone_lib_sample_title), 21, 27, FontWeight.Bold)
            PhoneLibText(stringResource(Res.string.phone_lib_sample_body), 15, 22, FontWeight.Normal)
            MirroredRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhoneButton(stringResource(Res.string.catalog_add_folder), "catalog:import", Modifier.weight(1f), icon = "folder")
                PhoneButton(stringResource(Res.string.phone_lib_pick_book), "catalog:openFile", Modifier.weight(1f), filled = true)
            }
        }
    }
}

/** That it is a sample, and what is marked in it. */
@Composable
private fun sampleLine(written: SampleShelf?): String {
    val name = stringResource(Res.string.phone_lib_sample)
    val highlights = written?.highlights ?: 0
    val notes = written?.notes ?: 0
    val marks = listOfNotNull(
        if (highlights > 0) pluralStringResource(Res.plurals.phone_lib_sample_highlights, highlights, highlights) else null,
        if (notes > 0) pluralStringResource(Res.plurals.phone_lib_sample_notes, notes, notes) else null,
    )
    return when (marks.size) {
        0 -> name
        1 -> "$name · ${marks[0]}"
        else -> name + " · " + stringResource(Res.string.phone_lib_sample_marks, marks[0], marks[1])
    }
}
