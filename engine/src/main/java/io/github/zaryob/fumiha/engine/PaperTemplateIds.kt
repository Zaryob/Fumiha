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
data class DatedTemplate(val kind: DatedPlanner, val start: java.time.LocalDate) {
    val id: String get() = "${kind.prefix}@$start"

    /** The page that follows: the next day, or the next week. */
    fun next(): DatedTemplate = copy(start = start.plusDays(kind.days))
}

private val DATED_ID = Regex("""^(day|week)@(\d{4}-\d{2}-\d{2})$""")

/** The planner page an id names, or null if it is no dated paper. */
fun datedTemplate(id: String?): DatedTemplate? {
    val match = DATED_ID.matchEntire(id ?: return null) ?: return null
    val kind = DatedPlanner.entries.first { it.prefix == match.groupValues[1] }
    val start = runCatching { java.time.LocalDate.parse(match.groupValues[2]) }.getOrNull() ?: return null
    return DatedTemplate(kind, start)
}

/** [count] planner pages in a row, from the day or week of [start]. */
fun datedTemplates(kind: DatedPlanner, start: java.time.LocalDate, count: Int): List<String> =
    generateSequence(DatedTemplate(kind, start)) { it.next() }.take(count.coerceAtLeast(0)).map { it.id }.toList()

fun normalizePaperTemplateId(raw: String?, fallback: String = "dot"): String =
    raw?.trim()?.takeIf(::isValidPaperTemplateId) ?: fallback
