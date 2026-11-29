package io.github.zaryob.fumiha

/**
 * The tools whose stroke the firmware cannot draw while the pen moves: shapes and the underline and
 * strike-through marks. The app takes the pen for them and draws them itself.
 */
internal val PREVIEWED_PEN_TOOLS = setOf("shapes", "underline", "strike")
