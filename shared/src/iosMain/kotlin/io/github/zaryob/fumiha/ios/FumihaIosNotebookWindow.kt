package io.github.zaryob.fumiha.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PrototypeTheme
import io.github.zaryob.fumiha.core.ui.motionAllowed
import io.github.zaryob.fumiha.reader.LocalPencilHover
import io.github.zaryob.fumiha.reader.NotebookWindowChooser
import io.github.zaryob.fumiha.reader.PencilHoverState
import io.github.zaryob.fumiha.reader.PencilInteractionHost
import io.github.zaryob.fumiha.reader.ScrapbookPane

/**
 * One notebook, its pages and its tools, and nothing else: the Compose side of a window that has a
 * notebook of its own. The window's Swift session owns the notebook and feeds its state; here only
 * the panes are drawn.
 */
@Composable
internal fun FumihaIosNotebookWindowRoot(controller: FumihaIosController) {
    val state = controller.state
    // A hover belongs to this window, as in the main one: two windows share the process, not the page.
    val pencilHover = remember { PencilHoverState() }
    io.github.zaryob.fumiha.core.ui.useLook(eInk = false)
    PrototypeTheme(
        labels = state.b("labels"),
        leftHand = state.leftHand,
        dispatch = controller::dispatch,
        motion = motionAllowed(eInk = false, reduceMotion = state.b("opt.reduceMotion")),
    ) {
        CompositionLocalProvider(
            LocalPencilHover provides pencilHover,
            io.github.zaryob.fumiha.reader.LocalPenOnlyDrawing provides io.github.zaryob.fumiha.reader.rememberPencilOnlyDrawing(),
        ) {
            // The notebook has no Pencil interactions of its own, but the host scopes the hover this
            // window's pages read; without it the two windows would share one.
            PencilInteractionHost(enabled = false, hoverState = pencilHover) {}
            Box(
                Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                if (controller.hasNotebookWindowNotebook()) {
                    ScrapbookPane(
                        host = controller.notebookHost,
                        state = state,
                        placement = "window",
                        modifier = Modifier.fillMaxSize(),
                        dispatch = controller::dispatch,
                        canOpenWindow = false,
                    )
                } else {
                    NotebookWindowChooser(state, Modifier.fillMaxSize()) { id ->
                        controller.dispatch("windowOpen:$id")
                    }
                }
            }
        }
    }
}
