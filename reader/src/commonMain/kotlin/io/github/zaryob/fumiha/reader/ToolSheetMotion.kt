package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.core.ui.EndsAtTouch
import io.github.zaryob.fumiha.core.ui.FootLevel
import io.github.zaryob.fumiha.core.ui.FootPanel
import io.github.zaryob.fumiha.core.ui.Leaving
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.rememberFootPanel
import io.github.zaryob.fumiha.core.ui.standsAtFoot
import io.github.zaryob.fumiha.state.UiState

/** A tool that opens as a page or a window of its own, over any sheet. */
private const val TOOL_PAGE = FootLevel.SHEET + 1

/**
 * Where the tool [mode] stands on a phone. The menu for chosen words is the lowest: a card called from
 * it, the dictionary or a note, comes up over it while it goes away underneath, as a sheet does over
 * the reader's menu. From one card to another nothing moves. A tool that is no sheet on this screen,
 * by [menuLies] and [cardIsSheet], covers whatever called it.
 */
internal fun toolLevel(mode: String, menuLies: Boolean, cardIsSheet: Boolean): Int = when {
    mode.isEmpty() || !menuLies -> FootLevel.NONE
    mode == "selection" || mode == "annotation" -> FootLevel.MENU
    cardIsSheet && mode in toolCards -> FootLevel.SHEET
    else -> TOOL_PAGE
}

private val toolCards = setOf("selectionNote", "annotationNote", "dictionary", "translate", "elsewhere", "footnote", "inkMarks", "inkMark")

/**
 * Whether a tool's sheet may be seen leaving. It goes down over the page it was opened on, as that
 * stood. Where the same touch brought something else, another page, the reader's menu, the live note,
 * the reading bar or the notebook, the sheet is gone at once and does not slide over what comes. The
 * live note alone comes up over it as it goes ([toNote]), so that the page's foot is never bare between the two.
 */
internal class ToolStand(private var level: Int, private var ground: Any) {
    var toNote = false
        private set

    fun moves(next: Int, now: Any): Boolean {
        val asItWas = now == ground
        if (next == level) return level > FootLevel.NONE || asItWas
        val comes = next > level
        toNote = next == FootLevel.NONE && onlyNoteOpened(ground, now)
        level = next
        ground = now
        return comes || asItWas || toNote
    }
}

/** What a tool's sheet lies over: whether the [note] is open there, and all the [rest]. */
internal data class ToolGround(val rest: List<Any?>, val note: Boolean)

private fun onlyNoteOpened(from: Any, to: Any): Boolean =
    from is ToolGround && to is ToolGround && !from.note && to.note && from.rest == to.rest

/**
 * The sheet that goes down while the live note comes up. The note is drawn with the page and the
 * sheets over everything, so the page draws this one too, under its note; until it does, for a frame
 * or two, the sheets still do.
 */
internal object SheetUnderNote {
    var panel by mutableStateOf<FootPanel?>(null)
    var taken by mutableStateOf(false)

    @Composable
    fun Leaving() {
        val under = panel ?: return
        SideEffect { taken = true }
        under.Leaving(under = false)
    }
}

/** What a tool's sheet lies over, as far as something else can come there; [held] while the words' ends are being dragged. */
private fun toolGround(state: UiState, held: Boolean): Any = ToolGround(listOf(
    state.s("screen"), state.i("r.book"), state.i("r.page"), state.s("r.split"), state.b("r.scrap.full"),
    state.b("r.menu"), state.b("r.goto"), state.b("r.tts"), held,
), state.liveNoteOpen())

private val LocalToolPanel = compositionLocalOf<FootPanel?> { null }

/**
 * The tools for chosen words, drawn by [content] while they are open, with the coming and going of
 * their sheets. It stands where the tools do for as long as the app is open. While the words' ends are
 * [held] the tools are not shown.
 */
@Composable
fun ToolSheets(state: UiState, held: Boolean, content: @Composable () -> Unit) {
    val level = if (held) FootLevel.NONE else toolLevel(state.s("r.tool.mode"), selectionMenuLies(), selectionMenuIsSheet())
    val ground = toolGround(state, held)
    // On a screen that has been turned a sheet stands in its new place, and no picture of the old one is left.
    val panel = key(LocalWindowLayout.current.widthDp) {
        val stand = remember { ToolStand(level, ground) }
        rememberFootPanel(level, moves = stand.moves(level, ground), yields = true).also {
            SheetUnderNote.panel = it.takeIf { stand.toNote }
            if (!stand.toNote) SheetUnderNote.taken = false
        }
    }
    panel.Leaving(under = true)
    CompositionLocalProvider(LocalToolPanel provides panel, content = content)
    if (!SheetUnderNote.taken) panel.Leaving(under = false)
    panel.EndsAtTouch()
}

/** Draws this as the sheet of the tool that is open; a card can be [written] on. */
@Composable
fun Modifier.toolSheet(written: Boolean = false, fromHead: () -> Boolean = { false }): Modifier =
    LocalToolPanel.current?.let { standsAtFoot(it, written, fromHead) } ?: this
