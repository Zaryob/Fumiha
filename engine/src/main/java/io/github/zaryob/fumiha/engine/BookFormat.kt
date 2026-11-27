package io.github.zaryob.fumiha.engine

enum class BookFormat(
    val label: String,
    val mime: String,
    private val extensions: Set<String> = setOf(label.lowercase()),
) {
    PDF("PDF", "application/pdf"),
    EPUB("EPUB", "application/epub+zip"),
    CBZ("CBZ", "application/vnd.comicbook+zip"),
    CBR("CBR", "application/vnd.comicbook-rar"),
    TXT("TXT", "text/plain"),
    FB2("FB2", "application/x-fictionbook+xml"),
    MOBI("MOBI", "application/x-mobipocket-ebook", setOf("mobi", "prc", "azw"));

    companion object {
        private val pdfMimes = setOf(
            "application/pdf",
            "application/x-pdf",
            "application/acrobat",
            "application/vnd.pdf",
        )
        private val epubMimes = setOf(
            "application/epub+zip",
            "application/epub",
        )
        private val cbzMimes = setOf(
            "application/vnd.comicbook+zip",
            "application/x-cbz",
        )
        private val cbrMimes = setOf(
            "application/vnd.comicbook-rar",
            "application/x-cbr",
        )
        private val fb2Mimes = setOf(
            "application/x-fictionbook+xml",
            "application/x-fictionbook",
        )
        private val mobiMimes = setOf(
            "application/x-mobipocket-ebook",
        )

        fun detect(name: String, mime: String): BookFormat? {
            val trimmedName = name.trim()
            val extension = trimmedName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            if (extension.isNotEmpty()) {
                val byExtension = entries.firstOrNull { extension in it.extensions }
                if (byExtension != null) return byExtension
            }
            val normalizedMime = mime.substringBefore(';').trim().lowercase()
            return when {
                normalizedMime in pdfMimes -> PDF
                normalizedMime in epubMimes -> EPUB
                normalizedMime in cbzMimes -> CBZ
                normalizedMime in cbrMimes -> CBR
                normalizedMime in fb2Mimes -> FB2
                normalizedMime in mobiMimes -> MOBI
                else -> entries.firstOrNull { it != TXT && it.mime.equals(normalizedMime, ignoreCase = true) }
            }
        }
    }
}
