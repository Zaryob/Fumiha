package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LibraryBackupTest {
    private val sampleId = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun roundTripsFullV2BackupWithSpecialCharacters() {
        val key = BackupBookKey(
            filename = "Aşkın \"Metafiziği\"\n2026.pdf",
            format = BookFormat.PDF,
            size = 4096L,
            title = "Aşkın\t\"Metafiziği\"",
            author = "Schopenhauer \\ Arthur",
        )
        val backup = LibraryBackup(
            shelves = listOf("Felsefe", "日本語の本"),
            books = listOf(
                BackupBook(
                    id = sampleId,
                    key = key,
                    shelf = "Felsefe",
                    progress = 42,
                    location = "pdf2:12:page:fit:100:0:0:0",
                    opened = 1_765_000_000_000L,
                    attachments = listOf(
                        BackupAttachment("bookmark", "3", "pdf2:3:page:fit:100:0:0:0"),
                        BackupAttachment("annotation", "3:1", "{\"quote\":\"merhaba\"}"),
                        BackupAttachment("ink", "3", "[{\"w\":2,\"c\":\"#1E1D1B\"}]"),
                        BackupAttachment("notebook", "text", "Kısa not"),
                    ),
                ),
            ),
            studyNotebooks = listOf(
                BackupStudyNotebook(
                    id = "nb-1",
                    title = "Defter \"1\"",
                    template = "cornell",
                    bookId = sampleId,
                    bookKey = key,
                    updatedAt = 1_765_000_000_123L,
                    cover = "cover-minimal",
                ),
            ),
            studyEntries = listOf(
                BackupStudyEntry(
                    id = "entry-1",
                    notebookId = "nb-1",
                    kind = "quote",
                    body = "Yorum satırı",
                    quote = "Alıntı",
                    bookId = sampleId,
                    bookKey = key,
                    bookTitle = key.title,
                    page = 3,
                    location = "pdf2:3:page:fit:100:0:0:0",
                    inkPayload = null,
                    createdAt = 1_765_000_000_200L,
                    sortOrder = 0,
                ),
            ),
            studyPages = listOf(
                BackupStudyPage(
                    notebookId = "nb-1",
                    page = 0,
                    payload = "{\"items\":[],\"strokes\":[]}",
                ),
            ),
        )

        val encoded = backup.toJson()
        val decoded = LibraryBackup.fromJson(encoded)
        assertEquals(backup, decoded)
    }

    @Test
    fun readsV1BackupAndSkipsUnknownFields() {
        val raw = """
            {
              "version": 1,
              "extraFlag": true,
              "extraMeta": {"nested": [1, -2.5e1, null, "x"]},
              "shelves": ["Classics"],
              "books": [
                {
                  "id": "$sampleId",
                  "filename": "book.epub",
                  "format": "EPUB",
                  "size": 100,
                  "title": "Book",
                  "author": "Author",
                  "unknown": 99,
                  "attachments": []
                }
              ]
            }
        """.trimIndent()

        val decoded = LibraryBackup.fromJson(raw)
        assertEquals(listOf("Classics"), decoded.shelves)
        assertEquals(1, decoded.books.size)
        assertEquals(BookFormat.EPUB, decoded.books[0].key.format)
        assertEquals(emptyList(), decoded.studyNotebooks)
        assertEquals(emptyList(), decoded.studyEntries)
        assertEquals(emptyList(), decoded.studyPages)
    }

    @Test
    fun rejectsMalformedOrInvalidBackups() {
        val valid = LibraryBackup(
            shelves = listOf("Shelf"),
            books = listOf(
                BackupBook(
                    id = sampleId,
                    key = BackupBookKey("a.pdf", BookFormat.PDF, 10, "A", ""),
                    shelf = null,
                    progress = 50,
                    location = null,
                    opened = 0L,
                    attachments = emptyList(),
                ),
            ),
        ).toJson()

        assertFailsWith<IllegalArgumentException> { LibraryBackup.fromJson(valid.dropLast(1)) }
        assertFailsWith<IllegalArgumentException> { LibraryBackup.fromJson("$valid trailing") }
        assertFailsWith<IllegalArgumentException> {
            LibraryBackup.fromJson("""{"version":3,"shelves":[],"books":[]}""")
        }
        assertFailsWith<IllegalArgumentException> {
            LibraryBackup.fromJson("""{"version":2,"shelves":["   "],"books":[]}""")
        }
        assertFailsWith<IllegalArgumentException> {
            LibraryBackup.fromJson(
                """{"version":2,"shelves":[],"books":[{"id":"short","filename":"a.pdf","format":"PDF","size":1,"title":"A","author":"","attachments":[]}]}""",
            )
        }
        assertFailsWith<IllegalArgumentException> {
            LibraryBackup.fromJson(
                """{"version":2,"shelves":[],"books":[{"id":"$sampleId","filename":"a.pdf","format":"PDF","size":1,"title":"A","author":"","progress":101,"attachments":[]}]}""",
            )
        }
        assertFailsWith<IllegalArgumentException> {
            LibraryBackup.fromJson(
                """{"version":2,"shelves":[],"books":[{"id":"$sampleId","filename":"a.pdf","format":"PDF","size":1,"title":"A","author":"","attachments":[["bookmark","0","1"]]}]}""",
            )
        }
    }
}
