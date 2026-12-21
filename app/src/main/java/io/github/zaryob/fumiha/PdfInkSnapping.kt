package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.InkProjection

internal typealias CircleHighlightSegment = io.github.zaryob.fumiha.state.CircleHighlightSegment

internal fun subdivideParagraphBox(paragraphText: List<String>, paragraphBox: PageBox): List<PdfTextLine> =
    io.github.zaryob.fumiha.state.subdivideParagraphBox(paragraphText, paragraphBox)

internal fun snapMarkToPdfTextLines(
    samples: List<InkSample>,
    tool: String,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<List<InkSample>> =
    io.github.zaryob.fumiha.state.snapMarkToPdfTextLines(samples, tool, projectionHeightInk, layout)

internal fun snapCircleToPdfTextLines(
    loopInk: List<Pair<Float, Float>>,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<CircleHighlightSegment> =
    io.github.zaryob.fumiha.state.snapCircleToPdfTextLines(loopInk, projectionHeightInk, layout)

internal fun parseEpubCircleHighlightStrokes(
    rawJsResult: String?,
    projection: InkProjection,
    color: String,
    density: Float,
): List<DemoStroke> =
    io.github.zaryob.fumiha.state.parseEpubCircleHighlightStrokes(rawJsResult, projection, color, density)
