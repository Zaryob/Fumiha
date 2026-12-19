package io.github.zaryob.fumiha

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.BackupStudyNotebook
import io.github.zaryob.fumiha.data.DriveSync
import io.github.zaryob.fumiha.data.LibraryBackup
import io.github.zaryob.fumiha.data.SyncState
import io.github.zaryob.fumiha.data.SyncStore
import io.github.zaryob.fumiha.data.SyncUnreadableException
import io.github.zaryob.fumiha.data.mergeSync
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A sync from end to end against a folder kept in memory, with settings and files of its own. */
@RunWith(AndroidJUnit4::class)
class DriveSyncFlowTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "drive-flow-test"

    /** The folder, and what another device does to it at an awkward moment. */
    private class Folder(var text: String? = null) : SyncStore {
        var writes = 0
        var beforeCheck: (() -> Unit)? = null
        override fun find() = text?.let { "file" }
        override fun read(id: String) = text!!
        override fun holds(id: String, text: String): Boolean {
            beforeCheck?.also { beforeCheck = null }?.invoke()
            return this.text == text
        }
        override fun write(id: String?, json: String) {
            text = json
            writes++
        }
    }

    private fun notebook(id: String) = BackupStudyNotebook(id, id, "dot", bookId = null, bookKey = null, updatedAt = 10)
    private fun state(vararg notebooks: String) =
        SyncState(LibraryBackup(emptyList(), emptyList(), notebooks.map(::notebook)), emptyMap(), 0)
    private fun SyncState.notebooks() = library.studyNotebooks.map { it.id }.sorted()
    private fun Folder.notebooks() = SyncState.read(text!!).notebooks()

    @Before fun setUp() {
        tearDown()
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString("refresh", "test").commit()
    }

    @After fun tearDown() {
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        context.filesDir.resolve("sync/$name-base.json").delete()
    }

    @Test fun whatWasMergedCountsAsAgreedOnlyOnceThisDeviceHasTakenIt() {
        val folder = Folder()
        val drive = DriveSync(context, folder, name)
        drive.accept(drive.sync(state("n")))
        assertEquals(listOf("n"), folder.notebooks())
        // The other device adds a notebook.
        folder.text = mergeSync(state("m"), SyncState.read(folder.text!!)).toJson()
        // This device merges it, and is stopped before it has taken the result.
        assertEquals(listOf("m", "n"), drive.sync(state("n")).merged.notebooks())
        // It still has only its own notebook; the other device's must not look removed here.
        val again = drive.sync(state("n"))
        assertEquals(listOf("m", "n"), again.merged.notebooks())
        assertEquals(listOf("m", "n"), folder.notebooks())
        // Once it has taken both, removing one here does remove it there.
        drive.accept(again)
        drive.accept(drive.sync(state("n")))
        assertEquals(listOf("n"), folder.notebooks())
    }

    @Test fun theTokenIsNotKeptInTheClear() {
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val drive = DriveSync(context, Folder(), name)
        // Reading it once seals what an earlier version left in the clear; it still signs the device in.
        drive.accept(drive.sync(state("n")))
        assertFalse(prefs.contains("refresh"))
        assertFalse(prefs.all.values.any { it == "test" })
        assertTrue(prefs.getString("refresh.sealed", "")!!.length > 20)
        drive.accept(DriveSync(context, Folder(), name).sync(state("n")))
    }

    @Test fun aCopyThatCannotBeReadIsLeftAsItIs() {
        val newer = """{"version":99,"settings":{},"library":{}}"""
        val folder = Folder(newer)
        val drive = DriveSync(context, folder, name)
        assertThrows(SyncUnreadableException::class.java) { drive.sync(state("n")) }
        assertEquals(newer, folder.text)
        assertEquals(0, folder.writes)
        assertFalse(context.filesDir.resolve("sync/$name-base.json").exists())
    }

    @Test fun aCopyAnotherDeviceWroteMeanwhileIsReadAgainNotWrittenOver() {
        val folder = Folder()
        val drive = DriveSync(context, folder, name)
        drive.accept(drive.sync(state("n")))
        // While this device is between reading and writing, the other one writes its new notebook.
        folder.beforeCheck = { folder.text = mergeSync(state("m"), SyncState.read(folder.text!!)).toJson() }
        val merged = drive.sync(state("n", "k"))
        assertEquals(listOf("k", "m", "n"), merged.merged.notebooks())
        assertEquals(listOf("k", "m", "n"), folder.notebooks())
        assertTrue(folder.writes >= 2)
    }
}
