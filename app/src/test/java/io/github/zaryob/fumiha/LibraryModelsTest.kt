package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.NotePaperTemplate
import io.github.zaryob.fumiha.data.SortOrder
import io.github.zaryob.fumiha.data.matching
import io.github.zaryob.fumiha.data.resolveBookTitle
import io.github.zaryob.fumiha.data.titleFromFilename
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.BuiltInPaperTemplateIds
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.prototype.ui.BuiltInPaperTemplateCatalog
import io.github.zaryob.fumiha.prototype.ui.paperTemplateLabelRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryModelsTest {
    private val alpha = Book("a", "new-version.pdf", BookFormat.PDF, "Alpha", "Nora Vale", added = 50L)
    private val beta = Book("b", "Beta.epub", BookFormat.EPUB, "Beta Atlas", "Iris Calder", added = 1L, opened = 10L)
    private val gamma = Book("c", "gamma-files.pdf", BookFormat.PDF, "Gamma", added = 3L, opened = 20L)
    private val library = listOf(gamma, alpha, beta)

    @Test fun filesAreDetectedByExtensionOrExactMime() {
        assertEquals(BookFormat.PDF, BookFormat.detect("long Name.PdF", "application/octet-stream"))
        assertEquals(BookFormat.PDF, BookFormat.detect("untitled", "application/x-pdf"))
        assertEquals(BookFormat.PDF, BookFormat.detect("untitled", "application/pdf; charset=binary"))
        assertEquals(BookFormat.EPUB, BookFormat.detect("unknown", BookFormat.EPUB.mime))
        assertEquals(BookFormat.CBZ, BookFormat.detect("issue-01.CBZ", "application/octet-stream"))
        assertEquals(BookFormat.CBR, BookFormat.detect("issue-02.cbr", "application/octet-stream"))
        assertEquals(BookFormat.TXT, BookFormat.detect("notes.txt", "text/plain"))
        assertEquals(BookFormat.FB2, BookFormat.detect("novel.fb2", "application/octet-stream"))
        assertEquals(BookFormat.MOBI, BookFormat.detect("reader.mobi", "application/octet-stream"))
        assertEquals(BookFormat.MOBI, BookFormat.detect("reader.azw", "application/octet-stream"))
        assertEquals(BookFormat.MOBI, BookFormat.detect("reader.prc", "application/octet-stream"))
        assertNull(BookFormat.detect("pdf", "text/plain"))
        assertNull(BookFormat.detect("book.zip", "application/zip"))
        assertNull(BookFormat.detect("archive.bin", "application/octet-stream"))
    }

    @Test fun queryMatchesSeriesAndTags() {
        val tagged = alpha.copy(series = "Yolculuk Defteri", seriesIndex = 2, tags = listOf("tarih", "mimari"))
        val second = beta.copy(series = "Yolculuk Defteri", seriesIndex = 1, tags = listOf("roman"))
        val items = listOf(tagged, second, gamma)
        assertEquals(listOf(tagged, second), items.matching("yolculuk", null, SortOrder.TITLE))
        assertEquals(listOf(tagged), items.matching("mimari", null, SortOrder.TITLE))
    }

    @Test fun queryMatchesAcrossTitleAuthorAndFilename() {
        assertEquals(listOf(alpha), library.matching("  noRA \t version ", BookFormat.PDF, SortOrder.TITLE))
        assertEquals(listOf(beta), library.matching("atl Iris", null, SortOrder.TITLE))
        assertEquals(emptyList<Book>(), library.matching("Nora", BookFormat.EPUB, SortOrder.TITLE))
    }

    @Test fun sortsKeepUnknownAuthorsAndOpenTimesAtTheEnd() {
        assertEquals(listOf(alpha, beta, gamma), library.matching("", null, SortOrder.TITLE))
        assertEquals(listOf(beta, alpha, gamma), library.matching("", null, SortOrder.AUTHOR))
        assertEquals(listOf(alpha, gamma, beta), library.matching("", null, SortOrder.ADDED))
        assertEquals(listOf(gamma, beta, alpha), library.matching("", null, SortOrder.OPENED))
        assertEquals(listOf(gamma, beta, alpha), library.matching("", null, SortOrder.TITLE_DESC))
        assertEquals(listOf(alpha, beta, gamma), library.matching("", null, SortOrder.AUTHOR_DESC))
        assertEquals(listOf(beta, gamma, alpha), library.matching("", null, SortOrder.ADDED_ASC))
        assertEquals(listOf(beta, gamma, alpha), library.matching("", null, SortOrder.OPENED_ASC))
        val large = alpha.copy(size = 900L)
        val small = beta.copy(size = 200L)
        val sizes = listOf(large, gamma, small)
        assertEquals(listOf(small, large, gamma), sizes.matching("", null, SortOrder.SIZE))
        assertEquals(listOf(large, small, gamma), sizes.matching("", null, SortOrder.SIZE_DESC))
    }

    @Test fun prefersLocationFromTheActiveTreeAndFolder() {
        val first = BookLocation("treeA", "root", "content://a")
        val second = BookLocation("treeB", "nested", "content://b")
        val book = alpha.copy(locations = listOf(first, second))
        assertEquals(second, book.location("treeB", "nested"))
        assertEquals(first, book.location("missing"))
        assertNull(alpha.location())
    }

    @Test fun resolveBookTitleFiltersPlaceholdersAndBlankNames() {
        assertEquals("Design Patterns Paper", resolveBookTitle("untitled", "Design_Patterns-Paper.pdf"))
        assertEquals("Clean Title", resolveBookTitle("Clean Title", "ignored_file.pdf"))
        assertEquals("lecture notes 2", resolveBookTitle("  Untitled Document ", "dir/lecture_notes_2.pdf"))
    }

    @Test fun notePaperTemplateAndCatalogSupportBuiltInAndCustomIds() {
        assertEquals(NotePaperTemplate.DOT, NotePaperTemplate.fromId("unknown"))
        assertEquals(NotePaperTemplate.GRID, NotePaperTemplate.fromId("grid"))
        assertEquals("custom:abc-123", NotePaperTemplate.fromId("custom:abc-123").id)
        assertEquals("cornell", NotePaperTemplate.fromId("cornell").id)
        assertEquals(31, BuiltInPaperTemplateCatalog.size)
        assertEquals(BuiltInPaperTemplateIds, BuiltInPaperTemplateCatalog.map { it.id }.toSet() - COVER_NONE_ID)
        // Every paper has a name of its own, in each language.
        assertEquals(BuiltInPaperTemplateCatalog.size, BuiltInPaperTemplateCatalog.map { it.label }.toSet().size)
        assertEquals(null, paperTemplateLabelRes("custom:abc-123"))
    }

    @Test fun aTitleReadFromAFileNameLeavesOutWhatIsNotTheTitle() {
        // Fields set apart by " -- ", signed by the site: the first is the title.
        assertEquals("Her Şey Ne Anlama Geliyor", titleFromFilename(
            "Her Şey Ne Anlama Geliyor -- Thomas Nagel -- 1_, 2004 -- Paradigma Yayınları -- c0b11ce6101fbc3ab5490fdbc1190bb5 -- Anna’s Archive.pdf"))
        assertEquals("Kendime Düşünceler", titleFromFilename(
            "Kendime Düşünceler -- Marcus Aurelius -- 4 2019 -- Türkiye İş Bankası Kültür Yayınları -- 9786052954027 -- de7b1e374435eb16138427f9e4a84da4 -- Annas Archive.pdf"))
        assertEquals("Eristik Diyalektik - Haklı Çıkma Sanatı", titleFromFilename(
            "Eristik Diyalektik - Haklı Çıkma Sanatı -- Arthur Schopenhauer -- Sel Yayıncılık, 2012 -- 9789755705507 -- 00e87cf21c7b9569a1f7f2f7260e5f0e -- Anna’s Archive.pdf"))
        // The site's name and "(year, publisher)" at the end go; author and title both stay, since either may come first.
        assertEquals("Platon, - Devlet", titleFromFilename("Platon, - Devlet (2006, İş Bankası Kültür Yayınları) - libgen.li.epub"))
        assertEquals("Sigmund Freud - Düşlerin Yorumu (2.Kitap) 2",
            titleFromFilename("Sigmund Freud - Düşlerin Yorumu (2.Kitap) 2 (1996, Payel Yayınevi) - libgen.li.pdf"))
        assertEquals("JRR Tolkien - Silmarillion 2010 İthaki Yayınları", titleFromFilename("JRR Tolkien - Silmarillion 2010 İthaki Yayınları - libgenli.pdf"))
        assertEquals("Some Book", titleFromFilename("Some Book (z-lib.org).epub"))
        // "_ " stands for the colon a file name cannot hold.
        assertEquals("Sonsuza Tanıklık: Seçme Yazılar - Emmanuel Levinas",
            titleFromFilename("Sonsuza Tanıklık_ Seçme Yazılar - Emmanuel Levinas (2003, Metis Yayınları) - libgen.li.pdf"))
        // Names that are only a name are read as before.
        assertEquals("Design Patterns Paper", titleFromFilename("Design_Patterns-Paper.pdf"))
        assertEquals("lecture notes 2", titleFromFilename("dir/lecture_notes_2.pdf"))
        assertEquals("Stefano Elio D Anna - Tanrılar Okulu", titleFromFilename("Stefano Elio D_Anna - Tanrılar Okulu.pdf"))
        // Two dashes alone do not make a catalogue entry.
        assertEquals("Notes -- Draft", titleFromFilename("Notes -- Draft.txt"))
        assertEquals("", titleFromFilename("libgen.li.pdf"))
    }

    @Test fun aTitleWrittenIntoTheFileByADownloadSiteIsReadAsItsFileNameIs() {
        val file = "Her Şey Ne Anlama Geliyor -- Thomas Nagel -- 1_, 2004 -- Paradigma Yayınları -- c0b11ce6101fbc3ab5490fdbc1190bb5 -- Anna’s Archive.pdf"
        val written = "Her Şey Ne Anlama Geliyor Thomas Nagel 1 , 2004 Paradigma Yayınları c0b11ce6101fbc3ab5490fdbc1190bb5 Anna’s Archive"
        assertEquals("Her Şey Ne Anlama Geliyor", resolveBookTitle(written, file))
        // With a file name that does not help, the signature, checksum and ISBN still go.
        assertEquals("Kendime Düşünceler Marcus Aurelius 4 2019 Türkiye İş Bankası Kültür Yayınları", resolveBookTitle(
            "Kendime Düşünceler Marcus Aurelius 4 2019 Türkiye İş Bankası Kültür Yayınları 9786052954027 de7b1e374435eb16138427f9e4a84da4 Annas Archive",
            "book.pdf"))
        // A title of its own is left as it is, whatever the file is called.
        assertEquals("The Archive of Anna", resolveBookTitle("The Archive of Anna", "x -- y -- z -- Anna’s Archive.pdf"))
        assertEquals("Homo Deus: Yarının Kısa Tarihi", resolveBookTitle("Homo Deus: Yarının Kısa Tarihi", "homo-deus - libgen.li.pdf"))
    }
}
