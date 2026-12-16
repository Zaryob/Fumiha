package io.github.zaryob.fumiha.engine

const val CUSTOM_TEMPLATE_PREFIX = "custom:"
const val COVER_NONE_ID = "cover-none"

val CoverTemplateIds: Set<String> = setOf(
    "cover-minimal",
    "cover-band",
    "cover-spiral",
    "cover-geometric",
    "cover-academic",
)

val BuiltInPaperTemplateIds: Set<String> = setOf(
    // General
    "blank",
    "dot",
    "dot-tight",
    "ruled",
    "ruled-wide",
    "ruled-narrow",
    "grid",
    "grid-small",
    "isometric",
    "hexagon",
    "vertical",
    "cornell",
    "planner",
    "schedule",
    // Work
    "todo",
    "mckinsey",
    "swot",
    "five-w",
    // Study
    "english-4line",
    "char-grid",
    "music-staff",
    "funnel",
    "pyramid",
    // Other
    "mm-paper",
    "semi-log",
    "log-log",
    "storyboard-4",
) + CoverTemplateIds

fun isCoverTemplateId(id: String?): Boolean = id != null && id in CoverTemplateIds

fun isCustomTemplateId(id: String?): Boolean =
    id != null && id.startsWith(CUSTOM_TEMPLATE_PREFIX) && id.length > CUSTOM_TEMPLATE_PREFIX.length

fun isValidPaperTemplateId(id: String?): Boolean =
    id in BuiltInPaperTemplateIds || isCustomTemplateId(id) || datedTemplate(id) != null

/** The kinds of planner page that carry a date: one day, or the seven days from a date. */
enum class DatedPlanner(val prefix: String, val days: Long) {
    DAY("day", 1),
    WEEK("week", 7),
}

/** A planner page for the day or week from [start], as a paper id such as `week@2026-12-14`. */
/** Calendar date `(year, month, day)` in ISO proleptic Gregorian form, shared across KMP targets. */
data class CalendarDate(val year: Int, val month: Int, val day: Int) {
    /** Returns the date [days] calendar days after this date. */
    fun plusDays(days: Long): CalendarDate = fromEpochDay(toEpochDay() + days)

    /** ISO-8601 day of week from 1 (Monday) to 7 (Sunday). */
    fun dayOfWeekIso(): Int = (((toEpochDay() + 3L) % 7L + 7L) % 7L).toInt() + 1

    override fun toString(): String {
        val y = year.toString().padStart(4, '0')
        val m = month.toString().padStart(2, '0')
        val d = day.toString().padStart(2, '0')
        return "$y-$m-$d"
    }

    private fun toEpochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    companion object {
        fun parse(iso: String): CalendarDate? {
            val parts = iso.split('-')
            if (parts.size != 3 || parts[0].length != 4 || parts[1].length != 2 || parts[2].length != 2) return null
            val year = parts[0].toIntOrNull() ?: return null
            val month = parts[1].toIntOrNull() ?: return null
            val day = parts[2].toIntOrNull() ?: return null
            if (month !in 1..12 || day !in 1..daysInMonth(year, month)) return null
            return CalendarDate(year, month, day)
        }

        private fun daysInMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }

        private fun fromEpochDay(epochDay: Long): CalendarDate {
            val z = epochDay + 719468L
            val era = (if (z >= 0) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            var y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + if (mp < 10L) 3L else -9L
            if (m <= 2L) y += 1L
            return CalendarDate(y.toInt(), m.toInt(), d.toInt())
        }
    }
}

/** A planner page for the day or week from [start], as a paper id such as `week@2026-12-14`. */
data class DatedTemplate(val kind: DatedPlanner, val start: CalendarDate) {
    val id: String get() = "${kind.prefix}@$start"

    /** The page that follows: the next day, or the next week. */
    fun next(): DatedTemplate = copy(start = start.plusDays(kind.days))
}

private val DATED_ID = Regex("""^(day|week)@(\d{4}-\d{2}-\d{2})$""")

/** The planner page an id names, or null if it is no dated paper. */
fun datedTemplate(id: String?): DatedTemplate? {
    val match = DATED_ID.matchEntire(id ?: return null) ?: return null
    val kind = DatedPlanner.entries.first { it.prefix == match.groupValues[1] }
    val start = CalendarDate.parse(match.groupValues[2]) ?: return null
    return DatedTemplate(kind, start)
}

/** [count] planner pages in a row, from the day or week of [start]. */
fun datedTemplates(kind: DatedPlanner, start: CalendarDate, count: Int): List<String> =
    generateSequence(DatedTemplate(kind, start)) { it.next() }.take(count.coerceAtLeast(0)).map { it.id }.toList()

fun normalizePaperTemplateId(raw: String?, fallback: String = "dot"): String =
    raw?.trim()?.takeIf(::isValidPaperTemplateId) ?: fallback
