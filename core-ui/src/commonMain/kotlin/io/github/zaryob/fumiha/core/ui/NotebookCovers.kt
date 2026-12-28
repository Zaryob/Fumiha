package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * Where the covers of notebooks stand on the screen, whichever list or shelf they are on, and which
 * notebook's page is ready: what the opening and closing of a notebook's cover needs to know.
 */
object NotebookCovers {
    val places = CoverPlaces<String>()

    /** The notebooks whose page has been ready to be seen since a cover last began to open. */
    val pagesReady = HashSet<String>()
}

/** This is the cover of notebook [id], lying on [ground]: the notebook opens from here and closes to here. */
@Composable
fun Modifier.notebookCoverPlace(id: String, ground: Color? = null): Modifier = NotebookCovers.places.placed(this, id, ground = ground)
