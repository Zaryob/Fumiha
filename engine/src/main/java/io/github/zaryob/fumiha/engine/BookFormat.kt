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
    MOBI("MOBI", "application/x-mobipocket-ebook", setOf("mobi", "prc", "azw", "azw3", "kf8")),
    DJVU("DJVU", "image/vnd.djvu", setOf("djvu", "djv"));

    /** Pages are images (PDF, comics, DjVu); everything else reflows to the screen. */
    val isFixedLayout get() = this == PDF || this == CBZ || this == CBR || this == DJVU

    /** Text that reflows and takes the reader's typography. */
    val isReflowable get() = !isFixedLayout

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
            "application/x-mobi8-ebook",
            "application/vnd.amazon.ebook",
            "application/vnd.amazon.mobi8-ebook",
        )
        private val djvuMimes = setOf(
            "image/vnd.djvu",
            "image/x-djvu",
            "image/x.djvu",
            "image/djvu",
        )

        fun detect(name: String, mime: String): BookFormat? {
            val trimmedName = name.trim()
            val extension = trimmedName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            // Zipped FictionBook ("book.fb2.zip" or ".fbz") is read by the FB2 parser.
            if (extension == "fbz" || trimmedName.lowercase().endsWith(".fb2.zip")) return FB2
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
                normalizedMime in djvuMimes -> DJVU
                else -> entries.firstOrNull { it != TXT && it.mime.equals(normalizedMime, ignoreCase = true) }
            }
        }
    }
}
