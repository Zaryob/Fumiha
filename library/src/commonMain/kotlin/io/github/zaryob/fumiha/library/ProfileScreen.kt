package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.library.resources.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.CatalogReadingStats
import io.github.zaryob.fumiha.state.DAILY_GOAL_DEFAULT
import io.github.zaryob.fumiha.state.DAILY_GOAL_MAX
import io.github.zaryob.fumiha.state.DAILY_GOAL_MIN
import io.github.zaryob.fumiha.state.PROFILE_ACCENT_DEFAULT
import io.github.zaryob.fumiha.state.PROFILE_BIO_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_CURRENT_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_GENRE_LENGTH
import io.github.zaryob.fumiha.state.PROFILE_GENRE_LIMIT
import io.github.zaryob.fumiha.state.PROFILE_NAME_LIMIT
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.profileAccent
import io.github.zaryob.fumiha.state.profileAccents
import io.github.zaryob.fumiha.state.profileInitials
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.softRaise
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.Chip
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.UpperLabel
import io.github.zaryob.fumiha.core.ui.WholeWords
import io.github.zaryob.fumiha.core.ui.action
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The reader's own profile: a photo placeholder and name, what they read, and the summary the app
 * already keeps. Nothing here leaves the device; editing writes a draft first so Cancel changes nothing.
 */
@Composable
internal fun ProfileScreen(state: UiState, modifier: Modifier) {
    if (state.catalog != null && phonePages()) return PhoneProfile(state, modifier)
    val editing = state.b("profile.edit")
    val stats = state.value("readingStats") as? CatalogReadingStats
    val live = state.catalog != null
    val accent = state.s(if (editing) "profile.draft.accent" else "profile.accent", PROFILE_ACCENT_DEFAULT)
    val savedName = state.s(if (editing) "profile.draft.name" else "profile.name")
    val name = if (savedName.isBlank()) stringResource(Res.string.lib_profile_reader) else savedName
    val bio = state.s(if (editing) "profile.draft.bio" else "profile.bio")
    // The band previews the draft, so a photo chosen in edit mode shows before it is saved.
    val photo = state.s(if (editing) "profile.draft.photo" else "profile.photo")
    val photoRevision = state.i(if (editing) "profile.draft.photoRev" else "profile.photoRev")
    Column(modifier.fillMaxSize().imePadding()) {
        LibraryHeader(
            title = stringResource(Res.string.lib_profile_title),
            middle = {
                Spacer(Modifier.weight(1f))
                if (!editing) T(stringResource(Res.string.lib_notes_edit), "profileEdit", fontSize = 14)
            },
        )
        // Save and Cancel get their own row: both labels beside the title would not fit a phone in Japanese.
        if (editing) {
            Row(
                Modifier.fillMaxWidth().bottomRule(1.dp).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                T(stringResource(Res.string.lib_notes_save_changes), "profileSave")
                T(stringResource(Res.string.lib_notes_cancel), "profileCancel", outlined = false)
            }
        }
        // A slow or failed statistics read must not keep the profile itself off the screen.
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            ProfileBand(name, bio, accent, photo, photoRevision)
            if (editing) EditProfile(state) else ProfileDetails(state)
            if (live && stats == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    UpperLabel(stringResource(Res.string.lib_profile_summary))
                    LibraryText(
                        stringResource(if (state.b("readingStatsError")) Res.string.lib_stats_error else Res.string.lib_stats_loading),
                        color = InkSecondary,
                    )
                }
            } else {
                ReadingSummary(state, stats)
            }
        }
    }
}

/** The round avatar in the library header; it opens the profile. */
@Composable
internal fun ProfileAvatarButton(state: UiState, modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.lib_profile_open)
    Box(
        modifier.size(48.dp).action("go:profile").semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        ProfileAvatar(
            state.s("profile.name"),
            state.s("profile.accent"),
            38.dp,
            photo = state.s("profile.photo"),
            photoRevision = state.i("profile.photoRev"),
        )
    }
}

@Composable
private fun ProfileBand(name: String, bio: String, accent: String, photo: String, photoRevision: Int) {
    // On a tablet the band is a field of its colour without a frame, and the picture stands off it.
    val tablet = tabletLayout()
    val ground = accentColor(accent)
    // A tablet's colours run from light to deep, and the words on them turn with the ground.
    val words = if (tablet) wordsOnProfileColour(ground, Ink) else Ink
    Column(
        Modifier.fillMaxWidth().background(ground).then(if (tablet) Modifier else Modifier.border(1.5.dp, Ink)).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProfileAvatar(
            name, accent, 76.dp, fill = PaperLift, photo = photo, photoRevision = photoRevision,
            modifier = if (tablet) Modifier.softRaise(CircleShape) else Modifier,
        )
        LibraryText(name, size = 24, bold = true, serif = true, align = TextAlign.Center, maxLines = 2, color = words)
        if (bio.isNotBlank()) {
            LibraryText(
                bio, size = 15, align = TextAlign.Center, maxLines = 4,
                color = if (!tablet) InkSecondary else if (words == Color.White) words.copy(alpha = 0.86f) else InkSecondary,
            )
        }
    }
}

@Composable
internal fun ProfileAvatar(
    name: String,
    accent: String,
    size: Dp,
    fill: Color? = null,
    photo: String = "",
    photoRevision: Int = 0,
    /** Whether a line of ink runs around it; on a tablet none does. */
    ring: Boolean = !tabletLayout(),
    modifier: Modifier = Modifier,
) {
    val initials = profileInitials(name)
    val loader = LocalProfilePhoto.current
    // Keyed by the revision, the decode runs when a new photo is written, not on each redraw.
    val image by produceState<ImageBitmap?>(null, loader, photo, photoRevision) {
        // Called even when there is no photo, so removing one also clears the loader's one image.
        value = loader?.load(photo, photoRevision)
    }
    val ground = fill ?: accentColor(accent)
    val words = if (tabletLayout()) wordsOnProfileColour(ground, Ink) else Ink
    Box(
        modifier.size(size).clip(CircleShape).background(ground).then(if (ring) Modifier.border(1.5.dp, Ink, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val shown = image
        when {
            shown != null -> Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            initials.isEmpty() -> Icon("profile", color = words)
            else -> LibraryText(
                initials,
                size = (size.value * 0.36f).toInt().coerceAtLeast(11),
                bold = true,
                serif = true,
                maxLines = 1,
                color = words,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileDetails(state: UiState) {
    val genres = state.strings("profile.genres")
    val override = state.s("profile.current")
    val recent = state.recent.firstOrNull()
    val title = override.ifBlank { recent?.t.orEmpty() }
    val recentId = recent?.takeIf { override.isBlank() }?.id
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UpperLabel(stringResource(Res.string.lib_profile_genres))
            if (genres.isEmpty()) {
                LibraryText(stringResource(Res.string.lib_profile_genres_empty), color = InkSecondary)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    genres.forEach { ProfileTag(it) }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UpperLabel(stringResource(Res.string.lib_hero_reading_label))
            if (title.isBlank()) {
                LibraryText(stringResource(Res.string.lib_profile_no_book), color = InkSecondary)
            } else {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .then(if (recentId != null) Modifier.action("open:$recentId") else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LibraryText(title, size = 17, bold = true, serif = true, maxLines = 2)
                        if (recentId != null) LibraryText(recent.a, color = InkSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTag(text: String) {
    // A tablet's tag is a little closer about its word.
    val tablet = tabletLayout()
    Box(Modifier.wordTag().padding(horizontal = if (tablet) 11.5.dp else 12.dp, vertical = if (tablet) 6.5.dp else 8.dp)) {
        LibraryText(text, bold = true, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditProfile(state: UiState) {
    val genres = state.strings("profile.draft.genres")
    val input = state.s("profile.genre.input")
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ProfileField(
            stringResource(Res.string.lib_profile_name),
            "profile.draft.name",
            state.s("profile.draft.name"),
            stringResource(Res.string.lib_profile_name_hint),
            PROFILE_NAME_LIMIT,
        )
        ProfileField(
            stringResource(Res.string.lib_profile_bio),
            "profile.draft.bio",
            state.s("profile.draft.bio"),
            stringResource(Res.string.lib_profile_bio_hint),
            PROFILE_BIO_LIMIT,
            minLines = 3,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UpperLabel(stringResource(Res.string.lib_profile_genres))
            if (genres.isEmpty()) {
                LibraryText(stringResource(Res.string.lib_profile_genres_empty), color = InkSecondary)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    genres.forEachIndexed { index, genre ->
                        Chip(genre, "", removeAction = "profileGenreRemove:$index")
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileTextField(
                    "profile.genre.input",
                    input,
                    stringResource(Res.string.lib_profile_genre_hint),
                    PROFILE_GENRE_LENGTH,
                    Modifier.weight(1f),
                )
                T(
                    stringResource(Res.string.lib_profile_add),
                    "profileGenreAdd",
                    disabled = genres.size >= PROFILE_GENRE_LIMIT || input.isBlank(),
                )
            }
            // Why the button is dimmed once the list is full; an empty box needs no word.
            if (genres.size >= PROFILE_GENRE_LIMIT) LibraryText(stringResource(Res.string.lib_profile_genre_full, PROFILE_GENRE_LIMIT))
        }
        ProfileField(
            stringResource(Res.string.lib_hero_reading_label),
            "profile.draft.current",
            state.s("profile.draft.current"),
            stringResource(Res.string.lib_profile_current_hint),
            PROFILE_CURRENT_LIMIT,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UpperLabel(stringResource(Res.string.lib_profile_accent))
            val chosen = profileAccent(state.s("profile.draft.accent"))
            if (tabletLayout()) {
                // The colours themselves, each over its name; they go on to a second row where five do not fit.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    profileAccents.forEach { key -> ProfileSwatch(key, key == chosen) }
                }
            } else {
                Segment(
                    profileAccents.map { key ->
                        Choice(accentLabel(key), "set:profile.draft.accent:$key", key == chosen)
                    },
                    Modifier.fillMaxWidth(),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UpperLabel(stringResource(Res.string.lib_profile_photo))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                T(stringResource(Res.string.lib_profile_photo_choose), "profile:choosePhoto")
                if (state.s("profile.draft.photo").isNotEmpty()) {
                    T(stringResource(Res.string.lib_profile_photo_remove), "profile:removePhoto", outlined = false)
                }
            }
        }
    }
}

/**
 * One of the profile's colours on a tablet: a field of the colour over its name. The [chosen] one
 * stands in a frame a little off it, and its name is heavier. Where colours are greys or the
 * screen is e-ink each field has a line of ink around it, so the paper one is seen too.
 */
@Composable
private fun ProfileSwatch(key: String, chosen: Boolean) {
    val label = accentLabel(key)
    val colour = accentColor(key)
    val frame = Accent
    val lined = LocalEInk.current || !drawsColour
    Column(
        Modifier.width(91.8.dp).heightIn(min = 70.dp)
            .semantics(mergeDescendants = true) { selected = chosen }
            .action("set:profile.draft.accent:$key", role = Role.RadioButton),
    ) {
        Box(
            Modifier.fillMaxWidth().height(44.dp)
                .drawBehind {
                    if (chosen) {
                        // A band as wide as the gap, the gap's width away from the colour.
                        val band = 2.6.dp.toPx()
                        drawRect(
                            frame,
                            topLeft = Offset(-band * 1.5f, -band * 1.5f),
                            size = Size(size.width + band * 3f, size.height + band * 3f),
                            style = Stroke(band),
                        )
                    }
                }
                .background(colour)
                .then(if (lined) Modifier.border(1.dp, Ink) else Modifier),
        )
        Spacer(Modifier.height(6.dp))
        BasicText(
            label,
            style = TextStyle(
                color = Ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium,
                fontFamily = UiFont,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileField(
    label: String,
    path: String,
    value: String,
    hint: String,
    maxChars: Int,
    minLines: Int = 1,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        UpperLabel(label)
        ProfileTextField(path, value, hint, maxChars, Modifier.fillMaxWidth(), minLines)
        LibraryText(
            stringResource(Res.string.lib_profile_counter, value.length.coerceAtMost(maxChars), maxChars),
            color = InkTertiary,
        )
    }
}

@Composable
private fun ProfileTextField(
    path: String,
    value: String,
    hint: String,
    maxChars: Int,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
) {
    val dispatch = LocalDispatch.current
    var focused by remember { mutableStateOf(false) }
    // The field keeps its own text so the cursor stays put while the state is written on each key.
    var input by remember(path) { mutableStateOf(TextFieldValue(value)) }
    // Adding a genre clears the box from the reducer; follow it without disturbing the cursor otherwise.
    LaunchedEffect(value) {
        if (value != input.text) input = TextFieldValue(value, TextRange(value.length))
    }
    BasicTextField(
        value = input,
        onValueChange = { next ->
            val text = if (next.text.length > maxChars) next.text.take(maxChars) else next.text
            input = if (text == next.text) next else TextFieldValue(text, TextRange(text.length))
            if (text != value) dispatch("set:$path:$text")
        },
        modifier = modifier
            .heightIn(min = 52.dp)
            .onFocusChanged { focused = it.isFocused }
            .writingField(focused, tall = minLines > 1)
            .semantics { contentDescription = hint },
        singleLine = minLines == 1,
        minLines = minLines,
        maxLines = if (minLines == 1) 1 else minLines + 2,
        // What is written is lighter on a tablet, where the hint beside it is the bold one.
        textStyle = TextStyle(color = Ink, fontSize = 17.sp, fontWeight = if (tabletLayout()) FontWeight.Medium else FontWeight.SemiBold, textAlign = TextAlign.Start),
        cursorBrush = SolidColor(cursorColour()),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (input.text.isEmpty()) LibraryText(hint, size = 17, bold = true, color = InkTertiary, maxLines = 1)
                inner()
            }
        },
    )
}

@Composable
private fun ReadingSummary(state: UiState, stats: CatalogReadingStats?) {
    val totalMillis = stats?.totalMillis ?: 128L * 3_600_000L
    val finished = state.finishedBooks
    val streak = state.i("readingStreak")
    val todayMinutes = ((stats?.todayMillis ?: 42L * 60_000L) / 60_000L).toInt().coerceAtLeast(0)
    val goal = state.i("opt.goal", DAILY_GOAL_DEFAULT).coerceIn(DAILY_GOAL_MIN, DAILY_GOAL_MAX)
    val fraction = (todayMinutes.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        UpperLabel(stringResource(Res.string.lib_profile_summary))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileStat(stringResource(Res.string.lib_profile_total_time), durationText(totalMillis), Modifier.weight(1f))
            ProfileStat(stringResource(Res.string.lib_profile_finished), finished.toString(), Modifier.weight(1f))
            ProfileStat(
                stringResource(Res.string.lib_profile_streak),
                pluralStringResource(Res.plurals.lib_profile_streak_days, streak, streak),
                Modifier.weight(1f),
            )
        }
        // A tablet's day with nothing read yet lies on a grey plane; once read in, it is a card like the figures above it.
        Column(
            Modifier.fillMaxWidth().then(if (tabletLayout() && todayMinutes == 0) Modifier.background(PaperTint) else Modifier.figureCard()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                LibraryText(stringResource(Res.string.lib_profile_today), bold = true)
                LibraryText(
                    stringResource(Res.string.lib_profile_today_progress, todayMinutes, goal),
                    bold = true,
                    serif = true,
                )
            }
            Box(Modifier.fillMaxWidth().height(8.dp).measureGround()) {
                if (fraction > 0f) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(measureColour()))
                }
            }
            if (todayMinutes >= goal) LibraryText(stringResource(Res.string.lib_stats_goal_done))
        }
    }
}

@Composable
private fun ProfileStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.figureCard().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        WholeWords(label, Modifier.fillMaxWidth(), maxLines = 3)
        LibraryText(value, size = 22, bold = true, serif = true, maxLines = 2)
    }
}

/** The colour of a profile choice as this screen shows it: a tablet's own tones, a phone's pale ones, greys where no colour is drawn. */
@Composable
internal fun accentColor(key: String): Color =
    profileColour(key, tablet = tabletLayout(), greys = !drawsColour, tint = PaperTint, lift = PaperLift)

@Composable
internal fun accentLabel(key: String): String = stringResource(
    when (profileAccent(key)) {
        "sage" -> Res.string.lib_profile_accent_sage
        "slate" -> Res.string.lib_profile_accent_slate
        "rose" -> Res.string.lib_profile_accent_rose
        "paper" -> Res.string.lib_profile_accent_paper
        else -> Res.string.lib_profile_accent_amber
    },
)
