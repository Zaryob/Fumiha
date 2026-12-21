package io.github.zaryob.fumiha

import android.view.KeyEvent
import io.github.zaryob.fumiha.state.ReaderShortcut
import io.github.zaryob.fumiha.state.ShortcutKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderShortcutKeysTest {
    @Test fun theKeysOfTheTableMapToTheReadersShortcuts() {
        assertEquals(ShortcutKey.Left, readerShortcutKey(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(ShortcutKey.Right, readerShortcutKey(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(ShortcutKey.Space, readerShortcutKey(KeyEvent.KEYCODE_SPACE))
        assertEquals(ShortcutKey.F, readerShortcutKey(KeyEvent.KEYCODE_F))
        assertEquals(ShortcutKey.N, readerShortcutKey(KeyEvent.KEYCODE_N))
        assertEquals(ShortcutKey.D, readerShortcutKey(KeyEvent.KEYCODE_D))
        assertEquals(ShortcutKey.BracketLeft, readerShortcutKey(KeyEvent.KEYCODE_LEFT_BRACKET))
        assertEquals(ShortcutKey.BracketRight, readerShortcutKey(KeyEvent.KEYCODE_RIGHT_BRACKET))
        assertNull(readerShortcutKey(KeyEvent.KEYCODE_Z))
    }

    @Test fun ctrlAndMetaAreBothTheCommandKey() {
        assertEquals(ReaderShortcut.FindInBook, readerShortcutFor(KeyEvent.KEYCODE_F, KeyEvent.META_CTRL_ON))
        assertEquals(ReaderShortcut.FindInBook, readerShortcutFor(KeyEvent.KEYCODE_F, KeyEvent.META_META_ON))
        assertEquals(ReaderShortcut.NewNote, readerShortcutFor(KeyEvent.KEYCODE_N, KeyEvent.META_CTRL_ON))
        assertEquals(ReaderShortcut.SplitNotebook, readerShortcutFor(KeyEvent.KEYCODE_D, KeyEvent.META_CTRL_ON))
        assertEquals(
            ReaderShortcut.QuotePrevious,
            readerShortcutFor(KeyEvent.KEYCODE_LEFT_BRACKET, KeyEvent.META_CTRL_ON),
        )
        assertEquals(
            ReaderShortcut.QuoteNext,
            readerShortcutFor(KeyEvent.KEYCODE_RIGHT_BRACKET, KeyEvent.META_CTRL_ON),
        )
    }

    @Test fun thePageKeysAreTheArrowsAndTheSpaceBar() {
        assertEquals(ReaderShortcut.PagePrevious, readerShortcutFor(KeyEvent.KEYCODE_DPAD_LEFT, 0))
        assertEquals(ReaderShortcut.PageNext, readerShortcutFor(KeyEvent.KEYCODE_DPAD_RIGHT, 0))
        assertEquals(ReaderShortcut.PageNext, readerShortcutFor(KeyEvent.KEYCODE_SPACE, 0))
        assertEquals(
            ReaderShortcut.PagePrevious,
            readerShortcutFor(KeyEvent.KEYCODE_SPACE, KeyEvent.META_SHIFT_ON),
        )
    }

    @Test fun aBareLetterOrACommandPageKeyIsNotTheReaders() {
        assertNull(readerShortcutFor(KeyEvent.KEYCODE_F, 0))
        assertNull(readerShortcutFor(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.META_CTRL_ON))
        assertNull(readerShortcutFor(KeyEvent.KEYCODE_SPACE, KeyEvent.META_CTRL_ON))
    }

    @Test fun altNeverCarriesAShortcut() {
        // AltGr arrives as Ctrl+Alt, and `[` and `]` need it on a Turkish keyboard.
        assertNull(
            readerShortcutFor(
                KeyEvent.KEYCODE_LEFT_BRACKET,
                KeyEvent.META_CTRL_ON or KeyEvent.META_ALT_ON,
            ),
        )
        assertNull(readerShortcutFor(KeyEvent.KEYCODE_SPACE, KeyEvent.META_ALT_ON))
    }
}
