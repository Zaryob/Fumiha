package io.github.zaryob.fumiha

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePhotoSyncTest {
    private fun folder() = File(System.getProperty("java.io.tmpdir"), "fumiha-profile-${System.nanoTime()}").apply { mkdirs() }

    @Test
    fun aSyncedPhotoIsWrittenOnceAndBumpsTheRevisionOnlyWhenItChanges() {
        val dir = folder()
        try {
            val bytes = byteArrayOf(1, 2, 3, 4, 5)
            val hash = profilePhotoHash(bytes)
            assertEquals(1, applySyncedProfilePhoto(dir, bytes, hash, 0))
            assertArrayEquals(bytes, File(dir, PROFILE_PHOTO_NAME).readBytes())
            // The same photo again is not rewritten, so the screen does not reload it for nothing.
            assertEquals(1, applySyncedProfilePhoto(dir, bytes, hash, 1))
            // A different photo takes the old one's place in one step.
            val next = byteArrayOf(9, 8, 7)
            assertEquals(2, applySyncedProfilePhoto(dir, next, profilePhotoHash(next), 1))
            assertArrayEquals(next, File(dir, PROFILE_PHOTO_NAME).readBytes())
            assertFalse(File(dir, "$PROFILE_PHOTO_NAME.part").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun removingThePhotoDeletesTheFileAndClearsTheRevision() {
        val dir = folder()
        try {
            val bytes = byteArrayOf(1, 2, 3)
            assertEquals(1, applySyncedProfilePhoto(dir, bytes, profilePhotoHash(bytes), 0))
            assertEquals(0, applySyncedProfilePhoto(dir, null, "", 1))
            assertFalse(File(dir, PROFILE_PHOTO_NAME).exists())
            // Removing one that is not there is still nothing to show.
            assertEquals(0, applySyncedProfilePhoto(dir, null, "", 0))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun theHashIsSixtyFourLowerCaseHexLettersAndDependsOnTheBytes() {
        // Whatever the bytes, the form is what iOS writes too, so the two can compare.
        assertTrue(profilePhotoHash(byteArrayOf(0, -1, 42)).matches(Regex("[0-9a-f]{64}")))
        assertEquals(profilePhotoHash("Fumiha".toByteArray()), profilePhotoHash("Fumiha".toByteArray()))
        assertFalse(profilePhotoHash("Fumiha".toByteArray()) == profilePhotoHash("Fumiha.".toByteArray()))
        // A folder that cannot be made leaves the profile as it was.
        val file = File(System.getProperty("java.io.tmpdir"), "fumiha-not-a-folder-${System.nanoTime()}")
        assertTrue(file.createNewFile())
        try {
            assertNull(applySyncedProfilePhoto(File(file, "profile"), byteArrayOf(1), "x", 0))
        } finally {
            file.delete()
        }
    }
}
