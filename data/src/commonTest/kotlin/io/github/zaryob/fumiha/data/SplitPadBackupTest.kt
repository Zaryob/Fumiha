package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.notebook.SPLIT_PAD_SLOT
import io.github.zaryob.fumiha.notebook.SPLIT_PAD_TEXT_SLOT
import io.github.zaryob.fumiha.notebook.planSplitPadCopy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A library whose old drawing split was copied into its notebook still makes a readable file. */
class SplitPadBackupTest {
    private val bookId = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    private val key = BackupBookKey("Kitap.pdf", BookFormat.PDF, 4096L, "Kitap", "Yazar")
    private val pad = """[{"w":3.0,"c":"#1E1D1B","pts":"10,20 30,40","kind":"pen"}]"""

    /** The slots the released reader accepts, written out here so a change to the code shows. */
    private fun releasedReaderAccepts(kind: String, slot: String): Boolean = when (kind) {
        "annotation" -> slot.isNotBlank()
        "ink" -> slot == "notebook" || slot.toIntOrNull()?.let { it > 0 } == true
        "notebook" -> slot == "text"
        "bookmark" -> slot.toIntOrNull()?.let { it > 0 } == true
        else -> false
    }

    @Test
    fun aBackupAfterTheCopyRoundTripsAndHoldsOnlyReadableSlots() {
        val plan = planSplitPadCopy(emptyList(), "dot", pad, "Typed note", "", 3f)
        assertEquals(2, plan.pages.size)
        val attachments = listOf(
            BackupAttachment("ink", SPLIT_PAD_SLOT, pad),
            BackupAttachment("ink", "3", """[{"w":2,"c":"#1E1D1B"}]"""),
            BackupAttachment("notebook", SPLIT_PAD_TEXT_SLOT, "Typed note"),
            BackupAttachment("bookmark", "3", "pdf2:3:page:fit:100:0:0:0"),
        )
        val backup = LibraryBackup(
            shelves = emptyList(),
            books = listOf(BackupBook(bookId, key, null, 10, null, 1L, attachments)),
            studyNotebooks = listOf(BackupStudyNotebook("nb-1", "Kitap", "dot", bookId, key, 2L)),
            studyPages = plan.pages.map { BackupStudyPage("nb-1", it.page, it.payload) },
        )

        val json = backup.toJson()
        val back = LibraryBackup.fromJson(json)
        assertEquals(backup, back)
        // The old records are carried as they were, byte for byte.
        assertEquals(pad, back.books.single().attachments.first { it.slot == SPLIT_PAD_SLOT }.payload)
        assertTrue(back.books.single().attachments.all { releasedReaderAccepts(it.kind, it.slot) })
        assertFalse(json.contains("notebookCopied"))
        assertFalse(json.contains(plan.marker))
        assertTrue(json.contains("inkpad-"))
    }

    @Test
    fun aSlotTheReleasedReaderRefusesNeverReachesTheFile() {
        val backup = LibraryBackup(
            shelves = emptyList(),
            books = listOf(
                BackupBook(
                    bookId, key, null, null, null, null,
                    listOf(
                        BackupAttachment("ink", SPLIT_PAD_SLOT, pad),
                        BackupAttachment("ink", "notebookCopied", "v1|abc|"),
                    ),
                ),
            ),
        )
        val json = backup.toJson()
        assertFalse(json.contains("notebookCopied"))
        val back = LibraryBackup.fromJson(json)
        assertEquals(listOf(BackupAttachment("ink", SPLIT_PAD_SLOT, pad)), back.books.single().attachments)
    }
}
