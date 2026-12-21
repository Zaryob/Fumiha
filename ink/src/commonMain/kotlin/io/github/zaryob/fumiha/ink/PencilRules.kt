package io.github.zaryob.fumiha.ink

/**
 * The actions an Apple Pencil's double tap or squeeze can stand for. The values mirror the
 * preference the system reports (`UIPencilPreferredAction`), so the iOS delegate and the tests can
 * both name the same numbers.
 */
const val PENCIL_ACTION_IGNORE = "ignore"
const val PENCIL_ACTION_SWITCH_ERASER = "switchEraser"
const val PENCIL_ACTION_SWITCH_PREVIOUS = "switchPrevious"
const val PENCIL_ACTION_SHOW_COLOR_PALETTE = "showColorPalette"
const val PENCIL_ACTION_SHOW_INK_ATTRIBUTES = "showInkAttributes"
const val PENCIL_ACTION_SHOW_CONTEXTUAL_PALETTE = "showContextualPalette"
const val PENCIL_ACTION_RUN_SYSTEM_SHORTCUT = "runSystemShortcut"

/**
 * Maps the system's preferred Pencil action (`UIPencilPreferredAction` raw value) to the action the
 * app should take. The app follows the reader's setting; "ignore" and the system-run shortcut do
 * nothing here.
 */
fun pencilActionForPreference(preference: Int): String = when (preference) {
    1 -> PENCIL_ACTION_SWITCH_ERASER
    2 -> PENCIL_ACTION_SWITCH_PREVIOUS
    3 -> PENCIL_ACTION_SHOW_COLOR_PALETTE
    4 -> PENCIL_ACTION_SHOW_INK_ATTRIBUTES
    5 -> PENCIL_ACTION_SHOW_CONTEXTUAL_PALETTE
    else -> PENCIL_ACTION_IGNORE
}

/**
 * The tool a tap or squeeze should select, or null when the action only opens a panel. Switching to
 * the eraser remembers nothing here; [previousTool] is the tool that was in hand before the current
 * one, so switching back from the eraser returns to the pen that was writing.
 */
fun pencilToolForAction(action: String, currentTool: String, previousTool: String): String? {
    val current = currentTool.ifEmpty { "pen" }
    return when (action) {
        PENCIL_ACTION_SWITCH_ERASER -> if (current == "eraser") {
            previousTool.takeIf { it in readerPenTips } ?: "pen"
        } else {
            "eraser"
        }
        PENCIL_ACTION_SWITCH_PREVIOUS -> previousTool.takeIf { it.isNotEmpty() && it != current }
        else -> null
    }
}
