package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.InkProjection

internal typealias CircleHighlightSegment = io.github.zaryob.fumiha.prototype.data.CircleHighlightSegment

internal fun subdivideParagraphBox(paragraphText: List<String>, paragraphBox: PageBox): List<PdfTextLine> =
    io.github.zaryob.fumiha.prototype.data.subdivideParagraphBox(paragraphText, paragraphBox)

internal fun snapMarkToPdfTextLines(
    samples: List<InkSample>,
    tool: String,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<List<InkSample>> =
    io.github.zaryob.fumiha.prototype.data.snapMarkToPdfTextLines(samples, tool, projectionHeightInk, layout)

internal fun snapCircleToPdfTextLines(
    loopInk: List<Pair<Float, Float>>,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<CircleHighlightSegment> =
    io.github.zaryob.fumiha.prototype.data.snapCircleToPdfTextLines(loopInk, projectionHeightInk, layout)

internal fun parseEpubCircleHighlightStrokes(
    rawJsResult: String?,
    projection: InkProjection,
    color: String,
    density: Float,
): List<DemoStroke> =
    io.github.zaryob.fumiha.prototype.data.parseEpubCircleHighlightStrokes(rawJsResult, projection, color, density)
