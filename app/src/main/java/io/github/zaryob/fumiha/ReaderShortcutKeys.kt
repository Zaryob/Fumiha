package io.github.zaryob.fumiha

import android.view.KeyEvent
import io.github.zaryob.fumiha.state.ReaderShortcut
import io.github.zaryob.fumiha.state.ShortcutKey
import io.github.zaryob.fumiha.state.readerShortcut

/**
 * The reader shortcut an Android key and its modifiers stand for, or null for one the reader does
 * not bind. Ctrl answers as the command key that ⌘ is on Apple platforms; Meta answers too, so a
 * keyboard that sends the Super key works like one that sends Ctrl.
 */
internal fun readerShortcutFor(keyCode: Int, metaState: Int): ReaderShortcut? {
    val key = readerShortcutKey(keyCode) ?: return null
    return readerShortcut(
        key = key,
        command = metaState and (KeyEvent.META_CTRL_ON or KeyEvent.META_META_ON) != 0,
        shift = metaState and KeyEvent.META_SHIFT_ON != 0,
        alt = metaState and KeyEvent.META_ALT_ON != 0,
    )
}

/** The table key an Android key code is, or null for one the reader does not bind. */
internal fun readerShortcutKey(keyCode: Int): ShortcutKey? = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_LEFT -> ShortcutKey.Left
    KeyEvent.KEYCODE_DPAD_RIGHT -> ShortcutKey.Right
    KeyEvent.KEYCODE_SPACE -> ShortcutKey.Space
    KeyEvent.KEYCODE_F -> ShortcutKey.F
    KeyEvent.KEYCODE_N -> ShortcutKey.N
    KeyEvent.KEYCODE_D -> ShortcutKey.D
    KeyEvent.KEYCODE_LEFT_BRACKET -> ShortcutKey.BracketLeft
    KeyEvent.KEYCODE_RIGHT_BRACKET -> ShortcutKey.BracketRight
    else -> null
}
