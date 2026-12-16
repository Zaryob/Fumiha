package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.runtime.Composable
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.prototype.ui.resources.Res
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_blank
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_char_grid
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cornell
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cover_academic
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cover_band
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cover_geometric
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cover_minimal
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cover_none
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_cover_spiral
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_custom
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_day
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_dot
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_dot_tight
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_english_4line
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_five_w
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_funnel
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_grid
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_grid_small
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_hexagon
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_isometric
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_log_log
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_mckinsey
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_mm_paper
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_music_staff
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_planner
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_pyramid
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_ruled
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_ruled_narrow
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_ruled_wide
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_schedule
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_semi_log
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_storyboard_4
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_swot
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_todo
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_vertical
import io.github.zaryob.fumiha.prototype.ui.resources.paper_tpl_week
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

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
    val label: StringResource,
    val category: PaperTemplateCategory,
)

val BuiltInPaperTemplateCatalog: List<PaperTemplateEntry> = listOf(
    // General (14)
    PaperTemplateEntry("blank", Res.string.paper_tpl_blank, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("dot", Res.string.paper_tpl_dot, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("dot-tight", Res.string.paper_tpl_dot_tight, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled", Res.string.paper_tpl_ruled, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled-wide", Res.string.paper_tpl_ruled_wide, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled-narrow", Res.string.paper_tpl_ruled_narrow, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("grid", Res.string.paper_tpl_grid, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("grid-small", Res.string.paper_tpl_grid_small, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("isometric", Res.string.paper_tpl_isometric, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("hexagon", Res.string.paper_tpl_hexagon, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("vertical", Res.string.paper_tpl_vertical, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("cornell", Res.string.paper_tpl_cornell, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("planner", Res.string.paper_tpl_planner, PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("schedule", Res.string.paper_tpl_schedule, PaperTemplateCategory.GENERAL),
    // Work (4)
    PaperTemplateEntry("todo", Res.string.paper_tpl_todo, PaperTemplateCategory.WORK),
    PaperTemplateEntry("mckinsey", Res.string.paper_tpl_mckinsey, PaperTemplateCategory.WORK),
    PaperTemplateEntry("swot", Res.string.paper_tpl_swot, PaperTemplateCategory.WORK),
    PaperTemplateEntry("five-w", Res.string.paper_tpl_five_w, PaperTemplateCategory.WORK),
    // Study (5)
    PaperTemplateEntry("english-4line", Res.string.paper_tpl_english_4line, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("char-grid", Res.string.paper_tpl_char_grid, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("music-staff", Res.string.paper_tpl_music_staff, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("funnel", Res.string.paper_tpl_funnel, PaperTemplateCategory.STUDY),
    PaperTemplateEntry("pyramid", Res.string.paper_tpl_pyramid, PaperTemplateCategory.STUDY),
    // Other (4)
    PaperTemplateEntry("mm-paper", Res.string.paper_tpl_mm_paper, PaperTemplateCategory.OTHER),
    PaperTemplateEntry("semi-log", Res.string.paper_tpl_semi_log, PaperTemplateCategory.OTHER),
    PaperTemplateEntry("log-log", Res.string.paper_tpl_log_log, PaperTemplateCategory.OTHER),
    PaperTemplateEntry("storyboard-4", Res.string.paper_tpl_storyboard_4, PaperTemplateCategory.OTHER),
    // Cover (5 covers + selection-only cover-none)
    PaperTemplateEntry(COVER_NONE_ID, Res.string.paper_tpl_cover_none, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-minimal", Res.string.paper_tpl_cover_minimal, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-band", Res.string.paper_tpl_cover_band, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-spiral", Res.string.paper_tpl_cover_spiral, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-geometric", Res.string.paper_tpl_cover_geometric, PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-academic", Res.string.paper_tpl_cover_academic, PaperTemplateCategory.COVER),
)

private val builtInTemplateLabelsById: Map<String, StringResource> by lazy {
    BuiltInPaperTemplateCatalog.associate { it.id to it.label }
}

/** The name of a paper in the language of the screen; [customLabel] names a paper the user brought. */
@Composable
fun paperTemplateName(id: String, customLabel: (String) -> String? = { null }): String {
    if (isCustomTemplateId(id)) {
        return customLabel(id)?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.paper_tpl_custom)
    }
    datedTemplate(id)?.let { dated ->
        val kind = stringResource(if (dated.kind == DatedPlanner.DAY) Res.string.paper_tpl_day else Res.string.paper_tpl_week)
        return "$kind · ${formatDatedTemplateDate(dated.start)}"
    }
    return builtInTemplateLabelsById[id]?.let { stringResource(it) } ?: id
}

/** The string naming a built-in paper, or null for a paper the user brought. */
fun paperTemplateLabelRes(id: String): StringResource? = builtInTemplateLabelsById[id]
