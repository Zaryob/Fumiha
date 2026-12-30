package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.library.resources.*

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.DAILY_GOAL_DEFAULT
import io.github.zaryob.fumiha.state.DAILY_GOAL_MAX
import io.github.zaryob.fumiha.state.DAILY_GOAL_MIN
import io.github.zaryob.fumiha.state.DAILY_GOAL_STEP
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.showsDayHighlight
import io.github.zaryob.fumiha.state.screenSleepMinutes
import io.github.zaryob.fumiha.state.screenStay
import io.github.zaryob.fumiha.state.screenStayMinutes
import io.github.zaryob.fumiha.state.CatalogNoteKind
import io.github.zaryob.fumiha.state.CatalogNoteResult
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.CatalogReadingStats
import io.github.zaryob.fumiha.state.DictionarySource
import io.github.zaryob.fumiha.core.ui.EmptyState
import io.github.zaryob.fumiha.core.ui.EmptyStateWidth
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.ClothEdge
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Control
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.touchSize
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.Toggle
import io.github.zaryob.fumiha.core.ui.UpperLabel
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.tr

private data class SampleNote(val book: Int, val page: Int, val style: String, val quote: String, val note: String = "")

private val notes = listOf(
    SampleNote(0, 28, "Gri dolgu", "Kâğıt, defalarca açılıp katlanmaktan yumuşamış, köşeleri aşınmıştı.", "Mektup motifi ilk kez burada."),
    SampleNote(0, 104, "Düz çizgi", "Şehir, uzun bir uykudan uyanmaya çalışan yorgun bir ihtiyar gibi sessizdi."),
    SampleNote(9, 61, "Çerçeve", "Mai bir gecenin siyah bir sabaha döndüğü yerde durdu.", "Başlığın açıklaması."),
    SampleNote(24, 12, "Dalgalı çizgi", "Sabah kalktığında kendine şunu söyle: bugün de insanlarla karşılaşacağım."),
    SampleNote(17, 3, "Düz çizgi", "Sürtünme katsayısı hızın karesiyle değil, kendisiyle orantılıdır.", "Tezde alıntıla (denklem 12)."),
)

@Composable
internal fun SearchScreen(state: UiState, modifier: Modifier) {
    val query = state.s("q.text")
    val terms = remember(query) { query.trim().split(Regex("\\s+")).filter(String::isNotEmpty) }
    // A phone searches everything at once; a foldable opened out starts from the books again.
    val tab = state.s("q.tab", "books").let { if (it == SEARCH_ALL) "books" else it }
    Column(modifier.fillMaxSize().imePadding()) {
        LibraryHeader("Ara")
        Column(
            Modifier.fillMaxWidth().bottomRule(1.dp).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QueryField("q.text", query, "Aranacak metni yaz")
            SettingOptions(
                "q.tab",
                tab,
                listOf(
                    "books" to tr("Belgeler"),
                    "notes" to tr("İşaretler"),
                    "notebooks" to tr("Defterler"),
                ),
                Modifier.fillMaxWidth(),
            )
        }
        Column(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            when (tab) {
                "books" -> {
                    val books = state.books + state.elsewhereShown
                    val found = remember(books, terms) {
                        books.filter { book ->
                            val searchable = "${book.t} ${book.a} ${book.series} ${book.tags.joinToString(" ")} ${book.filename} ${book.f}"
                            terms.all { searchable.contains(it, ignoreCase = true) }
                        }
                    }
                    if (found.isEmpty()) SearchNothing(query, "books", tr("Eşleşen kitap yok."))
                    if (state.catalog != null) LazyColumn {
                        items(found, key = { it.id }) { BookListRow(it, state.color, search = true) }
                    } else found.take(11).forEach { BookListRow(it, state.color, search = true) }
                }
                "notebooks" -> {
                    if (state.catalog != null) {
                        CatalogNotebookResults(state)
                    } else {
                        val found = remember(state, terms) {
                            state.studyNotebooks().filter { nb ->
                                terms.all { nb.title.contains(it, ignoreCase = true) }
                            }
                        }
                        if (found.isEmpty()) SearchNothing(query, "notebooks", stringResource(Res.string.lib_search_empty_notebooks))
                        found.forEach { nb ->
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = 72.dp).bottomRule(1.dp)
                                    .action("noteOpen:${nb.id}").padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                LibraryText(nb.title, size = 17, bold = true, serif = true)
                                LibraryText(pluralStringResource(Res.plurals.lib_home_notebook_items, nb.count, nb.count))
                            }
                        }
                    }
                }
                else -> if (state.catalog != null) {
                    CatalogNoteResults(state)
                } else {
                    val found = notes.filter { note -> terms.all { "${note.quote} ${note.note}".contains(it, ignoreCase = true) } }
                    if (found.isEmpty()) SearchNothing(query, "notes", tr("Eşleşen vurgu veya not yok."))
                    found.forEach { note ->
                        val bookTitle = state.books.firstOrNull { it.id == note.book }?.t.orEmpty()
                        Column(
                            Modifier.fillMaxWidth().height(104.dp).bottomRule(1.dp).action("open:${note.book}")
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            LibraryText(stringResource(Res.string.lib_note_meta, bookTitle, note.page, tr(note.style)))
                            LibraryText(stringResource(Res.string.lib_quote, note.quote), size = 16, bold = true, quote = true)
                            if (note.note.isNotEmpty()) LibraryText(stringResource(Res.string.lib_note, note.note))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogNotebookResults(state: UiState) {
    val results = state.list("q.notebooks").filterIsInstance<Map<*, *>>()
    if (results.isEmpty()) {
        SearchNothing(state.s("q.text"), "notebooks", stringResource(Res.string.lib_search_empty_notebooks))
        return
    }
    LazyColumn {
        items(results, key = { "${it["noteId"]}-${it["scrapPage"]}-${it["itemId"]}" }) { hit ->
            val noteId = hit["noteId"]?.toString().orEmpty()
            val title = hit["title"]?.toString().orEmpty()
            val scrapPage = (hit["scrapPage"] as? Number)?.toInt() ?: 0
            val itemId = hit["itemId"]?.toString().orEmpty()
            val snippet = hit["snippet"]?.toString().orEmpty()
            val bookTitle = hit["bookTitle"]?.toString().orEmpty()
            val subtitle = listOfNotNull(
                title.takeIf { it.isNotBlank() },
                "Sayfa ${scrapPage + 1}",
                bookTitle.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Column(
                Modifier.fillMaxWidth().heightIn(min = 84.dp).bottomRule(1.dp)
                    .action("scrapToastOpen:$noteId:$scrapPage:$itemId")
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                LibraryText(subtitle, maxLines = 2)
                if (snippet.isNotBlank()) {
                    LibraryText(snippet, size = 16, bold = true, quote = true, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun CatalogNoteResults(state: UiState) {
    val results = state.list("q.notes").filterIsInstance<CatalogNoteResult>()
    when (state.s("q.notesStatus")) {
        "busy" -> LibraryEmpty(stringResource(Res.string.lib_note_searching))
        "error" -> LibraryEmpty(stringResource(Res.string.lib_note_search_error))
        else -> if (results.isEmpty()) SearchNothing(state.s("q.text"), "notes", tr("Eşleşen vurgu veya not yok."))
    }
    val books = remember(state.books) { state.books.associateBy { it.id } }
    LazyColumn {
        items(results, key = { it.id }) { result ->
            val book = books[result.book] ?: return@items
            val kind = stringResource(when (result.kind) {
                CatalogNoteKind.HIGHLIGHT -> Res.string.lib_note_highlight
                CatalogNoteKind.UNDERLINE -> Res.string.lib_note_underline
                CatalogNoteKind.NOTEBOOK -> Res.string.lib_note_notebook
            })
            val page = result.page
            val location = if (page == null) "${book.t} · $kind" else stringResource(
                if (book.fixed) Res.string.lib_note_meta else Res.string.lib_note_epub_meta, book.t, page, kind,
            )
            Column(
                Modifier.fillMaxWidth().heightIn(min = 88.dp).bottomRule(1.dp).action("openNote:${result.id}")
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                LibraryText(location, maxLines = 2)
                if (result.quote.isNotBlank()) LibraryText(stringResource(Res.string.lib_quote, result.quote),
                    size = 16, bold = true, quote = true, maxLines = 2)
                if (result.note.isNotBlank()) LibraryText(result.note, maxLines = 3)
            }
        }
    }
}

@Composable
internal fun StatsScreen(state: UiState, modifier: Modifier) {
    val live = state.catalog != null
    val stats = state.value("readingStats") as? CatalogReadingStats
    val phone = live && phonePages()
    if (live && stats == null) {
        Column(modifier.fillMaxSize()) {
            if (phone) PhoneHead(tr("Okuma istatistiği")) else LibraryHeader("Okuma istatistiği")
            when {
                !phone && tabletLayout() && state.b("readingStatsError") -> StatsNotRead()
                // A phone keeps its line, with the way to read the statistics again under it.
                phone && state.b("readingStatsError") -> PhoneSaying(
                    stringResource(Res.string.lib_stats_error), "", Modifier.fillMaxSize(),
                ) { PhoneBigButton(stringResource(Res.string.lib_stats_retry), "statsRetry", Modifier.padding(top = 10.dp).fillMaxWidth()) }
                else -> LibraryEmpty(stringResource(if (state.b("readingStatsError")) Res.string.lib_stats_error else Res.string.lib_stats_loading))
            }
        }
        return
    }
    val labels = listOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
    val dailyMinutes = stats?.daysMillis?.map { it / 60_000 } ?: listOf(35L, 62L, 0L, 48L, 20L, 95L, 42L)
    val maxMinutes = dailyMinutes.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val days = labels.zip(dailyMinutes)
    val period = state.s("stats", "week").let { if (it in listOf("today", "week", "total")) it else "week" }
    val perBook = if (stats == null) state.recent.take(6).mapIndexed { index, book ->
        book to ((12 - index * 2) * 60L + (index * 17) % 60) * 60_000L
    } else {
        val books = (state.books + state.elsewhere).associateBy { it.id }
        // The books follow the chosen span, as the summary above them does.
        val millis = when (period) {
            "today" -> stats.todayBooksMillis
            "week" -> stats.weekBooksMillis
            else -> stats.booksMillis
        }
        millis.entries.sortedByDescending { it.value }
            .mapNotNull { (id, duration) -> books[id]?.let { it to duration } }.take(6)
    }
    val goalMinutes = state.i("opt.goal", DAILY_GOAL_DEFAULT).coerceIn(DAILY_GOAL_MIN, DAILY_GOAL_MAX)
    val todayMinutes = ((stats?.todayMillis ?: (42 * 60_000L)) / 60_000L).toInt().coerceAtLeast(0)
    if (phone && stats != null) {
        if (stats.totalMillis == 0L && perBook.isEmpty()) return PhoneStatsEmpty(state, modifier)
        val sum = durationText(when (period) {
            "today" -> stats.todayMillis
            "total" -> stats.totalMillis
            else -> stats.daysMillis.sum()
        })
        return PhoneStats(state, modifier, period, sum, days, todayMinutes, perBook)
    }
    Column(modifier.fillMaxSize()) {
        LibraryHeader("Okuma istatistiği")
        if (live && (stats?.totalMillis ?: 0L) == 0L && perBook.isEmpty()) {
            if (tabletLayout()) {
                // The goal can be set before anything is read; the rest of the page says what will come.
                Box(Modifier.fillMaxWidth().padding(start = 20.dp, top = 20.dp, end = 20.dp)) {
                    DailyGoalCard(todayMinutes = 0, goalMinutes = goalMinutes)
                }
                StatsNothingRead(Modifier.weight(1f))
                return
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DailyGoalCard(todayMinutes = 0, goalMinutes = goalMinutes)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LibraryEmpty(stringResource(Res.string.lib_stats_empty))
                }
            }
            return
        }
        val content = Modifier.weight(1f).fillMaxWidth().clipToBounds()
        Column(
            (if (live) content.verticalScroll(rememberScrollState()) else content).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SettingOptions(
                "stats",
                period,
                listOf(
                    "today" to stringResource(Res.string.lib_stats_today),
                    "week" to stringResource(Res.string.lib_stats_week),
                    "total" to stringResource(Res.string.lib_stats_all),
                ),
                Modifier.fillMaxWidth(),
            )
            val summary = when (period) {
                "today" -> stringResource(Res.string.lib_stats_today) to durationText(stats?.todayMillis ?: 42 * 60_000L)
                "total" -> stringResource(Res.string.lib_stats_all) to durationText(stats?.totalMillis ?: 128 * 3_600_000L)
                else -> stringResource(Res.string.lib_stats_week) to durationText(stats?.daysMillis?.sum() ?: 302 * 60_000L)
            }
            val finished = bookCount(state.finishedBooks)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(summary, "Bitirilen" to finished).forEach { (label, value) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .figureCard()
                            .padding(16.dp),
                    ) {
                        LibraryText(tr(label))
                        Spacer(Modifier.height(6.dp))
                        LibraryText(value, size = 28, bold = true, serif = true)
                    }
                }
            }
            DailyGoalCard(todayMinutes = todayMinutes, goalMinutes = goalMinutes)
            Column {
                UpperLabel("Günlük okuma süresi (dakika)")
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().height(190.dp).bottomRule(1.dp)
                        .padding(start = 6.dp, end = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    days.forEach { (day, minutes) ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LibraryText(minutes.toString(), bold = true)
                            if (minutes > 0) {
                                Box(Modifier.height((minutes * 136f / maxMinutes).coerceIn(4f, 136f).dp).fillMaxWidth().background(measureColour()))
                            } else {
                                Spacer(Modifier.height(0.dp))
                            }
                            LibraryText(tr(day), bold = true)
                        }
                    }
                }
            }
            Column {
                UpperLabel("Kitap başına süre")
                perBook.forEach { (book, duration) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).bottomRule(1.dp).padding(top = 6.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            LibraryText(book.t, bold = true)
                            val bookMeta = listOfNotNull(
                                book.a.takeIf { it.isNotBlank() },
                                stringResource(Res.string.lib_percent, book.p),
                            ).joinToString(" · ")
                            LibraryText(bookMeta)
                        }
                        LibraryText(durationText(duration), bold = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyGoalCard(todayMinutes: Int, goalMinutes: Int) {
    val fraction = (todayMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f)
    val percent = (fraction * 100f).toInt()
    val canDec = goalMinutes > DAILY_GOAL_MIN
    val canInc = goalMinutes < DAILY_GOAL_MAX
    val decValue = (goalMinutes - DAILY_GOAL_STEP).coerceAtLeast(DAILY_GOAL_MIN)
    val incValue = (goalMinutes + DAILY_GOAL_STEP).coerceAtMost(DAILY_GOAL_MAX)
    val decLabel = stringResource(Res.string.lib_stats_goal_decrease)
    val incLabel = stringResource(Res.string.lib_stats_goal_increase)
    val progressLabel = buildString {
        append(stringResource(Res.string.lib_stats_goal_progress, todayMinutes, goalMinutes, percent))
        if (todayMinutes >= goalMinutes) {
            append(" · ")
            append(stringResource(Res.string.lib_stats_goal_done))
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .figureCard()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LibraryText(stringResource(Res.string.lib_stats_goal), bold = true)
                LibraryText(progressLabel)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .width(touchSize(36.dp))
                        .height(touchSize(36.dp))
                        .stepButton(canDec)
                        .action("set:opt.goal:$decValue", enabled = canDec)
                        .semantics { contentDescription = decLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    LibraryText("−", size = 18, bold = true, color = if (canDec) Ink else InkTertiary)
                }
                LibraryText(
                    stringResource(Res.string.lib_minutes, goalMinutes),
                    bold = true,
                    serif = true,
                )
                Box(
                    Modifier
                        .width(touchSize(36.dp))
                        .height(touchSize(36.dp))
                        .stepButton(canInc)
                        .action("set:opt.goal:$incValue", enabled = canInc)
                        .semantics { contentDescription = incLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    LibraryText("+", size = 18, bold = true, color = if (canInc) Ink else InkTertiary)
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .measureGround(),
        ) {
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(measureColour()),
                )
            }
        }
    }
}

@Composable
internal fun durationText(millis: Long): String {
    val minutes = millis / 60_000L
    return when {
        millis in 1L..<60_000L -> stringResource(Res.string.lib_stats_seconds, (millis / 1000L).coerceAtLeast(1))
        minutes < 60 -> stringResource(Res.string.lib_minutes, minutes)
        minutes % 60 == 0L -> stringResource(Res.string.lib_hours, minutes / 60)
        else -> stringResource(Res.string.lib_hours_minutes, minutes / 60, minutes % 60)
    }
}

/** The main libraries Fumiha is built on, as listed under About; the full list is in the notices. */
internal val usedLibraries = if (libraryOnIos) listOf(
    "Compose Multiplatform" to "Apache-2.0",
    "Kotlin ve kotlinx" to "Apache-2.0",
    "Schibsted Grotesk" to "OFL-1.1",
) else listOf(
    "Readium Kotlin Toolkit" to "BSD-3-Clause",
    "Onyx BOOX SDK" to "BSD-3-Clause",
    "Google ML Kit" to "ML Kit Hizmet Şartları",
    "Jetpack Compose ve AndroidX" to "Apache-2.0",
    "Kotlin ve kotlinx" to "Apache-2.0",
    "OkHttp, Okio ve Retrofit" to "Apache-2.0",
    "RxJava" to "Apache-2.0",
    "Apache Commons" to "Apache-2.0",
    "Guava" to "Apache-2.0",
    "MMKV" to "BSD-3-Clause",
    "jsoup" to "MIT",
    "XZ for Java" to "0BSD",
    "HiddenApiBypass" to "Apache-2.0",
    "Schibsted Grotesk" to "OFL-1.1",
)

private data class SettingsCategory(val label: String, val entries: List<SettingEntry>)

private data class SettingEntry(
    val label: String,
    val help: String = "",
    val control: SettingControl? = null,
    val scoped: Boolean = false,
    /** Words that open a group and name no setting. */
    val intro: Boolean = false,
    /** The row a tablet puts the news of what it started under. */
    val news: Boolean = false,
)

private sealed interface SettingControl {
    data class Button(val label: String, val action: String) : SettingControl
    data class Buttons(val buttons: List<Pair<String, String>>) : SettingControl
    /** [on] is given where the setting has not been chosen yet and what it is then is not off. */
    data class Switch(val path: String, val on: Boolean? = null) : SettingControl
    data class Options(val path: String, val values: List<Pair<String, String>>) : SettingControl
    /** Choices that each do something of their own, where one path's values are not enough. */
    data class Choices(val choices: List<Choice>) : SettingControl
    data class Number(val path: String, val min: Double, val max: Double, val step: Double) : SettingControl
}

private fun button(label: String, action: String) = SettingControl.Button(label, action)
private fun toggle(path: String) = SettingControl.Switch(path)
private fun options(path: String, vararg choices: Pair<String, String>) = SettingControl.Options(path, choices.toList())
private fun number(path: String, min: Double, max: Double, step: Double) = SettingControl.Number(path, min, max, step)

/** The device voice is stored as a marker; naming it here keeps it in the app's current language. */
@Composable
internal fun voiceLabel(state: UiState): String {
    val stored = state.s("r.voice.name")
    return when {
        stored == "device" -> tr("Cihaz sesi")
        stored.isEmpty() -> tr("Otomatik")
        else -> stored
    }
}

@Composable
private fun profileCategory(state: UiState) = SettingsCategory(
    stringResource(Res.string.lib_profile_title),
    listOf(
        SettingEntry(
            state.s("profile.name").ifBlank { stringResource(Res.string.lib_profile_reader) },
            stringResource(Res.string.lib_profile_settings_help),
            button(tr("Aç"), "go:profile"),
        ),
    ),
)

/**
 * Whether the "Removed books" row belongs here: only a library that hides its books has books to
 * bring back. A reader whose removal is final must not be offered a button that does nothing.
 */
/** Whether motion and page-turn animation settings apply to the current screen. */
internal fun showsMotionSettings(eInk: Boolean): Boolean = !eInk

internal fun showsRemovedBooks(catalog: CatalogView?): Boolean = catalog?.removeDeletesBook != true

/** Whether the sleep timer is honoured here; a platform that leaves sleeping to the system shows no row. */
internal fun showsSleepTimer(catalog: CatalogView?): Boolean = catalog?.supportsSleepTimer != false

/** Whether the volume keys can turn pages here; where they cannot, their rows are not shown. */
internal fun showsVolumeKeys(catalog: CatalogView?): Boolean = catalog?.supportsVolumeKeys != false

@Composable
private fun settingsCategories(state: UiState): List<SettingsCategory> = if (state.catalog != null) listOf(
    profileCategory(state),
    SettingsCategory("Kitaplık", buildList {
        add(SettingEntry("Tarama yolları", control = button(stringResource(Res.string.catalog_add_folder), "catalog:import")))
        state.catalog?.sources.orEmpty().forEach { source ->
            add(SettingEntry(source.name, bookCount(source.bookCount), button(tr("Kaldır"), "catalog:removeSource:${source.uri}")))
        }
        add(SettingEntry(stringResource(Res.string.catalog_open_book_file),
            control = button(stringResource(Res.string.catalog_choose_book_file), "catalog:openFile")))
        add(SettingEntry(stringResource(Res.string.catalog_calibre), control = button(stringResource(Res.string.catalog_browse), "openCalibre")))
        add(SettingEntry("Kitaplığı yenile", control = button("Yenile", "catalog:refresh")))
        add(SettingEntry("Açılışta klasörleri tara", control = toggle("opt.autoScan")))
        // Only a library that hides its books has books to bring back; a reader whose removal is
        // final must not be offered a button that does nothing.
        if (showsRemovedBooks(state.catalog)) {
            add(SettingEntry("Kaldırılan kitaplar", control = button("Geri getir", "catalog:restore")))
        }
    }),
    SettingsCategory("Okuma görünümü", listOf(
        SettingEntry("Yazı boyutu", tr("Okuma panelindeki ayarla aynıdır"), number("r.f.size", 12.0, 36.0, 1.0)),
        SettingEntry("Satır aralığı", control = number("r.f.line", 1.0, 2.2, 0.05)),
        SettingEntry("Heceleme", control = toggle("r.a.hyph")),
        SettingEntry("Yayıncı stilini yok say", control = toggle("r.a.nopub")),
        SettingEntry("Yazı tipi klasörü", state.s("r.f.customName").ifEmpty { "TTF / OTF" }, button("Seç", "importFont")),
    )),
    SettingsCategory("Dokunma ve tuşlar", buildList {
        add(SettingEntry("El tercihi", tr("Tüm yerleşimi ve dokunma bölgelerini aynalar"), options("hand", "left" to "Sol el", "right" to "Sağ el")))
        add(SettingEntry(
            "Dokunma bölgeleri",
            stringResource(Res.string.lib_zones_help, tr(zonePresetLabels.getValue(state.s("zp", "classic")))),
            button("Düzenle", "go:zones"),
        ))
        if (showsVolumeKeys(state.catalog)) {
            add(SettingEntry("Ses tuşları sayfa çevirir", control = toggle("opt.volKeys")))
            add(SettingEntry(stringResource(Res.string.catalog_reverse_volume_keys), control = toggle("opt.invKeys")))
        }
        add(SettingEntry(
            stringResource(Res.string.catalog_exit_confirm),
            stringResource(Res.string.catalog_exit_confirm_help),
            toggle("opt.exitConfirm"),
        ))
    }),
    SettingsCategory("Ekran ve yenileme", buildList {
        add(SettingEntry(
            "Düğme etiketleri",
            tr("Kapalıyken bilinen eylemler yalnız ikonla gösterilir; uzun basınca adı görünür"),
            options("labels", "auto" to "Yalnız ikon", "all" to "İkon + etiket"),
        ))
        // What only an e-ink panel has is asked only of one. Colour switched off is still offered back.
        val eInk = state.b("r.epd")
        if (eInk || state.b("opt.eink") || !state.color) add(SettingEntry("Renkli e-ink", tr("Cihazdan algılanır; kalem, vurgu ve kapak renklerini açar"), toggle("color")))
        if (eInk) add(SettingEntry("Yenileme modu", tr("Kalite ile hız arasında"), options("r.rf.mode", "normal" to "Normal", "regal" to "Kalite (Regal)", "fast" to "Hızlı")))
        if (eInk) add(SettingEntry(
            "Tam yenileme sıklığı",
            tr("Kaç sayfada bir"),
            options("r.rf.every", "0" to stringResource(Res.string.catalog_device_refresh_default), "1" to "1", "3" to "3", "5" to "5",
                "10" to "10", "20" to "20", "30" to "30", "50" to "50"),
        ))
        // A phone has one choice of three in the place of the switch and the timer: the two said
        // one thing between them, and the timer did nothing while the switch was off.
        val phone = phoneLayout()
        val oneChoice = phone && showsSleepTimer(state.catalog)
        if (oneChoice) {
            val stay = state.screenStay()
            val minutes = state.screenStayMinutes()
            add(SettingEntry("Okurken ekran ne zaman kapansın", control = SettingControl.Choices(listOf(
                Choice(tr("Cihazın süresi"), "screenStay:device", stay == "device"),
                Choice(tr("Hep açık"), "screenStay:always", stay == "always"),
                Choice(tr("$minutes dk"), "screenStay:$minutes", stay == "$minutes"),
            ))))
            // The times to pick from stand under the choice once it is a time.
            if (stay != "device" && stay != "always") add(SettingEntry("Süre", control = SettingControl.Choices(
                screenSleepMinutes.filter { it > 0 }.map { Choice(tr("$it dk"), "screenStay:$it", it == minutes) },
            )))
        } else add(SettingEntry(
            "Okurken ekranı açık tut",
            tr(if (state.b("opt.awakeRefused")) "Cihaz ekranı açık tutmaya izin vermiyor" else "Kitap açıkken ekran kendiliğinden kararmaz"),
            toggle("opt.awake"),
        ))
        if (state.b("opt.awakeRefused")) add(SettingEntry(
            stringResource(Res.string.catalog_sleep_allow), stringResource(Res.string.catalog_sleep_allow_note),
            button(stringResource(Res.string.catalog_sleep_allow_button), "sleepAllow"),
        ))
        val motionSettings = showsMotionSettings(eInk || state.b("opt.eink") || LocalEInk.current)
        if (motionSettings) {
            add(SettingEntry("Hareketi azalt", tr("Geçişler ve kayan öğeler durur. E-ink ekranda hareket zaten kapalıdır."), toggle("opt.reduceMotion")))
        }
        // An e-ink reader of another make is not known by itself, so its owner says so here.
        if (!eInk && !libraryOnIos) {
            add(SettingEntry(stringResource(Res.string.lib_eink_screen), stringResource(Res.string.lib_eink_screen_note), toggle("opt.eink")))
        }
        if (motionSettings) {
            add(SettingEntry(
                "Sayfa çevirme hareketi",
                control = options("r.turnAnim", "none" to tr("Yok"), "slide" to tr("Kaydır"), "curl" to tr("Kıvır")),
            ))
        }
        // A row is only shown where the timer is honoured.
        if (showsSleepTimer(state.catalog) && !oneChoice) {
            add(SettingEntry(
                "Uyku zamanlayıcısı",
                // The time is the limit of keeping the screen on: with that off it does nothing, and the row says so.
                tr(if (state.b("opt.awake", true)) "Bu süre boyunca dokunulmazsa ışık söner ve cihaz uykuya bırakılır"
                    else "“Okurken ekranı açık tut” kapalıyken bu süre işlemez; ekran cihazın kendi süresinde kapanır"),
                options("opt.sleep", *screenSleepMinutes.map { "$it" to if (it == 0) "Kapalı" else "$it dk" }.toTypedArray()),
            ))
        }
        add(SettingEntry("Durum çubuğu", tr("Saat, pil, bölüm, ilerleme, kalan süre"), toggle("r.status")))
        // A phone's status bar leaves the clock and the battery out until they are asked for.
        if (phoneLayout()) {
            add(SettingEntry("Saat ve pil", tr("Durum çubuğunda ve okuma menüsünde görünür"), toggle("r.statusClock")))
        }
        add(SettingEntry("Hızlı çubuk", tr("Kalem, silgi, hareketler ve en çok 10 kısayol"), toggle("r.quick")))
        add(SettingEntry(
            "Hızlı çubuk düğmeleri",
            pluralStringResource(Res.plurals.lib_shortcut_count, state.strings("r.qb").size, state.strings("r.qb").size),
            button("Düzenle", "go:qbset"),
        ))
    }),
    SettingsCategory("Sesli okuma", listOf(
        SettingEntry("Hız", control = number("r.speed", 0.5, 3.0, 0.1)),
        SettingEntry("Ses", voiceLabel(state), button("Değiştir", "ttsVoices")),
    )),
    SettingsCategory("Sözlük ve notlar", buildList {
        add(SettingEntry(stringResource(Res.string.catalog_dictionary), stringResource(Res.string.catalog_dictionary_help),
            button(stringResource(Res.string.catalog_add_dictionary), "importDictionary"), news = true))
        val sources = state.list("dictionarySources").filterIsInstance<DictionarySource>()
        when {
            state.b("dictionarySourcesError") -> add(SettingEntry(stringResource(Res.string.catalog_dictionary_list_error)))
            state.value("dictionarySources") == null -> add(SettingEntry(stringResource(Res.string.catalog_dictionary_loading)))
            sources.isEmpty() -> add(SettingEntry(stringResource(Res.string.catalog_dictionary_empty)))
            else -> {
                // Removing deletes every definition, so the row asks again in place before it does.
                val pending = (state.value("dictionaryPendingRemoval") as? DictionarySource)?.id
                val removing = state.b("dictionaryRemoving")
                sources.forEach { source ->
                    add(when {
                        removing -> SettingEntry(source.name, stringResource(Res.string.catalog_dictionary_removing))
                        pending == source.id -> SettingEntry(source.name, stringResource(Res.string.catalog_dictionary_remove_question),
                            SettingControl.Buttons(listOf(
                                stringResource(Res.string.catalog_dictionary_remove_cancel) to "dictionaryRemoveCancel",
                                stringResource(Res.string.catalog_dictionary_remove_confirm) to "dictionaryRemoveConfirm",
                            )))
                        else -> SettingEntry(source.name, control = button(stringResource(Res.string.catalog_dictionary_remove), "dictionaryRemoveRequest:${source.id}"))
                    })
                }
            }
        }
        add(SettingEntry(stringResource(Res.string.phone_day_highlight), stringResource(Res.string.phone_day_highlight_note),
            SettingControl.Switch("opt.dayHighlight", state.showsDayHighlight(phone = phoneLayout(), eInk = LocalEInk.current))))
        add(SettingEntry("Dışa aktarma biçimi", tr("Vurgu ve notlar"), options("opt.exp", "pdf" to "PDF", "md" to "Markdown", "txt" to "Düz metin")))
        add(SettingEntry(
            stringResource(Res.string.catalog_export_folder),
            control = options(
                "opt.expFolder",
                "ask" to stringResource(Res.string.catalog_export_folder_ask),
                "notes" to stringResource(Res.string.catalog_export_folder_notes),
                "beside" to stringResource(Res.string.catalog_export_folder_beside),
            ),
        ))
        add(SettingEntry(stringResource(Res.string.catalog_export_include_chapter), control = toggle("opt.expChapter")))
        add(SettingEntry(stringResource(Res.string.catalog_export_include_time), control = toggle("opt.expTime")))
        add(SettingEntry(stringResource(Res.string.catalog_export_include_page), control = toggle("opt.expPage")))
    }),
    SettingsCategory(stringResource(Res.string.catalog_backup_category), listOf(
        SettingEntry(stringResource(Res.string.catalog_export_backup), stringResource(Res.string.catalog_backup_contents),
            button(stringResource(Res.string.catalog_save_backup_file), "catalog:exportBackup")),
        SettingEntry(stringResource(Res.string.catalog_restore_backup), stringResource(Res.string.catalog_backup_restore_help),
            button(stringResource(Res.string.catalog_choose_book_file), "catalog:restoreBackup")),
    )),
) + syncCategories(state) + listOf(
    SettingsCategory("Hakkında", listOf(
        SettingEntry(
            stringResource(Res.string.catalog_tour_title),
            stringResource(Res.string.catalog_tour_hint),
            button(stringResource(Res.string.catalog_tour_action), "tour"),
        ),
        SettingEntry("Sürüm", "Fumiha ${state.catalog?.appVersion?.ifEmpty { "0.1.0" }}"),
        SettingEntry("Lisans", "GNU General Public License v3.0", button("Oku", "showLicenses:fumiha")),
    ) + usedLibraries.map { (name, licence) -> SettingEntry(name, tr(licence)) } + listOf(
        SettingEntry("Lisanslar", tr("Açık kaynak bildirimleri"), button("Göster", "showLicenses:thirdParty")),
    )),
) else listOf(
    profileCategory(state),
    SettingsCategory(
        "Kitaplık",
        listOf(
            SettingEntry("Tarama yolları", tr("/Kitaplar, /İndirilenler"), button("Değiştir", "stub:Klasör seçici açılır")),
            SettingEntry("Açılışta klasörleri tara", control = toggle("opt.autoScan")),
            SettingEntry("Kitaplığı yenile", tr("Son tarama: bugün 09:14"), button("Yenile", "stub:Tarama arka planda başladı")),
            SettingEntry("Kapakları yeniden oluştur", control = button("Oluştur", "stub:Kapaklar yeniden oluşturuluyor")),
            SettingEntry("Serbest kaydırma", tr("Kapalıyken liste ve ızgaralar sayfalıdır"), toggle("opt.freeScroll")),
            SettingEntry("Kaldırılan kitaplar", tr("3 kitap gizli"), button("Geri getir", "stub:Gizli kitaplar geri getirildi")),
        ),
    ),
    SettingsCategory(
        "Okuma görünümü",
        listOf(
            SettingEntry("Yazı boyutu", tr("Okuma panelindeki ayarla aynıdır"), number("r.f.size", 12.0, 36.0, 1.0), scoped = true),
            SettingEntry("Satır aralığı", control = number("r.f.line", 1.0, 2.2, 0.05), scoped = true),
            SettingEntry("Heceleme", control = toggle("r.a.hyph"), scoped = true),
            SettingEntry("Yayıncı stilini yok say", control = toggle("r.a.nopub"), scoped = true),
            SettingEntry("Yazı tipi klasörü", tr("/Fonts · 3 yazı tipi (TTF/OTF)"), button("Seç", "stub:Klasör seçici açılır")),
        ),
    ),
    SettingsCategory(
        "Dokunma ve tuşlar",
        listOf(
            SettingEntry("El tercihi", tr("Tüm yerleşimi ve dokunma bölgelerini aynalar"), options("hand", "left" to "Sol el", "right" to "Sağ el")),
            SettingEntry(
                "Dokunma bölgeleri",
                stringResource(Res.string.lib_zones_help, tr(zonePresetLabels.getValue(state.s("zp", "classic")))),
                button("Düzenle", "go:zones"),
            ),
            SettingEntry("Ses tuşları sayfa çevirir", control = toggle("opt.volKeys")),
            SettingEntry("Tuş yönünü ters çevir", control = toggle("opt.invKeys")),
            SettingEntry("Sol kenarda kaydırarak ışık", control = toggle("opt.edgeLight")),
        ),
    ),
    SettingsCategory(
        "Ekran ve yenileme",
        listOf(
            SettingEntry(
                "Düğme etiketleri",
                tr("Kapalıyken bilinen eylemler yalnız ikonla gösterilir; uzun basınca adı görünür"),
                options("labels", "auto" to "Yalnız ikon", "all" to "İkon + etiket"),
            ),
            SettingEntry("Renkli e-ink", tr("Cihazdan algılanır; kalem, vurgu ve kapak renklerini açar"), toggle("color")),
            SettingEntry("Yenileme modu", tr("Kalite ile hız arasında"), options("r.rf.mode", "regal" to "Kalite (Regal)", "fast" to "Hızlı"), scoped = true),
            SettingEntry(
                "Tam yenileme sıklığı",
                tr("Kaç sayfada bir"),
                options("r.rf.every", "1" to "1", "3" to "3", "5" to "5", "10" to "10", "30" to "30", "50" to "50", "0" to "Kapalı"),
                scoped = true,
            ),
            SettingEntry("Durum çubuğu", tr("Saat, pil, bölüm, ilerleme, kalan süre"), toggle("r.status")),
            SettingEntry("Hızlı çubuk", tr("Kalem, silgi, hareketler ve en çok 10 kısayol"), toggle("r.quick")),
            SettingEntry(
                "Hızlı çubuk düğmeleri",
                pluralStringResource(Res.plurals.lib_shortcut_count, state.strings("r.qb").size, state.strings("r.qb").size),
                button("Düzenle", "go:qbset"),
            ),
        ),
    ),
    SettingsCategory(
        "Sesli okuma",
        listOf(
            SettingEntry("Hız", control = number("r.speed", 0.5, 3.0, 0.1)),
            SettingEntry("Okunan cümleyi işaretle", control = toggle("opt.sentence")),
            SettingEntry("Ses", tr("Türkçe · çevrimdışı"), button("Değiştir", "stub:Android TTS ses listesi açılır")),
        ),
    ),
    SettingsCategory(
        "Sözlük ve notlar",
        listOf(
            SettingEntry("StarDict klasörü", tr("/Dictionaries · 2 sözlük"), button("Seç", "stub:Klasör seçici açılır")),
            SettingEntry("Dışa aktarma biçimi", tr("Vurgu ve notlar"), options("opt.exp", "pdf" to "PDF", "md" to "Markdown", "txt" to "Düz metin")),
        ),
    ),
    SettingsCategory(
        "Hakkında",
        listOf(
            SettingEntry("Sürüm", tr("Fumiha 0.2 · GUI prototipi")),
            SettingEntry("Lisanslar", tr("Açık kaynak bildirimleri"), button("Göster", "stub:Lisans listesi açılır")),
        ),
    ),
)

/**
 * The one Sync screen: the user's own Google Drive and, on Apple devices, iCloud. Fumiha keeps no
 * account and runs no server, and the screen is absent until a provider is available in this build,
 * so the app is fully usable without ever connecting.
 */
@Composable
private fun syncCategories(state: UiState): List<SettingsCategory> {
    val drive = state.b("sync.available")
    val icloud = state.b("sync.icloud.available")
    if (!drive && !icloud) return emptyList()
    val connected = stringResource(Res.string.catalog_sync_status_connected)
    val disconnected = stringResource(Res.string.catalog_sync_status_disconnected)
    val never = stringResource(Res.string.catalog_sync_never)
    // Which copy was last written, in this device's own clock; absent until the first sync.
    val driveLast = state.s("sync.last").takeIf { it.isNotEmpty() }
        ?.let { stringResource(Res.string.catalog_sync_drive_last, it) } ?: never
    val icloudLast = state.s("sync.icloud.last").takeIf { it.isNotEmpty() }
        ?.let { stringResource(Res.string.catalog_sync_drive_last, it) } ?: never
    return listOf(SettingsCategory(stringResource(Res.string.catalog_sync_category), buildList {
        add(SettingEntry(stringResource(syncIntro(drive, icloud)), intro = true))
        // A sync that ran without a word on the page leaves what it ran into here.
        if (state.s("sync.lastError").isNotEmpty()) add(SettingEntry(state.s("sync.lastError")))
        // One sync tells of every copy at once, so its news stands under the first that is on.
        val newsAtDrive = drive && (state.b("sync.connected") || !icloud || !state.b("sync.icloud.on"))
        if (drive) {
            val on = state.b("sync.connected")
            add(SettingEntry(
                stringResource(Res.string.catalog_sync_drive),
                "${if (on) connected else disconnected} · $driveLast",
                button(stringResource(if (on) Res.string.catalog_sync_now else Res.string.catalog_sync_connect), "sync:drive"),
                news = newsAtDrive,
            ))
            if (on) add(SettingEntry(
                stringResource(Res.string.catalog_sync_forget), stringResource(Res.string.catalog_sync_forget_help),
                button(stringResource(Res.string.catalog_sync_forget_button), "sync:driveForget"),
            ))
        }
        if (icloud) {
            val on = state.b("sync.icloud.on")
            add(SettingEntry(
                stringResource(Res.string.catalog_sync_icloud),
                "${if (on) connected else disconnected} · $icloudLast",
                button(stringResource(if (on) Res.string.catalog_sync_now else Res.string.catalog_sync_turn_on), "sync:icloud"),
                news = !newsAtDrive,
            ))
            if (on) add(SettingEntry(
                stringResource(Res.string.catalog_sync_icloud_off), stringResource(Res.string.catalog_sync_icloud_off_help),
                button(stringResource(Res.string.catalog_sync_icloud_off_button), "sync:icloudForget"),
            ))
        }
    }))
}

internal val zonePresetLabels = mapOf("classic" to "Klasik", "one" to "Tek el", "all" to "Hep ileri", "custom" to "Özel")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(state: UiState, modifier: Modifier) {
    if (state.catalog != null && phonePages()) return PhoneSettingsScreen(state, modifier)
    val query = state.s("set.q")
    val text = query.trim()
    val categories = settingsCategories(state)
    val index = state.i("set.cat").coerceIn(categories.indices)
    val live = state.catalog != null
    // What became of a dictionary is said over the dictionaries' own settings only.
    val dictionaryNews = state.s("dictionaryImportStatus").takeIf { categories[index].label == "Sözlük ve notlar" }.orEmpty()
    // A tablet says it, and what became of a sync, under the row that started it instead of in the heading.
    val news = if (tabletLayout() && text.isEmpty() && categories[index].entries.any { it.news }) settingsNews(
        status = dictionaryNews, message = tr(state.s("msg")), failed = state.s("msgError"),
        importing = state.b("r.tool.importing"), percent = state.i("dictionaryImportPercent"),
    ) else null
    Column(modifier.fillMaxSize().imePadding()) {
        LibraryHeader("Ayarlar", meta = if (news != null) "" else dictionaryNews.ifEmpty { tr(state.s("msg")) })
        Column(
            Modifier.fillMaxWidth().bottomRule(1.dp).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QueryField("set.q", query, "Ayarlarda ara")
        }
        val matches = if (text.isEmpty()) categories[index].entries.map { "" to it }
        else categories.flatMap { category -> category.entries.map { category.label to it } }.filter { (category, entry) ->
            "${tr(entry.label)} ${entry.help} ${tr(category)}".contains(text, ignoreCase = true) ||
                entry.label.contains(text, ignoreCase = true)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val wide = live && maxWidth >= 680.dp && text.isEmpty()
            val stackControls = live && (maxWidth < 460.dp || LocalDensity.current.fontScale > 1.3f)
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.width(220.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                            .padding(top = 12.dp, bottom = 12.dp, start = 20.dp, end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        categories.forEachIndexed { position, category ->
                            SettingsTab(tr(category.label), "set:set.cat:$position", index == position)
                        }
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(ruleColour()))
                    LazyColumn(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 24.dp, vertical = 8.dp)) {
                        items(matches) { (category, entry) ->
                            SettingRow(state, entry, category, stackControls)
                            if (news != null && entry.news) SettingsNewsBand(news)
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (text.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().bottomRule(1.dp).horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            categories.forEachIndexed { position, category ->
                                // The open group is brought into sight, whole, where the row is wider than the screen.
                                val here = remember { BringIntoViewRequester() }
                                LaunchedEffect(index) { if (index == position) here.bringIntoView() }
                                T(category.label, "set:set.cat:$position", Modifier.bringIntoViewRequester(here), selected = index == position, outlined = !live)
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                        if (matches.isEmpty()) {
                            // A tablet says what to do next under a picture of the search.
                            if (tabletLayout()) EmptyState(
                                stringResource(Res.string.lib_settings_none), Modifier.fillMaxSize(),
                                line = stringResource(Res.string.lib_settings_none_line), headingWidth = EmptyStateWidth,
                                // The larger room under the words lifts them above the middle.
                                room = PaddingValues(start = 80.dp, top = 60.dp, end = 80.dp, bottom = 190.dp),
                                picture = { NothingFoundPicture() },
                            ) else LibraryEmpty("Eşleşen ayar yok.")
                        }
                        else if (live) {
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(matches) { (category, entry) ->
                            SettingRow(state, entry, category, stackControls)
                            if (news != null && entry.news) SettingsNewsBand(news)
                        }
                            }
                        } else Column { matches.forEach { (category, entry) -> SettingRow(state, entry, category) } }
                    }
                }
            }
        }
    }
}

/** A group of settings beside its own; the open one has the rule the open chapter has in the contents. */
@Composable
private fun SettingsTab(label: String, action: String, selected: Boolean) {
    val chosen = io.github.zaryob.fumiha.core.ui.Accent
    // A tablet lays the open one on pale cloth beside the same rule.
    val tablet = tabletLayout()
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics { this.selected = selected }.action(action)
            .then(when {
                !selected -> Modifier
                tablet -> Modifier.chosenCloth(chosen, ClothEdge.Beside)
                else -> Modifier.drawBehind { drawRect(chosen, Offset.Zero, Size(3.dp.toPx(), size.height)) }
            })
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) { LibraryText(label, size = 16, bold = selected, color = Ink, maxLines = 2) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingRow(state: UiState, entry: SettingEntry, category: String = "", stackControls: Boolean = false) {
    val control = entry.control
    // Among what a search found it is a row like the others, under its group's name.
    if (entry.intro && category.isEmpty() && tabletLayout()) return SettingsIntro(tr(entry.label))
    val label: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                LibraryText(tr(entry.label), bold = true)
                if (entry.scoped) {
                    LibraryText(
                        tr(if (state.s("r.scope") == "all") "Tüm kitaplar" else "Bu kitap"),
                        Modifier
                            .wordTag()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        bold = true,
                    )
                }
            }
            if (category.isNotEmpty() || entry.help.isNotEmpty()) {
                val help = if (category.isEmpty()) entry.help else listOf(tr(category), entry.help).filter(String::isNotEmpty).joinToString(" · ")
                LibraryText(help)
            }
        }
    }
    val input: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.CenterEnd) {
            when (control) {
                is SettingControl.Button -> T(control.label, control.action)
                is SettingControl.Buttons -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    control.buttons.forEach { (label, action) -> T(label, action) }
                }
                is SettingControl.Switch -> Toggle(control.path, control.on ?: state.b(control.path), label = entry.label)
                is SettingControl.Options -> SettingOptions(
                    control.path,
                    state.s(control.path),
                    control.values,
                    Modifier.fillMaxWidth(),
                )
                is SettingControl.Choices -> Segment(control.choices, Modifier.fillMaxWidth())
                is SettingControl.Number -> Control(
                    control.path, "", state.n(control.path), control.min, control.max, control.step,
                    modifier = Modifier.fillMaxWidth(),
                    accessibilityLabel = entry.label,
                )
                null -> Unit
            }
        }
    }
    val row = Modifier.fillMaxWidth().heightIn(min = 60.dp).bottomRule(1.dp).padding(top = 8.dp, bottom = 8.dp)
    // A button or a switch fits beside its name on any screen; only what is as wide as the row goes under it.
    val small = control is SettingControl.Button || control is SettingControl.Switch
    // Many choices in a row need the row's whole width to be read, on a wide screen too.
    val crowded = (control is SettingControl.Options && control.values.size > 4) || control is SettingControl.Choices
    // A tablet's switch is as wide with large type as with small, and stays beside its name.
    val switched = control is SettingControl.Switch && tabletLayout()
    if (switched || small && LocalDensity.current.fontScale <= 1.3f) MirroredRow(row, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        label(Modifier.weight(1f))
        input(Modifier)
    } else if (stackControls || crowded) Column(row, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        label(Modifier.fillMaxWidth())
        input(Modifier.fillMaxWidth())
    } else MirroredRow(row, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Words with nothing beside them have the row to themselves.
        label(Modifier.fillMaxWidth(if (control == null) 1f else if (control is SettingControl.Number) 0.25f else 0.375f))
        input(Modifier.weight(1f))
    }
}

@Composable
private fun SettingOptions(path: String, value: String, values: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Segment(values.map { (key, label) -> Choice(label, "set:$path:$key", key == value) }, modifier)
}

@Composable
private fun BottomFields(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().topLine(2.dp).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun QueryField(path: String, value: String, placeholder: String) {
    val dispatch = LocalDispatch.current
    val description = tr(placeholder)
    var focused by remember { mutableStateOf(false) }
    var input by remember(path) { mutableStateOf(TextFieldValue(value)) }
    val clear = tr("Temizle")
    BasicTextField(
        value = input,
        onValueChange = {
            val changed = it.text != input.text
            input = it
            if (changed) dispatch("set:$path:${it.text}")
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .onFocusChanged { focused = it.isFocused }
            .writingField(focused)
            .semantics { contentDescription = description },
        singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Start),
        cursorBrush = SolidColor(cursorColour()),
        decorationBox = { inner ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                    if (input.text.isEmpty()) LibraryText(description, size = 17, bold = true, color = InkTertiary)
                    inner()
                }
                // One touch empties the field; the words used to be rubbed out a letter at a time.
                if (input.text.isNotEmpty()) Box(
                    Modifier
                        .size(48.dp)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                            input = TextFieldValue("")
                            dispatch("set:$path:")
                        }
                        .semantics { contentDescription = clear }
                        .testTag("query-clear"),
                    contentAlignment = Alignment.Center,
                ) {
                    LibraryText("×", size = 18, bold = true)
                }
            }
        },
    )
}
