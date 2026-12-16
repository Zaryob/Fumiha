package io.github.zaryob.fumiha.prototype.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.zaryob.fumiha.engine.toLocalDate

enum class PaperTemplateCategory(val id: String) {
    RECENT("recent"),
    GENERAL("general"),
    WORK("work"),
    STUDY("study"),
    OTHER("other"),
    COVER("cover"),
    CUSTOM("custom"),
}

data class PaperTemplateEntry(
    val id: String,
    @StringRes val label: Int,
    val category: PaperTemplateCategory,
)

val BuiltInPaperTemplateCatalog: List<PaperTemplateEntry> = listOf(
    // General (14)
    PaperTemplateEntry("blank", R.string.paper_tpl_blank, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("dot", R.string.paper_tpl_dot, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("dot-tight", R.string.paper_tpl_dot_tight, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled", R.string.paper_tpl_ruled, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled-wide", R.string.paper_tpl_ruled_wide, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled-narrow", R.string.paper_tpl_ruled_narrow, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("grid", R.string.paper_tpl_grid, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("grid-small", R.string.paper_tpl_grid_small, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("isometric", R.string.paper_tpl_isometric, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("hexagon", R.string.paper_tpl_hexagon, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("vertical", R.string.paper_tpl_vertical, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("cornell", R.string.paper_tpl_cornell, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("planner", R.string.paper_tpl_planner, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("schedule", R.string.paper_tpl_schedule, PaperTemplateCategory.GENERAL),
    // Work (4)
    PaperTemplateEntry("todo", R.string.paper_tpl_todo, PaperTemplateCategory.WORK),
    PaperTemplateEntry("mckinsey", R.string.paper_tpl_mckinsey, PaperTemplateCategory.WORK),
    PaperTemplateEntry("swot", R.string.paper_tpl_swot, PaperTemplateCategory.WORK),
    PaperTemplateEntry("five-w", R.string.paper_tpl_five_w, PaperTemplateCategory.WORK),
    // Study (5)
    PaperTemplateEntry("english-4line", R.string.paper_tpl_english_4line, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("char-grid", R.string.paper_tpl_char_grid, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("music-staff", R.string.paper_tpl_music_staff, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("funnel", R.string.paper_tpl_funnel, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("pyramid", R.string.paper_tpl_pyramid, PaperTemplateCategory.STUDY),
    // Other (4)
    PaperTemplateEntry("mm-paper", R.string.paper_tpl_mm_paper, PaperTemplateCategory.OTHER),
    PaperTemplateEntry("semi-log", R.string.paper_tpl_semi_log, PaperTemplateCategory.OTHER),
    PaperTemplateEntry("log-log", R.string.paper_tpl_log_log, PaperTemplateCategory.OTHER),
    PaperTemplateEntry("storyboard-4", R.string.paper_tpl_storyboard_4, PaperTemplateCategory.OTHER),
    // Cover (5 covers + selection-only cover-none)
    PaperTemplateEntry(COVER_NONE_ID, R.string.paper_tpl_cover_none, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-minimal", R.string.paper_tpl_cover_minimal, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-band", R.string.paper_tpl_cover_band, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-spiral", R.string.paper_tpl_cover_spiral, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-geometric", R.string.paper_tpl_cover_geometric, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-academic", R.string.paper_tpl_cover_academic, PaperTemplateCategory.COVER),
)

private val builtInTemplateLabelsById: Map<String, Int> by lazy {
    BuiltInPaperTemplateCatalog.associate { it.id to it.label }
}

/** The name of a paper in the language of the screen; [customLabel] names a paper the user brought. */
@Composable
fun paperTemplateName(id: String, customLabel: (String) -> String? = { null }): String {
    if (isCustomTemplateId(id)) {
        return customLabel(id)?.takeIf { it.isNotBlank() } ?: stringResource(R.string.paper_tpl_custom)
    }
    datedTemplate(id)?.let { dated ->
        val kind = stringResource(if (dated.kind == DatedPlanner.DAY) R.string.paper_tpl_day else R.string.paper_tpl_week)
        val locale = LocalConfiguration.current.locales[0]
        return "$kind · ${DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(dated.start.toLocalDate())}"
    }
    return builtInTemplateLabelsById[id]?.let { stringResource(it) } ?: id
}

/** The string naming a built-in paper, or null for a paper the user brought. */
@StringRes
fun paperTemplateLabelRes(id: String): Int? = builtInTemplateLabelsById[id]
