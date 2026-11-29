package io.github.zaryob.fumiha.prototype.ui

import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.isCustomTemplateId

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
    val defaultLabel: String,
    val category: PaperTemplateCategory,
)

val BuiltInPaperTemplateCatalog: List<PaperTemplateEntry> = listOf(
    // General (12)
    PaperTemplateEntry("blank", "Boş", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("dot", "Noktalı 1", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("dot-tight", "Noktalı 2", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled", "Yatay Çizgili", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled-wide", "Yatay Çizgiler 16", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("ruled-narrow", "Yatay Çizgili 26", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("grid", "Büyük Izgara", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("grid-small", "Küçük Izgara", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("vertical", "Dikey Çizgiler", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("cornell", "Cornell", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("planner", "Planlayıcı", PaperTemplateCategory.GENERAL),
    PaperTemplateEntry("schedule", "Takvim", PaperTemplateCategory.GENERAL),
    // Work (4)
    PaperTemplateEntry("todo", "Yapılacaklar Listesi", PaperTemplateCategory.WORK),
    PaperTemplateEntry("mckinsey", "McKinsey", PaperTemplateCategory.WORK),
    PaperTemplateEntry("swot", "SWOT Analizi", PaperTemplateCategory.WORK),
    PaperTemplateEntry("five-w", "5N1K Analizi", PaperTemplateCategory.WORK),
    // Study (5)
    PaperTemplateEntry("english-4line", "İngilizce", PaperTemplateCategory.STUDY),
    PaperTemplateEntry("char-grid", "Karakter Karesi", PaperTemplateCategory.STUDY),
    PaperTemplateEntry("music-staff", "Nota Sayfası", PaperTemplateCategory.STUDY),
    PaperTemplateEntry("funnel", "Huni", PaperTemplateCategory.STUDY),
    PaperTemplateEntry("pyramid", "Piramit", PaperTemplateCategory.STUDY),
    // Other (4)
    PaperTemplateEntry("mm-paper", "MM Kağıdı", PaperTemplateCategory.OTHER),
    PaperTemplateEntry("semi-log", "Yarı Logaritmik Kağıt", PaperTemplateCategory.OTHER),
    PaperTemplateEntry("log-log", "Çift Logaritmik Kağıt", PaperTemplateCategory.OTHER),
    PaperTemplateEntry("storyboard-4", "Dörtlü Karikatür", PaperTemplateCategory.OTHER),
    // Cover (5 covers + selection-only cover-none)
    PaperTemplateEntry(COVER_NONE_ID, "Kapaksız", PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-minimal", "Klasik Kapak", PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-band", "Bantlı Kapak", PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-spiral", "Spiralli Kapak", PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-geometric", "Geometrik Kapak", PaperTemplateCategory.COVER),
    PaperTemplateEntry("cover-academic", "Akademik Kapak", PaperTemplateCategory.COVER),
)

private val builtInTemplateLabelsById: Map<String, String> by lazy {
    BuiltInPaperTemplateCatalog.associate { it.id to it.defaultLabel }
}

fun paperTemplateLabel(
    id: String,
    customLabel: ((String) -> String?)? = null,
): String {
    if (isCustomTemplateId(id)) {
        return customLabel?.invoke(id)?.takeIf { it.isNotBlank() } ?: "Özel Şablon"
    }
    return builtInTemplateLabelsById[id] ?: id
}
