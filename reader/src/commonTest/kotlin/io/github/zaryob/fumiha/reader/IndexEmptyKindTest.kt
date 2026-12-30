package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class IndexEmptyKindTest {
    @Test fun selectsContextualEmptyStateForBookmarksNotesAndFilters() {
        assertEquals(IndexEmptyKind.BOOKMARKS, indexEmptyKind("bm", fixed = false, hasAnyNotes = false, filterActive = false))
        assertEquals(IndexEmptyKind.NOTES_EMPTY, indexEmptyKind("notes", fixed = false, hasAnyNotes = false, filterActive = false))
        assertEquals(IndexEmptyKind.NOTES_FILTERED, indexEmptyKind("notes", fixed = false, hasAnyNotes = true, filterActive = false))
        assertEquals(IndexEmptyKind.NOTES_FILTERED, indexEmptyKind("notes", fixed = false, hasAnyNotes = false, filterActive = true))
        assertEquals(IndexEmptyKind.FIXED_NO_TOC, indexEmptyKind("toc", fixed = true, hasAnyNotes = false, filterActive = false))
        assertEquals(IndexEmptyKind.GENERIC, indexEmptyKind("toc", fixed = false, hasAnyNotes = false, filterActive = false))
    }
}
