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
    id in BuiltInPaperTemplateIds || isCustomTemplateId(id)

fun normalizePaperTemplateId(raw: String?, fallback: String = "dot"): String =
    raw?.trim()?.takeIf(::isValidPaperTemplateId) ?: fallback
