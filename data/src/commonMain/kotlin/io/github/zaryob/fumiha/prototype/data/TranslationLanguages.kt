package io.github.zaryob.fumiha.prototype.data

data class TranslationLang(val code: String, val label: String)

val TRANSLATION_LANGUAGES = listOf(
    TranslationLang("en", "EN"),
    TranslationLang("tr", "TR"),
    TranslationLang("de", "DE"),
    TranslationLang("fr", "FR"),
    TranslationLang("es", "ES"),
    TranslationLang("it", "IT"),
    TranslationLang("ja", "JA"),
    TranslationLang("ru", "RU"),
    TranslationLang("ar", "AR"),
    TranslationLang("zh", "ZH"),
)

fun normalizeTranslationLang(raw: String, fallback: String): String {
    val clean = raw.trim().lowercase().substringBefore('-').substringBefore('_')
    return if (TRANSLATION_LANGUAGES.any { it.code == clean }) clean else fallback
}
