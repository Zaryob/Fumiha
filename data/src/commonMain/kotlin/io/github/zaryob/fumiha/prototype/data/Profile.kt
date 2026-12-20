package io.github.zaryob.fumiha.prototype.data

/** The local reader profile's limits. The profile is kept on this device only; phase 3 syncs it. */
const val PROFILE_NAME_LIMIT = 40
const val PROFILE_BIO_LIMIT = 160
const val PROFILE_CURRENT_LIMIT = 80
const val PROFILE_GENRE_LIMIT = 5
const val PROFILE_GENRE_LENGTH = 24

/** The accents the profile header may wear; all are light enough to stay legible on e-ink. */
val profileAccents = listOf("amber", "sage", "slate", "rose", "paper")
const val PROFILE_ACCENT_DEFAULT = "amber"

/** An accent from storage, or the default when it is unknown. */
fun profileAccent(value: String): String = value.takeIf { it in profileAccents } ?: PROFILE_ACCENT_DEFAULT

/** The one or two letters a photo placeholder shows: the first letter of the first two words. */
fun profileInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when (words.size) {
        0 -> ""
        1 -> words[0].take(1).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

/** Trims, drops blanks and duplicates, and keeps the five genres the profile can hold. */
fun normalizedProfileGenres(genres: List<String>): List<String> = genres
    .map { it.trim().take(PROFILE_GENRE_LENGTH) }
    .filter { it.isNotEmpty() }
    .distinctBy { it.lowercase() }
    .take(PROFILE_GENRE_LIMIT)

/** The streak looks back over this many calendar days, today last, on both platforms. */
const val READING_STREAK_WINDOW_DAYS = 366

/**
 * Consecutive days read, counted back from today. [daysMillis] ends with today, oldest first, and
 * covers [READING_STREAK_WINDOW_DAYS] days. A day that has only just started counts through
 * [activeTodayExtraMillis], the session not yet written down.
 */
fun readingStreakDays(daysMillis: List<Long>, activeTodayExtraMillis: Long = 0L): Int {
    if (daysMillis.isEmpty()) return if (activeTodayExtraMillis > 0L) 1 else 0
    val adjusted = daysMillis.toMutableList()
    adjusted[adjusted.lastIndex] = adjusted.last() + activeTodayExtraMillis.coerceAtLeast(0L)
    var index = adjusted.lastIndex
    // A day not read yet does not break a streak that ran until yesterday.
    if (adjusted[index] <= 0L && adjusted.size >= 2) index--
    var streak = 0
    while (index >= 0 && adjusted[index] > 0L) {
        streak++
        index--
    }
    return streak
}
