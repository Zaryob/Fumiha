package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.CatalogReadingStats
import io.github.zaryob.fumiha.state.DAILY_GOAL_DEFAULT
import io.github.zaryob.fumiha.state.DAILY_GOAL_MAX
import io.github.zaryob.fumiha.state.DAILY_GOAL_MIN
import io.github.zaryob.fumiha.state.DAILY_GOAL_STEP
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.PROFILE_ACCENT_DEFAULT
import io.github.zaryob.fumiha.state.PROFILE_BIO_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_CURRENT_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_GENRE_LENGTH
import io.github.zaryob.fumiha.state.PROFILE_GENRE_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_NAME_LIMIT
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.profileAccent
import io.github.zaryob.fumiha.state.profileAccents
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The profile on a phone: who reads, how much, what is open now and what they like. */
@Composable
internal fun PhoneProfile(state: UiState, modifier: Modifier) {
    if (state.b("profile.edit")) return PhoneProfileEdit(state, modifier)
    val stats = state.value("readingStats") as? CatalogReadingStats
    Column(modifier.fillMaxSize().background(Paper)) {
        PhoneHead(stringResource(Res.string.lib_profile_title)) { PhoneHeadWord(stringResource(Res.string.lib_notes_edit), "profileEdit") }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            MirroredRow(Modifier.fillMaxWidth().padding(horizontal = PhoneSide, vertical = 22.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                val name = state.s("profile.name").ifBlank { stringResource(Res.string.lib_profile_reader) }
                ProfileAvatar(name, state.s("profile.accent", PROFILE_ACCENT_DEFAULT), 84.dp, photo = state.s("profile.photo"),
                    photoRevision = state.i("profile.photoRev"), ring = false)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhoneText(name, 24f, 30f, weight = FontWeight.ExtraBold, font = TitleFont, maxLines = 2)
                    val bio = state.s("profile.bio")
                    if (bio.isNotBlank()) PhoneText(bio, 14f, 20f)
                }
            }
            if (stats == null) PhoneText(
                stringResource(if (state.b("readingStatsError")) Res.string.lib_stats_error else Res.string.lib_stats_loading), 15f, 22f,
                Modifier.fillMaxWidth().topRule(1.dp, Hairline).bottomRule(1.dp, Hairline).padding(horizontal = PhoneSide, vertical = 14.dp),
            ) else PhoneProfileReading(state, stats)
            PhonePart(stringResource(Res.string.phone_reading_now))
            PhoneProfileBook(state)
            PhonePart(stringResource(Res.string.lib_profile_genres))
            val genres = state.strings("profile.genres")
            PhoneText(genres.joinToString(", ").ifEmpty { stringResource(Res.string.lib_profile_genres_empty) }, 16f, 23f,
                Modifier.padding(start = PhoneSide, end = PhoneSide, top = 2.dp, bottom = 20.dp), FontWeight.Medium)
        }
    }
}

/** What was read in all, how many books were finished, how many days in a row, and today beside the goal. */
@Composable
private fun PhoneProfileReading(state: UiState, stats: CatalogReadingStats) {
    val finished = state.finishedBooks
    val streak = state.i("readingStreak")
    val hours = stats.totalMillis / 3_600_000L
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).topRule(1.dp, Hairline).bottomRule(1.dp, Hairline)) {
        listOf(
            // Past ten hours the minutes say nothing more.
            (if (hours >= 10) stringResource(Res.string.lib_hours, hours) else durationText(stats.totalMillis)) to stringResource(Res.string.phone_read_time),
            "$finished" to pluralStringResource(Res.plurals.phone_books_done_word, finished),
            pluralStringResource(Res.plurals.lib_profile_streak_days, streak, streak) to stringResource(Res.string.phone_in_a_row),
        ).forEachIndexed { index, (value, label) ->
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Hairline))
            Column(
                Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PhoneText(value, 20f, 26f, weight = FontWeight.ExtraBold, align = TextAlign.Center, maxLines = 1)
                PhoneText(label, 13f, 16f, align = TextAlign.Center, maxLines = 2)
            }
        }
    }
    val today = (stats.todayMillis / 60_000L).toInt().coerceAtLeast(0)
    val goal = state.dailyGoal()
    Column(
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(horizontal = PhoneSide, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MirroredRow(Modifier.fillMaxWidth()) {
            PhoneText(stringResource(Res.string.lib_profile_today), 16f, 18f, Modifier.weight(1f), FontWeight.SemiBold)
            PhoneText(stringResource(Res.string.lib_profile_today_progress, today, goal), 15f, 18f, weight = FontWeight.Bold)
        }
        PhoneMeter(today.toFloat() / goal)
    }
}

private fun UiState.dailyGoal(): Int = i("opt.goal", DAILY_GOAL_DEFAULT).coerceIn(DAILY_GOAL_MIN, DAILY_GOAL_MAX)

/** The book open now: the one last read, or the name the reader gave instead. */
@Composable
private fun PhoneProfileBook(state: UiState) {
    val written = state.s("profile.current")
    val book = state.recent.firstOrNull().takeIf { written.isBlank() }
    if (book != null) PhoneBookRow(state, book, 40, opens = true)
    else PhoneText(written.ifBlank { stringResource(Res.string.lib_profile_no_book) }, 16f, 21f,
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 4.dp, bottom = 16.dp),
        if (written.isBlank()) FontWeight.Medium else FontWeight.ExtraBold)
}

/** A book as a row: its small cover, its name and its writer, and what is said of it at the end. */
@Composable
private fun PhoneBookRow(state: UiState, book: DemoBook, cover: Int, opens: Boolean = false, value: String = "") = MirroredRow(
    Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)
        .then(if (opens) Modifier.clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = phoneOpening(book, state.color, "profile")) else Modifier)
        .padding(start = PhoneSide, end = PhoneSide, top = 8.dp, bottom = 11.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    BookCover(book, state.color, with(BookOpening) { Modifier.size(width = cover.dp, height = (cover * 1.41f).dp).coverPlace(book.id, if (opens) "profile" else "stats") }, tiny = true, padding = 3.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        PhoneText(book.t, 16f, 21f, weight = FontWeight.ExtraBold, maxLines = 2, spacing = -0.19f)
        if (book.a.isNotBlank()) PhoneText(book.a, 13f, 18f, maxLines = 1)
    }
    if (value.isNotEmpty()) PhoneText(value, 15f, 18f, maxLines = 1)
    if (opens) PhoneText("›", 18f, 18f, weight = FontWeight.Medium)
}

/** The profile being changed. The cross leaves it as it was; the bar at the foot keeps what was written. */
@Composable
private fun PhoneProfileEdit(state: UiState, modifier: Modifier) {
    val name = state.s("profile.draft.name")
    val accent = profileAccent(state.s("profile.draft.accent", PROFILE_ACCENT_DEFAULT))
    val photo = state.s("profile.draft.photo")
    Column(modifier.fillMaxSize().background(Paper).imePadding()) {
        PhoneHead(stringResource(Res.string.phone_edit_profile), back = null) { PhoneIconButton("close", tr("Kapat"), "profileCancel") }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileAvatar(name.ifBlank { stringResource(Res.string.lib_profile_reader) }, accent, 60.dp, photo = photo,
                        photoRevision = state.i("profile.draft.photoRev"), ring = false)
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).action("profile:choosePhoto"), contentAlignment = Alignment.CenterStart) {
                        PhoneText(stringResource(Res.string.lib_profile_photo_choose), 16f, 18f, weight = FontWeight.Bold, maxLines = 2)
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    profileAccents.forEach { key -> PhoneColourDot(key, key == accent) }
                }
                if (photo.isNotEmpty()) Box(Modifier.heightIn(min = 48.dp).action("profile:removePhoto"), contentAlignment = Alignment.CenterStart) {
                    PhoneText(stringResource(Res.string.lib_profile_photo_remove), 16f, 18f, weight = FontWeight.Bold)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = PhoneSide, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PhoneNamedField(stringResource(Res.string.lib_profile_name), "profile.draft.name", name, stringResource(Res.string.lib_profile_name_hint), PROFILE_NAME_LIMIT)
                PhoneNamedField(stringResource(Res.string.lib_profile_bio), "profile.draft.bio", state.s("profile.draft.bio"),
                    stringResource(Res.string.lib_profile_bio_hint), PROFILE_BIO_LIMIT, lines = 4)
                PhoneNamedField(stringResource(Res.string.phone_reading_now), "profile.draft.current", state.s("profile.draft.current"),
                    stringResource(Res.string.lib_profile_current_hint), PROFILE_CURRENT_LIMIT)
                PhoneGenres(state)
            }
        }
        Box(Modifier.fillMaxWidth().risenEdge(1.dp).background(Paper).clearOfHomeBar().padding(start = PhoneSide, end = PhoneSide, top = 12.dp, bottom = 16.dp)) {
            PhoneBigButton(stringResource(Res.string.catalog_save), "profileSave", Modifier.fillMaxWidth())
        }
    }
}

/** One of the profile's colours; the chosen one stands in a ring a little off it. */
@Composable
private fun PhoneColourDot(key: String, chosen: Boolean) {
    val label = accentLabel(key)
    Box(
        Modifier.size(width = 44.dp, height = 48.dp).semantics { contentDescription = label; selected = chosen }
            .action("set:profile.draft.accent:$key", role = Role.RadioButton),
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) Box(Modifier.size(31.dp).border(2.dp, Ink, CircleShape))
        Box(Modifier.size(25.dp).background(accentColor(key), CircleShape).border(1.dp, HairlineStrong, CircleShape))
    }
}

/** The kinds of book the reader likes, one to a row with a cross, and a way to add another. */
@Composable
private fun PhoneGenres(state: UiState) {
    val genres = state.strings("profile.draft.genres")
    val input = state.s("profile.genre.input")
    var adding by remember { mutableStateOf(false) }
    Column {
        PhoneText(stringResource(Res.string.lib_profile_genres), 14f, 18f, weight = FontWeight.Bold)
        genres.forEachIndexed { index, genre ->
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 50.dp).bottomRule(1.dp, Hairline)) {
                PhoneText(genre, 16f, 18f, Modifier.weight(1f), FontWeight.Medium, maxLines = 1)
                PhoneIconButton("close", stringResource(Res.string.phone_genre_remove, genre), "profileGenreRemove:$index")
            }
        }
        when {
            genres.size >= PROFILE_GENRE_LIMIT ->
                PhoneText(stringResource(Res.string.lib_profile_genre_full, PROFILE_GENRE_LIMIT), 13f, 18f, Modifier.padding(vertical = 12.dp))
            adding -> MirroredRow(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhoneField("profile.genre.input", input, stringResource(Res.string.lib_profile_genre_hint), PROFILE_GENRE_LENGTH, Modifier.weight(1f))
                PhoneBigButton(stringResource(Res.string.lib_profile_add), "profileGenreAdd", plain = true, enabled = input.isNotBlank())
            }
            else -> MirroredRow(
                Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("genre-add").clickable(role = Role.Button) { adding = true },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon("plus", Modifier.size(20.dp), Ink)
                PhoneText(stringResource(Res.string.lib_profile_genre_hint), 16f, 18f, weight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PhoneNamedField(label: String, path: String, value: String, hint: String, most: Int, lines: Int = 1) =
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PhoneText(label, 14f, 18f, weight = FontWeight.Bold)
        PhoneField(path, value, hint, most, Modifier.fillMaxWidth(), lines)
        // How much room is left is only worth saying once it runs out.
        if (value.length >= most * 4 / 5) PhoneText(stringResource(Res.string.lib_profile_counter, value.length.coerceAtMost(most), most), 13f, 18f, color = InkSecondary)
    }

/** A line to write in, on a grey ground; one of several [lines] grows as it is written in. */
@Composable
private fun PhoneField(path: String, value: String, hint: String, most: Int, modifier: Modifier = Modifier, lines: Int = 1) {
    val dispatch = LocalDispatch.current
    // The field keeps its own text so the cursor stays put while the state is written on each key.
    var input by remember(path) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) { if (value != input.text) input = TextFieldValue(value, TextRange(value.length)) }
    BasicTextField(
        input,
        { next ->
            val text = next.text.take(most)
            input = if (text == next.text) next else TextFieldValue(text, TextRange(text.length))
            if (text != value) dispatch("set:$path:$text")
        },
        modifier.background(PaperTint).semantics { contentDescription = hint },
        singleLine = lines == 1, maxLines = lines,
        textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont),
        cursorBrush = SolidColor(Ink),
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (input.text.isEmpty()) PhoneText(hint, 17f, 24f, color = InkSecondary, maxLines = 1)
                field()
            }
        },
    )
}

/**
 * The reading time on a phone: the chosen span's sum, this week's days as bars, the daily goal, and
 * the books the time went to. [today] and the [days] are in minutes.
 */
@Composable
internal fun PhoneStats(state: UiState, modifier: Modifier, period: String, sum: String, days: List<Pair<String, Long>>, today: Int, books: List<Pair<DemoBook, Long>>) {
    val dispatch = LocalDispatch.current
    Column(modifier.fillMaxSize().background(Paper)) {
        PhoneHead(tr("Okuma istatistiği"))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = PhoneSide, end = PhoneSide, top = 4.dp, bottom = 14.dp)) {
                PhoneChoices(listOf("today" to Res.string.lib_stats_today, "week" to Res.string.lib_stats_week, "total" to Res.string.lib_stats_all)
                    .map { (key, label) -> PhoneChoice(stringResource(label), key == period) { dispatch("set:stats:$key") } })
            }
            Row(Modifier.fillMaxWidth().padding(start = PhoneSide, end = PhoneSide, top = 16.dp, bottom = 10.dp)) {
                PhoneText(sum, 34f, 42f, Modifier.weight(1f).alignByBaseline(), FontWeight.ExtraBold, font = TitleFont, maxLines = 1)
                PhoneText(pluralStringResource(Res.plurals.phone_books_done, state.finishedBooks, state.finishedBooks), 15f, 18f,
                    Modifier.alignByBaseline(), FontWeight.SemiBold)
            }
            PhoneDayBars(days)
            PhoneGoal(state, today)
            if (books.isNotEmpty()) {
                PhonePart(stringResource(Res.string.phone_books))
                books.forEach { (book, millis) -> PhoneBookRow(state, book, 34, value = durationText(millis)) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** The statistics before anything was read: the goal, and the way to a book. */
@Composable
internal fun PhoneStatsEmpty(state: UiState, modifier: Modifier) = Column(modifier.fillMaxSize().background(Paper)) {
    PhoneHead(tr("Okuma istatistiği"))
    PhoneGoal(state, 0)
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        PhoneText(stringResource(Res.string.phone_no_reading), 21f, 27f, weight = FontWeight.Bold, font = TitleFont)
        PhoneText(stringResource(Res.string.phone_no_reading_note), 15f, 22f)
        PhoneBigButton(stringResource(Res.string.phone_to_library), "lib", Modifier.padding(top = 10.dp).fillMaxWidth())
    }
}

/** This week's days beside each other, each a bar as tall as it was read long, with its minutes over it. */
@Composable
private fun PhoneDayBars(days: List<Pair<String, Long>>) {
    val most = days.maxOf { it.second }.coerceAtLeast(1L)
    val fill = Accent
    Row(
        Modifier.fillMaxWidth().heightIn(min = 189.dp).bottomRule(1.dp, Hairline).padding(horizontal = PhoneSide),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { (day, minutes) ->
            Column(
                Modifier.weight(1f).padding(top = 18.dp, bottom = 1.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PhoneText("$minutes", 14f, 18f, weight = FontWeight.Bold, maxLines = 1)
                Box(Modifier.fillMaxWidth().height((122f * minutes / most).coerceAtLeast(2f).dp).background(fill))
                PhoneText(tr(day), 13f, 18f, maxLines = 1)
            }
        }
    }
}

/** How much is meant to be read in a day, between a step down and a step up, and how far today has come. */
@Composable
private fun PhoneGoal(state: UiState, today: Int) {
    val goal = state.dailyGoal()
    Column(
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(top = 12.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MirroredRow(Modifier.fillMaxWidth().padding(start = PhoneSide, end = 8.dp)) {
            PhoneText(stringResource(Res.string.phone_goal), 16f, 18f, Modifier.weight(1f), FontWeight.SemiBold)
            PhoneIconButton("minus", stringResource(Res.string.lib_stats_goal_decrease), "set:opt.goal:${(goal - DAILY_GOAL_STEP).coerceAtLeast(DAILY_GOAL_MIN)}", enabled = goal > DAILY_GOAL_MIN)
            PhoneText(stringResource(Res.string.lib_minutes, goal), 17f, 18f, Modifier.width(60.dp), FontWeight.Bold, align = TextAlign.Center, maxLines = 1)
            PhoneIconButton("plus", stringResource(Res.string.lib_stats_goal_increase), "set:opt.goal:${(goal + DAILY_GOAL_STEP).coerceAtMost(DAILY_GOAL_MAX)}", enabled = goal < DAILY_GOAL_MAX)
        }
        PhoneMeter(today.toFloat() / goal, Modifier.padding(horizontal = PhoneSide))
        PhoneText(
            if (today >= goal) stringResource(Res.string.phone_goal_reached, today) else stringResource(Res.string.phone_goal_left, today, goal - today),
            14f, 18f, Modifier.padding(horizontal = PhoneSide),
        )
    }
}
