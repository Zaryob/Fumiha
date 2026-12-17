package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.pdfSpread
import kotlin.math.roundToInt

internal data class PdfReadingPosition(
    val page: Int,
    val layout: String,
    val zoomMode: String,
    val zoomPercent: Int,
    val column: Int,
    val panX: Int,
    val panY: Int,
    val usesAppearance: Boolean = true,
) {
    fun encode(): String {
        val version = if (usesAppearance) "pdf2" else "pdf1"
        return "$version:$page:$layout:$zoomMode:$zoomPercent:$column:$panX:$panY"
    }

    fun restore(state: UiState, preferAppearance: Boolean = false): UiState {
        val configuredLayout = state.s("r.pdf.layout")
        val layoutChanged = preferAppearance && configuredLayout != layout
        return state.update(
            "r.pdf.layout" to if (layoutChanged) configuredLayout else layout,
            "r.pdf.zoom" to zoomMode, "r.pdf.manual" to zoomPercent,
            "r.pdf.column" to if (layoutChanged) 0 else column,
            "r.pdf.panX" to if (layoutChanged) 0 else panX,
            "r.pdf.panY" to if (layoutChanged) 0 else panY,
        )
    }

    companion object {
        fun atPageStart(viewport: PdfViewport) = PdfReadingPosition(
            viewport.page, viewport.layout, viewport.mode, (viewport.zoom * 100).roundToInt(), 0, 0, 0,
        )

        fun decode(raw: String?): PdfReadingPosition? {
            val parts = raw?.split(':', limit = 8) ?: return null
            if (parts.size != 8 || parts[0] !in setOf("pdf1", "pdf2")) return null
            val page = parts[1].toIntOrNull()?.takeIf { it >= 1 } ?: return null
            val layout = parts[2].takeIf { it in listOf("page", "crop", "columns", "split", "comic", "custom", "reflow") } ?: return null
            val mode = parts[3].takeIf { it in listOf("fit", "width", "manual") } ?: return null
            val zoom = parts[4].toIntOrNull()?.takeIf { it in 100..250 } ?: return null
            val column = parts[5].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val x = parts[6].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val y = parts[7].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            return PdfReadingPosition(page, layout, mode, zoom, column, x, y, usesAppearance = parts[0] == "pdf2")
        }

        fun from(viewport: PdfViewport, frame: PdfFrame): PdfReadingPosition = PdfReadingPosition(
            viewport.page, viewport.layout, viewport.mode, (viewport.zoom * 100).roundToInt(), viewport.column,
            viewport.panX.coerceIn(0, frame.maxPanX), viewport.panY.coerceIn(0, frame.maxPanY),
        )
    }
}

/**
 * The page of a book of pages the reader left off at: the one kept with its position, or else one
 * guessed from how far it was read, which in a long book is ten pages either way.
 */
internal fun Book.pageReadTo(): Int? {
    val count = pages?.takeIf { it > 0 && format.isFixedLayout } ?: return null
    val page = PdfReadingPosition.decode(position)?.page ?: progress?.let { (it / 100.0 * count).roundToInt() } ?: return null
    return page.coerceIn(1, count)
}

internal fun defaultPdfLayout(isPdf: Boolean, isPhone: Boolean): String =
    if (isPdf && isPhone) "crop" else "page"

internal fun defaultPdfZoom(isPdf: Boolean, isPhone: Boolean, hasSavedLayout: Boolean): String =
    if (isPdf && isPhone && !hasSavedLayout) "width" else "fit"

/**
 * Steps [panY] vertically by roughly 88% of [viewportHeight] (keeping ~12% overlap across taps)
 * when content overflows [0..maxPanY], or returns null when at the boundary so the caller can
 * advance to the next column or page.
 */
internal fun nextVerticalStep(panY: Int, maxPanY: Int, viewportHeight: Int, direction: Int): Int? {
    if (maxPanY <= 0) return null
    val step = (viewportHeight * 0.88f).roundToInt().coerceAtLeast(1)
    return when {
        direction > 0 && panY < maxPanY -> (panY + step).coerceAtMost(maxPanY)
        direction < 0 && panY > 0 -> (panY - step).coerceAtLeast(0)
        else -> null
    }
}

internal fun UiState.pdfViewport(width: Int, height: Int): PdfViewport {
    val layout = s("r.pdf.layout", "page")
    val page = i("r.page")
    val activeCrop = if (layout == "crop" && s("r.pdf.crop", "auto") == "manual") {
        val useOdd = b("r.pdf.odd") && page % 2 == 1
        (if (useOdd) s("r.pdf.cropRectOdd").ifEmpty { s("r.pdf.cropRect") } else s("r.pdf.cropRect"))
    } else ""
    val regions = if (layout == "custom") strings("r.pdf.regions") else emptyList()
    val columnRegions = if (layout == "columns") strings("r.pdf.columnRegions") else emptyList()
    return PdfViewport(
        page, width, height, s("r.pdf.zoom"), (n("r.pdf.manual") / 100).toFloat().coerceIn(1f, 2.5f),
        i("r.pdf.panX"), i("r.pdf.panY"), layout, i("r.pdf.column"),
        if (pdfSpread() && page < document.pages) PDF_PIXEL_BUDGET / 2 else PDF_PIXEL_BUDGET,
        cropRect = activeCrop,
        customRegions = regions,
        columnRegions = columnRegions,
        splitRtl = b("r.pdf.splitRtl"),
    )
}
