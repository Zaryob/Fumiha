package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which of the folders an earlier build saved Android's file picker will not let be chosen. */
class LegacyFoldersTest {
    private val root = "/storage/emulated/0"

    @Test fun theWholeDownloadsFolderCannotBeChosen() {
        assertTrue(isFolderOfStorage("$root/Download", root, "Download"))
        assertTrue(isFolderOfStorage("$root/Download/", root, "Download"))
    }

    @Test fun aFolderInsideDownloadsOrElsewhereCan() {
        assertFalse(isFolderOfStorage("$root/Download/Books", root, "Download"))
        assertFalse(isFolderOfStorage("$root/Books", root, "Download"))
        assertFalse(isFolderOfStorage("/storage/1A2B-3C4D/Download", root, "Download"))
        assertFalse(isFolderOfStorage(null, root, "Download"))
    }
}
