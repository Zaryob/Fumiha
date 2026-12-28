package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import kotlin.test.Test
import kotlin.test.assertEquals

class NotebookCoverSizeTest {
    @Test
    fun aTabletDrawsCoversAtTheSizesOfItsDrawings() {
        // Place given by the layout, then the width and the height drawn.
        listOf(
            Triple(168f, 146.1f, 194.8f),
            Triple(280f, 243.5f, 324.6f),
            Triple(190f, 165.2f, 220.3f),
            Triple(72f, 62.6f, 83.5f),
            Triple(58f, 50.4f, 67.2f),
            Triple(48f, 41.7f, 55.7f),
        ).forEach { (place, width, height) ->
            val drawn = drawnCover(place.dp, tablet = true)
            assertEquals(width, drawn.value, 0.1f)
            assertEquals(height, (drawn * NOTEBOOK_COVER_RATIO).value, 0.1f)
        }
    }

    @Test
    fun elsewhereACoverFillsItsPlace() {
        assertEquals(168.dp, drawnCover(168.dp, tablet = false))
    }
}
