package io.github.zaryob.fumiha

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
) {
    fun encode(): String = "pdf1:$page:$layout:$zoomMode:$zoomPercent:$column:$panX:$panY"

    fun restore(state: UiState): UiState = state.update(
        "r.pdf.layout" to layout, "r.pdf.zoom" to zoomMode, "r.pdf.manual" to zoomPercent,
        "r.pdf.column" to column, "r.pdf.panX" to panX, "r.pdf.panY" to panY,
    )

    companion object {
        fun atPageStart(viewport: PdfViewport) = PdfReadingPosition(
            viewport.page, viewport.layout, viewport.mode, (viewport.zoom * 100).roundToInt(), 0, 0, 0,
        )

        fun decode(raw: String?): PdfReadingPosition? {
            val parts = raw?.split(':', limit = 8) ?: return null
            if (parts.size != 8 || parts[0] != "pdf1") return null
            val page = parts[1].toIntOrNull()?.takeIf { it >= 1 } ?: return null
            val layout = parts[2].takeIf { it in listOf("page", "crop", "columns") } ?: return null
            val mode = parts[3].takeIf { it in listOf("fit", "width", "manual") } ?: return null
            val zoom = parts[4].toIntOrNull()?.takeIf { it in 100..250 } ?: return null
            val column = parts[5].toIntOrNull()?.takeIf { it in 0..1 } ?: return null
            val x = parts[6].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            val y = parts[7].toIntOrNull()?.takeIf { it >= 0 } ?: return null
            return PdfReadingPosition(page, layout, mode, zoom, column, x, y)
        }

        fun from(viewport: PdfViewport, frame: PdfFrame): PdfReadingPosition = PdfReadingPosition(
            viewport.page, viewport.layout, viewport.mode, (viewport.zoom * 100).roundToInt(), viewport.column,
            viewport.panX.coerceIn(0, frame.maxPanX), viewport.panY.coerceIn(0, frame.maxPanY),
        )
    }
}

internal fun UiState.pdfViewport(width: Int, height: Int) = PdfViewport(
    i("r.page"), width, height, s("r.pdf.zoom"), (n("r.pdf.manual") / 100).toFloat().coerceIn(1f, 2.5f),
    i("r.pdf.panX"), i("r.pdf.panY"), s("r.pdf.layout", "page"), i("r.pdf.column"),
    if (pdfSpread() && i("r.page") < document.pages) PDF_PIXEL_BUDGET / 2 else PDF_PIXEL_BUDGET,
)
