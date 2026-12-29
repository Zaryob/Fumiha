package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TabletSettingsNewsTest {
    @Test
    fun nothingToTellShowsNoBand() {
        assertNull(settingsNews(status = "", message = "", failed = "", importing = false, percent = 0))
        // A failure that is no longer on show brings no band of its own.
        assertNull(settingsNews(status = "", message = "", failed = "Sync did not work", importing = false, percent = 0))
    }

    @Test
    fun aDictionaryBeingReadInShowsHowFarItIs() {
        val news = settingsNews(status = "Indexing (42%)", message = "Saved", failed = "", importing = true, percent = 42)
        assertEquals(SettingsNews("Indexing (42%)", failed = false, progress = .42f), news)
        // Before the first step is counted the line is there and empty.
        assertEquals(0f, settingsNews("Adding…", "", "", importing = true, percent = 0)?.progress)
        assertEquals(1f, settingsNews("Indexing", "", "", importing = true, percent = 140)?.progress)
    }

    @Test
    fun whatIsSaidAfterwardsHasNoLine() {
        assertEquals(SettingsNews("Dictionary added"), settingsNews("Dictionary added", "", "", importing = false, percent = 0))
        // The app's own message is no step of the dictionary's, even while one is read in elsewhere.
        assertEquals(SettingsNews("Synced"), settingsNews("", "Synced", "", importing = true, percent = 30))
    }

    @Test
    fun onlyTheMessageThatFailedIsRed() {
        val failed = "Google Drive sync did not work."
        assertEquals(SettingsNews(failed, failed = true), settingsNews("", failed, failed, importing = false, percent = 0))
        // The next thing said is not a failure because the last one was.
        assertEquals(SettingsNews("Synced"), settingsNews("", "Synced", failed, importing = false, percent = 0))
        assertEquals(SettingsNews("No such file", failed = true), settingsNews("No such file", "", "No such file", importing = false, percent = 0))
    }
}
